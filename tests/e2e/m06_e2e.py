"""End-to-end M06 real-browser E2E: PG17 + packaged backend JAR + built frontend/dist + Chromium."""

from datetime import datetime, timedelta, timezone
import argparse
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import time
import uuid

ROOT = Path(__file__).resolve().parents[2]
TOOLS = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))


def call(args, timeout=120, input_bytes=None):
    result = subprocess.run(
        args,
        cwd=ROOT,
        input=input_bytes,
        capture_output=True,
        timeout=timeout,
    )
    stdout = result.stdout.decode("utf-8", errors="replace").strip()
    stderr = result.stderr.decode("utf-8", errors="replace").strip()
    if result.returncode:
        raise RuntimeError(stderr or stdout or f"Command exited {result.returncode}")
    return stdout


def mount(source, target, readonly=True):
    source = source.resolve()
    if not source.is_relative_to(ROOT):
        raise ValueError("E2E mount outside workspace")
    return [
        "--mount",
        f"type=bind,source={source},target={target}" + (",readonly" if readonly else ""),
    ]


def extract_json_line(output):
    for line in reversed(output.splitlines()):
        stripped = line.strip()
        if stripped.startswith("{") and stripped.endswith("}"):
            return json.loads(stripped)
    raise RuntimeError("No JSON summary found in E2E output:\n" + output[-3000:])


def hash_admin_password(jar, password, user):
    name = "latestevent-m06-hash-" + uuid.uuid4().hex[:8]
    cmd = [
        "docker", "run", "--rm", "-i", "--name", name, "--network", "none",
        "--read-only", "--user", user, "--cap-drop", "ALL",
        "--security-opt", "no-new-privileges", "--memory", "256m", "--cpus", "1",
        "--pids-limit", "64", "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=16m,mode=1777",
        *mount(jar, "/app/backend.jar", True),
        "--entrypoint", "java", TOOLS["images"]["maven"],
        "-Dloader.main=vn.sgunotice.cli.AdminPasswordHash",
        "-cp", "/app/backend.jar",
        "org.springframework.boot.loader.launch.PropertiesLauncher",
    ]
    hashed = call(cmd, timeout=45, input_bytes=password.encode("utf-8"))
    if not re.fullmatch(r"\{bcrypt\}\$2[aby]\$1[0-5]\$[./A-Za-z0-9]{53}", hashed):
        raise RuntimeError("Failed to generate valid BCrypt hash for ephemeral E2E admin")
    return hashed


