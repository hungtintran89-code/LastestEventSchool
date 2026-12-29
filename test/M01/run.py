"""Run the existing M01 application and integration suites."""

from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from runner import main

if __name__ == "__main__":
    raise SystemExit(main("M01"))
