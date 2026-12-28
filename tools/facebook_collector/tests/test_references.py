import json
import unittest

from facebook_collector.references import compare_references, parse_references


class ReferenceTests(unittest.TestCase):
    def test_multiple_bare_key_examples_do_not_merge_contexts(self):
        text = '[{\nlink : "a"\ncontext : "Bài một"\n}.\n{\nlink : "b"\ncontext : "Bài hai"\n}]'
        rows = parse_references(text)
        self.assertEqual(rows, [{"link": "a", "context": "Bài một"}, {"link": "b", "context": "Bài hai"}])

    def test_literal_newlines_quotes_and_braces_are_data(self):
        rows = parse_references('{link : "a"\ncontext : "Dòng { một }\nCó "chữ" ở đây"\n}')
        self.assertEqual(rows[0]["context"], 'Dòng { một }\nCó "chữ" ở đây')

    def test_valid_json_and_escaped_strings(self):
        source = [{"link": "a", "context": 'Dòng một\nDấu "nháy" và \\'}]
        self.assertEqual(parse_references(json.dumps(source)), source)

    def test_code_after_field_is_rejected_and_never_evaluated(self):
        with self.assertRaises(ValueError):
            parse_references('{link : "a"\ncontext : "text"; __import__("os").system("anything")}')

    def test_multiple_references_report_partial_match_honestly(self):
        result = compare_references([{"link": "a", "context": "Đúng"}, {"link": "b", "context": "Khác"}],
                                    [{"handle": "page", "posts": [{"link": "a", "context": "Đúng"}]}])
        self.assertEqual((result["status"], result["matched_references"]), ("partial_match", 1))

    def test_ui_suffix_is_only_removed_from_comparison_reference(self):
        posts = [{"handle": "page", "posts": [{"link": "a", "context": "Thông báo"}]}]
        result = compare_references([{"link": "ref", "context": "Thông báo Ẩn bớt"}], posts)
        self.assertEqual(result["status"], "matched")
        self.assertEqual(result["references"][0]["ignored_reference_ui_suffix"], "Ẩn bớt")
        self.assertEqual(posts[0]["posts"][0]["context"], "Thông báo")


if __name__ == "__main__":
    unittest.main()
