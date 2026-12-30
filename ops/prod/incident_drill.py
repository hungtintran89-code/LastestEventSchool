#!/usr/bin/env python3
"""Bounded Redis fail-open and synthetic local-alert drills on the authorized VM."""
import argparse
import json
from pathlib import Path
import subprocess
import time
import urllib.request

import maintenance as ops

ROOT = Path("/opt/latesteventschool")


def feed():
    began = time.monotonic()
    with urllib.request.urlopen("http://127.0.0.1/api/v1/announcements?limit=3", timeout=20) as response:
        payload = json.load(response)
        return {"status": response.status, "items": len(payload["items"]),
                "duration_s": round(time.monotonic() - began, 3)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="actually stop/start Redis and test local alerts")
    if not parser.parse_args().apply:
        print(json.dumps({"dry_run": True, "steps": ["read feed", "stop Redis", "read feed fail-open",
                         "start Redis", "three synthetic failed probes", "normal recovery probe"]}))
        return 0
    report = {"checked_at": ops.now(), "before": feed()}
    try:
        ops.compose(ROOT, "stop", "-t", "10", "redis")
        report["redis_down"] = feed()
    finally:
        ops.compose(ROOT, "start", "redis")
    for _ in range(30):
        status = subprocess.run(["docker", "inspect", "--format", "{{.State.Health.Status}}",
                                 "latestevent-prod-redis-1"], capture_output=True, text=True, timeout=5)
        if status.stdout.strip() == "healthy":
            break
        time.sleep(1)
    else:
        raise RuntimeError("Redis did not recover")
    report["after"] = feed()
    report["redis_healthy_after"] = True
    # The application remains running: point only the maintenance probe at an unused local port.
    baseline = ops.heartbeat(ROOT, "http://127.0.0.1:8080/actuator/health")
    if not baseline["healthy"]:
        raise RuntimeError("Cannot begin synthetic probe drill on an unhealthy baseline")
    try:
        for _ in range(3):
            probe = ops.heartbeat(ROOT, "http://127.0.0.1:9/actuator/health")
        report["synthetic_probe_alert"] = {"alert": probe["alert"],
                                         "failures": probe["consecutive_failures"]}
    finally:
        recovered = ops.heartbeat(ROOT, "http://127.0.0.1:8080/actuator/health")
    report["probe_recovered"] = recovered["healthy"] and not recovered["alert"]
    report["checks_passed"] = (report["redis_down"]["status"] == 200 and probe["alert"]
                              and report["after"]["items"] == 3 and report["probe_recovered"])
    ops.atomic_json(ROOT / "monitoring" / "incident-drill.json", report)
    print(json.dumps(report))
    return 0 if report["checks_passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
