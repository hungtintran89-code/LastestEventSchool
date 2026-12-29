"""Generate inert synthetic Relay data; reduce the public CTSV response to linked rows."""

import json
from html import escape
from html.parser import HTMLParser
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
DEST = ROOT / "crawler/src/test/resources/fixtures"


def story(identifier, text=None, timestamp=1797924619):
    node = {"__typename": "Story", "post_id": identifier, "creation_time": timestamp}
    if text is not None:
        node["message"] = {"text": text}
    return node


class Rows(HTMLParser):
    """Keep only inert CTSV row links/date text, dropping scripts/forms and personal fields."""

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.depth = 0
        self.rows = []
        self.current = None
        self.link = False
        self.date = False

    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        if tag == "div":
            if self.current is not None:
                self.depth += 1
            elif "vb16xanh" in attrs.get("class", "").split():
                self.depth = 1
                self.current = {"title": "", "href": "", "date": ""}
            if self.current is not None and "vb14xanh" in attrs.get("class", "").split():
                self.date = True
        if tag == "a" and self.current is not None and "lkvb1" in attrs.get("class", "").split():
            self.link = True
            self.current["href"] = attrs.get("href", "")

    def handle_data(self, value):
        if self.current is not None:
            if self.link:
                self.current["title"] += value
            if self.date:
                self.current["date"] += value

    def handle_endtag(self, tag):
        if tag == "a":
            self.link = False
        if tag == "div" and self.current is not None:
            self.date = False
            self.depth -= 1
            if self.depth == 0:
                if self.current["href"].startswith("data/"):
                    self.rows.append(self.current)
                self.current = None


class FitRows(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.rows, self.current, self.depth, self.field = [], None, 0, None

    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        classes = attrs.get("class", "").split()
        if tag == "div":
            if self.current is not None:
                self.depth += 1
            elif "item-post" in classes:
                self.current = {"title": "", "href": "", "day": "", "month": "", "year": ""}
                self.depth = 1
        if self.current is not None:
            if tag == "a" and "article-title" in classes:
                self.field = "title"
                self.current["href"] = attrs.get("href", "")
            elif tag == "span":
                self.field = next((c for c in classes if c in {"day", "month", "year"}), None)

    def handle_data(self, value):
        if self.current is not None and self.field is not None:
            self.current[self.field] += value

    def handle_endtag(self, tag):
        if tag in {"a", "span"}:
            self.field = None
        if tag == "div" and self.current is not None:
            self.depth -= 1
            if self.depth == 0:
                self.rows.append(self.current)
                self.current = None


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    nodes = [story("100", 'Thông báo {lớp học}\nGiữ "dấu nháy", \\ và for (;;); trong nội dung.', 1700000000),
             story("101", "Lời dẫn của khoa"), story("102"), story("103", "Video sinh hoạt công dân"),
             story("104", "Nội dung còn thiếu"), story("105")]
    nodes[1]["attached_story"] = {"__typename": "Story", "post_id": "999", "creation_time": 1600000000,
                                 "message": {"text": "Nội dung của bài gốc được chia sẻ"}}
    nodes[2]["attachments"] = [{"media": {"__typename": "Photo"}}]
    nodes[3]["attachments"] = [{"media": {"__typename": "Video"}}]
    nodes[4]["message"]["is_truncated"] = True
    docs = [{"errors": [{"severity": "WARNING", "message": "Synthetic optional field warning"}],
             "data": {"node": {"timeline_list_feed_units": {"edges": [{"node": n} for n in nodes]}}}},
            {"path": ["node", "timeline_list_feed_units", "edges", 5, "node", "comet_sections"],
             "data": {"content": {"story": {"message": {"text": "Nội dung đến muộn\nVẫn được giữ đầy đủ"}}}}},
            {"path": ["node", "timeline_list_feed_units", "edges", 6], "data": {"node": story("100", "Ngắn", 1700000000)}},
            {"path": ["node", "timeline_list_feed_units"], "data": {"page_info": {"end_cursor": "synthetic-next", "has_next_page": True}}}]
    (DEST / "facebook-port.ndjson").write_text("for (;;);" + "\n".join(json.dumps(d, ensure_ascii=False) for d in docs) + "\n", encoding="utf-8")
    raw = ROOT / "research/m04/private_ctsv.html"
    if raw.exists():
        reader = Rows()
        reader.feed(raw.read_text(encoding="utf-8"))
        if len(reader.rows) < 10:
            raise ValueError("CTSV response shape changed; cannot generate a positive fixture")
        rows = ['<div class="vb16xanh"><a class="lkvb1" href="' + escape(r["href"], quote=True) + '">' +
                escape(r["title"].strip()) + '</a><div class="vb14xanh">' + escape(r["date"].strip()) + '</div></div>' for r in reader.rows]
        rows.append('<a class="lkvb1" href="chucnang/tintruoctbc.php">Các tin trước</a>')
        (DEST / "ctsv-public-rows.html").write_text('<!doctype html><html><meta charset="utf-8"><title>CTSV public fixture</title><body>\n' +
                                                  "\n".join(rows) + "\n</body></html>\n", encoding="utf-8")
    raw = ROOT / "research/m04/private_fit.html"
    if raw.exists():
        reader = FitRows()
        reader.feed(raw.read_text(encoding="utf-8"))
        if len(reader.rows) < 10:
            raise ValueError("FIT response shape changed")
        rows = ['<div class="item-post"><div class="article-title-wrapper"><h5><a class="article-title" href="' + escape(r["href"], quote=True) + '">' +
                escape(r["title"].strip()) + '</a></h5><div class="article-date">' +
                ''.join('<span class="' + k + '">' + escape(r[k].strip()) + '</span>' for k in ("day", "month", "year")) + '</div></div></div>' for r in reader.rows]
        (DEST / "fit-public-rows.html").write_text('<!doctype html><meta charset="utf-8"><div class="thim-list-posts">' + '\n'.join(rows) +
                                                 '</div><a href="https://fit.sgu.edu.vn/site/category/thong-bao/">Thông báo</a>\n', encoding="utf-8")
    raw = ROOT / "research/m04/private_fit_detail.html"
    if raw.exists():
        match = re.search(r'<div class="entry-content">(.*?)</div>', raw.read_text(encoding="utf-8"), re.S)
        if not match or re.search(r'<(?:script|form|iframe|embed)\b', match.group(1), re.I):
            raise ValueError("FIT fixture requires another manual review")
        (DEST / "fit-public-detail.html").write_text('<!doctype html><meta charset="utf-8"><article><div class="entry-content">' +
                                                   match.group(1).strip() + '</div></article>\n', encoding="utf-8")
    print("Fixture generation completed; no scripts or source code executed")


if __name__ == "__main__":
    main()
