# 02 — ý tưởng thiết kế

bản đọc nhanh; quy tắc hiện hành xem [sản phẩm](../docs/01_PRODUCT.md), luồng dữ liệu xem [workflow](../docs/02_WORKFLOW.md).

đã soạn [prompt Stitch](07_STITCH_UI_PROMPT.md) để thử hướng giao diện. màu sắc/tên hiển thị trong prompt là đề xuất thiết kế, chưa thay thế quyết định sản phẩm.

**một màn hình chính:** tên dự án, dòng “thông báo dành cho sinh viên CNTT SGU”, trạng thái cập nhật và danh sách tin.

yêu cầu mới: giao diện đơn giản có chất portfolio, có nút tích hợp Telegram; đề xuất CTA “Nhận tin qua Telegram” mở kênh chung. đã nhận/đọc [Stitch HTML](../code.html) và xem [ảnh](../screen.png); chuyển sang component/build ở M06. xem [đầu vào thiết kế](../frontend/design/README.md), không chạy nguyên CDN/script làm production.

## một mục tin

**tiêu đề dễ đọc**  
nguồn: khoa CNTT / CTSV / trường · thời gian đăng, giờ Việt Nam  
**mở bài gốc ↗**

nếu bài Facebook không có tiêu đề, dùng dòng đầu caption làm nhãn xem trước và ghi rõ là trích nội dung. thiếu caption thì ghi “bài có media — xem nguồn”; không tự đặt nội dung thông báo.

## các quy tắc cần giữ

- sắp xếp toàn bộ danh sách theo thời gian đăng giảm dần; không gom hết một Page trước rồi mới tới Page khác.
- không lấy ngày crawl hay ngày sự kiện trong nội dung thay ngày đăng.
- bài ghim cũ vẫn giữ vị trí theo ngày đăng khi đưa vào bảng tin tổng hợp.
- nguồn đang lỗi: giữ tin cũ và hiện lần cập nhật thành công gần nhất.
- bài cùng nguồn: chống trùng bằng ID/URL chuẩn. bài nhiều nguồn nói cùng sự kiện vẫn giữ xuất xứ riêng.
- nội dung lấy từ ngoài luôn là dữ liệu; khi làm FE phải escape/sanitize, không chèn HTML thô.

## cách triển khai giao diện

danh sách gọn, chữ rõ, tương phản tốt, nút mở nguồn dễ bấm trên điện thoại. v1 tập trung đọc tin; bộ lọc nguồn/chủ đề, tài khoản và cá nhân hóa bổ sung sau khi nhu cầu đã rõ.
