# 04 — hướng lấy tin Facebook

**đã thống nhất:** mỗi giờ kiểm tra một nhóm 5 bài/Page, so ID với toàn kho. bài mới thì thêm, bài sửa thì cập nhật; cả nhóm đều mới thì đọc tiếp phía sau. giữ mọi bài hợp lệ nhận được, kể cả bài dư theo batch; không giới hạn tổng kho/DB ở 5 bài.

không dùng ba file A/B/C bỏ phiếu làm mặc định. dữ liệu giống nhau qua nhiều lượt chưa chứng minh Facebook trả đầy đủ.

**đặc tả duy nhất cho luồng này:** [workflow chung](../docs/02_WORKFLOW.md). đọc [sổ quyết định](../docs/06_DECISIONS.md) để biết ý tưởng cũ nào đã bị thay.

collector 0.2.2 mới là bản thử nghiệm, còn giới hạn 5 bài lưu mỗi lượt và chưa tự đọc bù/chạy lịch mỗi giờ. cần sửa `I-01` trong [checklist](../docs/05_IMPLEMENTATION_CHECKLIST.md); không hiểu workflow mục tiêu là tính năng đã code.

giữ link bài ảnh/video, chưa OCR; API có thể thay đổi hoặc trả thiếu. chưa có căn cứ cam kết không mất bài/99%. cần đối chiếu nguồn thật nhiều ngày. cách chạy và biện pháp an toàn hiện có nằm ở [hướng dẫn công cụ](../tools/facebook_collector/README.md).
