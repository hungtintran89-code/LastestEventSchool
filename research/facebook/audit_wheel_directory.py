"""Verify wheel provenance and collect startup hooks/advisories without installing them."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from email.parser import BytesParser
import hashlib
import json
from pathlib import Path, PurePosixPath
import urllib.request
import zipfile


ROOT = Path(__file__).resolve().parent


def inspect(wheel):
    record = {"filename": wheel.name, "sha256": hashlib.sha256(wheel.read_bytes()).hexdigest()}
    with zipfile.ZipFile(wheel) as archive:
        names = archive.namelist()
        for name in names:
            path = PurePosixPath(name)
            if path.is_absolute() or ".." in path.parts:
                raise ValueError("Unsafe wheel path")
        metadata = BytesParser().parsebytes(archive.read(next(name for name in names if name.endswith(".dist-info/METADATA"))))
        record.update(name=metadata["Name"], version=metadata["Version"],
                      startup_hooks=[{"path": name, "content": archive.read(name).decode("utf-8", errors="replace")} for name in names if name.endswith(".pth")])
    url = f"https://pypi.org/pypi/{record['name']}/{record['version']}/json"
    request = urllib.request.Request(url, headers={"User-Agent": "LatestEventSchool-dependency-audit/1.0"})
    with urllib.request.urlopen(request, timeout=20) as response:
        data = json.load(response)
    published = next(row for row in data["urls"] if row["filename"] == wheel.name)
    record["pypi_digest_matches"] = published["digests"]["sha256"] == record["sha256"]
    record["metadata_url"] = url
    record["advisories"] = [{"id": row.get("id"), "link": row.get("link"), "fixed_in": row.get("fixed_in"), "withdrawn": row.get("withdrawn")} for row in data.get("vulnerabilities", []) if not row.get("withdrawn")]
    return record


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--folder", choices=["faust_wheels"], required=True)
    args = parser.parse_args()
    wheels = ROOT / "downloads" / args.folder
    with ThreadPoolExecutor(max_workers=4) as executor:
        records = list(executor.map(inspect, sorted(wheels.glob("*.whl"))))
    report = {"checked_at_utc": datetime.now(timezone.utc).isoformat(), "wheels": records,
              "all_digests_match": all(row["pypi_digest_matches"] for row in records),
              "requires_manual_review": [row["name"] for row in records if row["advisories"] or row["startup_hooks"] or not row["pypi_digest_matches"]]}
    target = ROOT / (args.folder + "_audit.json")
    target.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"report": str(target), "count": len(records), "all_digests_match": report["all_digests_match"],
                      "review": [{"name": row["name"], "version": row["version"], "advisories": row["advisories"], "startup_hooks": row["startup_hooks"]} for row in records if row["name"] in report["requires_manual_review"]]}, indent=2))


if __name__ == "__main__":
    main()
