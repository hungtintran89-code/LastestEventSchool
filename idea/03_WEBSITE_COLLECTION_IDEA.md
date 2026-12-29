# 03 — ý tưởng lấy tin website

M04 đã có adapter Java lấy mẫu FIT/CTSV; hợp đồng và giới hạn ở [crawler](../crawler/README.md), tiến độ/bằng chứng thật theo [STATUS](../progress/STATUS.md). quy trình lưu DB/lịch/recovery bên dưới còn thuộc M05.

**nguồn ưu tiên:** website khoa CNTT (`fit.sgu.edu.vn/site/`) và CTSV (`ctsv.sgu.edu.vn/`). tiếp theo là Phòng Đào tạo (`daotao.sgu.edu.vn/`) và cổng thông tin đào tạo (`thongtindaotao.sgu.edu.vn/#/`).

Google dùng để tìm thêm địa chỉ nguồn. khi đã biết website chính thức, lấy trực tiếp tại nguồn đó; kết quả tìm kiếm có thể cập nhật chậm.

## workflow đề xuất

1. lưu danh sách nguồn được phép lấy và khoa liên quan.
2. ưu tiên RSS/API công khai nếu nguồn có; nếu không thì đọc trang danh sách thông báo.
3. lấy link mới, mở trang chi tiết để đọc tiêu đề/ngày/nội dung cần thiết.
4. chuẩn hóa URL, kiểm tra ngày đăng, chống trùng và cập nhật bài sửa.
5. lưu dữ liệu rồi xuất bảng tin. một nguồn lỗi không chặn các nguồn khác.

## dữ liệu nên giữ

`source_id`, `source_url`, `canonical_url`, `title`, `published_at`, `first_seen_at`, `last_seen_at`, `content`, `content_hash`, `status`.

không có ngày đăng đáng tin thì để trống và đánh dấu; “lần đầu tìm thấy” là trường khác. không gán thời điểm crawl thành thời gian đăng chính thức.

## vận hành

đề xuất bắt đầu lấy mỗi 30–60 phút, điều chỉnh theo tần suất đăng và giới hạn nguồn. có timeout, retry hữu hạn, đối chiếu lại cửa sổ cũ và log lỗi. PDF/ảnh giữ link trước; đọc nội dung tệp là bước riêng có kiểm tra an toàn.

**giới hạn hiện tại:** PDF/ảnh giữ link, chưa tải/đọc/OCR; website chỉ có nhãn ngày thì lưu precision DAY, không bịa giờ. FIT homepage có nhiều chuyên mục/bài cũ nên phải sort theo ngày và kiểm tra phạm vi, không lấy vị trí đầu trang làm bằng chứng mới nhất toàn site.
