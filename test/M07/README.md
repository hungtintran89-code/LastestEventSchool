# M07 — Telegram

phạm vi test: outbox, retry, chống spam và che token.

- [kịch bản để bổ sung](TEST_CASES.md).
- vị trí test tự động chính: `backend/src/test/java; tests/integration`.
- chưa có runner hoặc test tự động của milestone này. thêm test khi triển khai chức năng; không coi file kế hoạch là test đã chạy.

JUnit/Vitest ở module để IDE, Maven và CI nhận đúng; test tích hợp bổ sung có thể viết tại đây rồi đăng ký command trong [test matrix](../../tests/test-matrix.json).

