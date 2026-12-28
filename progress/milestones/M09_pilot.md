# M09 — chạy thử thật và nghiệm thu v1

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M07](M07_telegram.md), [M08](M08_deployment.md).

đo dữ liệu/độ trễ/độ ổn định với 1–2 người dùng; chưa mở rộng tính năng.

## task

- **M09-T01:** chốt tiêu chí/tập link đối chiếu và đo latency theo nguồn.
- **M09-T02:** theo dõi bài mới thật và ghi sai sót qua nhiều ngày.
- **M09-T03:** sửa lỗi theo ownership và chạy lại regression liên quan.
- **M09-T04:** ghi release notes, giới hạn, kết quả nghiệm thu và bàn giao v1.

## demo / điều kiện hoàn thành

có báo cáo đối chiếu nguồn, tin mới/caption/link, job và phục hồi; quyết định có đủ điều kiện public hay chưa.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

tests/live/ + regression; theo dõi ít nhất 7–14 ngày, kéo dài nếu chưa có đủ bài mới để đối chiếu.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

lỗi sản phẩm quay về milestone sở hữu hoặc follow-up; đóng v1 chỉ khi bằng chứng đạt, không đổi tên lỗi thành hạn chế để đánh dấu xong.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

