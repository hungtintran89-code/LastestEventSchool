"""Read-only offline baseline comparison. Run inside the reviewed network-disabled image."""

import hashlib
import json
from pathlib import Path
import sys

ROOT = Path("/work")
base = ROOT / "tools/facebook_collector"
manifest = json.loads((base / "security_manifest.json").read_text())
for name, digest in manifest["files"].items():
    if hashlib.sha256((base / name).read_bytes()).hexdigest() != digest:
        raise ValueError("Legacy runtime changed: " + name)
sys.path.insert(0, str(ROOT / "tools"))
from facebook_collector.collector import decode_documents, normalize_story, timeline_records

raw = (ROOT / "crawler/src/test/resources/fixtures/facebook-port.ndjson").read_text(encoding="utf-8")
nodes, info = timeline_records(decode_documents(raw))
rows = [normalize_story(node, "Fixture.Page", "456") for node in nodes]
print(json.dumps({"pageInfo": info, "posts": [
    {"externalId": p["metadata"]["post_id"], "originalUrl": p["link"], "content": p["context"],
     "timestamp": p["metadata"]["timestamp"], "explicitlyTruncated": p["metadata"]["explicitly_truncated"],
     "mediaTypes": p["metadata"]["media_types"]} for p in rows]}, ensure_ascii=False, indent=2))
