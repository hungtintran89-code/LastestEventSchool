# M02 — hợp đồng và schema

phạm vi test: DTO, phân trang, OpenAPI fixtures, `SourceAdapter`, Flyway migration, unique/FK và outbox trên PostgreSQL 17 tạm.

- [kịch bản và kết quả kiểm thử](TEST_CASES.md).
- vị trí test tự động chính: `tests/contract; crawler/src/test/java; backend/src/test/java`.
- có runner điều phối [run.py](run.py): dùng `python -B test/M02/run.py --list` để xem lệnh, chạy `python -B test/M02/run.py` để thực thi `check_fixtures.py` và `ops/local/database_checks.py` (PostgreSQL 17 digest-pinned, tmpfs, không host port).

JUnit ở module để IDE, Maven và CI nhận đúng; suite đã được đăng ký kích hoạt tại [test matrix](../../tests/test-matrix.json).
