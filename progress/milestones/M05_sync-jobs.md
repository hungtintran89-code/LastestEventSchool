# M05 — đồng bộ, đọc bù, lịch và Redis

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M03](M03_read-api.md), [M04](M04_collectors.md).

backend ingestion/scheduling/cache và DB state; không phát tin thật.

## task

- **M05-T01:** làm sync engine với K0 và đọc nhóm tiếp, giữ mọi bài nhận được.

  trước ingest website: xử lý [impact note M04](../../contracts/README.md) cho `publicationPrecision` bằng migration mới + DTO/OpenAPI/test, không sửa V1/V2; chỉ nguồn đã nghiệm thu được bật. precision DAY không được hiển thị như giờ đăng chính xác. nếu FIT còn blocked, giữ nguồn disabled và cho các nguồn đã xác minh hoạt động độc lập; không coi một nguồn bị chặn là feed rỗng thành công.
- **M05-T02:** thêm lịch mỗi giờ, khóa và trạng thái chưa hoàn tất/recovery. triển khai chọn khóa advisory session PostgreSQL thay ShedLock, giữ cùng kết nối khi ghi; lý do ở [thiết kế M05](../../docs/11_M05_IMPLEMENTATION.md).
- **M05-T03:** thêm Redis cache TTL/fail-open/invalidate sau commit.
- **M05-T04:** test 0/2/7 bài, dư batch, lỗi giữa chừng, chạy chồng và restart.
- **M05-T05:** D-22 — cấu hình nguồn/Page động từ danh mục do admin quản lý, giải quyết Page ID có kiểm chứng, dùng chung một nguồn/job theo Page; không giữ danh sách chỉ hai Page cố định trong runtime. thêm migration mới nếu cần, không sửa V1/V2. lấy thử/enable/budget/error rõ ràng, không dùng tài khoản Facebook cá nhân.
- **M05-T06:** D-22 — thiết kế và triển khai xác thực/phân quyền admin cùng API thêm/sửa khoa, gắn nguồn và bật/tắt. chốt cơ chế cấp thông tin admin an toàn trước phần phụ thuộc; không dùng secret mặc định hoặc chỉ giấu nút frontend. test không đăng nhập/không có quyền bị từ chối, thao tác lặp không trùng, không lộ secret; không mở chức năng sinh viên tự thêm nguồn.

thứ tự triển khai đề xuất sau follow-up M03: **T05 → T01 → T02 → T03 → T04 → T06**, rồi M06. giữ ID để bảo toàn lịch sử, không suy thứ tự thực hiện từ số task. T05 có thể dùng cấu hình chỉ operator quản lý để kiểm chứng job trước khi có màn hình admin; quyền ghi HTTP chỉ được mở cùng T06 hoàn chỉnh. việc người dùng theo dõi không làm tăng số job cho cùng một Page.

## demo / điều kiện hoàn thành

mẫu có 7 bài mới được lưu đủ; nhận 6 giữ 6; mỗi giờ chạy không chồng; restart tiếp tục được.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

K0 cố định, mọi bài hợp lệ được lưu, cache mất vẫn đọc DB, job crash/retry/cursor/budget/đọc bù.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

ngân sách/TTL là cấu hình; đổi semantics checkpoint/khóa phải có migration và recovery test.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

