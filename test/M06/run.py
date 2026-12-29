"""Run the real M06 contract, frontend, backend/DB and Chromium E2E suite."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import runner

if __name__ == "__main__":
    raise SystemExit(runner.main("M06"))
