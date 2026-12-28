# M06 — giao diện Stitch và tích hợp bảng tin

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M03](M03_read-api.md).

frontend/; dựa contract, code.html/screen.png, không tự thêm Auth/CMS/AI.

## task

- **M06-T01:** chuyển Stitch thành component và CSS build, bỏ runtime CDN.
- **M06-T02:** nối REST, phân trang, source status và Telegram config chưa bật.
- **M06-T03:** bổ sung loading/empty/error/stale, accessibility và mobile.
- **M06-T04:** test e2e với API, không chỉ chụp UI mock.

## demo / điều kiện hoàn thành

bảng tin desktop/mobile chạy với API, phân trang lịch sử, trạng thái rõ, đúng nguồn/ngày.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

Vitest/component + e2e feed; responsive, keyboard, link gốc, empty/error/stale và thiếu ngày.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

được góp ý màu/bố cục/component; thay trường API phải qua contract, không sửa BE ngầm để khớp mock.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

