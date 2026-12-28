# 01 — sản phẩm và phạm vi

**trạng thái:** yêu cầu nền của v1. quyết định liên quan: `D-01`, `D-02`, `D-03`, `D-04` trong [sổ quyết định](06_DECISIONS.md).

## mục tiêu

một website công khai tổng hợp thông báo trường/khoa cho sinh viên **khoa CNTT, SGU**. mở web là xem được tin và bấm sang bài gốc; thử một khoa trước rồi mới mở rộng.

## v1 có gì?

- một trang bảng tin, ưu tiên điện thoại, có phân trang để xem lịch sử.
- mỗi mục có tiêu đề/nhãn trích dẫn trung thực, tên nguồn, thời gian và link gốc.
- trộn các nguồn, xếp theo ngày đăng mới → cũ; không gom hết một Page trước Page khác.
- bộ lấy tin định kỳ, chống trùng, nhận biết nội dung sửa và giữ dữ liệu khi nguồn lỗi.
- trạng thái cập nhật từng nguồn; ghi rõ đây là dự án độc lập.
- bổ sung theo yêu cầu mới: giao diện gọn có chất portfolio và nút tích hợp Telegram. đề xuất nút mở kênh chung + BE gửi tin mới; hành vi này và luồng outbox xem [mô hình](07_ARCHITECTURE.md), chưa phải bot đã triển khai.

**5 bài là nhóm kiểm tra Facebook, không giới hạn tổng bài trong DB hoặc số tin có thể xem trên web.** kho giữ mọi bài hợp lệ thu được và lịch sử chỉnh sửa; không hứa đã sao lưu toàn bộ Facebook từ trước tới nay.

## chưa làm ở v1

đăng nhập/đăng ký, giao diện quản trị, AI phân loại/tóm tắt, OCR ảnh/PDF, web push, thông báo cá nhân hóa từng người, mở nhiều khoa. Telegram cơ bản là bổ sung mới cho v1; không đồng nghĩa xây đầy đủ hệ thống subscriber/tài khoản.

## quy tắc nội dung và thời gian

| tình huống | yêu cầu |
| --- | --- |
| có ngày đăng nguồn | giữ ngày gốc; lưu thời gian chuẩn, hiển thị giờ Việt Nam; sửa bài/crawl lại không đẩy ngày lên hiện tại |
| không có ngày đăng | giữ `published_at` trống, lưu riêng ngày phát hiện; không giả làm ngày nguồn đăng. vị trí hiển thị cụ thể giải quyết tại `T-02` |
| Facebook không có tiêu đề | dùng dòng đầu caption làm nhãn trích dẫn; thiếu caption dùng nhãn trung tính và link gốc |
| bài ảnh/video | giữ link/metadata có được; không tự bịa chữ trong ảnh; ghi rõ caption chưa đọc được |
| cùng bài được crawl lại | không tạo tin trùng; nội dung thay đổi thì cập nhật và lưu phiên bản |
| nhiều nguồn đăng cùng sự kiện | giữ xuất xứ riêng; chưa tự gộp bằng AI |
| bài không còn trong lần lấy sau | không tự xóa hoặc kết luận nguồn đã gỡ |

DB lưu nội dung mà công cụ đọc được để xử lý/đối chiếu. giao diện v1 chỉ cần thông tin nhận biết và link nguồn; không tự công khai toàn bộ dữ liệu thô, danh sách cá nhân hoặc tệp đính kèm.

## trạng thái giao diện phải có

đang tải; có tin; chưa có tin; tải thất bại có thể thử lại; nguồn cập nhật chậm nhưng tin cũ còn xem được. dùng ngày đăng để xếp tin đã có ngày; thiếu ngày là trường hợp riêng cần đặc tả trước khi làm API/FE.

## điều kiện sản phẩm dùng thử được

tin không trùng, ngày không bị đổi theo lúc crawl, link gốc mở đúng, lịch sử còn truy cập được, một nguồn lỗi không làm trắng bảng tin. chưa được quảng bá “không bỏ sót” hoặc “99% đầy đủ” chỉ từ số test code đã qua.
