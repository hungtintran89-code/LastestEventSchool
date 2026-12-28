import json
import time
import unittest
from unittest.mock import Mock, patch

from facebook_collector.collector import (
    AccessStopped, PublicAdapter, PublicCollector, ResponseError, decode_documents,
    normalize_story, resolve_page_id, timeline_records,
)
from facebook_collector.protocol import payload


def story(post_id="123", text="Nội dung thông báo", timestamp=1797924619):
    node = {"__typename": "Story", "post_id": post_id, "creation_time": timestamp}
    if text is not None:
        node["comet_sections"] = {"content": {"story": {"message": {"text": text}}}}
    return node


class CollectorTests(unittest.TestCase):
    def test_json_braces_quotes_and_markers_remain_text(self):
        for text in ['Dùng { trong lớp học', 'Dùng } trong lớp học', 'Có "dấu nháy" và \\ đường dẫn', 'for (;;); là nội dung']:
            original = {"data": {"node": story(text=text)}}
            self.assertEqual(decode_documents(json.dumps(original)), [original])

    def test_json_stream_prefix_and_multiline(self):
        first = {"data": {"node": story()}}
        second = {"data": {"page_info": {"has_next_page": False}}}
        result = decode_documents("for (;;);" + json.dumps(first, indent=2) + "\n" + json.dumps(second))
        self.assertEqual(result, [first, second])

    def test_upstream_errors_and_invalid_data_are_not_empty_success(self):
        for body in ['{"errors":[{"code":1357001}],"data":null}', '{"error":123}', '', '{"data":']:
            with self.assertRaises(ResponseError):
                decode_documents(body)
        with self.assertRaises(ResponseError):
            timeline_records([{"data": {"viewer": None}}])

    def test_valid_empty_timeline(self):
        nodes, info = timeline_records([{"data": {"node": {"timeline_list_feed_units": {"edges": [], "page_info": {"has_next_page": False}}}}}])
        self.assertEqual(nodes, [])
        self.assertFalse(info["has_next_page"])

    def test_warning_is_preserved_with_valid_data_but_never_becomes_empty_success(self):
        record = {"errors": [{"severity": "WARNING", "message": "Optional source field unavailable"}], "data": {"node": story()}}
        documents = decode_documents(json.dumps(record))
        self.assertEqual(documents[0]["errors"], record["errors"])
        self.assertEqual(len(timeline_records(documents)[0]), 1)
        empty_warning = {"errors": record["errors"], "data": None}
        with self.assertRaises(ResponseError):
            timeline_records(decode_documents(json.dumps(empty_warning)))

    def test_no_duplicate_shared_story_or_duplicate_frames(self):
        node = story()
        node["comet_sections"]["content"]["story"]["attached_story"] = story("999")
        documents = [{"data": {"node": {"timeline_list_feed_units": {"edges": [{"node": node}], "page_info": {"end_cursor": "next", "has_next_page": True}}}}}, {"data": {"node": node}}]
        nodes, info = timeline_records(documents)
        self.assertEqual([row["post_id"] for row in nodes], ["123"])
        self.assertEqual(info["end_cursor"], "next")

    def test_caption_fallback_keeps_newlines(self):
        node = story(text=None)
        node["message"] = {"text": "Dòng một\nDòng hai"}
        normalized = normalize_story(node, "page", "456")
        self.assertEqual(normalized["context"], "Dòng một\nDòng hai")

    def test_shared_caption_is_separate_and_not_duplicated(self):
        node = story(text="Lời dẫn của khoa")
        inner = node["comet_sections"]["content"]["story"]
        inner["attached_story"] = {"message": {"text": "Thông tin gốc"}}
        normalized = normalize_story(node, "page", "456")
        self.assertIn("Lời dẫn của khoa", normalized["context"])
        self.assertIn("[nội dung bài được chia sẻ]", normalized["context"])
        inner["message"]["text"] = "Lời dẫn của khoa\nThông tin gốc"
        normalized = normalize_story(node, "page", "456")
        self.assertEqual(normalized["context"].count("Thông tin gốc"), 1)

    def test_image_only_and_video_are_kept_without_fabricating_text(self):
        for media_type in ("Photo", "Video"):
            node = story(text=None)
            node["attachments"] = [{"styles": {"attachment": {"media": {"__typename": media_type}}}}]
            normalized = normalize_story(node, "page", "456")
            self.assertEqual(normalized["context"], "")
            self.assertIn(media_type.lower(), normalized["metadata"]["media_types"])
            self.assertEqual(normalized["link"], "https://www.facebook.com/page/posts/123")

    def test_external_attachment_does_not_replace_post_link(self):
        node = story()
        node["attachments"] = [{"styles": {"attachment": {"url": "https://example.com/article"}}}]
        normalized = normalize_story(node, "page", "456")
        self.assertEqual(normalized["link"], "https://www.facebook.com/page/posts/123")

    def test_unusable_id_and_timestamp_fail_explicitly(self):
        for node in (story(post_id=""), story(timestamp=None), story(timestamp=time.time() + 200000),
                     story(timestamp=float("nan")), story(timestamp=float("inf")), story(timestamp=10 ** 100)):
            with self.assertRaises(ResponseError):
                normalize_story(node, "page", "456")

    def test_resolver_uses_requested_vanity_not_first_user_id(self):
        html = '<script type="application/json">' + json.dumps({"viewer": {"userID": "111"}, "page": {"userVanity": "Target.Page", "userID": "222"}}) + '</script>'
        self.assertEqual(resolve_page_id(html, "target.page")[0], "222")
        with self.assertRaises(ResponseError):
            resolve_page_id(html, "another.page")

    def test_conflicting_page_ids_fail(self):
        html = '<meta property="al:android:url" content="fb://profile/111"><meta property="al:ios:url" content="fb://profile/222">'
        with self.assertRaises(ResponseError):
            resolve_page_id(html, "page")

    def test_network_guard_rejects_unsafe_routes_before_network(self):
        import requests
        adapter = PublicAdapter([], 10)
        for url in ("http://www.facebook.com/page", "https://example.com/", "https://www.facebook.com/login", "https://www.facebook.com:8443/page"):
            with self.assertRaises(AccessStopped):
                adapter.send(requests.Request("GET", url).prepare())

    def test_overscan_sort_handles_old_pinned_item_and_deduplication(self):
        settings = {"posts_per_page": 2, "candidate_limit": 10, "batch_size": 3, "max_batches": 2}
        collector = PublicCollector(settings)
        class Response:
            def __init__(self, text): self.text = text
        def batch(nodes, cursor, more):
            return Response(json.dumps({"data": {"node": {"timeline_list_feed_units": {"edges": [{"node": node} for node in nodes], "page_info": {"end_cursor": cursor, "has_next_page": more}}}}}))
        responses = iter([
            Response('<meta property="al:android:url" content="fb://profile/456">'),
            batch([story("10", timestamp=1700000000), story("11", timestamp=1797900000)], "next", True),
            batch([story("11", timestamp=1797900000), story("12", timestamp=1797920000)], None, False),
        ])
        collector.request = lambda *args, **kwargs: next(responses)
        try:
            result = collector.fetch({"handle": "page", "name": "Page", "url": "https://www.facebook.com/page"})
        finally:
            collector.close()
        self.assertEqual([row["post_id"] for row in result["metadata"]], ["12", "11"])
        self.assertEqual(result["diagnostics"]["candidate_count"], 3)

    def test_deferred_caption_is_merged_into_parent_story(self):
        node = story(text=None)
        docs = [{"data": {"node": {"timeline_list_feed_units": {"edges": [{"node": node}]}}}},
                {"path": ["node", "timeline_list_feed_units", "edges", 0, "node", "comet_sections"],
                 "data": {"content": {"story": {"message": {"text": "Đầy đủ { nội dung }\nDòng hai"}}}}}]
        # This path does not exist yet, as is normal for deferred Relay sections.
        nodes, _ = timeline_records(docs)
        self.assertEqual(normalize_story(nodes[0], "page", "456")["context"], "Đầy đủ { nội dung }\nDòng hai")

    def test_duplicate_node_prefers_caption_over_large_unrelated_fields(self):
        short = story(text="Ngắn")
        short["tracking"] = "x" * 5000
        full = story(text="Nội dung thực sự đầy đủ hơn")
        nodes, _ = timeline_records([{"data": {"node": short}}, {"data": {"node": full}}])
        self.assertEqual(normalize_story(nodes[0], "page", "456")["context"], full["comet_sections"]["content"]["story"]["message"]["text"])

    def test_real_streamed_edges_and_deferred_connection_cursor(self):
        docs = [{"data": {"node": {"timeline_list_feed_units": {"edges": [{"node": story("10")}], "page_info": None}}}},
                {"path": ["node", "timeline_list_feed_units", "edges", 1], "data": {"node": story("11"), "cursor": "edge1"}},
                {"path": ["node", "timeline_list_feed_units", "edges", 2], "data": {"node": story("12"), "cursor": "edge2"}},
                {"path": ["node", "timeline_list_feed_units"], "data": {"page_info": {"end_cursor": "next", "has_next_page": True}}}]
        nodes, info = timeline_records(docs)
        self.assertEqual([node["post_id"] for node in nodes], ["10", "11", "12"])
        self.assertEqual(info, {"end_cursor": "next", "has_next_page": True})

    def test_shared_original_time_does_not_replace_page_publication_time(self):
        node = story(timestamp=1797924619)
        node["comet_sections"]["content"]["story"]["attached_story"] = story("999", timestamp=1700000000)
        self.assertEqual(normalize_story(node, "page", "456")["metadata"]["timestamp"], 1797924619)

    def test_explicit_truncation_is_not_hidden(self):
        node = story()
        node["comet_sections"]["content"]["story"]["message"]["is_truncated"] = True
        self.assertTrue(normalize_story(node, "page", "456")["metadata"]["explicitly_truncated"])

    def fetch_fixture(self, batches, settings=None, known_ids=(), extra=()):
        config = {"posts_per_page": 2, "candidate_limit": 24, "max_batches": 8, "max_permalink_fallbacks": 2}
        config.update(settings or {})
        collector = PublicCollector(config)
        responses = [Mock(text='<meta property="al:android:url" content="fb://profile/456">')]
        for nodes, cursor, more in batches:
            responses.append(Mock(text=json.dumps({"data": {"node": {"timeline_list_feed_units": {
                "edges": [{"node": node} for node in nodes], "page_info": {"end_cursor": cursor, "has_next_page": more}}}}})))
        responses.extend(extra)
        collector.request = Mock(side_effect=responses)
        try:
            with patch("facebook_collector.collector.time.sleep"):
                return collector.fetch({"handle": "page", "name": "Page", "url": "https://www.facebook.com/page"}, known_ids), collector.request
        finally:
            collector.close()

    def test_all_candidates_survive_preview_limit(self):
        result, _ = self.fetch_fixture([([story(str(i)) for i in range(100, 106)], None, False)])
        self.assertEqual(len(result["posts"]), 2)
        self.assertEqual(len(result["collected_posts"]), 6)

    def test_partial_pagination_failure_keeps_completed_batch(self):
        result, _ = self.fetch_fixture([([story()], "next", True)], extra=[AccessStopped("HTTP 429")])
        self.assertEqual(len(result["collected_posts"]), 1)
        self.assertEqual(result["diagnostics"]["status"], "partial")
        self.assertEqual(result["diagnostics"]["stop_reason"], "source_error")

    def test_five_post_mode_selects_newest_five_from_two_server_batches(self):
        result, request = self.fetch_fixture([
            ([story("10", timestamp=1700000000), story("11"), story("12")], "a", True),
            ([story("13"), story("14"), story("15")], "b", True)],
            settings={"posts_per_page": 5, "candidate_limit": 5, "collected_posts_limit": 5, "max_batches": 2})
        self.assertEqual(request.call_count, 3)
        self.assertEqual([post["metadata"]["post_id"] for post in result["collected_posts"]], ["15", "14", "13", "12", "11"])
        self.assertEqual(len(result["posts"]), 5)
        self.assertEqual(result["diagnostics"]["candidate_count"], 6)

    def test_disjoint_five_post_window_reports_possible_gap(self):
        result, _ = self.fetch_fixture([([story("11"), story("12")], None, False)], known_ids=["10"])
        self.assertTrue(any("collection gap" in warning for warning in result["diagnostics"]["warnings"]))

    def test_reconciliation_budget_is_explicit_and_does_not_change_defaults(self):
        from facebook_collector.cli import collection_settings
        config = {"posts_per_page": 5, "collected_posts_limit": 5, "candidate_limit": 5, "max_batches": 2,
                  "reconcile_candidate_limit": 24, "reconcile_max_batches": 8}
        normal, recovery = collection_settings(config), collection_settings(config, reconcile=True)
        self.assertEqual((normal["collected_posts_limit"], normal["max_batches"]), (5, 2))
        self.assertEqual((recovery["collected_posts_limit"], recovery["max_batches"]), (24, 8))
        self.assertEqual(config["candidate_limit"], 5)

    def test_repeated_cursor_stops_without_claiming_exhaustion(self):
        result, request = self.fetch_fixture([([story()], "same", True), ([story("124")], "same", True)])
        self.assertEqual(request.call_count, 3)
        self.assertEqual(result["diagnostics"]["stop_reason"], "repeated_cursor")
        self.assertFalse(result["diagnostics"]["timeline_exhausted"])

    def test_known_pin_does_not_skip_later_new_story(self):
        result, _ = self.fetch_fixture([([story("10")], "a", True), ([story("11")], "b", True),
                                        ([story("12")], "c", True), ([story("13")], None, False)], known_ids=["10", "11", "12"])
        self.assertIn("13", [row["metadata"]["post_id"] for row in result["collected_posts"]])

    def test_permalink_can_enrich_matching_post_without_fetching_media(self):
        empty = story(text=None)
        html = '<script type="application/json">' + json.dumps({"node": story(text="Caption bổ sung")}) + '</script>'
        result, request = self.fetch_fixture([([empty], None, False)], extra=[Mock(text=html)])
        self.assertEqual(result["posts"][0]["context"], "Caption bổ sung")
        self.assertEqual(request.call_args.args[1], "https://www.facebook.com/page/posts/123")

    def test_permalink_does_not_take_another_posts_caption(self):
        html = '<script type="application/json">' + json.dumps({"node": story("999", text="Sai bài")}) + '</script>'
        result, _ = self.fetch_fixture([([story(text=None)], None, False)], extra=[Mock(text=html)])
        self.assertEqual(result["posts"][0]["context"], "")

    def test_blocked_http_response_is_closed_and_not_retried(self):
        import requests
        response = Mock(status_code=429)
        adapter = PublicAdapter([], 10)
        with patch("facebook_collector.collector.socket.getaddrinfo", return_value=[(2, 1, 6, "", ("1.1.1.1", 443))]), \
                patch("requests.adapters.HTTPAdapter.send", return_value=response) as send:
            with self.assertRaises(AccessStopped):
                adapter.send(requests.Request("GET", "https://www.facebook.com/page").prepare())
            response.close.assert_called_once()
            send.assert_called_once()


if __name__ == "__main__":
    unittest.main()
