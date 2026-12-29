# D-26 — test bộ lọc ĐRL

- backend unit: `DrlClassifierTest` — khẳng định, phủ định, điều kiện, câu hỏi/dự kiến, thông báo chấm điểm, kỹ năng, thiếu caption và bối cảnh trái ngược.
- PostgreSQL/HTTP: `DrlApiIT` — nhóm 25 bài không ĐRL đứng trước 5 bài ĐRL vẫn phân trang đúng, khóa cursor theo cờ/khoa, backfill idempotent, admin override/hash/version, sửa nội dung ngừng dùng nhãn ngay, 2 worker SKIP LOCKED, login/CSRF/audit.
- concurrency JPA: nạp entity mang nhãn cũ → admin cập nhật nhãn → importer flush lastSeen; nhãn admin mới phải còn nguyên. ba cột JPA chỉ đọc, có regression bằng PostgreSQL thật.
- FE: `DrlReviewPanel.test.tsx` — caption là text bất hoạt, bắt buộc lý do và gửi đúng hash/version; `DrlFilter.test.tsx` kiểm tra cờ đi theo trang tiếp/khoa và reset cursor khi đổi lọc.
- Chromium: phần D-26 trong `tests/e2e/m06-e2e.mjs` — phân loại qua UI, lọc thật bằng API, sửa tay loại khỏi feed rồi trả tự động, bật/tắt nút lọc và mobile chung.
- corpus thật: đọc snapshot các bài local, lưu kết quả và đối chiếu câu bằng chứng riêng; không dùng test tổng hợp để tuyên bố đạt tỷ lệ chính xác ngoài thực tế.

lệnh: `python -B ops/local/database_checks.py`, `python -B ops/local/foundation.py frontend-check`, `python -B tests/e2e/m06_e2e.py`. build/deploy khi đang mở web phải dùng artifact staging và quét trước thay JAR. [trạng thái/bằng chứng](../../progress/tasks/M06-T07.md).
