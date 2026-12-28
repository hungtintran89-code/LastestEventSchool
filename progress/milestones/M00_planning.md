# M00 — hồ sơ, cây thư mục và bàn giao

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: không có.

progress/, tests/ci/, cấu trúc module và tài liệu; không triển khai ứng dụng.

## task

- **M00-T01:** rà hồ sơ và ghi nhận thiết kế Stitch.
- **M00-T02:** tạo cây thư mục và quy tắc sở hữu test.
- **M00-T03:** tạo state, status và hướng dẫn chuyển conversation.
- **M00-T04:** kiểm chứng kế hoạch và CI cấu trúc.

## demo / điều kiện hoàn thành

conversation mới đọc STATUS và xác định đúng task kế tiếp; chạy kiểm tra cấu trúc offline.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

kiểm tra DAG, ID task, bằng chứng, trạng thái, đường dẫn và policy CI.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

được sửa kế hoạch khi chưa triển khai; giữ ID task và lịch sử thay đổi.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

