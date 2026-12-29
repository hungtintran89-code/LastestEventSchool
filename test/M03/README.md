# M03 — import và API đọc

phạm vi test: Flyway V2, CLI import (dry-run, idempotent upsert, giữ revision, chống hạ cấp caption, 0 outbox), kiến trúc 3 lớp, REST API `/api/v1/announcements` (keyset cursor HMAC), `/api/v1/sources`, `/api/v1/public-config`, và pentest bảo mật không nhân nhượng.

## lệnh chạy

- **Bộ kiểm chứng chức năng & tích hợp M03:**
  ```powershell
  python -B test/M03/run.py
  ```
  Runner ủy quyền tuần tự tới:
  1. `tests/contract/check_fixtures.py` (4 public fixtures + 3 negative cases)
  2. `ops/local/database_checks.py` (53 JUnit tests gồm `DatabaseContractIT`, `ArchiveImportIT`, `ReadApiIT`, `CursorCodecTest`, `ExcerptBuilderTest`, `LayerArchitectureTest`, `PublicContractTest`, `FoundationHealthTest`, `SourceContractTest` trên PostgreSQL 17.12 tạm)
  3. `tests/integration/read_api_smoke.py` (end-to-end trên `backend/target/latesteventschool-backend.jar`: CLI dry-run, import 48 bài thật, re-import idempotent, gọi REST API và ngắt PostgreSQL thật để xác minh HTTP 503 an toàn)
- **Bộ pentest bảo mật không nhân nhượng M03 (static + live attack trên JAR & PostgreSQL 17):**
  ```powershell
  python -B test/M03/pentest_m03.py
  ```

xem chi tiết kịch bản và kết quả thực tế tại [TEST_CASES.md](TEST_CASES.md) và bằng chứng tổng hợp tại [M03-validation.json](../../progress/evidence/M03-validation.json).
