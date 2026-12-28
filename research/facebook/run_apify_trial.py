"""One bounded Apify trial. Defaults to offline preview; never reads Facebook cookies."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import time
import urllib.error
import urllib.parse
import urllib.request


ROOT = Path(__file__).resolve().parent
ACTOR = "apify~facebook-posts-scraper"
TERMINAL = {"SUCCEEDED", "FAILED", "TIMED-OUT", "ABORTED"}
CAP_USD = 0.10


def api(path: str, token: str, method: str = "GET", payload=None):
    body = json.dumps(payload).encode("utf-8") if payload is not None else None
    request = urllib.request.Request(
        "https://api.apify.com/v2/" + path,
        data=body,
        headers={
            "Authorization": "Bearer " + token,
            "Content-Type": "application/json",
            "User-Agent": "LatestEventSchool-trial/1.0",
        },
        method=method,
    )
    try:
        with urllib.request.urlopen(request, timeout=25) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        raise RuntimeError(f"Apify HTTP {error.code}; inspect the run in Console if it was already created") from None
    except urllib.error.URLError:
        raise RuntimeError("Apify connection failed; POST is not automatically retried to avoid duplicate paid runs") from None


def normalize(items: list) -> list:
    records = []
    seen = set()
    for item in items:
        if not isinstance(item, dict):
            continue
        url = item.get("url") or item.get("postUrl")
        text = item.get("text") or item.get("message") or ""
        post_id = str(item.get("postId") or "")
        page = item.get("facebookUrl") or item.get("inputUrl") or item.get("pageName")
        if not url or not (post_id or text):
            continue
        parsed = urllib.parse.urlparse(url)
        if parsed.scheme != "https" or parsed.hostname not in {"facebook.com", "www.facebook.com", "web.facebook.com"}:
            continue
        canonical = urllib.parse.urlunparse(("https", "www.facebook.com", parsed.path.rstrip("/"), "", parsed.query, ""))
        key = (str(page), post_id) if post_id else canonical
        if key in seen:
            continue
        seen.add(key)
        records.append({
            "page": page,
            "post_id": post_id or None,
            "url": canonical,
            "published_at": item.get("time") or item.get("timestamp") or item.get("createdAt"),
            "title_candidate": " ".join(text.split())[:160] or "Bài đăng Facebook — mở nguồn để đọc",
            "title_is_excerpt": bool(text),
        })
    return records


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--execute", action="store_true", help="Start exactly one Actor run, capped at USD 0.10")
    parser.add_argument("--resume-run", help="Read an existing run instead of starting another one")
    args = parser.parse_args()
    payload = json.loads((ROOT / "apify_trial_input.json").read_text(encoding="utf-8"))
    if not args.execute and not args.resume_run:
        print(json.dumps({"mode": "OFFLINE_PREVIEW", "actor": ACTOR, "maxTotalChargeUsd": CAP_USD, "input": payload}, ensure_ascii=False, indent=2))
        return

    token = os.environ.get("APIFY_TOKEN", "").strip()
    if not token and (ROOT / "apify_token.txt").is_file():
        token = (ROOT / "apify_token.txt").read_text(encoding="utf-8-sig").strip()
    if not token:
        raise SystemExit("Missing Apify token. Set APIFY_TOKEN or put a temporary token in the ignored apify_token.txt file. No run started.")

    output = ROOT / "private_runs" / datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")
    output.mkdir(parents=True)
    run_id = args.resume_run
    owns_run = not args.resume_run
    run = None
    try:
        if not run_id:
            query = urllib.parse.urlencode({"maxTotalChargeUsd": CAP_USD, "timeout": 120, "waitForFinish": 0})
            run = api(f"acts/{ACTOR}/runs?{query}", token, "POST", payload)["data"]
            run_id = run["id"]
            (output / "run_id.txt").write_text(run_id, encoding="utf-8")
            print(json.dumps({"run_id": run_id, "maxTotalChargeUsd": CAP_USD, "output": str(output)}, ensure_ascii=False), flush=True)
        elif not run_id.isalnum():
            raise ValueError("Invalid run ID")

        deadline = time.monotonic() + 160
        while time.monotonic() < deadline:
            run = api(f"actor-runs/{run_id}", token)["data"]
            if run.get("status") in TERMINAL:
                break
            time.sleep(5)
        if owns_run and run and run.get("status") not in TERMINAL:
            run = api(f"actor-runs/{run_id}/abort", token, "POST")["data"]

        summary = {key: run.get(key) for key in (
            "id", "status", "statusMessage", "startedAt", "finishedAt", "buildId",
            "buildNumber", "defaultDatasetId", "usageTotalUsd", "chargedEventCounts"
        )}
        summary["max_requested_charge_usd"] = CAP_USD if args.execute and not args.resume_run else None
        summary["note"] = "Job success does not prove full Page coverage or long-term reliability"
        if run.get("defaultDatasetId"):
            items = api(f"datasets/{run['defaultDatasetId']}/items?format=json&clean=true&limit=50", token)
            if isinstance(items, list):
                records = normalize(items)
                (output / "items.json").write_text(json.dumps(items, ensure_ascii=False, indent=2), encoding="utf-8")
                (output / "normalized.json").write_text(json.dumps(records, ensure_ascii=False, indent=2), encoding="utf-8")
                summary["dataset_rows"] = len(items)
                summary["usable_unique_posts"] = len(records)
        (output / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
        print(json.dumps(summary, ensure_ascii=False, indent=2))
    finally:
        if owns_run and run_id and run and run.get("status") not in TERMINAL:
            try:
                api(f"actor-runs/{run_id}/abort", token, "POST")
            except Exception:
                print("Unable to confirm abort; check this run in Apify Console. No automatic restart is configured.")


if __name__ == "__main__":
    main()
