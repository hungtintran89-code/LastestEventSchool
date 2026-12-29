"""Create an ignored Telegram Bot secret env file (ops/secrets/telegram.env) via terminal prompts."""

import getpass
import os
import re

from foundation import ROOT


def main():
    target = ROOT / "ops/secrets/telegram.env"
    if not target.resolve().is_relative_to(ROOT.resolve()) or any(
        p.is_symlink() for p in (target, target.parent, target.parent.parent)
    ):
        raise SystemExit("Credential destination must remain inside this workspace without symlinks")
    if target.exists():
        raise SystemExit(
            "ops/secrets/telegram.env already exists; move or remove it intentionally before rotating credentials"
        )

    bot_username = input("Telegram Bot username (without @, e.g. sgunotice_bot): ").strip().lstrip("@")
    if not re.fullmatch(r"[A-Za-z0-9_]{5,64}", bot_username):
        raise SystemExit("Invalid Telegram bot username")

    bot_token = getpass.getpass("Telegram Bot Token from @BotFather (hidden): ").strip()
    if not re.fullmatch(r"[0-9]{5,16}:[A-Za-z0-9_-]{20,64}", bot_token):
        raise SystemExit("Invalid Telegram bot token format")

    enable_worker = input("Enable background notification dispatcher? [y/N]: ").strip().lower() == "y"

    target.parent.mkdir(parents=True, exist_ok=True)
    fd = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as stream:
            stream.write("# Local Telegram Bot credentials (gitignored). Never commit.\n")
            stream.write(f"APP_TELEGRAM_BOT_USERNAME={bot_username}\n")
            stream.write(f"APP_TELEGRAM_BOT_TOKEN={bot_token}\n")
            stream.write(
                f"APP_TELEGRAM_DISPATCHER_ENABLED={'true' if enable_worker else 'false'}\n"
            )
    finally:
        bot_token = ""
    print("Saved ops/secrets/telegram.env (gitignored). Bot token was not printed.")


if __name__ == "__main__":
    main()
