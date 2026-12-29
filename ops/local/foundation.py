"""Run reviewed foundation tooling in narrow, non-root containers."""

import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import threading
import uuid

ROOT = Path(__file__).resolve().parents[2]
TOOLCHAINS = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))


def bind(relative, destination, readonly=False):
    source = (ROOT / relative).resolve()
    if not source.is_relative_to(ROOT):
        raise ValueError("Mount outside workspace")
    return ["--mount", f"type=bind,source={source},target={destination}" + (",readonly" if readonly else "")]


def base(name, network="none", memory="1536m"):
    user = f"{os.getuid()}:{os.getgid()}" if os.name == "posix" and os.getuid() != 0 else "65534:65534"
    return ["docker", "run", "--rm", "--name", name, "--read-only", "--user", user,
            "--cap-drop", "ALL", "--security-opt", "no-new-privileges", "--memory", memory,
            "--cpus", "2", "--pids-limit", "128", "--network", network,
            "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=256m,mode=1777"]


def java_command(name, action):
    for relative in (".cache/m2", ".cache/wrapper", "target", "backend/target", "crawler/target"):
        (ROOT / relative).mkdir(parents=True, exist_ok=True)
    online = action in {"java-resolve", "java-tooling-resolve", "java-build", "wrapper-bootstrap"}
    command = base(name, "bridge" if online else "none")
    # Jansi loads its reviewed native library here; the general /tmp stays noexec.
    command += ["--tmpfs", "/native:rw,exec,nosuid,nodev,size=32m,mode=1777"]
    command += bind("pom.xml", "/workspace/pom.xml", True)
    command += bind(".mvn", "/workspace/.mvn", True)
    command += bind("mvnw", "/workspace/mvnw", True)
    command += bind("contracts", "/workspace/contracts", True)
    command += bind("target", "/workspace/target")
    if action == "java-tooling-resolve":
        command += bind("research/m01/build-tools-pom.xml", "/workspace/build-tools-pom.xml", True)
    for module in ("backend", "crawler"):
        command += bind(module, "/workspace/" + module, action != "java-format")
        if action != "java-format":
            command += bind(module + "/target", "/workspace/" + module + "/target")
    command += bind(".cache/m2", "/cache/m2")
    command += bind(".cache/wrapper", "/cache/wrapper")
    command += ["--env", "HOME=/tmp/home", "--env", "MAVEN_CONFIG=/tmp/m2", "--env", "MAVEN_USER_HOME=/cache/wrapper",
                "--env", "MAVEN_OPTS=-Duser.home=/tmp/home -Djansi.tmpdir=/native", "--workdir", "/workspace"]
    goals = {"java-resolve": ["dependency:go-offline", "-DskipTests"],
             "java-tooling-resolve": ["-f", "/workspace/build-tools-pom.xml", "org.apache.maven.plugins:maven-dependency-plugin:3.11.0:resolve"],
             "java-format": ["spotless:apply"], "java-check": ["verify"], "java-build": ["verify"],
             "wrapper-bootstrap": ["--version"], "wrapper-check": ["--version"]}[action]
    # Wrapper check exercises the real checked-in wrapper; normal builds use the
    # same pinned Maven already present in the official builder image.
    if action.startswith("wrapper-"):
        command += ["--entrypoint", "sh", TOOLCHAINS["images"]["maven"], "/workspace/mvnw"]
    else:
        command += ["--entrypoint", "mvn", TOOLCHAINS["images"]["maven"]]
    command += ["-B", "-ntp", "-Dmaven.repo.local=/cache/m2"]
    if not online and not action.startswith("wrapper-"):
        command += ["-o"]
    return command + goals


def frontend_command(name, action):
    for relative in (".cache/npm", "frontend/node_modules", "frontend/node_modules/.vite-temp", "frontend/node_modules/.vite", "frontend/dist"):
        (ROOT / relative).mkdir(parents=True, exist_ok=True)
    online = action in {"frontend-lock", "frontend-audit", "frontend-install"}
    write_source = action in {"frontend-lock", "frontend-format", "frontend-install"}
    command = base(name, "bridge" if online else "none", "1024m")
    command += bind("frontend", "/workspace/frontend", not write_source)
    if not write_source:
        command += bind("frontend/node_modules", "/workspace/frontend/node_modules", True)
        command += ["--tmpfs", "/workspace/frontend/node_modules/.vite-temp:rw,noexec,nosuid,nodev,size=16m,mode=1777",
                    "--tmpfs", "/workspace/frontend/node_modules/.vite:rw,noexec,nosuid,nodev,size=64m,mode=1777"]
        command += bind("frontend/dist", "/workspace/frontend/dist")
    command += bind(".cache/npm", "/cache/npm")
    commands = {
        "frontend-lock": ["install", "--package-lock-only", "--ignore-scripts", "--audit=false"],
        "frontend-audit": ["audit", "--json"],
        "frontend-install": ["ci", "--ignore-scripts", "--audit=false"],
        "frontend-format": ["run", "format"],
        "frontend-check": ["run", "check"],
    }
    return command + ["--env", "HOME=/tmp", "--env", "XDG_DATA_HOME=/tmp/.local/share",
                      "--env", "XDG_CACHE_HOME=/tmp/.cache",
                      "--env", "npm_config_cache=/cache/npm", "--env", "VITE_CACHE_DIR=/tmp/vite-cache",
                      "--workdir", "/workspace/frontend",
                      "--entrypoint", "npm", TOOLCHAINS["images"]["node"]] + commands[action]


def run(action):
    name = "latestevent-m01-" + uuid.uuid4().hex[:10]
    command = java_command(name, action) if action.startswith(("java-", "wrapper-")) else frontend_command(name, action)
    log = ROOT / "research/m01" / (action + ".log")
    log.parent.mkdir(parents=True, exist_ok=True)
    try:
        with log.open("w", encoding="utf-8", newline="\n") as output:
            process = subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                       text=True, encoding="utf-8", errors="replace")
            watchdog = threading.Timer(900, process.kill)
            watchdog.daemon = True
            watchdog.start()
            try:
                for line in process.stdout:
                    output.write(line)
                    output.flush()
                    print(line, end="", flush=True)
                return process.wait(timeout=30)
            except BaseException:
                process.terminate()
                process.wait(timeout=15)
                raise
            finally:
                watchdog.cancel()
                process.stdout.close()
    finally:
        subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["java-resolve", "java-tooling-resolve", "java-format", "java-check", "java-build", "wrapper-bootstrap", "wrapper-check",
                        "frontend-lock", "frontend-audit", "frontend-install", "frontend-format", "frontend-check"])
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    raise SystemExit(run(args.action))


if __name__ == "__main__":
    main()
