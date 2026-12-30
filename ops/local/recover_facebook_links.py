"""Convert explicitly inspected public post HTML snapshots to an archive; no network or DB writes.

Open Graph is only a preview. Captions stay PARTIAL and missing publication dates stay null.
Use the existing archive importer in dry-run mode before importing these historical posts.
"""

import argparse
from datetime import datetime, timezone
from html.parser import HTMLParser
import json
from pathlib import Path
import re
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[2]
HOSTS = {"www.facebook.com", "web.facebook.com", "facebook.com"}


class Metadata(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.values = {}

    def handle_starttag(self, tag, attrs):
        if tag != "meta":
            return
        fields = dict(attrs)
        key, value = fields.get("property"), fields.get("content")
        if key and value is not None:
            self.values.setdefault(key, value)


def facebook_uri(value):
    uri = urlsplit(value)
    if (uri.scheme != "https" or uri.hostname not in HOSTS or uri.username or uri.password
            or uri.port not in (None, 443) or uri.fragment or len(value) > 2048):
        raise ValueError("Expected a public HTTPS Facebook URL")
    return uri


def extract_post(html, source_url, source_key, observed):
    if len(html.encode("utf-8")) > 5 * 1024 * 1024:
        raise ValueError("HTML snapshot exceeds byte limit")
    source = facebook_uri(source_url)
    handle = source.path.strip("/")
    if not re.fullmatch(r"[A-Za-z0-9.]+", handle):
        raise ValueError("Expected a Page URL with one handle")
    parser = Metadata()
    parser.feed(html)
    canonical = facebook_uri(parser.values.get("og:url", ""))
    match = re.fullmatch(r"/([^/]+)/posts/(?:[^/]+/)?([1-9][0-9]{4,49})/?", canonical.path)
    if not match or match[1].casefold() != handle.casefold():
        raise ValueError("Post metadata does not belong to the expected Page")
    post_id = match[2]
    content = parser.values.get("og:description", "").replace("\r\n", "\n").strip()
    if not content or len(content) > 200000 or "\x00" in content:
        raise ValueError("No usable public caption preview; do not fabricate one")
    return post_id, {
        "handle": source_key,
        "link": f"https://www.facebook.com/{handle}/posts/{post_id}",
        "title": None,
        "context": content,
        "first_seen_at": observed,
        "last_seen_at": observed,
        "metadata": {
            "post_id": post_id,
            "published_at": None,
            "content_status": "partial",
            "explicitly_truncated": True,
            "media_types": ["IMAGE"] if parser.values.get("og:image") else [],
        },
    }


def local_path(value):
    path = Path(value).resolve()
    if not path.is_relative_to(ROOT):
        raise ValueError("Snapshot/output must remain inside the workspace")
    return path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-url", required=True)
    parser.add_argument("--source-key", required=True)
    parser.add_argument("--source-name", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("snapshots", nargs="+")
    args = parser.parse_args()
    if not 1 <= len(args.snapshots) <= 10:
        parser.error("Expected 1..10 explicitly inspected snapshots")
    observed = datetime.now(timezone.utc).isoformat()
    posts = {}
    for name in args.snapshots:
        path = local_path(name)
        if path.stat().st_size > 5 * 1024 * 1024:
            raise ValueError("Snapshot exceeds byte limit")
        post_id, post = extract_post(path.read_text(encoding="utf-8"), args.source_url,
                                     args.source_key, observed)
        if post_id in posts:
            raise ValueError("Duplicate linked post ID")
        posts[post_id] = post
    archive = {
        "schema_version": 1, "updated_at": observed,
        "pages": {args.source_key: {
            "name": args.source_name, "url": args.source_url, "kind": "FACEBOOK_PAGE",
            "last_status": "PARTIAL", "warning_codes": ["LINK_METADATA_ONLY"],
        }},
        "posts": {args.source_key + ":" + key: value for key, value in posts.items()},
    }
    destination = local_path(args.output)
    destination.parent.mkdir(parents=True, exist_ok=True)
    with destination.open("x", encoding="utf-8") as stream:
        json.dump(archive, stream, ensure_ascii=False, indent=2)
        stream.write("\n")
    print(json.dumps({"archive": destination.relative_to(ROOT).as_posix(),
                      "postIds": list(posts), "contentState": "PARTIAL",
                      "publishedAt": None, "databaseModified": False}))


if __name__ == "__main__":
    main()
