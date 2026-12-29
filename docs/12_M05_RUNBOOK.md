# M05 — cách chạy và xử lý lỗi

phạm vi: backend đồng bộ và quản trị; giao diện bảng tin/admin thuộc M06. trạng thái nghiệm thu xem [STATUS](../progress/STATUS.md), thiết kế xem [M05](11_M05_IMPLEMENTATION.md).

## kiểm thử trước

```powershell
python -B test/M05/run.py
```

cần Docker/cache dependency theo [local](../ops/local/README.md). runner dùng PostgreSQL/Redis tạm, không mở port, không lấy Facebook hoặc gửi Telegram. CI chạy cùng DB helper. kết quả local không chứng minh GitHub đã chạy bản mới.

## cấu hình chạy thật

Spring không tự đọc `.env`: truyền biến môi trường bằng công cụ chạy/Compose. mẫu ở [backend/.env.example](../backend/.env.example).

| cấu hình | mặc định / ý nghĩa |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local,data` cho DB; profile `foundation` chỉ là shell không DB |
| `APP_ADMIN_ENABLED` | `false`; bật khi đã có username/hash riêng |
| `APP_ADMIN_COOKIE_SECURE` | `true`; chỉ đặt `false` khi thử HTTP local; production phải HTTPS |
| `APP_SYNC_ENABLED` | `false`; bật để scheduler quét nguồn đến hạn mỗi phút |
| `APP_SYNC_INTERVAL` | `PT1H` giữa các lượt thành công của một nguồn |
| `APP_SYNC_SPOOL_DIR` | bắt buộc đường dẫn tuyệt đối, volume bền/private, chỉ worker/operator được ghi |
| `APP_SYNC_MAX_BATCHES` / `APP_SYNC_MAX_HTTP_REQUESTS` | `6` / `20` mỗi lần thử; toàn bộ bài dư vẫn được lưu |
| `APP_SYNC_INITIAL_TARGET` | `10` khi khởi tạo nguồn, cho phép 10–20; có thể nhận 12 do batch 3, giữ đủ. kiểm tra thường vẫn theo nhóm 5 |
| `APP_SYNC_MAX_DURATION` / `APP_SYNC_CURSOR_TTL` | `PT2M` / `PT30M` |
| `APP_FACEBOOK_DOCUMENT_ID` | mã giao thức đã thử; có thể phải cập nhật khi Facebook đổi |
| `APP_CACHE_ENABLED` | `false`; bật khi có Redis nội bộ |
| `APP_CACHE_HOST` / `APP_CACHE_PORT` / `APP_CACHE_PASSWORD` | `redis` / `6379` / trống cho mạng thử cô lập; deploy phải khóa mạng/quyền truy cập |
| `APP_CACHE_TTL_SECONDS` | `30`, tối đa `60`; Redis lỗi thì đọc DB, thử lại sau khoảng 3 giây |

không bật scheduler trên nền tảng ngủ/dừng tiến trình rồi kỳ vọng lấy tin đúng giờ. M08 mới cấu hình máy chạy, HTTPS, backup và CD. tối đa hai lượt đồng bộ đồng thời; mỗi nguồn có khóa PG, importer CLI dùng khóa tương thích. không chạy hai máy ghi vào cùng thư mục spool; mỗi worker dùng volume riêng và cùng DB khóa.

## tạo admin

```powershell
python -B ops/local/admin_credentials.py --username YOUR_ADMIN_NAME
```

công cụ hỏi mật khẩu trong terminal, dùng BCrypt chuẩn trong container không mạng, ghi **hash** vào `ops/secrets/admin.env` đã bị Git bỏ qua. không lưu mật khẩu gốc; không dán mật khẩu/hash lên chat. file dành cho `docker compose --env-file ops/secrets/admin.env …` vì hash được đặt trong dấu nháy đơn để giữ `$`. giữ quyền đọc file cho riêng anh; kiểm tra ACL Windows khi chuyển máy. công cụ từ chối ghi đè: muốn đổi mật khẩu phải chủ động giữ bản an toàn rồi tạo lại. chưa có tài khoản/mật khẩu mặc định trong repo.

quy trình client admin: `GET /api/admin/auth/csrf` → POST form `username/password` tới `/api/admin/auth/login` kèm `X-CSRF-TOKEN` + cookie. sau login lấy CSRF mới rồi gọi API ghi. logout POST `/api/admin/auth/logout` cũng cần CSRF. cookie HttpOnly/SameSite=Strict, session 30 phút không hoạt động; restart JVM phải đăng nhập lại. 5 lần đăng nhập thất bại/10 phút/IP; không tin trực tiếp header `X-Forwarded-For`. FE M06 sẽ bọc quy trình này.

## thêm nguồn và vận hành

1. admin tạo khoa; xem mẫu API trong [hợp đồng admin](../contracts/admin-api.md).
2. lấy thử URL Page công khai hoặc website đã có adapter, xem nội dung/cảnh báo. website hiện chỉ CTSV/FIT; hai web Đào tạo chưa hỗ trợ. không nhận Group/tài khoản Facebook/cookie hoặc web đăng nhập.
3. tạo nguồn: mặc định **disabled**. chọn nguồn toàn trường hoặc các khoa, không đồng thời hai kiểu. xác minh nguồn nhập từ archive bằng endpoint `validate` trước khi bật.
4. enable với `version` hiện tại; gọi `sync` lấy lượt đầu. bootstrap chỉ lấy cửa sổ đầu, ghi `WINDOW_ONLY`, không coi đã lấy toàn bộ lịch sử. `5` là nhóm kiểm tra, kho không bị giới hạn 5 bài.
5. xem `runs`/`checkpoint`, sau đó mới bật lịch. tắt nguồn sẽ dừng lấy mới, giữ kho cũ; không tự xóa bài vì một lần nguồn không trả về. đổi Page thực sự phải tạo nguồn mới, không gán bài cũ sang Page mới.

`SUCCESS` nghĩa là đạt điều kiện dừng của lượt đồng bộ, **không chứng nhận Facebook trả đủ mọi bài**. `SOURCE_WARNING` vẫn được giữ. lỗi mạng/DB không được biến thành bảng tin rỗng thành công. lỗi thường retry từ 1 phút, tăng đến 1 giờ; auth/blocked/rate-limit chờ ít nhất 6 giờ. nút chạy tay cũng tuân thủ cooldown lỗi.

## recovery

- `RECOVERY_REQUIRED`/`BUDGET_EXHAUSTED`: giữ K0 và cursor, lần sau đọc tiếp. cursor hết hạn hoặc lặp thì quay đầu với **cùng K0**; ID vừa insert không bị nhận nhầm thành mốc cũ.
- DB mất kết nối: run có thể còn `RUNNING`; worker sau khi lấy được khóa sẽ đánh dấu gián đoạn, replay spool trước HTTP. đừng xóa file `.json` chưa commit. marker trong DB chống nhập trùng sau crash.
- spool đầy/hỏng/sai nguồn: dừng nguồn đó, giữ file và điều tra; không đổi identity hoặc xóa cho qua lỗi. file `.tmp` là ghi chưa hoàn chỉnh, không tự nhập. volume phải hỗ trợ atomic rename; thử nghiệm chứng minh crash tiến trình/rollback, chưa kiểm chứng mất điện hay hỏng ổ đĩa.
- Redis lỗi: API vẫn đọc DB; cache giữa nhiều instance có thể còn cũ đến TTL khi invalidate gặp sự cố. Redis không giữ session/quyền admin. DB vẫn lỗi thì trả 503 an toàn.

## mẫu trực tiếp có cấp quyền

```powershell
python -B ops/local/sync_trial.py --live
```

chỉ 2 Page SGU/CNTT + CTSV, đúng phạm vi anh duyệt; DB dùng một lần, hai JVM liên tiếp để kiểm tra restart/chống trùng, dọn container/network sau lượt thử. launcher từ chối artifact/source khác hồ sơ review/scan, không có cờ bỏ qua. JSON giữ đầy đủ dữ liệu đã nhận, Markdown để đọc trong `experiments/m05/`. không tải PDF/ảnh, không OCR. đây không thay nghiệm thu nhiều ngày ở M09.
