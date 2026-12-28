"""Check application boundaries and CI safety without installing dependencies."""

import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def validate_workflow(text):
    errors = []
    if any(token in text for token in ("pull_request_target", "self-hosted", "continue-on-error", "${{ secrets.")):
        errors.append("Application PR workflow contains a privileged or bypass configuration")
    if "contents: read" not in text or "persist-credentials: false" not in text:
        errors.append("Application PR checkout must have read-only credentials")
    uses = re.findall(r"uses:\s*([^\s#]+)", text)
    if not uses or any(not re.fullmatch(r"actions/checkout@[a-f0-9]{40}", value) for value in uses):
        errors.append("Review and pin every application workflow action")
    for command in ("frontend-install", "frontend-audit", "frontend-check", "wrapper-check", "java-build", "foundation_smoke.py"):
        if command not in text:
            errors.append("Missing application gate: " + command)
    return errors


def main():
    errors = []
    tools = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))
    parent = ET.parse(ROOT / "pom.xml").getroot()
    if parent.findtext("m:parent/m:version", namespaces=NS) != tools["spring_boot"]:
        errors.append("Spring Boot pin differs from toolchains")
    if parent.findtext("m:properties/m:maven.compiler.release", namespaces=NS) != str(tools["java_release"]):
        errors.append("Java release differs from toolchains")
    if [item.text for item in parent.findall("m:modules/m:module", NS)] != ["crawler", "backend"]:
        errors.append("Maven reactor must build crawler before backend")
    for name, image in tools["images"].items():
        if not re.fullmatch(r"[a-z0-9/.-]+@sha256:[a-f0-9]{64}", image):
            errors.append("Container image is not digest pinned: " + name)
    for module in ("backend", "crawler"):
        tree = ET.parse(ROOT / module / "pom.xml").getroot()
        dependencies = [node.findtext("m:artifactId", namespaces=NS) for node in tree.findall("m:dependencies/m:dependency", NS)]
        if module == "backend" and "crawler" not in dependencies:
            errors.append("Backend must build against crawler library")
        if module == "crawler" and "backend" in dependencies:
            errors.append("Crawler must not depend on backend")
    package = json.loads((ROOT / "frontend/package.json").read_text(encoding="utf-8"))
    lock = json.loads((ROOT / "frontend/package-lock.json").read_text(encoding="utf-8"))["packages"][""]
    for group in ("dependencies", "devDependencies"):
        if package[group] != lock[group]:
            errors.append("Frontend lockfile is stale: " + group)
        if any(not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", value) for value in package[group].values()):
            errors.append("Direct frontend dependencies must use reviewed exact versions")
    if package["devDependencies"]["typescript"] != tools["typescript"]:
        errors.append("TypeScript pin differs from toolchains")
    if package["packageManager"] != "npm@" + tools["npm"] or (ROOT / ".nvmrc").read_text().strip() != tools["node"]:
        errors.append("Node/npm toolchain pins differ")
    errors += validate_workflow((ROOT / ".github/workflows/application-checks.yml").read_text(encoding="utf-8"))
    result = {"checks_passed": not errors, "errors": errors,
              "scope": "Dependency direction, toolchain pins and CI policy; not application execution or remote CI"}
    print(json.dumps(result, indent=2))
    raise SystemExit(1 if errors else 0)


if __name__ == "__main__":
    main()
