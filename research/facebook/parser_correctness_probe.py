"""Synthetic offline checks for the reviewed scraper parser; run inside Docker only."""

import json
from pathlib import Path
import sys


if not Path("/.dockerenv").is_file():
    raise SystemExit("Run this probe only in the reviewed isolated Docker environment")

sys.path.insert(0, "/repo")
from scraper.http import parse_fb_response


cases = []
for name, text in [
    ("ordinary_caption", "Public notice about a student activity"),
    ("caption_with_open_brace", "Workshop example uses the character { in a caption"),
    ("caption_with_close_brace", "Workshop example uses the character } in a caption"),
    ("caption_with_balanced_braces", "Workshop example uses {} in a caption"),
]:
    payload = json.dumps({"data": {"node": {"__typename": "Story", "post_id": "synthetic-test-1", "message": {"text": text}}}})
    parsed = parse_fb_response(payload)
    preserved = any(row.get("node", {}).get("post_id") == "synthetic-test-1" for row in parsed)
    cases.append({"case": name, "valid_json_input": True, "post_preserved": preserved, "data_blocks": len(parsed)})

upstream_error = json.dumps({"errors": [{"message": "Synthetic upstream failure", "code": 123456}], "data": None})
parsed = parse_fb_response(upstream_error)
print(json.dumps({
    "scope": "Synthetic parser correctness only; network disabled; no Facebook requests",
    "cases": cases,
    "upstream_error_returned_empty_without_raising": parsed == [],
}, indent=2))
