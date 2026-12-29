# 06 — quyết định và phần còn mở

**cập nhật: 29/12/2026.** đây là sổ tra cứu để không hỏi lại yêu cầu đã thống nhất. quy tắc chi tiết đặt ở tài liệu được dẫn, không sao chép thành nhiều đặc tả riêng.

## quyết định hiện hành

| mã | nội dung đã thống nhất | nơi ghi chi tiết |
| --- | --- | --- |
| D-01 | thí điểm sinh viên khoa CNTT SGU; có thể mở thêm khoa sau | [sản phẩm](01_PRODUCT.md) |
| D-02 | bảng tin công khai, sinh viên chưa cần đăng nhập, không AI; Telegram cơ bản theo D-11. phạm vi ban đầu không Admin UI được mở rộng bởi D-22 cho quản lý khoa/nguồn của chủ dự án | [sản phẩm](01_PRODUCT.md) |
| D-03 | trộn tin theo ngày đăng mới → cũ, giữ link gốc, có phân trang lịch sử | [sản phẩm](01_PRODUCT.md) |
| D-04 | kho giữ toàn bộ bài hợp lệ thu được; 5 bài không phải giới hạn DB/web | [workflow](02_WORKFLOW.md) |
| D-05 | Facebook: mỗi giờ kiểm tra một nhóm 5 bài/Page; cả nhóm đều mới thì đọc tiếp | [workflow](02_WORKFLOW.md) |
| D-06 | chống trùng theo ID trong toàn kho; nhận biết nội dung sửa; không bỏ phiếu cả file A/B/C làm mặc định | [workflow](02_WORKFLOW.md) |
| D-07 | nguồn lỗi giữ dữ liệu cũ, có giới hạn retry và cảnh báo; chưa hứa không bỏ sót | [vận hành](04_OPERATIONS.md) |
| D-08 | hai Page do anh cung cấp; anh không có quyền quản trị, chưa có Apify; không phụ thuộc tài khoản/cookie Facebook cá nhân | [kỹ thuật](03_TECHNICAL_PLAN.md) |
| D-09 | an toàn trước thực thi: rà mã/phụ thuộc, quét và cô lập; không vô hiệu hóa antivirus để chạy | [vận hành](04_OPERATIONS.md) |
| D-10 | sau mỗi buổi làm việc phải cập nhật hồ sơ, trạng thái và bằng chứng; không chỉ để quyết định trong chat | [quy tắc tài liệu](README.md) |
| D-11 | anh yêu cầu web gọn kiểu portfolio, nút tích hợp Telegram; channel + outbox là cách em đề xuất, chưa có bot chạy | [ý tưởng](../idea/01_PROJECT_IDEA.md), [mô hình](07_ARCHITECTURE.md) |
| D-12 | anh chọn Java Spring Boot, PostgreSQL/JPA/migration, Redis, GitHub/Docker Compose/CI/CD; ưu tiên port Java nhưng được giữ Python nếu chưa đạt | [tech stack](03_TECHNICAL_PLAN.md) |
| D-13 | ngân sách thuê dịch vụ 0đ, ban đầu 1–2 người dùng, FE React/Next.js; tách FE/BE/Ops; phương án cụ thể giao em đề xuất | [tech stack](03_TECHNICAL_PLAN.md) |
| D-14 | triển khai theo milestone có task/test/bằng chứng, giữ tiến độ giữa conversation; unit ở module, test liên phần và CI ở root tests | [roadmap](08_MILESTONES.md), [progress](../progress/README.md) |
| D-15 | M01 ghim toolchain/lockfile và builder digest; kiểm chứng local bằng Docker tách khỏi Java/Node host; đã đạt GitHub CI thật trên main/PR #5 | [lệnh local/CI](../ops/local/README.md), [toolchains](../ops/toolchains.json), [M01-T03](../progress/tasks/M01-T03.md) |
| D-16 | anh cung cấp repo private `hungtintran89-code/LastestEventSchool` và yêu cầu push main; giữ README dự án, không đổi visibility, không đưa secret/cache/repo cách ly lên Git | [bằng chứng GitHub](../progress/evidence/M01-github-validation.json) |
| D-17 | M02 chốt contract đọc/adapter, thiếu ngày dùng `publishedAt=null`/`displayTime=firstSeenAt` (`FIRST_SEEN`, nhãn “phát hiện”), web hiện trích đoạn <= 280 code point + link gốc, DB giữ đầy đủ nội dung, Flyway V1 9 bảng không trigger outbox và kiểm chứng trên PostgreSQL 17 tạm | [contracts](../contracts/README.md), [V1 schema](../backend/src/main/resources/db/migration/V1__notice_schema.sql), [M02-validation](../progress/evidence/M02-validation.json) |
| D-18 | anh yêu cầu tổ chức backend Java Spring Boot theo mô hình 3 lớp chuẩn (`controller`, `service`, `repository`, `entity`, `dto`) thay cho chia package-by-feature | [mô hình](07_ARCHITECTURE.md) |
| D-19 | anh chốt phân trang **Keyset Cursor** (M03 ký HMAC-SHA256 + ràng buộc `sourceId`), giao em quyết nâng cấp contract thêm `sourceKind` vào `AnnouncementView`/`openapi/v1.json` và thêm Flyway V2 cộng thêm (`announcements.hidden_at`, partial feed indexes, chặn URL `@`, kiểm tra timestamp nguồn); khóa Actuator/Whitelabel + `SecurityHeadersFilter` và dùng ngưỡng stale mặc định cấu hình được `PT2H` | [contracts](../contracts/README.md), [V2 hardening](../backend/src/main/resources/db/migration/V2__read_api_hardening.sql), [M03-validation](../progress/evidence/M03-validation.json) |
| D-21 | đã được D-22 thay thế: ý tưởng sinh viên tự thêm Page Facebook không còn áp dụng. giữ mã để tra lịch sử, không triển khai luồng thêm nguồn công khai theo quyết định cũ | [sản phẩm](01_PRODUCT.md), [session log](../progress/SESSION_LOG.md) |
| D-22 | admin (chủ dự án) thêm khoa và cấu hình nguồn/Page; người dùng chỉ chọn khoa có sẵn để theo dõi, không thêm/sửa khoa hoặc nguồn. website chung vẫn do hệ thống/admin cấu hình. chức năng admin cần xác thực/phân quyền riêng; chưa chốt cơ chế đăng nhập, một/nhiều khoa hay đồng bộ lựa chọn giữa thiết bị | [sản phẩm](01_PRODUCT.md), [ý tưởng Facebook](../idea/04_FACEBOOK_COLLECTION_IDEA.md) |
| D-23 | anh làm rõ nguồn chung: website Thông tin Đào tạo + Phòng Đào tạo + CTSV và Page chính Trường Đại học Sài Gòn; mỗi khoa có Page Facebook riêng. đã hỏi và anh xác nhận Page công khai, không phải Group. FIT không được tự coi là nguồn chung. giao diện lần đầu xem chung, nhớ khoa, ba chế độ Tất cả/Toàn trường/Khoa là đề xuất UX, chưa phải tính năng đã code hoặc lựa chọn đã chốt của anh | [sản phẩm](01_PRODUCT.md), [thiết kế](../idea/02_DESIGN_IDEA.md) |

