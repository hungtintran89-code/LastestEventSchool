"""Collect a bounded sample of public timeline posts without personal credentials."""

from __future__ import annotations

from datetime import datetime, timezone
import copy
from html.parser import HTMLParser
import hashlib
import ipaddress
import json
import re
import socket
import time
import unicodedata
from urllib.parse import parse_qs, urlparse

import requests

from .protocol import DEFAULT_DOC_ID, headers, payload


class CollectorError(RuntimeError):
    pass


class AccessStopped(CollectorError):
    pass


class ResponseError(CollectorError):
    def __init__(self, message, details=None):
        super().__init__(message)
        self.details = details


def get_path(value, *parts):
    for part in parts:
        if not isinstance(value, dict):
            return None
        value = value.get(part)
    return value


def decode_documents(text):
    """Decode complete JSON/NDJSON records, preserving braces and markers in strings."""
    decoder = json.JSONDecoder()
    index, documents = 0, []
    while index < len(text):
        while index < len(text) and text[index].isspace():
            index += 1
        if text.startswith("for (;;);", index):
            index += len("for (;;);")
            continue
        if index >= len(text):
            break
        try:
            value, index = decoder.raw_decode(text, index)
        except ValueError as error:
            raise ResponseError("Facebook returned invalid or incomplete JSON") from error
        records = value if isinstance(value, list) else [value]
        for record in records:
            if not isinstance(record, dict):
                raise ResponseError("Expected a Facebook response object")
            errors = record.get("errors") or []
            fatal_errors = [row for row in errors if not isinstance(row, dict) or row.get("severity") != "WARNING"]
            if record.get("error") or fatal_errors:
                code = errors[0].get("code") if errors and isinstance(errors[0], dict) else record.get("error")
                details = [{key: row.get(key) for key in ("code", "message", "path", "severity") if row.get(key) is not None}
                           for row in errors[:3] if isinstance(row, dict)]
                raise ResponseError(f"Facebook reported an upstream error (code={code})", details=details)
            documents.append(record)
    if not documents:
        raise ResponseError("Facebook returned an empty response")
    return documents


def timeline_records(documents):
    """Read top-level timeline stories; do not mistake a shared story for another post."""
    stories, page_info, saw_connection = [], {}, False

    def walk(value):
        nonlocal saw_connection
        if isinstance(value, dict):
            if value.get("__typename") == "Story" and value.get("post_id"):
                stories.append(value)
                return
            for key in ("timeline_list_feed_units", "timeline_feed_units"):
                connection = value.get(key)
                if isinstance(connection, dict):
                    saw_connection = True
                    for edge in connection.get("edges") or []:
                        if isinstance(edge, dict) and isinstance(edge.get("node"), dict):
                            stories.append(edge["node"])
                    page_info.update(connection.get("page_info") or {})
                    return
            if isinstance(value.get("page_info"), dict):
                page_info.update(value["page_info"])
            for child in value.values():
                walk(child)
        elif isinstance(value, list):
            for child in value:
                walk(child)

    roots = []
    for document in documents:
        data = document.get("data")
        if not isinstance(data, dict):
            continue
        path = document.get("path") or []
        if path and path[-1] == "page_info":
            page_info.update(data)
            saw_connection = True
        if path:
            # Relay can stream the caption after its parent Story. Apply fragments
            # to the original tree before reading it, rather than losing the patch.
            applied = False
            for root in roots:
                target = root
                try:
                    if not isinstance(root, dict) or path[0] not in root:
                        continue
                    for part in path[:-1]:
                        target = target[part]
                    key = path[-1]
                    if isinstance(target, list) and isinstance(key, int) and key == len(target):
                        target.append(copy.deepcopy(data))
                        applied = True
                        break
                    existing = target.get(key) if isinstance(target, dict) else target[key]
                    if isinstance(existing, dict):
                        existing.update(copy.deepcopy(data))
                    else:
                        target[key] = copy.deepcopy(data)
                    applied = True
                    break
                except (KeyError, IndexError, TypeError):
                    continue
            if not applied:
                roots.append(copy.deepcopy(data))
        else:
            roots.append(copy.deepcopy(data))
    for root in roots:
        walk(root)
    if not stories and not saw_connection:
        raise ResponseError("Response has no recognized public timeline; not treated as an empty Page")
    unique = {}
    for story in stories:
        post_id = str(story.get("post_id") or "")
        if post_id:
            # Prefer the most detailed occurrence when a response repeats a node.
            def quality(node):
                inner = get_path(node, "comet_sections", "content", "story") or node
                return (max(len(own_caption(node)[0]), len(own_caption(inner)[0])), len(json.dumps(node)))
            if post_id not in unique or quality(story) > quality(unique[post_id]):
                unique[post_id] = story
    return list(unique.values()), page_info


