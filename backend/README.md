# backend — Spring Boot

Spring Boot 4.2.1, Java target 21, Maven parent tại root, tổ chức theo **mô hình 3 lớp chuẩn (`D-18`)**: `controller` → `service` → `repository`, tách `dto` cho API công khai và `entity` cho JPA/PostgreSQL. [lệnh build/chạy và profile](../ops/local/README.md), [hợp đồng REST](../contracts/README.md), [kết quả kiểm chứng](../progress/STATUS.md).

## phạm vi hiện đã triển khai (M01–M03)

- **profile `foundation` (mặc định):** chỉ cung cấp Actuator health tối thiểu (`/actuator/health`, `/actuator/health/readiness`), không yêu cầu DB; khóa toàn bộ Actuator discovery/env/beans/heapdump/mappings/configprops/loggers/shutdown và Whitelabel error page.
- **profile `data` (PostgreSQL 17 + Flyway V1 & V2):**
  - migration bất biến [V1__notice_schema.sql](src/main/resources/db/migration/V1__notice_schema.sql) (9 bảng cốt lõi) + migration cộng thêm [V2__read_api_hardening.sql](src/main/resources/db/migration/V2__read_api_hardening.sql) (`announcements.hidden_at`, partial feed indexes, chặn URL userinfo `@` và kiểm tra timestamp nguồn).
  - **CLI Archive Importer** (`ArchiveImportService` + `ArchiveImportRunner`): tắt mặc định (`app.archive-import.enabled=false`), `dry-run=true` mặc định, upsert idempotent theo `(source_id, external_id)`, giữ lịch sử chỉnh sửa trong `announcement_revisions`, chống ghi đè caption tốt bằng rỗng, và không tự tạo dòng `notification_outbox`.
  - **REST API đọc công khai v1:** `GET /api/v1/announcements` (keyset cursor ký HMAC-SHA256, `displayTime DESC, id DESC`, lọc `sourceId`, bỏ qua `hidden_at`), `GET /api/v1/sources` (trạng thái an toàn + ngưỡng stale cấu hình `app.sources.stale-after=PT2H`), `GET /api/v1/public-config` (Telegram tắt mặc định).
  - **bảo mật & lỗi:** `SecurityHeadersFilter` (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, `Cache-Control: no-store`) và `ApiExceptionHandler` trả RFC 9457 `application/problem+json` cho 400/404/405/503/500 không lộ SQL/stacktrace.
- **mốc sau:** M04 adapter nguồn/crawler, M05 sync/ShedLock/Redis, M07 Telegram outbox dispatcher.

backend phụ thuộc crawler library qua contract, không để crawler phụ thuộc ngược BE/DB. test tại `src/test/java` gồm unit (`CursorCodecTest`, `ExcerptBuilderTest`, `LayerArchitectureTest`, `PublicContractTest`), HTTP không DB (`FoundationHealthTest`) và integration trên PostgreSQL 17 (`DatabaseContractIT`, `ArchiveImportIT`, `ReadApiIT`). kiểm thử xuyên hệ thống xem [tests](../tests/README.md).
# D-22 — API chọn khoa (follow-up M03-T06)

- `GET /api/v1/faculties`: danh sách khoa đã được cấu hình, gồm `id`, `key`, `name`. dùng ID từ response; không tự suy ID hoặc tạo khoa từ tên nguồn. import archive cũ không tự tạo khoa nên có thể trả `[]`.
- `GET /api/v1/announcements?facultyId=<id>`: tin nguồn chung + nguồn gắn khoa; vẫn sort mới → cũ, giữ keyset pagination. nếu thêm `sourceId` thì lấy giao hai bộ lọc. đổi khoa/nguồn phải bỏ cursor cũ.
- `GET /api/v1/sources?facultyId=<id>`: trạng thái các nguồn tương ứng. `facultyId` sai định dạng trả 400, không tồn tại trả 404; request cũ không có bộ lọc vẫn giữ hành vi trước.

đây là API đọc, chưa có admin UI/API ghi. M05-T05 làm nguồn động và M05-T06 xác thực/CRUD admin; M06 tích hợp bộ chọn khoa và màn hình admin. các HTTP method ghi trên public faculty/source route vẫn trả 405. không có mật khẩu mặc định hoặc endpoint tạm không bảo vệ để tạo khoa.
