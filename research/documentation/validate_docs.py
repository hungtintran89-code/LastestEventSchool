"""Check local doc links and preserved evidence without executing project code."""

from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parents[2]


def main():
    paths = set()
    excluded = {"node_modules", "target", "dist", ".git", ".venv", "__pycache__", "quarantine", "downloads"}
    for name in ("docs", "idea", "progress", "frontend", "backend", "crawler", "contracts", "ops", "tests", "test", ".github"):
        for directory, children, names in os.walk(ROOT / name):
            children[:] = [child for child in children if child not in excluded]
            paths.update(Path(directory) / file for file in names if file.endswith(".md") and
                         not ((ROOT / "tests/reports") in (Path(directory), *Path(directory).parents) and file != "README.md"))
    paths.update(ROOT / name for name in ["README.md", "Y_TUONG_DU_AN.md", "experiments/README.md",
                                         "tools/facebook_collector/README.md", "research/facebook/README.md",
                                         "research/documentation/README.md", "AGENTS.md"])
    broken, escaped, count = [], [], 0
    for path in sorted(paths):
        if not path.is_file():
            broken.append({"file": str(path.relative_to(ROOT)), "target": "document missing"})
            continue
        text = path.read_text(encoding="utf-8-sig")
        for match in re.finditer(r"\]\(([^)\n]+)\)", text):
            target = match.group(1)
            if not target or target.startswith("#") or ":" in target:
                continue
            destination = (path.parent / unquote(target.split("#", 1)[0])).resolve()
            count += 1
            row = {"file": path.relative_to(ROOT).as_posix(), "target": target}
            if not destination.is_relative_to(ROOT):
                escaped.append(row)
            elif not destination.exists():
                broken.append(row)
            else:
                rel_dest = destination.relative_to(ROOT).as_posix()
                ephemeral = (
                    (rel_dest.startswith("tests/reports/") and rel_dest != "tests/reports/README.md")
                    or rel_dest.startswith((".cache/", "backend/target/", "crawler/target/", "frontend/dist/", "frontend/node_modules/"))
                )
                if ephemeral:
                    broken.append({**row, "reason": "ephemeral/gitignored path breaks clean CI checkouts"})
    migration = json.loads((ROOT / "docs/archive/MIGRATION_MANIFEST.json").read_text(encoding="utf-8"))
    changed_archive = [entry["archive_path"] for entry in migration["documents"]
                       if hashlib.sha256((ROOT / entry["archive_path"]).read_bytes()).hexdigest() != entry["archived_sha256"]]
    package = ROOT / "tools/facebook_collector"
    manifest = json.loads((package / "security_manifest.json").read_text(encoding="utf-8"))
    changed_runtime = [relative for relative, expected in manifest["files"].items()
                       if hashlib.sha256((package / relative).read_bytes()).hexdigest() != expected]
    if hashlib.sha256((ROOT / "tools/run_facebook_experiment.py").read_bytes()).hexdigest() != manifest["controller_sha256"]:
        changed_runtime.append("tools/run_facebook_experiment.py")
    result = {"checked_at": datetime.now(timezone.utc).isoformat(), "markdown_files_checked": len(paths),
              "local_links_checked": count, "broken_links": broken, "links_outside_workspace": escaped,
              "archived_documents_checked": len(migration["documents"]), "changed_archive_documents": changed_archive,
              "changed_runtime_files": changed_runtime,
              "checks_passed": not any([broken, escaped, changed_archive, changed_runtime]),
              "scope": "Documentation links, archive hashes and unchanged reviewed runtime; no network, scraper execution or application tests",
              "build_readiness": "See progress/STATUS.md and docs/06_DECISIONS.md; documentation checks do not certify production readiness"}
    (ROOT / "research/documentation/validation_report.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, ensure_ascii=True, indent=2))
    raise SystemExit(0 if result["checks_passed"] else 1)


if __name__ == "__main__":
    main()
