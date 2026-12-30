# lịch sử phiên làm việc

## 28/12/2026 — tạo lộ trình và nền bàn giao

- rà hồ sơ sản phẩm/stack/workflow và công cụ 0.2.2; không đổi mã collector đã rà soát.
- đã thấy `code.html` và `screen.png` tại root. đọc HTML như văn bản, xem ảnh; HTML có Tailwind CDN, cần chuyển thành build FE tại M06, chưa chạy script trang.
- tạo lộ trình M00–M09, cây thư mục, progress state, vị trí test và CI kiểm tra cấu trúc; kết quả kiểm chứng được ghi tại STATUS/task M00-T04 sau khi chạy.
- chưa có ứng dụng Java/React, migration, crawler Java hoặc CD hoạt động. bản ghi 49 test cũ là bằng chứng của Python, không phải test app mới.
- kết quả M00: 14 guard test local qua; kiểm tra kế hoạch/STATUS/matrix và tài liệu đạt. task M00-T04 có chi tiết lỗi Windows đã xử lý; bản tóm tắt ở `progress/evidence/M00-validation.json`.
- checkpoint chuyển sang M01-T01; M01 vẫn planned, chưa tự bắt đầu cài/scaffold ứng dụng.

## 28/12/2026 — triển khai nền ứng dụng M01

- anh yêu cầu bắt đầu milestone tiếp theo; đã nêu phạm vi M01 trước khi sửa. không thực hiện cả roadmap hoặc triển khai dịch vụ công khai.
- ghim Maven/Wrapper/Boot/Node/npm/TypeScript, npm lock và hai image official theo digest. không thay Java 8/Node host; thực thi trong Docker non-root, mount hẹp, không home/secret/socket hoặc public host port.
- tạo Maven parent + crawler library + backend Spring Boot health, React/Vite với loading/error/retry/cancel và màn hình trống trung thực. chưa chuyển UI Stitch đầy đủ hoặc viết crawler Java.
- đã rà metadata/nguồn/checksum, Defender quét tooling staging/frontend/cache Maven và namespace dependency tải bổ sung, không phát hiện mối đe dọa trong các lượt quét. npm ci tắt install scripts, audit có 0 advisory lúc chạy; không coi đó là bảo đảm tuyệt đối hoặc CVE attestation cho toàn Maven cache.
- sửa cache chuẩn bị formatter/test runner ngoài BOM, mount target riêng cho Spotless, probe health groups hợp lệ, Vite loopback giữ bảo vệ host và log UTF-8/report lỗi trên Windows. bỏ Mockito chưa dùng để tránh inline agent trong HTTP tests.
- kết quả: 9 test FE, 3 test health HTTP, 17 guard tests qua; FE format/lint/typecheck/build, Maven reactor offline + lệnh CI java-build, wrapper bootstrap/offline và HTTP integration FE proxy → backend jar đều đạt. không có test bị skip để tạo pass; crawler chưa có test nghiệp vụ.
- viết Application checks, mở rộng Project checks và Dependabot Maven/npm; thêm hướng dẫn local/profile/env/artifact tại ops/local, cập nhật tài liệu và registry suite. artifact/hash cùng giới hạn ở `progress/evidence/M01-validation.json`.
- anh trả lời đang tạo repo, chưa có URL. M01-T01/T02/T04 done; **M01-T03 blocked chỉ ở nghiệm thu PR/GitHub Actions thật**. M01 chưa done, checkpoint tiếp tục T03; không push/merge/deploy và chưa bắt đầu M02. khi có repo, đọc task T03 rồi nối và xác minh hai workflow, không scaffold lại.

## 28/12/2026 — nối repo và nghiệm thu GitHub M01

- anh cung cấp lệnh push tới `hungtintran89-code/LastestEventSchool`. đã xác minh repo private/trống, quyền push và default main; giữ README dự án thay vì append heading mẫu GitHub.
- khởi tạo Git/nối origin; rà tập file có thể đưa lên bằng rule không in giá trị secret. cache, dependency/build, token Apify, repo cách ly và helper phiên riêng bị bỏ qua. đặt LF cho nguồn, giữ byte archive/runtime với `-text`; 28 blob trong index khớp manifest.
- push foundation lên main `6a55f51`: Project checks và Application checks thành công trên GitHub. tạo PR #5 từ `chore/m01-github-verification`; cả hai workflow pull_request trên `3d1bc29` cũng thành công, bao gồm FE build/tests, Maven wrapper/reactor/health và FE proxy integration.
- M01-T03 và B-04 được đóng bằng run thật tại `progress/evidence/M01-github-validation.json`; M01 done, checkpoint **M02-T01 planned**. hồ sơ bàn giao được CI kiểm tra lại trước tích hợp về main theo yêu cầu push repo. chưa tự bắt đầu contract/schema hoặc triển khai dịch vụ.

## 28/12/2026 — làm rõ M01 và thêm nơi test theo milestone

- theo yêu cầu mới của anh, tạo `test/M00` đến `test/M09`, mỗi folder có README/kịch bản để bổ sung. M00/M01 có runner gọi suite hiện có; unit JUnit/Vitest giữ ở module, không sao chép hoặc coi Markdown là test tự động đã pass.
- bổ sung Compose preview local dùng image/dependency đã kiểm chứng, chỉ frontend tại loopback 127.0.0.1:5173, backend trong network internal. đây là bản xem nền M01, không thay scope deploy M08.
- checkpoint tiếp tục vẫn M02-T01 planned; thay đổi bổ sung này chưa triển khai contract/schema hoặc chức năng thu thập nguồn.
- kiểm chứng bổ sung: Compose config hợp lệ; UI tại 127.0.0.1:5173 trả HTTP 200, proxy health UP; chỉ frontend có host port loopback, backend không publish. runner M00 chạy 14 guard test cùng plan/doc validator thành công; runner M01 đã kiểm tra danh sách lệnh, chưa chạy lại toàn bộ app suite trong lần tổ chức folder này. thay đổi hiện lưu local, chưa commit/push.

## 28–29/12/2026 — hoàn tất kiểm chứng M02 (hợp đồng dữ liệu và schema)

- hoàn thiện runner `test/M02/run.py`, kích hoạt suite `contracts-and-db` trong `tests/test-matrix.json` và bổ sung bắt buộc 2 gate M02 (`check_fixtures.py`, `database_checks.py`) trong `tests/ci/check_application.py`.
- nạp dependency JPA/Flyway/PostgreSQL theo BOM Boot 4.2.1 vào `.cache/m2` bằng `java-resolve`, quét Windows Defender trên `.cache/m2` (0 mối đe dọa, exit code 0) trước khi thực thi test.
- kiểm chứng thực tế: `check_fixtures.py` (3 public fixtures + 2 negative cases), `ops/local/foundation.py java-check` (offline Spotless + 6 `SourceContractTest` + 3 `FoundationHealthTest` + 5 `PublicContractTest`), `ops/local/database_checks.py` trên PostgreSQL 17.12 digest-pinned dùng tmpfs nội bộ (`DatabaseContractIT` 16/16 pass, tổng 30/30 JUnit pass, không mount Docker socket, không host port) và hồi quy `foundation_smoke.py` (`prod,foundation` + `node_modules` chỉ đọc, `checks_passed: true`).
- đóng M02-T01..T04 bằng bằng chứng tại `progress/evidence/M02-validation.json`, ghi `D-17` vào `docs/06_DECISIONS.md` (giữ phần CTA/đích Telegram ở M07/`B-02`). checkpoint chuyển sang **M03-T01 (planned)**; chưa push PR M02 lên GitHub và chưa tự bắt đầu code M03.
- tổ chức lại `backend/src/main/java/vn/sgunotice/` theo mô hình 3 lớp Java Spring Boot chuẩn (`controller`, `service`, `repository`, `entity`, `dto`) theo yêu cầu anh (`D-18`), xóa các package feature cũ (`announcement/`, `source/`, `config/`), đồng bộ `docs/07_ARCHITECTURE.md`, chạy lại sạch Spotless (14 file backend + 10 file crawler), `test/M02/run.py` (PostgreSQL 17.12, 30/30 JUnit pass) và `foundation_smoke.py` (`checks_passed: true`), cập nhật lại SHA-256 artifact trong `progress/evidence/M02-validation.json`.

