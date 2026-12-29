# prompt thiết kế giao diện bằng Stitch

**trạng thái:** prompt tham khảo lịch sử cho mẫu một khoa, chưa phải giao diện đã code. D-22 đã bổ sung chọn khoa và admin quản lý nguồn; các dòng cấm bộ chọn/Admin trong prompt cũ không còn là yêu cầu hiện hành. trước khi dùng lại cần cập nhật theo [thiết kế hiện hành](02_DESIGN_IDEA.md) và [phạm vi v1](../docs/01_PRODUCT.md); không dùng nguyên khối cũ để bỏ mất các thay đổi mới. HTML/ảnh gốc vẫn giữ nguyên làm đầu vào.

cập nhật: đã có [HTML Stitch](../code.html) và [ảnh desktop](../screen.png), đã đọc/xem; cần chuyển thành React/CSS build ở M06. mẫu anh cung cấp dùng xanh blue thay teal của prompt cũ, giữ làm đầu vào thay vì áp lại màu theo prompt. cần thêm CTA Telegram; chưa kiểm chứng mọi trạng thái hoặc chạy script trang.

```text
Bạn là một Senior Product Designer. Hãy thiết kế giao diện web độ hoàn thiện cao cho dự án LatestEventSchool, tên hiển thị đề xuất “Bảng tin SGU”, dành cho sinh viên khoa Công nghệ Thông tin, Trường Đại học Sài Gòn.

MỤC TIÊU
Sinh viên mở web, nhìn thấy thông báo trường/khoa mới nhất, nhận biết nguồn và ngày đăng, rồi mở bài gốc. Đây là một bảng tin sử dụng hằng ngày. Thiết kế thân thiện, tinh tế, có cá tính học đường hiện đại, dễ dùng trên điện` thoại. Toàn bộ chữ giao diện bằng tiếng Việt tự nhiên, đúng dấu.

PHONG CÁCH
Chọn phong cách editorial kết hợp ứng dụng đọc tin: sáng, thoáng vừa đủ, phân cấp chữ rõ, đường kẻ mảnh và chi tiết chỉn chu. Nền #F8FAFC, bề mặt trắng #FFFFFF, chữ chính #0F172A, chữ phụ #475569, đường viền #E2E8F0. Dùng một màu nhấn xanh teal #0F766E cho liên kết chính, trạng thái tương tác và phân trang đang chọn. Font Geist hỗ trợ đầy đủ tiếng Việt, fallback Noto Sans. Chữ nội dung 16px, metadata tối thiểu 14px; tiêu đề trang khoảng 28–32px. Bo góc 12–16px, bóng rất nhẹ khi cần phân lớp.

BỐ CỤC DESKTOP
Khung nội dung tối đa khoảng 1120px. Header gọn: biểu tượng thông báo tối giản + “Bảng tin SGU”, dòng nhỏ “Khoa Công nghệ Thông tin”, thời điểm kiểm tra nguồn gần nhất. Không dùng logo/con dấu giả danh trường.
Phần mở đầu ngắn, căn trái: “Thông báo mới nhất” và “Tin trường, tin khoa — xem nhanh tại một nơi.” Có một CTA “Nhận tin qua Telegram” mở kênh nhận tin; không đặt chức năng gửi hàng loạt không bảo vệ trên web. Bảng tin phải xuất hiện sớm, không có hero quảng cáo chiếm màn hình.
Bên dưới chia cột bất đối xứng: danh sách tin chiếm khoảng 3/4, cột phụ nhỏ ghi các nguồn đang theo dõi và lần kiểm tra thành công gần nhất. Cột phụ chỉ cung cấp thông tin, không phải bộ lọc.

DANH SÁCH THÔNG BÁO
Dùng các hàng tin xếp dọc trên một bề mặt sáng, ngăn bằng đường kẻ tinh tế. Mỗi hàng có tên nguồn, loại nguồn “Website” hoặc “Facebook”, ngày giờ đăng gốc, tiêu đề 1–2 dòng và hành động “Mở bài gốc” với biểu tượng mở liên kết ngoài. Tiêu đề là điểm nhìn chính; không cần chép toàn văn caption. Bài có ảnh nhưng thiếu chữ dùng nhãn trung tính “Bài đăng có hình ảnh — mở nguồn để xem”, không tạo nội dung thay thế.
Trộn các nguồn theo ngày đăng giảm dần. Phân biệt ngày đăng bài với thời điểm kiểm tra nguồn. Cuối danh sách có “Trang trước”, số trang và “Trang sau”; số bài không bị giới hạn tổng cộng ở 5. Dùng khoảng 8 tin minh họa để thấy nhịp danh sách và phân trang.

MOBILE
Tạo bản 390px: một cột, header thu gọn, danh sách giữ đủ tên nguồn/ngày/tiêu đề/link. Thông tin nguồn chuyển xuống dưới danh sách, không chắn tin đầu. Nút/vùng chạm ít nhất 44px, không tràn ngang, không cắt dấu tiếng Việt. Không thêm menu hamburger khi không có mục điều hướng cần thiết.

NỘI DUNG MẪU
Dùng thông báo minh họa về lịch sinh hoạt công dân, đăng ký học phần, học bổng và hoạt động tình nguyện. Nguồn gồm Website khoa CNTT, Phòng CTSV, Page trường và Page Tuổi trẻ khoa CNTT. Đây là dữ liệu minh họa thiết kế, không khẳng định các thông báo này đang có thật. Không bịa số lượng người dùng, thống kê thành tích hay cam kết lấy đủ 100% thông báo.

TRẠNG THÁI VÀ TƯƠNG TÁC
Thiết kế thêm các biến thể: skeleton đang tải; chưa có thông báo; lỗi tải với nút “Thử lại”; một nguồn cập nhật chậm nhưng tin đã lưu vẫn hiển thị. Trạng thái chậm dùng lời dễ hiểu, không đưa mã lỗi API/crawler lên giao diện sinh viên. Có hover, focus bàn phím và pressed rõ; chuyển động nhẹ 150–200ms, tôn trọng reduced motion, không nhấp nháy/lặp vô hạn trên nội dung. Màu chữ tương phản tốt; trạng thái có chữ/icon để không chỉ dựa vào màu.

GIỚI HẠN PHẠM VI
Không thêm đăng nhập, Admin, tìm kiếm, bộ lọc, AI, chatbot, bookmark, web push/cá nhân hóa thông báo, chọn nhiều khoa hoặc công tắc giao diện. CTA mở kênh Telegram là ngoại lệ đã được bổ sung. Không làm dashboard biểu đồ/KPI, không chia thành lưới ba thẻ bằng nhau, không gradient neon, ảnh stock trang trí lớn, emoji hoặc hiệu ứng làm rối việc đọc tin. Không đưa cơ chế “lấy 5 bài mỗi giờ” vào giao diện người dùng.

Footer gọn: “Dự án độc lập dành cho sinh viên CNTT SGU. Nội dung tham khảo từ nguồn được dẫn; vui lòng xem bài gốc.”

ĐẦU RA
Thiết kế đồng bộ bản desktop 1440px và mobile 390px của cùng một trang, kèm các biến thể trạng thái. Giữ phân cấp bố cục, typography và component đủ rõ để chuyển sang code thực tế. Ưu tiên sự đẹp mắt đến từ chữ, khoảng cách và chất lượng chi tiết thay vì thêm tính năng.
```
