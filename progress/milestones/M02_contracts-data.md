# M02 — hợp đồng dữ liệu và schema

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M01](M01_foundation.md).

contracts/, backend migration/model/repository; chưa bật lịch hay gửi tin.

## task

- **M02-T01:** chốt DTO, API phân trang/thứ tự/thiếu ngày và SourceAdapter.
- **M02-T02:** tạo schema Flyway gồm lịch sử, run/checkpoint và outbox.
- **M02-T03:** viết fixtures và test migration/unique/contract.
- **M02-T04:** đóng các quyết định liên quan T-02 và chính sách import không spam.

## demo / điều kiện hoàn thành

PostgreSQL sạch migrate lên schema đúng, fixtures hợp lệ, DTO/API và SourceAdapter có contract review được.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

Flyway trên DB thật, unique/index/transaction, contract fixtures và serialization.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

đóng contract v1; thêm field tương thích được. đổi kiểu/xóa field cần ghi impact và cập nhật consumers.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

