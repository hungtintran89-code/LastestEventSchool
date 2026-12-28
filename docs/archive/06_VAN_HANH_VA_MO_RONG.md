> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Vận hành thực tế, rủi ro và lộ trình mở rộng

**Phạm vi:** vận hành cho **bản sườn v1 siêu gọn** (1 trang web công khai duy nhất, không Đăng nhập, không Admin UI, không AI) và lộ trình mở rộng lên v2, v3, v4. Chưa chốt công nghệ hay hạ tầng cụ thể.

## 1. Tinh thần vận hành cho bản sườn v1

Vì v1 không có hệ thống tài khoản, không có AI và không có hàng đợi gửi thông báo, công việc vận hành cực kỳ nhẹ — chỉ tập trung vào 2 việc lõi:

1. **Giữ bộ thu thập nguồn chạy ổn định:** phát hiện sớm khi website trường/khoa timeout kéo dài hoặc đổi cấu trúc HTML.
2. **Giữ bảng tin sạch và trung thực:** không có tin trùng lặp, không lệch thứ tự mới → cũ, không để sót link hỏng.

## 2. Nhịp kiểm tra đề xuất ở v1 (dưới 30 phút/tuần)

- **2–3 lần mỗi tuần (5 phút/lần):** mở trang web trên điện thoại kiểm tra xem tin mới nhất của Khoa CNTT và CTSV đã lên chưa, thử bấm 1–2 link gốc, và liếc log chạy lịch của bộ thu thập.
- **Hằng tuần (10–15 phút):** kiểm tra log lỗi timeout/parse HTML và xác nhận bản sao lưu cơ sở dữ liệu vẫn hoạt động.
- **Khi bận thi/nghỉ:** bộ thu thập vẫn tự chạy định kỳ; chỉ cần xử lý khi có cảnh báo nguồn lỗi nhiều lần liên tiếp.

## 3. Xử lý sự cố cơ bản ở v1

| Sự cố | Cách xử lý ngay | Phòng ngừa lặp lại |
| --- | --- | --- |
| Một nguồn web bị timeout hoặc đổi HTML | Ghi log lỗi; nguồn còn lại và dữ liệu đã lưu vẫn hiển thị bình thường trên web | Tách độc lập từng Adapter nguồn, đặt timeout ngắn, cảnh báo khi nguồn lỗi liên tiếp > 3 lần |
| Tin bị trùng lặp trên bảng tin | Xóa/ẩn bản ghi trùng trực tiếp trong DB | Chuẩn hóa URL (bỏ tham số thừa, chuẩn hóa `https://`) và đặt khóa `UNIQUE` trên URL chuẩn hóa |
| Sai thứ tự mới nhất → cũ nhất | Chỉnh lại mốc `sort_time` của bản ghi bị lệch | Chuẩn hóa múi giờ Việt Nam (`+07:00`), phân biệt ngày nguồn đăng với thời điểm phát hiện |
| Link bài gốc bị đổi hoặc lỗi | Sửa URL mới hoặc ẩn bản ghi trong DB | Kiểm tra URL hợp lệ (`http/https`) trước khi lưu |
| Nhận yêu cầu gỡ một mục tin | Ẩn/xóa ngay mục tin khỏi DB | Chỉ hiển thị tiêu đề + tên nguồn + thời gian + link gốc, không sao chép toàn văn hay dữ liệu cá nhân |

## 4. Dữ liệu người dùng ở mức 0 tại v1

Vì v1 không có Đăng ký/Đăng nhập, hệ thống **không thu thập hay lưu trữ bất kỳ dữ liệu cá nhân nào của sinh viên** (không email, không mật khẩu, không MSSV). Khi sang v2 bổ sung Đăng nhập/Đăng ký, mới áp dụng đầy đủ quy tắc bảo mật tài khoản (hash mật khẩu, không thu mật khẩu cổng trường, bảo vệ route quản trị).

## 5. Lộ trình mở rộng theo từng phiên bản

1. **v1 (Hiện tại — Sườn hiển thị công khai):** 1 trang web công khai duy nhất · Danh sách thông báo mới nhất → cũ nhất (phân trang) + 1 link bài gốc · Bộ thu thập tự động nguồn web ưu tiên (`fit`, `ctsv`) · **0% Auth, 0% Admin UI, 0% AI**.
2. **v2 (Tài khoản, Quản trị, Lọc & Giao diện):** thêm Đăng ký/Đăng nhập & phân quyền (`Sinh viên` / `Quản trị viên`) · Khu quản trị cơ bản (quản lý nguồn, quét tay, thêm thủ công tin Facebook, sửa/ẩn tin) · Tìm kiếm từ khóa & lọc theo nguồn/thời gian · Trau chuốt giao diện đẹp · Bổ sung nguồn `daotao`, `thongtindaotao` khi ổn định.
3. **v3 (Lớp AI nhận biết):** AI tự gắn nhãn chủ đề (`Đào tạo`, `SHCD/SHCH`, `Hoạt động`, `Học bổng`), tín hiệu nhận biết (`Có nhắc ĐRL`, `Có nhắc share bài`, `Khẩn/Bổ sung`), mô tả 1–2 dòng và gợi ý gom trùng.
4. **v4 (Mở rộng quy mô & giữ chân người dùng):** mở thêm từng khoa (khi có đầu mối/CTV hỗ trợ nguồn khoa đó), lưu bài theo tài khoản, kênh báo tin mới gọn nhẹ (Telegram Channel / Bot, Web Push hoặc email tự nguyện).

## 6. Đầu vào sẵn sàng cho bước tiếp theo (Tech Stack & Kiến trúc v1)

Khi chốt xong bộ khung ý tưởng v1 này, bước thiết kế kỹ thuật chỉ cần chốt đúng 4 hạng mục gọn nhẹ để bắt tay vào code:
1. **Tech Stack** cho FE, BE, Database, Scheduler/Crawler và nền tảng deploy.
2. **Database Schema v1** siêu gọn (3 bảng lõi: `sources`, `announcements`, `crawl_logs`).
3. **API công khai v1** (`GET /api/announcements` có phân trang + endpoint kiểm tra sức khỏe/trạng thái cập nhật).
4. **Thiết kế Adapter bộ thu thập** cho 2 nguồn đầu tiên (`fit.sgu.edu.vn` và `ctsv.sgu.edu.vn`).
