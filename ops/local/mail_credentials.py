"""Create an ignored SMTP Email secret env file (ops/secrets/mail.env) via terminal prompts."""

import getpass
import os
import re

from foundation import ROOT


def main():
    target = ROOT / "ops/secrets/mail.env"
    if not target.resolve().is_relative_to(ROOT.resolve()) or any(
        p.is_symlink() for p in (target, target.parent, target.parent.parent)
    ):
        raise SystemExit("Credential destination must remain inside this workspace without symlinks")
    if target.exists():
        raise SystemExit(
            "ops/secrets/mail.env already exists; move or remove it intentionally before rotating credentials"
        )

    host = input("SMTP host (e.g. smtp.gmail.com or smtp-relay.brevo.com): ").strip()
    if not re.fullmatch(r"[A-Za-z0-9.-]{3,128}", host):
        raise SystemExit("Invalid SMTP host")

    port_raw = input("SMTP port [587 for STARTTLS, 465 for SSL] (default 587): ").strip() or "587"
    if not port_raw.isdigit() or not (1 <= int(port_raw) <= 65535):
        raise SystemExit("Invalid SMTP port")
    port = int(port_raw)
    use_ssl = port == 465

    from_addr = input("Sender email address (e.g. yourname@gmail.com): ").strip().lower()
    if not re.fullmatch(r"[a-z0-9._%+-]{1,64}@[a-z0-9.-]{1,185}\.[a-z]{2,24}", from_addr):
        raise SystemExit("Invalid sender email address")

    username = input(f"SMTP username (Enter to use {from_addr}): ").strip() or from_addr
    password = getpass.getpass("SMTP password / App Password (hidden): ").strip()
    if len(password) < 4 or any(c in password for c in "\r\n"):
        raise SystemExit("Invalid SMTP password")

    public_url = input("Public web URL for verify/unsubscribe links (default http://127.0.0.1:5173): ").strip() or "http://127.0.0.1:5173"
    if not re.fullmatch(r"https?://[A-Za-z0-9._:-]+", public_url):
        raise SystemExit("Invalid public base URL")

    target.parent.mkdir(parents=True, exist_ok=True)
    fd = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as stream:
            stream.write("# Local SMTP Email credentials (gitignored). Never commit.\n")
            stream.write("APP_MAIL_ENABLED=true\n")
            stream.write(f"APP_MAIL_SMTP_HOST={host}\n")
            stream.write(f"APP_MAIL_SMTP_PORT={port}\n")
            stream.write(f"APP_MAIL_SMTP_USERNAME={username}\n")
            stream.write(f"APP_MAIL_SMTP_PASSWORD={password}\n")
            stream.write(f"APP_MAIL_FROM_ADDRESS={from_addr}\n")
            stream.write(f"APP_MAIL_SMTP_STARTTLS={'false' if use_ssl else 'true'}\n")
            stream.write(f"APP_MAIL_SMTP_SSL={'true' if use_ssl else 'false'}\n")
            stream.write(f"APP_PUBLIC_BASE_URL={public_url}\n")
    finally:
        password = ""
    print("Saved ops/secrets/mail.env (gitignored). SMTP password was not printed.")


if __name__ == "__main__":
    main()
