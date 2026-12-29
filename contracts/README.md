# hợp đồng giữa các phần

**D-26, OpenAPI 1.4.0:** thêm `hasDrl:boolean|null`, `drlStatus` và query `drlOnly`; bộ lọc xử lý trước phân trang, cursor/cache ràng buộc cùng cờ. null là chưa kết luận, không phải false. schema V5 chỉ cộng thêm cột/index; endpoints admin ở [admin API](admin-api.md), quy tắc ở [đặc tả ĐRL](../docs/13_DRL_FILTER.md).

M02 sở hữu [OpenAPI v1](openapi/v1.json), SourceAdapter/SourcePost/SourcePage và [fixtures tổng hợp](fixtures/). từ M03, các route đọc `/api/v1/announcements`, `/api/v1/sources` và `/api/v1/public-config` đã được hiện thực tại backend theo contract này.

- `openapi/`: response/query/error/paging/source-status và public-config; M03 hiện thực và kiểm chứng HTTP thực trên PostgreSQL 17.
- `fixtures/`: dữ liệu mẫu đã làm sạch cho contract và UI mock; được version cùng contract.
- kiểu/domain Java thuộc module sở hữu, FE nhận DTO, không expose JPA entity hoặc Python response thô.

thêm field tùy chọn có thể tương thích. đổi tên/kiểu/ý nghĩa hoặc xóa field cần impact note, cập nhật producer/consumer/tests và version/migration khi cần. không để FE sửa mock một mình rồi coi API đã đổi.

## impact note M07 — D-27 (outbox Telegram bền, tái sử dụng bảng V1)

- public API `/api/v1/public-config` giữ nguyên contract (`telegramEnabled`, `telegramChannelUrl`), mặc định tắt và không bao giờ trả `botToken` hay `chatId`.
- tái sử dụng trọn vẹn `notification_policies` và `notification_outbox` từ migration V1 (không cần sửa V1–V5 hoặc thêm migration mới). `SyncService` chỉ ghi outbox trong cùng transaction PostgreSQL cho bài mới sau bootstrap có `published_at >= activate_from` và không bị ẩn; import lịch sử tạo 0 dòng outbox.
- bổ sung nhóm route quản trị được bảo vệ session + CSRF dưới `/api/admin/telegram/*` (trạng thái/chính sách/hàng đợi outbox/chạy gửi/retry/hủy/gửi tin thử `[TEST]`): chi tiết tại [admin-api.md](admin-api.md).

## impact note M06 — D-25 (OpenAPI 1.3.0, migration cộng thêm V4)

- `GET /api/v1/announcements` và `GET /api/v1/sources` giữ nguyên `facultyId` cũ (tương thích ngược) và bổ sung tùy chọn cộng thêm: `facultyIds` (danh sách tối đa 20 UUID khoa phân tách bằng dấu phẩy, lọc nguồn `university_wide=true` **hoặc** gắn ít nhất một khoa trong danh sách) và `commonOnly=true` (chỉ lọc nguồn `university_wide=true`). truyền đồng thời tham số xung đột (`facultyId` + `facultyIds`, hoặc `commonOnly=true` kèm khoa) trả HTTP 400 `CONFLICTING_FACULTY_FILTER`.
- cursor v1 mở rộng payload nội bộ với `cs` (danh sách khoa đã chuẩn hóa) và `co` (`commonOnly`), giữ `MAX_PAYLOAD_BYTES=1024` và tương thích cursor cũ; đổi phạm vi khoa bắt buộc bắt đầu lại trang 1, dùng cursor của phạm vi khác bị từ chối HTTP 400 `INVALID_CURSOR`.
- bổ sung endpoint góp ý nâng cấp công khai `POST /api/v1/feedback` (`201 Created`, trả `FeedbackReceipt`, xem fixture [feedback-receipt.json](fixtures/feedback-receipt.json)), giới hạn tần suất 3 lượt/15 phút/IP (HTTP 429 kèm `Retry-After: 900`), bẫy bot ẩn `website`, kiểm tra độ dài/ký tự điều khiển.
- bổ sung migration cộng thêm [V4__user_feedback.sql](../backend/src/main/resources/db/migration/V4__user_feedback.sql) (không sửa V1/V2/V3) lưu bảng `user_feedback` và 3 endpoint quản trị dưới `/api/admin/feedback` (cần session + CSRF, ghi `admin_audit_events`): [hợp đồng admin](admin-api.md). các endpoint đọc `/api/v1/announcements|sources|faculties|public-config` vẫn giữ nguyên chỉ đọc (405 cho phương thức ghi).

