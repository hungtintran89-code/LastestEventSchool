# 05 — checklist để đi từ hồ sơ tới sản phẩm

**cách dùng:** làm theo thứ tự phụ thuộc. chỉ đánh dấu khi có đầu ra và kiểm chứng; không đánh dấu thay cho kế hoạch. tham chiếu `T-*` tại [sổ quyết định](06_DECISIONS.md).

tiến độ task duy nhất chuyển sang [progress/STATUS](../progress/STATUS.md), kế hoạch thực hiện ở [roadmap](08_MILESTONES.md). bảng `I-*` dưới đây giữ làm danh mục yêu cầu nghiệm thu, không phải bảng trạng thái thứ hai.

## những gì đã có

- [x] ý tưởng cho khoa CNTT SGU và phạm vi v1 được ghi rõ.
- [x] workflow hiện hành, sổ quyết định và danh sách thiếu được tổ chức lại.
- [x] collector Facebook thử nghiệm, xuất JSON/Markdown và giữ kho lịch sử.
- [x] bằng chứng gần nhất: [49 test offline](../experiments/facebook_offline_test_report.json), [kiểm tra chéo đầu ra](../experiments/facebook_validation_report.json), [báo cáo lấy tin](../experiments/facebook_fetch_report.json). đây là bằng chứng từng lượt, không chứng minh độ bao phủ 99%.

## các bước còn phải làm

| mã | công việc | được coi là hoàn thành khi |
| --- | --- | --- |
| I-01 | sửa collector khớp workflow mới | 5 là nhóm đối chiếu; mọi bài hợp lệ nhận được đều được lưu, kể cả bài dư; cả nhóm mới thì tự đọc tiếp, giữ `K0` trước lượt; có budget và cờ cần đọc bù |
| I-02 | hoàn thiện T-01/T-02 | có stack/phiên bản/lệnh local, schema/migration/index và API/FE đủ chi tiết, xử lý thiếu ngày rõ ràng |
| I-03 | hoàn thiện T-03/T-04 | chính sách job/đọc bù có thông số, source adapter được xác minh bằng mẫu nguồn và tình huống lỗi |
| I-04 | xây kho DB + nhập dữ liệu thử | nhập toàn bộ bài trong archive có metadata, chống trùng theo khóa ổn định; chạy lại không sinh trùng/mất lịch sử |
| I-05 | tích hợp worker + lịch | job theo nguồn, khóa chống chồng, giữ kết quả khi lỗi, chạy mỗi giờ và phục hồi sau gián đoạn đã được thử |
| I-06 | xây API + FE | bảng tin công khai đúng thứ tự, phân trang lịch sử, mở đúng link, trạng thái tải/rỗng/lỗi/chậm nguồn rõ ràng |
| I-07 | hoàn thiện T-05 và deploy thử | có cấu hình, health check, log/cảnh báo, backup/restore đã thử và rollback; không lộ secret |
| I-08 | hoàn thiện T-06, đối chiếu nhiều ngày | có tập bài đối chiếu, số lấy được/bỏ sót/sai caption, độ trễ và kết quả lỗi thật; điều kiện bật nguồn public được ghi lại |
| I-09 | ra mắt dùng thử | checklist nghiệm thu đạt, phạm vi nguồn/giới hạn công khai, có cách phát hiện và xử lý nguồn hỏng |
| I-10 | Telegram cơ bản | chốt CTA/đích nhận; outbox bền, không spam lịch sử, không lộ token; test lỗi/timeout/khả năng gửi trùng; không public endpoint gửi cho khách |

**ánh xạ yêu cầu sang milestone:** I-01 → M04/M05; I-02 → M01/M02; I-03 → M04/M05; I-04 → M02/M03; I-05 → M05; I-06 → M03/M06; I-07 → M08; I-08/I-09 → M09; I-10 → M07. CI sớm không có nghĩa auto-merge mọi PR. xem [cây thư mục và pipeline](07_ARCHITECTURE.md).

I-01 có thể làm trước trong công cụ hiện có; I-04 trở đi phụ thuộc thiết kế tương ứng. chưa cần Auth/Admin/AI để hoàn thành các bước này.

## bộ tình huống bắt buộc khi sửa I-01

| tình huống | kết quả cần kiểm tra |
| --- | --- |
| không có bài mới | không tạo thêm bản ghi; kiểm tra caption sửa vẫn hoạt động |
| 1–2 bài mới | thêm đúng số ID chưa có; kho cũ còn nguyên |
| 7 bài mới giữa hai lượt | đọc nhiều nhóm, giữ đủ 7 bài trong mẫu kiểm thử; không dừng ở 5 |
| API trả 6 bài cho yêu cầu 5 | xử lý/lưu cả 6 hợp lệ; không mất bài ở ranh giới nhóm/cursor |
| bài cũ ngoài top 5 xuất hiện lại | nhận ra trong toàn kho, không đăng trùng |
| insert nhóm đầu rồi kiểm tra tiếp | ID mới trong lượt không bị coi là thuộc `K0`; không dừng sớm |
| bài sửa, caption rỗng/cắt ngắn | có phiên bản; dữ liệu rỗng không phá bản trước mà không ghi dấu vết |
| lỗi ở batch sau hoặc chạm budget | phần đã lấy không mất; chưa hoàn tất được đánh dấu, không giả thành “đã đủ” |
| pin/đảo thứ tự/cursor lặp | đúng thứ tự xuất; không vòng lặp vô hạn, có cảnh báo phạm vi kiểm tra |
| job chạy lại/chạy chồng | unique/khóa job ngăn bản ghi trùng và không hỏng dữ liệu |

## khi nào hồ sơ đủ để giao triển khai không phải hỏi lại?

- [ ] T-01 đến T-06 đã có câu trả lời cụ thể, không chỉ tên chủ đề.
- [ ] mỗi thành phần có đầu vào/đầu ra, cấu hình, lệnh chạy và tiêu chí nghiệm thu.
- [ ] đặc tả, cấu hình và runbook không mâu thuẫn; mọi khác biệt với mã có task.
- [ ] dữ liệu mẫu/test, thông tin môi trường cần thiết và cách cấp secret được chỉ rõ.
- [ ] một người khác chạy theo tài liệu từ môi trường sạch tới kiểm tra kết quả thành công.

quyền truy cập, token hoặc tài khoản dịch vụ sau này có thể vẫn phải được cấp qua kênh an toàn. mục tiêu là không hỏi lại yêu cầu/thiết kế đã ghi, không phải ghi secret vào hồ sơ hoặc giả định đã có quyền truy cập.
