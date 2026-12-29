# 01 — ý tưởng dự án đã cập nhật

**LatestEventSchool:** website bảng tin SGU dành cho sinh viên khoa CNTT. khởi đầu 1–2 người dùng, giao diện đơn giản có chất portfolio; sau có thể mở công khai và thêm khoa khi đã đo được vận hành.

## người dùng làm gì?

1. mở web, xem tin trường/khoa theo ngày đăng mới → cũ.
2. nhận biết qua tiêu đề/nhãn trích dẫn, nguồn, ngày đăng và mở bài gốc.
3. xem tin cũ bằng phân trang; không giới hạn tổng cộng 5 bài.
4. có nút tích hợp Telegram. **em đề xuất** nút “Nhận tin qua Telegram” mở một kênh chung; backend gửi tin mới vào kênh. đây là cách thực hiện đề xuất, chưa phải kênh đã tạo hay bot đã chạy.

web giữ gọn như portfolio nhưng phần thông báo là nội dung chính; không biến thành trang giới thiệu có hero quá lớn che bảng tin.

## hệ thống hoạt động thế nào?

nguồn website/Facebook công khai → lịch lấy mỗi giờ → nhóm 5 để đối chiếu toàn kho → lưu mọi bài hợp lệ nhận được, đọc tiếp khi nhóm đều mới → cập nhật bài sửa, chống trùng ID → DB → API → bảng tin.

với Telegram đề xuất: sau khi DB ghi bài mới thành công, bộ gửi xử lý yêu cầu trong outbox. không gửi toàn bộ lịch sử lúc nhập dữ liệu cũ. nút trên web không được chứa bot token hoặc cho khách bất kỳ gọi lệnh gửi hàng loạt.

**5 là nhóm kiểm tra, không phải giới hạn lưu.** nguồn lỗi vẫn giữ tin cũ; không coi cảnh báo API là virus hoặc bằng chứng đã lấy đủ. chưa cam kết không bỏ sót/99% đầy đủ.

## phạm vi

- dùng ngay: bảng tin công khai, nguồn/link/ngày, lịch sử, trạng thái nguồn và tích hợp Telegram cơ bản theo đề xuất trên.
- để sau: tài khoản sinh viên, CMS đầy đủ, AI, OCR, gửi thông báo cá nhân hóa và hạ tầng phân tán. D-22 bổ sung admin quản lý khoa/nguồn và người dùng chọn khoa để theo dõi; thay luồng sinh viên tự thêm Page của D-21, chưa phải chức năng đã code.
- DB giữ nội dung đọc được để xử lý/đối chiếu; giao diện chủ yếu thông tin nhận biết và link gốc.

## cách xây đề xuất

React/TypeScript/Vite + Tailwind cho FE; Java Spring Boot cho BE; PostgreSQL/JPA/Flyway cho dữ liệu; ưu tiên crawler Java có đối chứng Python; Redis cache; Docker Compose/GitHub Actions cho Ops. tách thư mục trách nhiệm, lúc đầu chưa cần nhiều service.

ngân sách thuê dịch vụ **0đ**. ưu tiên tận dụng máy/server sẵn có; nếu chưa có nơi chạy liên tục thì chưa bảo đảm lấy tin mỗi giờ khi máy tắt. không hứa gói free chịu mọi mức tải hoặc mở công khai là tự động scale vô hạn.

**đã có:** UI foundation, Spring Boot REST đọc/import, PostgreSQL/Flyway/JPA, collector Python baseline và adapter Java M04 có test/mẫu riêng. **chưa có:** UI bảng tin Stitch hoàn chỉnh, sync DB/lịch hourly/đọc bù, Telegram và deploy thật. lộ trình ở [milestone](../docs/08_MILESTONES.md), gate và bước tiếp tục tại [STATUS](../progress/STATUS.md); không coi demo lấy bài là sản phẩm đã vận hành ổn định.

đọc [tech stack](../docs/03_TECHNICAL_PLAN.md), [sơ đồ/cây thư mục](../docs/07_ARCHITECTURE.md), [workflow](../docs/02_WORKFLOW.md) và [checklist](../docs/05_IMPLEMENTATION_CHECKLIST.md) để đi tiếp.