## impact note M05

- public DTO `Announcement` thêm `publicationPrecision` = `SECOND` / `DAY` / `UNKNOWN`, có ở mọi response mới. DAY chỉ được hiện ngày; UNKNOWN dùng ngày phát hiện và ghi rõ nhãn. Flyway V3 bổ sung precision vào bài/revision, không đổi V1/V2. fixture và kiểm tra DTO cùng cập nhật; FE nghiệp vụ chưa code, M06 phải dùng field này.
- API ghi chỉ ở namespace riêng có session/CSRF: [hợp đồng admin](admin-api.md). route `/api/v1` vẫn chỉ đọc. Page động được xác minh rồi lưu provider ID theo nguồn; tài khoản sinh viên không có quyền thêm nguồn.
- cache feed/source/faculty là JSON có TTL ngắn, không đổi thứ tự hay contract; invalidation sau commit. khóa PG/budget/spool/recovery theo [thiết kế](../docs/11_M05_IMPLEMENTATION.md), chưa phải cam kết bao phủ nguồn Facebook.

## impact note M03-T06 — D-22 (OpenAPI 1.1.0, route v1 giữ nguyên)

- thêm `GET /api/v1/faculties` trả mảng `{id,key,name}` theo `name ASC,id ASC`. chưa có khoa được cấu hình thì `[]`; fixture là khoa A/B tổng hợp, không seed khoa trường hoặc tự gắn Page thật.
- `GET /api/v1/announcements` và `GET /api/v1/sources` thêm `facultyId` UUID tùy chọn. lọc gồm nguồn `university_wide=true` **hoặc** được gắn khoa trong `source_faculties`; nguồn thỏa cả hai chỉ xuất hiện một lần. feed vẫn loại hidden và xếp displayTime/id giảm dần.
- truyền cả `sourceId` và `facultyId` cho feed thì lấy giao hai điều kiện. không có `facultyId` giữ hành vi cũ. ID sai định dạng trả 400 `INVALID_FACULTY_ID`, khoa không tồn tại trả 404 `FACULTY_NOT_FOUND`; không âm thầm trả tin chung khi người dùng chọn sai khoa.
- cursor v1 thêm trường nội bộ tùy chọn `c` là khoa; cursor buộc cả nguồn và khoa. cursor cũ không có `c` vẫn dùng với request không lọc khoa; đổi/bỏ khoa hoặc nguồn thì bắt đầu lại phân trang. rollback về server cũ có thể cần tải lại feed vì cursor có trường mới; không sửa thuật toán/thư viện HMAC.
- tái sử dụng bảng/khóa M02, không sửa V1/V2, không cần migration mới cho read filter. bảng nguồn chưa được gắn khoa hoặc đánh dấu chung thì không được tự coi là nguồn chung.
- chỉ thêm API đọc; POST/PUT/PATCH/DELETE ở faculty/source vẫn không được phép. admin auth/API ghi, Page registry động thuộc M05-T05/T06; UI chọn khoa/admin thuộc M06. chưa có theo dõi nhiều khoa mỗi request hoặc tài khoản sinh viên.
- khoa là bộ lọc bảng tin công khai, không phải ranh giới truy cập nội dung riêng tư. snapshot phân trang giới hạn firstSeenAt; thay ngày đăng hoặc liên kết khoa–nguồn trong lúc duyệt có thể cần tải lại feed, không hứa snapshot cấu hình xuyên nhiều HTTP request.

**gap thiết kế UX D-23, chưa đổi OpenAPI/runtime:** đề xuất tab Tất cả/Toàn trường/Khoa cần common-only và faculty-only bên cạnh common+faculty hiện có. request thiếu facultyId hiện trả mọi nguồn (tương thích cũ), không phải chỉ nguồn chung. phải thêm scope/filter và scope cursor đúng ở backend, cập nhật OpenAPI/test trước khi triển khai tab/first visit ở M06; không lấy một trang feed tổng rồi lọc client, gây thiếu tin/phân trang rỗng. cách đặt tên tham số chưa chốt.

## impact note M03 (D-19)

