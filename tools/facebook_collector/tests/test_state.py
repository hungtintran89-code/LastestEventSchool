from copy import deepcopy
import unittest

from facebook_collector.state import apply_report, empty_archive, known_posts, latest_views


SETTINGS = {"posts_per_page": 2, "pages": [
    {"handle": "school", "name": "Trường", "url": "https://www.facebook.com/school"},
    {"handle": "faculty", "name": "Khoa", "url": "https://www.facebook.com/faculty"},
]}


def post(post_id, timestamp=1797924619, text="Thông báo"):
    return {"link": "https://www.facebook.com/page/posts/" + post_id, "context": text,
            "metadata": {"post_id": post_id, "timestamp": timestamp, "content_status": "provided"}}


def report(school=(), faculty=(), school_status="ok", collected_at="2026-12-28T06:00:00+00:00"):
    return {"collected_at": collected_at, "pages": [
        {"handle": "school", "collected_posts": list(school), "diagnostics": {"status": school_status}},
        {"handle": "faculty", "collected_posts": list(faculty), "diagnostics": {"status": "ok"}},
    ]}


class StateTests(unittest.TestCase):
    def test_global_feed_orders_across_pages_not_by_page_group(self):
        archive, _ = apply_report(empty_archive(), report([post("10", 1797920000)], [post("20", 1798100000)]), SETTINGS)
        grouped, feed = latest_views(archive, SETTINGS)
        self.assertEqual([row["handle"] for row in feed], ["faculty", "school"])
        self.assertEqual(set(grouped), {"school", "faculty"})

    def test_same_timestamp_has_stable_numeric_id_order(self):
        archive, _ = apply_report(empty_archive(), report([post("9"), post("10")]), SETTINGS)
        self.assertEqual([p["metadata"]["post_id"] for p in latest_views(archive, SETTINGS)[1]], ["10", "9"])

    def test_repeating_run_does_not_create_duplicates_or_revisions(self):
        initial = report([post("10"), post("11")], [post("20")])
        archive, _ = apply_report(empty_archive(), initial, SETTINGS)
        again, stats = apply_report(archive, initial, SETTINGS)
        self.assertEqual((stats["inserted"], stats["updated"], stats["unchanged"], len(again["posts"])), (0, 0, 3, 3))

    def test_archive_keeps_more_posts_than_preview(self):
        archive, _ = apply_report(empty_archive(), report([post(str(i)) for i in range(10, 17)]), SETTINGS)
        self.assertEqual(len(archive["posts"]), 7)
        self.assertEqual(len(latest_views(archive, SETTINGS)[1]), 2)

    def test_failure_keeps_data_and_last_success(self):
        archive, _ = apply_report(empty_archive(), report([post("10")]), SETTINGS)
        previous = archive["pages"]["school"]["last_success_at"]
        updated, _ = apply_report(archive, report(school_status="error", collected_at="2026-12-28T07:00:00+00:00"), SETTINGS)
        self.assertEqual(len(updated["posts"]), 1)
        self.assertEqual(updated["pages"]["school"]["last_success_at"], previous)
        self.assertEqual(updated["pages"]["school"]["consecutive_failures"], 1)

    def test_partial_run_merges_new_data_but_does_not_advance_last_success(self):
        archive, _ = apply_report(empty_archive(), report([post("10")]), SETTINGS)
        updated, _ = apply_report(archive, report([post("11")], school_status="partial", collected_at="2026-12-28T07:00:00+00:00"), SETTINGS)
        self.assertEqual(len(updated["posts"]), 2)
        self.assertEqual(updated["pages"]["school"]["last_success_at"], archive["pages"]["school"]["last_success_at"])

    def test_empty_or_explicitly_truncated_response_keeps_prior_caption(self):
        archive, _ = apply_report(empty_archive(), report([post("10", text="Nội dung đã lấy đầy đủ")]), SETTINGS)
        for incoming in (post("10", text=""), post("10", text="Nội dung")):
            incoming["metadata"]["explicitly_truncated"] = True
            updated, stats = apply_report(archive, report([incoming]), SETTINGS)
            self.assertEqual(updated["posts"]["school:10"]["context"], "Nội dung đã lấy đầy đủ")
            self.assertEqual(stats["preserved_captions"], 1)

    def test_caption_edit_keeps_revision_even_if_new_caption_is_shorter(self):
        archive, _ = apply_report(empty_archive(), report([post("10", text="Thông báo phiên bản dài")]), SETTINGS)
        updated, stats = apply_report(archive, report([post("10", text="Đã sửa")]), SETTINGS)
        current = updated["posts"]["school:10"]
        self.assertEqual(current["context"], "Đã sửa")
        self.assertEqual(current["content_history"][0]["context"], "Thông báo phiên bản dài")
        self.assertEqual((current["content_revision"], stats["updated"]), (2, 1))

    def test_same_id_on_different_pages_is_not_deduplicated_across_sources(self):
        archive, _ = apply_report(empty_archive(), report([post("10")], [post("10")]), SETTINGS)
        self.assertEqual(len(archive["posts"]), 2)

    def test_bad_report_does_not_mutate_archive(self):
        archive = empty_archive()
        before = deepcopy(archive)
        invalid = post("10")
        invalid["link"] = "file:///C:/Windows/system.ini"
        with self.assertRaises(ValueError):
            apply_report(archive, report([invalid]), SETTINGS)
        self.assertEqual(archive, before)

    def test_duplicate_page_or_post_rejected(self):
        invalid = report([post("10"), post("10")])
        with self.assertRaises(ValueError):
            apply_report(empty_archive(), invalid, SETTINGS)
        invalid = report()
        invalid["pages"][1] = invalid["pages"][0]
        with self.assertRaises(ValueError):
            apply_report(empty_archive(), invalid, SETTINGS)

    def test_known_input_contains_only_public_post_ids(self):
        archive, _ = apply_report(empty_archive(), report([post("10"), post("11")]), SETTINGS)
        self.assertEqual(known_posts(archive, ["school"]), {"school": ["11", "10"]})

    def test_publication_date_not_changed_by_crawl_or_changed_source_timestamp(self):
        archive, _ = apply_report(empty_archive(), report([post("10", 1700000000)]), SETTINGS)
        updated, _ = apply_report(archive, report([post("10", 1797924619)]), SETTINGS)
        self.assertEqual(updated["posts"]["school:10"]["metadata"]["timestamp"], 1700000000)
        self.assertEqual(updated["posts"]["school:10"]["observed_conflicting_timestamp"], 1797924619)


if __name__ == "__main__":
    unittest.main()
