"""Run the real M07 Telegram outbox, mock HTTP, frontend CTA/Admin and DB suite."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import runner

if __name__ == "__main__":
    raise SystemExit(runner.main("M07"))
