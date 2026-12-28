"""Independently check saved experiment artifacts; stdlib only, no network."""

import argparse
from datetime import datetime, timedelta, timezone
import hashlib
import json
from pathlib import Path
import re


def verify(directory):
    def read(name):
        return json.loads((directory / name).read_text(encoding="utf-8-sig"))

    report, archive = read("facebook_fetch_report.json"), read("facebook_archive.json")
    latest, grouped = read("facebook_latest_posts.json"), read("facebook_posts_by_page.json")
    unit = read("facebook_offline_test_report.json")
    assert unit["failures"] == 0 and unit["errors"] == 0 and unit["skipped"] == 0, "Offline tests did not all pass"
    assert isinstance(latest, list), "Latest export must be one global array"
    assert all(set(row) == {"link", "context"} for row in latest), "Mock-compatible fields changed"
    index = report["export_index"]
    assert len(index) == len(latest), "Export metadata does not align with preview"
    timestamps = [row["timestamp"] for row in index]
    assert all(a >= b for a, b in zip(timestamps, timestamps[1:])), "Global publication order is wrong"
    keys = [row["handle"] + ":" + row["post_id"] for row in index]
    assert len(keys) == len(set(keys)), "Duplicate post in preview"
    for key, row in archive["posts"].items():
        assert key == row["handle"] + ":" + row["metadata"]["post_id"], "Archive key disagrees with post ID"
        assert row["metadata"]["context_sha256"] == hashlib.sha256(row["context"].encode("utf-8")).hexdigest(), "Caption hash mismatch"
        assert row["metadata"]["context_length"] == len(row["context"]), "Caption length mismatch"
    for key, preview, metadata in zip(keys, latest, index):
        saved = archive["posts"][key]
        assert preview == {name: saved[name] for name in ("link", "context")}, "Preview differs from archive"
        assert metadata["timestamp"] == saved["metadata"]["timestamp"], "Preview publication time differs"
    counts = {}
    for handle, posts in grouped.items():
        selected = [preview for preview, metadata in zip(latest, index) if metadata["handle"] == handle]
        assert posts == selected, "Grouped preview has different data or order"
        expected = sorted((row for row in archive["posts"].values() if row["handle"] == handle),
                          key=lambda row: (row["metadata"]["timestamp"], int(row["metadata"]["post_id"])), reverse=True)
        expected = [{name: row[name] for name in ("link", "context")} for row in expected[:report["requested_posts_per_page"]]]
        assert posts == expected, "Preview did not select newest stored posts"
        counts[handle] = {"preview_posts": len(posts), "with_caption": sum(bool(row["context"]) for row in posts),
                          "stored_posts": sum(row["handle"] == handle for row in archive["posts"].values())}
    markdown = (directory / "facebook_latest_posts.md").read_text(encoding="utf-8")
    headings = re.findall(r"^## ([0-9]+)\. ([0-9/: ]+) — ", markdown, re.M)
    vn = timezone(timedelta(hours=7))
    expected_headings = [(str(number), datetime.fromtimestamp(meta["timestamp"], vn).strftime("%d/%m/%Y %H:%M:%S"))
                         for number, meta in enumerate(index, 1)]
    assert headings == expected_headings, "Markdown order or Vietnam timezone is wrong"
    assert report["security_checks"]["defender_exit_code"] == 0, "Antivirus scan did not pass"
    assert report["security_checks"]["source_manifest_matches"], "Source manifest did not match"
    assert report["environment"]["non_root"] and report["environment"]["readonly_root"], "Runtime controls missing"
    assert report["personal_credentials_used"] is False, "Personal credentials unexpectedly used"
    runs = []
    for path in sorted((directory / "runs").glob("*.json")):
        snapshot = json.loads(path.read_text(encoding="utf-8"))
        runs.append({"file": path.name, "version": snapshot["collector_version"], "status": snapshot["status"],
                     "candidates": [page["diagnostics"].get("candidate_count", 0) for page in snapshot["pages"]],
                     "preview_keys": [row["handle"] + ":" + row["post_id"] for row in snapshot.get("export_index", [])],
                     "archive_update": snapshot.get("archive_update")})
    successful = [run for run in runs if run["status"] in {"ok", "ok_with_warnings"}]
    return {"verified_at": datetime.now(timezone.utc).isoformat(), "checks_passed": True,
            "collector_version": report["collector_version"], "offline_tests": unit,
            "global_order_descending": True, "markdown_vietnam_time_matches_json": True,
            "previews_match_archive": True, "unique_preview_posts": len(keys), "archive_total": len(archive["posts"]),
            "pages": counts, "mock_check": report["mock_check"]["status"],
            "last_two_successful_previews_identical": len(successful) >= 2 and successful[-1]["preview_keys"] == successful[-2]["preview_keys"],
            "runs": runs, "facebook_recall_percent": None, "caption_accuracy_percent": None,
            "unmeasured": "No independent complete Page inventory or multi-day latency benchmark; passing these checks does not establish 99% recall",
            "remaining_api_warnings": sorted({warning.get("message", "") for page in report["pages"]
                                               for warning in page["diagnostics"].get("upstream_warnings", [])}),
            "ocr_implemented": False}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, default=Path("experiments"))
    args = parser.parse_args()
    print(json.dumps(verify(args.input), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
