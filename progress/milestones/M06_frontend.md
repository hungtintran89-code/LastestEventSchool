# M06 — giao diện Stitch và tích hợp bảng tin

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M03](M03_read-api.md), [M05](M05_sync-jobs.md). D-22 bổ sung API ghi/xác thực admin ở M05-T06; toàn milestone M06 chỉ hoàn tất sau phần này, không nối màn hình quản trị vào endpoint tạm không bảo vệ.

frontend/; dựa contract, code.html/screen.png. cập nhật phạm vi theo D-22: người dùng chỉ chọn khoa có sẵn; phần thêm khoa/nguồn chỉ dành admin, không có form sinh viên tự thêm Page. xác thực/phân quyền admin và API ghi cần được thiết kế, đăng ký task/contract trước khi triển khai; chưa coi các task UI cũ đã bao phủ phần này. không tự mở rộng CMS đầy đủ, đăng ký tài khoản sinh viên hoặc AI.

## task

- **M06-T07 (D-26, follow-up):** cờ `hasDrl`, luật phân loại có bằng chứng/trạng thái chờ kiểm tra, sửa nhãn admin và bộ lọc trước keyset pagination. xem [đặc tả](../../docs/13_DRL_FILTER.md); không tự triển khai AI/OCR hoặc gửi Telegram.

- **M06-T06 (follow-up):** sửa prerequisite nguồn import, lỗi admin/số đếm lịch sử và nghiệm thu trực tiếp trên stack local hiện có; không xóa dữ liệu hoặc tự tạo mật khẩu thật.

- **M06-T01:** chuyển Stitch thành component và CSS build, bỏ runtime CDN.
- **M06-T02:** nối REST, phân trang, source status và Telegram config chưa bật.
- T02 bao gồm chọn khoa từ GET faculties, lọc feed/sources bằng facultyId và reset cursor khi đổi khoa; không có form người dùng thêm Page. bản đầu lọc một khoa mỗi request; theo dõi nhiều khoa/đồng bộ thiết bị là yêu cầu riêng nếu anh bổ sung.
- UX D-23 đề xuất: lần đầu xem tin toàn trường, sau chọn khoa mặc định trộn chung + khoa, có tab Tất cả/Toàn trường/Khoa. chưa chốt toàn bộ UX; nếu triển khai cần bổ sung API common-only/faculty-only và cursor/contract/tests trước, vì thiếu facultyId hiện là feed tổng mọi nguồn. không lọc client sau phân trang để giả lập các tab. nguồn đào tạo chưa có adapter phải hiển thị đúng trạng thái chưa kết nối; khoa khác chưa có Page không được hiện thành không có bài.
- **M06-T03:** bổ sung loading/empty/error/stale, accessibility và mobile.
- **M06-T04:** test e2e với API, không chỉ chụp UI mock.
- **M06-T05:** D-22 — giao diện admin tối thiểu cho thêm/sửa khoa, gắn Page, lấy thử/bật/tắt nguồn và xem lỗi; chỉ tích hợp sau M05-T06. test quyền admin/khách, trạng thái lỗi/đang chạy và logout; không xây CMS tổng quát.

## demo / điều kiện hoàn thành

bảng tin desktop/mobile chạy với API, phân trang lịch sử, trạng thái rõ, đúng nguồn/ngày.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

Vitest/component + e2e feed; responsive, keyboard, link gốc, empty/error/stale và thiếu ngày.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

được góp ý màu/bố cục/component; thay trường API phải qua contract, không sửa BE ngầm để khớp mock.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

