# lọc bài có thông tin cộng ĐRL

**D-26, anh đã chốt:** `hasDrl=true` khi bài nêu việc tham gia/hoàn thành hoạt động được cộng hoặc ghi nhận điểm rèn luyện. thông báo hướng dẫn chấm/nộp/khiếu nại điểm không phải cơ hội cộng điểm, nên `false`. nhãn không bảo đảm mọi sinh viên đều được điểm; điều kiện thuộc bài gốc.

- phân loại toàn bộ caption đã lưu, không dùng trích đoạn FE. bản đầu dùng luật có phiên bản, không gọi AI trả phí/OCR hoặc tải thêm dependency.
- kết luận đã xác định là boolean; PENDING/REVIEW trả `hasDrl=null`. không gán false cho bài ảnh, nội dung thiếu hoặc mâu thuẫn.
- job riêng, tối đa 50 bài/lượt, row lock SKIP LOCKED; lỗi không chặn crawler. nội dung không đổi/luật không đổi không xử lý lại. dev bật job riêng, không bật lịch cào Facebook.
- lưu bằng chứng, lý do, phương pháp/phiên bản và hash nội dung. sửa bằng admin có CSRF, kiểm tra hash/version chống ghi đè; nội dung đổi thì nhãn cũ ngừng hiệu lực ngay, nhãn admin chuyển REVIEW và không bị luật tự ghi đè.
- ba cột nhãn ánh xạ JPA read-only; import cập nhật caption/lastSeen không được ghi lại nhãn từ entity đã nạp cũ. mọi quyết định mới đi qua repository phân loại có khóa/version.
- public `drlOnly=true` lọc ở SQL trước keyset pagination; cursor và cache ràng buộc cùng bộ lọc. giữ khoa/toàn trường, thứ tự mới → cũ và toàn kho.
- keyset không đóng băng lịch sử nhãn: sửa nội dung/nhãn có thể thay đổi tập kết quả giữa hai lần đọc; Làm mới để xem nhãn mới nhất. không giữ nhãn true cũ chỉ để cố giữ nguyên một snapshot.
- admin có hàng chờ, xem caption đầy đủ/link gốc, chọn Có/Không hoặc trả về tự động; bắt buộc lý do khi sửa tay. kết quả mới làm mất hiệu lực cache sau commit.

## nghiệm thu

unit: tích cực, phủ định, điều kiện, câu hỏi/dự kiến, hướng dẫn chấm điểm, rèn luyện kỹ năng, nội dung thiếu, cả thông tin trái ngược. integration PostgreSQL: backfill, idempotence, đổi nội dung, override/hash/version/CSRF, bộ lọc trước phân trang/khoa/cursor/cache. Chromium: nút lọc, chuyển khoa, trạng thái rỗng, admin sửa nhãn, mobile. đối chiếu mẫu thực tế riêng, không suy độ chính xác từ test nhân tạo.

trạng thái triển khai ở [M06-T07](../progress/tasks/M06-T07.md), không dùng đặc tả này làm bằng chứng đã hoàn thành.
