# M04 — mẫu adapter Java

- [bản xem dễ đọc](latest_posts.md): 5 mục mới nhất **trong cửa sổ đã đọc**, mỗi nguồn; giờ Việt Nam, date-only không bịa giờ.
- [JSON toàn bộ mẫu](latest_posts.json): giữ mọi bài dư trong batch; dùng `sourceKey + externalId` làm khóa khi đối chiếu. JSON dùng ISO UTC + `publicationPrecision`, chưa phải DB hoặc public API payload.
- file có timestamp giữ lịch sử từng lượt: lượt đầu FIT lỗi cấu trúc, lượt cuối đã sửa. không thay/xóa kết quả thất bại để làm báo cáo xanh.

bài ảnh giữ link và `NO_CAPTION`, chưa OCR. PDF/đính kèm chỉ giữ tham chiếu, chưa đọc nội dung bên trong; `PRESENT` nghĩa có phần text đã nhận, không khẳng định đã đọc mọi ảnh/PDF/link đính kèm. warning API Facebook khác cảnh báo virus.

review, test và giới hạn ở [báo cáo M04](../../docs/10_M04_COLLECTORS.md); trạng thái hiện hành ở [STATUS](../../progress/STATUS.md). dữ liệu này không tự ghi DB, đăng web hoặc gửi Telegram.
