# test frontend

`unit/` cho hàm dữ liệu/format; `component/` cho render, tương tác và trạng thái. M01 có Vitest/Testing Library: 6 test health client, 3 test render/retry/cancel. dữ liệu feed hợp đồng sẽ lấy từ `contracts/fixtures/` khi M02/M03 hiện thực, không sửa fixture ngầm để khớp giao diện.

`npm test` chạy unit/component; `npm run check` thêm format/lint/typecheck/build. kết quả và lệnh Docker ở [hướng dẫn local](../../ops/local/README.md). e2e trình duyệt FE ↔ API nằm tại [tests/e2e](../../tests/e2e/README.md), chưa hiện thực; HTTP proxy integration M01 không thay browser E2E.
