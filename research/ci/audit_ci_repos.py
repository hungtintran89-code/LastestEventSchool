"""Download immutable public CI/test repository snapshots into quarantine and run deep static security audit.

Strictly read-only staging:
- Rejects path traversal, symlinks, and unsafe Windows paths.
- NEVER extracts or executes binary/executable archives (.exe, .dll, .jar, .so, etc.).
- Checks for Trojan Source / BiDi invisible unicode characters, obfuscated blobs,
  shell pipe-to-exec, suspicious network calls, workflow privilege hazards, and scripts.
"""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import stat
import urllib.request
import zipfile


ROOT = Path(__file__).resolve().parent
CANDIDATES = {
    "testcontainers/testcontainers-java-spring-boot-quickstart": "main",
    "actions/starter-workflows": "main",
    "rhysd/actionlint": "main",
    "zizmorcore/zizmor": "main",
    "gitleaks/gitleaks": "master",
}

MAX_ARCHIVE = 32 * 1024 * 1024
MAX_EXPANDED = 64 * 1024 * 1024
MAX_FILES = 4000

BINARY_SUFFIXES = {
    ".exe", ".dll", ".so", ".dylib", ".pyd", ".pyc", ".dmg", ".msi",
    ".jar", ".class", ".whl", ".zip", ".tar", ".gz", ".7z", ".bin", ".com", ".scr",
}
ASSET_SUFFIXES = {".png", ".jpg", ".jpeg", ".gif", ".ico", ".webp", ".svg", ".pdf", ".woff", ".woff2", ".ttf", ".otf", ".DS_Store"}
CODE_AND_CI_SUFFIXES = {
    ".yml", ".yaml", ".sh", ".bash", ".ps1", ".bat", ".cmd",
    ".py", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".java", ".go", ".rs", ".xml", ".json", ".toml",
}

# Trojan Source / invisible BiDi override characters
BIDI_RE = re.compile(r"[\u202a-\u202e\u2066-\u2069\u200e\u200f\u061c]")

# High-signal malware / supply-chain red flags
HIGH_RISK_RE = re.compile(
    r"(curl\s+[^|\n]*\|\s*(ba)?sh|wget\s+[^|\n]*\|\s*(ba)?sh|"
    r"powershell\s+-e(nc|ncodedcommand)?\b|Invoke-Expression|\bIEX\b|"
    r"/dev/tcp/|nc\s+-e\b|mkfifo\b|"
    r"certutil\s+-urlcache|bitsadmin|"
    r"browser_cookie3|winreg|reg\s+add\b|schtasks\b|"
    r"eval\s*\(\s*atob|Buffer\.from\([^)]*,\s*['\"]base64['\"]\)|"
    r"child_process|os\.system\s*\(|subprocess\.Popen)",
    re.I,
)

WORKFLOW_HAZARD_RE = re.compile(
    r"\b(pull_request_target|self-hosted)\b|curl\s+[^|\n]*\|\s*(ba)?sh|wget\s+[^|\n]*\|\s*(ba)?sh",
    re.I,
)

# Very long unbroken base64-like blobs (> 200 chars) in scripts/workflows
OBFUSCATED_BLOB_RE = re.compile(r"[A-Za-z0-9+/=]{220,}")


def download(url: str, limit: int = MAX_ARCHIVE) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": "LatestEventSchool-ci-audit/1.0"})
    with urllib.request.urlopen(request, timeout=30) as response:
        body = response.read(limit + 1)
    if len(body) > limit:
        raise ValueError("Archive exceeds size limit")
    return body


