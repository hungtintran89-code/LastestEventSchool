"""Regression checks for the offline public-link recovery archive boundary."""
import importlib.util
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("link_recovery", ROOT / "ops/local/recover_facebook_links.py")
RECOVERY = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(RECOVERY)


class LinkRecoveryTest(unittest.TestCase):
    def html(self, url="https://web.facebook.com/Demo.Page/posts/a-slug/1234567890/"):
        return ('<meta property="og:url" content="' + url + '">'
                '<meta property="og:description" content="caption &amp; preview">'
                '<script>throw new Error("never execute");</script>')

    def test_metadata_archive_keeps_real_id_partial_caption_and_unknown_publication_time(self):
        post_id, row = RECOVERY.extract_post(self.html(), "https://www.facebook.com/Demo.Page",
                                             "fb:123", "2026-12-30T00:00:00Z")
        self.assertEqual("1234567890", post_id)
        self.assertEqual("caption & preview", row["context"])
        self.assertIsNone(row["metadata"]["published_at"])
        self.assertEqual("partial", row["metadata"]["content_status"])
        self.assertEqual("https://www.facebook.com/Demo.Page/posts/1234567890", row["link"])

    def test_wrong_page_external_host_or_non_post_metadata_cannot_be_imported(self):
        for url in ("https://www.facebook.com/Other.Page/posts/1234567890",
                    "https://evil.example/Demo.Page/posts/1234567890",
                    "https://www.facebook.com/Demo.Page"):
            with self.subTest(url=url), self.assertRaises(ValueError):
                RECOVERY.extract_post(self.html(url), "https://www.facebook.com/Demo.Page", "fb:123", "now")

    def test_empty_caption_does_not_turn_login_or_error_page_into_a_post(self):
        with self.assertRaises(ValueError):
            RECOVERY.extract_post('<meta property="og:url" content="https://www.facebook.com/Demo.Page/posts/1234567890">',
                                  "https://www.facebook.com/Demo.Page", "fb:123", "now")


if __name__ == "__main__":
    unittest.main()
