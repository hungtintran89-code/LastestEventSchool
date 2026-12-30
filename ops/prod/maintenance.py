#!/usr/bin/env python3
"""M08 VM maintenance: bounded heartbeat, atomic backup and isolated restore drill."""
from __future__ import annotations

import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
import hashlib
import json
import logging
from logging.handlers import RotatingFileHandler
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

LOG = logging.getLogger("latestevent-ops")
START = "# BEGIN latestevent-managed-ops"
END = "# END latestevent-managed-ops"
COUNTS_SQL = """select json_build_object(
 'announcements',(select count(*) from announcements),
 'sources',(select count(*) from sources),
 'faculties',(select count(*) from faculties),
 'migrations',(select count(*) from flyway_schema_history where success))"""


class OperationError(RuntimeError):
    pass


def now():
    return datetime.now(timezone.utc).isoformat()


def atomic_json(path, value):
    tmp = path.with_name(path.name + "." + uuid.uuid4().hex + ".tmp")
    try:
        with tmp.open("x", encoding="utf-8") as stream:
            json.dump(value, stream, ensure_ascii=False, indent=2, allow_nan=False)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.chmod(tmp, 0o600)
        os.replace(tmp, path)
    finally:
        tmp.unlink(missing_ok=True)


def digest(path):
    value = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            value.update(chunk)
    return value.hexdigest()


def command(args, *, stdin=None, stdout=subprocess.PIPE, timeout=120):
    result = subprocess.run(args, stdin=stdin, stdout=stdout, stderr=subprocess.PIPE, timeout=timeout)
    if result.returncode:
        # Keep credentials, SQL content and notification payloads out of cron/journal output.
        raise OperationError(f"{Path(str(args[0])).name}: exit {result.returncode}")
    return result.stdout or b""


def compose(root, *args, **kwargs):
    return command(["docker", "compose", "-f", str(root / "docker-compose.yml"), *args], **kwargs)


def pg(root, script, *args, **kwargs):
    return compose(root, "exec", "-T", "postgres", "sh", "-ec", script, "sh", *args, **kwargs)


def db_counts(root, database=None):
    return json.loads(pg(root,
        'exec psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "${1:-$POSTGRES_DB}" -Atqc "$2"',
        database or "", COUNTS_SQL).decode())


