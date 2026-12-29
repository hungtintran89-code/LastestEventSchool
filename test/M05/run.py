"""Run the real M05 database, Redis, auth and recovery suite; no live source requests."""
from pathlib import Path
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import runner
if __name__=="__main__":
    raise SystemExit(runner.main("M05"))
