"""Reject privilege escalation and silently omitted build gates in PR CI."""

from pathlib import Path
import unittest

from check_application import validate_workflow

WORKFLOW = (Path(__file__).resolve().parents[2] / ".github/workflows/application-checks.yml").read_text(encoding="utf-8")


class ApplicationPolicyTest(unittest.TestCase):
    def test_current_workflow_has_all_gates(self):
        self.assertEqual(validate_workflow(WORKFLOW), [])

    def test_rejects_privileged_pr_execution_and_failure_bypass(self):
        for token in ("pull_request_target", "self-hosted", "continue-on-error", "${{ secrets.DEPLOY_KEY }}"):
            with self.subTest(token=token):
                self.assertTrue(validate_workflow(WORKFLOW + "\n" + token))

    def test_rejects_missing_gate_or_unpinned_action(self):
        for before, after in (("java-build", "java-version"), ("frontend-check", "frontend-version"),
                              ("foundation_smoke.py", "other.py"), ("actions/checkout@de0fac2e4500dabe0009e67214ff5f5447ce83dd", "actions/checkout@main")):
            with self.subTest(before=before):
                self.assertTrue(validate_workflow(WORKFLOW.replace(before, after)))


if __name__ == "__main__":
    unittest.main()
