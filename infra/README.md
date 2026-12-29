# khung Ops cũ

`infra/` chỉ còn placeholder lịch sử. cấu hình đang dùng thuộc **[ops/](../ops/local/README.md)**; không triển khai một bộ hạ tầng thứ hai tại đây. preview local đã có Compose, production/backup/CD vẫn thuộc M08.

thông số không nhạy cảm có thể commit; token/DB password/.env thật không được commit. không mở PostgreSQL/Redis/Actuator chi tiết ra Internet. đọc [runbook đang hoàn thiện](../docs/04_OPERATIONS.md).

ngân sách 0đ thuê dịch vụ, cần máy sẵn có và đường deploy an toàn. có thể chuẩn bị local mà không đợi domain/bot; production bị chặn khi thiếu máy đích/secret/backup. test Ops ở [tests/ops](../tests/ops/README.md), test pipeline ở [tests/ci](../tests/ci/README.md).
