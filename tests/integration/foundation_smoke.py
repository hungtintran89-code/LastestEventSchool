"""Boot FE/BE on a temporary internal network, with no public host ports."""

import json
from datetime import datetime, timezone
import os
from pathlib import Path
import subprocess
import sys
import uuid

ROOT = Path(__file__).resolve().parents[2]
TOOLS = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))


def call(args, timeout=30):
    result = subprocess.run(args, cwd=ROOT, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    if result.returncode:
        raise RuntimeError(result.stderr or result.stdout)
    return result.stdout.strip()


def mount(source, target, readonly=True):
    source = source.resolve()
    if not source.is_relative_to(ROOT):
        raise ValueError("Smoke mount outside workspace")
    return ["--mount", f"type=bind,source={source},target={target}" + (",readonly" if readonly else "")]


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    report_path = ROOT / "tests/reports/foundation-smoke.json"
    report_path.parent.mkdir(parents=True, exist_ok=True)
    checked_at = datetime.now(timezone.utc).isoformat()
    report_path.write_text(json.dumps({"checks_passed": False, "status": "started", "checked_at": checked_at}) + "\n", encoding="utf-8")
    token = uuid.uuid4().hex[:10]
    network = "latestevent-m01-net-" + token
    backend, frontend = "latestevent-m01-be-" + token, "latestevent-m01-fe-" + token
    names = [backend, frontend]
    jar = ROOT / "backend/target/latesteventschool-backend.jar"
    if not jar.is_file():
        raise SystemExit("Build the Maven reactor before running smoke integration")
    created = False
    try:
        call(["docker", "network", "create", "--internal", network])
        created = True
        def common(name, alias):
            user = f"{os.getuid()}:{os.getgid()}" if os.name == "posix" and os.getuid() != 0 else "65534:65534"
            return ["docker", "run", "-d", "--name", name, "--network", network, "--network-alias", alias,
                    "--read-only", "--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
                    "--memory", "768m", "--cpus", "2", "--pids-limit", "128",
                    "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m,mode=1777"]
        command = common(backend, "backend") + mount(jar, "/app/backend.jar")
        command += ["--env", "SERVER_ADDRESS=0.0.0.0", "--entrypoint", "java", TOOLS["images"]["maven"],
                    "-jar", "/app/backend.jar", "--spring.profiles.active=prod,foundation"]
        call(command)
        for mountpoint in ("frontend/node_modules/.vite-temp", "frontend/node_modules/.vite"):
            (ROOT / mountpoint).mkdir(parents=True, exist_ok=True)
        command = common(frontend, "frontend") + mount(ROOT / "frontend", "/app")
        command += mount(ROOT / "frontend/node_modules", "/app/node_modules", True)
        command += ["--tmpfs", "/app/node_modules/.vite-temp:rw,noexec,nosuid,nodev,size=16m,mode=1777",
                    "--tmpfs", "/app/node_modules/.vite:rw,noexec,nosuid,nodev,size=64m,mode=1777"]
        command += mount(ROOT / "tests/integration/foundation-probe.mjs", "/checks/probe.mjs")
        command += ["--env", "BACKEND_PROXY_TARGET=http://backend:8080", "--env", "VITE_CACHE_DIR=/tmp/vite-cache",
                    "--workdir", "/app", "--entrypoint", "node",
                    TOOLS["images"]["node"], "node_modules/vite/bin/vite.js", "--host", "0.0.0.0", "--port", "5173", "--strictPort"]
        call(command)
        output = call(["docker", "exec", frontend, "node", "/checks/probe.mjs"], timeout=150)
        report = json.loads(output)
        report["checked_at"] = checked_at
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report, indent=2))
    except Exception as error:
        report_path.write_text(json.dumps({"checks_passed": False, "status": "failed", "checked_at": checked_at,
                                         "error": str(error)}, indent=2) + "\n", encoding="utf-8")
        for name in names:
            logs = subprocess.run(["docker", "logs", "--tail", "60", name], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15)
            print(logs.stdout + logs.stderr)
        raise
    finally:
        for name in names:
            subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)
        if created:
            subprocess.run(["docker", "network", "rm", network], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)


if __name__ == "__main__":
    main()
