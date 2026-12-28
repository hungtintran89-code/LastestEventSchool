> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Phạm vi MVP và quy tắc sản phẩm (Bản sườn v1)

**Mục tiêu bản sườn v1:** hoàn thiện đúng **1 trang web công khai duy nhất** hiển thị thông báo của trường/khoa cho sinh viên CNTT SGU theo thứ tự **mới nhất đến cũ nhất** kèm **1 link mở thẳng bài viết gốc**, được nuôi tự động bởi bộ thu thập nguồn web chạy nền. Không Đăng nhập, không giao diện Quản trị và không AI ở v1.

## 1. Chốt ranh giới: Bản sườn v1 vs Giai đoạn sau

| Nhóm | Trong Bản sườn v1 (Làm ngay) | Để sau — v2, v3, v4 (Chưa làm ở v1) |
| --- | --- | --- |
| **Trang hiển thị thông báo** | **1 trang web công khai duy nhất** (vào xem ngay); danh sách thông báo sắp xếp **mới nhất → cũ nhất**; phân trang; mỗi mục gồm **tiêu đề, tên nguồn, thời gian, 1 link mở bài gốc**; hiển thị lần cập nhật gần nhất | Bộ lọc đa chiều, tìm kiếm từ khóa, lưu bài (bookmark), báo sai, đánh dấu đã đọc |
| **Thu thập nguồn tự động** | Quét định kỳ tự động cho nguồn web công khai ổn định (ưu tiên **Website Khoa CNTT** và **Phòng CTSV**); lấy tiêu đề + thời gian + URL gốc; chuẩn hóa URL chống trùng; tách lỗi từng nguồn và ghi log | Bổ sung nguồn `daotao` / `thongtindaotao` khi ổn định; tích hợp nguồn Facebook (thêm tay qua trang quản trị hoặc hợp tác); đọc nội dung PDF |
| **Tài khoản & Phân quyền** | **Không có ở v1** (mở công khai để vào xem ngay) | **v2:** Đăng ký, Đăng nhập, Đăng xuất, phân quyền `Sinh viên` / `Quản trị viên` |
| **Khu quản trị (Admin UI)** | **Không có giao diện ở v1** (chủ dự án quản lý qua cấu hình nguồn và DB khi cần) | **v2:** Trang quản trị xem trạng thái nguồn, bấm quét tay, thêm thủ công tin Facebook, sửa/ẩn/xóa tin |
| **Giao diện (UI/UX)** | Bố cục đơn giản, gọn gàng, đọc rõ trên điện thoại và máy tính | **v2:** Trau chuốt giao diện đẹp, tối ưu trải nghiệm nâng cao |
| **AI & Xử lý thông minh** | **Không có ở v1** | **v3:** AI phân loại chủ đề (`Đào tạo`, `SHCD/SHCH`, `Hoạt động`, `Học bổng`), gắn tín hiệu (`+ĐRL`, `share bài`, `Khẩn`), mô tả 1–2 dòng, gợi ý gom trùng |
| **Mở rộng quy mô & Kênh đẩy** | Phạm vi khoa CNTT + thông báo chung cấp trường | **v4:** Mở thêm từng khoa (có CTV hỗ trợ nguồn), lưu bài theo tài khoản, kênh báo tin mới (Telegram / Web Push / Email tự nguyện), nhắc hạn |

## 2. Quy tắc hiển thị danh sách thông báo (mới nhất → cũ nhất)

1. **Truy cập trực tiếp không ma sát:** mở đúng 1 đường dẫn web là thấy ngay danh sách thông báo, không có màn hình chặn đăng nhập.
2. **Thứ tự sắp xếp duy nhất ở v1:** sắp xếp giảm dần theo mốc thời gian chuẩn (`ngày đăng của nguồn` nếu lấy được chính xác; nếu nguồn không ghi ngày thì dùng `thời điểm hệ thống phát hiện`, ưu tiên tin mới hơn lên đầu).
3. **Thông tin hiển thị tối thiểu trên mỗi mục:**
   - Tiêu đề thông báo (giữ trung thực theo nguồn gốc)
   - Tên nguồn phát hành (VD: `Website Khoa CNTT`, `Phòng CTSV`)
   - Mốc thời gian rõ ràng (phân biệt ngày đăng nguồn và giờ cập nhật khi nguồn không ghi ngày)
   - **1 đường dẫn mở thẳng bài viết/tệp gốc** ở tab mới (`target="_blank"` kèm bảo mật tab mới).
4. **Không sao chép toàn văn:** chỉ hiện thông tin nhận biết để điều hướng về bài gốc; không copy danh sách cá nhân/MSSV từ tệp đính kèm.
5. **Phân trang rõ ràng:** chỉ tải một số lượng mục hợp lý mỗi trang (VD: 20 tin/trang) để trang nhẹ và nhanh trên điện thoại.

## 3. Quy tắc thu thập nguồn và chống trùng ở v1

- **Chống trùng cơ bản:** ghép link tương đối thành URL đầy đủ (`https://...`), chuẩn hóa URL (bỏ khoảng trắng/ký tự thừa) và đặt ràng buộc khóa duy nhất (unique) trên URL chuẩn hóa để không tạo bản ghi lặp.
- **Tách lỗi độc lập:** mỗi nguồn web chạy riêng lẻ với giới hạn thời gian chờ (timeout); nếu một nguồn lỗi thì ghi log lỗi, các nguồn khác và bảng tin đã lưu vẫn hoạt động bình thường.
- **Minh bạch phạm vi:** ghi rõ ngay trên trang những nguồn nào đang được tổng hợp tự động và đây là dự án độc lập, không phải cổng chính thức của nhà trường.

## 4. Các tình huống nghiệm thu bản sườn v1

Bản sườn v1 đạt yêu cầu khi kiểm thử đạt toàn bộ danh sách sau:

| Tình huống | Kết quả phải quan sát được |
| --- | --- |
| Mở trang web trên điện thoại hoặc máy tính | Thấy ngay danh sách thông báo mà không bị bắt đăng nhập |
| Kiểm tra thứ tự hiển thị | Thông báo mới nhất luôn ở trên cùng, cũ hơn ở bên dưới; phân trang chuyển trang mượt |
| Bấm vào một thông báo bất kỳ | Mở đúng đường dẫn bài viết/tệp gốc trên tab mới |
| Bộ thu thập quét lặp lại cùng một nguồn web | Không sinh thêm tin trùng lặp cho các URL đã có |
| Một nguồn web bị chậm hoặc timeout | Nguồn còn lại vẫn cập nhật; dữ liệu cũ vẫn hiển thị; log hệ thống ghi nhận lỗi nguồn |
| Trang chưa có dữ liệu hoặc API lỗi tạm thời | Hiển thị thông báo trạng thái rõ ràng, không trắng trang |

## 5. Quyết định đã chốt và bước kế tiếp

**Đã chốt:** 1 trang web công khai duy nhất ở v1; **không Đăng nhập, không Admin UI, không AI**; tập trung làm thật chắc hiển thị mới nhất → cũ nhất + link bài gốc + bộ thu thập tự động nguồn web trường.

**Bước kế tiếp:** sau khi chốt thêm các đề xuất cải tiến nhỏ (nếu có), chuyển sang thiết kế **Tech Stack, Database Schema, API và cấu trúc Crawler** cho bản v1.
