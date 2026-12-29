# M07 — Telegram và outbox bền

phạm vi test: không spam lịch sử/bootstrap/bài thiếu ngày, idempotency unique outbox, claim song song `FOR UPDATE SKIP LOCKED`, xử lý `200`/`429`/`5xx`/`4xx`/timeout → `UNCERTAIN`/expired lease → `UNCERTAIN`, che tuyệt đối bot token, API quản trị session+CSRF và CTA công khai trên frontend.

- runner chuẩn (dùng HTTP mock cục bộ, không gửi tin Telegram thật): `python -B test/M07/run.py` (ủy quyền qua [runner.py](../runner.py)).
- kịch bản & kết quả: [TEST_CASES.md](TEST_CASES.md).
- vị trí test tự động chính: `backend/src/test/java/vn/sgunotice/TelegramBotClientTest.java`, `TelegramOutboxIT.java` và `frontend/tests/component/TelegramAdminPanel.test.tsx`.
- suite CI đã kích hoạt tại [test-matrix.json](../../tests/test-matrix.json) (`telegram-outbox`).
