"""Bootstrap ignored local dev secrets (ops/secrets/local.env) and optional archive import."""

import argparse
import os
from pathlib import Path
import secrets
import subprocess
import sys
import uuid

from foundation import ROOT, TOOLCHAINS


def ensure_local_env():
    target = ROOT / "ops/secrets/local.env"
    if not target.resolve().is_relative_to(ROOT.resolve()):
        raise SystemExit("Secret destination outside workspace")
    if target.exists():
        print("ops/secrets/local.env already exists; keeping existing local credentials.")
        return target
    target.parent.mkdir(parents=True, exist_ok=True)
    db_pass = secrets.token_urlsafe(32)
    redis_pass = secrets.token_urlsafe(32)
    hmac_secret = secrets.token_urlsafe(32)
    lines = [
        "# Auto-generated local-only credentials (gitignored). Do not commit.",
        "POSTGRES_USER=sgunotice",
        "POSTGRES_DB=sgunotice",
        f"POSTGRES_PASSWORD={db_pass}",
        "DB_URL=jdbc:postgresql://postgres:5432/sgunotice",
        "DB_USERNAME=sgunotice",
        f"DB_PASSWORD={db_pass}",
        f"APP_CACHE_PASSWORD={redis_pass}",
        f"APP_CURSOR_HMAC_SECRET={hmac_secret}",
    ]
    fd = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as stream:
        stream.write("\n".join(lines) + "\n")
    print("Created ops/secrets/local.env (gitignored). Passwords were not printed.")
    return target


def import_sample_archive():
    env_file = ROOT / "ops/secrets/local.env"
    jar = ROOT / "backend/target/latesteventschool-backend.jar"
    archive = ROOT / "experiments/facebook_archive.json"
    if not env_file.is_file():
        raise SystemExit("Run `python -B ops/local/dev_init.py` first.")
    if not jar.is_file():
        raise SystemExit("Missing backend/target/latesteventschool-backend.jar; build Maven first.")
    if not archive.is_file():
        raise SystemExit("Missing experiments/facebook_archive.json.")
    user = f"{os.getuid()}:{os.getgid()}" if os.name == "posix" and os.getuid() != 0 else "65534:65534"
    cmd = [
        "docker", "run", "--rm",
        "--network", "latestevent-dev_internal",
        "--read-only", "--user", user, "--cap-drop", "ALL",
        "--security-opt", "no-new-privileges",
        "--memory", "768m", "--cpus", "2", "--pids-limit", "128",
        "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777",
        "--env-file", str(env_file),
        "--mount", f"type=bind,source={jar.resolve()},target=/app/backend.jar,readonly",
        "--mount", f"type=bind,source={archive.resolve()},target=/data/facebook_archive.json,readonly",
        "--entrypoint", "java", TOOLCHAINS["images"]["maven"],
        "-jar", "/app/backend.jar",
        "--spring.profiles.active=prod,data",
        "--spring.main.web-application-type=none",
        "--app.archive-import.enabled=true",
        "--app.archive-import.archive-path=/data/facebook_archive.json",
        "--app.archive-import.allowed-base-dir=/data",
        "--app.archive-import.dry-run=false",
    ]
    result = subprocess.run(cmd, cwd=ROOT, check=False)
    return result.returncode


def configure_known_sources():
    """Local operator data repair: scope the two confirmed imported Pages, never enable them."""
    faculty_id=uuid.uuid4()
    sql=f"""
BEGIN;
SET LOCAL lock_timeout='10s';
SELECT pg_advisory_xact_lock(60949,1);
INSERT INTO faculties(id,faculty_key,name) VALUES('{faculty_id}','sgu-cntt','Công nghệ thông tin')
ON CONFLICT(faculty_key) DO NOTHING;
WITH changed AS (
  UPDATE sources s SET university_wide=true,config_version=config_version+1
  WHERE kind='FACEBOOK_PAGE' AND lower(rtrim(url,'/')) IN
    ('https://www.facebook.com/truongdaihocsaigon.sgu','https://web.facebook.com/truongdaihocsaigon.sgu')
    AND NOT university_wide AND NOT EXISTS(SELECT 1 FROM source_faculties sf WHERE sf.source_id=s.id)
  RETURNING id
)
INSERT INTO admin_audit_events(id,actor,action,resource_id,detail_code)
SELECT gen_random_uuid(),'local-operator','CONFIGURE_LOCAL_SOURCE',id,'AUDIENCE_CONFIGURED' FROM changed;
WITH bindings AS (
  INSERT INTO source_faculties(source_id,faculty_id)
  SELECT s.id,f.id FROM sources s CROSS JOIN faculties f
  WHERE f.faculty_key='sgu-cntt' AND s.kind='FACEBOOK_PAGE'
    AND lower(rtrim(s.url,'/')) IN
      ('https://www.facebook.com/tuoitrekhoacongnghethongtinsgu','https://web.facebook.com/tuoitrekhoacongnghethongtinsgu')
    AND NOT s.university_wide AND NOT EXISTS(SELECT 1 FROM source_faculties sf WHERE sf.source_id=s.id)
  ON CONFLICT DO NOTHING RETURNING source_id
), changed AS (
  UPDATE sources s SET config_version=config_version+1 FROM bindings b WHERE s.id=b.source_id RETURNING s.id
)
INSERT INTO admin_audit_events(id,actor,action,resource_id,detail_code)
SELECT gen_random_uuid(),'local-operator','CONFIGURE_LOCAL_SOURCE',id,'AUDIENCE_CONFIGURED' FROM changed;
COMMIT;
SELECT faculty_key,name FROM faculties WHERE faculty_key='sgu-cntt';
SELECT name,university_wide,enabled,validated_at IS NOT NULL AS validated,
  (SELECT count(*) FROM source_faculties sf WHERE sf.source_id=s.id) AS faculty_count FROM sources s ORDER BY name;
"""
    command=['docker','exec','-i','latestevent-dev-postgres-1','sh','-c','exec psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1']
    result=subprocess.run(command,input=sql.encode('utf-8'),capture_output=True,timeout=30)
    print(result.stdout.decode('utf-8','replace'))
    if result.returncode:
        print('Local audience configuration failed; transaction rolled back where applicable.',file=sys.stderr)
    return result.returncode


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--import-sample",
        action="store_true",
        help="Import 48 archived posts from experiments/facebook_archive.json into running latestevent-dev PostgreSQL (idempotent, 0 outbox).",
    )
    parser.add_argument('--configure-known-sources',action='store_true',help='Scope the confirmed SGU/CNTT imported Pages in the local dev DB; preserve existing scopes, posts, validation and enabled flags.')
    args = parser.parse_args()
    ensure_local_env()
    if args.import_sample:
        result=import_sample_archive()
        if result:raise SystemExit(result)
    if args.configure_known_sources:
        raise SystemExit(configure_known_sources())


if __name__ == "__main__":
    raise SystemExit(main())
