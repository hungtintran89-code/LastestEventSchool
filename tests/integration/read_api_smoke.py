"""End-to-end M03 smoke test: packaged backend JAR CLI import + live REST API + real DB-down 503."""

from datetime import datetime, timezone
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
import time
import uuid

ROOT = Path(__file__).resolve().parents[2]
TOOLS = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))


def call(args, timeout=60):
    result = subprocess.run(
        args, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout
    )
    if result.returncode:
        raise RuntimeError(result.stderr or result.stdout)
    return result.stdout.strip()


def mount(source, target, readonly=True):
    source = source.resolve()
    if not source.is_relative_to(ROOT):
        raise ValueError("Smoke mount outside workspace")
    return ["--mount", f"type=bind,source={source},target={target}" + (",readonly" if readonly else "")]


def extract_json_line(output):
    for line in reversed(output.splitlines()):
        stripped = line.strip()
        if stripped.startswith("{") and stripped.endswith("}"):
            return json.loads(stripped)
    raise RuntimeError("No JSON summary line found in output:\n" + output[-2000:])


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    report_path = ROOT / "tests/reports/m03-read-api-smoke.json"
    report_path.parent.mkdir(parents=True, exist_ok=True)
    checked_at = datetime.now(timezone.utc).isoformat()
    report = {
        "checked_at": checked_at,
        "checks_passed": False,
        "status": "started",
        "public_host_ports": False,
        "postgresql_image": TOOLS["images"]["postgresql"],
    }
    report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    jar = ROOT / "backend/target/latesteventschool-backend.jar"
    archive = ROOT / "experiments/facebook_archive.json"
    probe = ROOT / "tests/integration/read-api-probe.mjs"
    if not jar.is_file():
        raise SystemExit("Build the Maven reactor before running M03 read API smoke test")
    if not archive.is_file():
        raise SystemExit("Missing experiments/facebook_archive.json")

    token = uuid.uuid4().hex[:10]
    network = "latestevent-m03-net-" + token
    db = "latestevent-m03-db-" + token
    backend = "latestevent-m03-be-" + token
    password = secrets.token_urlsafe(32)
    hmac_secret = secrets.token_urlsafe(32)
    user = f"{os.getuid()}:{os.getgid()}" if os.name == "posix" and os.getuid() != 0 else "65534:65534"
    created = False

    def run_cli_import(dry_run):
        cli_name = f"latestevent-m03-cli-{token}-{ 'dry' if dry_run else uuid.uuid4().hex[:6]}"
        cmd = [
            "docker", "run", "--rm", "--name", cli_name, "--network", network,
            "--read-only", "--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "768m", "--cpus", "2", "--pids-limit", "128",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777",
            *mount(jar, "/app/backend.jar", True),
            *mount(archive, "/data/facebook_archive.json", True),
            "--env", "DB_URL=jdbc:postgresql://database:5432/m03_smoke",
            "--env", "DB_USERNAME=m03_smoke",
            "--env", "DB_PASSWORD=" + password,
            "--entrypoint", "java", TOOLS["images"]["maven"],
            "-jar", "/app/backend.jar",
            "--spring.profiles.active=prod,data",
            "--spring.main.web-application-type=none",
            "--app.archive-import.enabled=true",
            "--app.archive-import.archive-path=/data/facebook_archive.json",
            "--app.archive-import.allowed-base-dir=/data",
            f"--app.archive-import.dry-run={'true' if dry_run else 'false'}",
        ]
        result = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=120)
        combined = (result.stdout + "\n" + result.stderr).replace(password, "[redacted]")
        if result.returncode:
            raise RuntimeError("CLI archive import failed:\n" + combined[-4000:])
        return extract_json_line(combined)

    def run_node_probe(mode):
        probe_name = f"latestevent-m03-probe-{token}-{mode}"
        cmd = [
            "docker", "run", "--rm", "--name", probe_name, "--network", network,
            "--read-only", "--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "256m", "--cpus", "1", "--pids-limit", "64",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=32m,mode=1777",
            *mount(probe, "/checks/read-api-probe.mjs", True),
            "--env", "BACKEND_BASE_URL=http://backend:8080",
            "--entrypoint", "node", TOOLS["images"]["node"],
            "/checks/read-api-probe.mjs", mode,
        ]
        return extract_json_line(call(cmd, timeout=120))

    try:
        call(["docker", "network", "create", "--internal", network])
        created = True
        call([
            "docker", "run", "-d", "--name", db, "--network", network, "--network-alias", "database",
            "--read-only", "--user", "999:999", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "512m", "--cpus", "2", "--pids-limit", "128",
            "--tmpfs", "/var/lib/postgresql/data:rw,noexec,nosuid,size=256m,uid=999,gid=999,mode=0700",
            "--tmpfs", "/var/run/postgresql:rw,nosuid,size=16m,uid=999,gid=999,mode=0770",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=16m,mode=1777",
            "--env", "POSTGRES_USER=m03_smoke", "--env", "POSTGRES_DB=m03_smoke",
            "--env", "POSTGRES_PASSWORD=" + password, TOOLS["images"]["postgresql"],
        ])
        for _ in range(60):
            ready = subprocess.run(
                ["docker", "exec", db, "pg_isready", "-U", "m03_smoke", "-d", "m03_smoke"],
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=10,
            )
            if ready.returncode == 0:
                break
            time.sleep(0.5)
        else:
            raise RuntimeError("Disposable PostgreSQL did not become ready")

        dry_summary = run_cli_import(dry_run=True)
        if not dry_summary.get("dryRun") or dry_summary.get("postsInserted") != 48 or dry_summary.get("outboxRowsCreated") != 0:
            raise RuntimeError(f"Unexpected dry-run summary: {dry_summary}")
        count_after_dry = int(call(["docker", "exec", db, "psql", "-U", "m03_smoke", "-d", "m03_smoke", "-tAc", "SELECT count(*) FROM announcements"]))
        if count_after_dry != 0:
            raise RuntimeError(f"Dry-run wrote {count_after_dry} rows to DB!")

        first_summary = run_cli_import(dry_run=False)
        if first_summary.get("postsInserted") != 48 or first_summary.get("outboxRowsCreated") != 0:
            raise RuntimeError(f"Unexpected first import summary: {first_summary}")

        second_summary = run_cli_import(dry_run=False)
        if second_summary.get("postsInserted") != 0 or second_summary.get("postsUnchanged") != 48 or second_summary.get("postsRevised") != 0:
            raise RuntimeError(f"Re-import was not idempotent: {second_summary}")

        call([
            "docker", "run", "-d", "--name", backend, "--network", network, "--network-alias", "backend",
            "--read-only", "--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "768m", "--cpus", "2", "--pids-limit", "128",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777",
            *mount(jar, "/app/backend.jar", True),
            "--env", "SERVER_ADDRESS=0.0.0.0",
            "--env", "DB_URL=jdbc:postgresql://database:5432/m03_smoke",
            "--env", "DB_USERNAME=m03_smoke",
            "--env", "DB_PASSWORD=" + password,
            "--env", "APP_CURSOR_HMAC_SECRET=" + hmac_secret,
            "--env", "SPRING_DATASOURCE_HIKARI_CONNECTION_TIMEOUT=3000",
            "--entrypoint", "java", TOOLS["images"]["maven"],
            "-jar", "/app/backend.jar",
            "--spring.profiles.active=prod,data",
        ])

        live_result = run_node_probe("live")

        # Stop PostgreSQL to prove real end-to-end 503 safe problem handling on DB outage.
        call(["docker", "stop", "-t", "5", db])
        db_down_result = run_node_probe("db-down")

        report.update({
            "checks_passed": True,
            "status": "passed",
            "cli_dry_run": dry_summary,
            "cli_first_import": first_summary,
            "cli_reimport": second_summary,
            "live_api": live_result,
            "db_down_503": db_down_result,
        })
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report, indent=2))
        return 0
    except Exception as error:
        safe_error = str(error).replace(password, "[redacted]").replace(hmac_secret, "[redacted]")
        report.update({"checks_passed": False, "status": "failed", "error": safe_error})
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        for cname in (backend, db):
            logs = subprocess.run(["docker", "logs", "--tail", "40", cname], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15)
            if logs.stdout or logs.stderr:
                print((logs.stdout + logs.stderr).replace(password, "[redacted]").replace(hmac_secret, "[redacted]"))
        print(safe_error, file=sys.stderr)
        return 1
    finally:
        for cname in (backend, db):
            subprocess.run(["docker", "rm", "-f", cname], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        if created:
            subprocess.run(["docker", "network", "rm", network], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)


if __name__ == "__main__":
    raise SystemExit(main())
