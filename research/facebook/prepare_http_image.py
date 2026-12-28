"""Verify downloaded wheels against public PyPI digests; write an offline image context."""

from __future__ import annotations

from datetime import datetime, timezone
from email.parser import BytesParser
import hashlib
import json
from pathlib import Path, PurePosixPath
import urllib.request
import zipfile


ROOT = Path(__file__).resolve().parent
WHEELS = ROOT / "downloads" / "http_wheels"
BASE = "python:3.11-slim@sha256:460ebf263e489b10d56154d7e3f4380623a3dbbb28c1c71d49a0a9766864801d"


def main() -> None:
    records, requirements = [], []
    for wheel in sorted(WHEELS.glob("*.whl")):
        digest = hashlib.sha256(wheel.read_bytes()).hexdigest()
        with zipfile.ZipFile(wheel) as archive:
            names = archive.namelist()
            for name in names:
                path = PurePosixPath(name)
                if path.is_absolute() or ".." in path.parts or path.suffix.lower() == ".pth":
                    raise ValueError("Unsafe wheel path or startup .pth hook: " + wheel.name)
            metadata_name = next(name for name in names if name.endswith(".dist-info/METADATA"))
            metadata = BytesParser().parsebytes(archive.read(metadata_name))
            name, version = metadata["Name"], metadata["Version"]
        request = urllib.request.Request(f"https://pypi.org/pypi/{name}/{version}/json", headers={"User-Agent": "LatestEventSchool-dependency-audit/1.0"})
        with urllib.request.urlopen(request, timeout=20) as response:
            package = json.load(response)
        published = next(item for item in package["urls"] if item["filename"] == wheel.name)
        if published["digests"]["sha256"] != digest:
            raise ValueError("PyPI digest mismatch: " + wheel.name)
        vulnerabilities = package.get("vulnerabilities") or []
        if vulnerabilities:
            raise ValueError("PyPI reports known vulnerabilities for selected version: " + name)
        records.append({
            "name": name, "version": version, "filename": wheel.name, "sha256": digest,
            "published_url": published["url"], "pypi_digest_matches": True,
            "pypi_reported_vulnerabilities": vulnerabilities,
        })
        requirements.append(f"{name}=={version} --hash=sha256:{digest}")
    if len(records) != 5:
        raise ValueError("Expected exactly five reviewed HTTP dependency wheels")
    (WHEELS / "requirements.lock").write_text("\n".join(requirements) + "\n", encoding="utf-8")
    (WHEELS / "Dockerfile").write_text(
        f"FROM {BASE}\n"
        "COPY *.whl /wheels/\nCOPY requirements.lock /wheels/requirements.lock\n"
        "RUN python -m pip install --no-index --find-links=/wheels --no-deps --only-binary=:all: --require-hashes -r /wheels/requirements.lock && rm -rf /wheels\n"
        "ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 HOME=/tmp/home\n"
        "USER 65534:65534\nWORKDIR /tmp\n",
        encoding="utf-8",
    )
    report = {"checked_at_utc": datetime.now(timezone.utc).isoformat(), "base_image": BASE, "wheels": records,
              "limitations": "Digest/provenance and PyPI vulnerability metadata checks are not a malware-free guarantee"}
    (ROOT / "http_dependency_audit.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"verified_wheels": [{"name": row["name"], "version": row["version"]} for row in records], "base_image": BASE}, indent=2))


if __name__ == "__main__":
    main()
