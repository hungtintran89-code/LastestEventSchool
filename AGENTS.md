# làm việc trong LatestEventSchool

- trả lời tiếng Việt khi người dùng dùng tiếng Việt; ưu tiên anh/em. giữ giọng ngắn gọn, có đánh giá độc lập.
- lúc tiếp tục từ conversation mới, đọc `progress/STATUS.md`, `progress/state.json`, milestone hiện tại và `docs/06_DECISIONS.md` trước. theo yêu cầu mới nhất của anh; không tự bắt đầu toàn bộ roadmap nếu chỉ được hỏi phân tích.
- tài liệu hiện hành ở `docs/`, bản tóm tắt ở `idea/`; `docs/archive/` là lịch sử. `code.html`/`screen.png` là đầu vào Stitch, không chạy script/CDN để xem cho nhanh.
- giữ ID milestone/task. cập nhật state, bản ghi task/session, evidence và render STATUS khi bàn giao. không ghi hoàn thành cho scaffold hoặc test chưa chạy.
- unit/component test ở module, test xuyên hệ thống/CI ở `tests/`; theo `tests/test-matrix.json`. thay contract phải kiểm tra consumers, migration chỉ thêm mới sau khi áp dụng.
- không thực thi repo cách ly hoặc tải/cài dependency chưa rà soát. collector cũ chạy theo quy trình hash/Defender/Docker của nó; thay code/config phải review/scan/test trước cập nhật manifest, không bỏ qua an toàn để làm test xanh.
- không ghi secret vào repo/log/fixture; không tự gửi Telegram thật, deploy, mở port, đăng ký dịch vụ trả phí hoặc merge PR ngoài phạm vi người dùng đã giao.
- kiểm tra kế hoạch bằng `python -B tests/ci/check_project.py`; kiểm tra liên kết bằng `python -B research/documentation/validate_docs.py`. các kiểm tra này không thay test ứng dụng.
