# M03 — kịch bản kiểm thử và pentest

ghi nhận kết quả chạy thực tế trên PostgreSQL 17.12 tạm và artifact `backend/target/latesteventschool-backend.jar` (ngày 28–29/12/2026); không đánh dấu pass từ mô tả.

## 1. Kịch bản chức năng & tích hợp (`M03-C01` – `M03-C07`)

follow-up D-22/M03-T06 bổ sung `FacultyReadApiIT` (catalog, nguồn chung + khoa, phân trang không trùng, cursor gắn khoa/nguồn, input/unknown faculty và read-only routes), contract fixture `faculties.json` và cursor round-trip tương thích. kết quả mới ghi riêng ở [task M03-T06](../../progress/tasks/M03-T06.md); các số test và kết quả dưới đây là lịch sử trước follow-up, không tự đổi thành kết quả hiện hành.

**Lệnh chạy:** `python -B test/M03/run.py`  
**Bằng chứng:** [M03-validation.json](../../progress/evidence/M03-validation.json), [m02-database.json](../../tests/reports/m02-database.json), [m03-read-api-smoke.json](../../tests/reports/m03-read-api-smoke.json)

| mã | kiểm tra | kết quả mong đợi | thực tế / bằng chứng |
| --- | --- | --- | --- |
| M03-C01 | import dry-run và import lại không tạo trùng, 0 outbox | `dry-run=true` ghi 0 dòng; import 48 bài thật từ `experiments/facebook_archive.json` lần 1 tạo 2 nguồn (`enabled=false`) + 48 bài, lần 2 `postsInserted=0, postsUnchanged=48, outboxRowsCreated=0` | **PASS** — `ArchiveImportIT` + `read_api_smoke.py` (CLI JAR thật) |
| M03-C02 | bài sửa được giữ phiên bản và không hạ cấp caption tốt | sửa caption lưu snapshot cũ vào `announcement_revisions` tăng dần `revision_no`, giữ cố định `first_seen_at`; quan sát rỗng sau đó không ghi đè caption `PRESENT` | **PASS** — `ArchiveImportIT` (`editedContentPreservesRevisionHistoryAndKeepsFirstSeenAt`, `emptyCaptionObservationDoesNotOverwriteExistingReadableCaption`) |
| M03-C03 | trộn nguồn và phân trang keyset đúng thứ tự mới → cũ | xếp `displayTime DESC, id DESC`, thiếu `published_at` dùng `first_seen_at` (`FIRST_SEEN`), `last_seen_at` không đẩy bài cũ, ẩn `hidden_at`, duyệt đủ 48 bài không trùng/mất dù bài mới đến sau `snapshotAt` | **PASS** — `ReadApiIT` + `read_api_smoke.py` (4 trang × limit 15 = 48 bài) |
| M03-C04 | lọc `sourceId` và khóa phạm vi cursor | chỉ trả bài của nguồn chỉ định; dùng cursor nguồn A cho nguồn B hoặc feed tổng trả HTTP 400 `INVALID_CURSOR` | **PASS** — `CursorCodecTest`, `ReadApiIT`, `read_api_smoke.py` |
| M03-C05 | `/api/v1/sources` và `/api/v1/public-config` an toàn | chỉ trả trạng thái an toàn (`DISABLED`/`NEVER_FETCHED`/`OK`/`WARNING`/`ERROR`), `stale`, mã warning hợp regex `[A-Z0-9_]{1,64}`; Telegram tắt mặc định (`telegramEnabled=false, telegramChannelUrl=null`) | **PASS** — `ReadApiIT`, `read_api_smoke.py` |
| M03-C06 | lỗi đầu vào, method ghi và mất DB trả RFC 9457 Problem JSON | tham số sai trả 400, method ghi trả 405, đường dẫn lạ trả 404, ngắt PostgreSQL thật trả 503 `STORAGE_UNAVAILABLE` không lộ SQL/JDBC/stacktrace | **PASS** — `ReadApiIT`, `LayerArchitectureTest`, `read_api_smoke.py` (`db-down`) |
| M03-C07 | contract OpenAPI v1, fixtures và kiến trúc 3 lớp | `check_fixtures.py` pass 4 fixtures + 3 negative cases (gồm `sourceKind`, `problem.json`); `controller` không import `repository`/`entity` | **PASS** — `check_fixtures.py`, `PublicContractTest`, `LayerArchitectureTest` |

## 2. Bộ pentest bảo mật không nhân nhượng cho M03 (`M03-SEC-01` – `M03-SEC-12`)

**Lệnh chạy thực tế:** `python -B test/M03/pentest_m03.py`  
**Tệp kiểm thử tự động:** [pentest_m03.py](pentest_m03.py) + [pentest-probe.mjs](pentest-probe.mjs)  
**Kết quả chạy thực tế (28–29/12/2026):** `Ran 12 tests in 231.557s` → **12/12 PASS (0 FAIL, 0 ERROR)** trên artifact `backend.jar` + PostgreSQL 17.12 sống trong mạng Docker `--internal`.

