"""Start a real Chromium check against the running local app. Password is prompted, never stored."""
import getpass
import argparse
import json
from pathlib import Path
import subprocess
import sys
import uuid

from foundation import ROOT, TOOLCHAINS


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--run-source-check',action='store_true',help='After sign-in, test validation/enable/sync/history for the two confirmed SGU/CNTT Pages, then keep the authenticated browser in RAM for follow-up checks. Ctrl+C stops it. This updates those local sources.')
    args=parser.parse_args()
    folder=ROOT/".cache/local-admin-browser"
    if not folder.resolve().is_relative_to(ROOT.resolve()) or folder.is_symlink():
        raise SystemExit("Unsafe browser output directory")
    folder.mkdir(parents=True,exist_ok=True)
    # Never replay a scenario left by a previous browser session.
    (folder/'command.json').unlink(missing_ok=True)
    if args.run_source_check:
        (folder/'command.json').write_text((ROOT/'tests/e2e/local-admin-source-check.json').read_text(encoding='utf-8'),encoding='utf-8')
    template=(ROOT/"tests/e2e/m06-e2e.mjs").read_text(encoding="utf-8")
    if template.count("async function run() {") != 1:
        raise SystemExit("Browser helper changed; review the checker before running")
    prefix=template.split("async function run() {")[0]
    prefix=prefix.replace("const ADMIN_USERNAME = process.env.E2E_ADMIN_USERNAME || 'e2e-admin';", "const AUTH=JSON.parse(fs.readFileSync(0,'utf8'));\nconst ADMIN_USERNAME=AUTH.username;")
    prefix=prefix.replace("const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD || '';", "const ADMIN_PASSWORD=AUTH.password;")
    if "const AUTH=" not in prefix:
        raise SystemExit("Credential transport was not initialized")
    driver=folder/"driver.mjs"
    driver.write_text(prefix+(ROOT/"tests/e2e/local-admin-worker.mjs").read_text(encoding="utf-8"),encoding="utf-8")
    username=input("Local admin username [admin]: ").strip() or "admin"
    password=getpass.getpass("Local admin password (not saved): ")
    if not password:
        raise SystemExit("No password supplied; browser was not started")
    name="latestevent-admin-browser-"+uuid.uuid4().hex[:10]
    cmd=["docker","run","--rm","-i","--name",name,"--network","latestevent-dev_internal",
         "--read-only","--user","1001:1001","--cap-drop","ALL","--security-opt","no-new-privileges",
         "--memory","1024m","--cpus","2","--pids-limit","256","--tmpfs","/tmp:rw,nosuid,nodev,size=256m,mode=1777",
         "--mount",f"type=bind,source={folder.resolve()},target=/out",
         "--mount",f"type=bind,source={driver.resolve()},target=/probe.mjs,readonly",
         "--env","HOME=/tmp","--env","XDG_CONFIG_HOME=/tmp/config","--env","XDG_CACHE_HOME=/tmp/cache",
         "--env","FRONTEND_BASE_URL=http://dev-ui.localhost:5173",
         "--entrypoint","node",TOOLCHAINS["images"]["playwright"],"/probe.mjs"]
    print("Opening the running local website. Keep this terminal open; Ctrl+C stops the checker.",flush=True)
    process=None
    try:
        process=subprocess.Popen(cmd,cwd=ROOT,stdin=subprocess.PIPE)
        payload=json.dumps({"username":username,"password":password}).encode("utf-8")
        password=None
        process.stdin.write(payload);process.stdin.close();payload=None
        return process.wait()
    except KeyboardInterrupt:
        return 130
    finally:
        password=None
        subprocess.run(["docker","rm","-f",name],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=20)
        if process and process.poll() is None:
            process.terminate();process.wait(timeout=10)


if __name__=="__main__":
    raise SystemExit(main())