## 28–29/12/2026 — hoàn tất M03 (kho dữ liệu, import và API đọc) và pentest M03

- chốt các nâng cấp kỹ thuật cho M03 (`D-19`): giữ **Keyset Cursor** ký HMAC-SHA256 kèm ràng buộc `sourceId` (`CursorCodec`), bổ sung `sourceKind` vào `AnnouncementView` + `contracts/openapi/v1.json` + `contracts/fixtures/feed-page.json`, thêm `problem.json`, và tạo migration cộng thêm `V2__read_api_hardening.sql` (`announcements.hidden_at`, 2 partial feed indexes, chặn URL `@` trên 3 bảng, kiểm tra `last_attempt_at >= last_success_at` trên `sources`) mà không sửa V1 đã áp dụng; dùng 0 dependency Maven mới.
- **M03-T01:** triển khai `ArchiveImportService`, `ContentHasher`, `ArchiveImportRunner` (tắt mặc định, `dry-run=true` mặc định), `AnnouncementRevisionEntity`/`Repository`, `CrawlRunEntity`/`Repository`; kiểm chứng thật trên PostgreSQL 17.12 với `experiments/facebook_archive.json` (2 nguồn `enabled=false`, 48 bài, re-import idempotent 0 trùng, giữ lịch sử revision, chống hạ cấp caption, 0 dòng `notification_outbox`).
- **M03-T02:** triển khai đầy đủ 3 lớp (`AnnouncementController`, `SourceController`, `PublicConfigController`, `ApiExceptionHandler` trả RFC 9457 `application/problem+json`, `FeedReadService`, `SourceStatusService` ngưỡng stale `PT2H`, `PublicConfigService`), bổ sung `SecurityHeadersFilter` và khóa Actuator/Whitelabel trong `application.yml` (đồng thời đóng `M01-SEC-09` & `M01-SEC-10`, đưa `test/M01/pentest_m01.py` lên 10/12 PASS).
- **M03-T03 & M03-T04:** hoàn thiện 53 JUnit tests (`database_checks.py` 47 backend + 6 crawler pass), smoke end-to-end trên artifact JAR thật (`tests/integration/read_api_smoke.py` gồm CLI dry-run/import/re-import, REST API và ngắt PostgreSQL thật trả HTTP 503 `STORAGE_UNAVAILABLE`), đăng ký `test/M03/run.py` + `tests/test-matrix.json` + `application-checks.yml`, bổ sung proxy `/api` vào `frontend/vite.config.ts` (đã qua `frontend-check` & `foundation_smoke.py`), cập nhật tài liệu chạy local cho FE.
- **Pentest không nhân nhượng M03 (`test/M03/pentest_m03.py`):** 12/12 PASS (0 FAIL, 0 ERROR) trên backend JAR + PostgreSQL 17.12 sống trong mạng Docker `--internal` (SQLi, cursor bit-flip/forged/replay/DoS, hidden row isolation, XSS/control char strip, CLI path traversal/malicious URL, caption downgrade, HTTP method tampering kể cả raw `TRACE`, Actuator/Whitelabel lockdown, security headers audit, real DB-down 503, static 3-layer/SQL audit).
- đóng M03 (`done`, 4/4) với bằng chứng tại `progress/evidence/M03-validation.json`, chuyển checkpoint sang **M04-T01 (planned)**; chưa commit/push hay tự khởi chạy M04.

## 29/12/2026 — review M00–M03, sửa lỗi và hoàn thành M04

- thực hiện theo yêu cầu review nhiều khía cạnh/pentest local rồi làm M04. đầu vào anh đã chốt ở `M04_INPUTS.md`: 2 Page + FIT + CTSV, thông báo/hoạt động, mẫu 5–10 mục mới nhất, giữ batch dư; không cần hỏi thêm trong phạm vi này.
- review tái hiện 4 lỗi bằng test đỏ trước vá: archive cũ ghi đè bản mới, mất ngày đã biết, PARTIAL hạ cấp caption, parent-symlink vượt allowed directory. thêm khóa import/giới hạn UTF-8, sửa freshness/406/regex excerpt/FE deadline/MIME, củng cố Docker tmpfs và audit runtime. chi tiết `docs/09_REVIEW_M00_M03.md`, `M03-T05`, evidence review riêng 62 Java/13 FE/22 CI tại thời điểm đó. đánh giá lại nhãn static pentest cũ, không coi policy pass là chứng nhận exploit/production; không thử xâm nhập nguồn ngoài.
- M04 port MIT protocol/parser sang Java, giữ nguyên runtime/hash Python cũ; Python parser thực chạy offline làm expected. thêm Jsoup ghim phiên bản, fixture CTSV/FIT thật đã làm sạch, không script/account/cookie/proxy/PDF download/OCR. FIT live đầu lỗi theme selector, sửa theo Thim HTML thật; không xóa lượt thất bại.
- phát hiện Facebook đổi pfbid alias khi cùng ID/caption/ngày; canonical numeric permalink ổn định và regression test. website DAY precision là thay đổi contract nội bộ có impact note; M05 phải persist + mở public DTO bằng migration mới trước ingest.
- final `database_checks.py`: 95 JUnit pass (39 crawler + 56 backend), 0 skip; packaged API/import smoke 48 bài idempotent, 0 outbox, DB-down 503; frontend proxy smoke pass, npm audit 0 advisory; 27 CI tests pass. Defender JAR/source/launcher không phát hiện mối đe dọa; OSV 79 runtime packages/0 advisory match; không bao phủ OS image/build plugins hoặc bảo đảm tuyệt đối an toàn.
- live cuối `experiments/m04/20261228T200802Z_all.json` exit 0: mỗi Page 6 bài, FIT 22, CTSV 15; giữ cả 49, preview 5/nguồn theo ngày giảm dần. 10 caption/timestamp trùng archive khớp; bài ảnh giữ link, PDF/17 FIT extras chưa đọc text được đánh dấu rõ. JSON/Markdown dễ xem ở `experiments/m04/latest_posts.*`, báo cáo `docs/10_M04_COLLECTORS.md`, evidence `M04-validation.json`.
- bổ sung hash/preflight cho exact JAR/launcher đã review/quét; thử binary/launcher thay đổi hoặc scan/audit fail đều bị chặn. dữ liệu mẫu chưa ghi DB, đăng web hay Telegram. không có scheduler/recovery và chưa đo bao phủ nhiều ngày; B-03 còn mở cho M09.
- khôi phục preview localhost hiện có sau build, áp dụng noexec; không deploy public, không đụng containers/data dự án khác. cập nhật điểm vào README/idea để không còn ghi sai “chưa có DB/API”; M02–M04 và các sửa chữa vẫn local, chưa chạy remote CI cho bản này.
- checkpoint tiếp theo **M05-T01 (planned)**, chưa tự bắt đầu M05. trước build lại trên Windows có thể cần `docker compose -f ops/local/preview.compose.yml stop backend` để nhả JAR mount; giữ source/hash review đúng artifact mới sau build.

## bổ sung yêu cầu D-21 — sinh viên khoa khác tự thêm Page Facebook