- bổ sung field `sourceKind` (`FACEBOOK_PAGE` | `WEBSITE`) vào `Announcement` (`AnnouncementView`, `openapi/v1.json`, `fixtures/feed-page.json`) để FE M06 hiển thị badge loại nguồn ngay trên card tin mà không cần join client-side với `/api/v1/sources`. chưa có consumer FE phát hành nên không phá vỡ tương thích.
- bổ sung fixture `fixtures/problem.json` cho phản hồi lỗi RFC 9457 (`application/problem+json`) và ràng buộc `code` theo `^[A-Z0-9_]{1,64}$`.
- bổ sung migration cộng thêm [V2__read_api_hardening.sql](../backend/src/main/resources/db/migration/V2__read_api_hardening.sql) (không sửa V1): cột `announcements.hidden_at` để soft-hide khỏi feed công khai, partial index feed, chặn userinfo `@` trong authority URL và kiểm tra `last_attempt_at >= last_success_at` trên `sources`.
- cursor v1 ký HMAC-SHA256 (`<base64url(payload)>.<base64url(hmac)>`), vẫn là chuỗi opaque `<= 2048` ký tự theo contract. `stale` của `/api/v1/sources` mặc định `app.sources.stale-after=PT2H` (2 giờ, cấu hình được).

## quyết định anh đã trả lời

- thiếu ngày: `publishedAt=null`, `displayTime=firstSeenAt`, `dateBasis=FIRST_SEEN`; FE ghi **“phát hiện”**, không giả ngày đăng. có ngày thì `displayTime=publishedAt`, `dateBasis=PUBLISHED`.
- trộn nguồn, xếp `displayTime DESC, id DESC`; `lastSeenAt` không dùng để đẩy bài cũ lên. DB giữ tất cả bài thu được và caption đầy đủ; web chỉ nhận trích đoạn + link gốc.

## quy ước kỹ thuật được chọn cho M02

- REST `GET /api/v1/announcements`: `limit` mặc định 20, từ 1–100; `sourceId` tùy chọn; cursor opaque tối đa 2048 ký tự. thiếu/không hợp lệ trả problem JSON HTTP 400, DB lỗi HTTP 503. M03 phải kiểm tra input, không nối SQL từ cursor.
- cursor v1 chứa snapshot UTC, cặp khóa `displayTime/id` cuối và source filter. keyset so tuple bằng PostgreSQL, không suy độ mới từ ID. `snapshotAt` giới hạn `firstSeenAt <= snapshotAt` để bài mới vào sau không chen trang. sửa ngày của bài trong lúc phân trang có thể làm bài đổi vị trí; tải lại feed để đối chiếu, không hứa snapshot MVCC qua nhiều HTTP request.
- timestamp lưu `timestamptz` độ chính xác microsecond, JSON ISO-8601 UTC; FE hiển thị giờ Việt Nam. cursor lấy thời gian đã lưu DB. `firstSeenAt` cố định từ lần nhận đầu; ngày nguồn được sửa thì giữ phiên bản cũ.
- nhãn từ tiêu đề nguồn hoặc dòng caption đầu, tối đa 160 code point; thiếu nội dung dùng nhãn trung tính. excerpt plain text tối đa 280 Unicode code point (nếu thêm dấu … vẫn nằm trong 280); không AI/OCR/HTML thô. đây là giới hạn kỹ thuật em chọn, không phải yêu cầu số ký tự do anh đưa ra.
- nguồn công khai chỉ lộ trạng thái an toàn, thời gian và mã warning. không lộ cursor nguồn, raw JSON, stack trace, headers hoặc secret. `OK` không khẳng định Facebook trả đủ mọi bài; `stale` tính theo chính sách freshness M03/M05.
- `/api/v1/sources` trả mảng Source; `/api/v1/public-config` trả PublicConfig. Telegram mặc định disabled/url null; chưa chọn hoặc tự tạo kênh. CTA/đích gửi và bật thật thuộc M07.

## contract adapter

### impact note M04

