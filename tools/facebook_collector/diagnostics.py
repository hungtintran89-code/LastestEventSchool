"""Bounded public contract diagnostics. Reads data only; never executes web scripts."""

from datetime import datetime, timezone
import json
from pathlib import Path
import re

from .collector import PageDocument, PublicCollector, resolve_page_id
from .protocol import headers, payload


def main():
    settings = json.loads(Path(__file__).with_name("config.json").read_text(encoding="utf-8"))
    page = settings["pages"][0]
    collector = PublicCollector(settings)
    results = []
    try:
        response = collector.request("GET", page["url"], headers=headers(page["url"]))
        page_id, title = resolve_page_id(response.text, page["handle"])
        html = response.text
        initial = PageDocument()
        initial.feed(html)
        operation_mentions = sorted(set(re.findall(r"(?:ProfileCometTimeline|CometSinglePost)[A-Za-z0-9_]+", html)))
        # Compare ordinary anonymous request settings without changing identity or authentication.
        for name, count, referer in [
            ("current_parameters", 5, page["url"]),
            ("upstream_parameters", 3, f"https://www.facebook.com/profile.php?id={page_id}"),
        ]:
            response = collector.request("POST", "https://www.facebook.com/api/graphql/", headers=headers(referer),
                                         data=payload(page_id, None, count=count, doc_id=settings["doc_id"]))
            decoder, index, documents = json.JSONDecoder(), 0, []
            text = response.text
            while index < len(text):
                while index < len(text) and text[index].isspace():
                    index += 1
                if text.startswith("for (;;);", index):
                    index += 9
                    continue
                if index >= len(text):
                    break
                document, index = decoder.raw_decode(text, index)
                documents.extend(document if isinstance(document, list) else [document])
            errors = [{key: str(value)[:1000] for key, value in error.items()}
                      for doc in documents for error in doc.get("errors", []) if isinstance(error, dict)][:5]
            # Error envelopes contain source diagnostics; request cookies/headers/tokens are not exported.
            results.append({"variant": name, "http_status": response.status_code,
                            "response_documents": len(documents), "errors": errors,
                            "frames": [{"path": doc.get("path"), "data_keys": list((doc.get("data") or {}).keys())[:12]}
                                       for doc in documents],
                            "documents_with_data": sum(isinstance(doc.get("data"), dict) for doc in documents)})
        print(json.dumps({"checked_at": datetime.now(timezone.utc).isoformat(), "page_id": page_id, "title": title,
                          "operation_mentions_in_public_html": operation_mentions, "variants": results,
                          "requests": collector.journal, "personal_credentials_used": False}, ensure_ascii=False, indent=2))
    finally:
        collector.close()


if __name__ == "__main__":
    main()
