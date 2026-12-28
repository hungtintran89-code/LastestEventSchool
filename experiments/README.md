# dữ liệu thử nghiệm Facebook

đây là dữ liệu/báo cáo của công cụ hiện có, không phải giới hạn lưu của sản phẩm tương lai. bản xem 5 bài/Page không có nghĩa DB/web chỉ có 5 bài. quy tắc mới và phần mã còn thiếu được ghi tại [workflow chung](../docs/02_WORKFLOW.md).

**đọc trước:** [10 bài mới → cũ](facebook_latest_posts.md), tối đa 5 bài mỗi Page. thứ tự được trộn chung theo ngày đăng, giờ Việt Nam.

| file | dùng khi nào |
| --- | --- |
| [facebook_latest_posts.json](facebook_latest_posts.json) | bản xem dạng mảng `link` + `context`, theo ý nghĩa file `mock` |
| [facebook_posts_by_page.json](facebook_posts_by_page.json) | muốn xem riêng từng Page, giữ cấu trúc nhóm của bản trước |
| [facebook_archive.json](facebook_archive.json) | toàn bộ bài đã thu được và metadata; dùng làm đầu vào thiết kế DB sau này |
| [facebook_fetch_report.json](facebook_fetch_report.json) | thời gian, ID, thứ tự export, sức khỏe nguồn, cảnh báo, kết quả upsert và kiểm tra an toàn |
| `runs/` | báo cáo từng lần lấy, bao gồm lượt chưa hoàn tất |

hai bài trong bản xem của Page trường chưa có caption trong phản hồi. đã thử permalink công khai nhưng chưa bổ sung được chữ; giữ link và để `context` rỗng. chưa tải ảnh/OCR. Page khoa có 5 caption trong bản xem; số caption có chữ không phải thước đo đã lấy đủ mọi bài Facebook.

hai mẫu trong `mock` đều khớp phần văn bản: bài nghỉ Tết Dương lịch còn thêm hashtag từ nguồn; bài bóng đá khớp sau khi bỏ nhãn giao diện “Ẩn bớt” khỏi mẫu so sánh. caption lưu không bị sửa. đối chiếu chuẩn hóa Unicode/khoảng trắng, chưa xác nhận share-link trong mock và permalink bằng giao diện Facebook.

**kho không bị xóa khi nguồn lỗi:** bản xem có thể dùng bài đã lưu từ lần trước; xem `last_success_at`, `last_status` và `last_seen_at` trong report/kho. `last_success_at` chỉ xác nhận lượt lấy đạt số bài yêu cầu trong cửa sổ, không xác nhận đã quét hết Page.

cảnh báo `missing_required_variable_value` là cảnh báo API, **không phải kết quả Defender phát hiện virus**. công cụ giữ cảnh báo thay vì che đi. chưa có căn cứ cam kết thu thập 99% hoặc không bỏ sót bài mới.

chạy lại và thông tin an toàn: [hướng dẫn công cụ](../tools/facebook_collector/README.md). thiết kế và kết quả ngắn gọn: [idea](../idea/README.md).
