"""M08 maintenance regression tests; real VM restore is recorded separately."""
from contextlib import contextmanager
import importlib.util
import json
from pathlib import Path, PurePosixPath
import shutil
import subprocess
import sys
import unittest
from unittest import mock
import uuid

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("maintenance", ROOT / "ops/prod/maintenance.py")
ops = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(ops)


@contextmanager
def scratch():
    base = (ROOT / "tests/reports").resolve()
    base.mkdir(exist_ok=True)
    directory = base / ("m08-test-" + uuid.uuid4().hex)
    directory.mkdir()
    try:
        yield directory
    finally:
        resolved = directory.resolve()
        assert resolved.is_relative_to(base)
        shutil.rmtree(resolved)


class MaintenanceTests(unittest.TestCase):
    def test_cron_preserves_other_jobs_and_reinstallation_is_idempotent(self):
        original = "MAILTO=ops@example.invalid\n15 4 * * * /bin/true\n"
        once = ops.cron_text(original, PurePosixPath("/opt/latesteventschool"))
        self.assertTrue(once.startswith(original))
        self.assertEqual(ops.cron_text(once, PurePosixPath("/opt/latesteventschool")), once)
        self.assertEqual(once.count(ops.START), 1)
        self.assertIn("0 2 * * *", once)
        self.assertIn("30 3 * * 0", once)
        self.assertIn("* * * * *", once)

    def test_rejects_malformed_cron_block(self):
        for text in (ops.START, ops.END, ops.END + ops.START, ops.START * 2 + ops.END):
            with self.subTest(text=text), self.assertRaises(ops.OperationError):
                ops.cron_text(text, PurePosixPath("/opt/latesteventschool"))

    def test_rejects_cron_shell_metacharacters(self):
        for path in ("/opt/a b", "/opt/a%date", "/opt/a;whoami"):
            with self.subTest(path=path), self.assertRaises(ops.OperationError):
                ops.cron_text("", PurePosixPath(path))

    def test_atomic_json_round_trip(self):
        with scratch() as directory:
            path = directory / "result.json"
            ops.atomic_json(path, {"ok": True})
            ops.atomic_json(path, {"ok": False})
            self.assertEqual(json.loads(path.read_text()), {"ok": False})
            self.assertEqual(list(directory.glob("*.tmp")), [])

    def test_checksum_required_and_corruption_rejected(self):
        with scratch() as directory:
            backup_dir = directory / "backups"
            backup_dir.mkdir()
            path = backup_dir / "sgunotice-test.dump"
            path.write_bytes(b"reviewed-dump")
            ops.atomic_json(path.with_suffix(".dump.json"), {"sha256": ops.digest(path)})
            self.assertEqual(ops.choose_backup(directory), path.resolve())
            path.write_bytes(b"corrupted")
            with self.assertRaisesRegex(ops.OperationError, "checksum"):
                ops.choose_backup(directory)

    def test_backup_path_cannot_escape_directory(self):
        with scratch() as directory:
            (directory / "backups").mkdir()
            outside = directory / "unrelated.dump"
            outside.write_bytes(b"not a managed backup")
            with self.assertRaises(ops.OperationError):
                ops.choose_backup(directory, outside)

    def test_missing_completed_backup_is_explicit(self):
        with scratch() as directory:
            (directory / "backups").mkdir()
            (directory / "backups/sgunotice-incomplete.dump").write_bytes(b"partial")
            with self.assertRaisesRegex(ops.OperationError, "no completed"):
                ops.choose_backup(directory)

    def test_command_failure_does_not_echo_secret_output(self):
        result = subprocess.CompletedProcess(["docker"], 1, b"", b"SECRET-MATERIAL")
        with mock.patch.object(ops.subprocess, "run", return_value=result):
            with self.assertRaises(ops.OperationError) as raised:
                ops.command(["docker", "exec"])
        self.assertNotIn("SECRET", str(raised.exception))

    def test_cannot_read_cron_does_not_install_new_one(self):
        result = subprocess.CompletedProcess(["crontab", "-l"], 1, "", "permission denied")
        with scratch() as directory, mock.patch.object(ops.subprocess, "run", return_value=result) as call:
            with self.assertRaises(ops.OperationError):
                ops.install_cron(directory)
            self.assertEqual(call.call_count, 1)

    def test_counts_query_targets_requested_database(self):
        with mock.patch.object(ops, "pg", return_value=b'{"migrations": 8}') as pg:
            self.assertEqual(ops.db_counts(Path("/opt/demo"), "sgu_restore_test"), {"migrations": 8})
            self.assertEqual(pg.call_args.args[2], "sgu_restore_test")


if __name__ == "__main__":
    unittest.main(verbosity=2)
