# M02 — kịch bản kiểm thử

kết quả thực tế được ghi nhận sau khi chạy thật `check_fixtures.py`, `ops/local/foundation.py java-check`, `ops/local/database_checks.py` và `tests/integration/foundation_smoke.py` ngày 28–29/12/2026; bằng chứng đầy đủ tại [M02-validation.json](../../progress/evidence/M02-validation.json).

| mã | kiểm tra | kết quả mong đợi | thực tế / bằng chứng |
| --- | --- | --- | --- |
| M02-C01 | migration `V1__notice_schema.sql` chạy trên PostgreSQL 17 sạch, idempotent lần 2 và rollback DDL khi migration lỗi | tạo đủ 9 bảng, migrate lần 2 = 0, failure migration rollback sạch | **PASS** — `DatabaseContractIT` (PostgreSQL 17.12 tmpfs, 16/16 pass) |
| M02-C02 | ràng buộc unique `(source_id, external_id)`, cho phép trùng `external_id` khác nguồn, FK source/checkpoint/run và unique outbox | chặn trùng trong cùng nguồn, cho phép khác nguồn, chặn checkpoint trỏ nhầm run nguồn khác và chặn outbox trùng | **PASS** — `DatabaseContractIT` (16/16 pass) |
| M02-C03 | contract quy định thứ tự `coalesce(published_at, first_seen_at) DESC, id DESC`, thiếu ngày `FIRST_SEEN`, excerpt <= 280 code point, không lộ `contentText` thô và `SourceAdapter` giữ bài dư (6/5) | fixtures hợp lệ, payload lỗi bị từ chối, DTO/SourcePage serialize và enforce đúng invariant | **PASS** — `check_fixtures.py` (3 fixtures + 2 negative cases), `PublicContractTest` (5/5), `SourceContractTest` (6/6) |
| M02-C04 | import không tự tạo outbox, policy tắt mặc định, bật bắt buộc có `activate_from`, transaction lỗi không để lại nửa dữ liệu | 0 bản ghi outbox/policy bật sau import; rollback atomic khi giao dịch lỗi | **PASS** — `DatabaseContractIT` (16/16 pass) |
| M02-C05 | không hồi quy M01 foundation health và FE proxy ↔ backend JAR | profile `prod,foundation` khởi chạy không cần DB, proxy health `UP`, `/actuator/env` trả 404 | **PASS** — `FoundationHealthTest` (3/3), `foundation_smoke.py` (`checks_passed: true`) |

## lệnh chạy

- lệnh điều phối M02: `python -B test/M02/run.py` (xem lệnh: `python -B test/M02/run.py --list`)
- bằng chứng kiểm chứng: [progress/evidence/M02-validation.json](../../progress/evidence/M02-validation.json)
