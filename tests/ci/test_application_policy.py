"""Reject privilege escalation, supply-chain tampering and omitted build gates in PR CI."""

import json
from pathlib import Path
import unittest

from check_application import validate_maven_wrapper, validate_npmrc, validate_workflow

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = (ROOT / ".github/workflows/application-checks.yml").read_text(encoding="utf-8")
TOOLS = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))
WRAPPER_PROPS = (ROOT / ".mvn/wrapper/maven-wrapper.properties").read_text(encoding="utf-8")
NPMRC = (ROOT / "frontend/.npmrc").read_text(encoding="utf-8")


class ApplicationPolicyTest(unittest.TestCase):
    def test_current_workflow_wrapper_and_npmrc_pass(self):
        self.assertEqual(validate_workflow(WORKFLOW), [])
        self.assertEqual(validate_maven_wrapper(WRAPPER_PROPS, TOOLS), [])
        self.assertEqual(validate_npmrc(NPMRC), [])

    def test_rejects_privileged_pr_execution_and_failure_bypass(self):
        for token in (
            "pull_request_target",
            "self-hosted",
            "continue-on-error",
            "${{ secrets.DEPLOY_KEY }}",
            "${{  secrets.GITHUB_TOKEN }}",
            "${{ toJSON(secrets) }}",
            "${{ secrets['DEPLOY_KEY'] }}",
            "${{ github.event.pull_request.title }}",
            "${{ github.head_ref }}",
        ):
            with self.subTest(token=token):
                self.assertTrue(validate_workflow(WORKFLOW + "\n      - run: echo " + token))

    def test_rejects_write_permissions_and_second_unhardened_checkout(self):
        for name, tampered in (
            ("write-all", WORKFLOW + "\n  other:\n    permissions: write-all\n"),
            ("id-token-write", WORKFLOW.replace("contents: read", "contents: read\n  id-token: write")),
            ("contents-write", WORKFLOW + "\n    permissions:\n      contents: write\n"),
            ("second-checkout", WORKFLOW + "\n      - uses: actions/checkout@de0fac2e4500dabe0009e67214ff5f5447ce83dd\n"),
        ):
            with self.subTest(case=name):
                self.assertTrue(validate_workflow(tampered))

    def test_rejects_commented_out_or_missing_gate_and_unpinned_action(self):
        for before, after in (
            ("java-build", "java-version"),
            ("run: python3 -B ops/local/foundation.py java-build", "# run: python3 -B ops/local/foundation.py java-build\n        run: echo skip"),
            ("frontend-check", "frontend-version"),
            ("foundation_smoke.py", "other.py"),
            ("actions/checkout@de0fac2e4500dabe0009e67214ff5f5447ce83dd", "actions/checkout@main"),
        ):
            with self.subTest(before=before):
                self.assertTrue(validate_workflow(WORKFLOW.replace(before, after)))

    def test_rejects_tampered_maven_wrapper_or_npmrc(self):
        self.assertTrue(validate_maven_wrapper(WRAPPER_PROPS.replace("repo.maven.apache.org", "evil.example"), TOOLS))
        self.assertTrue(validate_maven_wrapper(WRAPPER_PROPS.replace("distributionSha256Sum=", "# removed="), TOOLS))
        self.assertTrue(validate_npmrc(NPMRC.replace("ignore-scripts=true", "ignore-scripts=false")))
        self.assertTrue(validate_npmrc(NPMRC.replace("registry.npmjs.org", "evil.example")))

    def test_enforces_single_gate_job_over_all_upstream_jobs(self):
        self.assertTrue(validate_workflow(WORKFLOW.replace("if: always()", "# removed")))
        unwired = WORKFLOW.replace(
            "  application-checks:",
            "  extra-job:\n    runs-on: ubuntu-24.04\n    steps:\n      - run: echo hi\n\n  application-checks:",
        )
        self.assertTrue(validate_workflow(unwired))
        self.assertTrue(validate_workflow(WORKFLOW.replace("actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9", "actions/upload-artifact@v7")))


if __name__ == "__main__":
    unittest.main()
