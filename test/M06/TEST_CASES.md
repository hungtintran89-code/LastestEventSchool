# M06 — kịch bản kiểm thử và kết quả

kết quả ghi nhận từ các lần chạy thực tế trên nhánh `feat/m06-frontend-and-feedback` (bằng chứng chi tiết ở [M06-validation.json](../../progress/evidence/M06-validation.json)).

| mã | kiểm tra | kết quả mong đợi | thực tế / bằng chứng |
| --- | --- | --- | --- |
| M06-C01 | loading/empty/error/stale, `DAY`/`FIRST_SEEN`/`NO_CAPTION` và Telegram chưa kích hoạt | hiển thị rõ, không bịa `00:00`, giữ tin cũ khi nguồn lỗi/stale, Telegram bị vô hiệu hóa | **PASS** — `frontend/tests/unit/format.test.ts` (11/11), `frontend/tests/component/App.test.tsx` (5/5), `tests/e2e/m06_e2e.py` (`tests/reports/m06-e2e.json`) |
| M06-C02 | chọn nhiều khoa, Chỉ Toàn trường, lưu `localStorage` và phân trang keyset không lặp | mặc định Toàn trường + CNTT, lọc nhiều khoa `facultyIds` và `commonOnly=true`, reload giữ lựa chọn, trang 2 nối đúng 23/23 tin duy nhất | **PASS** — `FacultyReadApiIT` (JUnit trên PG17), `App.test.tsx`, `tests/e2e/m06_e2e.py` |
| M06-C03 | mobile `390x844`, bàn phím (`Escape`, focus-visible) và liên kết ngoài an toàn | không tràn ngang (`scrollWidth <= innerWidth`), đóng modal/picker bằng `Escape`, mọi link `https://` có `noopener noreferrer` | **PASS** — `format.test.ts`, `tests/e2e/m06_e2e.py` (`mobile_horizontal_overflow: false`) |
| M06-C04 | góp ý nâng cấp (`POST /api/v1/feedback`) + chống spam/XSS và `/admin` ẩn | gửi 201 lưu PG17, rate-limit 429 + `Retry-After: 900`, DOM công khai 0 nhắc `/admin`, `/admin` login+CSRF đọc góp ý dạng văn bản thuần (0 thực thi `<script>`) và logout | **PASS** — `FeedbackApiIT` (JUnit), `App.test.tsx`, `tests/e2e/m06_e2e.py` (`public_admin_mentions: 0`, `feedback_xss_safe_and_admin_read: true`) |

## lệnh chạy lại

- toàn bộ M06: `python -B test/M06/run.py`
- chỉ Chromium E2E: `python -B tests/e2e/m06_e2e.py`
- chỉ FE unit/component/lint/build: `python -B ops/local/foundation.py frontend-check`
- chỉ BE/DB/Redis: `python -B ops/local/database_checks.py`