def inspect_repo(repository: str, branch: str) -> dict:
    record: dict = {"repository": repository, "requested_branch": branch}
    try:
        meta = json.loads(download(f"https://api.github.com/repos/{repository}", 1_000_000))
        default_branch = meta.get("default_branch") or branch
        commit = json.loads(download(f"https://api.github.com/repos/{repository}/commits/{default_branch}", 2_000_000))
        sha = commit["sha"]
        if not re.fullmatch(r"[0-9a-f]{40}", sha):
            raise ValueError("Unexpected commit SHA")

        archive_url = f"https://codeload.github.com/{repository}/zip/{sha}"
        blob = download(archive_url)
        destination = ROOT / "quarantine" / repository.replace("/", "__") / sha
        destination.mkdir(parents=True, exist_ok=True)

        binary_files = []
        non_text_files = []
        bidi_hits = []
        high_risk_hits = []
        workflow_hits = []
        obfuscated_hits = []
        npm_lifecycle_hits = []
        domains: set[str] = set()
        extracted_count = 0
        total_files = 0

        with zipfile.ZipFile(io.BytesIO(blob)) as zf:
            members = zf.infolist()
            if len(members) > MAX_FILES or sum(m.file_size for m in members) > MAX_EXPANDED:
                raise ValueError(f"Archive exceeds limit (files={len(members)})")

            for item in members:
                rel = PurePosixPath(item.filename)
                if rel.is_absolute() or ".." in rel.parts or len(rel.parts) < 2:
                    if item.is_dir() and len(rel.parts) == 1:
                        continue
                    raise ValueError(f"Unsafe path: {item.filename}")
                if stat.S_ISLNK(item.external_attr >> 16):
                    # Do not extract symlinks; record them explicitly
                    non_text_files.append({"path": str(PurePosixPath(*rel.parts[1:])), "reason": "symlink_skipped"})
                    continue
                rel = PurePosixPath(*rel.parts[1:])
                if item.is_dir():
                    continue
                if any(":" in part or "\\" in part for part in rel.parts):
                    raise ValueError(f"Unsafe Windows path: {rel}")

                total_files += 1
                data = zf.read(item)
                suffix = rel.suffix.lower()
                rel_str = str(rel)

                if suffix in BINARY_SUFFIXES:
                    binary_files.append({"path": rel_str, "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()})
                    continue
                if suffix in ASSET_SUFFIXES or rel.name == ".DS_Store":
                    continue

                try:
                    source = data.decode("utf-8-sig")
                except UnicodeDecodeError:
                    non_text_files.append({"path": rel_str, "bytes": len(data), "reason": "non_utf8_skipped"})
                    continue

                target = destination.joinpath(*rel.parts)
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(data)
                extracted_count += 1

                # Scan every UTF-8 file for Trojan Source BiDi chars
                for line_no, line in enumerate(source.splitlines(), 1):
                    if BIDI_RE.search(line):
                        bidi_hits.append({"path": rel_str, "line": line_no})

                if suffix in CODE_AND_CI_SUFFIXES or rel.name in {"Dockerfile", "Makefile", "mvnw", "mvnw.cmd"}:
                    is_workflow = ".github/workflows/" in rel_str or rel_str.startswith("ci/") or suffix in {".yml", ".yaml"}
                    for line_no, line in enumerate(source.splitlines(), 1):
                        m = HIGH_RISK_RE.search(line)
                        if m:
                            high_risk_hits.append({"path": rel_str, "line": line_no, "match": m.group(0), "excerpt": line.strip()[:140]})
                        if is_workflow:
                            wm = WORKFLOW_HAZARD_RE.search(line)
                            if wm:
                                workflow_hits.append({"path": rel_str, "line": line_no, "match": wm.group(0), "excerpt": line.strip()[:140]})
                        if suffix in {".sh", ".ps1", ".bat", ".cmd", ".yml", ".yaml", ".js", ".py"}:
                            if OBFUSCATED_BLOB_RE.search(line) and "sha256" not in line.lower() and "integrity" not in line.lower():
                                obfuscated_hits.append({"path": rel_str, "line": line_no, "length": len(line)})
                        for d in re.findall(r"https?://([A-Za-z0-9.-]+)", line):
                            domains.add(d.lower())

                    if rel.name == "package.json":
                        try:
                            pkg = json.loads(source)
                            scripts = pkg.get("scripts") or {}
                            for hook in ("preinstall", "install", "postinstall", "prepare"):
                                if hook in scripts:
                                    npm_lifecycle_hits.append({"path": rel_str, "hook": hook, "cmd": scripts[hook]})
                        except json.JSONDecodeError:
                            pass

        record.update(
            default_branch=default_branch,
            stars=meta.get("stargazers_count"),
            license=(meta.get("license") or {}).get("spdx_id"),
            pushed_at=meta.get("pushed_at"),
            commit=sha,
            commit_url=f"https://github.com/{repository}/commit/{sha}",
            archive_sha256=hashlib.sha256(blob).hexdigest(),
            snapshot_path=str(destination),
            total_files=total_files,
            extracted_text_files=extracted_count,
            binary_files=binary_files,
            non_text_files=non_text_files,
            bidi_hits=bidi_hits,
            high_risk_hits=high_risk_hits,
            workflow_hits=workflow_hits,
            obfuscated_hits=obfuscated_hits,
            npm_lifecycle_hits=npm_lifecycle_hits,
            domain_count=len(domains),
            domains=sorted(domains),
            executed=False,
        )
    except Exception as exc:
        record.update(error_type=type(exc).__name__, error=str(exc), executed=False)
    return record


def main() -> None:
    with ThreadPoolExecutor(max_workers=3) as pool:
        records = list(pool.map(lambda kv: inspect_repo(*kv), CANDIDATES.items()))
    report = {
        "checked_at_utc": datetime.now(timezone.utc).isoformat(),
        "scope": "Immutable text-only quarantine download + static red-flag audit; never executed",
        "repositories": records,
    }
    out = ROOT / "ci_repo_audit_report.json"
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    summary = [
        {
            "repo": r["repository"],
            "stars": r.get("stars"),
            "license": r.get("license"),
            "commit": (r.get("commit") or "")[:12],
            "text_files": r.get("extracted_text_files"),
            "binaries": len(r.get("binary_files", [])),
            "bidi": len(r.get("bidi_hits", [])),
            "high_risk": len(r.get("high_risk_hits", [])),
            "wf_hazards": len(r.get("workflow_hits", [])),
            "obfuscated": len(r.get("obfuscated_hits", [])),
            "npm_hooks": len(r.get("npm_lifecycle_hits", [])),
            "error": r.get("error"),
        }
        for r in records
    ]
    print(json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
