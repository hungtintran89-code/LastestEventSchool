# M07 — kịch bản kiểm thử

kết quả kiểm thử thực tế cho M07 (Telegram mock HTTP + PostgreSQL 17.12 + Frontend component tests). lệnh chạy lại suite: `python -B test/M07/run.py`.

| mã | kiểm tra | kết quả mong đợi | thực tế / bằng chứng |
| --- | --- | --- | --- |
| M07-C01 | không gửi lại lịch sử khi import / bootstrap / bài trước mốc `activate_from` / bài thiếu ngày | 0 dòng `notification_outbox` cho import archive, lượt bootstrap đầu, bài cũ hơn `activate_from` hoặc thiếu `published_at`; bài mới hợp lệ tạo đúng 1 dòng, đọc lặp lại không trùng | **PASS** — `TelegramOutboxIT.noHistoricalSpamDuringBootstrapPreCutoffMissingDateOrReSee` + `read_api_smoke.py` (`outboxRowsCreated=0` trên 48 bài import); xem [M07-validation.json](../../progress/evidence/M07-validation.json) |
| M07-C02 | dispatcher xử lý `200`, `429`, `5xx`, `401/403`, timeout không chắc và lease hết hạn | `200->SENT`, `429->RETRY(retry_after)->DEAD`, `timeout->UNCERTAIN` (không tự gửi lại gây trùng), `403->DEAD`, lease hết hạn về `UNCERTAIN` (`WORKER_LEASE_EXPIRED`); 2 worker song song không tranh cùng 1 dòng (`SKIP LOCKED`) | **PASS** — `TelegramBotClientTest` (3/3) + `TelegramOutboxIT` (4/4), tổng 178/178 JUnit; xem [M07-validation.json](../../progress/evidence/M07-validation.json) |
| M07-C03 | token không xuất hiện trong log, `toString()`, DB hay phản hồi API; chặn SSRF host lạ | `TelegramProperties.toString()` và `redactToken(...)` che tuyệt đối token; `notification_outbox` không chứa token; từ chối mọi host ngoài `https://api.telegram.org` khi tắt cờ local test | **PASS** — `TelegramBotClientTest.enforcesStrictHostAllowlistAndNeverPrintsTokenInPropertiesOrRedaction` + kiểm tra SQL trong `TelegramOutboxIT`; xem [M07-validation.json](../../progress/evidence/M07-validation.json) |
| M07-C04 | bảo vệ API quản trị `/api/admin/telegram/*` và UI CTA/Admin | từ chối 401 chưa đăng nhập / 403 thiếu CSRF; CTA công khai hiện `Chưa kích hoạt` khi tắt hoặc chặn `javascript:` URL, hiện link `https://t.me/...` an toàn khi bật; tab Telegram trong `/admin` bật policy, retry `UNCERTAIN`, gửi `[TEST]` kèm CSRF | **PASS** — `TelegramOutboxIT.adminTelegramEndpointsRequireAuthCsrfAndSupportPolicyRetryCancelAndTestMessage` + `TelegramAdminPanel.test.tsx` (3/3 trong 38/38 Vitest); xem [M07-validation.json](../../progress/evidence/M07-validation.json) |
| M07-C05 | gửi 1 tin `[TEST]` thật tới Channel/Chat Telegram được phép & kiểm tra nút CTA trên web local | nhận 1 tin `[TEST]` thật kèm `message_id` từ `api.telegram.org`, CTA mở đúng kênh công khai | **BLOCKED (`B-02`)** — chờ anh cung cấp Bot Token + `chat_id` + link kênh qua `python -B ops/local/telegram_credentials.py` (không gửi tin thật trái phép) |

## báo cáo cục bộ (gitignored)

- log Maven/DB: `tests/reports/m02-maven.log`, `tests/reports/m02-database.json`
- audit OSV Maven runtime (90 gói, 0 advisory): `tests/reports/maven-runtime-audit.json`
- quét Windows Defender (143 tệp gồm JAR cuối + mã nguồn/launcher, exit 0, `found no threats`): `tests/reports/m07-defender.log`
