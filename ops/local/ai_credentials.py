"""Create an ignored Gemini AI API key env file (ops/secrets/ai.env) via terminal prompt."""

import getpass
import os
import re

from foundation import ROOT


def main():
    target = ROOT / "ops/secrets/ai.env"
    if not target.resolve().is_relative_to(ROOT.resolve()) or any(
        p.is_symlink() for p in (target, target.parent, target.parent.parent)
    ):
        raise SystemExit("Credential destination must remain inside this workspace without symlinks")
    if target.exists():
        raise SystemExit(
            "ops/secrets/ai.env already exists; move or remove it intentionally before rotating keys"
        )

    model = input("Gemini model (default gemini-2.5-flash-lite): ").strip() or "gemini-2.5-flash-lite"
    if not re.fullmatch(r"[A-Za-z0-9._-]{3,64}", model):
        raise SystemExit("Invalid model name")

    budget_raw = input("Max AI calls per UTC day (default 30): ").strip() or "30"
    if not budget_raw.isdigit() or not (1 <= int(budget_raw) <= 500):
        raise SystemExit("Daily budget must be 1..500")

    api_key = getpass.getpass("Google AI Studio Gemini API Key (hidden): ").strip()
    if len(api_key) < 16 or any(c in api_key for c in "\r\n "):
        raise SystemExit("Invalid Gemini API key format")

    target.parent.mkdir(parents=True, exist_ok=True)
    fd = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as stream:
            stream.write("# Local Gemini Free-Tier AI key for gray-zone DRL filter (gitignored).\n")
            stream.write("APP_DRL_AI_ENABLED=true\n")
            stream.write(f"APP_DRL_AI_API_KEY={api_key}\n")
            stream.write(f"APP_DRL_AI_MODEL={model}\n")
            stream.write(f"APP_DRL_AI_DAILY_BUDGET={budget_raw}\n")
    finally:
        api_key = ""
    print("Saved ops/secrets/ai.env (gitignored). API key was not printed.")


if __name__ == "__main__":
    main()