@contextmanager
def lock(root, name):
    import fcntl
    with (root / "monitoring" / (name + ".lock")).open("a") as handle:
        try:
            fcntl.flock(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            raise OperationError(f"{name} is already running") from None
        yield


def backup(root, retention=7):
    with lock(root, "backup"):
        directory = root / "backups"
        directory.mkdir(mode=0o700, exist_ok=True)
        os.chmod(directory, 0o700)
        stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        final = directory / f"sgunotice-{stamp}-{uuid.uuid4().hex[:8]}.dump"
        tmp = final.with_suffix(".dump.tmp")
        started = time.monotonic()
        try:
            with tmp.open("xb") as stream:
                pg(root, 'exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc --no-owner --no-privileges',
                   stdout=stream, timeout=300)
                stream.flush()
                os.fsync(stream.fileno())
            if tmp.stat().st_size == 0:
                raise OperationError("empty backup")
            with tmp.open("rb") as stream:
                pg(root, "exec pg_restore --list", stdin=stream)
            os.chmod(tmp, 0o600)
            sha = digest(tmp)
            os.replace(tmp, final)
            report = {"checked_at": now(), "file": final.name, "bytes": final.stat().st_size,
                      "sha256": sha, "toc_validated": True,
                      "duration_s": round(time.monotonic() - started, 3)}
            atomic_json(final.with_suffix(".dump.json"), report)
            atomic_json(root / "monitoring" / "backup.json", report)
            # Retain only completed managed backups. Unrelated files and symlinks stay untouched.
            cutoff = time.time() - retention * 86400
            for old in directory.glob("sgunotice-*.dump"):
                if old == final or old.is_symlink() or not old.with_suffix(".dump.json").is_file():
                    continue
                if old.resolve().parent == directory.resolve() and old.stat().st_mtime < cutoff:
                    old.unlink()
                    old.with_suffix(".dump.json").unlink(missing_ok=True)
            LOG.info("backup completed file=%s bytes=%s", final.name, report["bytes"])
            return report
        finally:
            tmp.unlink(missing_ok=True)


def choose_backup(root, supplied=None):
    directory = (root / "backups").resolve()
    if supplied:
        path = Path(supplied).resolve()
    else:
        candidates = [p for p in directory.glob("sgunotice-*.dump")
                      if not p.is_symlink() and p.with_suffix(".dump.json").is_file()]
        if not candidates:
            raise OperationError("no completed backup")
        path = max(candidates, key=lambda p: p.stat().st_mtime).resolve()
    if path.parent != directory or not path.is_file() or path.suffix != ".dump":
        raise OperationError("backup must be a .dump immediately inside the configured backups directory")
    metadata = json.loads(path.with_suffix(".dump.json").read_text())
    if digest(path) != metadata["sha256"]:
        raise OperationError("backup checksum mismatch")
    return path


def restore_check(root, supplied=None):
    with lock(root, "restore-check"):
        path = choose_backup(root, supplied)
        database = "sgu_restore_" + uuid.uuid4().hex[:16]
        if not re.fullmatch(r"sgu_restore_[a-f0-9]{16}", database):
            raise OperationError("invalid isolated database name")
        created, started = False, time.monotonic()
        try:
            pg(root, 'exec createdb -U "$POSTGRES_USER" -- "$1"', database)
            created = True
            with path.open("rb") as stream:
                pg(root, 'exec pg_restore --exit-on-error --no-owner --no-privileges -U "$POSTGRES_USER" -d "$1"',
                   database, stdin=stream, timeout=300)
            counts = db_counts(root, database)
            if counts["migrations"] < 1:
                raise OperationError("restored database has no successful schema migrations")
            report = {"checked_at": now(), "backup": path.name, "database": database,
                      "counts": counts, "checks_passed": True,
                      "duration_s": round(time.monotonic() - started, 3)}
        finally:
            if created:
                pg(root, 'exec dropdb -U "$POSTGRES_USER" -- "$1"', database)
        report["isolated_database_removed"] = True
        atomic_json(root / "monitoring" / "restore.json", report)
        LOG.info("isolated restore completed backup=%s counts=%s", path.name, counts)
        return report


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def heartbeat(root, health_url, ping_host=None):
    with lock(root, "heartbeat"):
        previous_file = root / "monitoring" / "health.json"
        previous = json.loads(previous_file.read_text()) if previous_file.exists() else {}
        checks, metrics = {}, {}
        before = time.monotonic()
        try:
            opener = urllib.request.build_opener(NoRedirect(), urllib.request.ProxyHandler({}))
            with opener.open(health_url, timeout=5) as response:
                payload = json.loads(response.read(16_384))
                checks["application"] = response.status == 200 and payload.get("status") == "UP"
        except (OSError, ValueError, urllib.error.HTTPError):
            checks["application"] = False
        metrics["http_duration_seconds"] = round(time.monotonic() - before, 5)
        if ping_host is None:
            route = command(["ip", "-4", "route", "show", "default"], timeout=5).decode().split()
            ping_host = route[route.index("via") + 1] if "via" in route else None
        if ping_host:
            if ping_host.startswith("-") or not re.fullmatch(r"[a-zA-Z0-9.:%_-]+", ping_host):
                raise OperationError("invalid ping host")
            result = subprocess.run(["ping", "-n", "-c", "1", "-W", "3", ping_host],
                                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=5)
            checks["gateway_ping"] = result.returncode == 0
        total, used, free = shutil.disk_usage(root)
        metrics["disk_used_ratio"] = round(used / total, 5)
        checks["disk"] = used / total < .9
        memory = {}
        for line in Path("/proc/meminfo").read_text().splitlines():
            key, value = line.split(":", 1)
            memory[key] = int(value.strip().split()[0])
        metrics["memory_used_ratio"] = round(1 - memory["MemAvailable"] / memory["MemTotal"], 5)
        checks["memory"] = metrics["memory_used_ratio"] < .9
        backup_status = root / "monitoring" / "backup.json"
        backup_age = -1.0
        if backup_status.exists():
            info = json.loads(backup_status.read_text())
            backup_age = max(0, time.time() - datetime.fromisoformat(info["checked_at"]).timestamp())
        metrics["backup_age_seconds"] = round(backup_age, 1)
        checks["backup_fresh"] = 0 <= backup_age <= 26 * 3600
        checks["backup_last_run"] = not (root / "monitoring" / "backup-error.json").exists()
        checks["restore_last_run"] = not (root / "monitoring" / "restore-check-error.json").exists()
        healthy = all(checks.values())
        failures = 0 if healthy else previous.get("consecutive_failures", 0) + 1
        alert = failures >= 3
        report = {"checked_at": now(), "checks": checks, "metrics": metrics,
                  "healthy": healthy, "consecutive_failures": failures, "alert": alert}
        if alert != previous.get("alert", False):
            import syslog
            kind = "ALERT" if alert else "RECOVERED"
            message = f"latestevent {kind} checks={checks}"
            syslog.syslog(syslog.LOG_ERR if alert else syslog.LOG_NOTICE, message)
            LOG.warning(message)
        lines = [f"latestevent_check_up{{check=\"{key}\"}} {int(value)}" for key, value in checks.items()]
        lines += [f"latestevent_{key} {value}" for key, value in metrics.items()]
        lines += [f"latestevent_heartbeat_timestamp_seconds {time.time():.3f}",
                  f"latestevent_alert_active {int(alert)}"]
        metrics_file = root / "monitoring" / "metrics.prom"
        tmp = metrics_file.with_suffix(".prom.tmp")
        tmp.write_text("\n".join(lines) + "\n", encoding="utf-8")
        os.replace(tmp, metrics_file)
        atomic_json(previous_file, report)
        return report


def cron_text(existing, root):
    if START in existing or END in existing:
        if existing.count(START) != 1 or existing.count(END) != 1 or existing.index(START) > existing.index(END):
            raise OperationError("malformed managed cron block")
        before, rest = existing.split(START, 1)
        _, after = rest.split(END, 1)
        existing = before.rstrip() + "\n" + after.lstrip("\n")
    script = root / "maintenance.py"
    if not re.fullmatch(r"/[a-zA-Z0-9_./-]+", str(script)):
        raise OperationError("deployment path contains unsupported cron characters")
    prefix = f"/usr/bin/python3 {script} --root {root}"
    block = "\n".join([START, "SHELL=/bin/sh", "PATH=/usr/local/bin:/usr/bin:/bin",
        f"* * * * * {prefix} heartbeat >/dev/null 2>&1",
        f"0 2 * * * {prefix} backup >/dev/null 2>&1",
        f"30 3 * * 0 {prefix} restore-check >/dev/null 2>&1", END])
    return existing.rstrip() + ("\n\n" if existing.strip() else "") + block + "\n"


def install_cron(root):
    previous = subprocess.run(["crontab", "-l"], capture_output=True, text=True)
    if previous.returncode not in (0, 1):
        raise OperationError("cannot read current user crontab")
    if previous.returncode == 1 and previous.stderr and "no crontab" not in previous.stderr.lower():
        raise OperationError("crontab -l failed; refusing to overwrite")
    saved = root / "monitoring" / "crontab-before-install.txt"
    if not saved.exists():
        saved.write_text(previous.stdout, encoding="utf-8")
    payload = cron_text(previous.stdout, root).encode()
    completed = subprocess.run(["crontab", "-"], input=payload, capture_output=True)
    if completed.returncode:
        raise OperationError("failed to install user crontab")
    return {"installed": True, "user_cron": True, "timezone": "VM local timezone",
            "heartbeat": "every minute", "backup": "02:00 daily", "restore_check": "Sunday 03:30"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("/opt/latesteventschool"))
    sub = parser.add_subparsers(dest="action", required=True)
    p = sub.add_parser("backup")
    p.add_argument("--retention-days", type=int, choices=range(1, 366), default=7)
    p = sub.add_parser("restore-check")
    p.add_argument("--backup", type=Path)
    p = sub.add_parser("heartbeat")
    p.add_argument("--health-url", default="http://127.0.0.1:8080/actuator/health")
    p.add_argument("--ping-host")
    sub.add_parser("install-cron")
    sub.add_parser("status")
    args = parser.parse_args()
    os.umask(0o077)
    root = args.root.resolve()
    (root / "monitoring").mkdir(mode=0o700, parents=True, exist_ok=True)
    handler = RotatingFileHandler(root / "monitoring" / "maintenance.log", maxBytes=2_000_000,
                                  backupCount=3, encoding="utf-8")
    handler.setFormatter(logging.Formatter("%(asctime)s %(levelname)s %(message)s"))
    LOG.addHandler(handler)
    LOG.setLevel(logging.INFO)
    try:
        if args.action == "backup":
            result = backup(root, args.retention_days)
        elif args.action == "restore-check":
            result = restore_check(root, args.backup)
        elif args.action == "heartbeat":
            result = heartbeat(root, args.health_url, args.ping_host)
        elif args.action == "install-cron":
            result = install_cron(root)
        else:
            result = {p.stem: json.loads(p.read_text()) for p in (root / "monitoring").glob("*.json")}
        if args.action in ("backup", "restore-check"):
            (root / "monitoring" / (args.action + "-error.json")).unlink(missing_ok=True)
        print(json.dumps(result, ensure_ascii=False))
        return 1 if args.action == "heartbeat" and not result["healthy"] else 0
    except (OSError, ValueError, OperationError, subprocess.TimeoutExpired) as exc:
        LOG.error("%s failed: %s", args.action, exc)
        if args.action in ("backup", "restore-check"):
            atomic_json(root / "monitoring" / (args.action + "-error.json"),
                        {"checked_at": now(), "action": args.action, "error": str(exc)})
        print(json.dumps({"action": args.action, "error": str(exc)}), file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