- anh làm rõ chỉ thêm link Facebook khoa, không phải cào website tùy ý; website khác dùng chung. cập nhật phạm vi sản phẩm/ý tưởng và sổ quyết định, bỏ giới hạn tuyệt đối “không mở nhiều khoa”.
- schema M02 đã có faculties/source_faculties/university_wide, nhưng M04 catalog Page vẫn cố định; thêm URL vào DB hiện chưa tự tạo được collector hoạt động. đây là thiết kế mở rộng, chưa code/test live thêm Page mới, không đổi trạng thái M04 hoặc tự bắt đầu M05.
- đề xuất dùng chung một collector/kho cho mỗi numeric Page ID, theo dõi cá nhân tách khỏi xác nhận nguồn khoa chính thức, có queue/lấy thử/quota và trạng thái lỗi rõ ràng. chưa chốt tài khoản/local storage, Telegram cá nhân hoặc thời điểm public tính năng.
- điểm còn cần phân loại: FIT là web CNTT; em đề xuất không mặc định đẩy tin FIT cho mọi khoa, trong khi CTSV/nguồn toàn trường dùng chung. chưa tự thay lựa chọn của anh; xem phần D-21 ở docs/01_PRODUCT.md trước khi triển khai phần phụ thuộc.

## D-22 — admin quản lý khoa, sinh viên chỉ chọn theo dõi (thay D-21)

- anh đổi quyết định: chỉ admin là chủ dự án thêm khoa và cấu hình nguồn; người dùng chỉ chọn khoa có sẵn để theo dõi. không triển khai form/endpoint sinh viên tự thêm Page. bản ghi D-21 ở trên là lịch sử đã bị thay thế.
- cập nhật sản phẩm, workflow, tech plan, ý tưởng và ghi chú phạm vi M06 để không giữ yêu cầu tự thêm nguồn công khai hoặc cấm toàn bộ Admin UI theo phạm vi cũ. admin cần xác thực/phân quyền backend; không suy ra sinh viên phải tạo tài khoản.
- một nguồn vẫn dùng chung kho bài/lịch lấy cho nhiều người theo dõi. phương án lưu lựa chọn một/nhiều khoa, đồng bộ thiết bị, cơ chế admin login và Telegram riêng chưa chốt; không tự quyết thành yêu cầu của anh.
- chỉ cập nhật hồ sơ, chưa code chức năng admin/chọn khoa hoặc thay trạng thái milestone. M05-T01 vẫn planned; khi lập task triển khai cần đọc D-22 trước. kiểm chứng bằng check_project và validate_docs, không ghi đã build/test chức năng mới.

## D-22 — sửa phần nền M03 và phân bổ phần còn lại theo milestone

- anh yêu cầu đánh giá mô hình admin quản lý khoa/nguồn, sửa ngay phần thuộc M00–M03, phần nhiều lớp thì làm đúng thời điểm. kiểm tra M02 đã có faculties/source_faculties/university_wide nên không sửa V1/V2 hoặc thêm migration vô ích; mở follow-up M03-T06 thay vì đổi lịch sử task đã done.
- hiện thực read-only `GET /api/v1/faculties`, optional facultyId trên announcements/sources, common OR linked source với EXISTS tránh trùng; sourceId kết hợp là giao điều kiện. unknown faculty trả 404, input lỗi 400; API cũ không lọc giữ tương thích. cursor v1 thêm scope khoa tùy chọn, giữ constructor/API cũ; không thay thuật toán mật mã.
- giữ 3 lớp controller/service/repository/entity/dto, thêm OpenAPI 1.1.0 + fixture khoa A/B tổng hợp. không seed khoa/nguồn thật hoặc credentials, không có API ghi công khai. UI và job vẫn chưa được code trong follow-up.
- kiểm chứng cuối: 105 JUnit pass (39 crawler, 66 backend), gồm 8 FacultyReadApiIT; 27 CI guard pass; 5 contract fixtures/3 negative cases pass. packaged importer/API smoke vẫn idempotent 48 bài/0 outbox; kiểm route khoa trống sau archive import và DB-down 503. Defender source/JAR cuối không phát hiện mối đe dọa; OSV 79 runtime/0 match, không thêm dependency. lần build đầu phát hiện constructor một test cũ cần service mới, đã sửa/test lại, không skip.
- cập nhật reviewed artifact hash chỉ sau scan/audit thật và kiểm lại guard; không thay output live M04 hoặc giả đã thử Page mới. evidence riêng progress/evidence/M03-T06-validation.json, giữ nguyên các bằng chứng M03/M04 lịch sử.
- thêm M05-T05 (nguồn/Page động), M05-T06 (admin auth/API quản lý); M06-T02 chọn khoa và M06-T05 admin UI. M06 thêm phụ thuộc M05. trình tự M05: T05 → T01 → T02 → T03 → T04 → T06; các task vẫn planned, chưa tự làm milestone sau.
- đóng M03-T06, checkpoint chuyển **M05-T05 (planned)**. thay đổi vẫn local, chưa push/remote CI. preview backend cần nhả JAR mount trước build Windows, sẽ được khôi phục sau kiểm chứng.

## D-23 — nguồn chung toàn trường và Page riêng của khoa; tư vấn UX

- anh xác định nguồn chung là website Thông tin Đào tạo, Phòng Đào tạo, CTSV và Page chính SGU; mỗi khoa có Facebook riêng. đã hỏi rõ Page hay Group và anh trả lời **Page Facebook công khai**. không mở rộng collector sang Group hoặc yêu cầu cookie/tài khoản Facebook.
- giữ D-22: admin thêm khoa/nguồn, sinh viên chỉ chọn khoa. đề xuất lần đầu xem tin chung ngay, chọn/nhớ khoa trên trình duyệt, mặc định chung + khoa, ba chế độ Tất cả/Toàn trường/Khoa và nhãn nguồn rõ; đây là tư vấn chưa code hoặc chốt toàn bộ UX.
- ghi rõ trạng thái nguồn: M04 mới nghiệm thu Page SGU/Page CNTT/FIT/CTSV; hai website Đào tạo chưa có adapter nghiệm thu. FIT không nằm trong danh sách nguồn chung vừa được anh xác định, giữ thử nghiệm và chờ cấu hình admin, không xóa mẫu/lịch sử cũ.
- lưu gap API: facultyId hiện là chung + khoa; không facultyId là mọi nguồn. chưa có scope common-only/faculty-only, cần bổ sung backend/contract/cursor/test trước tab/first visit M06, không lọc client sau phân trang. không tự sửa runtime trong lượt tư vấn thiết kế này.
- cập nhật sản phẩm, sổ quyết định, idea thiết kế và ghi chú M06; checkpoint M05-T05 vẫn planned. chỉ kiểm tra tài liệu, không tuyên bố đã có UI/tab hoặc tích hợp các nguồn mới.

## 29/12/2026 — hoàn tất M05 (đồng bộ, đọc bù, lịch, Redis và admin API)

