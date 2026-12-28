"""Host-side controller for reviewed, resource-limited repository trials in Docker."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import subprocess
import time
import uuid


ROOT = Path(__file__).resolve().parent
PAGES = ["TruongDaihocSaiGon.SGU", "TuoitrekhoaCongngheThongtinSGU"]
IMAGES = {"mohdtalal3": "latestevent-fb-http:20261228", "pb2106": "latestevent-fb-legacy:20261228", "kevinzg": "latestevent-fb-legacy:20261228"}


def checked_snapshot(kind):
    approval = json.loads((ROOT / "runtime_approval.json").read_text(encoding="utf-8"))
    record = approval["repositories"][kind]
    if record.get("approved_for_restricted_trial") is not True:
        raise ValueError("Repository is not manually approved for this restricted trial")
    inventory = json.loads((ROOT / "source_audit_inventory.json").read_text(encoding="utf-8"))
    snapshot = next(row for row in inventory["repositories"] if row["repository"] == record["repository"])
    if snapshot["commit"] != record["commit"]:
        raise ValueError("Approved commit does not match snapshot")
    path = Path(snapshot["snapshot_path"]).resolve()
    if not path.is_relative_to((ROOT / "quarantine").resolve()):
        raise ValueError("Snapshot is outside quarantine")
    for entry in snapshot["inventory"]:
        if entry["status"] == "text_staged_for_review_only":
            file = path.joinpath(*Path(entry["path"]).parts)
            if hashlib.sha256(file.read_bytes()).hexdigest() != entry["sha256"]:
                raise ValueError("Source changed after audit")
    return path, record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kind", choices=sorted(IMAGES), required=True)
    parser.add_argument("--page", choices=PAGES, action="append")
    parser.add_argument("--limit", type=int, choices=[3, 10], default=3)
    args = parser.parse_args()
    snapshot, approval = checked_snapshot(args.kind)
    output = ROOT / "runtime"
    output.mkdir(exist_ok=True)
    record_file = ROOT / "runtime_results.json"
    previous = json.loads(record_file.read_text(encoding="utf-8")) if record_file.is_file() else {"trials": []}
    image = json.loads(subprocess.check_output(["docker", "image", "inspect", IMAGES[args.kind]], text=True, encoding="utf-8"))[0]
    for page in args.page or PAGES:
        name = "latestevent-fbtrial-" + uuid.uuid4().hex[:10]
        command = [
            "docker", "run", "--rm", "--name", name,
            "--read-only", "--user", "65534:65534", "--cap-drop", "ALL",
            "--security-opt", "no-new-privileges", "--pids-limit", "64",
            "--memory", "512m", "--cpus", "1", "--network", "bridge",
            "--tmpfs", "/tmp:rw,noexec,nosuid,size=128m,mode=1777",
            "--mount", f"type=bind,source={snapshot},target=/repo,readonly",
            "--mount", f"type=bind,source={ROOT / 'container_http_trial.py'},target=/harness/trial.py,readonly",
            "--env", "PYTHONDONTWRITEBYTECODE=1", "--env", "HOME=/tmp/home",
            image["Id"], "python", "-u", "/harness/trial.py", "--kind", args.kind, "--page", page, "--limit", str(args.limit),
        ]
        started = time.monotonic()
        trial = {"kind": args.kind, "repository": approval["repository"], "commit": approval["commit"],
                 "page": page, "image_id": image["Id"], "container": name,
                 "host_secrets_or_docker_socket_mounted": False, "source_mounted_readonly": True}
        print(f"Starting reviewed {args.kind} trial: {page}", flush=True)
        try:
            result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                    text=True, encoding="utf-8", errors="replace", timeout=85)
            log = result.stdout
            trial["container_exit_code"] = result.returncode
            line = next((line for line in reversed(log.splitlines()) if line.startswith("TRIAL_RESULT_JSON=")), None)
            if line:
                trial["result"] = json.loads(line.split("=", 1)[1])
            else:
                trial["result"] = {"result": "NO_STRUCTURED_RESULT", "post_count": None}
        except subprocess.TimeoutExpired as error:
            log = (error.stdout or b"").decode("utf-8", errors="replace") if isinstance(error.stdout, bytes) else (error.stdout or "")
            trial["result"] = {"result": "HOST_TIME_LIMIT", "post_count": None}
        finally:
            subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=15)
        trial["wall_seconds"] = round(time.monotonic() - started, 2)
        trial["finished_at_utc"] = datetime.now(timezone.utc).isoformat()
        (output / f"{name}.log").write_text(log, encoding="utf-8")
        trial["log_path"] = str(output / f"{name}.log")
        previous["trials"].append(trial)
        record_file.write_text(json.dumps(previous, ensure_ascii=False, indent=2), encoding="utf-8")
        print(json.dumps({"kind": args.kind, "page": page, "result": trial["result"].get("result"),
                          "post_count": trial["result"].get("post_count"), "seconds": trial["wall_seconds"],
                          "report": str(record_file)}, ensure_ascii=False), flush=True)


if __name__ == "__main__":
    main()
