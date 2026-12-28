"""Run the reviewed collector in Docker and export mock-compatible review files."""

from __future__ import annotations

import argparse
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
import json
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import uuid


WORKSPACE = Path(__file__).resolve().parent.parent
PACKAGE = WORKSPACE / "tools" / "facebook_collector"
OUTPUT = WORKSPACE / "experiments"
IMAGE = "latestevent-fb-http:20261228"
sys.dont_write_bytecode = True


@contextmanager
def exclusive_run():
    OUTPUT.mkdir(exist_ok=True)
    lock = OUTPUT / ".facebook_collector.lock"
    try:
        descriptor = os.open(lock, os.O_CREAT | os.O_EXCL | os.O_WRONLY)
    except FileExistsError as error:
        raise RuntimeError("Another run owns experiments/.facebook_collector.lock; do not overlap collectors") from error
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8") as file:
            file.write(json.dumps({"pid": os.getpid(), "started_at": datetime.now(timezone.utc).isoformat()}))
        yield
    finally:
        lock.unlink(missing_ok=True)


def write_atomic(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = None
    try:
        with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", newline="\n", dir=path.parent, delete=False) as file:
            temporary = Path(file.name)
            file.write(text)
        os.replace(temporary, path)
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)


def check_mock(pages):
    from facebook_collector.references import compare_references, parse_references
    path = WORKSPACE / "mock"
    if not path.is_file():
        return {"status": "not_found"}
    raw = path.read_bytes()
    try:
        result = compare_references(parse_references(raw.decode("utf-8-sig")), pages)
    except ValueError as error:
        result = {"status": "could_not_parse_as_reference", "reason": str(error), "note": "mock is data; never evaluated as code"}
    result["reference_sha256"] = hashlib.sha256(raw).hexdigest()
    return result


