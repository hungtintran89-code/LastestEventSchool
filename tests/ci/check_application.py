"""Check application boundaries and CI safety without installing dependencies."""

import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}

SECRET_EXPR_RE = re.compile(r"\$\{\{[^}]*\bsecrets\b", re.I)
UNTRUSTED_PR_EXPR_RE = re.compile(
    r"\$\{\{[^}]*\bgithub\.(?:event\.(?:pull_request|issue|comment|commits|head_commit|discussion)\b|head_ref\b)",
    re.I,
)
WRITE_PERM_RE = re.compile(r"(?:^|\s)(?:permissions:\s*write-all\b|[a-z-]+:\s*write\b)", re.I)


def strip_yaml_comments(text):
    cleaned = []
    for raw_line in text.splitlines():
        stripped = raw_line.lstrip()
        if stripped.startswith("#"):
            continue
        # Remove inline YAML comments preceded by whitespace
        line = re.sub(r"\s+#.*$", "", raw_line)
        cleaned.append(line)
    return "\n".join(cleaned)


def validate_workflow(text):
    errors = []
    active = strip_yaml_comments(text)
    active_lines = active.splitlines()

    if any(token in active for token in ("pull_request_target", "self-hosted", "continue-on-error")):
        errors.append("Application PR workflow contains a privileged or bypass configuration")
    if SECRET_EXPR_RE.search(active):
        errors.append("Application PR workflow must not reference secrets")
    if UNTRUSTED_PR_EXPR_RE.search(active):
        errors.append("Application PR workflow must not interpolate untrusted PR/event context")
    if WRITE_PERM_RE.search(active):
        errors.append("Application PR workflow must not grant write permissions")
    if "contents: read" not in active:
        errors.append("Application PR workflow must explicitly declare contents: read")

    uses = re.findall(r"^\s*(?:-\s*)?uses:\s*([^\s#]+)", active, re.M)
    if not uses or any(
        not re.fullmatch(r"actions/(?:checkout|upload-artifact|download-artifact)@[a-f0-9]{40}", value)
        for value in uses
    ):
        errors.append("Review and pin every application workflow action")

    # Verify EVERY actions/checkout step explicitly sets persist-credentials: false
    for idx, line in enumerate(active_lines):
        if re.search(r"uses:\s*actions/checkout@", line):
            step_indent = len(line) - len(line.lstrip())
            if line.lstrip().startswith("- "):
                step_indent += 2
            step_block = []
            for follow in active_lines[idx + 1:]:
                if not follow.strip():
                    continue
                follow_indent = len(follow) - len(follow.lstrip())
                if follow_indent < step_indent or (follow_indent == step_indent and follow.lstrip().startswith("- ")):
                    break
                step_block.append(follow)
            if not any(re.search(r"^\s*persist-credentials:\s*false\s*$", b) for b in step_block):
                errors.append("Every actions/checkout step must set persist-credentials: false")

    # Collect both inline `run: ...` and multiline `run: |` command bodies.
    run_chunks = []
    for idx, line in enumerate(active_lines):
        m = re.match(r"^(\s*(?:-\s*)?)run:\s*(.*)$", line)
        if not m:
            continue
        body = m.group(2).strip()
        if body in {"|", "|-", ">", ">-"}:
            base_indent = len(line) - len(line.lstrip())
            if line.lstrip().startswith("- "):
                base_indent += 2
            for follow in active_lines[idx + 1:]:
                if not follow.strip():
                    continue
                if len(follow) - len(follow.lstrip()) <= base_indent:
                    break
                run_chunks.append(follow.strip())
        else:
            run_chunks.append(body)
    run_text = "\n".join(run_chunks)
    for command in ("review_npm_lock.py", "frontend-install", "frontend-audit", "frontend-check", "wrapper-bootstrap", "wrapper-check", "java-build", "audit_maven.py", "check_fixtures.py", "database_checks.py", "foundation_smoke.py", "read_api_smoke.py", "m06_e2e.py"):
        if command not in run_text:
            errors.append("Missing active application gate: " + command)

    # Verify single Gate Job `application-checks` enforces every sibling job under `jobs:`.
    jobs_idx = next((i for i, l in enumerate(active_lines) if re.fullmatch(r"jobs:\s*", l)), None)
    if jobs_idx is None:
        errors.append("Application workflow missing jobs section")
        return errors
    job_blocks = {}
    current_job = None
    for line in active_lines[jobs_idx + 1:]:
        if line and not line.startswith(" "):
            break
        match = re.match(r"^  ([a-zA-Z0-9_-]+):\s*$", line)
        if match:
            current_job = match.group(1)
            job_blocks[current_job] = []
        elif current_job is not None:
            job_blocks[current_job].append(line)

    gate = job_blocks.get("application-checks")
    if gate is None:
        errors.append("Application workflow must define gate job 'application-checks'")
    else:
        gate_text = "\n".join(gate)
        if not re.search(r"^\s{4}if:\s*always\(\)\s*$", gate_text, re.M):
            errors.append("Gate job 'application-checks' must set 'if: always()'")
        needs_match = re.search(r"^\s{4}needs:\s*\[([^\]]+)\]\s*$", gate_text, re.M)
        if not needs_match:
            errors.append("Gate job 'application-checks' must declare needs: [...]")
        else:
            needed = {item.strip() for item in needs_match.group(1).split(",") if item.strip()}
            upstream = set(job_blocks.keys()) - {"application-checks"}
            missing_from_gate = sorted(upstream - needed)
            if missing_from_gate:
                errors.append("Gate job 'application-checks' missing upstream jobs in needs: " + ", ".join(missing_from_gate))
            for job_id in sorted(upstream):
                if f"needs.{job_id}.result" not in gate_text:
                    errors.append(f"Gate job 'application-checks' must check needs.{job_id}.result")
    return errors


