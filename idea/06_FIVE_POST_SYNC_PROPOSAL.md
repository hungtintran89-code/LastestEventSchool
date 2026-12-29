# 06 — lựa chọn đồng bộ đã thống nhất

giữ tên file để các liên kết trước đây còn dùng được. đề xuất cũ “3 lần/ngày, lấy A/B/C” đã được thay bằng:

**mỗi giờ → nhóm 5 bài → so ID toàn kho → lưu mới/cập nhật → đọc tiếp nếu cả nhóm đều mới → bảng tin mới → cũ.**

5 là kích thước nhóm kiểm tra; không phải trần DB, tổng số bài trên web hay lý do bỏ bài nguồn trả dư. kho giữ lịch sử; web có phân trang.

quy tắc cụ thể, ví dụ và xử lý lỗi được duy trì tại [workflow chung](../docs/02_WORKFLOW.md). khoảng cách giữa luồng này với collector 0.2.2 nằm trong [checklist](../docs/05_IMPLEMENTATION_CHECKLIST.md), mục `I-01`.

bản đề xuất trước thay đổi vẫn được giữ ở [lịch sử](../docs/archive/IDEA_06_FIVE_POST_SYNC_PROPOSAL.md).

triển khai M05: admin xác minh/bật nguồn → khóa nguồn → nhập lại batch tạm nếu có → dựng/tiếp tục K0 → đọc và lưu mọi bài nhận được → gặp vùng cũ thì dừng, chưa tới thì đọc tiếp trong ngân sách → lưu checkpoint nếu lỗi → API đọc kho theo ngày giảm dần. Redis chỉ tăng tốc, hỏng vẫn dùng DB. [thiết kế](../docs/11_M05_IMPLEMENTATION.md), [cách chạy](../docs/12_M05_RUNBOOK.md); trạng thái thực tế theo [STATUS](../progress/STATUS.md).
