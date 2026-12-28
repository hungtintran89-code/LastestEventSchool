> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Tóm tắt ý tưởng LatestEventSchool (Bản sườn v1)

## Ý tưởng

Xây dựng **1 trang web công khai duy nhất** tổng hợp thông báo của trường/khoa dành cho **sinh viên khoa CNTT SGU**, hiển thị đơn giản theo **thứ tự từ mới nhất đến cũ nhất** để sinh viên mở link là xem được ngay đang có thông báo nào và **bấm 1 link vào thẳng bài viết gốc** để đọc chi tiết. Khi sườn hiển thị và bộ lấy tin chạy ổn định mới lần lượt bổ sung Đăng nhập/Quản trị, bộ lọc, giao diện đẹp, AI và mở rộng khoa.

## Bản sườn v1 hoạt động thế nào?

**Nguồn web công khai của trường/khoa → bộ thu thập chạy nền lấy tiêu đề, thời gian và link gốc → chuẩn hóa & chống trùng URL → lưu cơ sở dữ liệu → hiển thị danh sách từ mới nhất đến cũ nhất trên 1 trang web công khai.**

Ưu tiên lấy tự động trước từ **Website Khoa CNTT** (`fit.sgu.edu.vn`) và **Phòng CTSV** (`ctsv.sgu.edu.vn`). Phòng Đào tạo, Cổng thông tin đào tạo và tin từ Facebook (bổ sung qua trang quản trị hoặc cộng tác) sẽ được mở rộng ở các giai đoạn tiếp theo.

## Sinh viên dùng ra sao ở v1?

1. Mở trực tiếp trang web trên điện thoại hoặc máy tính (**không cần đăng nhập**).
2. Lướt danh sách thông báo được sắp xếp từ **mới nhất đến cũ nhất** (có phân trang).
3. Nhận biết nhanh thông báo qua **Tiêu đề + Tên nguồn + Thời gian**.
4. Bấm **1 đường dẫn mở thẳng bài viết gốc** (tab mới) để đọc chi tiết.

## Phiên bản sườn đầu tiên cần gì?

**1 trang web công khai hiển thị danh sách thông báo mới nhất → cũ nhất (có phân trang) · Thẻ tin tối giản (tiêu đề, tên nguồn, thời gian, 1 link bài gốc) · Bộ thu thập nguồn web tự động chạy nền (chống trùng URL, tách lỗi từng nguồn, ghi log).**

**Chưa làm ở v1 (chuyển sang v2, v3, v4):** chưa có Đăng nhập/Đăng ký, chưa có giao diện Khu quản trị (Admin UI), chưa có AI (không phân loại/tóm tắt/nhận diện ĐRL–SHCD–SHCH–share bài), chưa làm bộ lọc phức tạp, lưu bài, nhắc hạn hay đầu tư giao diện cầu kỳ.

## Lộ trình mở rộng rõ ràng

1. **v1 (Hiện tại — Sườn hiển thị):** 1 trang web công khai duy nhất hiển thị thông báo mới nhất → cũ nhất + 1 link bài gốc + bộ thu thập nguồn chạy nền (**0% Auth, 0% AI**).
2. **v2 (Tài khoản, Quản trị, Lọc & UI):** thêm Đăng nhập/Đăng ký & phân quyền, Khu quản trị (quản lý nguồn, thêm tay tin Facebook, sửa/ẩn tin), tìm kiếm/lọc cơ bản, trau chuốt giao diện, bổ sung nguồn `daotao` / `thongtindaotao`.
3. **v3 (Lớp AI nhận biết):** AI phân loại chủ đề, gắn tín hiệu (`+ĐRL`, `share bài`, `SHCD/SHCH`, `Khẩn`), dòng mô tả ngắn và gợi ý gom trùng.
4. **v4 (Mở rộng quy mô):** mở thêm từng khoa (có CTV hỗ trợ nguồn), lưu bài theo tài khoản, kênh báo tin mới (Telegram / Web Push / Email tự nguyện).

## Bước tiếp theo

Chốt xong bộ khung ý tưởng v1 này → sang bước thiết kế kỹ thuật (**Tech Stack, Database Schema, API và cấu trúc Crawler**) để dựng bản v1 chạy thật.