## thay thế các ý tưởng cũ

**D-24 — M05, 29/12/2026:** anh chọn một tài khoản admin riêng dùng username/password + session cookie, không đăng ký công khai; cho phép thử 2 Page SGU/CNTT + CTSV trên DB cô lập. [đầu vào](../progress/M05_INPUTS.md). em chọn khóa advisory session PostgreSQL thay ShedLock, Jedis thay Lettuce, mặc định lịch/cache/admin tắt đến khi operator cấu hình. lý do và cách chạy ở [thiết kế](11_M05_IMPLEMENTATION.md), [runbook](12_M05_RUNBOOK.md). đây là lựa chọn triển khai kỹ thuật, không gán thành nguyên văn yêu cầu của anh.

**D-25 — M06, 29/12/2026:** anh chốt cho giao diện M06: (1) một thanh chọn khoa đa chọn — mặc định lần đầu là **Toàn trường + Khoa CNTT**, mở ra có thể tích nhiều khoa cùng lúc hoặc bỏ tích hết để chỉ xem Toàn trường (nhớ trên trình duyệt); (2) Telegram hiện trạng thái **chưa kích hoạt**; (3) bổ sung khu vực gửi **góp ý nâng cấp về cho Admin** lưu PostgreSQL (Flyway V4, `POST /api/v1/feedback` có giới hạn tần suất chống spam + honeypot, quản lý trong `/admin`); (4) trang `/admin` **ẩn hoàn toàn** khỏi giao diện sinh viên (chỉ truy cập trực tiếp URL `/admin`); (5) giao em quyết định kỹ thuật FE (CSS thuần + Design Tokens theo Stitch, bỏ hoàn toàn Tailwind/font CDN ngoài, hiện trích đoạn ngắn 2–3 dòng trên thẻ tin) và chạy E2E trình duyệt thật bằng Playwright container ghim digest. đây là nâng cấp bổ sung tương thích ngược cho OpenAPI v1 (`facultyIds`, `commonOnly`, `POST /api/v1/feedback`).

cập nhật M04 ngày 29/12/2026 — **D-20**: đầu vào 4 nguồn, thông báo + hoạt động sinh viên, mẫu 5–10 mới nhất theo [xác nhận của anh](../progress/M04_INPUTS.md). đã port adapter sang Java và chạy mẫu cả 4 nguồn; giữ Python baseline nguyên vẹn. WEBSITE date-only thêm precision nội bộ, permalink Facebook chuẩn hóa theo numeric ID vì alias biến động; [impact](../contracts/README.md). các ngưỡng sample, giới hạn không đọc PDF/OCR và lựa chọn kỹ thuật là quyết định triển khai của em, không ghi thành lựa chọn do anh nói. [báo cáo M04](10_M04_COLLECTORS.md) không đóng gate ổn định M09.

