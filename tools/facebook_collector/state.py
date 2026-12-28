"""Validated, idempotent JSON archive and chronological views (stdlib only)."""

from copy import deepcopy
from datetime import datetime, timezone
import hashlib
import re
from urllib.parse import urlparse


def empty_archive():
    return {"schema_version": 1, "updated_at": None, "pages": {}, "posts": {}}


def validate_post(post):
    if not isinstance(post, dict) or not isinstance(post.get("context"), str):
        raise ValueError("Post must have a text context")
    if len(post["context"]) > 2_000_000:
        raise ValueError("Post caption exceeds archive limit")
    link = post.get("link")
    if not isinstance(link, str) or len(link) > 8000 or any(ord(char) < 32 for char in link):
        raise ValueError("Invalid post link")
    parsed = urlparse(link)
    if (parsed.scheme != "https" or parsed.hostname not in {"facebook.com", "www.facebook.com", "web.facebook.com"}
            or parsed.username or parsed.password or parsed.port not in {None, 443}):
        raise ValueError("Post link must be a public HTTPS Facebook URL")
    metadata = post.get("metadata", {})
    if not re.fullmatch(r"[1-9][0-9]*", str(metadata.get("post_id", ""))):
        raise ValueError("Post has no valid ID")
    timestamp = metadata.get("timestamp")
    if isinstance(timestamp, bool) or not isinstance(timestamp, int) or not 1072915200 <= timestamp <= 32503680000:
        raise ValueError("Post has no valid publication timestamp")
    datetime.fromtimestamp(timestamp, timezone.utc)


def sort_key(post):
    return (post["metadata"]["timestamp"], int(post["metadata"]["post_id"]), post.get("handle", ""))


def known_posts(archive, handles):
    """Only public numeric IDs enter the container; no archive or credentials mount."""
    return {handle: [row["metadata"]["post_id"] for row in
                     sorted((row for row in archive["posts"].values() if row["handle"] == handle), key=sort_key, reverse=True)[:500]]
            for handle in handles}


def observations(page):
    if "collected_posts" in page:
        return page["collected_posts"]
    posts, metadata = page.get("posts", []), page.get("metadata", [])
    if len(posts) != len(metadata):
        raise ValueError("Posts and publication metadata have different lengths")
    return [dict(post, metadata=meta) for post, meta in zip(posts, metadata)]


def apply_report(archive, report, settings):
    """Return a new archive; a failed run never clears previously collected posts."""
    if archive.get("schema_version") != 1:
        raise ValueError("Unsupported archive version")
    configured = {page["handle"]: page for page in settings["pages"]}
    received = [page["handle"] for page in report["pages"]]
    if len(received) != len(set(received)) or set(received) != set(configured):
        raise ValueError("Unexpected or duplicate Page in collector output")
    collected_at = report["collected_at"]
    if datetime.fromisoformat(collected_at).tzinfo is None:
        raise ValueError("Collection time must include its timezone")
    result = deepcopy(archive)
    stats = {"inserted": 0, "updated": 0, "unchanged": 0, "preserved_captions": 0, "by_page": {}}
    for page in report["pages"]:
        handle, diagnostics = page["handle"], page["diagnostics"]
        page_stats = {"inserted": 0, "updated": 0, "unchanged": 0, "preserved_captions": 0}
        health = result["pages"].setdefault(handle, {"last_success_at": None, "consecutive_failures": 0})
        health.update(name=configured[handle]["name"], url=configured[handle]["url"], last_attempt_at=collected_at,
                      last_status=diagnostics["status"], stop_reason=diagnostics.get("stop_reason"),
                      source_warning_count=len(diagnostics.get("upstream_warnings", [])),
                      last_error=diagnostics.get("reason") or diagnostics.get("batch_error"),
                      newest_coverage="unverified_public_window_only")
        if diagnostics["status"] == "ok":
            health.update(last_success_at=collected_at, consecutive_failures=0)
        else:
            health["consecutive_failures"] += 1
        seen = set()
        for incoming in observations(page):
            validate_post(incoming)
            post_id = incoming["metadata"]["post_id"]
            key = handle + ":" + post_id
            if key in seen:
                raise ValueError("Duplicate post in a Page observation")
            seen.add(key)
            old = result["posts"].get(key)
            post = deepcopy(incoming)
            post.update(handle=handle, source_name=configured[handle]["name"],
                        first_seen_at=old["first_seen_at"] if old else collected_at,
                        last_seen_at=collected_at, content_retained_from_earlier_observation=False)
            history = deepcopy(old.get("content_history", [])) if old else []
            if old and old["context"] and (not post["context"] or post["metadata"].get("explicitly_truncated")):
                post["latest_observation_content_status"] = post["metadata"].get("content_status")
                post["context"], post["metadata"] = old["context"], deepcopy(old["metadata"])
                post["content_retained_from_earlier_observation"] = True
                page_stats["preserved_captions"] += 1
            if old and old["metadata"]["timestamp"] != post["metadata"]["timestamp"]:
                post["observed_conflicting_timestamp"] = post["metadata"]["timestamp"]
                post["metadata"]["timestamp"] = old["metadata"]["timestamp"]
            post["metadata"]["published_at"] = datetime.fromtimestamp(post["metadata"]["timestamp"], timezone.utc).isoformat()
            post["metadata"]["context_sha256"] = hashlib.sha256(post["context"].encode("utf-8")).hexdigest()
            post["metadata"]["context_length"] = len(post["context"])
            if old is None:
                page_stats["inserted"] += 1
                revision = 1
            elif old["context"] != post["context"]:
                page_stats["updated"] += 1
                history.append({"context": old["context"], "last_observed_at": old["last_seen_at"],
                                "revision": old["content_revision"]})
                revision = old["content_revision"] + 1
            else:
                page_stats["unchanged"] += 1
                revision = old["content_revision"]
            post.update(content_revision=revision, content_history=history)
            result["posts"][key] = post
        stats["by_page"][handle] = page_stats
        for name, value in page_stats.items():
            stats[name] += value
    result["updated_at"] = collected_at
    stats["archive_total"] = len(result["posts"])
    return result, stats


def latest_views(archive, settings):
    grouped, feed = {}, []
    for source in settings["pages"]:
        rows = sorted((post for post in archive["posts"].values() if post["handle"] == source["handle"]),
                      key=sort_key, reverse=True)[:settings["posts_per_page"]]
        for post in rows:
            validate_post(post)
        grouped[source["handle"]] = [{"link": post["link"], "context": post["context"]} for post in rows]
        feed.extend(rows)
    feed.sort(key=sort_key, reverse=True)
    return grouped, feed
