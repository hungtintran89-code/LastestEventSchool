"""Run M02 against isolated PostgreSQL; never mount the Docker socket in the JVM."""

from datetime import datetime, timezone
import json
from pathlib import Path
import secrets
import subprocess
import sys
import time
import uuid

from foundation import ROOT, TOOLCHAINS, java_command


def call(args, timeout=30):
    result = subprocess.run(args, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    if result.returncode:
        raise RuntimeError(result.stderr or result.stdout)
    return result.stdout.strip()


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    token = uuid.uuid4().hex[:10]
    network = "latestevent-m02-net-" + token
    db, jvm = "latestevent-m02-db-" + token, "latestevent-m02-jvm-" + token
    redis = "latestevent-m05-redis-" + token
    report_path = ROOT / "tests/reports/m02-database.json"
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report = {"checked_at": datetime.now(timezone.utc).isoformat(), "checks_passed": False,
              "postgresql_image": TOOLCHAINS["images"]["postgresql"], "public_host_ports": False,
              "data_storage": "disposable tmpfs; no host data volume", "status": "started"}
    report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    password = secrets.token_urlsafe(32)
    created = False
    try:
        call(["docker", "network", "create", "--internal", network])
        created = True
        command = ["docker", "run", "-d", "--name", db, "--network", network, "--network-alias", "database",
                   "--read-only", "--user", "999:999", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
                   "--memory", "512m", "--cpus", "2", "--pids-limit", "128",
                   "--tmpfs", "/var/lib/postgresql/data:rw,noexec,nosuid,size=256m,uid=999,gid=999,mode=0700",
                   "--tmpfs", "/var/run/postgresql:rw,nosuid,size=16m,uid=999,gid=999,mode=0770",
                   "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m,mode=1777",
                   "--env", "POSTGRES_USER=m02_test", "--env", "POSTGRES_DB=m02_test",
                   "--env", "POSTGRES_PASSWORD=" + password, TOOLCHAINS["images"]["postgresql"]]
        call(command)
        for _ in range(60):
            ready = subprocess.run(["docker", "exec", db, "pg_isready", "-U", "m02_test", "-d", "m02_test"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=10)
            if ready.returncode == 0:
                break
            time.sleep(0.5)
        else:
            raise RuntimeError("Disposable PostgreSQL did not become ready")
        report["postgresql_version"] = call(["docker", "exec", db, "postgres", "--version"])
        call(["docker", "run", "-d", "--name", redis, "--network", network, "--network-alias", "redis",
              "--read-only", "--user", "999:999", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
              "--memory", "96m", "--cpus", "1", "--pids-limit", "64", "--tmpfs", "/data:rw,noexec,nosuid,size=16m,uid=999,gid=999,mode=0700",
              TOOLCHAINS["images"]["redis"], "redis-server", "--save", "", "--appendonly", "no", "--protected-mode", "no", "--maxmemory", "32mb", "--maxmemory-policy", "allkeys-lru"])
        for _ in range(30):
            ping = subprocess.run(["docker", "exec", redis, "redis-cli", "ping"], capture_output=True, text=True, timeout=10)
            if ping.returncode == 0 and ping.stdout.strip() == "PONG":
                break
            time.sleep(0.2)
        else:
            raise RuntimeError("Disposable Redis did not become ready")
        report["redis_image"] = TOOLCHAINS["images"]["redis"]
        command = java_command(jvm, "java-check")
        command[command.index("--network") + 1] = network
        position = command.index(TOOLCHAINS["images"]["maven"])
        extra = ["--env", "DB_URL=jdbc:postgresql://database:5432/m02_test",
                 "--env", "DB_USERNAME=m02_test", "--env", "DB_PASSWORD=" + password,
                 "--env", "REDIS_TEST_HOST=redis"]
        archive = ROOT / "experiments/facebook_archive.json"
        if archive.is_file():
            extra += ["--mount", f"type=bind,source={archive.resolve()},target=/workspace/experiments/facebook_archive.json,readonly",
                      "--env", "ARCHIVE_FIXTURE_PATH=/workspace/experiments/facebook_archive.json"]
        command[position:position] = extra
        command += ["-Pdatabase-tests"]
        # Capture logs without echoing the Docker invocation or temporary credentials.
        result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=600)
        output = (result.stdout + result.stderr).replace(password, "[redacted]")
        (ROOT / "tests/reports/m02-maven.log").write_text(output, encoding="utf-8")
        print(output[-18000:])
        report["exit_code"] = result.returncode
        report["checks_passed"] = result.returncode == 0
        report["status"] = "passed" if result.returncode == 0 else "failed"
        return result.returncode
    except Exception as error:
        report["status"] = "failed"
        report["error"] = str(error).replace(password, "[redacted]")
        print(report["error"], file=sys.stderr)
        return 1
    finally:
        for name in (jvm, redis, db):
            subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        if created:
            subprocess.run(["docker", "network", "rm", network], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    raise SystemExit(main())
