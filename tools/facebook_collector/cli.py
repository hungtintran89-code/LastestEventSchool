"""Run the bounded collector in the isolated experiment container."""

import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import sys
import time

from .collector import PublicCollector
from . import __version__


def collection_settings(settings, reconcile=False):
    settings = dict(settings)
    if reconcile:
        settings["candidate_limit"] = settings["reconcile_candidate_limit"]
        settings["collected_posts_limit"] = settings["reconcile_candidate_limit"]
        settings["max_batches"] = settings["reconcile_max_batches"]
    if not 1 <= settings["max_batches"] <= 8 or not 1 <= settings["candidate_limit"] <= 80:
        raise ValueError("Collection budget is outside the reviewed bounds")
    if not settings["posts_per_page"] <= settings["collected_posts_limit"] <= settings["candidate_limit"]:
        raise ValueError("Stored-post limit must fit the selection and candidate budgets")
    return settings


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--config", type=Path, default=Path(__file__).with_name("config.json"))
    parser.add_argument("--known-input", action="store_true", help="Read bounded public post IDs from stdin")
    parser.add_argument("--reconcile", action="store_true", help="Explicitly use the wider recovery window")
    args = parser.parse_args()
    settings = collection_settings(json.loads(args.config.read_text(encoding="utf-8")), args.reconcile)
    known = {}
    if args.known_input:
        encoded = sys.stdin.read(1_000_001)
        if len(encoded) > 1_000_000:
            raise ValueError("Known-post input exceeds limit")
        known = json.loads(encoded)
        handles = {page["handle"] for page in settings["pages"]}
        if not isinstance(known, dict) or set(known) - handles:
            raise ValueError("Unexpected known-post source")
        for values in known.values():
            if not isinstance(values, list) or len(values) > 500 or any(not isinstance(value, str) or not value.isascii() or not value.isdigit() for value in values):
                raise ValueError("Known-post input must contain only public numeric IDs")
    if not 1 <= settings.get("posts_per_page", 0) <= 10:
        raise ValueError("Experiment limit must be between 1 and 10")
    if not 1 <= settings.get("max_batches", 0) <= 8 or not 1 <= settings.get("batch_size", 0) <= 10:
        raise ValueError("Invalid bounded pagination settings")
    results = []
    for page in settings["pages"]:
        started = time.monotonic()
        collector = PublicCollector(settings)
        print("Collecting public Page: " + page["handle"], file=sys.stderr, flush=True)
        try:
            result = collector.fetch(page, known.get(page["handle"], []))
        except Exception as error:
            result = {"handle": page["handle"], "name": page["name"], "url": page["url"], "posts": [], "metadata": [],
                      "diagnostics": {"status": "error", "error_type": type(error).__name__, "reason": str(error),
                                      "details": getattr(error, "details", None), "requests": collector.journal}}
        finally:
            collector.close()
        result["diagnostics"]["seconds"] = round(time.monotonic() - started, 3)
        results.append(result)
    print(json.dumps({
        "collected_at": datetime.now(timezone.utc).isoformat(),
        "collector_version": __version__, "personal_credentials_used": False,
        "requested_posts_per_page": settings["posts_per_page"], "pages": results,
    }, ensure_ascii=False, indent=2), flush=True)
    return 0 if all(row["diagnostics"]["status"] == "ok" for row in results) else 2


if __name__ == "__main__":
    raise SystemExit(main())
