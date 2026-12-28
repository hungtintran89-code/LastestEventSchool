"""Read one or more human-written mock examples as data, never as code."""

from difflib import SequenceMatcher
import json
import re
import unicodedata


def normalize(text):
    return " ".join(unicodedata.normalize("NFC", text).split())


def parse_references(text):
    if len(text) > 1_000_000:
        raise ValueError("Reference file exceeds the bounded comparison size")
    try:
        value = json.loads(text)
    except ValueError:
        value = None
    if value is not None:
        rows = value if isinstance(value, list) else [value]
        if not rows or any(not isinstance(row, dict) or not all(isinstance(row.get(key), str) for key in ("link", "context")) for row in rows):
            raise ValueError("JSON references must have string link/context fields")
        return [{key: row[key] for key in ("link", "context")} for row in rows]
    # The existing mock uses bare keys, literal newlines and missing commas.
    # Bound each field by the NEXT key, then use its last quote, so multiple
    # examples and ordinary quotes/braces inside captions are not swallowed.
    fields = list(re.finditer(r'(?:^|[\r\n{,])\s*(link|context)\s*:\s*"', text))
    rows, pending = [], {}
    for index, field in enumerate(fields):
        end = fields[index + 1].start() if index + 1 < len(fields) else len(text)
        region = text[field.end():end]
        closing = region.rfind('"')
        if closing < 0 or region[closing + 1:].strip(" \r\n\t,}.]{["):
            raise ValueError("Unsupported text after reference field")
        raw = region[:closing]
        try:
            decoded = json.loads('"' + raw.replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t") + '"')
        except ValueError:
            decoded = raw
        key = field.group(1)
        if key == "link":
            if pending:
                raise ValueError("Reference link has no context")
            pending = {"link": decoded}
        elif not pending:
            raise ValueError("Reference context has no link")
        else:
            pending["context"] = decoded
            rows.append(pending)
            pending = {}
    if pending or not rows:
        raise ValueError("No complete reference examples found")
    return rows


def compare_references(references, pages):
    posts = [(page["handle"], post["link"], normalize(post["context"])) for page in pages for post in page["posts"]]
    results = []
    for reference in references:
        expected = normalize(reference["context"])
        ignored_ui = None
        if expected.endswith(" Ẩn bớt"):
            expected = expected[:-len(" Ẩn bớt")].rstrip()
            ignored_ui = "Ẩn bớt"
        matches = []
        for handle, link, actual in posts:
            if expected and expected in actual:
                start = actual.index(expected)
                matches.append({"page": handle, "link": link, "exact": expected == actual,
                                "additional_prefix": actual[:start].strip(), "additional_suffix": actual[start + len(expected):].strip()})
        status = "matched" if any(row["exact"] for row in matches) else ("reference_contained" if matches else "not_matched")
        result = {"reference_link": reference["link"], "status": status, "ignored_reference_ui_suffix": ignored_ui, "matches": matches}
        if not matches and posts:
            nearest = max(posts, key=lambda row: SequenceMatcher(None, expected, row[2], autojunk=False).ratio())
            matcher = SequenceMatcher(None, expected, nearest[2], autojunk=False)
            result["nearest_for_review_only"] = {"page": nearest[0], "link": nearest[1], "similarity_not_accuracy": round(matcher.ratio(), 5),
                "differences": [{"operation": tag, "reference": expected[a:b][:200], "collected": nearest[2][c:d][:200]}
                                for tag, a, b, c, d in matcher.get_opcodes() if tag != "equal"][:8]}
        results.append(result)
    matched = sum(row["status"] != "not_matched" for row in results)
    status = ("matched" if all(row["status"] == "matched" for row in results) else "reference_contained") if matched == len(results) else ("partial_match" if matched else "not_matched")
    return {"status": status, "reference_count": len(results), "matched_references": matched,
            "comparison": "Each reference checked separately against all stored posts; NFC/whitespace normalized; trailing Facebook UI label is explicitly reported; no fuzzy matches counted as passes; URL identity not independently verified",
            "references": results}
