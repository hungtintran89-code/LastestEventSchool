"""Query OSV for the exact third-party JARs shipped in the built backend."""

import argparse
from datetime import datetime, timezone
import hashlib
import io
import json
from pathlib import Path
import sys
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[2]


def runtime_packages(jar_path=None):
    jar_path = (Path(jar_path) if jar_path else ROOT / "backend/target/latesteventschool-backend.jar").resolve()
    if not jar_path.is_relative_to(ROOT):
        raise ValueError("Audit artifact must remain inside the workspace")
    cache = ROOT / ".cache/m2"
    by_name = {}
    for path in cache.rglob("*.jar"):
        by_name.setdefault(path.name, []).append(path)
    packages, own = [], []
    with zipfile.ZipFile(jar_path) as jar:
        for entry in jar.infolist():
            if not entry.filename.startswith("BOOT-INF/lib/") or not entry.filename.endswith(".jar"):
                continue
            if entry.file_size > 64 * 1024 * 1024:
                raise ValueError("Runtime dependency exceeds review budget")
            data = jar.read(entry)
            name = Path(entry.filename).name
            if name.startswith("crawler-"):
                with zipfile.ZipFile(io.BytesIO(data)) as nested:
                    props = nested.read("META-INF/maven/vn.sgunotice/crawler/pom.properties").decode()
                    if "groupId=vn.sgunotice" not in props:
                        raise ValueError("Unrecognized first-party module")
                own.append(name)
                continue
            digest = hashlib.sha256(data).hexdigest()
            # Boot injects this JAR from loader-tools rather than a separate
            # dependency artifact. Verify the exact bytes against that resource.
            boot = json.loads((ROOT / "ops/toolchains.json").read_text())["spring_boot"]
            if name == f"spring-boot-jarmode-tools-{boot}.jar":
                loader = cache / f"org/springframework/boot/spring-boot-loader-tools/{boot}/spring-boot-loader-tools-{boot}.jar"
                with zipfile.ZipFile(loader) as tool:
                    expected = tool.read("META-INF/jarmode/spring-boot-jarmode-tools.jar")
                if hashlib.sha256(expected).hexdigest() != digest:
                    raise ValueError("Injected Spring Boot tool does not match loader resource")
                packages.append({"name": "org.springframework.boot:spring-boot-jarmode-tools", "version": boot, "jar": name, "sha256": digest})
                continue
            matches = [path for path in by_name.get(name, []) if hashlib.sha256(path.read_bytes()).hexdigest() == digest]
            coordinates = set()
            for path in matches:
                parts = path.relative_to(cache).parts
                if len(parts) >= 4:
                    coordinates.add((".".join(parts[:-3]) + ":" + parts[-3], parts[-2]))
            if len(coordinates) != 1:
                raise ValueError("Cannot unambiguously map runtime JAR to Maven cache: " + name)
            package, version = coordinates.pop()
            packages.append({"name": package, "version": version, "jar": name, "sha256": digest})
    if not packages:
        raise ValueError("No runtime libraries found; build backend first")
    return packages, own


def findings_for(packages, response):
    results = response.get("results")
    if not isinstance(results, list) or len(results) != len(packages):
        raise ValueError("OSV response does not match requested packages")
    findings = []
    for package, row in zip(packages, results):
        if not isinstance(row, dict) or "error" in row or row.get("next_page_token"):
            raise ValueError("Incomplete OSV result; audit cannot pass")
        vulns = row.get("vulns", [])
        if not isinstance(vulns, list):
            raise ValueError("Malformed OSV vulnerabilities")
        for vuln in vulns:
            if not isinstance(vuln, dict) or not isinstance(vuln.get("id"), str) or not vuln["id"]:
                raise ValueError("Malformed OSV advisory")
            findings.append({"package": package["name"], "version": package["version"], "id": vuln["id"]})
    return findings


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, help="Audit a staged JAR without replacing the running artifact")
    args = parser.parse_args()
    report = {"checked_at": datetime.now(timezone.utc).isoformat(), "checks_passed": False,
              "scope": "Packaged third-party Maven runtime JARs only; not build plugins, container OS, source audit or a zero-CVE guarantee"}
    code = 2
    try:
        packages, own = runtime_packages(args.jar)
        report["artifact"] = str((args.jar or ROOT / "backend/target/latesteventschool-backend.jar").resolve().relative_to(ROOT))
        report.update({"packages": packages, "first_party_modules": own})
        queries = [{"package": {"ecosystem": "Maven", "name": p["name"]}, "version": p["version"]} for p in packages]
        request = urllib.request.Request("https://api.osv.dev/v1/querybatch", data=json.dumps({"queries": queries}).encode(),
                                         headers={"Content-Type": "application/json", "User-Agent": "LatestEventSchool-runtime-audit"})
        with urllib.request.urlopen(request, timeout=40) as response:
            raw = response.read(4 * 1024 * 1024 + 1)
        if len(raw) > 4 * 1024 * 1024:
            raise ValueError("OSV response exceeds budget")
        findings = findings_for(packages, json.loads(raw))
        report.update({"findings": findings, "checks_passed": not findings, "status": "passed" if not findings else "vulnerabilities_found"})
        code = 1 if findings else 0
    except Exception as error:
        report.update({"status": "unavailable", "error": type(error).__name__ + ": " + str(error)})
    target = ROOT / "tests/reports/maven-runtime-audit.json"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: value for key, value in report.items() if key != "packages"}, indent=2))
    return code


if __name__ == "__main__":
    raise SystemExit(main())
