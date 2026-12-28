"""Read official artifact metadata only; never install or execute packages."""

import json
from pathlib import Path
import ssl
import sys
import urllib.request
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]


def read(url):
    print("Reading official metadata: " + url, file=sys.stderr, flush=True)
    request = urllib.request.Request(url, headers={"User-Agent": "LatestEventSchool-toolchain-review/1"})
    with urllib.request.urlopen(request, timeout=25, context=ssl.create_default_context()) as response:
        data = response.read(8_000_001)
    if len(data) > 8_000_000:
        raise ValueError("Metadata exceeds review limit")
    return data


def main():
    result = {"maven": {}, "npm": {}}
    for name, path in {
        "spring-boot": "org/springframework/boot/spring-boot-starter-parent",
        "maven": "org/apache/maven/apache-maven",
        "wrapper": "org/apache/maven/wrapper/maven-wrapper-distribution",
    }.items():
        url = f"https://repo.maven.apache.org/maven2/{path}/maven-metadata.xml"
        root = ET.fromstring(read(url))
        versions = [value.text for value in root.findall("./versioning/versions/version")]
        stable = [version for version in versions if not any(char.isalpha() for char in version)]
        result["maven"][name] = {"source": url, "stable_tail": stable[-8:], "release": root.findtext("./versioning/release")}
    for name in ("react", "react-dom", "vite", "typescript", "@vitejs/plugin-react", "vitest", "@testing-library/react", "@testing-library/jest-dom", "jsdom", "eslint", "typescript-eslint", "prettier"):
        url = f"https://registry.npmjs.org/{name}/latest"
        data = json.loads(read(url))
        result["npm"][name] = {"version": data["version"], "source": url, "engines": data.get("engines"),
                              "scripts": data.get("scripts"), "integrity": data.get("dist", {}).get("integrity"),
                              "peerDependencies": data.get("peerDependencies")}
    target = ROOT / "research/m01/toolchain_metadata.json"
    target.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, ensure_ascii=True, indent=2))


if __name__ == "__main__":
    main()
