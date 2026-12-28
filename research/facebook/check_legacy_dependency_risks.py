"""Inspect current public dependency metadata without installing legacy packages."""

from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import json
from pathlib import Path
import urllib.request


ROOT = Path(__file__).resolve().parent


def get(path):
    request = urllib.request.Request("https://pypi.org/pypi/" + path + "/json", headers={"User-Agent": "LatestEventSchool-dependency-review/1.0"})
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.load(response)


def inspect(name):
    data = get(name)
    return {"package": name, "version": data["info"]["version"],
            "requires_dist": data["info"].get("requires_dist"),
            "vulnerabilities": data.get("vulnerabilities") or [],
            "has_wheel": any(row["filename"].endswith(".whl") for row in data["urls"])}


def main():
    names = ["requests-html", "pyppeteer", "demjson3", "selenium-wire", "blinker", "pyOpenSSL"]
    with ThreadPoolExecutor(max_workers=4) as executor:
        packages = list(executor.map(inspect, names))
    all_urllib = get("urllib3")
    versions = [version for version, files in all_urllib["releases"].items()
                if version.startswith("1.") and all(part.isdecimal() for part in version.split(".")) and files
                and any(not row.get("yanked") for row in files)]
    selected = max(versions, key=lambda value: tuple(map(int, value.split("."))))
    urllib = get("urllib3/" + selected)
    packages.append({"package": "urllib3", "selection": "latest stable 1.x to inspect pyppeteer<2 constraint",
                     "version": selected, "vulnerabilities": urllib.get("vulnerabilities") or []})
    report = {"checked_at_utc": datetime.now(timezone.utc).isoformat(), "packages": packages,
              "scope": "Dependency metadata only; no legacy package was installed or executed"}
    target = ROOT / "legacy_dependency_risks.json"
    target.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"report": str(target), "packages": [{"package": row["package"], "version": row["version"],
          "has_wheel": row.get("has_wheel"), "vulnerability_ids": [v.get("id") for v in row["vulnerabilities"]]} for row in packages]}, indent=2))


if __name__ == "__main__":
    main()
