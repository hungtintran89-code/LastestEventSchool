"""Review resolved package sources before installation; no package execution."""

import json
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[2]


def main():
    lock = json.loads((ROOT / "frontend/package-lock.json").read_text(encoding="utf-8"))
    errors, scripts = [], []
    for path, row in lock["packages"].items():
        if not path:
            continue
        source = urlparse(row.get("resolved", ""))
        if (
            source.scheme != "https"
            or source.hostname != "registry.npmjs.org"
            or source.username is not None
            or source.password is not None
            or source.port is not None
            or source.query != ""
            or source.fragment != ""
            or not source.path.endswith(".tgz")
        ):
            errors.append("Unreviewed package origin: " + path)
        if not row.get("integrity", "").startswith("sha512-"):
            errors.append("Missing SHA-512 integrity: " + path)
        if row.get("hasInstallScript"):
            scripts.append({"path": path, "version": row["version"]})
    result = {"packages": len(lock["packages"]) - 1, "errors": errors, "source_checks_passed": not errors,
              "install_scripts_present_but_disabled": scripts,
              "limits": "Registry/integrity/lifecycle review is not proof of absence of malicious code; audit, antivirus and isolated execution are additional controls"}
    (ROOT / "research/m01/npm_lock_review.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, indent=2))
    raise SystemExit(1 if errors else 0)


if __name__ == "__main__":
    main()
