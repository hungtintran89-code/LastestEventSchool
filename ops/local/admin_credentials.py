"""Create an ignored admin hash env file from a terminal password prompt, with no network."""
import argparse
import getpass
import os
from pathlib import Path
import re
import subprocess
import uuid
from collector_sample import verify_review
from foundation import ROOT, TOOLCHAINS

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--username", required=True)
    args=parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9._-]{1,64}",args.username):
        parser.error("Username must be 1-64 letters, digits, '.', '_' or '-'")
    verify_review()
    target=ROOT/"ops/secrets/admin.env"
    if not target.resolve().is_relative_to(ROOT.resolve()) or any(p.is_symlink() for p in (target, target.parent, target.parent.parent)):
        parser.error("Credential destination must remain inside this workspace without symlinks")
    if target.exists():
        parser.error("admin.env already exists; move it aside intentionally before rotating credentials")
    password=getpass.getpass("New admin password (16-72 UTF-8 bytes): ")
    if len(password)<16 or len(password.encode("utf-8"))>72 or any(ord(c)<32 for c in password) or password!=getpass.getpass("Confirm password: "):
        parser.error("Password bounds/confirmation did not match")
    name="latestevent-admin-hash-"+uuid.uuid4().hex[:10]
    command=["docker","run","--rm","-i","--name",name,"--network","none","--read-only","--user","65534:65534",
             "--cap-drop","ALL","--security-opt","no-new-privileges","--memory","256m","--cpus","1","--pids-limit","64",
             "--tmpfs","/tmp:rw,noexec,nosuid,nodev,size=16m,mode=1777","--mount",f"type=bind,source={ROOT/'backend/target/latesteventschool-backend.jar'},target=/app/backend.jar,readonly",
             "--entrypoint","java",TOOLCHAINS["images"]["maven"],"-Dloader.main=vn.sgunotice.cli.AdminPasswordHash","-cp","/app/backend.jar","org.springframework.boot.loader.launch.PropertiesLauncher"]
    try:
        result=subprocess.run(command,input=password.encode("utf-8"),capture_output=True,timeout=30,cwd=ROOT)
    finally:
        password=None
        subprocess.run(["docker","rm","-f",name],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=20)
    hashed=result.stdout.decode("ascii","strict")
    if result.returncode or not re.fullmatch(r"\{bcrypt\}\$2[aby]\$1[0-5]\$[./A-Za-z0-9]{53}",hashed):
        raise RuntimeError("Hash generation failed; no credentials were saved")
    target.parent.mkdir(parents=True,exist_ok=True)
    # Compose --env-file supports literal single-quoted values, including the BCrypt dollar signs.
    fd=os.open(target,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
    with os.fdopen(fd,"w",encoding="utf-8",newline="\n") as stream:
        stream.write("APP_ADMIN_ENABLED=true\nAPP_ADMIN_USERNAME="+args.username+"\nAPP_ADMIN_PASSWORD_HASH='"+hashed+"'\n")
    print("Saved ops/secrets/admin.env (hash only). Plaintext password was not saved.")

if __name__=="__main__":
    main()
