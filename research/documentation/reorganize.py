"""One-time, workspace-bounded documentation migration; no network or subprocesses."""

from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = ROOT / "docs" / "archive"
OLD_DOCS = [
    "00_TOM_TAT_Y_TUONG.md", "01_DANH_GIA_KHA_THI.md", "02_TRAI_NGHIEM_VA_WORKFLOW.md",
    "03_PHAM_VI_MVP.md", "04_KHAO_SAT_NGUON.md", "05_KIEM_CHUNG_VA_RA_MAT.md",
    "06_VAN_HANH_VA_MO_RONG.md", "07_WORKFLOW_TONG_THE.md", "08_WORKFLOW_HE_THONG.md",
    "07_LAY_TIN_FACEBOOK.md", "08_KET_QUA_CHAY_THU_REPO_FACEBOOK.md",
]


def checked(path):
    resolved = path.resolve()
    if not resolved.is_relative_to(ROOT) or path.is_symlink():
        raise ValueError("Documentation path escaped the workspace or is a symlink")
    return resolved


def main():
    moves = {checked(ROOT / "docs" / name): checked(ARCHIVE / name) for name in OLD_DOCS}
    moves[checked(ROOT / "Y_TUONG_DU_AN.md")] = checked(ARCHIVE / "Y_TUONG_DU_AN.md")
    copies = {checked(ROOT / "idea" / name): checked(ARCHIVE / ("IDEA_" + name)) for name in
              ["04_FACEBOOK_COLLECTION_IDEA.md", "06_FIVE_POST_SYNC_PROPOSAL.md"]}
    if any(target.exists() for target in [*moves.values(), *copies.values()]):
        raise RuntimeError("Archive targets already exist; this migration is intentionally one-time")
    paths = set((ROOT / "docs").rglob("*.md")) | set((ROOT / "idea").glob("*.md"))
    paths.update(ROOT / name for name in ["README.md", "Y_TUONG_DU_AN.md", "experiments/README.md",
                                         "research/facebook/README.md", "tools/facebook_collector/README.md"])
    originals = {checked(path): path.read_bytes() for path in paths if path.is_file()}
    for source in [*moves, *copies]:
        if source not in originals:
            raise RuntimeError("An expected source document is unavailable")

    def relocate_links(text, old_path, new_path):
        def replace(match):
            target = match.group(1)
            if not target or target.startswith(("#", "/")) or ":" in target:
                return match.group(0)
            path_part, marker, fragment = target.partition("#")
            resolved = (old_path.parent / unquote(path_part)).resolve()
            destination = moves.get(resolved, resolved)
            if not destination.is_relative_to(ROOT):
                return match.group(0)
            relative = os.path.relpath(destination, new_path.parent).replace("\\", "/")
            return "](" + relative + (marker + fragment if marker else "") + ")"
        return re.sub(r"\]\(([^)\n]+)\)", replace, text)

    banner = "> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.\n\n"
    outputs = {}
    records = []
    for source, raw in originals.items():
        destination = moves.get(source, source)
        body = relocate_links(raw.decode("utf-8-sig"), source, destination)
        outputs[destination] = (banner if source in moves else "") + body
        if source in moves:
            records.append({"old_path": source.relative_to(ROOT).as_posix(), "archive_path": destination.relative_to(ROOT).as_posix(),
                            "operation": "move", "original_sha256": hashlib.sha256(raw).hexdigest()})
    for source, destination in copies.items():
        outputs[destination] = banner + relocate_links(originals[source].decode("utf-8-sig"), source, destination)
        records.append({"old_path": source.relative_to(ROOT).as_posix(), "archive_path": destination.relative_to(ROOT).as_posix(),
                        "operation": "snapshot_before_summary_update", "original_sha256": hashlib.sha256(originals[source]).hexdigest()})
    ARCHIVE.mkdir(parents=True, exist_ok=True)
    for source, destination in moves.items():
        # Both absolute paths were checked above; never replace an existing file.
        source.rename(destination)
    for path, content in outputs.items():
        with path.open("w", encoding="utf-8", newline="\n") as file:
            file.write(content)
    for record in records:
        target = ROOT / record["archive_path"]
        source = ROOT / record["old_path"]
        expected = banner + relocate_links(originals[source].decode("utf-8-sig"), source, target)
        assert target.read_text(encoding="utf-8") == expected, "Archive content was not preserved"
        record["archived_sha256"] = hashlib.sha256(target.read_bytes()).hexdigest()
    (ARCHIVE / "MIGRATION_MANIFEST.json").write_text(json.dumps({
        "migrated_at": datetime.now(timezone.utc).isoformat(),
        "content_policy": "Original text retained; added historical notice and updated relative Markdown link targets only",
        "documents": records}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"moved": len(moves), "snapshotted": len(copies), "archive_content_checks": "passed"}))


if __name__ == "__main__":
    main()
