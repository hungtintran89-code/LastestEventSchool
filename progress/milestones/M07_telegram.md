# M07 — Telegram và outbox bền

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M05](M05_sync-jobs.md), [M06](M06_frontend.md).

backend notification/outbox và CTA FE; không làm tài khoản/subscriber cá nhân.

## task

- **M07-T01:** chốt hành vi CTA, channel/chat, mốc bật gửi và cung cấp secret an toàn.
- **M07-T02:** ghi outbox cùng transaction, dispatcher claim/retry và message status.
- **M07-T03:** test không spam lịch sử, token redaction, timeout không chắc và idempotence.
- **M07-T04:** nối CTA và kiểm chứng test message tới đích được phép.

## demo / điều kiện hoàn thành

một bài mới tạo yêu cầu gửi; import lịch sử không spam; CTA mở đích đúng; sender không lộ token.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

Telegram giả lập: timeout/429/4xx, lease/retry, duplicate/uncertain; live gửi test chỉ tới đích được cho phép.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

đích nhận/template có cấu hình; đổi idempotency/event key phải giữ tương thích dữ liệu đã gửi.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

