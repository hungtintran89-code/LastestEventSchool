"""Stage official build tooling with checksums. Does not execute downloaded code."""

import hashlib
import json
from pathlib import Path
import ssl
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[2]
STAGE = ROOT / "research/m01/downloads"


def fetch(url):
    if not url.startswith(("https://repo.maven.apache.org/", "https://registry.npmjs.org/", "https://nodejs.org/", "https://downloads.apache.org/")):
        raise ValueError("Unapproved metadata host")
    with urllib.request.urlopen(url, timeout=25, context=ssl.create_default_context()) as response:
        value = response.read(40_000_001)
    if len(value) > 40_000_000:
        raise ValueError("Artifact exceeds review budget")
    return value


def main():
    STAGE.mkdir(exist_ok=True)
    records = {}
    for name, path in {"enforcer": "org/apache/maven/plugins/maven-enforcer-plugin", "spotless": "com/diffplug/spotless/spotless-maven-plugin", "google-java-format": "com/google/googlejavaformat/google-java-format"}.items():
        root = ET.fromstring(fetch("https://repo.maven.apache.org/maven2/" + path + "/maven-metadata.xml"))
        records[name] = root.findtext("./versioning/release")
    nodes = json.loads(fetch("https://nodejs.org/dist/index.json"))
    records["node24"] = next(row for row in nodes if row["version"].startswith("v24.") and row["lts"])
    data = json.loads(fetch("https://registry.npmjs.org/@types/node"))
    versions = [version for version in data["versions"] if version.startswith("24.") and "-" not in version]
    records["types-node"] = max(versions, key=lambda version: tuple(map(int, version.split("."))))
    print(json.dumps(records, indent=2), flush=True)
    (ROOT / "research/m01/extra_metadata.json").write_text(json.dumps(records, indent=2) + "\n", encoding="utf-8")
    for name, relative in {
        "maven": "org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.zip",
        "wrapper": "org/apache/maven/wrapper/maven-wrapper-distribution/3.4.0/maven-wrapper-distribution-3.4.0-only-script.zip",
    }.items():
        url = "https://repo.maven.apache.org/maven2/" + relative
        value = fetch(url)
        checksum_url = ("https://downloads.apache.org/maven/maven-3/3.9.16/binaries/apache-maven-3.9.16-bin.zip.sha512" if name == "maven" else url + ".sha1")
        algorithm = "sha512" if name == "maven" else "sha1"
        expected = fetch(checksum_url).decode().split()[0].lower()
        if hashlib.new(algorithm, value).hexdigest() != expected:
            raise ValueError("Official artifact checksum mismatch")
        path = STAGE / relative.split("/")[-1]
        path.write_bytes(value)
        records[name] = {"url": url, "publication_checksum_url": checksum_url, "publication_checksum_algorithm": algorithm,
                         "publication_checksum": expected, "sha256": hashlib.sha256(value).hexdigest(), "bytes": len(value)}
    with zipfile.ZipFile(STAGE / "maven-wrapper-distribution-3.4.0-only-script.zip") as archive:
        records["wrapper"]["entries"] = archive.namelist()
        for name in ("mvnw", "mvnw.cmd"):
            value = archive.read(name)
            (STAGE / name).write_bytes(value)
            records["wrapper"][name + "_sha256"] = hashlib.sha256(value).hexdigest()
    (ROOT / "research/m01/tooling_review.json").write_text(json.dumps(records, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(records, indent=2))


if __name__ == "__main__":
    main()
