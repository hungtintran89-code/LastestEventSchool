# M01 — scaffold ứng dụng và CI thật

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M00](M00_planning.md).

frontend/, Maven parent/backend/crawler, cấu hình local và .github/workflows/; chưa crawl/gửi Telegram.

## task

- **M01-T01:** pin toolchain và scaffold Maven hai module.
- **M01-T02:** scaffold React/TypeScript/Vite và health BE tối thiểu.
- **M01-T03:** thêm test khởi động và CI build frontend/backend/crawler.
- **M01-T04:** ghi lệnh local, biến mẫu, profile và artifact phát hành.

## demo / điều kiện hoàn thành

FE chạy được và gọi health của BE tối thiểu; Maven/FE build có log; PR chạy kiểm tra thật.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

frontend smoke/component, backend health, Maven reactor, lint/typecheck/build; tests/ci/.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

đổi tooling nội bộ được khi chưa phá lệnh build và module boundary; chốt phiên bản bằng lockfile.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

