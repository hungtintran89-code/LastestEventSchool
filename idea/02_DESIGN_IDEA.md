# 02 — ý tưởng thiết kế

bản đọc nhanh; quy tắc hiện hành xem [sản phẩm](../docs/01_PRODUCT.md), luồng dữ liệu xem [workflow](../docs/02_WORKFLOW.md).

đã soạn [prompt Stitch](07_STITCH_UI_PROMPT.md) để thử hướng giao diện. màu sắc/tên hiển thị trong prompt là đề xuất thiết kế, chưa thay thế quyết định sản phẩm.

**một màn hình chính:** tên dự án, bộ chọn khoa có sẵn theo D-22, trạng thái cập nhật và bảng tin chung + khoa đã chọn. bản đầu thí điểm CNTT; khoa/nguồn do admin cấu hình, không có nút sinh viên thêm Page.

## đề xuất UX theo nguồn chung/khoa — D-23

anh đã xác nhận Facebook khoa là Page công khai. nguồn chung gồm ba website Thông tin Đào tạo/Phòng Đào tạo/CTSV và Page trường; sinh viên không phải chọn lại từng nguồn này.

1. lần đầu: mở được tin toàn trường ngay, trên đầu danh sách có “Chọn khoa để xem thêm tin của khoa”. không bắt đăng nhập hoặc mở hộp thoại chặn đọc.
2. chọn khoa: đề xuất nhớ lựa chọn trên trình duyệt, cho đổi khoa ngay tại đầu trang. mặc định “Tất cả” là tin chung + khoa đã chọn, trộn ngày mới → cũ.
3. đề xuất ba chế độ rõ nghĩa: **Tất cả / Toàn trường / Khoa CNTT** (nhãn cuối đổi theo khoa đã chọn). chưa chọn khoa thì vẫn đọc được toàn trường, mục khoa nhắc chọn; không vô tình hiện tin mọi khoa.
4. mỗi thẻ có nhãn **Toàn trường** hoặc **Khoa CNTT**, tên nguồn cụ thể, loại nguồn, ngày và trích đoạn + link gốc. không dựng hai danh sách dài lặp tin chung ở đầu mọi trang.
5. trạng thái phân biệt: khoa chưa được admin kết nối nguồn; đã kết nối nhưng chưa có bài; nguồn đang chậm/lỗi. không biến lỗi thành “không có thông báo”. nguồn lỗi giữ tin cũ và báo cập nhật chậm bằng lời dễ hiểu.
6. trên mobile một cột, bộ chọn khoa/chế độ ở trên danh sách; nguồn chi tiết thu gọn trong “Nguồn tin” để ưu tiên đọc. desktop giữ kiểu thẻ xanh của mẫu; sidebar thể hiện nguồn chung và nguồn khoa, không cần người dùng thao tác cấu hình.

admin có cấu hình nguồn chung một lần và danh sách khoa → Page riêng; nguồn mới chỉ bật khi lấy thử được. các lựa chọn UX trên là đề xuất, chưa được code/chốt toàn bộ; API common-only và faculty-only phải được bổ sung đúng trước khi làm tab, không lọc các trang dữ liệu ở client rồi coi là đầy đủ.

**bố cục đề xuất hiện hành:** giữ màu xanh blue/nền xanh nhạt của mẫu Stitch anh cung cấp. desktop có khối thẻ tin hai cột và sidebar phải liệt kê các nguồn thuộc lựa chọn hiện tại, trạng thái/lần lấy thành công gần nhất. mobile về một cột, bộ chọn khoa nằm phía trên bảng tin; thông tin nguồn thu gọn. đây là mục tiêu M06, FE hiện chạy mới là khung + kiểm tra health, chưa hiển thị bảng tin thật.

ảnh Stitch là mock một khoa, chưa có bộ chọn khoa/admin và dùng tin minh họa. em đề xuất bổ sung bộ chọn khoa trên đầu danh sách, đổi phân trang số trong ảnh thành “Xem thêm tin cũ” theo API cursor hiện có, không giả tổng số trang hoặc chỉ giữ 5 bài. trang admin riêng có đăng nhập, quản lý khoa/Page/nguồn và trạng thái lấy tin; không đặt quyền ghi lên màn hình sinh viên.

yêu cầu mới: giao diện đơn giản có chất portfolio, có nút tích hợp Telegram; đề xuất CTA “Nhận tin qua Telegram” mở kênh chung. đã nhận/đọc [Stitch HTML](../code.html) và xem [ảnh](../screen.png); chuyển sang component/build ở M06. xem [đầu vào thiết kế](../frontend/design/README.md), không chạy nguyên CDN/script làm production.

## một mục tin

**tiêu đề dễ đọc**  
nguồn: khoa CNTT / CTSV / trường · thời gian đăng, giờ Việt Nam  
**mở bài gốc ↗**

nếu bài Facebook không có tiêu đề, dùng dòng đầu caption làm nhãn xem trước và ghi rõ là trích nội dung. thiếu caption thì ghi “bài có media — xem nguồn”; không tự đặt nội dung thông báo.

## các quy tắc cần giữ

- sắp xếp toàn bộ danh sách theo thời gian đăng giảm dần; không gom hết một Page trước rồi mới tới Page khác.
- không lấy ngày crawl hay ngày sự kiện trong nội dung thay ngày đăng.
- bài ghim cũ vẫn giữ vị trí theo ngày đăng khi đưa vào bảng tin tổng hợp.
- nguồn đang lỗi: giữ tin cũ và hiện lần cập nhật thành công gần nhất.
- bài cùng nguồn: chống trùng bằng ID/URL chuẩn. bài nhiều nguồn nói cùng sự kiện vẫn giữ xuất xứ riêng.
- nội dung lấy từ ngoài luôn là dữ liệu; khi làm FE phải escape/sanitize, không chèn HTML thô.

## cách triển khai giao diện

danh sách gọn, chữ rõ, tương phản tốt, nút mở nguồn dễ bấm trên điện thoại. D-22 đã bổ sung chọn khoa; bộ lọc chủ đề/AI, tài khoản sinh viên và thông báo cá nhân hóa chưa nằm trong phần đã chốt. Telegram chỉ hiện CTA khi có cấu hình thật; thiếu caption/PDF chỉ giữ link phải có nhãn trung thực, ngày-only không bịa giờ.

**nguồn đã lấy mẫu M04:** Page trường SGU, Page Tuổi trẻ khoa CNTT, website FIT và CTSV. danh mục chung mục tiêu theo D-23 là Page trường + CTSV + website Phòng Đào tạo + cổng Thông tin Đào tạo; hai nguồn Đào tạo chưa có adapter được nghiệm thu. FIT giữ là nguồn thử nghiệm/bổ sung tùy cấu hình admin, không mặc định coi là tin chung. chưa seed/gắn nguồn thật trong DB. xem [sản phẩm](../docs/01_PRODUCT.md).
