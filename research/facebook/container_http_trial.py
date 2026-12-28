"""Small runner executed only in a restricted Docker container after manual review."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import ipaddress
import hashlib
import json
import socket
import sys
import time
import traceback
from urllib.parse import urlparse

import requests


class StopTrial(BaseException):
    pass


REQUESTS = []
ORIGINAL_SEND = requests.adapters.HTTPAdapter.send
STARTED = time.monotonic()


def guarded_send(self, request, **kwargs):
    parsed = urlparse(request.url)
    host = parsed.hostname or ""
    if not (host == "facebook.com" or host.endswith(".facebook.com") or host.endswith(".fbcdn.net")):
        raise StopTrial("Network allowlist denied host")
    if parsed.scheme != "https" or parsed.path.startswith(("/login", "/checkpoint")):
        raise StopTrial("Stopped at unsupported transport or authentication route")
    for address in socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM):
        if not ipaddress.ip_address(address[4][0]).is_global:
            raise StopTrial("Non-public destination denied")
    if len(REQUESTS) >= 12 or time.monotonic() - STARTED > 65:
        raise StopTrial("Small-sample request/time limit reached")
    kwargs["proxies"] = {}
    kwargs["verify"] = True
    kwargs["timeout"] = (8, 15)
    entry = {"method": request.method, "host": host, "path": parsed.path, "status": None}
    REQUESTS.append(entry)
    response = ORIGINAL_SEND(self, request, **kwargs)
    entry["status"] = response.status_code
    if response.status_code in {401, 403, 429}:
        raise StopTrial(f"Stopped on HTTP {response.status_code}; no retries or proxy rotation")
    return response


def summarize_post(post):
    text = str(post.get("text") or post.get("post_text") or "")
    return {
        "post_id": post.get("post_id") or post.get("id"),
        "page_name": post.get("page_name"),
        "url": post.get("permalink") or post.get("post_url") or post.get("url"),
        "published_at": str(post.get("created_at") or post.get("time") or post.get("timestamp") or ""),
        "text_length": len(text),
        "text_sha256": hashlib.sha256(text.encode("utf-8")).hexdigest(),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--kind", choices=["mohdtalal3", "pb2106", "kevinzg"], required=True)
    parser.add_argument("--page", required=True)
    parser.add_argument("--limit", type=int, choices=[3, 10], default=3)
    args = parser.parse_args()
    if args.page not in {"TruongDaihocSaiGon.SGU", "TuoitrekhoaCongngheThongtinSGU"}:
        raise ValueError("Only the two user-authorized public Pages are allowed")
    requests.adapters.HTTPAdapter.send = guarded_send
    sys.path.insert(0, "/repo")
    report = {"checked_at_utc": datetime.now(timezone.utc).isoformat(), "kind": args.kind, "page": args.page,
              "personal_cookies_or_credentials": False, "limit": args.limit, "posts": []}
    try:
        if args.kind == "mohdtalal3":
            from scraper import config
            config.set_session(cookies={}, fb_dtsg="", proxies=None)
            from scraper import page_posts
            original_nodes = page_posts._story_nodes
            observations = []

            def text_paths(value, prefix="", depth=0):
                found = []
                if depth > 12:
                    return found
                if isinstance(value, dict):
                    for key, child in value.items():
                        path = prefix + "." + key
                        if key == "text" and isinstance(child, str) and child:
                            found.append({"path": path, "length": len(child)})
                        elif key not in {"feedback", "comments", "actors"}:
                            found.extend(text_paths(child, path, depth + 1))
                elif isinstance(value, list):
                    for index, child in enumerate(value[:8]):
                        found.extend(text_paths(child, prefix + f"[{index}]", depth + 1))
                return found

            def observed_nodes(cleaned):
                nodes, block = original_nodes(cleaned)
                for node in nodes:
                    observations.append({"post_id": node.get("post_id"), "text_fields": text_paths(node)[:16]})
                return nodes, block

            page_posts._story_nodes = observed_nodes
            posts = page_posts.fetch_posts(f"https://www.facebook.com/{args.page}", limit=args.limit, download_images=False, batch_size=0)
            report["posts"] = [summarize_post(post) for post in posts[:args.limit]]
            report["node_observations"] = observations
        else:
            import facebook_scraper
            facebook_scraper.unset_cookies()
            try:
                for post in facebook_scraper.get_posts(args.page, pages=1, timeout=15,
                                                       options={"comments": False, "reactors": False, "reactions": False, "allow_extra_requests": False}):
                    report["posts"].append(summarize_post(post))
                    if len(report["posts"]) >= args.limit:
                        break
            finally:
                facebook_scraper._scraper.session.close()
        report["result"] = "POSTS_RETURNED" if report["posts"] else "NO_POSTS_RETURNED"
    except StopTrial as error:
        report["result"] = "STOPPED_BY_TRIAL_GUARD"
        report["reason"] = str(error)
    except Exception as error:
        report["result"] = "RUNTIME_ERROR"
        report["error_type"] = type(error).__name__
        report["reason"] = str(error)[:500]
        report["traceback"] = traceback.format_exc(limit=6)
    finally:
        report["seconds"] = round(time.monotonic() - STARTED, 2)
        report["requests"] = REQUESTS
        report["post_count"] = len(report["posts"])
        report["posts_with_text"] = sum(post["text_length"] > 0 for post in report["posts"])
        report["unique_post_ids"] = len({post["post_id"] for post in report["posts"]})
        print("TRIAL_RESULT_JSON=" + json.dumps(report, ensure_ascii=False, default=str), flush=True)


if __name__ == "__main__":
    main()
