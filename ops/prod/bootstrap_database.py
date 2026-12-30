#!/usr/bin/env python3
"""Import a reviewed dump into an empty M08 VM only, with a verified pre-import backup."""
import argparse
import json
from pathlib import Path
import sys
import time
import urllib.request

import maintenance as ops


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("/opt/latesteventschool"))
    parser.add_argument("--dump", type=Path, required=True)
    parser.add_argument("--sha256", required=True)
    parser.add_argument("--public-url", required=True)
    parser.add_argument("--expected-posts", type=int, required=True)
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    root, path = args.root.resolve(), args.dump.resolve()
    if path.parent != root / "imports" or not path.is_file() or ops.digest(path) != args.sha256:
        raise ops.OperationError("import location or checksum mismatch")
    if not args.public_url.startswith("https://") or any(c.isspace() for c in args.public_url):
        raise ops.OperationError("public URL must be HTTPS with no whitespace")
    before = ops.db_counts(root)
    business = ops.pg(root, 'exec psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Atqc "$1"',
                     "select (select count(*) from notification_subscriptions) + (select count(*) from user_feedback)")
    if any(before[key] for key in ("announcements", "sources", "faculties")) or int(business) != 0:
        raise ops.OperationError("target is not empty; use an explicit migration plan instead")
    with path.open("rb") as stream:
        ops.pg(root, "exec pg_restore --list", stdin=stream)
    if not args.apply:
        print(json.dumps({"dry_run": True, "target": before, "checksum_verified": True}))
        return 0
    previous = ops.backup(root)
    old = root / "backups" / previous["file"]
    ops.compose(root, "stop", "-t", "30", "backend")
    restored = False
    try:
        with path.open("rb") as stream:
            ops.pg(root, 'exec pg_restore --clean --if-exists --single-transaction --exit-on-error --no-owner --no-privileges -U "$POSTGRES_USER" -d "$POSTGRES_DB"',
                   stdin=stream, timeout=300)
        # Runtime DB settings override .env, so pause dispatch before the first app restart.
        # Keep encrypted credentials/subscriptions intact; only pause automatic delivery.
        ops.pg(root, 'exec psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "$1"',
               "insert into runtime_integration_settings(setting_key,value_text,is_secret,updated_by) "
               "values ('telegram.dispatcher_enabled','false',false,'m08-bootstrap') "
               "on conflict(setting_key) do update set value_text='false',updated_by='m08-bootstrap',updated_at=now()")
        # Parameterize through psql variables rather than embedding a URL in SQL.
        sql = "insert into runtime_integration_settings(setting_key,value_text,is_secret,updated_by) " \
              "values ('mail.public_base_url', :'base_url', false, 'm08-bootstrap') " \
              "on conflict(setting_key) do update set value_text=excluded.value_text,updated_at=now();"
        import tempfile
        with tempfile.TemporaryFile() as sql_file:
            sql_file.write(sql.encode())
            sql_file.seek(0)
            ops.pg(root, 'exec psql -v ON_ERROR_STOP=1 -v base_url="$1" -U "$POSTGRES_USER" -d "$POSTGRES_DB"',
                   args.public_url.rstrip("/"), stdin=sql_file)
        counts = ops.db_counts(root)
        if counts["announcements"] != args.expected_posts:
            raise ops.OperationError("unexpected imported post count")
        restored = True
    finally:
        if not restored:
            with old.open("rb") as stream:
                ops.pg(root, 'exec pg_restore --clean --if-exists --single-transaction --exit-on-error --no-owner --no-privileges -U "$POSTGRES_USER" -d "$POSTGRES_DB"',
                       stdin=stream, timeout=300)
        ops.compose(root, "start", "backend")
    for _ in range(60):
        try:
            with urllib.request.urlopen("http://127.0.0.1:8080/actuator/health", timeout=3) as response:
                if json.load(response).get("status") == "UP":
                    break
        except (OSError, ValueError):
            pass
        time.sleep(1)
    else:
        raise ops.OperationError("backend did not become healthy after import")
    report = {"checked_at": ops.now(), "checksum_verified": True, "before": before,
              "after": counts, "pre_import_backup": previous["file"],
              "automatic_notification_dispatch": "paused until explicit enablement",
              "health": "UP"}
    ops.atomic_json(root / "monitoring" / "bootstrap.json", report)
    print(json.dumps(report))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, ops.OperationError) as exc:
        print(str(exc), file=sys.stderr)
        raise SystemExit(1)
