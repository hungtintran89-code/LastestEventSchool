"""Fail-closed checks for the local live-sample launcher; no Docker or network calls."""

import hashlib
import importlib.util
import json
from contextlib import contextmanager
from pathlib import Path
import shutil
import unittest
import uuid

ROOT = Path(__file__).resolve().parents[2]
TEMP = (ROOT / "tests/reports/m04-unit").resolve()
if not TEMP.is_relative_to(ROOT):
    raise ValueError("Test temporary files must stay within workspace")
spec = importlib.util.spec_from_file_location("collector_sample", ROOT / "ops/local/collector_sample.py")
sample = importlib.util.module_from_spec(spec)
spec.loader.exec_module(sample)


@contextmanager
def workspace_temp():
    # Windows sandbox token cannot use Python's mode-0700 temporary ACL.
    # Use inherited workspace ACLs and verify the exact target before cleanup.
    path = TEMP / ("case-" + uuid.uuid4().hex)
    if path.resolve().parent != TEMP or not path.resolve().is_relative_to(ROOT):
        raise ValueError("Unsafe temporary directory")
    path.mkdir()
    try:
        yield path
    finally:
        if path.resolve() != path or path.parent != TEMP or path.is_symlink():
            raise ValueError("Refusing cleanup of changed temporary target")
        shutil.rmtree(path)


class CollectorPreflightTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        TEMP.mkdir(parents=True, exist_ok=True)

    def prepare(self, root):
        for relative, content in [("backend/target/latesteventschool-backend.jar", b"fixture binary"),
                                  ("ops/local/collector_sample.py", b"fixture reviewed launcher")]:
            path = root / relative
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
        review = {"schemaVersion": 1, "defenderExitCode": 0, "runtimeAdvisoryCount": 0, "runtimeAuditPassed": True,
                  "jarSha256": hashlib.sha256(b"fixture binary").hexdigest(),
                  "reviewedFiles": {"ops/local/collector_sample.py": hashlib.sha256(b"fixture reviewed launcher").hexdigest()}}
        path = root / "research/m04/security_review.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(review), encoding="utf-8")
        return path, review

    def test_accepts_exact_reviewed_state_but_rejects_changed_binary(self):
        with workspace_temp() as tmp:
            root = Path(tmp)
            self.assertTrue(root.resolve().is_relative_to(TEMP))
            self.prepare(root)
            sample.verify_review(root)
            (root / "backend/target/latesteventschool-backend.jar").write_bytes(b"unreviewed binary")
            with self.assertRaises(ValueError):
                sample.verify_review(root)

    def test_rejects_changed_launcher_and_failed_scan(self):
        with workspace_temp() as tmp:
            root = Path(tmp)
            self.assertTrue(root.resolve().is_relative_to(TEMP))
            path, review = self.prepare(root)
            (root / "ops/local/collector_sample.py").write_bytes(b"changed")
            with self.assertRaises(ValueError):
                sample.verify_review(root)
            self.prepare(root)
            review["defenderExitCode"] = 2
            path.write_text(json.dumps(review), encoding="utf-8")
            with self.assertRaises(ValueError):
                sample.verify_review(root)

    def test_rejects_missing_review_and_advisory_match(self):
        with workspace_temp() as tmp:
            root = Path(tmp)
            self.assertTrue(root.resolve().is_relative_to(TEMP))
            with self.assertRaises(OSError):
                sample.verify_review(root)
            path, review = self.prepare(root)
            review["runtimeAdvisoryCount"] = 1
            path.write_text(json.dumps(review), encoding="utf-8")
            with self.assertRaises(ValueError):
                sample.verify_review(root)

    def test_readable_export_cannot_render_upstream_scripts(self):
        text = sample.markdown({"fetchedAt": "2026-12-29T00:00:00Z", "sources": [{
            "sourceKey": "fixture", "status": "WARNING", "collectedCount": 1, "errorCode": None,
            "warningCodes": [], "previewIds": ["1"], "posts": [{"externalId": "1", "title": "<script>bad</script>",
            "publishedAt": None, "observedAt": "2026-12-29T00:00:00Z", "publicationPrecision": "UNKNOWN",
            "originalUrl": "https://example.invalid/post/1", "contentState": "PRESENT", "content": "<img src=x onerror=bad>"}]}]})
        self.assertNotIn("<script>", text)
        self.assertNotIn("<img", text)
        self.assertIn("&lt;script&gt;", text)
        self.assertIn("publication date unknown", text)

    def test_day_precision_displays_vietnam_date_without_fabricated_time(self):
        text = sample.markdown({"fetchedAt": "2026-12-29T00:00:00Z", "sources": [{
            "sourceKey": "fixture", "status": "WARNING", "collectedCount": 1, "errorCode": None,
            "warningCodes": [], "previewIds": ["1"], "posts": [{"externalId": "1", "title": "Notice",
            "publishedAt": "2026-12-24T17:00:00Z", "observedAt": "2026-12-29T00:00:00Z", "publicationPrecision": "DAY",
            "originalUrl": "https://example.invalid/1", "contentState": "PRESENT", "content": "Text"}]}]})
        self.assertIn("25/12/2026 (publication date only; source gives no time)", text)
        self.assertNotIn("00:00:00 UTC+07:00", text)
