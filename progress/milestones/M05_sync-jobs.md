# M05 — đồng bộ, đọc bù, lịch và Redis

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M03](M03_read-api.md), [M04](M04_collectors.md).

backend ingestion/scheduling/cache và DB state; không phát tin thật.

## task

- **M05-T01:** làm sync engine với K0 và đọc nhóm tiếp, giữ mọi bài nhận được.
- **M05-T02:** thêm hourly/ShedLock và trạng thái chưa hoàn tất/recovery.
- **M05-T03:** thêm Redis cache TTL/fail-open/invalidate sau commit.
- **M05-T04:** test 0/2/7 bài, dư batch, lỗi giữa chừng, chạy chồng và restart.

## demo / điều kiện hoàn thành

mẫu có 7 bài mới được lưu đủ; nhận 6 giữ 6; mỗi giờ chạy không chồng; restart tiếp tục được.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

K0 cố định, mọi bài hợp lệ được lưu, cache mất vẫn đọc DB, job crash/retry/cursor/budget/đọc bù.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

ngân sách/TTL là cấu hình; đổi semantics checkpoint/khóa phải có migration và recovery test.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

