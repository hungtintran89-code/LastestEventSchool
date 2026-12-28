> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Ý tưởng: trang web tổng hợp thông báo SGU (bản sườn v1)

**Tên làm việc:** LatestEventSchool. **Phạm vi đầu tiên:** 1 website công khai duy nhất cho sinh viên khoa Công nghệ Thông tin, SGU.  
**Cập nhật:** 28/12/2026. Chốt bộ khung ý tưởng v1 trước; chưa chốt tech stack và kiến trúc.

## 1. Có nên làm không?

**Rất nên làm.** Giữ v1 ở mức gọn tối đa — **chỉ 1 trang web công khai hiển thị danh sách thông báo từ mới nhất đến cũ nhất kèm 1 link mở bài viết gốc + bộ thu thập nguồn chạy nền** (chưa có Đăng nhập, chưa có giao diện Quản trị, chưa có AI) — là quyết định sản phẩm và kỹ thuật cực kỳ sáng suốt:

- **Ma sát người dùng bằng 0:** sinh viên bấm link vào là xem được thông báo ngay, không bị rào cản tạo tài khoản ở lần đầu tiếp cận.
- **Tốc độ ra sản phẩm thật cực nhanh:** tập trung toàn lực làm thật chắc bài toán lõi nhất của dự án là **thu thập dữ liệu sạch, không trùng, chịu lỗi tốt và hiển thị mượt**.
- **Dễ nâng cấp từng lớp:** khi v1 đã chạy thật và có dữ liệu ổn định, việc gắn thêm Đăng nhập/Admin (v2), bộ lọc/UI đẹp (v2), AI phân loại (v3) và nhiều khoa (v4) sẽ đi trên nền móng vững chắc.

| Mục tiêu | Đánh giá |
| --- | --- |
| Ra bản chạy thật (deploy FE + BE + DB + Crawler) trong thời gian ngắn | Rất cao; không bị phân tán vào Auth, Admin UI hay AI quá sớm |
| Cho sinh viên CNTT mở xem hằng ngày mà không vướng đăng ký | Cao — loại bỏ hoàn toàn ma sát tạo tài khoản ở v1 |
| Nâng cấp lên v2 (Auth, Admin, bộ lọc, UI) và v3 (AI phân loại ĐRL/SHCD/share bài) | Rất thuận lợi vì đã có sẵn dữ liệu thật và bộ thu thập chạy ổn định |
| Mở rộng nhiều khoa | Chỉ làm ở v4 sau khi mô hình một khoa chạy ổn định và có đầu mối nguồn |

## 2. Sản phẩm bản sườn v1 giải quyết chuyện gì?

Thay vì sinh viên phải tự mở nhiều website rời rạc của trường và khoa để xem có thông báo mới chưa, **1 trang web công khai duy nhất** tự động gom danh sách thông báo về một chỗ, sắp xếp thẳng **từ mới nhất đến cũ nhất** để nhận biết nhanh đang có thông báo gì, rồi **bấm 1 link sang bài viết gốc để đọc chi tiết**.

## 3. Cấu trúc cốt lõi của Bản sườn v1 (2 thành phần duy nhất)

### Thành phần 1 — 1 trang web công khai hiển thị thông báo (mới nhất → cũ nhất)
- Mở web là xem được ngay (**không cần đăng nhập**).
- Hiển thị danh sách thông báo sắp xếp mặc định **từ mới nhất đến cũ nhất**, có phân trang (hoặc tải thêm).
- Mỗi mục tin chỉ hiển thị đúng 4 thông tin tối thiểu để nhận biết:
  1. **Tiêu đề thông báo**
  2. **Tên nguồn đăng** (VD: Website Khoa CNTT, Phòng CTSV…)
  3. **Thời gian** (ngày đăng của nguồn nếu có, hoặc thời điểm hệ thống cập nhật)
  4. **1 đường dẫn (link) mở thẳng bài viết/tệp gốc** trên tab mới để đọc chi tiết.
- Giao diện giữ gọn gàng, sạch sẽ, đọc ổn trên điện thoại và máy tính (chưa đầu tư thiết kế cầu kỳ ở v1).

### Thành phần 2 — Bộ thu thập nguồn web tự động chạy nền (không AI)
- Định kỳ đọc các nguồn web công khai đã cấu hình (**ưu tiên trước: Website Khoa CNTT `fit.sgu.edu.vn` và Phòng CTSV `ctsv.sgu.edu.vn`**).
- Lấy tối thiểu tiêu đề, thời gian và URL gốc; làm sạch tiêu đề, chuẩn hóa URL và **chống trùng lặp** trước khi lưu vào cơ sở dữ liệu.
- Tách lỗi độc lập theo từng nguồn: một nguồn chậm/timeout chỉ ghi log lỗi, **không** làm hỏng nguồn còn lại hay bảng tin đã lưu.
- Trong v1 chưa có giao diện quản trị: chủ dự án quản lý cấu hình nguồn hoặc chỉnh/ẩn tin lỗi trực tiếp qua cấu hình và cơ sở dữ liệu khi cần.

## 4. Phần nào cố tình để lại sau (v2, v3, v4)?

- **v2 (Tài khoản, Quản trị, Lọc & Giao diện):** thêm Đăng ký/Đăng nhập & phân quyền rõ ràng (`Sinh viên` / `Quản trị viên`), xây Khu quản trị cơ bản (quản lý nguồn, thêm tay tin Facebook, sửa/ẩn tin), thêm tìm kiếm/lọc cơ bản, trau chuốt giao diện đẹp hơn và bổ sung nguồn `daotao` / `thongtindaotao` khi ổn định.
- **v3 (Gắn lớp AI nhận biết):** AI phân loại chủ đề (`Đào tạo`, `SHCD/SHCH`, `Hoạt động`, `Học bổng`), gắn tín hiệu nhận biết (`Có nhắc ĐRL`, `Có nhắc share bài`, `Khẩn/Bổ sung`), dòng mô tả ngắn và gợi ý gom trùng.
- **v4 (Mở rộng quy mô):** mở thêm từng khoa (khi có đầu mối/CTV nguồn khoa đó), lưu bài theo tài khoản, kênh thông báo tin mới gọn nhẹ (Telegram / Web Push / Email tự nguyện).

## 5. Nguyên tắc sản phẩm xuyên suốt

- Chỉ đóng vai trò **bảng tin nhận biết & điều hướng về bài viết gốc**: không sao chép toàn văn, không công khai danh sách cá nhân/MSSV từ tệp đính kèm, không tự cam kết hạn chót hay khẳng định mức điểm ĐRL thay nhà trường.
- Minh bạch đây là dự án độc lập, hiển thị rõ nguồn gốc và thời điểm cập nhật.
- Không cào chui Facebook bằng cookie hay tài khoản cá nhân sinh viên.
