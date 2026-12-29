# admin API M05

## bổ sung D-26: nhãn cộng ĐRL

- GET `/api/admin/drl?status=REVIEW&offset=0`: status `ALL/PENDING/REVIEW/CLASSIFIED`, offset 0–100000; 20 item + nextOffset. item chứa caption đầy đủ, hasDrl hiện hành/null, bằng chứng/phương pháp/lý do, contentHash và version. nội dung nguồn chỉ là text, không thực thi HTML.
- POST `/api/admin/drl/process`: xử lý tối đa 50 bài chờ, `{processed}`; không gọi Facebook/AI, CSRF bắt buộc.
- PUT `/api/admin/drl/{id}`: `{hasDrl:boolean|null,note,contentHash,version,automatic:boolean}`. sửa tay cần boolean và note 5–2000 ký tự; automatic=true đánh giá lại bằng luật. trả 200 `{saved:true}`; hash hoặc version cũ trả 409 `STALE_DRL_REVIEW`; input không hợp lệ 400. ghi audit REVIEW_DRL, không trả secret.

thay đổi nội dung làm nhãn cũ ngừng được public sử dụng ngay; override của admin chuyển REVIEW và không bị worker ghi đè. mặc định chưa xác định không đồng nghĩa false. [đặc tả](../docs/13_DRL_FILTER.md).

chỉ một admin, session cookie; **mọi API ghi cần CSRF**. endpoint công khai `/api/v1` vẫn chỉ đọc. không có đăng ký, mật khẩu Facebook hay endpoint gửi Telegram. quy trình đăng nhập/cấu hình ở [runbook](../docs/12_M05_RUNBOOK.md).

| method/path dưới `/api/admin` | đầu vào / kết quả |
| --- | --- |
| GET `/auth/csrf` | chưa login được gọi; trả `{headerName, token}` và session cookie |
| GET `/auth/session` | `{authenticated, username}`; không trả hash/mật khẩu |
| POST `/auth/login` | form `username`, `password`; 200 hoặc 401/403/429 |
| POST `/auth/logout` | 204, hủy session |
| GET/POST `/faculties` | danh sách / `{key,name}`; tạo cùng key trả cùng ID, cập nhật tên |
| PUT `/faculties/{id}` | `{key,name}` |
| DELETE `/faculties/{id}` | 204, xóa khoa khi không còn nguồn tin gắn với khoa đó (nếu đang gắn nguồn trả 409 `FACULTY_IN_USE`), ghi audit `DELETE_FACULTY` |
| GET/POST `/sources` | cấu hình / SourceInput, tạo mặc định disabled; cùng nguồn trả cùng ID |
| POST `/sources/preview` | SourceInput, lấy mẫu có giới hạn; không ghi bài vào kho |
| PUT `/sources/{id}` | `{source: SourceInput, version}`; sửa tên/phạm vi, URL identity bất biến |
| POST `/sources/{id}/validate` | kiểm chứng nguồn nhập sẵn; không đổi identity Page đã xác minh |
| PUT `/sources/{id}/enabled` | `{enabled,version}`; bật chỉ sau xác minh |
| DELETE `/sources/{id}?version=<v>` | 204, xóa nguồn cùng toàn bộ bài viết, revision, lịch sử đồng bộ, checkpoint và hàng đợi outbox liên quan (có khóa nguồn, kiểm version chống xóa nhầm, ghi audit `DELETE_SOURCE`, xóa cache) |
| POST `/sources/{id}/sync` | không body; chạy đồng bộ có giới hạn, trả SyncReport |
| GET `/sources/{id}/runs` | tối đa 30 run gần nhất, timestamp UTC, warnings là mảng mã an toàn |
| GET `/sources/{id}/checkpoint` | trạng thái recovery/bootstrap/lượt thử kế; không trả cursor/scan nội bộ |
| GET `/feedback` | danh sách tối đa 100 góp ý người dùng mới nhất (`?status=NEW\|READ\|ARCHIVED`) |
| PUT `/feedback/{id}/status` | `{status: "NEW"\|"READ"\|"ARCHIVED"}`; cập nhật trạng thái xử lý và ghi audit |
| DELETE `/feedback/{id}` | 204, xóa góp ý và ghi audit |
| GET `/telegram/status` | trạng thái policy Telegram (`targetKey`, `enabled`, `activateFrom`), cờ cấu hình env (`botConfigured`, `chatConfigured`, không trả token), trạng thái CTA công khai và thống kê outbox |
| PUT `/telegram/policy` | `{enabled, activateFrom}`; bật/tắt policy tạo outbox bài mới (bật bắt buộc có mốc `activateFrom`, bỏ trống tự lấy hiện tại UTC), ghi audit |
| GET `/telegram/outbox` | danh sách tối đa 100 bản ghi outbox mới nhất (`?state=PENDING\|PROCESSING\|RETRY\|SENT\|UNCERTAIN\|DEAD\|CANCELLED`), chỉ mã lỗi an toàn |
| POST `/telegram/dispatch` | kích hoạt 1 lượt claim/gửi outbox có giới hạn (trả số claimed/sent/retried/uncertain/dead) |
| POST `/telegram/outbox/{id}/retry` | admin chủ động đưa bản ghi `RETRY`/`UNCERTAIN`/`DEAD` về `PENDING`, ghi audit |
| POST `/telegram/outbox/{id}/cancel` | admin hủy bản ghi chưa gửi (`CANCELLED`), ghi audit |
| POST `/telegram/test-message` | gửi 1 tin nhắn `[TEST]` tới đích Telegram đã cấu hình qua env; trả 503 `TELEGRAM_NOT_CONFIGURED` nếu chưa nạp secret |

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