- tiếp tục từ trạng thái M05 đang sửa lỗi `SOURCE_TIMESTAMP_CONSTRAINT` phát hiện khi live pass 1 (ràng buộc V2 `last_attempt_at >= last_success_at` khi thời gian fetch tăng).
- rà soát độc lập các file M05 (`SyncService`, `SyncDataRepository`, `SyncStore`, `SyncSpool`, `SyncScheduler`, `PublicReadCache`, `SourceAdminService`, `AdminSecurityConfig`, `AdminController`, `SyncProperties`, `ScanProgress`, `V3` migration): gia cố thêm phòng thủ đồng hồ lùi nhẹ trong `SyncDataRepository.begin/finish` bằng `greatest(coalesce(...))` kèm test hồi quy trong `SyncEngineIT`.
- kiểm chứng toàn bộ trên build cuối (`jarSha256: 636a2e534eff32c582906a43ab60d9d5c610f5cc805264f3a951e88336046df8`):
  - `test/M05/run.py`: 5 public fixtures + 3 negative cases, **140/140 JUnit** (41 crawler + 99 backend, 0 skip) trên PostgreSQL 17.12 + Redis thật, packaged JAR CLI/API/503 smoke pass (48 bài idempotent, 0 outbox, DB down 503).
  - OSV runtime audit (`ops/security/audit_maven.py`): 90 packages, 0 findings (`checks_passed: true`).
  - Windows Defender (`MpCmdRun.exe -Scan -ScanType 3` trên `.cache/m05/review-bundle`, 111 tệp gồm JAR chính xác + 110 tệp reviewedFiles): `ExitCode=0`, `found no threats` (`tests/reports/m05-defender.log`). cập nhật `research/m04/security_review.json` khớp hash thực tế.
  - live acceptance 2 JVM nối tiếp (`python -B ops/local/sync_trial.py --live`) trên disposable PostgreSQL 17 cho 3 nguồn anh duyệt (`D-24`): Trường ĐH Sài Gòn 12→0, Tuổi trẻ khoa CNTT SGU 12→0 (`ORDER_UNCERTAIN`), CTSV SGU 15→0 (`PUBLICATION_DATE_ONLY`, không tải PDF), `outboxCount=0`, xuất bản tại `experiments/m05/20261229T060756Z_sync_trial.{json,md}`.
  - hồi quy: 30/30 CI guard tests, `check_application.py`, `frontend-check` (13/13 Vitest + Vite build), `foundation_smoke.py`, `check_project.py` và `validate_docs.py` đều pass.
- đóng toàn bộ `M05-T01..T06` (`done`, 6/6) với bằng chứng tại `progress/evidence/M05-validation.json` và `test/M05/TEST_CASES.md`; chuyển checkpoint sang **M06-T01 (planned)**. chưa bật scheduler mặc định, chưa gửi Telegram, chưa deploy và chưa commit/push.

## 29/12/2026 — hoàn tất M06 (giao diện Stitch, chọn nhiều khoa, góp ý nâng cấp, `/admin` ẩn và E2E Chromium thật)

- làm rõ nguyên nhân PR #6 merge ngay không chờ CI: repo đã có đủ 2 workflow CI (`project-checks.yml`, `application-checks.yml`), nhưng cần bật Branch Protection / Ruleset trên GitHub (nếu gói Free cho private repo không hỗ trợ thì đợi 2 dấu tích xanh trên PR trước khi bấm Merge) và không tự merge 4 PR Dependabot nâng major.
- triển khai M06 trên nhánh `feat/m06-frontend-and-feedback` theo quyết định `D-25`:
  - **Backend cộng thêm (tương thích ngược, 3 lớp):** thêm `facultyIds` (nhiều khoa cùng lúc) và `commonOnly=true` (chỉ Toàn trường) trên `/api/v1/announcements` và `/api/v1/sources`, buộc điều kiện vào HMAC cursor v1 (`cs`, `co`), trả 400 `CONFLICTING_FACULTY_FILTER` khi tham số xung đột; thêm Flyway `V4__user_feedback.sql` (`user_feedback`), `POST /api/v1/feedback` (rate-limit 3 lượt/15 phút/IP kèm `Retry-After: 900`, honeypot `website`) và 3 endpoint quản trị `/api/admin/feedback` (session + CSRF + audit); nâng OpenAPI lên `1.3.0` + fixture `feedback-receipt.json`.
  - **Frontend Stitch (0 dependency runtime mới, 0 CDN ngoài):** chuyển `code.html`/`screen.png` sang React 19 + TypeScript strict + CSS thuần (`styles.css`) + icon SVG nội tuyến; bảng chọn khoa đa chọn (mặc định Toàn trường + Khoa CNTT `sgu-cntt`, tích nhiều khoa hoặc bỏ tích hết để Chỉ Toàn trường, lưu `localStorage`), phân trang keyset, định dạng giờ Việt Nam (`DAY` không bịa `00:00`, `FIRST_SEEN` ghi nhãn Phát hiện, `NO_CAPTION`/`UNAVAILABLE` trung tính), link `https://` an toàn, trạng thái nguồn stale/lỗi giữ tin cũ, thẻ Telegram ở trạng thái **Chưa kích hoạt**, hộp thoại **Góp ý nâng cấp**.
  - **Trang `/admin` ẩn hoàn toàn:** tách chunk riêng qua `React.lazy`, 0 liên kết hoặc từ khóa `/admin`/`admin` trên DOM công khai; đăng nhập session + CSRF, quản lý Khoa, Nguồn tin (preview/create/validate/toggle/sync/runs/checkpoint) và Góp ý người dùng (hiển thị văn bản thuần chống XSS).
  - **E2E trình duyệt Chromium thật & CI:** ghim digest image Playwright chính thức (`mcr.microsoft.com/playwright@sha256:6e51ecafc37cbc4a35e851b5610767561f89e7f0de7d2e91032b74a24f854199`) trong `ops/toolchains.json`; xây `tests/e2e/m06_e2e.py` + `m06-e2e.mjs` + `static-proxy.mjs` chạy trên `--internal` network (0 port host), kích hoạt `frontend-api-e2e` trong `tests/test-matrix.json`, đăng ký `test/M06/run.py` và thêm vào `.github/workflows/application-checks.yml` + `tests/ci/check_application.py`.
- kiểm chứng thực tế trên build cuối (`jarSha256: 649ae9c563426962b149b1ffbc2efc7cf18b0ba9ff2074788fd9e6d61fa73a97`):
  - `database_checks.py`: **143/143 JUnit** (41 crawler + 102 backend, Flyway 4 migrations) trên PostgreSQL 17.12 + Redis.
  - `frontend-check`: Prettier, ESLint (`--max-warnings 0`), **26/26 Vitest**, `tsc --noEmit`, `vite build` (`frontend/dist/`).
  - `tests/e2e/m06_e2e.py`: **PASS** trên Chromium thật (desktop `1280x800` + mobile `390x844` 0 tràn ngang, 20→23 tin không trùng, 0 nhắc `/admin` công khai, XSS feedback an toàn, login/CSRF/tạo khoa/duyệt góp ý/logout).
  - `check_fixtures.py` (6 public + 3 negative), `foundation_smoke.py`, `read_api_smoke.py` (48 bài idempotent/0 outbox/503), `audit_maven.py` (90 pkgs / 0 OSV), `frontend-audit` (0 npm vulns), Windows Defender (`4.18.26110.10-0`, 120 tệp, ExitCode=0, `found no threats`), 30/30 CI guard tests, `check_application.py`, `check_project.py`, `validate_docs.py` đều pass.
- đóng toàn bộ `M06-T01..T05` (`done`, 5/5) với bằng chứng `progress/evidence/M06-validation.json`; checkpoint chuyển **M07-T01 (planned)**. đã khởi động lại `latestevent-preview-backend-1`; chưa commit/push hay gửi Telegram thật.

## 29/12/2026 — sửa 2 lỗi CI Linux sau merge PR #6 và chuyển CI sang 1 Gate Job duy nhất

