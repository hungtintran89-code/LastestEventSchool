"""M05 launcher must opt in, enforce review first, and render source text inertly."""
from contextlib import redirect_stderr
import io
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0,str(Path(__file__).resolve().parents[2]/"ops/local"))
import sync_trial

class SyncTrialSafetyTest(unittest.TestCase):
    def test_no_live_flag_cannot_start_docker(self):
        with patch.object(sys,"argv",["sync_trial.py"]), patch.object(sync_trial.subprocess,"run") as run, redirect_stderr(io.StringIO()):
            with self.assertRaises(SystemExit): sync_trial.main()
            run.assert_not_called()

    def test_failed_review_cannot_start_docker(self):
        with patch.object(sys,"argv",["sync_trial.py","--live"]),patch.object(sync_trial,"verify_review",side_effect=ValueError("unreviewed artifact")),patch.object(sync_trial.subprocess,"run") as run:
            with self.assertRaises(ValueError):sync_trial.main()
            run.assert_not_called()

    def test_day_precision_and_upstream_html_are_rendered_safely(self):
        data={"fetchedAt":"2026-12-29T00:00:00Z","sources":[{"name":"School","url":"https://ctsv.sgu.edu.vn/","runs":[],"posts":[{"externalId":"one","publishedAt":"2026-12-27T17:00:00Z","observedAt":"2026-12-29T00:00:00Z","publicationPrecision":"DAY","originalUrl":"https://ctsv.sgu.edu.vn/data/a.pdf","contentState":"PRESENT","content":"<script>alert(1)</script>"}]}]}
        text=sync_trial.markdown(data)
        self.assertIn("2026-12-28 (publication date only)",text)
        self.assertNotIn("00:00:00 UTC+07:00",text)
        self.assertNotIn("<script>",text)
        self.assertIn("&lt;script&gt;",text)

if __name__=="__main__":unittest.main()
