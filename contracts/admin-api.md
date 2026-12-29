# admin API M05

chỉ một admin, session cookie; **mọi API ghi cần CSRF**. endpoint công khai `/api/v1` vẫn chỉ đọc. không có đăng ký, mật khẩu Facebook hay endpoint gửi Telegram. quy trình đăng nhập/cấu hình ở [runbook](../docs/12_M05_RUNBOOK.md).

| method/path dưới `/api/admin` | đầu vào / kết quả |
| --- | --- |
| GET `/auth/csrf` | chưa login được gọi; trả `{headerName, token}` và session cookie |
| GET `/auth/session` | `{authenticated, username}`; không trả hash/mật khẩu |
| POST `/auth/login` | form `username`, `password`; 200 hoặc 401/403/429 |
| POST `/auth/logout` | 204, hủy session |
| GET/POST `/faculties` | danh sách / `{key,name}`; tạo cùng key trả cùng ID, cập nhật tên |
| PUT `/faculties/{id}` | `{key,name}` |
| GET/POST `/sources` | cấu hình / SourceInput, tạo mặc định disabled; cùng nguồn trả cùng ID |
| POST `/sources/preview` | SourceInput, lấy mẫu có giới hạn; không ghi bài vào kho |
| PUT `/sources/{id}` | `{source: SourceInput, version}`; sửa tên/phạm vi, URL identity bất biến |
| POST `/sources/{id}/validate` | kiểm chứng nguồn nhập sẵn; không đổi identity Page đã xác minh |
| PUT `/sources/{id}/enabled` | `{enabled,version}`; bật chỉ sau xác minh |
| POST `/sources/{id}/sync` | không body; chạy đồng bộ có giới hạn, trả SyncReport |
| GET `/sources/{id}/runs` | tối đa 30 run gần nhất, timestamp UTC, warnings là mảng mã an toàn |
| GET `/sources/{id}/checkpoint` | trạng thái recovery/bootstrap/lượt thử kế; không trả cursor/scan nội bộ |
| GET `/feedback` | danh sách tối đa 100 góp ý người dùng mới nhất (`?status=NEW\|READ\|ARCHIVED`) |
| PUT `/feedback/{id}/status` | `{status: "NEW"\|"READ"\|"ARCHIVED"}`; cập nhật trạng thái xử lý và ghi audit |
| DELETE `/feedback/{id}` | 204, xóa góp ý và ghi audit |

SourceInput ví dụ (ID khoa phải lấy từ API, không dùng ID giả này khi chạy):

```json
{
  "name": "Page của khoa",
  "kind": "FACEBOOK_PAGE",
  "url": "https://www.facebook.com/FacultyPageHandle",
  "universityWide": false,
  "facultyIds": ["00000000-0000-4000-8000-000000000001"]
}
```

nguồn chung dùng `universityWide: true`, `facultyIds: []`. website dùng kind `WEBSITE` và root CTSV/FIT đã hỗ trợ; không suy adapter cho một website mới chỉ từ URL.

SourceConfiguration trả `id,key,name,kind,url,enabled,universityWide,facultyIds,externalProviderId,validatedAt,version`; provider ID chỉ admin xem. `version` tăng khi sửa/xác minh/bật/tắt; client phải dùng giá trị mới để tránh ghi đè cấu hình cũ.

SyncReport: `runId,sourceId,status,received,inserted,revised,warningCodes,errorCode,needsRecovery`. `received` có thể lớn hơn số bài duy nhất vì provider trả lặp; không cắt bài dư để ép thành 5. lịch sử run lưu từng lần thử; batch replay có thể tăng bộ đếm run cũ đã nhận batch, run recovery hiện tại có thể insert 0.

lỗi dùng Problem JSON với mã an toàn: 400 dữ liệu sai, 401 chưa đăng nhập, 403 CSRF/quyền, 404 không tồn tại, 409 nguồn bận/cooldown/version cũ/identity đổi, 422 URL hoặc nguồn không hỗ trợ, 429 đăng nhập quá nhiều, 503 DB/spool/admin chưa cấu hình, 507 spool đầy. response không trả lỗi SQL, header/cookie nguồn hoặc secret.