| nội dung trước đây | trạng thái mới |
| --- | --- |
| lịch Facebook 2–3 lần/ngày | được thay bằng mỗi giờ; M05 có scheduler, mặc định tắt và chưa polling dài ngày |
| mỗi lượt chỉ lưu 5 bài, web chỉ có 5 bài | đã được anh làm rõ: 5 là nhóm kiểm tra; lịch sử không bị giới hạn |
| A/B/C chọn file được hai lượt trả giống nhau | không dùng mặc định; phản hồi giống nhau không chứng minh đầy đủ |
| Facebook chỉ thêm tay ở giai đoạn sau | đã có collector thử nghiệm; tích hợp vào sản phẩm còn phải triển khai/kiểm chứng |
| URL cũ thì bỏ qua luôn | không tạo trùng nhưng vẫn kiểm tra nội dung sửa |
| mọi hình thức thông báo để sau v1 | anh bổ sung tích hợp Telegram cơ bản; web push/cá nhân hóa vẫn để sau |
| sinh viên tự thêm link Page Facebook của khoa (D-21) | D-22: chỉ admin thêm khoa/nguồn; sinh viên chỉ chọn khoa để theo dõi |

## phần cần hoàn thiện trước khi giao code toàn bộ

đây là danh sách đầu việc thiết kế, **không phải bộ câu hỏi bắt anh trả lời ngay**. tiếp tục bàn từng mục và ghi kết quả tại tài liệu sở hữu; không dùng suy đoán làm quyết định đã chốt.

| mã | đầu ra còn thiếu | nơi cập nhật | chặn bước |
| --- | --- | --- | --- |
| T-01 | đã hoàn thiện M01: toolchain/lock, scaffold, script, build/test local và GitHub main/PR; đầu vào hạ tầng tiếp tục ở T-05 | [tech stack](03_TECHNICAL_PLAN.md), [M01-T03](../progress/tasks/M01-T03.md) | đã giải quyết |
| T-02 | phần schema/unique/index, thiếu ngày, REST/DTO và `SourceAdapter` đã đóng xong tại M02 (`D-17`); còn hành vi nút CTA Telegram, đích gửi và mốc bật thuộc M07 (`B-02`) | [contracts](../contracts/README.md), [M02-T04](../progress/tasks/M02-T04.md), [mô hình](07_ARCHITECTURE.md) | M07 Telegram |
| T-03 | M05 đã cụ thể hóa và test K0 bền, budget/khóa/cursor/retry/spool; kết quả live theo STATUS, độ bao phủ dài ngày còn ở T-06/M09 | [thiết kế](11_M05_IMPLEMENTATION.md) | đo thêm trước production |
| T-04 | M04 đã xác minh FIT/CTSV bằng HTML thật và mẫu 5 mục/nguồn, giữ batch dư; PDF chỉ tham chiếu, chưa quét lịch sử sâu. budget/recovery lịch sử thuộc T-03/M05 | [kết quả M04](10_M04_COLLECTORS.md) | đã giải quyết phạm vi adapter M04 |
| T-05 | ngân sách đã rõ 0đ; còn máy/domain/đường CD, secrets, Telegram target, nơi backup ngoài máy và kiểm chứng giới hạn tài nguyên | [vận hành](04_OPERATIONS.md) | chạy user thật |
| T-06 | tiêu chí chấp nhận có số đo: tập bài đối chiếu, độ trễ, xử lý bài bỏ sót và điều kiện bật nguồn Facebook public | [checklist](05_IMPLEMENTATION_CHECKLIST.md) | nghiệm thu/ra mắt |

## cách ghi thay đổi tiếp theo

`T-01` → M01; `T-02` → M02/M07; `T-03` → M05; `T-04` → M04; `T-05` → M08; `T-06` → M09. milestone chưa done không được dùng để ngầm đóng `T-*`. đã thấy HTML/ảnh Stitch trong workspace; React foundation đã build ở M01, chuyển thiết kế Stitch đầy đủ còn ở M06.

anh đã trả lời bộ câu hỏi stack; kết quả ở [tech stack](03_TECHNICAL_PLAN.md). React/Vite/TypeScript và Maven foundation/CI đã nghiệm thu trong M01; Tailwind/feed REST/Flyway/scheduler/ShedLock theo milestone sau. `T-01` đã đóng bằng bằng chứng run GitHub thật, không suy kết quả remote từ local.

ghi ngày, mã quyết định, nội dung mới, quyết định bị thay thế, lý do ngắn, file bị ảnh hưởng và tình trạng triển khai. chỉ thêm mục `T-*` khi thật sự phát sinh khoảng trống mới. sau khi giải quyết một mục, giữ dấu vết và chuyển nó sang đã hoàn thiện thay vì xóa lịch sử.
