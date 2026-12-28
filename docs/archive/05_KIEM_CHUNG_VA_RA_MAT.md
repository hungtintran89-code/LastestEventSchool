> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Kế hoạch kiểm chứng và ra mắt (Bản sườn v1 → v2)

**Mục đích:** dựng nhanh **bản sườn v1 siêu gọn chạy thật** (1 trang web công khai không đăng nhập, không AI), kiểm chứng độ ổn định bộ thu thập và phản ứng thực tế của sinh viên CNTT trước khi mở rộng sang v2 (Auth, Admin, bộ lọc, UI) và v3 (AI).

## 1. Lộ trình 3 chặng gọn

| Chặng | Mục tiêu chính | Đầu ra cụ thể |
| --- | --- | --- |
| **Chặng 1 — Dựng & Deploy v1** | Xây 1 trang web công khai hiển thị thông báo mới nhất → cũ nhất + 1 link gốc + bộ thu thập tự động cho Khoa CNTT & CTSV | Web deploy chạy thật, đạt đủ checklist nghiệm thu ở [Phạm vi MVP](03_PHAM_VI_MVP.md) |
| **Chặng 2 — Thử kín bản sườn v1** | Gửi link trực tiếp cho **20–40 sinh viên CNTT** mở xem tự do (không cần đăng ký) trong **2–4 tuần** | Đo lượt xem, lượt bấm mở link gốc, độ ổn định nguồn và lấy góp ý thật cho v2 |
| **Chặng 3 — Lên v2/v3 theo đúng nhu cầu** | Ưu tiên làm những tính năng người dùng cần nhất trước (Auth & Admin nhập tin Facebook, tìm kiếm/lọc, UI đẹp, rồi mới tới AI) | Bản nâng cấp giải quyết đúng nỗi đau đã kiểm chứng |

## 2. Những câu hỏi cần kiểm chứng khi chạy thử bản sườn v1

| Câu hỏi | Cách kiểm tra | Dấu hiệu cần điều chỉnh |
| --- | --- | --- |
| Bộ thu thập nguồn có chạy bền qua nhiều tuần không? | Theo dõi log quét hằng ngày của Khoa CNTT và CTSV | Thường xuyên lỗi parse HTML, timeout kéo dài hoặc sinh tin trùng |
| Thứ tự mới nhất → cũ nhất có dễ nhìn và chính xác không? | Kiểm tra trực tiếp trên điện thoại cùng nhóm sinh viên thử | Tin mới bị chìm xuống dưới hoặc sai thời gian hiển thị |
| Sinh viên mở link vào có thực sự bấm đọc bài gốc và quay lại không? | Theo dõi lượt truy cập và lượt bấm link gốc qua nhiều đợt tin | Mở xem 1 lần rồi quên luôn → cần cân nhắc kênh báo tin mới hoặc bộ lọc ở v2 |
| Thứ gì sinh viên kêu thiếu nhiều nhất ở v1? | Hỏi trực tiếp sau 2 tuần dùng thử (thiếu tìm kiếm/lọc nguồn? thiếu tin Facebook? thiếu nhận diện ĐRL? thiếu thông báo đẩy?) | Dựa trên câu trả lời thật để sắp thứ tự ưu tiên cho v2 và v3 |

## 3. Bộ chỉ số tối giản cho giai đoạn thử v1

Vì v1 chưa có tài khoản người dùng, chỉ cần đo 4 chỉ số cực gọn (không xâm phạm quyền riêng tư):

1. **Lượt truy cập bảng tin theo tuần** (trên điện thoại và máy tính).
2. **Lượt bấm mở bài viết gốc** (đo mức độ hữu ích thực sự của danh sách tin).
3. **Độ ổn định bộ thu thập:** tỷ lệ lượt quét thành công và số lần gặp lỗi/timeout của từng nguồn.
4. **Chất lượng danh sách:** số lỗi tin trùng, link hỏng hoặc lệch thứ tự thời gian phát hiện được.

## 4. Điều kiện chuyển sang v2

Chuyển sang xây v2 (Đăng nhập/Đăng ký, Khu quản trị thêm tin Facebook, tìm kiếm/lọc cơ bản, nâng cấp giao diện) khi v1 đạt:
- Bộ thu thập 2 nguồn web ưu tiên chạy ổn định liên tục, không trùng lặp rác.
- Link bài viết gốc mở đúng và trang tải nhanh trên điện thoại.
- Có phản hồi rõ ràng từ nhóm sinh viên dùng thử về những tính năng cần ưu tiên bổ sung ở v2.
