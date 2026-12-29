# M05 — đầu vào anh đã chốt

- đăng nhập admin bằng tài khoản riêng của anh, username/password + session cookie; không mở đăng ký công khai. không yêu cầu anh dán password trong chat, không có mật khẩu mặc định dùng chung. thông tin bootstrap được tạo/lưu riêng cục bộ, chỉ cấu hình hash vào ứng dụng.
- được phép live smoke 2 Page SGU/CNTT đã xác nhận + CTSV, ghi DB **thử nghiệm cô lập**. FIT giữ nguồn thử riêng; hai website Đào tạo ở trạng thái chưa hỗ trợ đến khi có adapter được xác minh. không bịa dữ liệu hoặc tự bật các nguồn này.
- Page khoa là Page Facebook công khai, không Group, không cookie/tài khoản Facebook cá nhân. admin mới thêm khoa/nguồn; người dùng chỉ chọn khoa (D-22/D-23).
- làm toàn M05 theo task và gate, review/Defender/audit trước thực thi mới, test thật trong Docker giới hạn quyền/tài nguyên; không deploy public, Telegram hoặc tự làm M06.

quyết định kỹ thuật triển khai do em chọn và ghi riêng ở [thiết kế M05](../docs/11_M05_IMPLEMENTATION.md); không ghi thành lựa chọn anh đã nói. scheduler có code và test nhưng mặc định tắt; live acceptance chạy thủ công có giới hạn, không để polling chạy ngầm sau thử nghiệm.
