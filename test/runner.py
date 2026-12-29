"""Delegate milestone checks to their real suites; do not duplicate tests."""

import argparse
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
COMMANDS = {
    "M00": [
        ["-m", "unittest", "discover", "-s", "tests/ci", "-p", "test_project_checks.py", "-v"],
        ["tests/ci/check_project.py"],
        ["research/documentation/validate_docs.py"],
    ],
    "M01": [
        ["-m", "unittest", "discover", "-s", "tests/ci", "-p", "test_application_policy.py", "-v"],
        ["tests/ci/check_application.py"],
        ["ops/local/foundation.py", "frontend-check"],
        ["ops/local/foundation.py", "java-check"],
        ["tests/integration/foundation_smoke.py"],
    ],
    "M02": [
        ["tests/contract/check_fixtures.py"],
        ["ops/local/database_checks.py"],
    ],
    "M03": [
        ["tests/contract/check_fixtures.py"],
        ["ops/local/database_checks.py"],
        ["tests/integration/read_api_smoke.py"],
    ],
    "M04": [
        ["ops/local/foundation.py", "java-check"],
        ["-m", "unittest", "discover", "-s", "tests/ci", "-p", "test_collector_preflight.py", "-v"],
    ],
    "M05": [
        ["tests/contract/check_fixtures.py"],
        ["ops/local/database_checks.py"],
        ["tests/integration/read_api_smoke.py"],
    ],
    "M06": [
        ["tests/contract/check_fixtures.py"],
        ["ops/local/foundation.py", "frontend-check"],
        ["ops/local/database_checks.py"],
        ["tests/e2e/m06_e2e.py"],
    ],
    "M07": [
        ["ops/local/foundation.py", "frontend-check"],
        ["ops/local/database_checks.py"],
    ],
}


def main(milestone):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--list", action="store_true", help="List commands without running tests")
    args = parser.parse_args()
    for parts in COMMANDS[milestone]:
        command = [sys.executable, "-B", *parts]
        print(subprocess.list2cmdline(command), flush=True)
        if not args.list:
            result = subprocess.run(command, cwd=ROOT, check=False)
            if result.returncode:
                return result.returncode
    return 0
