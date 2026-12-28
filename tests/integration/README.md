# tests/integration

scenario ghép API, DB, sync và sender giả lập. test JPA/transaction nội bộ vẫn đặt ở backend/src/test, không copy cùng assertion sang hai nơi.

M01: `python -B tests/integration/foundation_smoke.py` dựng backend JAR và Vite trên network Docker internal, kiểm tra health/proxy và endpoint riêng tư, dọn container/network sau chạy. cần Maven/FE đã build trước. không publish port host, không gọi Facebook/Telegram. kết quả ở `tests/reports/foundation-smoke.json`; đây là HTTP integration, browser E2E thuộc M06.

nghiệp vụ thuộc M03/M05/M07. trạng thái/lệnh test xem [matrix](../test-matrix.json); không coi health test thay cho import/sync/outbox.