nguồn chung dùng `universityWide: true`, `facultyIds: []`. website dùng kind `WEBSITE` và root CTSV/FIT đã hỗ trợ; không suy adapter cho một website mới chỉ từ URL. preview/kiểm chứng được phép khi nguồn nhập sẵn chưa gắn khoa; lưu nguồn hoặc bật nguồn vẫn bắt buộc có audience hợp lệ. vì vậy admin có thể kiểm tra kết nối trước, rồi cấu hình phạm vi và bật mà không rơi vào vòng lỗi.

SourceConfiguration trả `id,key,name,kind,url,enabled,universityWide,facultyIds,externalProviderId,validatedAt,version`; provider ID chỉ admin xem. `version` tăng khi sửa/xác minh/bật/tắt; client phải dùng giá trị mới để tránh ghi đè cấu hình cũ.

SyncReport: `runId,sourceId,status,received,inserted,revised,warningCodes,errorCode,needsRecovery`. `received` có thể lớn hơn số bài duy nhất vì provider trả lặp; không cắt bài dư để ép thành 5. lịch sử run lưu từng lần thử; batch replay có thể tăng bộ đếm run cũ đã nhận batch, run recovery hiện tại có thể insert 0.

lỗi dùng Problem JSON với mã an toàn: 400 dữ liệu sai, 401 chưa đăng nhập, 403 CSRF/quyền, 404 không tồn tại, 409 nguồn bận/cooldown/version cũ/identity đổi, 422 URL hoặc nguồn không hỗ trợ, 429 đăng nhập quá nhiều, 503 DB/spool/admin chưa cấu hình, 507 spool đầy. response không trả lỗi SQL, header/cookie nguồn hoặc secret.


## D-28 — Đăng ký nhận thông báo cá nhân (Telegram Bot & Email)

### Công khai (`/api/v1/subscriptions/*`, có rate-limit & honeypot)
- `GET /api/v1/subscriptions/config`: trả `{ telegramEnabled, telegramBotUsername, emailEnabled }` (không lộ secret).
- `POST /api/v1/subscriptions/request`: nhận `{ channel: "TELEGRAM"|"EMAIL", destination, scopeMode: "ALL"|"DRL_ONLY", facultyIds, commonOnly, website }`; gửi mã 6 số (và link `?verifySub=...` cho Email), trả `202` với địa chỉ đã che (`hu***@gmail.com`, `***4321`). Trả `422 TELEGRAM_CHAT_UNREACHABLE` nếu Bot chưa gửi được (user chưa `/start`).
- `POST /api/v1/subscriptions/verify`: nhận `{ subscriptionId, code }` hoặc `{ token }` (hiệu lực 15 phút, tối đa 5 lần sai), chuyển `ACTIVE` và chốt `activated_at = now()` để không spam bài cũ.
- `POST /api/v1/subscriptions/unsubscribe`: nhận `{ token }` từ link 1-click `?unsub=...`, chuyển `UNSUBSCRIBED` và hủy các lượt gửi `PENDING`/`RETRY`.

### Quản trị (`/api/admin/notifications/*`, bắt buộc session + CSRF)
- `GET /api/admin/notifications/summary?state=`: trạng thái Bot/SMTP, bộ đếm subscriber + 7 trạng thái `subscriber_notification_deliveries`, danh sách subscriber & hàng đợi gửi đã che PII.
- `POST /api/admin/notifications/dispatch`: chạy ngay 1 lượt gửi cá nhân + kênh.
- `POST /api/admin/notifications/deliveries/{id}/retry` & `/cancel`: xử lý `RETRY`/`UNCERTAIN`/`DEAD`.
- `POST /api/admin/notifications/test-email`: gửi 1 thư `[TEST]` tới địa chỉ test để kiểm tra SMTP.
- `POST /api/admin/notifications/test-telegram`: nhận `{ chatId }`, gửi 1 tin nhắn `[TEST]` tới Chat ID cá nhân bằng Bot Telegram hiện hành (ghi audit `TELEGRAM_TEST_MESSAGE`).

## D-30 — Cấu hình động nguồn gửi & AI trực tiếp từ `/admin` (`/api/admin/settings/*`)

Mọi endpoint dưới `/api/admin/settings` yêu cầu phiên quản trị đã đăng nhập và CSRF token khi ghi (`PUT`). Secret (Bot Token, SMTP App Password, Gemini API Key) chỉ nhận vào theo chế độ write-only, được mã hóa AES-256-GCM trước khi lưu vào bảng `runtime_integration_settings` (Flyway `V7__runtime_integration_settings.sql`) và **không bao giờ** trả raw secret ra JSON; để trống trường secret khi `PUT` sẽ giữ nguyên secret đang lưu, đặt cờ `clear* = true` để xóa.

- `GET /api/admin/settings`: trả trạng thái hợp nhất (override DB ưu tiên trên fallback `.env`) kèm cờ boolean `telegramBotTokenSet`, `mailPasswordSet`, `aiApiKeySet`, `persistentEncryptionKeyConfigured`.
- `PUT /api/admin/settings/telegram`: `{ dispatcherEnabled, botUsername, botToken, clearBotToken }` — áp dụng ngay cho `TelegramBotClient`, `SubscriptionNotificationService` và `TelegramScheduler`.
- `PUT /api/admin/settings/mail`: `{ enabled, host, port, username, password, clearPassword, fromAddress, fromName, startTls, ssl, publicBaseUrl }` — áp dụng ngay cho `SmtpMailClient` và liên kết `?verifySub=` / `?unsub=`.
- `PUT /api/admin/settings/ai`: `{ enabled, model, apiKey, clearApiKey, minConfidence, dailyBudget }` — áp dụng ngay cho `GeminiDrlAiClient` (đổi model tự đổi `effectiveRuleVersion()` để phân loại lại bài chờ khi cần).