- phân tích log lỗi GitHub Actions `ubuntu-24.04` của PR #6:
  1. `Application checks` lỗi `Failed to create Vitest API token at /.local/share/vitest/.vitest-secret-token` do container `--read-only` chạy dưới UID `1001` trên Linux mặc định `HOME=/` và `frontend/node_modules` mount `:ro`. đã sửa `ops/local/foundation.py` bổ sung `HOME=/tmp`, `XDG_DATA_HOME=/tmp/.local/share`, `XDG_CACHE_HOME=/tmp/.cache` (và `HOME=/tmp/home` cho Java; `HOME=/home/pwuser`, `XDG_*=/tmp/...` cho Chromium E2E `tests/e2e/m06_e2e.py`), quét lại Defender `ops/local/foundation.py` (0 threats) và cập nhật hash tại `research/m04/security_review.json`.
  2. `Project checks` lỗi `validate_docs.py` do `progress/tasks/M03-T03.md`, `test/M03/TEST_CASES.md`, `test/M05/TEST_CASES.md` chứa markdown link tới các file tạm `.gitignore` trong `tests/reports/`. đã chuyển các tham chiếu report tạm sang inline code (giữ link tới file bằng chứng tracked `progress/evidence/*.json`) và gia cố `research/documentation/validate_docs.py` chặn mọi markdown link trỏ vào đường dẫn tạm/gitignored ngay từ máy local.
- chuyển `.github/workflows/application-checks.yml` sang mô hình **Gate Job duy nhất**: chạy song song `project-guards`, `frontend`, `backend` → `e2e` (dùng `actions/upload-artifact@v7.0.2` & `actions/download-artifact@v8.0.2` ghim SHA 40 ký tự) → job chốt duy nhất **`application-checks`** (`if: always()`, kiểm tra `needs.<job>.result == success` qua `env:`). mở rộng `tests/ci/check_application.py` và `tests/ci/test_application_policy.py` (31/31 test) tự động bắt lỗi nếu thêm job mới mà quên nối vào gate job `application-checks`.

## 29/12/2026 — M06-T06: sửa admin và stack local theo báo lỗi thực tế

- sửa vòng lỗi preview/validate yêu cầu phạm vi quá sớm, giữ guard bắt buộc phạm vi khi lưu/bật; FE hướng dẫn prerequisite, chặn click sai thứ tự, thông báo lỗi tiếng Việt theo code, sửa số đếm history và trạng thái PARTIAL/FAILED; thêm lại nguồn có sẵn mở sửa thay vì giả báo tạo mới.
- 145 JUnit, 33 Vitest/build, 31 CI guards và Chromium E2E mở rộng đều qua; source + exact JAR qua Defender 0 threats, 90 runtime dependencies OSV 0 findings. build cách ly rồi thay JAR dev sau scan; giữ DB/password và health UP.
- sửa riêng dữ liệu local đã xác nhận: khoa CNTT, Page SGU toàn trường/Page CNTT thuộc khoa, không thay cờ enable/validate. giữ 48 bài; lệnh cấu hình idempotent có audit. Chromium vào web dev thật kiểm phân trang 48 không trùng, bộ lọc 24 tin chung, refresh và mở/đóng góp ý; 0 lỗi JS.
- live trial độc lập với DB tạm: hai Page 12/0 và CTSV 15/0 mới ở hai lượt; mọi run SUCCESS/0 outbox, cảnh báo nguồn vẫn giữ. không tự bật scheduler/Telegram/deploy public.
- nghiệm thu **tài khoản admin thật** còn chờ nhập password an toàn qua terminal. browser-use/node_repl lỗi kernel; automatic approval review chặn credential trong file/lệnh, file tạm đã xóa. helper `admin_browser_check.py --run-source-check` nhận bằng getpass/STDIN, không lưu password, đã chuẩn bị kịch bản UI hai Page. không gọi test tài khoản tạm là test tài khoản thật.
- checkpoint `M06-T06` blocked vì secure interactive input; [task](tasks/M06-T06.md), [bằng chứng](evidence/M06-T06-validation.json). thay đổi local, chưa commit/push hoặc chạy CI remote.

### kiểm tra tiếp sau đăng nhập thật, 29/12/2026

- xác minh đúng tài khoản/DB dev: SGU SUCCESS; CNTT PARTIAL/PARSE_ERROR sau batch 3 bài, vẫn giữ dữ liệu. bác bỏ báo đạt sai của worker cũ; không che cảnh báo hoặc reset DB/checkpoint để làm xanh.
- phát hiện và sửa Vite phục vụ module admin cũ trên Windows Docker: polling chỉ ở dev Compose, recreate riêng frontend; kiểm tra module HTTP thật và invalidation khi file đổi đều qua.
- checker bắt buộc UI hiện hành và run SUCCESS vừa phát sinh, số đếm/timestamp hợp lệ; không replay command cũ, giữ browser trong RAM sau kịch bản. mã cuối đã qua Defender và Node syntax check. cập nhật hướng dẫn helper để không suy kết quả từ exit code khi phiên vẫn đang mở.
- CNTT bounded retry bằng exact reviewed collector nhận 12 bài/4 requests, không parse error, còn SOURCE_WARNING; chưa có bằng chứng sửa tận gốc lỗi upstream gián đoạn. web thật sau sửa: 51 bài không trùng và đúng thứ tự, lọc chung 27, các thao tác công khai/mobile qua; 33 FE tests/build và 31 guards qua lại.
- browser đầu đã tự đóng theo kịch bản cũ. cần mở lại helper bằng nhập bảo mật tại terminal để nghiệm thu phục hồi/admin với UI mới; đã hỏi anh qua async. giữ M06-T06 blocked, chưa tự sang M07/Telegram; không đổi password, không xóa DB, không push/deploy.

### đóng nghiệm thu M06-T06 sau khi anh mở lại helper, 29/12/2026 17:43–17:48

- đúng tài khoản thật/UI mới/DB dev: hai Page SUCCESS, CNTT RECOVERY/SUCCESS, checkpoint hết recovery/failure. đọc bình thường thêm một lượt mỗi Page nhận 6/0 thêm/0 sửa, SUCCESS. vẫn giữ lịch sử PARSE_ERROR cũ và SOURCE_WARNING/WINDOW_ONLY; không kết luận bao phủ toàn Facebook.
- bổ sung test follow-up chạy trong browser anh đang mở, không lấy cookie/password: sửa phạm vi, khôi phục tắt/bật CNTT, sửa khoa không đổi dữ liệu, preview thật/chặn nguồn trùng, gửi góp ý → READ → ARCHIVED/lọc → NEW → xóa đúng marker của lượt này; admin mobile và logout/401 đều qua, không uncaught JS. mã/driver qua review, Defender không threats và Node syntax check trước khi chạy. đã xem screenshot desktop/mobile.
- DB cuối 2 nguồn bật/1 khoa/51 bài/0 góp ý/0 outbox, cấu hình gốc giữ nguyên; dừng đúng browser checker sau khi đăng xuất, giữ stack dev. đóng M06-T06 và M06 bằng bằng chứng thật; checkpoint roadmap sang M07-T01 planned, chưa code/gửi Telegram hoặc bật scheduler dev, chưa push/deploy.

## 29/12/2026 — gút gọn CI (~10 cổng), đóng M06-T07 và triển khai M07 (Telegram & outbox bền)

