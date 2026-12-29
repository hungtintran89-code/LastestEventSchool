# M05 — thiết kế triển khai và điều kiện nghiệm thu

trạng thái thực tế theo [STATUS](../progress/STATUS.md). đây là thiết kế triển khai, không chứng nhận code/test đã xong. [đầu vào đã chốt](../progress/M05_INPUTS.md).

## ranh giới

- Java crawler đọc và chuẩn hóa nguồn; backend quản lý danh mục, ghi lịch sử, run/checkpoint, job, cache, admin API. giữ ba lớp controller/service/repository; không gửi Telegram.
- chỉ nguồn đã cấu hình và lấy thử được mới có thể bật. runtime không hardcode hai Page; Page ID đã xác minh lưu theo nguồn, không nhận header/cookie tùy ý. website hiện chỉ adapter FIT/CTSV, hai website Đào tạo không được giả thành đã tích hợp.
- Flyway chỉ thêm migration mới, không sửa V1/V2. phải giữ precision DAY/SECOND/UNKNOWN qua DB/revision/public DTO; dữ liệu cũ suy UNKNOWN khi không có ngày, SECOND khi đã có timestamp.

## khóa và tính bền

```mermaid
flowchart LR
    A["lịch / admin"] --> B["khóa theo nguồn"]
    B --> C["replay spool, dựng/tiếp tục K0"]
    C --> D["đọc batch có giới hạn"]
    D --> E["ghi file tạm bền"]
    E --> F["transaction: bài + revision + checkpoint + marker"]
    F --> G["xóa spool, invalidate cache"]
    G --> H["API đọc PostgreSQL / cache"]
```

mỗi lần thử có một run; chu kỳ recovery có thể gồm nhiều run nhưng giữ chung K0. API public không trả cursor nguồn hoặc cấu hình admin. kiểm tra nhóm 5 theo thứ tự nguồn trả, lưu mọi bài và xếp bảng tin theo ngày trong DB; nếu sắp xếp từng batch trước khi dò ranh giới có thể che mất dấu nguồn trả sai thứ tự.

chọn khóa advisory session của PostgreSQL theo nguồn, thay cho dependency ShedLock trong kế hoạch ban đầu. cùng kết nối giữ khóa phải thực hiện mọi ghi sync; mất kết nối thì không thể âm thầm ghi bằng session mới. giữ shared lock cùng namespace importer, để import CLI cũ không chạy chồng với sync. không giữ transaction/row lock suốt HTTP. khóa được giải phóng/connection đóng trong finally; các nguồn khác có thể độc lập.

K0 là tập ID trước một chu kỳ đồng bộ, snapshot trong bảng baseline của PostgreSQL, không dựa vào ID vừa insert. recovery dùng cùng cycle/baseline; run của từng lần thử có trạng thái riêng. mỗi batch nhận được phải giữ toàn bộ, không cắt theo hint 5.

ghi spool JSON chuẩn hóa có giới hạn, tên do UUID tạo, atomic write/force trước ghi DB; commit batch gồm upsert/revision/checkpoint/marker cùng transaction. sau commit mới xóa spool. DB lỗi/crash giữ spool, đọc lại trước network; marker chống replay sửa checkpoint hoặc tạo trùng sau crash. không chứa secret/header/HTML thực thi. thư mục spool là volume operator cấu hình, không nằm trong Git; sai version nguồn thì cách ly để kiểm tra, không tự gán dữ liệu sang Page mới.

budget tổng thời gian/request/batch, cursor lặp/hết hạn, thứ tự bất thường và source warning đều phải được lưu. không đánh dấu hoàn tất khi dừng do lỗi/budget. bootstrap nguồn mới chỉ lấy cửa sổ khởi tạo được cấu hình, ghi rõ WINDOW_ONLY, không nhận là đã quét toàn bộ lịch sử Facebook. không tự xóa bài vắng khỏi lần đọc sau. recovery/backoff và shutdown giữ dữ liệu cũ.

## admin và cache

Spring Security theo BOM hiện có, form login/session cookie/CSRF, một admin cấu hình bằng password hash; không đăng ký công khai. API ghi dưới /api/admin, public read giữ tương thích, không lộ secret. cookie HttpOnly/SameSite, Secure mặc định; local HTTP phải opt-in rõ. session một JVM ở v1, Redis không là nơi giữ quyền truy cập; restart cần login lại. thêm giới hạn login attempts có bộ nhớ bounded.

Redis cache-aside qua Jedis được quản lý phiên bản, JSON DTO rõ kiểu, TTL ngắn, lỗi thì đọc PostgreSQL; không cache lỗi và không dùng Java object serialization. invalidate sau commit, version namespace để tránh cursor cũ và cache đọc sai sau update. cache mất không được làm health bắt buộc hoặc vô hiệu hóa auth. Redis không public port trong test.

## nghiệm thu bắt buộc

unit/DB/HTTP: 0/2/7 bài mới, batch dư 6, K0 cố định, sửa bài/giữ caption/date, DAY precision, lỗi batch sau, cursor lặp/hết hạn, mất DB/replay spool, hai job chồng, process restart, Redis down/up, cache invalidate sau commit; admin auth/session/logout/CSRF/quyền/URL validation, không lộ secret và không có endpoint gửi tin tự do.

live acceptance chỉ 2 Page + CTSV trên DB cô lập theo xác nhận; ghi snapshot và so hai lượt không trùng, giữ warnings/metadata-only/PDF không fetch. dùng nguồn thật không thay thế fixture fault injection hoặc đo M09 nhiều ngày. quét/audit artifact đúng hash rồi mới cập nhật review record; không sửa hash cho test xanh.
