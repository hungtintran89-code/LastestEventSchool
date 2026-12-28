"""Read-only research probes. Does not run scrapers or start paid Actor runs."""

from __future__ import annotations

import argparse
import ast
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import time
import urllib.error
import urllib.parse
import urllib.request
import warnings


REPOSITORIES = [
    ("harshit776/facebook_crawler", "master", "crawler.py"),
    ("kevinzg/facebook-scraper", "master", "facebook_scraper/facebook_scraper.py"),
    ("moda20/facebook-scraper", "master", "facebook_scraper/facebook_scraper.py"),
    ("FaustRen/facebook-graphql-scraper", "main", "README.md"),
    ("pb2106/facebook-scraper", "master", "README.md"),
    ("mohdtalal3/facebook_post_comment_scraper", "main", "README.md"),
]
MAX_BYTES = 2_000_000


def fetch(url: str) -> tuple[dict, str]:
    started = time.monotonic()
    request = urllib.request.Request(
        url, headers={"User-Agent": "LatestEventSchool-research/1.0"}
    )
    metadata = {"requested_url": url}
    try:
        with urllib.request.urlopen(request, timeout=18) as response:
            body = response.read(MAX_BYTES + 1)
            metadata.update(
                status=response.status,
                final_url=response.url,
                content_type=response.headers.get("Content-Type", ""),
                truncated=len(body) > MAX_BYTES,
            )
    except urllib.error.HTTPError as error:
        body = error.read(MAX_BYTES)
        metadata.update(status=error.code, final_url=error.url)
    except (urllib.error.URLError, TimeoutError, OSError) as error:
        metadata.update(status=None, error_type=type(error).__name__, error=str(error))
        body = b""
    metadata["seconds"] = round(time.monotonic() - started, 3)
    metadata["bytes_read"] = len(body)
    return metadata, body[:MAX_BYTES].decode("utf-8", errors="replace")


def parse_json(body: str):
    try:
        return json.loads(body)
    except (ValueError, TypeError):
        return None


def repository_probe(spec: tuple[str, str, str]) -> dict:
    name, branch, source_path = spec
    meta_response, body = fetch(f"https://api.github.com/repos/{name}")
    repo = parse_json(body) or {}
    branch = repo.get("default_branch") or branch
    source_response, source = fetch(
        f"https://raw.githubusercontent.com/{name}/{branch}/{source_path}"
    )
    result = {
        "repository": name,
        "metadata_request": meta_response,
        "metadata": {
            key: repo.get(key)
            for key in (
                "html_url", "archived", "disabled", "created_at", "pushed_at",
                "updated_at", "default_branch", "stargazers_count", "open_issues_count"
            )
        },
        "license": (repo.get("license") or {}).get("spdx_id"),
        "source_request": source_response,
    }
    if source_response.get("status") == 200:
        result["source_static_signals"] = {
            "selenium": "selenium" in source.lower(),
            "cookie_reference": "cookie" in source.lower(),
            "login_reference": bool(re.search(r"login|log_in|password", source, re.I)),
            "mobile_basic_reference": "mbasic.facebook" in source.lower(),
            "deprecated_selenium_locator_reference": "find_element_by_" in source,
            "graphql_reference": "graphql" in source.lower(),
        }
        if source_path.endswith(".py"):
            try:
                with warnings.catch_warnings():
                    warnings.simplefilter("ignore", SyntaxWarning)
                    ast.parse(source)
                result["python3_syntax"] = "passes static parse only; not imported or executed"
            except SyntaxError as error:
                result["python3_syntax"] = {
                    "result": "fails static parse",
                    "line": error.lineno,
                    "reason": error.msg,
                }
    return result


def actor_probe() -> dict:
    base = "https://api.apify.com/v2/acts/apify~facebook-posts-scraper"
    metadata_response, body = fetch(base)
    payload = parse_json(body) or {}
    actor = payload.get("data") or {}
    build_response, build_body = fetch(base + "/builds/default")
    build_payload = parse_json(build_body) or {}
    build = build_payload.get("data") or {}
    actor_definition = build.get("actorDefinition") or {}
    build_input = build.get("inputSchema") or actor_definition.get("input")
    if isinstance(build_input, str):
        build_input = parse_json(build_input)
    schema = build_input if isinstance(build_input, dict) else {}
    properties = schema.get("properties") or {}
    return {
        "actor": "apify/facebook-posts-scraper",
        "metadata_request": metadata_response,
        "metadata": {
            key: actor.get(key)
            for key in ("id", "name", "username", "modifiedAt", "pricingInfos", "stats", "taggedBuilds")
        },
        "schema_request": build_response,
        "build_request": build_response,
        "build_metadata": {
            "id": build.get("id"),
            "buildNumber": build.get("buildNumber"),
            "status": build.get("status"),
            "keys": sorted(build),
            "actorDefinitionKeys": sorted(actor_definition),
        },
        "schema_keys": sorted(properties),
        "onlyNewPosts_in_retrieved_schema": "onlyNewPosts" in properties if properties else None,
        "input_properties": properties,
        "run_started": False,
    }


def page_probe(url: str) -> dict:
    parsed = urllib.parse.urlparse(url)
    if parsed.scheme != "https" or parsed.hostname not in {
        "facebook.com", "www.facebook.com", "web.facebook.com"
    }:
        raise ValueError("Expected a public HTTPS Facebook Page URL")
    response, body = fetch(url)
    title = re.search(r"<title[^>]*>(.*?)</title>", body, re.I | re.S)
    return {
        "request": response,
        "title": re.sub(r"\s+", " ", title.group(1)).strip()[:180] if title else None,
        "signals_only_not_a_post_count": {
            "login_text": bool(re.search(r"log in|login|đăng nhập", body, re.I)),
            "checkpoint_text": "checkpoint" in body.lower(),
            "post_url_pattern": bool(re.search(r"/posts/|story_fbid=|permalink\.php", body)),
            "pfbid_reference": "pfbid" in body,
            "comet_feed_story_reference": "CometFeedStory" in body,
            "post_id_reference": '"post_id"' in body,
        },
        "usable_posts_extracted": False,
        "cookies_credentials_proxies_or_bypass_used": False,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path(__file__).with_name("public_probe_results.json"))
    parser.add_argument("--page-url", action="append", default=[])
    args = parser.parse_args()
    with ThreadPoolExecutor(max_workers=4) as executor:
        repositories = list(executor.map(repository_probe, REPOSITORIES))
    report = {
        "checked_at_utc": datetime.now(timezone.utc).isoformat(),
        "scope": "Public GET requests and static parsing only; no dependency installs, remote code execution or Actor runs",
        "repositories": repositories,
        "apify": actor_probe(),
    }
    if args.page_url:
        with ThreadPoolExecutor(max_workers=2) as executor:
            report["facebook_pages"] = list(executor.map(page_probe, args.page_url))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({
        "report": str(args.output.resolve()),
        "repository_metadata_statuses": {
            item["repository"]: item["metadata_request"].get("status") for item in repositories
        },
        "apify_metadata_status": report["apify"]["metadata_request"].get("status"),
        "apify_schema_status": report["apify"]["schema_request"].get("status"),
        "actor_run_started": False,
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
