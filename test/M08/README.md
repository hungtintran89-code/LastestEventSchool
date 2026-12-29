# M08 — triển khai và phục hồi

phạm vi test: Compose, health, rollback, backup/restore.

- [kịch bản để bổ sung](TEST_CASES.md).
- vị trí test tự động chính: `tests/ops`.
- chưa có runner hoặc test tự động của milestone này. thêm test khi triển khai chức năng; không coi file kế hoạch là test đã chạy.

JUnit/Vitest ở module để IDE, Maven và CI nhận đúng; test tích hợp bổ sung có thể viết tại đây rồi đăng ký command trong [test matrix](../../tests/test-matrix.json).

