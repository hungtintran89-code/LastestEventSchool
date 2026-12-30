"""Verify M08 production Compose, Dockerfile, Nginx, and GHCR CD security policies."""

import json
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
TOOLS = json.loads((ROOT / "ops/toolchains.json").read_text(encoding="utf-8"))
RELEASE_WF = (ROOT / ".github/workflows/release-cd.yml").read_text(encoding="utf-8")
PROD_DOCKERFILE = (ROOT / "ops/prod/Dockerfile").read_text(encoding="utf-8")
PROD_COMPOSE = (ROOT / "ops/prod/docker-compose.yml").read_text(encoding="utf-8")
PROD_NGINX = (ROOT / "ops/prod/nginx-sgu-notice.conf").read_text(encoding="utf-8")
DEPLOY_SH = (ROOT / "ops/prod/deploy.sh").read_text(encoding="utf-8")
ROLLBACK_SH = (ROOT / "ops/prod/rollback.sh").read_text(encoding="utf-8")
BACKUP_SH = (ROOT / "ops/prod/backup.sh").read_text(encoding="utf-8")
CTL_SH = (ROOT / "ops/prod/ctl.sh").read_text(encoding="utf-8")


class CdAndProductionPolicyTest(unittest.TestCase):
    def test_release_workflow_only_pushes_ghcr_from_main_with_pinned_actions(self):
        self.assertNotIn("pull_request:", RELEASE_WF)
        self.assertNotIn("pull_request_target", RELEASE_WF)
        self.assertNotIn("self-hosted", RELEASE_WF)
        self.assertNotIn("continue-on-error", RELEASE_WF)
        self.assertIn('workflows: ["Application checks"]', RELEASE_WF)
        self.assertIn("github.event.workflow_run.conclusion == 'success'", RELEASE_WF)
        self.assertIn("github.event.workflow_run.head_branch == 'main'", RELEASE_WF)
        self.assertIn("persist-credentials: false", RELEASE_WF)
        self.assertIn("packages: write", RELEASE_WF)
        self.assertIn("docker login ghcr.io", RELEASE_WF)
        self.assertIn("--password-stdin", RELEASE_WF)
        self.assertIn("sha256sum -c SHA256SUMS.txt", RELEASE_WF)
        uses = re.findall(r"^\s*(?:-\s*)?uses:\s*([^\s#]+)", RELEASE_WF, re.M)
        self.assertTrue(uses)
        for action in uses:
            self.assertRegex(
                action,
                r"^actions/(?:checkout|upload-artifact|download-artifact)@[a-f0-9]{40}$",
            )

    def test_prod_dockerfile_pins_jre_digest_and_runs_non_root_without_secrets(self):
        active_df = "\n".join(
            line for line in PROD_DOCKERFILE.splitlines() if not line.lstrip().startswith("#")
        )
        expected_base = TOOLS["images"]["java_runtime"]
        self.assertIn(f"FROM {expected_base}", active_df)
        self.assertIn("USER 1000:1000", active_df)
        self.assertIn("org.opencontainers.image.source=", active_df)
        self.assertNotIn(".env", active_df)
        self.assertNotIn("secrets", active_df)

    def test_prod_compose_pins_infra_images_and_isolates_ports_and_cookies(self):
        images = re.findall(r"^\s*image:\s*(\S+)", PROD_COMPOSE, re.M)
        self.assertEqual(len(images), 3)
        self.assertRegex(images[0], r"^postgres@sha256:[a-f0-9]{64}$")
        self.assertRegex(images[1], r"^redis@sha256:[a-f0-9]{64}$")
        self.assertIn("APP_IMAGE", images[2])
        self.assertIn("ghcr.io/", images[2])
        self.assertIn("127.0.0.1:8080:8080", PROD_COMPOSE)
        self.assertNotIn("5432:5432", PROD_COMPOSE)
        self.assertNotIn("6379:6379", PROD_COMPOSE)
        self.assertIn('APP_ADMIN_COOKIE_SECURE: "true"', PROD_COMPOSE)
        self.assertIn("read_only: true", PROD_COMPOSE)
        self.assertIn("no-new-privileges:true", PROD_COMPOSE)
        self.assertIn("max-size:", PROD_COMPOSE)

    def test_prod_nginx_hides_actuator_and_never_logs_query_tokens(self):
        active_nginx = "\n".join(
            line for line in PROD_NGINX.splitlines() if not line.lstrip().startswith("#")
        )
        self.assertIn("listen 127.0.0.1:80", active_nginx)
        self.assertIn("location ^~ /actuator", active_nginx)
        self.assertIn("return 404;", active_nginx)
        self.assertIn("proxy_pass http://127.0.0.1:8080;", active_nginx)
        self.assertIn("$request_method $uri $server_protocol", active_nginx)
        # Never log $request or $args because ?verifySub= and ?unsub= carry bearer tokens.
        self.assertNotIn('"$request"', active_nginx)
        self.assertNotIn("$args", active_nginx)

    def test_prod_scripts_are_strict_extract_fe_and_rollback(self):
        for script in (DEPLOY_SH, ROLLBACK_SH, CTL_SH):
            self.assertIn("set -euo pipefail", script)
        self.assertIn("set -eu", BACKUP_SH)
        self.assertIn("maintenance.py", BACKUP_SH)
        self.assertIn("flock -n", DEPLOY_SH)
        self.assertIn("auto_rollback", DEPLOY_SH)
        self.assertIn("docker create", DEPLOY_SH)
        self.assertIn("frontend-dist", DEPLOY_SH)
        self.assertIn("--password-stdin", DEPLOY_SH)

    def test_ctl_script_supports_safe_start_stop_and_never_drops_db_volumes(self):
        self.assertNotIn(b"\r\n", (ROOT / "ops/prod/ctl.sh").read_bytes())
        self.assertIn("flock -n", CTL_SH)
        self.assertIn("--edge-ip-version 4", CTL_SH)
        self.assertIn("--protocol http2", CTL_SH)
        self.assertIn("http://127.0.0.1:80", CTL_SH)
        self.assertIn("/proc/${pid}/cmdline", CTL_SH)
        self.assertNotIn("down -v", CTL_SH)
        self.assertNotIn("--volumes", CTL_SH)
        self.assertNotIn("/secrets/", CTL_SH)
        for subcmd in ("start)", "stop)", "stop-tunnel)", "status)", "url)", "poweroff)"):
            self.assertIn(subcmd, CTL_SH)


if __name__ == "__main__":
    unittest.main()