- `SourcePost` thêm `publicationPrecision` (`UNKNOWN`, `DAY`, `SECOND`) để ngày nhãn CTSV không bị hiểu là giờ đăng thật. constructor Java 8 tham số cũ giữ tương thích; JSON thiếu field suy `UNKNOWN` khi ngày null, còn lại `SECOND`. nguồn website mới phải truyền `DAY` rõ ràng. đây là contract nội bộ, chưa thêm vào public DTO/API.
- M04 chỉ xuất mẫu adapter, **chưa nhập mẫu website vào DB**. M05-T01 phải thêm migration mới lưu precision và cập nhật public DTO/OpenAPI/tests trước khi bật ingest website; không sửa V1/V2, không đánh dấu timestamp 00:00 là giờ đăng thật. M06 hiển thị ngày, ẩn giờ khi `DAY`.
- lỗi nguồn bổ sung `BLOCKED` và `BUDGET_EXHAUSTED`; boundary `UNKNOWN` vẫn được giữ cùng dữ liệu đã đọc. warning API Facebook là tình trạng dữ liệu nguồn, không phải cảnh báo antivirus.
- lượt đối chiếu thật thấy Facebook đổi alias `pfbid...` dù numeric ID/nội dung/ngày không đổi. Java dùng permalink ổn định `https://www.facebook.com/{handle}/posts/{numericId}`, khác có chủ ý với baseline Python ưu tiên alias; media reference Facebook cũng dùng link ổn định này. M05 cần coi chuẩn hóa alias của dữ liệu lịch sử là thay đổi kỹ thuật, không phát thông báo “bài mới” và không dùng URL làm khóa chống trùng.
- cursor adapter khác cursor public API: website/FB dùng envelope version 1, buộc đúng nguồn, tối đa 8192 ký tự; không expose public. đây là trạng thái tiếp tục đọc, không chứng nhận toàn vẹn hoặc độ bao phủ. M05 cần lưu/khôi phục theo source; không đưa URL do người dùng tự nhập thẳng vào transport.

Java ở `crawler/src/main/java/vn/sgunotice/crawler/model` và `spi`. request `pageSize=5` là gợi ý; nhận 6 phải trả đủ 6. SourcePage giữ warning và boundary `MORE / END_REPORTED / UNKNOWN`; `END_REPORTED` chỉ là điều nguồn trả, không chứng nhận độ bao phủ. lỗi nguồn dùng mã lỗi, không biến lỗi thành danh sách rỗng thành công.

`NO_CAPTION` khác `UNAVAILABLE`: bài thực sự không caption khác parser chưa đọc được. không dùng caption rỗng để ghi đè bản tốt; quy tắc ingestion M03/M05 thực hiện. media giữ reference, không tải/OCR. URL validation của model chỉ kiểm tra HTTPS/credentials; allowlist/redirect/budget chống SSRF thuộc transport M04, chưa được model này bảo đảm.

## schema và chính sách nhập

[migration V1](../backend/src/main/resources/db/migration/V1__notice_schema.sql): faculties, sources, source_faculties, announcements, announcement_revisions, crawl_runs, source_checkpoints, notification_policies và notification_outbox. không seed nguồn bật sẵn, post thật hoặc target bí mật. `sgu-cntt` trong public fixture là key nội bộ, không tuyên bố là mã khoa chính thức của trường.

- unique `(source_id, external_id)`; source dùng ID ngoài, không suy ID/ngày từ vị trí feed. cùng ID ngoài ở hai nguồn không tự gộp. index feed có tie-break UUID. bài không thấy ở lượt sau không bị xóa.
- revision snapshot giữ nội dung/ngày/media/link cũ; checkpoint FK bảo đảm cùng nguồn với run. chỉ service M05 được tiến last-completed sau run thành công; FK không tự kiểm tra nội dung/budget nguồn.
- import ban đầu/backfill không tạo thông báo; DB không có trigger tự tạo outbox. policy mặc định disabled, bật phải có mốc thời gian rõ. M07 chỉ xét bài đủ điều kiện sau mốc bật; ngày chưa rõ chưa tự gửi. không tự suy cutoff hoặc channel của anh.
- post, revision và outbox hợp lệ phải cùng transaction khi ingestion được làm; unique outbox `(announcement,event,target)` chống trùng yêu cầu, không hứa Telegram exactly-once. timeout gửi không chắc có trạng thái `UNCERTAIN` để xử lý.

`tests/contract/check_fixtures.py` kiểm tra phần schema dùng trong fixtures và trường hợp payload sai; không thay full OpenAPI validator. JUnit kiểm tra DTO/source serialization và migration/JPA/constraint trên PostgreSQL thật. xem [nơi test M02](../test/M02/README.md); chỉ gọi hoàn thành sau khi suite thật đã qua.
