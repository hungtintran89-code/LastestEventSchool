"""Inspect Git publication candidates; never print matching credential values."""

import json
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
RULES = {
    "github-token": re.compile(r"(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,})"),
    "apify-token": re.compile(r"apify_api_[A-Za-z0-9]{20,}"),
    "aws-access-key": re.compile(r"(?:AKIA|ASIA)[A-Z0-9]{16}"),
    "private-key": re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH |DSA )?PRIVATE KEY-----"),
    "telegram-bot-token": re.compile(r"\b\d{7,12}:[A-Za-z0-9_-]{30,}\b"),
    "facebook-login-cookie": re.compile(r"\bc_user\s*=\s*\d{6,}"),
}
FORBIDDEN_PARTS = {".cache", "node_modules", "target", "dist", "__pycache__", "quarantine", "downloads", "private_runs", "secrets"}


def main():
    paths = subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"], cwd=ROOT
    ).decode("utf-8").split("\0")
    findings, sizes = [], []
    for relative in sorted(set(filter(None, paths))):
        path = ROOT / relative
        if not path.is_file():
            continue
        size = path.stat().st_size
        sizes.append({"path": relative, "bytes": size})
        if FORBIDDEN_PARTS.intersection(Path(relative).parts) or path.name == ".env" or path.name == "apify_token.txt":
            findings.append({"path": relative, "rule": "private-or-generated-path"})
        if size > 10 * 1024 * 1024:
            findings.append({"path": relative, "rule": "oversized-file-review-required"})
            continue
        if path.suffix.lower() in {".exe", ".dll", ".msi", ".whl", ".zip", ".jar", ".pyc"}:
            findings.append({"path": relative, "rule": "executable-or-package-archive"})
        if path.suffix.lower() in {".png", ".jpg", ".jpeg", ".webp", ".ico"}:
            continue
        for number, line in enumerate(path.read_text(encoding="utf-8-sig", errors="replace").splitlines(), 1):
            for rule, pattern in RULES.items():
                if pattern.search(line):
                    findings.append({"path": relative, "line": number, "rule": rule})
    result = {"checks_passed": not findings, "files_reviewed": len(sizes),
              "total_bytes": sum(row["bytes"] for row in sizes), "findings": findings,
              "largest_files": sorted(sizes, key=lambda row: row["bytes"], reverse=True)[:5],
              "limits": "Known credential patterns and generated-path review; not a complete secret scanner or malware attestation"}
    (ROOT / "research/m01/publication_review.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, indent=2))
    raise SystemExit(0 if result["checks_passed"] else 1)


if __name__ == "__main__":
    main()