def build_seed_sql():
    now = datetime(2026, 4, 15, 2, 0, 0, tzinfo=timezone.utc)
    fac_cntt = "11111111-1111-4111-8111-111111111111"
    fac_toan = "22222222-2222-4222-8222-222222222222"
    src_common = "33333333-3333-4333-8333-333333333331"
    src_cntt = "33333333-3333-4333-8333-333333333332"
    src_toan = "33333333-3333-4333-8333-333333333333"
    run_common = "55555555-5555-4555-8555-555555555551"
    run_cntt = "55555555-5555-4555-8555-555555555552"
    run_toan = "55555555-5555-4555-8555-555555555553"

    lines = [
        "BEGIN;",
        f"INSERT INTO faculties (id, faculty_key, name) VALUES ('{fac_cntt}', 'sgu-cntt', 'Khoa Công nghệ Thông tin');",
        f"INSERT INTO faculties (id, faculty_key, name) VALUES ('{fac_toan}', 'sgu-toan', 'Khoa Toán - Ứng dụng');",
        f"INSERT INTO sources (id, source_key, name, kind, url, university_wide, enabled, last_attempt_at, last_success_at, config_version) "
        f"VALUES ('{src_common}', 'sgu-common', 'Trường Đại học Sài Gòn', 'FACEBOOK_PAGE', 'https://www.facebook.com/TruongDaihocSaiGon.SGU', true, true, '{now.isoformat()}', '{now.isoformat()}', 1);",
        f"INSERT INTO sources (id, source_key, name, kind, url, university_wide, enabled, last_attempt_at, last_success_at, config_version) "
        f"VALUES ('{src_cntt}', 'sgu-cntt-fb', 'Khoa Công nghệ Thông tin SGU', 'FACEBOOK_PAGE', 'https://www.facebook.com/fit.sgu.edu.vn', false, true, '{now.isoformat()}', '{now.isoformat()}', 1);",
        f"INSERT INTO sources (id, source_key, name, kind, url, university_wide, enabled, last_attempt_at, last_success_at, config_version) "
        f"VALUES ('{src_toan}', 'sgu-toan-web', 'Khoa Toán - Ứng dụng SGU', 'WEBSITE', 'https://ctsv.sgu.edu.vn/', false, true, '{now.isoformat()}', '{(now - timedelta(hours=8)).isoformat()}', 1);",
        f"INSERT INTO source_faculties (source_id, faculty_id) VALUES ('{src_cntt}', '{fac_cntt}');",
        f"INSERT INTO source_faculties (source_id, faculty_id) VALUES ('{src_toan}', '{fac_toan}');",
        f"INSERT INTO crawl_runs (id, source_id, mode, status, started_at, finished_at, received_count, inserted_count, revised_count, warning_codes) "
        f"VALUES ('{run_common}', '{src_common}', 'SCHEDULED', 'SUCCESS', '{(now - timedelta(minutes=1)).isoformat()}', '{now.isoformat()}', 12, 12, 0, '[]'::jsonb);",
        f"INSERT INTO crawl_runs (id, source_id, mode, status, started_at, finished_at, received_count, inserted_count, revised_count, warning_codes) "
        f"VALUES ('{run_cntt}', '{src_cntt}', 'SCHEDULED', 'SUCCESS', '{(now - timedelta(minutes=1)).isoformat()}', '{now.isoformat()}', 11, 11, 0, '[]'::jsonb);",
        f"INSERT INTO crawl_runs (id, source_id, mode, status, started_at, finished_at, received_count, inserted_count, revised_count, warning_codes, error_code) "
        f"VALUES ('{run_toan}', '{src_toan}', 'SCHEDULED', 'FAILED', '{(now - timedelta(minutes=1)).isoformat()}', '{now.isoformat()}', 0, 0, 0, '[\"FETCH_TIMEOUT\"]'::jsonb, 'FETCH_TIMEOUT');",
    ]

    def add_post(idx, source_id, title, content, url, published, first_seen, state, precision):
        ann_id = f"44444444-4444-4444-8444-{idx:012d}"
        pub_sql = f"'{published.isoformat()}'" if published else "NULL"
        t_sql = f"'{title}'" if title is not None else "NULL"
        content_hash = f"{idx:064x}"
        lines.append(
            "INSERT INTO announcements "
            "(id, source_id, external_id, canonical_url, title, content_text, media_references, content_state, content_hash, published_at, first_seen_at, last_seen_at, publication_precision) "
            f"VALUES ('{ann_id}', '{source_id}', 'ext-{idx}', '{url}', {t_sql}, '{content}', '[]'::jsonb, '{state}', '{content_hash}', {pub_sql}, '{first_seen.isoformat()}', '{first_seen.isoformat()}', '{precision}');"
        )

    # 12 common posts + 11 CNTT posts = 23 items for default view (page 1 = 20, page 2 = 3)
    add_post(
        1, src_common, "Thông báo toàn trường mới nhất",
        "Sinh viên toàn trường xem kế hoạch học kỳ mới trên cổng thông tin.",
        "https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/1001",
        now - timedelta(minutes=10), now - timedelta(minutes=5), "PRESENT", "SECOND",
    )
    add_post(
        2, src_cntt, "Thông báo riêng Khoa CNTT về đồ án tốt nghiệp",
        "Sinh viên Khoa CNTT nộp đề cương đồ án trước ngày quy định.",
        "https://www.facebook.com/fit.sgu.edu.vn/posts/2001",
        now - timedelta(minutes=20), now - timedelta(minutes=15), "PRESENT", "SECOND",
    )
    add_post(
        3, src_common, "Kế hoạch đánh giá điểm rèn luyện ngày 15/04",
        "",
        "https://ctsv.sgu.edu.vn/diem-ren-luyen-15-04",
        datetime(2026, 4, 15, 0, 0, 0, tzinfo=timezone.utc), now - timedelta(minutes=30), "UNAVAILABLE", "DAY",
    )
    add_post(
        4, src_cntt, None, "",
        "https://www.facebook.com/fit.sgu.edu.vn/posts/2002",
        None, now - timedelta(minutes=40), "NO_CAPTION", "UNKNOWN",
    )
    for i in range(5, 15):
        add_post(
            i, src_common, f"Thông báo toàn trường số {i}",
            f"Trích đoạn thông báo chung số {i} dành cho sinh viên SGU.",
            f"https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/{1000 + i}",
            now - timedelta(hours=i), now - timedelta(hours=i), "PRESENT", "SECOND",
        )
    for i in range(15, 24):
        add_post(
            i, src_cntt, f"Thông báo CNTT số {i}",
            f"Trích đoạn thông báo riêng Khoa Công nghệ Thông tin số {i}.",
            f"https://www.facebook.com/fit.sgu.edu.vn/posts/{2000 + i}",
            now - timedelta(hours=i), now - timedelta(hours=i), "PRESENT", "SECOND",
        )
    # 2 posts exclusive to Khoa Toán - Ứng dụng (must NOT show in default CNTT view, MUST show when checked)
    add_post(
        24, src_toan, "Thông báo riêng Khoa Toán về Olympic Toán học",
        "Đăng ký đội tuyển Olympic Toán học sinh viên năm 2026.",
        "https://ctsv.sgu.edu.vn/khoa-toan-olympic",
        now - timedelta(minutes=5), now - timedelta(minutes=3), "PRESENT", "SECOND",
    )
    add_post(
        25, src_toan, "Thông báo lịch seminar Khoa Toán",
        "Lịch sinh hoạt học thuật của bộ môn Toán Ứng dụng.",
        "https://ctsv.sgu.edu.vn/khoa-toan-seminar",
        now - timedelta(hours=2), now - timedelta(hours=2), "PRESENT", "SECOND",
    )
    lines.append("UPDATE announcements SET content_text=content_text || ' Tham gia duoc cong DRL.' WHERE external_id='ext-1';")
    lines.append("COMMIT;")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--backend-jar', default='backend/target/latesteventschool-backend.jar', help='Reviewed build artifact inside this workspace; permits staged E2E without replacing the running local JAR.')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    report_path = ROOT / "tests/reports/m06-e2e.json"
    report_path.parent.mkdir(parents=True, exist_ok=True)
    checked_at = datetime.now(timezone.utc).isoformat()
    report = {
        "checked_at": checked_at,
        "checks_passed": False,
        "status": "started",
        "public_host_ports": False,
        "playwright_image": TOOLS["images"]["playwright"],
    }
    report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    jar = (ROOT / args.backend_jar).resolve()
    if not jar.is_relative_to(ROOT.resolve()):
        raise SystemExit('Backend artifact must stay inside the workspace')
    dist = ROOT / "frontend/dist"
    proxy_script = ROOT / "tests/e2e/static-proxy.mjs"
    e2e_script = ROOT / "tests/e2e/m06-e2e.mjs"
    if not jar.is_file():
        raise SystemExit("Build backend JAR before running M06 E2E")
    if not (dist / "index.html").is_file():
        raise SystemExit("Build frontend/dist before running M06 E2E")

    token = uuid.uuid4().hex[:10]
    network = "latestevent-m06-net-" + token
    db = "latestevent-m06-db-" + token
    backend = "latestevent-m06-be-" + token
    frontend = "latestevent-m06-fe-" + token
    browser = "latestevent-m06-pw-" + token
    db_password = secrets.token_urlsafe(32)
    hmac_secret = secrets.token_urlsafe(32)
    admin_user = "e2e-admin"
    admin_pass = "E2ePass_" + secrets.token_hex(12)
    user = f"{os.getuid()}:{os.getgid()}" if os.name == "posix" and os.getuid() != 0 else "65534:65534"
    admin_hash = hash_admin_password(jar, admin_pass, user)
    created = False

    try:
        call(["docker", "network", "create", "--internal", network])
        created = True

        # 1. Disposable PostgreSQL 17
        call([
            "docker", "run", "-d", "--name", db, "--network", network, "--network-alias", "database",
            "--read-only", "--user", "999:999", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "512m", "--cpus", "2", "--pids-limit", "128",
            "--tmpfs", "/var/lib/postgresql/data:rw,noexec,nosuid,size=256m,uid=999,gid=999,mode=0700",
            "--tmpfs", "/var/run/postgresql:rw,nosuid,size=16m,uid=999,gid=999,mode=0770",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=16m,mode=1777",
            "--env", "POSTGRES_USER=m06_e2e", "--env", "POSTGRES_DB=m06_e2e",
            "--env", "POSTGRES_PASSWORD=" + db_password,
            TOOLS["images"]["postgresql"],
        ])
        for _ in range(60):
            ready = subprocess.run(
                ["docker", "exec", db, "pg_isready", "-U", "m06_e2e", "-d", "m06_e2e"],
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=10,
            )
            if ready.returncode == 0:
                break
            time.sleep(0.5)
        else:
            raise RuntimeError("Disposable PostgreSQL did not become ready")

        # 2. Packaged Spring Boot backend (runs Flyway V1..V4 automatically)
        call([
            "docker", "run", "-d", "--name", backend, "--network", network, "--network-alias", "backend",
            "--read-only", "--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "768m", "--cpus", "2", "--pids-limit", "128",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777",
            *mount(jar, "/app/backend.jar", True),
            "--env", "SERVER_ADDRESS=0.0.0.0",
            "--env", "DB_URL=jdbc:postgresql://database:5432/m06_e2e",
            "--env", "DB_USERNAME=m06_e2e",
            "--env", "DB_PASSWORD=" + db_password,
            "--env", "APP_CURSOR_HMAC_SECRET=" + hmac_secret,
            "--env", "APP_ADMIN_ENABLED=true",
            "--env", "APP_ADMIN_USERNAME=" + admin_user,
            "--env", "APP_ADMIN_PASSWORD_HASH=" + admin_hash,
            "--env", "APP_ADMIN_COOKIE_SECURE=false",
            "--env", "APP_TELEGRAM_ENABLED=false",
            "--entrypoint", "java", TOOLS["images"]["maven"],
            "-jar", "/app/backend.jar",
            "--spring.profiles.active=prod,data",
        ])

        # Wait for the additive V5 DRL schema before seeding; keep existing migrations untouched.
        for _ in range(90):
            check = subprocess.run(
                ["docker", "exec", db, "psql", "-U", "m06_e2e", "-d", "m06_e2e", "-tAc",
                 "SELECT count(*) FROM information_schema.columns WHERE table_schema='public' AND table_name='announcements' AND column_name='has_drl'"],
                capture_output=True, text=True, timeout=10,
            )
            if check.returncode == 0 and check.stdout.strip() == "1":
                break
            time.sleep(0.5)
        else:
            raise RuntimeError("Backend did not finish Flyway V5 migration in time")

        # 3. Seed deterministic faculties, sources, and 25 announcements
        seed_sql = build_seed_sql()
        call(
            ["docker", "exec", "-i", db, "psql", "-v", "ON_ERROR_STOP=1", "-U", "m06_e2e", "-d", "m06_e2e"],
            input_bytes=seed_sql.encode("utf-8"),
        )

        # 4. Static SPA + reverse proxy serving built frontend/dist
        call([
            "docker", "run", "-d", "--name", frontend, "--network", network, "--network-alias", "frontend",
            "--read-only", "--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--memory", "256m", "--cpus", "1", "--pids-limit", "64",
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=32m,mode=1777",
            *mount(dist, "/dist", True),
            *mount(proxy_script, "/app/static-proxy.mjs", True),
            "--env", "DIST_DIR=/dist",
            "--env", "BACKEND_ORIGIN=http://backend:8080",
            "--env", "PORT=4173",
            "--entrypoint", "node", TOOLS["images"]["node"],
            "/app/static-proxy.mjs",
        ])

        # 5. Real Chromium browser container running M06 E2E suite
        output = call([
            "docker", "run", "--rm", "--name", browser, "--network", network,
            "--read-only", "--user", "1001:1001", "--cap-drop", "ALL",
            "--security-opt", "no-new-privileges",
            "--memory", "1536m", "--cpus", "2", "--pids-limit", "256",
            "--shm-size", "256m",
            "--tmpfs", "/tmp:rw,nosuid,nodev,size=256m,mode=1777",
            "--tmpfs", "/home/pwuser:rw,nosuid,nodev,size=64m,uid=1001,gid=1001,mode=0700",
            *mount(e2e_script, "/checks/m06-e2e.mjs", True),
            "--env", "HOME=/home/pwuser",
            "--env", "XDG_CONFIG_HOME=/tmp/.config",
            "--env", "XDG_CACHE_HOME=/tmp/.cache",
            "--env", "FRONTEND_BASE_URL=http://frontend:4173",
            "--env", "E2E_ADMIN_USERNAME=" + admin_user,
            "--env", "E2E_ADMIN_PASSWORD=" + admin_pass,
            "--entrypoint", "node", TOOLS["images"]["playwright"],
            "/checks/m06-e2e.mjs",
        ], timeout=180)

        e2e_summary = extract_json_line(output)
        report.update({"checks_passed": True, "status": "passed", "e2e": e2e_summary})
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report, indent=2))
        return 0
    except Exception as error:
        safe_error = (
            str(error)
            .replace(db_password, "[redacted]")
            .replace(hmac_secret, "[redacted]")
            .replace(admin_pass, "[redacted]")
            .replace(admin_hash, "[redacted]")
        )
        report.update({"checks_passed": False, "status": "failed", "error": safe_error})
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        for cname in (frontend, backend, db):
            logs = subprocess.run(
                ["docker", "logs", "--tail", "40", cname],
                capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15,
            )
            if logs.stdout or logs.stderr:
                cleaned = (
                    (logs.stdout + logs.stderr)
                    .replace(db_password, "[redacted]")
                    .replace(hmac_secret, "[redacted]")
                    .replace(admin_pass, "[redacted]")
                    .replace(admin_hash, "[redacted]")
                )
                print(f"--- {cname} ---\n{cleaned}")
        print(safe_error, file=sys.stderr)
        return 1
    finally:
        for cname in (browser, frontend, backend, db):
            subprocess.run(["docker", "rm", "-f", cname], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        if created:
            subprocess.run(["docker", "network", "rm", network], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)


if __name__ == "__main__":
    raise SystemExit(main())
