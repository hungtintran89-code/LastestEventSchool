"""Explicit bounded live sample: reviewed JAR only, no DB, cookies, tokens or persistent container."""

import argparse
from datetime import datetime, timezone, timedelta
from html import escape
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import uuid

ROOT = Path(__file__).resolve().parents[2]
KEYS = ("TruongDaihocSaiGon.SGU", "TuoitrekhoaCongngheThongtinSGU", "sgu-fit", "sgu-ctsv")


def verify_review(root=ROOT):
    """Only run the exact artifact and launcher covered by the recorded review/scan."""
    review = json.loads((root / "research/m04/security_review.json").read_text(encoding="utf-8"))
    if (review.get("schemaVersion") != 1 or review.get("defenderExitCode") != 0
            or review.get("runtimeAuditPassed") is not True or review.get("runtimeAdvisoryCount") != 0):
        raise ValueError("Collector security review did not pass")
    jar = root / "backend/target/latesteventschool-backend.jar"
    if hashlib.sha256(jar.read_bytes()).hexdigest() != review.get("jarSha256"):
        raise ValueError("Built JAR differs from the reviewed/scanned artifact; rebuild, review and scan before a live run")
    files = review.get("reviewedFiles")
    if not isinstance(files, dict) or "ops/local/collector_sample.py" not in files:
        raise ValueError("Incomplete source review record")
    for relative, expected in files.items():
        path = (root / relative).resolve()
        if not path.is_relative_to(root.resolve()) or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
            raise ValueError("Source differs from reviewed state: " + relative)


def markdown(data):
    lines = ["# M04 source sample", "", "fetched at: " + data["fetchedAt"], "",
             "sorted newest → oldest per source. all collected batch extras are retained in JSON.", "",
             "this is a bounded public window; it does not establish complete Facebook coverage.", ""]
    for source in data["sources"]:
        lines += ["## " + source["sourceKey"], "", "status: **" + source["status"] + "**; collected: " + str(source["collectedCount"]),
                  "", "error: " + str(source["errorCode"]) + "; warnings: " + ", ".join(source["warningCodes"]), ""]
        preview = set(source["previewIds"])
        for post in source["posts"]:
            if post["externalId"] not in preview:
                continue
            stamp = post["publishedAt"] or post["observedAt"]
            local = datetime.fromisoformat(stamp.replace("Z", "+00:00")).astimezone(timezone(timedelta(hours=7)))
            if not post["publishedAt"]:
                when = local.strftime("%d/%m/%Y %H:%M:%S UTC+07:00") + " (first observed; publication date unknown)"
            elif post["publicationPrecision"] == "DAY":
                when = local.strftime("%d/%m/%Y") + " (publication date only; source gives no time)"
            else:
                when = local.strftime("%d/%m/%Y %H:%M:%S UTC+07:00")
            lines += ["### " + escape(post["title"] or post["externalId"]), "", "time: " + when + " / precision: " + post["publicationPrecision"],
                      "", "original: <" + escape(post["originalUrl"], quote=True) + ">", "", "content state: " + post["contentState"], ""]
            # Inert HTML-escaped blockquotes: never render upstream HTML/script or fence injection.
            text = post["content"] or "[no text received; open the original link]"
            lines.extend("> " + escape(line) for line in text.splitlines())
            lines.append("")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", choices=("all", *KEYS), default="all")
    parser.add_argument("--limit", type=int, choices=range(5, 11), default=5)
    parser.add_argument("--live", action="store_true", help="Required opt-in to make public HTTP requests")
    args = parser.parse_args()
    if not args.live:
        parser.error("Live requests are disabled by default. Review the code and scan it before adding --live.")
    jar = ROOT / "backend/target/latesteventschool-backend.jar"
    if not jar.is_file():
        parser.error("Build the application before running a sample")
    try:
        verify_review()
    except (OSError, ValueError, KeyError) as error:
        parser.error(str(error))
    image = json.loads((ROOT / "ops/toolchains.json").read_text())["images"]["maven"]
    name = "latestevent-m04-" + uuid.uuid4().hex[:10]
    command = ["docker", "run", "--rm", "--name", name, "--read-only", "--user", "65534:65534", "--network", "bridge",
               "--cap-drop", "ALL", "--security-opt", "no-new-privileges", "--memory", "768m", "--cpus", "1", "--pids-limit", "64",
               "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=64m,mode=1777", "--mount", f"type=bind,source={jar},target=/app/backend.jar,readonly",
               "--entrypoint", "java", image, "-Xmx384m", "-Djava.io.tmpdir=/tmp", "-Dloader.main=vn.sgunotice.crawler.cli.CollectSample",
               "-cp", "/app/backend.jar", "org.springframework.boot.loader.launch.PropertiesLauncher", "--source", args.source, "--limit", str(args.limit)]
    try:
        completed = subprocess.run(command, cwd=ROOT, capture_output=True, timeout=360, check=False)
        if completed.returncode:
            # No credentials enter the process; the bounded startup error is useful for debugging.
            print(completed.stderr.decode("utf-8", "replace")[-4000:], file=sys.stderr)
            return completed.returncode
        if len(completed.stdout) > 16 * 1024 * 1024:
            raise ValueError("Sample output exceeds budget")
        data = json.loads(completed.stdout)
        if data.get("schemaVersion") != 1 or not isinstance(data.get("sources"), list):
            raise ValueError("Invalid sample output")
        destination = ROOT / "experiments/m04"
        destination.mkdir(parents=True, exist_ok=True)
        stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        target = destination / (stamp + "_" + args.source + ".json")
        target.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        target.with_suffix(".md").write_text(markdown(data), encoding="utf-8")
        print(target.relative_to(ROOT))
        for source in data["sources"]:
            print(json.dumps({k: source[k] for k in ("sourceKey", "status", "errorCode", "requestCount", "collectedCount", "warningCodes")}))
        # A failed source is evidence, not a passing live check.
        return 1 if any(s["status"] in {"FAILED", "PARTIAL"} for s in data["sources"]) else 0
    finally:
        subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=20, check=False)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    raise SystemExit(main())