- **gút gọn CI (`.github/workflows/application-checks.yml`, `tests/ci/check_application.py`, `D-27`):** loại bỏ các bước lặp (`wrapper-bootstrap`/`wrapper-check` đã được kiểm tra SHA tĩnh trong `check_application.py`, `foundation_smoke.py` đã được `m06_e2e.py` phủ rộng hơn, gộp cài đặt FE trùng lặp trong `e2e`), giữ 10 cổng trọng yếu không trùng lặp qua 4 job con (`project-guards`, `frontend`, `backend`, `e2e`) đổ về Gate Job duy nhất `application-checks` (31/31 CI guard tests pass).
- **đóng `M06-T07` (`M06 = done`, 7/7):** hoàn tất kiểm chứng bản cuối sau sửa 3 field read-only trên `AnnouncementEntity`, build JAR cuối (`9ed65dbb084c460d4e96444a44bf6bcac674357497413984e8292ada365caabb`), quét OSV tươi (90 gói / 0 advisory) và Windows Defender (143 tệp, `ExitCode=0`, `found no threats`), cập nhật [M06-T07](tasks/M06-T07.md) và [M06-T07-validation.json](evidence/M06-T07-validation.json).
- **triển khai M07 (`M07-T01..T03 = done`, `M07-T04 = blocked` chờ secret/đích Telegram thật `B-02`):**
  - tái sử dụng trọn vẹn bảng V1 `notification_policies` & `notification_outbox` (0 migration mới, 0 dependency Maven/npm mới, giữ kiến trúc 3 lớp).
  - ghi outbox nguyên tử cùng transaction PostgreSQL trong `SyncService.apply(...)` qua `TelegramOutboxRepository.enqueueIfEligible(...)` — chỉ tạo `NEW_POST` khi bài mới chèn sau bootstrap, có `published_at >= activate_from` và không bị ẩn; import lịch sử và bootstrap hoàn toàn tạo 0 dòng outbox.
  - triển khai `TelegramBotClient` (`java.net.http.HttpClient`, allowlist `https://api.telegram.org`, che token tuyệt đối), `TelegramMessageFormatter` (4 dòng plain text, nhãn `[+ĐRL]` nếu hợp lệ, `DAY` không bịa `00:00`), `TelegramOutboxService` (`FOR UPDATE SKIP LOCKED` + lease, quá hạn lease và timeout chuyển `UNCERTAIN` không tự gửi trùng, `429` theo `retry_after`, `4xx` sang `DEAD`), `TelegramScheduler` (tắt mặc định) và 7 endpoint `/api/admin/telegram/*` (`TelegramAdminController`, session + CSRF + audit).
  - thêm helper nạp secret an toàn `ops/local/telegram_credentials.py` → `ops/secrets/telegram.env` (gitignored, nối `required: false` vào `ops/local/dev.compose.yml`) và gắn tab **Telegram** vào `/admin` (`TelegramAdminPanel.tsx`) cùng `TelegramAdminPanel.test.tsx`.
  - phát hiện & sửa gọn lỗi thiếu `spring.test.context.cache.maxSize=2` làm tràn giới hạn luồng container `--pids-limit 128` khi chạy đồng thời 8 `@SpringBootTest` trong cùng Surefire JVM (giữ nguyên giới hạn an toàn container).
- **kiểm chứng tổng thể bản cuối:** **178/178 JUnit** (41 crawler + 137 backend, gồm `TelegramBotClientTest` 3/3 và `TelegramOutboxIT` 4/4), **38/38 Vitest** + Prettier/ESLint/tsc/Vite build + `npm audit` 0 lỗ hổng, `check_fixtures.py` (6 public + 3 negative), `read_api_smoke.py` (48 bài idempotent / 0 outbox / DB-down 503), Chromium E2E `m06_e2e.py` (desktop + mobile + DRL + admin), OSV Maven audit 90 gói / 0 advisory, Windows Defender `4.18.26110.10-0` trên 143 tệp `ExitCode=0 / found no threats`, cập nhật `research/m04/security_review.json` và xác nhận `collector_sample.verify_review()` pass.
- **checkpoint tiếp theo:** `M07-T04` (`blocked` do `B-02`); chưa gửi tin Telegram thật, chưa bật scheduler, chưa commit/push hay deploy.

## 29/12/2026 — D-28: chuyển M07 sang đăng ký thông báo cá nhân (Telegram Chat ID & Email + Toàn bộ / Chỉ +ĐRL) và khôi phục CI GitHub đầy đủ

- làm rõ hiểu nhầm về chiến lược kiểm thử và luồng thông báo:
  - **CI/CD GitHub (`.github/workflows/application-checks.yml`, `tests/ci/check_application.py`):** khôi phục và mở rộng thành 5 job đầy đủ (`project-guards`, `frontend` gồm `review_npm_lock`/`frontend-audit`/`frontend-check`, `backend` gồm `wrapper-bootstrap`/`wrapper-check`/`java-build`/`audit_maven`/`check_fixtures`/`database_checks`, `integration-smoke` gồm `foundation_smoke`/`read_api_smoke`, `e2e-chromium`) đổ về 1 Gate Job duy nhất `application-checks` (31/31 CI guard tests pass).
  - **nhịp test local:** chạy nhanh ~10 test trọng tâm lúc đang phát triển; chỉ chạy full suite + E2E + Defender khi anh chốt milestone.
- **triển khai D-28 (`M07-T05`, `in_progress`):**
  - thêm Flyway `V6__notification_subscriptions.sql` (3 bảng, `UNIQUE(subscription_id, announcement_id)` chống gửi trùng, index `SKIP LOCKED`), không sửa V1..V5.
  - xây `SmtpMailClient` thuần Java hỗ trợ STARTTLS/SSL/AUTH PLAIN UTF-8 Base64 (0 dependency Maven mới, chống CRLF injection, che password), mở rộng `TelegramBotClient.sendMessageTo(...)` cho `chat_id` cá nhân.
  - xây 3 lớp BE (`SubscriptionController`, `NotificationAdminController`, `SubscriptionNotificationService`, `SubscriptionRepository`), hỗ trợ Double Opt-in mã 6 số + link email `?verifySub=...`, hủy 1-click `?unsub=...`, lọc theo Khoa đang chọn + Toàn trường và `Toàn bộ` (`SyncService`) / `Chỉ +ĐRL` (`DrlService` tự động & duyệt tay), tự `UNSUBSCRIBED` khi Telegram trả `403`, che PII trên `/admin`.
  - thêm helper `ops/local/mail_credentials.py` + cập nhật `ops/local/telegram_credentials.py` & `ops/local/dev.compose.yml` (`ops/secrets/mail.env` `required: false`).
  - thay thẻ Telegram cũ trên web công khai bằng `NotificationSubscribeCard.tsx` (2 tab **Telegram** | **Email**, thanh chọn **Toàn bộ thông báo** | **Chỉ thông báo +ĐRL**, nhập mã 6 số tại chỗ) và nâng cấp tab **Thông báo (Tele & Mail)** trong `/admin`.
- **kiểm chứng nhanh:** **10/10 JUnit mục tiêu** trên PostgreSQL 17.12 + Flyway V6 + mock Telegram/SMTP (`SmtpMailClientTest` 2/2, `TelegramBotClientTest` 3/3, `SubscriptionNotificationIT` 3/3, `LayerArchitectureTest` 2/2) và **6/6 Vitest** + Prettier/ESLint/tsc (`NotificationSubscribeCard.test.tsx` 3/3, `TelegramAdminPanel.test.tsx` 3/3). chưa build/replace JAR dev và chưa chạy full suite + Defender (chờ anh duyệt luồng trước khi chốt M07).

## 29/12/2026 — D-29 & D-30: lọc ĐRL tự động 3 lớp (Gemini AI), cải thiện UX đăng ký công khai và cấu hình động nguồn gửi/AI trong `/admin`

