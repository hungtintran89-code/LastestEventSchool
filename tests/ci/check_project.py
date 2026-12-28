"""Validate project plan and baseline CI. No dependency installation or network."""

import importlib.util
import json
from pathlib import Path, PurePosixPath
import re

ROOT = Path(__file__).resolve().parents[2]
STATUSES = {"planned", "in_progress", "blocked", "done"}


def local_path(root, value):
    if not isinstance(value, str) or not value or "\\" in value or ":" in value:
        raise ValueError("invalid local path")
    path = PurePosixPath(value)
    if path.is_absolute() or ".." in path.parts:
        raise ValueError("path escapes workspace")
    result = (root / value).resolve()
    if not result.is_relative_to(root.resolve()):
        raise ValueError("path resolves outside workspace")
    return result


def validate_plan(state, root):
    errors = []
    if state.get("schema_version") != 1:
        errors.append("unsupported plan schema")
    items = state.get("milestones", [])
    by_id = {item["id"]: item for item in items}
    if not items or len(by_id) != len(items):
        errors.append("milestone IDs must be unique and nonempty")
    task_ids = set()
    for item in items:
        if not re.fullmatch(r"M[0-9]{2,}", item["id"]) or item["status"] not in STATUSES:
            errors.append("invalid milestone ID/status: " + item["id"])
        for dep in item["depends_on"]:
            if dep not in by_id:
                errors.append("unknown dependency: " + dep)
        try:
            if not local_path(root, item["spec"]).is_file():
                errors.append("missing milestone spec: " + item["id"])
        except ValueError as error:
            errors.append(str(error))
        if not item["tasks"]:
            errors.append("milestone has no tasks: " + item["id"])
        for task in item["tasks"]:
            if task["id"] in task_ids:
                errors.append("duplicate task: " + task["id"])
            task_ids.add(task["id"])
            if not re.fullmatch(item["id"] + r"-T[0-9]{2,}", task["id"]) or task["status"] not in STATUSES:
                errors.append("invalid task ID/status: " + task["id"])
            if task["status"] == "blocked" and not task.get("reason"):
                errors.append("blocked task requires reason: " + task["id"])
            if task["status"] == "done" and not task.get("evidence"):
                errors.append("done task requires evidence: " + task["id"])
            for value in task.get("evidence", []):
                try:
                    if not local_path(root, value).is_file():
                        errors.append("missing evidence: " + value)
                except ValueError as error:
                    errors.append(str(error))
        if item["status"] == "done":
            if any(task["status"] != "done" for task in item["tasks"]):
                errors.append("done milestone has unfinished tasks: " + item["id"])
            if any(by_id.get(dep, {}).get("status") != "done" for dep in item["depends_on"]):
                errors.append("done milestone has unfinished dependencies: " + item["id"])
    visited, active = set(), set()

    def visit(key):
        if key in active:
            errors.append("dependency cycle: " + key)
            return
        if key in visited or key not in by_id:
            return
        active.add(key)
        for dep in by_id[key]["depends_on"]:
            visit(dep)
        active.remove(key)
        visited.add(key)
    for key in by_id:
        visit(key)
    current = by_id.get(state.get("active_milestone"))
    if current is None:
        errors.append("active milestone is missing")
    else:
        task = next((task for task in current["tasks"] if task["id"] == state.get("next_task")), None)
        if task is None or task["status"] == "done":
            errors.append("next task must be an unfinished task of active milestone")
        if current["status"] == "done":
            errors.append("active milestone is already done")
        if any(by_id.get(dep, {}).get("status") != "done" for dep in current["depends_on"]):
            errors.append("active milestone dependencies are not done")
    for blocker in state.get("blockers", []):
        if blocker["status"] not in {"open", "resolved"} or any(key not in by_id for key in blocker["affects"]):
            errors.append("invalid blocker: " + blocker["id"])
    return errors


def validate_matrix(matrix, state, root):
    errors, ids = [], set()
    by_id = {item["id"]: item for item in state["milestones"]}
    for suite in matrix["suites"]:
        if suite["id"] in ids:
            errors.append("duplicate suite: " + suite["id"])
        ids.add(suite["id"])
        if suite["introduced_in"] not in by_id or suite["status"] not in {"planned", "active"}:
            errors.append("invalid suite owner/status: " + suite["id"])
        try:
            if not local_path(root, suite["location"]).is_dir():
                errors.append("missing suite directory: " + suite["id"])
        except ValueError as error:
            errors.append(str(error))
        command = suite.get("command")
        if suite["status"] == "active" and (not isinstance(command, list) or not command or not all(isinstance(part, str) and part for part in command)):
            errors.append("active suite needs a real command: " + suite["id"])
        if by_id.get(suite["introduced_in"], {}).get("status") == "done" and suite["status"] != "active":
            errors.append("completed milestone has unimplemented suite: " + suite["id"])
    return errors


def validate_workflow(text):
    errors = []
    for forbidden in ("pull_request_target", "self-hosted", "continue-on-error", "${{ secrets."):
        if forbidden in text:
            errors.append("unsafe baseline workflow token: " + forbidden)
    if "contents: read" not in text or "persist-credentials: false" not in text:
        errors.append("baseline workflow must use read-only credentials")
    uses = re.findall(r"uses:\s*([^\s#]+)", text)
    if not uses or any(not re.fullmatch(r"actions/checkout@[a-f0-9]{40}", value) for value in uses):
        errors.append("baseline checkout must be pinned by full SHA")
    for command in ("unittest discover", "tests/ci/check_project.py", "research/documentation/validate_docs.py"):
        if command not in text:
            errors.append("baseline workflow missing check: " + command)
    return errors


def main():
    state = json.loads((ROOT / "progress/state.json").read_text(encoding="utf-8"))
    matrix = json.loads((ROOT / "tests/test-matrix.json").read_text(encoding="utf-8"))
    errors = validate_plan(state, ROOT) + validate_matrix(matrix, state, ROOT)
    workflow = ROOT / ".github/workflows/project-checks.yml"
    errors += validate_workflow(workflow.read_text(encoding="utf-8"))
    spec = importlib.util.spec_from_file_location("project_status_renderer", ROOT / "progress/render_status.py")
    renderer = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(renderer)
    status = ROOT / "progress/STATUS.md"
    if not status.is_file() or status.read_text(encoding="utf-8") != renderer.render(state):
        errors.append("STATUS is stale; render it from state.json")
    result = {"checks_passed": not errors, "errors": errors, "milestones": len(state["milestones"]),
              "tasks": sum(len(item["tasks"]) for item in state["milestones"]),
              "active_milestone": state["active_milestone"], "next_task": state["next_task"],
              "active_suites": [suite["id"] for suite in matrix["suites"] if suite["status"] == "active"],
              "scope": "plan/status/test registry and baseline workflow policy; not application build or GitHub execution"}
    target = ROOT / "tests/reports/project-checks.json"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, ensure_ascii=True, indent=2))
    raise SystemExit(0 if result["checks_passed"] else 1)


if __name__ == "__main__":
    main()
