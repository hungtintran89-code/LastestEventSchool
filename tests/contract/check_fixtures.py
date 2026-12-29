"""Validate the schema features used by v1 fixtures, without downloading packages."""

from datetime import datetime
import json
import re
from pathlib import Path
from urllib.parse import urlparse
import uuid

ROOT = Path(__file__).resolve().parents[2]


def validate(value, schema, schemas, path="$"):
    if "$ref" in schema:
        return validate(value, schemas[schema["$ref"].rsplit("/", 1)[1]], schemas, path)
    kind = "null" if value is None else "boolean" if isinstance(value, bool) else "object" if isinstance(value, dict) else "array" if isinstance(value, list) else "integer" if isinstance(value, int) else "string" if isinstance(value, str) else "unsupported"
    allowed = schema.get("type")
    if allowed and kind not in ([allowed] if isinstance(allowed, str) else allowed):
        raise ValueError(path + ": unexpected JSON type")
    if "enum" in schema and value not in schema["enum"]:
        raise ValueError(path + ": unknown enum")
    if kind == "object":
        properties = schema.get("properties", {})
        if set(schema.get("required", [])) - set(value):
            raise ValueError(path + ": required field missing")
        if schema.get("additionalProperties") is False and set(value) - set(properties):
            raise ValueError(path + ": undocumented field")
        for key, child in value.items():
            if key in properties:
                validate(child, properties[key], schemas, path + "." + key)
    if kind == "array":
        if len(value) > schema.get("maxItems", len(value)):
            raise ValueError(path + ": too many items")
        for i, child in enumerate(value):
            validate(child, schema["items"], schemas, path + f"[{i}]")
    if kind == "string":
        if len(value) < schema.get("minLength", 0):
            raise ValueError(path + ": string too short")
        if len(value) > schema.get("maxLength", len(value)):
            raise ValueError(path + ": string too long")
        if "pattern" in schema and not re.search(schema["pattern"], value):
            raise ValueError(path + ": string pattern mismatch")
        fmt = schema.get("format")
        if fmt == "uuid":
            uuid.UUID(value)
        elif fmt == "date-time":
            date = datetime.fromisoformat(value.replace("Z", "+00:00"))
            if date.tzinfo is None:
                raise ValueError(path + ": timezone required")
        elif fmt == "uri":
            url = urlparse(value)
            if url.scheme != "https" or not url.hostname or url.username:
                raise ValueError(path + ": expected public HTTPS reference")


def main():
    spec = json.loads((ROOT / "contracts/openapi/v1.json").read_text(encoding="utf-8"))
    schemas = spec["components"]["schemas"]
    for name, schema in (
        ("faculties.json", "Faculties"),
        ("feed-page.json", "FeedPage"),
        ("feedback-receipt.json", "FeedbackReceipt"),
        ("public-config.json", "PublicConfig"),
        ("problem.json", "Problem"),
        ("sources.json", None),
    ):
        value = json.loads((ROOT / "contracts/fixtures" / name).read_text(encoding="utf-8"))
        validate(value, schemas[schema] if schema else {"type": "array", "items": {"$ref": "#/components/schemas/Source"}}, schemas)
    # Exercise both the missing-field and raw-caption leak guards against the contract.
    fixture = json.loads((ROOT / "contracts/fixtures/feed-page.json").read_text(encoding="utf-8"))
    item = fixture["items"][0]
    for invalid in (
        {key: val for key, val in item.items() if key != "dateBasis"},
        {key: val for key, val in item.items() if key != "sourceKind"},
        dict(item, contentText="must not be public"),
    ):
        try:
            validate(invalid, schemas["Announcement"], schemas)
        except ValueError:
            pass
        else:
            raise ValueError("Contract failed to reject an invalid public payload")
    print(json.dumps({"checks_passed": True, "public_fixtures": 6, "negative_cases": 3,
                      "scope": "Used schema subset + synthetic public fixtures; Java tests separately validate DTO/source serialization"}))


if __name__ == "__main__":
    main()