- **D-29 (lọc ĐRL 3 lớp tự động):** nâng `DrlClassifier` lên `drl-waterfall-2`, thêm `GeminiDrlAiClient` thuần Java (gọi Gemini chỉ cho vùng xám, giới hạn ngân sách ngày, fail-open, 0 dependency mới), thêm `ops/local/ai_credentials.py` và bỏ tab duyệt tay **Nhãn ĐRL** khỏi `/admin`; kiểm chứng 29/29 JUnit ĐRL và chạy thật trên DB dev (70 bài chỉ tốn 1 lượt AI vùng xám).
- **UX thẻ đăng ký công khai (`NotificationSubscribeCard.tsx`):** sau khi xác nhận mã 6 số hoặc link email `?verifySub=`, ẩn form nhập lại email/Chat ID và hiển thị thẻ **Đang bật thông báo** với địa chỉ đã che cùng nút *Đổi mục nhận hoặc địa chỉ khác* (chỉ lưu masked state trong `localStorage`, xóa sạch khi `?unsub=`).
- **D-30 (cấu hình động Telegram Bot / Email SMTP / Gemini AI tại `/admin`):**
  - thêm Flyway `V7__runtime_integration_settings.sql`, `SecretBox` (AES-256-GCM 12-byte random IV dẫn xuất từ `APP_CURSOR_HMAC_SECRET`), `RuntimeSettingsRepository`, `RuntimeSettingsService`, `IntegrationSettingsController` (`/api/admin/settings` GET + PUT `/telegram`, `/mail`, `/ai`) và `POST /api/admin/notifications/test-telegram`.
  - nối cấu hình sống vào `TelegramBotClient`, `SmtpMailClient`, `GeminiDrlAiClient`, `SubscriptionNotificationService` và `TelegramScheduler` (áp dụng ngay không cần restart container; secret lưu dạng ciphertext `v1:...` trong DB và không bao giờ trả lại qua API).
  - xóa bỏ 2 ô kênh Telegram chung cũ trong `TelegramAdminPanel.tsx` (đổi tên tab thành **Thông báo & AI**), thay bằng 3 khung chỉnh sửa trực tiếp **Telegram Bot**, **Email (SMTP)**, **AI lọc ĐRL (Gemini)** kèm nút **Gửi Telegram thử `[TEST]`** và **Phân loại lại bài chờ ngay**.
- **kiểm chứng nhanh:** **10/10 JUnit mục tiêu** trên PostgreSQL 17.12 + Flyway V7 (`RuntimeSettingsIT` 2/2, `SubscriptionNotificationIT` 3/3, `GeminiDrlAiClientTest` 3/3, `LayerArchitectureTest` 2/2), **43/43 Vitest** + Prettier/ESLint/`tsc`/Vite build (`frontend-check` pass), OSV Maven runtime audit (90 gói / 0 lỗ hổng) và Windows Defender trên bản JAR + mã nguồn mới trước khi khởi động lại `latestevent-dev-backend-1`. full suite + E2E giữ cho lúc chốt M07.


## 30/12/2026 — rà dự án và mở M08-T01 theo yêu cầu của anh

- đọc trạng thái/quyết định, tài liệu nền, checkpoint M07, cấu trúc mã, CI và cấu hình local; nhận diện tài liệu cũ so với D-28–D-30. chưa review từng dòng toàn repo.
- chuyển checkpoint sang M08-T01 (`blocked`, B-01), M08 `in_progress`; giữ nguyên trạng thái M07. cập nhật [đầu vào M08](M08_INPUTS.md), [task](tasks/M08-T01.md) và [evidence](evidence/M08-review.json).
- chưa có máy/domain/CD/backup được xác nhận. đề xuất có điều kiện Compose + Nginx cùng origin, DB/Redis nội bộ, spool bền; cần giữ riêng khóa giải mã cấu hình khi backup/restore.
- phiên này không build/test ứng dụng (not built), không đụng runtime, gửi tin thật, mở port, commit/push hay deploy. kết quả kiểm tra kế hoạch/tài liệu được ghi trong evidence; chờ anh trả lời 6 nhóm đầu vào trước khi chốt kiến trúc triển khai.


## 30/12/2026 — D-31: xác nhận server-notice, chuyển sang Cloudflare từng bước

- anh chốt server-notice/Cloudflare/giữ DB/admin internet/CD tự động/M07 cùng đợt; sau đó yêu cầu làm từng phần Cloudflare trước rồi VM/Nginx. anh tự chạy sudo.
- SSH chỉ đọc xác nhận Debian 13.8 x86_64, 2 CPU, RAM 3921 MiB, swap 3168 MiB, ổ trống khoảng 52 GiB; Docker/Nginx/cloudflared chưa có, sudo không tương tác bị yêu cầu mật khẩu. chưa cài hoặc sửa VM.
- đọc tài liệu Docker Debian, Cloudflare Tunnel và GitHub để chuẩn bị; chưa tạo file triển khai/cài dependency/image runtime mới.
- trước khi nhận chỉ đạo làm từng bước đã chạy java-check và frontend-check. đã dừng đúng hai container do phiên này tạo và thu exit code 1 do chủ động dừng: crawler 41/41, backend chưa hoàn tất; FE format/lint đạt, test/build chưa hoàn tất. không coi là full gate pass hoặc build hoàn tất, không restart stack dev.
- [M08_INPUTS](M08_INPUTS.md) lưu chỉ đạo và thông tin còn thiếu; bước tiếp theo chỉ hỏi domain trên Cloudflare. email test chỉ giữ trong hội thoại, chưa gửi tin; chưa tạo Tunnel/DNS, mở port, deploy, commit/push.


## 30/12/2026 — D-32: bộ đọc Facebook lai (hết sót bài & hết SOURCE_WARNING), gửi thông báo tức thì, kiểm chứng toàn diện và đóng M07-T05

- **chẩn đoán & khắc phục sót bài Facebook trên toàn bộ Page (`FacebookParser`, `FacebookAdapter`, `variables.json`, `SyncDataRepository`, `SyncService`, `ScanProgress`):**
  - bổ sung 4 biến GraphQL thiếu (`privacySelectorRenderLocation`, `feedbackSource`, `omitPinnedPost`, `stream_count`) triệt tiêu **100% cảnh báo `SOURCE_WARNING`** trên cả 5 Page chạy thật.
  - triển khai cơ chế đọc lai kết hợp GraphQL ẩn danh + official `plugins/page.php` (`timelinePosts`) ở batch 0 (không cookie/đăng nhập, fail-open), tự động ghép chéo nguồn theo `published_at` để nâng cấp `plugin-<epoch>` lên `post_id` số không tạo trùng/không gửi thông báo kép và giữ nguyên metadata GraphQL chống sửa nhầm (`0 false revision`), tự mở rộng vòng quét khi phát hiện bài mới lọt dưới bài đã biết, giữ chu kỳ đồng bộ local `PT30M`.
  - kiểm chứng chạy thật: thu hồi được bài bị sót `1AjyuPid4S` (`30/12 02:45:55 VN`) + 3 bài mới trên `Hỏi dân IT`, bài mới nhất `27/12` trên `Khoa CNTT SGU` và bài `22/12` trên `Khoa TCKT`; ghi rõ giới hạn trung thực của `plugins/page.php` (chỉ trả top 5 bài mới nhất nên `1AUrvshtaq` đã trôi qua top 5 trước khi chạy bộ mới, và trả rỗng với Page dạng số `61556251204049`).
- **gửi Telegram/Email tức thì & sửa lỗi hạ tầng/UX:**
  - thêm worker gộp nhịp `triggerAsyncDispatch()` trong `SubscriptionNotificationService`, kích hoạt ngay sau commit DB ở `SyncService` và `DrlService`; sửa lọc ngày dùng `date_trunc('day', activated_at AT TIME ZONE 'UTC')` cho bài Website `DAY` và bài thiếu ngày (`published_at IS NULL`).
  - gắn `@ConditionalOnWebApplication` cho `TelegramScheduler` (sửa lỗi treo CLI `read_api_smoke.py`), chuyển `PublicReadCache` sang `RedisProtocol.RESP2` (hết cảnh báo log), sửa chọn khoa mặc định CNTT (`cntt`/`sgu-cntt`), phụ đề *Chỉ Toàn trường*, tự chọn tab `Email` khi chỉ bật Email và cập nhật nhãn nút E2E `m06-e2e.mjs`.