def validate_maven_wrapper(props_text, tools):
    errors = []
    props = {}
    for line in props_text.splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()

    expected_url = (
        f"https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/"
        f"{tools['maven']}/apache-maven-{tools['maven']}-bin.zip"
    )
    if props.get("distributionType") != "only-script":
        errors.append("Maven wrapper must use distributionType=only-script")
    if props.get("wrapperVersion") != tools["maven_wrapper"]:
        errors.append("Maven wrapper version differs from toolchains")
    if props.get("distributionUrl") != expected_url:
        errors.append("Maven wrapper distributionUrl must point to pinned official Apache Maven ZIP")
    if not re.fullmatch(r"[a-f0-9]{64}", props.get("distributionSha256Sum", "")):
        errors.append("Maven wrapper must pin a 64-char SHA-256 distributionSha256Sum")
    return errors


def validate_npmrc(npmrc_text):
    errors = []
    entries = {}
    for line in npmrc_text.splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        entries[key.strip()] = value.strip()

    required = {
        "ignore-scripts": "true",
        "save-exact": "true",
        "engine-strict": "true",
        "registry": "https://registry.npmjs.org/",
    }
    for key, expected in required.items():
        if entries.get(key) != expected:
            errors.append(f"frontend/.npmrc must enforce {key}={expected}")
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
    errors += validate_maven_wrapper((ROOT / ".mvn/wrapper/maven-wrapper.properties").read_text(encoding="utf-8"), tools)
    errors += validate_npmrc((ROOT / "frontend/.npmrc").read_text(encoding="utf-8"))
    errors += validate_workflow((ROOT / ".github/workflows/application-checks.yml").read_text(encoding="utf-8"))
    result = {"checks_passed": not errors, "errors": errors,
              "scope": "Dependency direction, toolchain pins, wrapper/.npmrc integrity and CI policy; not application execution or remote CI"}
    print(json.dumps(result, indent=2))
    raise SystemExit(1 if errors else 0)


if __name__ == "__main__":
    main()
