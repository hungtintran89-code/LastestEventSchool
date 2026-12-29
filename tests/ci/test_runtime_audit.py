"""Check that the advisory gate cannot report green for incomplete results."""

import importlib.util
from pathlib import Path
import unittest

SPEC = importlib.util.spec_from_file_location("runtime_audit", Path(__file__).resolve().parents[2] / "ops/security/audit_maven.py")
AUDIT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(AUDIT)


class RuntimeAuditTest(unittest.TestCase):
    def test_accepts_complete_no_match_and_preserves_matches(self):
        packages = [{"name": "example:fixture", "version": "1.0.0"}]
        self.assertEqual(AUDIT.findings_for(packages, {"results": [{}]}), [])
        self.assertEqual(AUDIT.findings_for(packages, {"results": [{"vulns": [{"id": "SYNTHETIC-ADVISORY"}]}]})[0]["id"], "SYNTHETIC-ADVISORY")

    def test_refuses_incomplete_or_error_response(self):
        packages = [{"name": "example:fixture", "version": "1.0.0"}]
        for result in ({}, {"results": []}, {"results": [{"error": {}}]}, {"results": [{"next_page_token": "more"}]}):
            with self.subTest(result=result), self.assertRaises(ValueError):
                AUDIT.findings_for(packages, result)

    def test_refuses_malformed_advisory(self):
        with self.assertRaises(ValueError):
            AUDIT.findings_for([{"name": "example:fixture", "version": "1"}], {"results": [{"vulns": [{}]}]})
