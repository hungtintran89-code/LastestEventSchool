# 04 — hướng lấy tin Facebook

**đã thống nhất:** mỗi giờ kiểm tra một nhóm 5 bài/Page, so ID với toàn kho. bài mới thì thêm, bài sửa thì cập nhật; cả nhóm đều mới thì đọc tiếp phía sau. giữ mọi bài hợp lệ nhận được, kể cả bài dư theo batch; không giới hạn tổng kho/DB ở 5 bài.

không dùng ba file A/B/C bỏ phiếu làm mặc định. dữ liệu giống nhau qua nhiều lượt chưa chứng minh Facebook trả đầy đủ.

**quyết định mới D-22 thay D-21:** admin (anh) thêm khoa, gắn Page Facebook và quản lý bật/tắt nguồn; sinh viên chỉ chọn khoa đã có để theo dõi. không mở chức năng sinh viên tự thêm Page. em đề xuất lấy thử nguồn mới trước khi bật; nhiều người chọn cùng khoa dùng chung kho bài/lịch lấy, không tạo collector riêng cho từng người. website chung vẫn do admin cấu hình. chi tiết và phần còn mở về FIT/lưu lựa chọn tại [sản phẩm](../docs/01_PRODUCT.md). chức năng quản lý admin và chọn khoa chưa được code trong M04; cần xác thực/phân quyền admin ở backend trước khi public chức năng ghi.

**đặc tả duy nhất cho luồng này:** [workflow chung](../docs/02_WORKFLOW.md). đọc [sổ quyết định](../docs/06_DECISIONS.md) để biết ý tưởng cũ nào đã bị thay.

collector Python 0.2.2 giữ nguyên làm baseline. M04 đã port adapter/parser sang Java và giữ cả batch dư; chưa có sync DB, đọc bù K0 và lịch mỗi giờ M05. `I-01` trong [checklist](../docs/05_IMPLEMENTATION_CHECKLIST.md) chỉ hoàn thành toàn bộ khi sync engine được kiểm chứng; không hiểu workflow mục tiêu là tính năng đã code.

giữ link bài ảnh/video, chưa OCR; API có thể thay đổi hoặc trả thiếu. chưa có căn cứ cam kết không mất bài/99%. cần đối chiếu nguồn thật nhiều ngày. cách chạy và biện pháp an toàn hiện có nằm ở [hướng dẫn công cụ](../tools/facebook_collector/README.md).
