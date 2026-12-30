"""Bootstrap tests exercise empty-target guards, SQL streams and rollback."""
import importlib.util
import io
from pathlib import Path
import sys
import unittest
from unittest import mock

from test_maintenance import scratch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "ops/prod"))
import maintenance as ops
import bootstrap_database as bootstrap


class BootstrapTests(unittest.TestCase):
    def prepare(self, root):
        (root / "imports").mkdir()
        (root / "backups").mkdir()
        (root / "monitoring").mkdir()
        path = root / "imports/source.dump"
        path.write_bytes(b"new-dump")
        (root / "backups/previous.dump").write_bytes(b"old-dump")
        return ["bootstrap_database.py", "--root", str(root), "--dump", str(path),
                "--sha256", ops.digest(path), "--public-url", "https://demo.example.invalid",
                "--expected-posts", "148", "--apply"]

    def test_nonempty_target_never_stops_service_or_backs_up(self):
        with scratch() as root:
            argv = self.prepare(root)
            with mock.patch.object(sys, "argv", argv), \
                 mock.patch.object(ops, "db_counts", return_value={"announcements": 1,"sources": 0,"faculties": 0}), \
                 mock.patch.object(ops, "pg", return_value=b"0"), \
                 mock.patch.object(ops, "compose") as compose, mock.patch.object(ops, "backup") as backup:
                with self.assertRaisesRegex(ops.OperationError, "not empty"):
                    bootstrap.main()
                compose.assert_not_called()
                backup.assert_not_called()

    def test_bad_checksum_makes_no_database_calls(self):
        with scratch() as root:
            argv = self.prepare(root)
            argv[argv.index("--sha256") + 1] = "0" * 64
            with mock.patch.object(sys, "argv", argv), mock.patch.object(ops, "pg") as pg:
                with self.assertRaisesRegex(ops.OperationError, "checksum"):
                    bootstrap.main()
                pg.assert_not_called()

    def test_success_passes_real_file_descriptor_to_sql_subprocess(self):
        with scratch() as root:
            argv = self.prepare(root)
            saw_sql_stream = []

            def pg(_root, script, *args, **kwargs):
                if "count(*) from notification_subscriptions" in str(args):
                    return b"0"
                if "base_url=" in script:
                    stream = kwargs["stdin"]
                    self.assertGreaterEqual(stream.fileno(), 0)
                    self.assertIn(b":'base_url'", stream.read())
                    saw_sql_stream.append(True)
                return b""

            before = {"announcements": 0,"sources": 0,"faculties": 0,"migrations": 7}
            after = {"announcements": 148,"sources": 5,"faculties": 4,"migrations": 7}
            with mock.patch.object(sys, "argv", argv), mock.patch.object(ops, "pg", side_effect=pg), \
                 mock.patch.object(ops, "db_counts", side_effect=[before, after]), \
                 mock.patch.object(ops, "backup", return_value={"file":"previous.dump"}), \
                 mock.patch.object(ops, "compose") as compose, \
                 mock.patch.object(bootstrap.urllib.request, "urlopen", return_value=io.BytesIO(b'{"status":"UP"}')), \
                 mock.patch.object(sys, "stdout", new_callable=io.StringIO):
                self.assertEqual(bootstrap.main(), 0)
            self.assertEqual(saw_sql_stream, [True])
            self.assertEqual(compose.call_args.args[1:], ("start", "backend"))
            self.assertTrue((root / "monitoring/bootstrap.json").exists())

    def test_failed_import_rolls_back_previous_dump_and_restarts_backend(self):
        with scratch() as root:
            argv = self.prepare(root)
            dumps = []

            def pg(_root, script, *args, **kwargs):
                if "count(*) from notification_subscriptions" in str(args):
                    return b"0"
                if "pg_restore --clean" in script:
                    dumps.append(kwargs["stdin"].read())
                    if len(dumps) == 1:
                        raise ops.OperationError("simulated restore failure")
                return b""

            with mock.patch.object(sys, "argv", argv), mock.patch.object(ops, "pg", side_effect=pg), \
                 mock.patch.object(ops, "db_counts", return_value={"announcements":0,"sources":0,"faculties":0}), \
                 mock.patch.object(ops, "backup", return_value={"file":"previous.dump"}), \
                 mock.patch.object(ops, "compose") as compose:
                with self.assertRaisesRegex(ops.OperationError, "simulated"):
                    bootstrap.main()
            self.assertEqual(dumps, [b"new-dump", b"old-dump"])
            self.assertEqual(compose.call_args.args[1:], ("start", "backend"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
