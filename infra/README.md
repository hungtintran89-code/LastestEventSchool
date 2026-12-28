# Ops và triển khai

đã tạo nơi lưu `compose/`, `docker/`, `nginx/`, `cloudflare/`, `monitoring/`, `backup/`, `deploy/`; **chưa có Compose/deploy script thật**. M01 chuẩn bị cấu hình local tối thiểu, M08 vận hành máy đích/backup/CD.

thông số không nhạy cảm có thể commit; token/DB password/.env thật không được commit. không mở PostgreSQL/Redis/Actuator chi tiết ra Internet. đọc [runbook đang hoàn thiện](../docs/04_OPERATIONS.md).

ngân sách 0đ thuê dịch vụ, cần máy sẵn có và đường deploy an toàn. có thể chuẩn bị local mà không đợi domain/bot; production bị chặn khi thiếu máy đích/secret/backup. test Ops ở [tests/ops](../tests/ops/README.md), test pipeline ở [tests/ci](../tests/ci/README.md).
