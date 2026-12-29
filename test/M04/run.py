"""Run M04 parser/adapter/transport regression checks offline; never fetch live sources."""

from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import runner

if __name__ == "__main__":
    raise SystemExit(runner.main("M04"))
