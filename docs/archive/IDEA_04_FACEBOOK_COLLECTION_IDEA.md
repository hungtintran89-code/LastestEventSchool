> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# 04 — ý tưởng công cụ lấy Facebook

**đã làm:** bộ HTTP công khai tối giản, điều chỉnh từ `mohdtalal3/facebook_post_comment_scraper`. hai Page thử nghiệm: trường SGU và Tuổi trẻ khoa CNTT. không cần tài khoản quản trị hoặc cookie Facebook cá nhân.

## workflow hiện tại

đọc cấu hình → kiểm tra hash + quét Defender → Docker hạn chế quyền → xác minh Page ID → đọc các batch công khai → ghép JSON trả từng phần → lấy link/caption/ngày đăng → thử permalink khi thiếu caption → cập nhật kho JSON → xuất bản xem mới → cũ.

- **xem:** tối đa 5 bài/Page, trộn chung theo ngày đăng; hiển thị giờ Việt Nam.
- **lưu:** lượt thường giữ tối đa 5 bài được chọn/Page, dùng khóa `Page + post_id`; đọc lại không tạo bản ghi trùng. lịch sử các lượt trước vẫn giữ.
- **cập nhật:** giữ lịch sử caption bị sửa; nguồn trả rỗng/cắt ngắn thì giữ caption cũ và đánh dấu.
- **phân trang:** từ 0.2.2, lượt thường tối đa 2 batch, ngưỡng 5 ứng viên, chọn 5 bài; nguồn có thể trả dư theo batch. `--reconcile` là chế độ chủ động đọc rộng, ngưỡng 24 ứng viên/8 batch.
- **lỗi:** giữ dữ liệu đã lấy và kho cũ; báo riêng từng Page. không dùng ngày crawl để đẩy bài cũ lên đầu.

## lịch lấy đề xuất

theo đề xuất mới của anh: thử 3 lần/ngày, không chạy chồng. khi có dấu hiệu hụt cửa sổ thì cân nhắc `--reconcile`. **chưa cài lịch tự chạy trên máy anh**. xem [phân tích đồng bộ 5 bài](../../idea/06_FIVE_POST_SYNC_PROPOSAL.md).

## giới hạn cần chấp nhận

**chưa thể cam kết lấy mọi bài hoặc đạt 99%.** API nội bộ không phải hợp đồng ổn định; Page công khai không đồng nghĩa mọi bài đều được trả cho người không đăng nhập. cửa sổ hữu hạn và vùng bài đã biết đều không chứng minh không bỏ sót.

bài ảnh/video giữ link; không tải media, chưa OCR. caption rỗng nghĩa là chưa đọc được chữ từ nguồn, không chứng minh bài gốc không có chữ. fallback chỉ thử hữu hạn cho các bài xem trước, không giải quyết được mọi trường hợp.

cảnh báo `missing_required_variable_value` vẫn được giữ: **cảnh báo API khác cảnh báo antivirus**. không che cảnh báo để làm báo cáo trông tốt hơn. khi query thay đổi phải rà và test lại; không tự tải/chạy mã vá từ mạng.

**muốn dùng lâu dài:** đo bài bỏ sót bằng đối chiếu nguồn thật, theo dõi độ trễ, sao lưu kho và có kênh bổ sung thủ công/nguồn website. nếu sau này trường hợp tác, đánh giá tích hợp API được cấp quyền; hiện anh chưa có quyền đó.
