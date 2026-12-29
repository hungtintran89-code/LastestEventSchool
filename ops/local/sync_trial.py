"""Opt-in M05 live acceptance on disposable PostgreSQL; no host ports or persistent DB."""

import argparse
from datetime import datetime, timezone, timedelta
from html import escape
import json
from pathlib import Path
import secrets
import subprocess
import sys
import time
import uuid

from collector_sample import verify_review
from foundation import ROOT, TOOLCHAINS


def call(args, timeout=30):
    result = subprocess.run(args, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    if result.returncode:
        raise RuntimeError(result.stderr or result.stdout)
    return result.stdout.strip()


def markdown(data):
    lines = ["# M05 live sync trial", "", "fetched: " + data["fetchedAt"], "",
             "Disposable database; bounded public windows, not proof of full Facebook coverage.", ""]
    for source in data["sources"]:
        lines += ["## " + escape(source["name"]), "", "source: <" + escape(source["url"]) + ">", ""]
        for index, run in enumerate(source["runs"], 1):
            lines += [f"run {index}: **{run['status']}**, received {run['received']}, inserted {run['inserted']}, revised {run['revised']}; warnings: " + ", ".join(run["warningCodes"]), ""]
        for post in source["posts"]:
            stamp = post["publishedAt"] or post["observedAt"]
            local = datetime.fromisoformat(stamp.replace("Z", "+00:00")).astimezone(timezone(timedelta(hours=7)))
            label = (local.strftime("%Y-%m-%d") + " (publication date only)" if post["publicationPrecision"] == "DAY" else local.strftime("%Y-%m-%d %H:%M:%S UTC+07:00"))
            if not post["publishedAt"]:
                label += " (last observed; publication date unknown)"
            lines += ["### " + escape(post["externalId"]), "", label + " / " + post["publicationPrecision"], "", "<" + escape(post["originalUrl"]) + ">", "", "state: " + post["contentState"], ""]
            lines += ["> " + escape(line) for line in (post["content"] or "[no caption received; open original]").splitlines()]
            lines.append("")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--live", action="store_true")
    args = parser.parse_args()
    if not args.live:
        parser.error("Explicit --live is required; this makes bounded requests to the three approved public sources")
    verify_review()
    token = uuid.uuid4().hex[:10]
    private, egress = "latestevent-m05-dbnet-" + token, "latestevent-m05-egress-" + token
    db, app = "latestevent-m05-db-" + token, "latestevent-m05-trial-" + token
    password = secrets.token_urlsafe(32)
    created = []
    report = {"checkedAt": datetime.now(timezone.utc).isoformat(), "checksPassed": False, "publicHostPorts": False, "database": "disposable tmpfs"}
    destination = ROOT / "experiments/m05"
    destination.mkdir(parents=True, exist_ok=True)
    try:
        call(["docker", "network", "create", "--internal", private]); created.append(private)
        call(["docker", "network", "create", egress]); created.append(egress)
        call(["docker", "run", "-d", "--name", db, "--network", private, "--network-alias", "database",
              "--read-only", "--user", "999:999", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
              "--memory", "512m", "--cpus", "2", "--pids-limit", "128",
              "--tmpfs", "/var/lib/postgresql/data:rw,noexec,nosuid,size=256m,uid=999,gid=999,mode=0700",
              "--tmpfs", "/var/run/postgresql:rw,nosuid,size=16m,uid=999,gid=999,mode=0770",
              "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m,mode=1777",
              "--env", "POSTGRES_USER=m05_trial", "--env", "POSTGRES_DB=m05_trial", "--env", "POSTGRES_PASSWORD=" + password, TOOLCHAINS["images"]["postgresql"]])
        for _ in range(60):
            if subprocess.run(["docker", "exec", db, "pg_isready", "-U", "m05_trial"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=10).returncode == 0:
                break
            time.sleep(0.5)
        else:
            raise RuntimeError("Disposable PostgreSQL not ready")
        jar = ROOT / "backend/target/latesteventschool-backend.jar"
        command = ["docker", "run", "--rm", "--name", app, "--network", private, "--network", egress,
                   "--read-only", "--user", "65534:65534", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
                   "--memory", "768m", "--cpus", "2", "--pids-limit", "128",
                   "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777",
                   "--mount", f"type=bind,source={jar},target=/app/backend.jar,readonly",
                   "--env", "DB_URL=jdbc:postgresql://database:5432/m05_trial", "--env", "DB_USERNAME=m05_trial", "--env", "DB_PASSWORD=" + password,
                   "--entrypoint", "java", TOOLCHAINS["images"]["maven"], "-Xmx512m", "-Dloader.main=vn.sgunotice.cli.SyncTrial",
                   "-cp", "/app/backend.jar", "org.springframework.boot.loader.launch.PropertiesLauncher"]
        passes = []
        for attempt in range(2):
            # New JVM process on the same disposable database: verify an actual restart, not a heap reset.
            result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=600)
            output = (result.stdout + result.stderr).replace(password, "[redacted]")
            (ROOT / f"tests/reports/m05-live-pass{attempt+1}.log").write_text(output, encoding="utf-8")
            if result.returncode:
                raise RuntimeError(f"Isolated live trial failed; inspect tests/reports/m05-live-pass{attempt+1}.log")
            lines = [line[len("M05_TRIAL_RESULT="):] for line in result.stdout.splitlines() if line.startswith("M05_TRIAL_RESULT=")]
            if len(lines) != 1 or len(lines[0]) > 16 * 1024 * 1024:
                raise RuntimeError("Invalid trial export")
            passes.append(json.loads(lines[0]))
        data = passes[-1]
        old = {s["url"]: s for s in passes[0]["sources"]}
        for source in data["sources"]:
            source["runs"] = old[source["url"]]["runs"] + source["runs"]
        report["jvmProcesses"] = 2
        stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        target = destination / (stamp + "_sync_trial.json")
        target.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        target.with_suffix(".md").write_text(markdown(data), encoding="utf-8")
        report["export"] = target.relative_to(ROOT).as_posix()
        report["sources"] = [{"name": s["name"], "runs": s["runs"], "postCount": len(s["posts"])} for s in data["sources"]]
        report["outboxCount"] = data["outboxCount"]
        report["checksPassed"] = len(data["sources"]) == 3 and data["outboxCount"] == 0 and all(len(s["runs"]) == 2 and all(r["status"] == "SUCCESS" for r in s["runs"]) and s["runs"][1]["inserted"] == 0 for s in data["sources"])
        print(json.dumps(report, ensure_ascii=True, indent=2))
        return 0 if report["checksPassed"] else 1
    except Exception as error:
        report["error"] = str(error).replace(password, "[redacted]")
        print(report["error"], file=sys.stderr)
        return 1
    finally:
        for name in (app, db):
            subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        for network in reversed(created):
            subprocess.run(["docker", "network", "rm", network], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        (ROOT / "tests/reports/m05-live.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    raise SystemExit(main())
