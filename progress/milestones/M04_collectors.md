# M04 — adapter nguồn và port crawler

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M02](M02_contracts-data.md).

crawler/ và fixture sạch; không ghi DB hoặc gọi Telegram từ adapter.

## task

- **M04-T01:** rà baseline Python và trích fixtures sạch, không chuyển secret.
- **M04-T02:** port Facebook HTTP/parser sang Java theo contract, giữ bài dư.
- **M04-T03:** xác minh và làm adapter website CNTT/CTSV bằng mẫu thực.
- **M04-T04:** đối chứng offline, review/scan và live smoke giới hạn; quyết định Java hay fallback Python có sửa hợp đồng.

## demo / điều kiện hoàn thành

Java đọc fixtures giống baseline Python và trả toàn bộ batch/cursor/warnings; live smoke chỉ sau review an toàn.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

M04 đóng phạm vi adapter/đối chứng, không tự chứng nhận nguồn Facebook production-ready. nếu live bị chặn, phải lưu kết quả và quyết định adapter/fallback rõ ràng, giữ B-03; chỉ đóng mốc khi các đầu ra offline và phương án dùng tiếp đã đạt. bật nguồn public/đo độ bao phủ vẫn là gate M09.

## kiểm chứng bắt buộc

parser JSON/Relay/caption/date, bài ảnh/share/video, cursor, allowlist, timeout và response budget.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

adapter được sửa để theo nguồn đổi; không đổi SourceAdapter/SourcePost nếu chưa quản lý thay đổi contract.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

