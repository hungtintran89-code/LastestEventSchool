"""Validate the saved final M04 sample without contacting any source."""

from collections import Counter
from datetime import datetime
import json
from pathlib import Path
import sys
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[2]


def main():
    data = json.loads((ROOT / "experiments/m04/latest_posts.json").read_text(encoding="utf-8"))
    expected = {"TruongDaihocSaiGon.SGU", "TuoitrekhoaCongngheThongtinSGU", "sgu-fit", "sgu-ctsv"}
    assert {s["sourceKey"] for s in data["sources"]} == expected
    assert len(data["sources"]) == 4
    old = json.loads((ROOT / "experiments/facebook_archive.json").read_text(encoding="utf-8"))["posts"]
    summary, comparisons, differences = [], 0, []
    for source in data["sources"]:
        posts = source["posts"]
        assert source["status"] in {"READ", "WARNING"} and source["errorCode"] is None
        assert source["collectedCount"] == len(posts) >= 5
        assert len({p["externalId"] for p in posts}) == len(posts)
        assert source["previewIds"] == [p["externalId"] for p in posts[:source["previewLimit"]]]
        ordered = sorted(posts, key=lambda p: (-datetime.fromisoformat((p["publishedAt"] or p["observedAt"]).replace("Z", "+00:00")).timestamp(), p["externalId"]))
        assert [p["externalId"] for p in ordered] == [p["externalId"] for p in posts]
        for post in posts:
            url = urlparse(post["originalUrl"])
            assert url.scheme == "https" and url.hostname and not url.username
            assert post["publicationPrecision"] in {"DAY", "SECOND", "UNKNOWN"}
            assert (post["publishedAt"] is None) == (post["publicationPrecision"] == "UNKNOWN")
            if post["contentState"] in {"NO_CAPTION", "UNAVAILABLE"}:
                assert post["content"] == ""
            else:
                assert post["contentState"] in {"PRESENT", "PARTIAL"} and post["content"].strip()
            if source["kind"] == "FACEBOOK_PAGE":
                assert post["originalUrl"] == f"https://www.facebook.com/{source['sourceKey']}/posts/{post['externalId']}"
                previous = old.get(source["sourceKey"] + ":" + post["externalId"])
                if previous:
                    comparisons += 1
                    if previous["context"] != post["content"] or previous["metadata"]["timestamp"] != datetime.fromisoformat(post["publishedAt"].replace("Z", "+00:00")).timestamp():
                        differences.append(post["externalId"])
        summary.append({"sourceKey": source["sourceKey"], "posts": len(posts), "preview": len(source["previewIds"]),
                        "contentStates": dict(Counter(p["contentState"] for p in posts)), "warnings": source["warningCodes"]})
    # The historical comparison is evidence, not an assertion that a live caption cannot be edited.
    result = {"checksPassed": True, "scope": "Saved output integrity/order/states only; not independent source completeness",
              "sources": summary, "historicalCaptionDateComparisons": comparisons, "historicalCaptionDateDifferences": differences}
    (ROOT / "research/m04/sample_validation.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    raise SystemExit(main())