- **kiểm chứng tổng thể bản JAR cuối (`54934e3b34c569a6197939c73776e5681106470ecdda389`):**
  - **193/193 JUnit** (43 crawler + 150 backend, 7 Flyway migrations, 17 bảng), **44/44 Vitest** + Prettier/ESLint/`tsc`/Vite build + `npm audit` 0 lỗ hổng (251 gói), **31/31 CI guards**, `check_fixtures.py` (6 public + 3 negative), `foundation_smoke.py`, `read_api_smoke.py` (48 bài / 0 outbox / DB-down 503), Playwright Chromium E2E `m06_e2e.py` (desktop + mobile + 0 JS errors), OSV **90 gói / 0 lỗ hổng**, Windows Defender **171 tệp / exit 0 / found no threats**.
  - **chạy thật trên stack dev:** 3 email thật gửi tức thì qua Gmail SMTP trong **0.08s** / 4.13s / 7.19s; Telegram Bot `@Noti_SGU_bot` qua `getMe` (`ok=true`). đóng `M07-T05` tại [M07-T05-validation.json](evidence/M07-T05-validation.json); giữ nguyên checkpoint `M08`/`B-01` và giữ `M07-T04` chờ anh nhập 1 Chat ID Telegram thật để test DM.


## 30/12/2026 — D-33 / M07-T06: sửa lỗi bỏ bài cùng giây/prefix, phục hồi 4 link Hỏi dân IT

- theo yêu cầu mới, tạm dừng bước Cloudflare để kiểm tra thiếu bài. phát hiện `seenTimes`, ID `plugin-<epoch>`, ghép lệch <=2 giây và prefix 40/80 ký tự có thể gộp bài khác. anh xác nhận chỉ phiên này phụ trách khi có file bị một phiên khác sửa đồng thời; giữ các thay đổi còn lại của dự án.
- thêm `FacebookPostIdentity`, fingerprint toàn nội dung/link/media không theo giờ; giữ distinct numeric IDs, đối chiếu nội dung đầy đủ, chặn ghép mơ hồ/blank/partial, nâng alias legacy tại chỗ không đổi UUID/outbox. bỏ query theo published_at, thêm test hồi quy và cảnh báo cửa sổ plugin có giới hạn.
- phân giải công khai 4 link anh đưa sang ID thật; xác nhận chưa có numeric ID/photo alias tương ứng trong DB. tool offline tạo archive metadata có kiểm tra đúng Page/host, luôn PARTIAL và published_at=null, không chạy script hoặc tải media.
- 200/200 JUnit (48 crawler, 152 backend) đạt trên DB/Redis tạm; lệnh verify ban đầu lỗi ở repackage local nên không ghi toàn lệnh pass. đóng gói lại trong cache riêng thành công (skipTests, cùng mã đã test). sửa audit hỗ trợ --jar staging, runtime OSV 90 package/0 finding; Defender exact bundle exit 0/found no threats; cập nhật manifest sau kiểm chứng và guard đạt.
- backup DB gitignored, TOC đạt; dry-run thêm 4/sửa 0/outbox 0; nhập thật đúng 4/sửa 0/outbox 0. thay artifact đã quét, recreate riêng backend dev. API và cursor limit=2 trả đủ 4 qua 2 trang/0 trùng, ngày là FIRST_SEEN, cả 4 PARTIAL. hai outbox không có delivery cho 4 bài lịch sử.
- evidence và giới hạn tại [M07-T06](tasks/M07-T06.md) / [validation](evidence/M07-T06-validation.json). không chạy lại FE/E2E vì không sửa FE/DTO; không push/merge/deploy, không thay chu kỳ lấy tin hoặc gửi test notification.
- đóng M07-T06, M07 vẫn chờ Telegram Chat ID ở T04. checkpoint quay về M08-T01: anh đã đồng ý Quick Tunnel/link tạm 0đ, SSH vào VM được, mới được hướng dẫn sudo apt update và chưa trả kết quả. tiếp tục từng bước, không hỏi lại domain cho bản thử.


### M07-T06 — rà cuối: cùng ảnh không được ghi đè lời đăng khác

- bổ sung test cùng photo reference nhưng caption khác; siết helper để photo ID không thay thế việc đối chiếu đầy đủ nội dung. sau thay đổi cuối chạy lại 49/49 test liên quan (26 crawler, 23 SyncEngineIT) cùng verify/package trên output cache cô lập: đạt. bộ đầy đủ 200 test thuộc vòng trước, không ghi thành 201 test bản cuối.
- exact JAR cuối `e03990022153e709fb2e2f13c51f97679c19d9cf5392b78e9a0de715942c2114` qua OSV 90 package/0 finding và Defender exit 0/found no threats; đối chiếu 175 hash nguồn, cập nhật manifest và guard đạt rồi mới thay backend dev. giữ bản artifact đã quét trước trong cache; không nhập lại 4 bài.
- đọc hash từ container khớp bản cuối; API vẫn đủ 4 PARTIAL/FIRST_SEEN, cursor limit=2 lấy đủ 4 qua 3 trang/0 trùng. evidence cuối tại [M07-T06-validation](evidence/M07-T06-validation.json). đóng T06, quay checkpoint M08-T01 như trước.

## 30/12/2026 — D-34 / M08 VM operations và gom commit M07-T06

- tìm đúng repo `C:/TaiLieuHoc/Project/LatestEventSchool`, SSH alias `server-notice`, VirtualBox + Quick Tunnel. user tin có Docker/crontab, sudo cần mật khẩu. baseline VM đã có stack nhưng feed trống.
- chạy lại full Java/DB: 49 crawler + 152 backend = 201 test, build SUCCESS; 3 recovery Python test và 14 test ops đạt. commit M07-T06 riêng `29d12f2`.
- nạp DB từ volume local 148 bài/5 nguồn/4 khoa vào đích rỗng, giữ đủ bốn bài M07 phục hồi. một lỗi stdin đã tự rollback trước khi sửa và retry thành công. backend tiếp tục dùng JAR đã review e039900...; không tự deploy JAR mới build. dispatcher VM tạm dừng, không gửi queue thử cũ.
- cài cron cá nhân: heartbeat mỗi phút, backup 02:00, restore-check Chủ nhật 03:30. backup atomic/checksum/TOC và restore riêng đạt đủ số lượng; dọn DB thử. chứng minh Redis fail-open API 200/3 bài và alert/recovery cục bộ. public HTTPS smoke 5/5 route đạt.
- anh xác nhận mở 4G; log thật có chuỗi API 200 trong cửa sổ 12:40. `$uri` bị SPA rewrite, không có marker duy nhất/IP client; lưu giới hạn trong evidence.
- Windows host trước AC sleep 60 phút, đã đổi 0; hibernate AC vẫn 0, pin/màn hình giữ nguyên. cron ping không chống host power-off.
- auto-review ban đầu chặn copy dump ngoài VM vì thiếu phê duyệt payload/đích; đã hỏi đúng đường dẫn, anh đồng ý rõ, copy thành công và checksum khớp. dump/secrets không stage. chưa có backup tự động trên phần cứng độc lập.
- M08-T02 đã có evidence runtime; T01/T03/T04 tiếp tục, không ghi toàn M08 done. còn Named Tunnel/domain, CD/rollback image, alert ngoài máy, uptime dài ngày, ngắt job giữa batch/spool. chi tiết ở [runbook](../ops/prod/README.md) và [M08 evidence](evidence/M08-vm-operations.json).
