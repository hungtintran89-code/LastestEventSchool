# tests/e2e

kiểm thử E2E trình duyệt Chromium thật (image Playwright chính thức ghim digest tại `ops/toolchains.json`) nối `frontend/dist` tĩnh qua reverse proxy tới `backend/target/latesteventschool-backend.jar` và PostgreSQL 17 tạm trên Docker network `--internal` (không mở port host, không gọi Facebook hay Telegram thật).

- lệnh chạy: `python -B tests/e2e/m06_e2e.py`
- kịch bản: [m06-e2e.mjs](m06-e2e.mjs) + [static-proxy.mjs](static-proxy.mjs)
- kiểm tra: feed mặc định Toàn trường + CNTT, lọc nhiều khoa + Chỉ Toàn trường + lưu `localStorage`, phân trang keyset không lặp, hiển thị `DAY`/`FIRST_SEEN`/`NO_CAPTION`, link `https://` (`noopener noreferrer`), Telegram chưa kích hoạt, gửi góp ý nâng cấp (chống XSS), trang ẩn `/admin` (không xuất hiện trên DOM công khai, đăng nhập session/CSRF, tạo khoa, duyệt góp ý, đăng xuất) và bố cục mobile `390x844` không tràn ngang.
- trạng thái/lệnh trong CI: xem [test-matrix.json](../test-matrix.json).

D-26 bổ sung phân loại qua UI, admin sửa/reset nhãn và lọc ĐRL bằng backend thật. có thể dùng `--backend-jar .cache/drl-build/backend/target/latesteventschool-backend.jar` khi nghiệm thu artifact staging để không thay JAR dev đang chạy; helper chỉ nhận đường dẫn nằm trong workspace.

## nghiệm thu local bằng tài khoản thật (opt-in)

[admin_browser_check.py](../../ops/local/admin_browser_check.py) hỏi password tại terminal qua `getpass`, chuyển STDIN/RAM cho Chromium, không lưu credential. `--run-source-check` chạy [kịch bản hai Page](local-admin-source-check.json) trên stack dev đang bật và giữ browser để kiểm tra tiếp, tối đa 30 phút/Ctrl+C. kết quả phải có run SUCCESS **vừa phát sinh**; warning nguồn vẫn giữ, PARTIAL không được nghiệm thu như SUCCESS.

[local-admin-followup.mjs](local-admin-followup.mjs) là phần kiểm thử nối sau CDP helper prefix của [m06-e2e.mjs](m06-e2e.mjs), không phải entrypoint CI độc lập. thực thi trong đúng container checker đang mở bằng Node/STDIN, chỉ nối tab local có sẵn; không đọc cookie/password hoặc khởi động Chrome khác. kiểm tra sửa phạm vi/khoa giữ nguyên cấu hình, tắt/bật phục hồi nguồn CNTT, preview Page thật/chống trùng, gửi và duyệt/lọc/xóa **duy nhất góp ý đánh dấu do lượt này tạo**, mobile admin và logout/401. phần `finally` cố khôi phục nguồn và dọn đúng góp ý thử khi có lỗi; phải xem cả kết quả cleanup nếu fail. không chạy cùng lúc với command khác của worker.

source/driver mới cần review và quét trước chạy. JSON/ảnh thực tế ghi trong `.cache/local-admin-browser` (bỏ Git); bằng chứng nghiệm thu đã làm nằm ở [M06-T06](../../progress/evidence/M06-T06-validation.json). không suy từ nghiệm thu local rằng có đầy đủ bài Facebook hoặc đã đủ điều kiện production.