class PageDocument(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.metadata = {}
        self.scripts = []
        self._json_script = False

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "meta" and attrs.get("property") and attrs.get("content"):
            self.metadata[attrs["property"]] = attrs["content"]
        if tag == "script":
            self._json_script = attrs.get("type") == "application/json"

    def handle_endtag(self, tag):
        if tag == "script":
            self._json_script = False

    def handle_data(self, data):
        if self._json_script:
            try:
                self.scripts.append(json.loads(data))
            except ValueError:
                pass


def embedded_stories(html):
    """Read inert public JSON only. Never execute scripts or load linked assets."""
    document = PageDocument()
    document.feed(html)
    try:
        nodes, _ = timeline_records([{"data": script} for script in document.scripts if isinstance(script, dict)])
        return {str(node["post_id"]): node for node in nodes if node.get("post_id")}
    except ResponseError:
        return {}


def post_sort_key(post):
    return (post["metadata"]["timestamp"], int(post["metadata"]["post_id"]))


def resolve_page_id(html, handle):
    document = PageDocument()
    document.feed(html)
    ids = set()
    for key in ("al:android:url", "al:ios:url"):
        match = re.match(r"fb://profile/([1-9][0-9]*)", document.metadata.get(key, ""))
        if match:
            ids.add(match.group(1))

    def walk(value):
        if isinstance(value, dict):
            if str(value.get("userVanity", "")).casefold() == handle.casefold():
                page_id = str(value.get("userID", ""))
                if re.fullmatch(r"[1-9][0-9]*", page_id):
                    ids.add(page_id)
            for child in value.values():
                walk(child)
        elif isinstance(value, list):
            for child in value:
                walk(child)

    for script in document.scripts:
        walk(script)
    if len(ids) != 1:
        raise ResponseError("Could not unambiguously resolve the requested public Page ID")
    return next(iter(ids)), document.metadata.get("og:title")


def own_caption(story):
    candidates = []
    for path in (
        ("message", "text"),
        ("comet_sections", "message", "story", "message", "text"),
        ("comet_sections", "message_container", "story", "message", "text"),
    ):
        text = get_path(story, *path)
        if isinstance(text, str) and text.strip():
            candidates.append((text.strip(), ".".join(path)))
    return max(candidates, key=lambda item: len(item[0])) if candidates else ("", None)


def normalized_text(text):
    return " ".join(unicodedata.normalize("NFC", text).split())


def normalize_story(node, handle, page_id):
    post_id = str(node.get("post_id") or "")
    timestamp = node.get("creation_time")
    if not re.fullmatch(r"[1-9][0-9]*", post_id):
        raise ResponseError("Timeline story has no valid post ID")
    if (isinstance(timestamp, bool) or not isinstance(timestamp, (int, float))
            or not 1072915200 <= timestamp <= time.time() + 86400):
        raise ResponseError("Timeline story has no usable publication timestamp")
    published = datetime.fromtimestamp(timestamp, timezone.utc)
    content_story = get_path(node, "comet_sections", "content", "story") or node
    if not isinstance(content_story, dict):
        raise ResponseError("Timeline story content has an unsupported shape")
    own, own_source = own_caption(content_story)
    if not own:
        own, own_source = own_caption(node)
    shared_story = content_story.get("attached_story") or get_path(content_story, "comet_sections", "attached_story", "story", "attached_story") or node.get("attached_story")
    shared, shared_source = own_caption(shared_story) if isinstance(shared_story, dict) else ("", None)
    context = own
    origin = "page_caption" if own else "not_provided"
    if shared and normalized_text(shared) not in normalized_text(own):
        context = own + "\n\n[nội dung bài được chia sẻ]\n" + shared if own else shared
        origin = "page_and_shared_caption" if own else "shared_caption"
    truncated = any(get_path(candidate, *path) is True
                    for candidate in (node, content_story)
                    for path in (("message", "is_truncated"), ("message", "truncated"),
                                 ("comet_sections", "message", "story", "message", "is_truncated")))
    media_types = set()

    def media_walk(value):
        if isinstance(value, dict):
            typename = value.get("__typename")
            if typename in {"Photo", "Video", "Reel", "ExternalUrl", "Album"}:
                media_types.add(typename.lower())
            for key, child in value.items():
                if key not in {"feedback", "comments", "actors"}:
                    media_walk(child)
        elif isinstance(value, list):
            for child in value:
                media_walk(child)

    media_walk(node.get("attachments") or [])
    media_walk(content_story.get("attachments") or [])
    link = f"https://www.facebook.com/{handle}/posts/{post_id}"
    for candidate in (node.get("url"), node.get("permalink_url"), node.get("permalink"), content_story.get("url")):
        if not isinstance(candidate, str):
            continue
        parsed = urlparse(candidate)
        if parsed.scheme == "https" and parsed.hostname in {"www.facebook.com", "web.facebook.com", "facebook.com"} and ("/posts/" in parsed.path or parsed.path == "/permalink.php"):
            link = candidate
            break
    status = "provided" if context else ("photo_without_caption_in_response" if "photo" in media_types else "caption_not_provided")
    return {
        "link": link, "context": context,
        "metadata": {
            "post_id": post_id, "page_id": page_id, "published_at": published.isoformat(),
            "timestamp": int(timestamp), "content_status": status, "content_origin": origin,
            "caption_path": own_source, "shared_caption_path": shared_source,
            "media_types": sorted(media_types), "context_length": len(context),
            "context_sha256": hashlib.sha256(context.encode("utf-8")).hexdigest(),
            "is_shared": isinstance(shared_story, dict),
            "explicitly_truncated": truncated,
        },
    }


class PublicAdapter(requests.adapters.HTTPAdapter):
    def __init__(self, journal, max_requests):
        super().__init__(max_retries=0)
        self.journal, self.max_requests = journal, max_requests

    def send(self, request, **kwargs):
        parsed = urlparse(request.url)
        if parsed.scheme != "https" or parsed.hostname not in {"facebook.com", "www.facebook.com", "web.facebook.com"} or parsed.username or parsed.port not in {None, 443}:
            raise AccessStopped("Request outside the public Facebook allowlist was stopped")
        if parsed.path.startswith(("/login", "/checkpoint")):
            raise AccessStopped("Facebook redirected to authentication; collection stopped")
        for result in socket.getaddrinfo(parsed.hostname, 443, type=socket.SOCK_STREAM):
            if not ipaddress.ip_address(result[4][0]).is_global:
                raise AccessStopped("A non-public network destination was stopped")
        if len(self.journal) >= self.max_requests:
            raise AccessStopped("Configured request limit reached")
        kwargs.update(proxies={}, verify=True, timeout=(8, 20))
        entry = {"method": request.method, "host": parsed.hostname, "path": parsed.path, "status": None}
        self.journal.append(entry)
        response = super().send(request, **kwargs)
        entry["status"] = response.status_code
        if response.status_code in {401, 403, 429}:
            response.close()
            raise AccessStopped(f"Facebook HTTP {response.status_code}; no authentication or proxy fallback attempted")
        return response


class PublicCollector:
    def __init__(self, settings):
        self.settings, self.journal = settings, []
        self.session = requests.Session()
        self.session.trust_env = False
        adapter = PublicAdapter(self.journal, settings.get("max_requests_per_page", 16))
        self.session.mount("https://", adapter)
        self.session.mount("http://", adapter)

    def close(self):
        self.session.close()

    def request(self, method, url, **kwargs):
        for attempt in range(2):
            try:
                response = self.session.request(method, url, stream=True, **kwargs)
                if response.status_code in {500, 502, 503, 504} and attempt == 0:
                    response.close()
                    time.sleep(1)
                    continue
                content, total = [], 0
                try:
                    response.raise_for_status()
                    for chunk in response.iter_content(chunk_size=65536):
                        total += len(chunk)
                        if total > 8_000_000:
                            raise ResponseError("Response exceeds the bounded experiment size")
                        content.append(chunk)
                    response._content = b"".join(content)
                    response._content_consumed = True
                finally:
                    response.close()
                return response
            except (requests.Timeout, requests.ConnectionError):
                if attempt:
                    raise
                time.sleep(1)
        raise ResponseError("Transient source failure")

    def fetch(self, page, known_ids=()):
        handle = page["handle"]
        if not re.fullmatch(r"[A-Za-z0-9_.-]+", handle):
            raise ValueError("Expected a public Page handle")
        response = self.request("GET", page["url"], headers=headers(page["url"]))
        page_id, observed_title = resolve_page_id(response.text, handle)
        initial_stories = embedded_stories(response.text)
        candidates, warnings, cursors = {}, [], set()
        upstream_warnings = []
        cursor, exhausted = None, False
        batches, overlap, batch_error = 0, 0, None
        stop_reason = "batch_budget"
        known_ids = set(known_ids)
        for batch in range(self.settings.get("max_batches", 8)):
            try:
                response = self.request(
                    "POST", "https://www.facebook.com/api/graphql/",
                    headers=headers(page["url"]),
                    data=payload(page_id, cursor, count=self.settings.get("batch_size", 5), doc_id=self.settings.get("doc_id", DEFAULT_DOC_ID)),
                )
                documents = decode_documents(response.text)
                nodes, info = timeline_records(documents)
            except (CollectorError, requests.RequestException) as error:
                if not candidates:
                    raise
                batch_error = {"type": type(error).__name__, "reason": str(error), "details": getattr(error, "details", None)}
                stop_reason = "source_error"
                break
            for document in documents:
                for warning in document.get("errors") or []:
                    if isinstance(warning, dict):
                        upstream_warnings.append({key: warning.get(key) for key in ("message", "path", "severity") if warning.get(key) is not None})
            batches += 1
            batch_ids = []
            for node in nodes:
                try:
                    post = normalize_story(node, handle, page_id)
                except CollectorError as error:
                    warnings.append(str(error))
                    continue
                key = post["metadata"]["post_id"]
                batch_ids.append(key)
                previous = candidates.get(key)
                if previous is None or len(post["context"]) > len(previous["context"]):
                    candidates[key] = post
            next_cursor = info.get("end_cursor")
            if info.get("has_next_page") is False:
                exhausted = True
                stop_reason = "public_timeline_exhausted"
                break
            overlap = overlap + 1 if batch_ids and all(key in known_ids for key in batch_ids) else 0
            if (known_ids and batches >= self.settings.get("min_batches_before_overlap", 4)
                    and overlap >= self.settings.get("known_overlap_batches", 2)):
                stop_reason = "known_overlap_window"
                break
            if not next_cursor:
                if len(candidates) < self.settings.get("candidate_limit", 20):
                    warnings.append("No continuation cursor; newest selection is limited to the returned candidate window")
                stop_reason = "missing_cursor"
                break
            if next_cursor in cursors:
                warnings.append("Repeated pagination cursor; stopped instead of looping")
                stop_reason = "repeated_cursor"
                break
            cursors.add(next_cursor)
            cursor = next_cursor
            if len(candidates) >= self.settings.get("candidate_limit", 20):
                stop_reason = "candidate_budget"
                break
            time.sleep(0.5)
        fallbacks = []
        for post in sorted(candidates.values(), key=post_sort_key, reverse=True)[:self.settings.get("posts_per_page", 5)]:
            if post["context"] and not post["metadata"].get("explicitly_truncated"):
                continue
            key = post["metadata"]["post_id"]
            fallback = initial_stories.get(key)
            method = "public_page_embedded_json"
            if fallback is None and len(fallbacks) < self.settings.get("max_permalink_fallbacks", 3) and batch_error is None:
                try:
                    single = self.request("GET", post["link"], headers=headers(page["url"]))
                    fallback = embedded_stories(single.text).get(key)
                    method = "public_permalink_embedded_json"
                except (CollectorError, requests.RequestException) as error:
                    fallbacks.append({"post_id": key, "status": "failed", "reason": str(error)})
                    if isinstance(error, AccessStopped):
                        break
                    continue
            if fallback is not None:
                node = copy.deepcopy(fallback)
                node.setdefault("creation_time", post["metadata"]["timestamp"])
                try:
                    enriched = normalize_story(node, handle, page_id)
                    if len(enriched["context"]) > len(post["context"]):
                        # Identity and original timeline publication time are authoritative.
                        enriched["link"] = post["link"]
                        enriched["metadata"]["timestamp"] = post["metadata"]["timestamp"]
                        enriched["metadata"]["published_at"] = post["metadata"]["published_at"]
                        enriched["metadata"]["enrichment_method"] = method
                        candidates[key] = enriched
                        fallbacks.append({"post_id": key, "status": "caption_enriched", "method": method})
                        continue
                except CollectorError as error:
                    warnings.append("Permalink fragment could not be normalized: " + str(error))
            fallbacks.append({"post_id": key, "status": "no_additional_caption"})
        ordered = sorted(candidates.values(), key=post_sort_key, reverse=True)
        selected = ordered[:self.settings.get("posts_per_page", 5)]
        collected = ordered[:self.settings.get("collected_posts_limit", len(ordered))]
        if known_ids and selected and not known_ids.intersection(post["metadata"]["post_id"] for post in selected):
            warnings.append("No previously observed ID in the selected window; a collection gap cannot be ruled out. Consider --reconcile.")
        return {
            "handle": handle, "name": page["name"], "url": page["url"],
            "page_id": page_id, "observed_title": observed_title,
            "posts": [{"link": item["link"], "context": item["context"]} for item in selected],
            "metadata": [item["metadata"] for item in selected],
            "collected_posts": collected,
            "diagnostics": {
                "status": "ok" if batch_error is None and len(selected) == self.settings.get("posts_per_page", 5) else "partial",
                "candidate_count": len(candidates), "batches": batches, "timeline_exhausted": exhausted,
                "collected_count": len(collected),
                "selection": "newest by published time within the bounded public candidate window",
                "warnings": warnings, "requests": self.journal,
                "upstream_warnings": upstream_warnings,
                "stop_reason": stop_reason, "batch_error": batch_error, "caption_fallbacks": fallbacks,
                "newest_coverage": "unverified_public_window_only",
                "content_completeness": "not_verified_against_facebook_ui",
            },
        }
