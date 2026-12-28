> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Đánh giá chuyên sâu về tính khả thi (Bản sườn v1)

**Phạm vi:** 1 website công khai duy nhất cho khoa CNTT SGU, **bản sườn v1 siêu gọn** (không Đăng nhập, không Admin UI, không AI — chỉ hiển thị danh sách thông báo mới nhất → cũ nhất kèm 1 link bài gốc + bộ thu thập nguồn web chạy nền). **Ngày cập nhật:** 28/12/2026.

## 1. Kết luận đầu tư công sức

**Khả thi rất cao và là điểm xuất phát chuẩn nhất.** Bỏ cả AI lẫn Đăng nhập/Đăng ký khỏi v1 giúp loại bỏ cùng lúc hai rào cản lớn nhất của bản đầu tiên:
- **Về kỹ thuật:** tập trung 100% vào bài toán lõi (thu thập dữ liệu web trường, chống trùng URL, sắp xếp chuẩn thời gian, chịu lỗi timeout, deploy chạy ổn định).
- **Về trải nghiệm người dùng:** sinh viên bấm link vào là xem được tin ngay trong 2 giây, không bị cản lại bởi màn hình đăng ký tài khoản.

## 2. Điều gì đã có căn cứ, điều gì chưa?

| Nhận định | Căn cứ hiện có | Giới hạn |
| --- | --- | --- |
| Xây 1 trang web công khai + bộ đọc nguồn chạy nền là rất gọn và nhanh ra bản thật | Không cần Auth, Admin UI, OCR hay AI ở v1 | Vẫn cần xử lý sạch chống trùng URL, múi giờ và lỗi nguồn timeout |
| Có thể lấy danh sách tiêu đề + link từ hai nguồn ưu tiên đầu tiên | Đã kiểm tra thực tế `fit.sgu.edu.vn` và `ctsv.sgu.edu.vn` trả HTML trực tiếp | `daotao.sgu.edu.vn` từng timeout khi kiểm tra; `thongtindaotao.sgu.edu.vn` là SPA để sau |
| Không bắt đăng nhập giúp giảm mạnh tỷ lệ thoát khi mời dùng thử | Nguyên lý UX phổ biến với trang bảng tin/chỉ mục công khai | Không đo được từng người dùng cá nhân nếu chưa có tài khoản; cần theo dõi qua lượt xem & lượt bấm link |
| Sinh viên có quay lại xem một danh sách chỉ xếp mới → cũ không | Giả thuyết cần kiểm chứng thực tế | Giá trị khác biệt mạnh hơn (lọc nguồn/từ khóa, tín hiệu ĐRL, thông báo tin mới) sẽ quyết định khả năng giữ chân ở v2–v3 |

Bằng chứng chi tiết về từng nguồn nằm tại [khảo sát nguồn](04_KHAO_SAT_NGUON.md).

## 3. Đánh giá theo mức triển khai

| Mức | Khả thi hiện tại | Điều kiện quyết định |
| --- | --- | --- |
| Dự án cá nhân / dựng nền tảng full-stack + crawler chạy thật | Rất cao | Giữ phạm vi đúng 1 trang hiển thị + bộ thu thập 2 nguồn web ưu tiên |
| Chia sẻ link cho 20–50 sinh viên CNTT mở xem thử | Rất cao | Tải nhanh trên điện thoại, tin cập nhật đều, không trùng rác, link gốc mở đúng |
| Nâng cấp lên v2 (Auth, Admin UI, tìm kiếm/lọc, giao diện đẹp) | Cao | Bản v1 chạy ổn định và thu thập được phản hồi thực tế về nhu cầu nâng cấp |
| Nâng cấp lên v3 (AI) & v4 (nhiều khoa) | Trung bình – Cao (có điều kiện) | Cần giải bài toán nguồn Facebook (nhập tay/CTV hoặc hợp tác) và có đầu mối cho từng khoa |

## 4. Khối lượng công việc FE, BE và Ops cho bản sườn v1

| Mảng | Công việc cốt lõi của bản sườn v1 | Mức khó tương đối |
| --- | --- | :---: |
| FE (1 trang công khai) | Trang danh sách thông báo mới nhất → cũ nhất, phân trang, mở link gốc tab mới, hiện trạng thái rỗng/lỗi và thời điểm cập nhật gần nhất | Nhẹ |
| BE & Database | API công khai đọc danh sách phân trang (`GET /api/announcements`), bảng `sources`, `announcements`, `crawl_logs` | Nhẹ – Vừa |
| Bộ thu thập nguồn (Crawler) | Chạy lịch định kỳ cho từng Adapter (`fit`, `ctsv`), parse HTML, chuẩn hóa URL & ngày giờ VN, chống trùng lặp, tách lỗi timeout | Vừa |
| Ops | Deploy thật (FE/BE/DB + lịch chạy Crawler), ghi log nguồn lỗi, sao lưu DB cơ bản | Nhẹ – Vừa |

## 5. Rủi ro chính cần xử lý ngay ở v1

1. **Nguồn web trường timeout hoặc đổi cấu trúc HTML:** như `daotao.sgu.edu.vn` từng timeout. Phải tách riêng từng bộ đọc nguồn, đặt timeout ngắn và có log lỗi rõ ràng để một nguồn chết không kéo sập toàn hệ thống.
2. **Thứ tự mới nhất → cũ nhất bị lệch:** một số nguồn như CTSV không ghi ngày đăng chuẩn trên danh sách liên kết → cần phân biệt rõ *ngày đăng nguồn* và *thời điểm phát hiện* để sắp xếp hợp lý.
3. **Tin trùng lặp:** phải chuẩn hóa URL (bỏ khoảng trắng, ký tự thừa, tham số không cần thiết) và đặt khóa duy nhất (unique) trong DB.
4. **Thiếu tin hoạt động Facebook ở v1:** vì v1 chưa có trang quản trị nhập tay và chưa cào Facebook, bảng tin v1 chủ yếu là thông báo chính thức từ website trường/khoa — cần ghi chú minh bạch phạm vi nguồn ngay trên trang để sinh viên hiểu đúng.

## 6. Chi phí duy trì bản sườn v1

Không có AI, không có dịch vụ gửi email/push và không có trình duyệt headless nặng → chi phí hạ tầng cho v1 cực thấp (hoàn toàn có thể chạy trong gói miễn phí hoặc 1 VPS nhỏ vài USD/tháng). Công duy trì chủ yếu là kiểm tra log khi nguồn đổi HTML (ước dưới 30 phút/tuần).

## 7. Điều kiện chuyển từ v1 sang v2

Chuyển sang làm v2 (Đăng nhập/Đăng ký, Khu quản trị nhập tin Facebook, tìm kiếm/lọc cơ bản, trau chuốt giao diện) khi v1 chứng minh được:
1. Bộ thu thập nguồn chạy tự động ổn định nhiều tuần liền, không sinh tin trùng rác.
2. Sinh viên mở xem mượt trên điện thoại và thực sự bấm mở link bài gốc.
3. Rõ ràng các yêu cầu nâng cấp ưu tiên nhất từ trải nghiệm dùng thật.
