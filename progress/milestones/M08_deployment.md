# M08 — deploy, CD, quan sát và phục hồi

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M05](M05_sync-jobs.md), [M06](M06_frontend.md). có thể deploy demo với Telegram tắt khi M07 còn thiếu đích nhận; nghiệm thu v1 vẫn cần M07.

ops/, CI/CD, máy đích thật; ngân sách 0đ, không đăng ký dịch vụ trả phí.

## task

- **M08-T01:** chốt máy bật liên tục/domain/đường CD/backup ngoài máy.
- **M08-T02:** viết Compose/images/Nginx/secrets và profile quan sát theo tài nguyên.
- **M08-T03:** nối release/CD, health/smoke/rollback và cảnh báo.
- **M08-T04:** diễn tập backup/restore, Redis mất, restart job và kiểm tra bề mặt public.

## demo / điều kiện hoàn thành
- 
Compose chạy stack, CD đưa bản đã qua test lên đúng máy, health/log/backup/restore/rollback có bằng chứng.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

Compose config, route public allowlist, secrets/ports, smoke deploy, rollback app và restore DB.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

thay provider được nếu giữ env/health/contract; thay schema phải dùng migration, rollback image không tự rollback DB.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