| mã | mức độ | bề mặt | kịch bản pentest | kết quả thực tế |
| --- | :---: | --- | --- | :---: |
| M03-SEC-01 | **CRITICAL** | DB Migrations | Xác minh `V1__notice_schema.sql` bất biến không bị sửa và `V2__read_api_hardening.sql` hiện diện đủ `hidden_at`, partial index, URL `@` check trên 3 bảng và timestamp check trên `sources` | **PASS** |
| M03-SEC-02 | **CRITICAL** | Live HTTP SQLi | Bắn 12 payload SQLi/smuggling (`1 OR 1=1`, `;DROP TABLE`, `UNION SELECT`, `01`, `+10`, integer overflow, `' OR '1'='1`, `1-2-3-4-5`, `%00`) vào `limit`, `sourceId`, `cursor`; kiểm tra 400 Problem JSON, 0 leak và toàn vẹn 51 dòng DB | **PASS** |
| M03-SEC-03 | **CRITICAL** | Cursor Security | Bắn 9 đòn tấn công cursor: bit-flip payload, bit-flip HMAC, forged `snapshotAt=2099`, unsigned payload, JSON lồng 60 tầng, replay chéo nguồn, replay scoped→global, oversized 2049 & 8192 bytes | **PASS** |
| M03-SEC-04 | **CRITICAL** | Data Isolation | Ẩn 1 bài sentinel bằng `hidden_at = now()`, gọi feed `limit=100`: xác minh bài ẩn hoàn toàn biến mất (50/51 visible) và 0 lộ `contentText`, `contentHash`, `mediaReferences`, `externalId`, `lastSeenAt`, `hiddenAt`, `resumeCursor`, `errorCode` | **PASS** |
| M03-SEC-05 | **HIGH** | XSS / Sanitization | Import bài chứa `<script>alert(1)</script><img src=x onerror=alert(2)>` và byte điều khiển `\x07`: xác minh `label`/`excerpt` công khai đã loại bỏ toàn bộ tag và control char *(lưu ý: ở M06 FE vẫn bắt buộc giữ React text escaping + CSP, cấm `dangerouslySetInnerHTML`)* | **PASS** |
| M03-SEC-06 | **CRITICAL** | CLI Importer Abuse | Tấn công trực tiếp CLI `backend.jar`: path traversal (`/data/../app/backend.jar`), `javascript:alert(1)`, `https://attacker:pass@facebook.com/...`, `http://...`, `schema_version: 999`; xác minh mọi case thất bại và 0 dòng `EvilPage` lọt vào DB | **PASS** |
| M03-SEC-07 | **HIGH** | Ingestion Integrity | Tấn công hạ cấp caption bằng quan sát rỗng sau khi đã có caption `PRESENT`: xác minh `captionsPreserved=1`, caption gốc nguyên vẹn, `notification_outbox=0` và `notification_policies(enabled)=0` | **PASS** |
| M03-SEC-08 | **HIGH** | HTTP Methods | Bắn `POST`/`PUT`/`DELETE`/`PATCH` (kèm body JSON sửa `enabled`/`hiddenAt`) và raw `node:http` `TRACE` tới cả 3 endpoint `/api/v1/*`: xác minh tất cả trả 405 | **PASS** |
| M03-SEC-09 | **HIGH** | Actuator & Error Surface | Bắn 10 đường dẫn nhạy cảm (`/actuator`, `env`, `beans`, `heapdump`, `mappings`, `configprops`, `loggers`, `shutdown`, `/api/v1/nonexistent`, traversal `..%2f`) với `Accept: text/html,application/json`: xác minh 400/404, 0 Whitelabel HTML, 0 `_links`, 0 stacktrace | **PASS** |
| M03-SEC-10 | **HIGH** | Security Headers | Audit 5 header (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, `Cache-Control: no-store`) trên cả 200 (feed/sources/config/health), 400, 404, 405 | **PASS** |
| M03-SEC-11 | **HIGH** | DB Outage Disclosure | Dừng thật container PostgreSQL 17 (`docker stop`), bắn `/api/v1/announcements` và `/api/v1/sources`: xác minh HTTP 503 `application/problem+json`, `STORAGE_UNAVAILABLE`, đủ security headers, 0 lộ `jdbc:`, `postgresql`, `Hikari`, user/pass/host | **PASS** |
| M03-SEC-12 | **MEDIUM-HIGH** | Static Architecture | Quét tĩnh mã Java xác minh tách 3 lớp, không nối chuỗi SQL động (`createNativeQuery(... +)`, `"SELECT ..." +`), và cấu hình mặc định an toàn (`TELEGRAM=false`, `IMPORT_ENABLED=false`, `DRY_RUN=true`, không hardcode HMAC secret) | **PASS** |
