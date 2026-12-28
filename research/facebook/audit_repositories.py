"""Download immutable public source snapshots and produce static audit inventories."""

from __future__ import annotations

import ast
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import stat
import urllib.error
import urllib.request
import warnings
import zipfile


ROOT = Path(__file__).resolve().parent
CANDIDATES = {
    "FaustRen/facebook-graphql-scraper": "main",
    "pb2106/facebook-scraper": "master",
    "mohdtalal3/facebook_post_comment_scraper": "main",
    "kevinzg/facebook-scraper": "master",
}
MAX_ARCHIVE = 32 * 1024 * 1024
MAX_EXPANDED = 64 * 1024 * 1024
BINARY_SUFFIXES = {".exe", ".dll", ".so", ".pyd", ".pyc", ".dmg", ".msi", ".jar", ".whl"}
IMAGE_SUFFIXES = {".png", ".jpg", ".jpeg", ".gif", ".ico", ".webp", ".pdf", ".DS_Store"}
REVIEW_SUFFIXES = {".py", ".js", ".sh", ".ps1", ".bat", ".cmd", ".pth"}
RISK_TERMS = re.compile(
    r"\b(eval|exec|compile|pickle|marshal|subprocess|ctypes|winreg|keyring|browser_cookie3|"
    r"os\.system|os\.popen|os\.getenv|os\.environ|rmtree|unlink|remove|"
    r"b64decode|fromhex|powershell|schtasks|reg\s+add|startup)\b", re.I
)


def download(url: str, limit: int = MAX_ARCHIVE) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": "LatestEventSchool-source-audit/1.0"})
    with urllib.request.urlopen(request, timeout=30) as response:
        body = response.read(limit + 1)
    if len(body) > limit:
        raise ValueError("Public response exceeds research size limit")
    return body


def qualified_name(node) -> str:
    if isinstance(node, ast.Name):
        return node.id
    if isinstance(node, ast.Attribute):
        return qualified_name(node.value) + "." + node.attr
    return "<dynamic>"


def inspect_snapshot(repository: str, branch: str) -> dict:
    record = {"repository": repository, "requested_branch": branch}
    try:
        commit = json.loads(download(f"https://api.github.com/repos/{repository}/commits/{branch}", 2_000_000))
        sha = commit["sha"]
        if not re.fullmatch(r"[0-9a-f]{40}", sha):
            raise ValueError("Unexpected commit identifier")
        archive_url = f"https://codeload.github.com/{repository}/zip/{sha}"
        blob = download(archive_url)
        destination = ROOT / "quarantine" / repository.replace("/", "__") / sha
        destination.mkdir(parents=True, exist_ok=True)
        inventory, review_hits, syntax_errors, urls = [], [], [], set()
        with zipfile.ZipFile(io.BytesIO(blob)) as archive:
            members = archive.infolist()
            if len(members) > 3000 or sum(item.file_size for item in members) > MAX_EXPANDED:
                raise ValueError("Archive exceeds file count or expanded size limit")
            for item in members:
                relative = PurePosixPath(item.filename)
                if relative.is_absolute() or ".." in relative.parts or len(relative.parts) < 2:
                    if item.is_dir() and len(relative.parts) == 1:
                        continue
                    raise ValueError("Unsafe archive path")
                if stat.S_ISLNK(item.external_attr >> 16):
                    raise ValueError("Archive symlink rejected")
                relative = PurePosixPath(*relative.parts[1:])
                if item.is_dir():
                    continue
                if any(":" in part or "\\" in part for part in relative.parts):
                    raise ValueError("Unsafe Windows archive path")
                data = archive.read(item)
                suffix = relative.suffix.lower()
                entry = {"path": str(relative), "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}
                if suffix in BINARY_SUFFIXES:
                    entry["status"] = "binary_not_extracted_or_executed"
                    inventory.append(entry)
                    continue
                if suffix in IMAGE_SUFFIXES or relative.name == ".DS_Store":
                    entry["status"] = "asset_not_extracted_or_executed"
                    inventory.append(entry)
                    continue
                try:
                    source = data.decode("utf-8-sig")
                except UnicodeDecodeError:
                    entry["status"] = "non_text_not_extracted_or_executed"
                    inventory.append(entry)
                    continue
                target = destination.joinpath(*relative.parts)
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(data)
                entry["status"] = "text_staged_for_review_only"
                inventory.append(entry)
                if suffix in REVIEW_SUFFIXES or relative.name in {"Dockerfile", "requirements.txt", "pyproject.toml", "setup.cfg"}:
                    for line_number, line in enumerate(source.splitlines(), 1):
                        terms = sorted(set(match.group(0) for match in RISK_TERMS.finditer(line)))
                        if terms:
                            review_hits.append({"path": str(relative), "line": line_number, "terms": terms})
                    for domain in re.findall(r"https?://([A-Za-z0-9.-]+)", source):
                        urls.add(domain.lower())
                if suffix == ".py":
                    try:
                        with warnings.catch_warnings():
                            warnings.simplefilter("ignore", SyntaxWarning)
                            tree = ast.parse(source)
                        for node in ast.walk(tree):
                            if isinstance(node, ast.Call) and isinstance(node.func, (ast.Name, ast.Attribute)):
                                name = qualified_name(node.func)
                                if name in {"eval", "exec", "__import__", "os.system", "os.popen"} or name.startswith(("subprocess.", "pickle.", "marshal.", "ctypes.")):
                                    review_hits.append({"path": str(relative), "line": node.lineno, "call": name})
                    except (SyntaxError, ValueError) as error:
                        syntax_errors.append({"path": str(relative), "line": getattr(error, "lineno", None), "reason": str(error).splitlines()[0]})
        record.update(
            commit=sha,
            commit_url=f"https://github.com/{repository}/commit/{sha}",
            archive_url=archive_url,
            archive_sha256=hashlib.sha256(blob).hexdigest(),
            snapshot_path=str(destination),
            inventory=inventory,
            review_hits=review_hits,
            source_domains=sorted(urls),
            syntax_errors=syntax_errors,
            verdict="NOT_EXECUTED; requires manual source/dependency review and containment",
        )
    except Exception as error:
        record.update(error_type=type(error).__name__, error=str(error), verdict="DO_NOT_EXECUTE")
    return record


def main() -> None:
    with ThreadPoolExecutor(max_workers=3) as executor:
        records = list(executor.map(lambda pair: inspect_snapshot(*pair), CANDIDATES.items()))
    report = {
        "checked_at_utc": datetime.now(timezone.utc).isoformat(),
        "scope": "Immutable source download, path checks, file hashes and static inventory; not malware-free certification",
        "repositories": records,
    }
    target = ROOT / "source_audit_inventory.json"
    target.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({
        "report": str(target),
        "repositories": [{
            "repository": item["repository"], "commit": item.get("commit"),
            "files": len(item.get("inventory", [])), "review_hits": len(item.get("review_hits", [])),
            "syntax_errors": len(item.get("syntax_errors", [])), "error": item.get("error"),
        } for item in records],
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
