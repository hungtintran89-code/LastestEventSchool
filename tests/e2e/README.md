# tests/e2e

kiểm thử E2E trình duyệt Chromium thật (image Playwright chính thức ghim digest tại `ops/toolchains.json`) nối `frontend/dist` tĩnh qua reverse proxy tới `backend/target/latesteventschool-backend.jar` và PostgreSQL 17 tạm trên Docker network `--internal` (không mở port host, không gọi Facebook hay Telegram thật).

- lệnh chạy: `python -B tests/e2e/m06_e2e.py`
- kịch bản: [m06-e2e.mjs](m06-e2e.mjs) + [static-proxy.mjs](static-proxy.mjs)
- kiểm tra: feed mặc định Toàn trường + CNTT, lọc nhiều khoa + Chỉ Toàn trường + lưu `localStorage`, phân trang keyset không lặp, hiển thị `DAY`/`FIRST_SEEN`/`NO_CAPTION`, link `https://` (`noopener noreferrer`), Telegram chưa kích hoạt, gửi góp ý nâng cấp (chống XSS), trang ẩn `/admin` (không xuất hiện trên DOM công khai, đăng nhập session/CSRF, tạo khoa, duyệt góp ý, đăng xuất) và bố cục mobile `390x844` không tràn ngang.
- trạng thái/lệnh trong CI: xem [test-matrix.json](../test-matrix.json).
