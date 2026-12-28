from copy import deepcopy
import json
from pathlib import Path
import unittest

from check_project import ROOT, local_path, validate_matrix, validate_plan, validate_workflow


class ProjectChecksTests(unittest.TestCase):
    def setUp(self):
        # Read-only fixtures avoid platform-specific temporary-directory ACLs.
        self.root = ROOT / "tests/ci/fixtures"
        self.plan = {"schema_version": 1, "active_milestone": "M00", "next_task": "M00-T01", "milestones": [
            {"id": "M00", "status": "in_progress", "depends_on": [], "spec": "milestone.md", "tasks": [
                {"id": "M00-T01", "status": "in_progress", "evidence": []}]},
            {"id": "M01", "status": "planned", "depends_on": ["M00"], "spec": "milestone.md", "tasks": [
                {"id": "M01-T01", "status": "planned", "evidence": []}]}]}

    def assert_error(self, part):
        self.assertTrue(any(part in error for error in validate_plan(self.plan, self.root)))

    def test_valid_plan_can_be_continued(self):
        self.assertEqual(validate_plan(self.plan, self.root), [])

    def test_dependency_cycle_is_rejected(self):
        self.plan["milestones"][0]["depends_on"] = ["M01"]
        self.assert_error("dependency cycle")

    def test_unknown_dependency_is_rejected(self):
        self.plan["milestones"][1]["depends_on"] = ["M99"]
        self.assert_error("unknown dependency")

    def test_duplicate_task_is_rejected(self):
        self.plan["milestones"][0]["tasks"].append(deepcopy(self.plan["milestones"][0]["tasks"][0]))
        self.assert_error("duplicate task")

    def test_done_task_needs_existing_evidence(self):
        task = self.plan["milestones"][0]["tasks"][0]
        task["status"] = "done"
        self.assert_error("requires evidence")
        task["evidence"] = ["missing.log"]
        self.assert_error("missing evidence")

    def test_done_milestone_cannot_hide_unfinished_tasks(self):
        self.plan["milestones"][0]["status"] = "done"
        self.assert_error("unfinished tasks")

    def test_next_task_must_belong_to_active_milestone(self):
        self.plan["next_task"] = "M01-T01"
        self.assert_error("next task")

    def test_active_milestone_waits_for_dependencies(self):
        self.plan.update(active_milestone="M01", next_task="M01-T01")
        self.assert_error("dependencies are not done")

    def test_paths_cannot_escape_workspace(self):
        for value in ("../secret", "/tmp/outside", "C:/Windows/win.ini", "..\\secret"):
            with self.assertRaises(ValueError):
                local_path(self.root, value)

    def test_blocked_task_requires_reason(self):
        self.plan["milestones"][0]["tasks"][0]["status"] = "blocked"
        self.assert_error("requires reason")

    def test_completed_stage_cannot_keep_unimplemented_suite(self):
        self.plan["milestones"][0].update(status="done")
        self.plan["milestones"][0]["tasks"][0].update(status="done", evidence=["evidence.md"])
        self.plan.update(active_milestone="M01", next_task="M01-T01")
        matrix = {"suites": [{"id": "required", "introduced_in": "M00", "status": "planned", "location": ".", "command": None}]}
        self.assertTrue(any("unimplemented suite" in error for error in validate_matrix(matrix, self.plan, self.root)))

    def test_active_suite_requires_command(self):
        matrix = {"suites": [{"id": "required", "introduced_in": "M00", "status": "active", "location": ".", "command": None}]}
        self.assertTrue(any("real command" in error for error in validate_matrix(matrix, self.plan, self.root)))

    def test_baseline_workflow_guards(self):
        original = (ROOT / ".github/workflows/project-checks.yml").read_text(encoding="utf-8")
        self.assertEqual(validate_workflow(original), [])
        for changed in (original + "\npull_request_target:\n", original.replace("contents: read", "contents: write"),
                        original.replace("persist-credentials: false", "persist-credentials: true"),
                        original.replace("de0fac2e4500dabe0009e67214ff5f5447ce83dd", "v6")):
            self.assertTrue(validate_workflow(changed))

    def test_state_and_test_registry_are_json_data(self):
        state = json.loads((ROOT / "progress/state.json").read_text(encoding="utf-8"))
        matrix = json.loads((ROOT / "tests/test-matrix.json").read_text(encoding="utf-8"))
        self.assertEqual(validate_plan(state, ROOT), [])
        self.assertEqual(validate_matrix(matrix, state, ROOT), [])


if __name__ == "__main__":
    unittest.main()