def security_preflight():
    manifest = json.loads((PACKAGE / "security_manifest.json").read_text(encoding="utf-8"))
    actual_sources = {str(path.relative_to(PACKAGE)).replace("\\", "/") for path in PACKAGE.rglob("*.py")}
    declared_sources = {name for name in manifest["files"] if name.endswith(".py")}
    if actual_sources != declared_sources:
        raise RuntimeError("Source list changed since review; re-review and scan before running")
    allowed_files = set(manifest["files"]) | {"README.md", "security_manifest.json"}
    actual_files = {str(path.relative_to(PACKAGE)).replace("\\", "/") for path in PACKAGE.rglob("*") if path.is_file()}
    if actual_files - allowed_files:
        raise RuntimeError("Unreviewed extra files detected in the mounted package; execution stopped")
    for relative, expected_hash in manifest["files"].items():
        target = (PACKAGE / relative).resolve()
        if not target.is_relative_to(PACKAGE.resolve()) or hashlib.sha256(target.read_bytes()).hexdigest() != expected_hash:
            raise RuntimeError("Collector source/config changed since review; execution stopped")
    if hashlib.sha256(Path(__file__).read_bytes()).hexdigest() != manifest["controller_sha256"]:
        raise RuntimeError("Host controller changed since review; execution stopped")
    scanner = Path(manifest["defender_scanner"])
    trusted_root = Path(r"C:\ProgramData\Microsoft\Windows Defender\Platform").resolve()
    if scanner.name != "MpCmdRun.exe" or not scanner.resolve().is_relative_to(trusted_root) or not scanner.is_file():
        raise RuntimeError("Reviewed Microsoft Defender scanner is unavailable; do not run")
    result = subprocess.run([str(scanner), "-Scan", "-ScanType", "3", "-File", str(WORKSPACE / "tools"), "-DisableRemediation"],
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", timeout=120)
    if result.returncode != 0:
        raise RuntimeError("Antivirus scan did not pass; collector was not started")
    return {"source_manifest_matches": True, "defender_exit_code": result.returncode, "defender_output": result.stdout.strip(),
            "manifest_sha256": hashlib.sha256((PACKAGE / "security_manifest.json").read_bytes()).hexdigest(),
            "reviewed_at": manifest["reviewed_at"],
            "scope": "tools directory", "limitation": "A clean scan and hashes do not prove absence of all malicious behavior"}


def export(report, archive, update_archive=True):
    from facebook_collector.state import apply_report, latest_views
    settings = json.loads((PACKAGE / "config.json").read_text(encoding="utf-8"))
    if update_archive:
        archive, stats = apply_report(archive, report, settings)
        # This single atomic JSON file is the source of truth. Previews can be rebuilt.
        write_atomic(OUTPUT / "facebook_archive.json", json.dumps(archive, ensure_ascii=False, indent=2) + "\n")
        report["archive_update"] = stats
    grouped, feed = latest_views(archive, settings)
    pages = report["pages"]
    report["mock_check"] = check_mock([{"handle": handle, "posts": [row for row in archive["posts"].values() if row["handle"] == handle]}
                                      for handle in grouped])
    complete = all(page["diagnostics"]["status"] == "ok" for page in pages)
    has_warnings = any(page["diagnostics"].get("upstream_warnings") or page["diagnostics"].get("warnings") for page in pages)
    report["status"] = ("ok_with_warnings" if has_warnings else "ok") if complete else "partial"
    report["output_format"] = "Latest JSON is a globally sorted array of link/context; by-page JSON preserves grouped format; archive retains all observations and metadata"
    report["export_index"] = [{"handle": post["handle"], **post["metadata"],
                               "last_seen_at": post["last_seen_at"],
                               "content_retained_from_earlier_observation": post["content_retained_from_earlier_observation"]}
                              for post in feed]
    report["source_health"] = archive["pages"]
    markdown = ["# Facebook latest posts — experiment", "",
                "Tối đa 5 bài/Page, trộn chung và xếp theo thời gian đăng giảm dần. Giờ Việt Nam (UTC+07). Nội dung giữ theo nguồn; không tóm tắt AI.", "",
                "Bản xem lấy từ kho đã lưu; nguồn lỗi vẫn giữ dữ liệu lần trước. Chưa xác nhận bao phủ mọi bài trên Facebook.", ""]
    if report["status"] == "partial":
        markdown.extend(["> Lượt lấy dữ liệu chưa hoàn tất cho mọi Page; xem facebook_fetch_report.json.", ""])
    elif has_warnings:
        markdown.extend(["> Đã lấy đủ số bài yêu cầu. Facebook có trả cảnh báo nguồn; chi tiết và giới hạn nằm trong facebook_fetch_report.json.", ""])
    for source in settings["pages"]:
        health = archive["pages"].get(source["handle"], {})
        markdown.extend([f"- {source['name']}: {health.get('last_status', 'chưa chạy')}; lần lấy thành công: {health.get('last_success_at') or 'chưa có'}."])
    markdown.append("")
    for index, post in enumerate(feed, 1):
        published = datetime.fromtimestamp(post["metadata"]["timestamp"], timezone(timedelta(hours=7)))
        markdown.extend([f"## {index}. {published:%d/%m/%Y %H:%M:%S} — {post['source_name']}", "", "Link: " + post["link"], ""])
        if post["content_retained_from_earlier_observation"]:
            markdown.extend(["> Caption giữ từ lần trước vì lần này nguồn trả rỗng hoặc báo cắt ngắn; cần đối chiếu bài gốc.", ""])
        if post["metadata"].get("explicitly_truncated"):
            markdown.extend(["> Nguồn báo caption bị cắt ngắn; chưa xác nhận đầy đủ nội dung.", ""])
        if post["context"]:
            longest = max([len(match) for match in re.findall(r"`+", post["context"])] or [0])
            fence = "`" * max(3, longest + 1)
            markdown.extend([fence + "text", post["context"], fence, ""])
        else:
            markdown.extend(["*Nguồn chưa trả caption cho bài này. Link vẫn được giữ; công cụ chưa đọc chữ trong ảnh.*", ""])
    clean = [{"link": post["link"], "context": post["context"]} for post in feed]
    write_atomic(OUTPUT / "facebook_latest_posts.json", json.dumps(clean, ensure_ascii=False, indent=2) + "\n")
    write_atomic(OUTPUT / "facebook_posts_by_page.json", json.dumps(grouped, ensure_ascii=False, indent=2) + "\n")
    write_atomic(OUTPUT / "facebook_latest_posts.md", "\n".join(markdown))
    write_atomic(OUTPUT / "facebook_fetch_report.json", json.dumps(report, ensure_ascii=False, indent=2) + "\n")
    if update_archive:
        stamp = datetime.fromisoformat(report["collected_at"]).astimezone(timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")
        write_atomic(OUTPUT / "runs" / (stamp + ".json"), json.dumps(report, ensure_ascii=False, indent=2) + "\n")
    print(json.dumps({"status": report["status"], "pages": [{"handle": page["handle"], "posts": len(page["posts"]),
                      "with_context": sum(bool(post["context"]) for post in page["posts"]),
                      "candidates": page["diagnostics"].get("candidate_count"), "error": page["diagnostics"].get("reason")} for page in pages],
                      "mock_check": report["mock_check"]["status"], "json": str(OUTPUT / "facebook_latest_posts.json"),
                      "archive_update": report.get("archive_update"),
                      "markdown": str(OUTPUT / "facebook_latest_posts.md")}, ensure_ascii=True, indent=2))
    return report["status"]


def run(args):
    security = security_preflight()
    from facebook_collector.state import apply_report, empty_archive, known_posts
    settings = json.loads((PACKAGE / "config.json").read_text(encoding="utf-8"))
    archive_path = OUTPUT / "facebook_archive.json"
    archive = json.loads(archive_path.read_text(encoding="utf-8")) if archive_path.is_file() else empty_archive()
    previous_report = OUTPUT / "facebook_fetch_report.json"
    if not archive_path.is_file() and previous_report.is_file():
        archive, _ = apply_report(archive, json.loads(previous_report.read_text(encoding="utf-8")), settings)
    if args.render_existing:
        write_atomic(archive_path, json.dumps(archive, ensure_ascii=False, indent=2) + "\n")
        export(json.loads(previous_report.read_text(encoding="utf-8")), archive, update_archive=False)
        return 0
    known = {} if args.reconcile else known_posts(archive, [page["handle"] for page in settings["pages"]])
    image = json.loads(subprocess.check_output(["docker", "image", "inspect", IMAGE], text=True, encoding="utf-8"))[0]
    approved_trials = json.loads((WORKSPACE / "research/facebook/runtime_results.json").read_text(encoding="utf-8"))
    if image["Id"] not in {row["image_id"] for row in approved_trials["trials"]}:
        raise SystemExit("Image differs from the dependency-reviewed test image; re-review before execution")
    name = "latestevent-fbcollect-" + uuid.uuid4().hex[:10]
    command = ["docker", "run", "--rm", "-i", "--name", name, "--read-only", "--user", "65534:65534", "--cap-drop", "ALL",
               "--security-opt", "no-new-privileges", "--pids-limit", "64", "--memory", "512m", "--cpus", "1",
               "--network", "bridge", "--tmpfs", "/tmp:rw,noexec,nosuid,size=128m,mode=1777",
               "--mount", f"type=bind,source={PACKAGE},target=/app/facebook_collector,readonly",
               "--env", "PYTHONPATH=/app", "--env", "PYTHONDONTWRITEBYTECODE=1", "--env", "HOME=/tmp/home",
               image["Id"], "python", "-u", "-m", "facebook_collector.cli", "--known-input"]
    if args.reconcile:
        command.append("--reconcile")
    try:
        result = subprocess.run(command, input=json.dumps(known), stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True,
                                encoding="utf-8", errors="replace", timeout=300)
        write_atomic(OUTPUT / "facebook_fetch.log", result.stderr)
        if not result.stdout.strip():
            raise RuntimeError("Collector returned no report; archive unchanged; inspect experiments/facebook_fetch.log")
        report = json.loads(result.stdout)
        report["run_mode"] = "bounded_reconciliation" if args.reconcile else "incremental_with_overlap"
        report["environment"] = {"image_id": image["Id"], "container": name, "non_root": True, "readonly_root": True,
                                 "personal_directories_or_credentials_mounted": False, "container_exit_code": result.returncode}
        report["security_checks"] = security
        return 2 if export(report, archive) == "partial" else 0
    finally:
        subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=15)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--render-existing", action="store_true", help="Regenerate review files without making network requests")
    parser.add_argument("--reconcile", action="store_true", help="Read the whole configured window, ignoring known-ID early stops")
    args = parser.parse_args()
    with exclusive_run():
        return run(args)


if __name__ == "__main__":
    raise SystemExit(main())
