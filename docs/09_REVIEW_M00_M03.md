# rà soát M00–M03 trước M04

## kết luận kỹ sư

nền kiến trúc phù hợp dự án cá nhân và thí điểm ít người: React tĩnh, một JVM Spring Boot, PostgreSQL là kho chính, crawler library tách trách nhiệm. **chưa đủ căn cứ gọi production-ready hoặc ổn định lâu dài.** trước lượt rà này, test cũ chưa bắt được bốn lỗi import/path; đã bổ sung test tái hiện rồi vá. báo cáo chỉ áp dụng cho code/phiên bản kiểm tra, không phải chứng nhận an toàn tuyệt đối.

| mốc | cần thiết / phần thừa | đánh giá thực tế |
| --- | --- | --- |
| M00 | cần state/task/decision cho việc đổi conversation; tài liệu khá nhiều | giữ 3 điểm vào README → docs / progress / test, không nhân bản thêm đặc tả. archive chỉ tra lịch sử, giữ hash |
| M01 | toolchain lock, CI và health cần thiết; UI chỉ là shell | CI trên GitHub đã chứng minh ở phiên bản M01; M02/M03 còn thay đổi local, không suy mọi bản mới đều xanh trên GitHub. noexec là tăng phòng vệ, không tự chứng minh hay bác bỏ khả năng khai thác |
| M02 | unique, lịch sử, run/checkpoint hợp mục tiêu chống mất bài; outbox/policy phục vụ Telegram sau | 9 bảng có lý do, chi phí nhỏ lúc chưa có dữ liệu; không cần CMS, auth sinh viên, queue broker hoặc microservice lúc này. schema không chứng minh quy trình sync đầy đủ |
| M03 | importer dry-run và REST đọc là bước đúng trước crawler live | đã có API/transaction/keyset thật; còn lỗi mất dữ liệu ngoài bộ test cũ, được sửa trong lượt này. không có endpoint ghi công khai; import chỉ là CLI opt-in |

## lỗi đã tái hiện và sửa

| mã | mức ưu tiên thực dụng | phát hiện / sửa |
| --- | --- | --- |
| R-01 | cao về toàn vẹn dữ liệu | archive cũ ghi đè caption mới → bỏ qua observation cũ hơn lastSeenAt |
| R-02 | cao về toàn vẹn dữ liệu | ngày null mới xóa publishedAt đã biết → giữ ngày đã biết khi quan sát không có ngày |
| R-03 | cao về đầy đủ nội dung | caption PARTIAL thay PRESENT → giữ bản đầy đủ; media vắng trong observation không tự xóa metadata đã biết |
| R-04 | trung bình, CLI/local filesystem | parent symlink vượt allowed directory → canonical hóa đầy đủ và đọc byte có giới hạn qua stream; không tuyên bố chống được OS admin thay filesystem đồng thời |
| R-05 | ổn định | hai import đầu đồng thời có thể va unique/revision → khóa giao dịch cho CLI import, timeout lock 30s; dry-run dùng snapshot repeatable-read. M05 vẫn phải có khóa job theo nguồn |
| R-06 | chính xác trạng thái | thời điểm import bị dùng như lần tải nguồn thành công → import không tự làm nguồn fresh; trạng thái archive chưa biết mang warning |
| R-07 | trải nghiệm / ổn định | component truyền AbortSignal làm mất timeout health → gộp cancel và deadline; kiểm MIME chính xác thay substring |
| R-08 | HTTP contract | Accept không hỗ trợ rơi vào catch-all 500 → trả 406 Problem JSON an toàn |
| R-09 | hiệu năng / độ bền | regex strip tag có thể quét lặp trên nhiều dấu `<` không đóng → đổi sang scan tuyến tính, test caption lỗi 200.000 ký tự có giới hạn thời gian |
| R-10 | hồ sơ / khả năng bàn giao | các trang README/idea còn ghi chưa có DB/API dù M02/M03 đã xong → cập nhật điểm vào theo bằng chứng và STATUS; không tạo đặc tả trùng lặp |

bốn test R-01..04 đã **thất bại trên bản trước sửa** trong DB tạm; sau vá suite DB/HTTP qua 61 test Java (6 crawler + 55 backend ở lượt ghi nhận đầu), không skip. log tạm tại `tests/reports/review-red-baseline.log` và `review-fixed-db.log`; bằng chứng cuối cập nhật trong progress sau khi hoàn tất kiểm chứng. số test có thể tăng khi bổ sung regression tiếp theo, không dùng số cũ làm kết quả chạy mới.

## bảo mật và giới hạn kiểm thử

- kiểm tra trên app/JAR và PostgreSQL tạm trong Docker internal; không có pentest Facebook/website trường. dùng input lỗi, SQL/query injection, URL/path xấu, ràng buộc DB, method chỉ đọc, actuator/error disclosure và output giới hạn. không load-test phá tài nguyên máy.
- JVM/Node runtime dùng filesystem read-only, user không root, cap-drop, giới hạn CPU/RAM và không Docker socket/secret host. `/tmp` đổi noexec/nosuid/nodev; Maven/Jansi cần vùng native riêng 32MiB chỉ trong builder, được ghi rõ thay vì tắt kiểm tra cho xanh.
- thêm OSV gate cho **JAR thực sự đóng gói**; map theo hash với Maven cache, xác minh tool do Boot chèn từ loader resource. không coi mọi plugin cũ tải trong cache là dependency production. API audit thiếu/lỗi phải báo chưa kiểm chứng, không pass. xem `tests/reports/maven-runtime-audit.json` cho kết quả thật; chưa bao phủ OS image hoặc Maven build plugins.
- bộ `pentest_m01.py` chủ yếu là kiểm tra policy/config. trước đây nhãn HIGH/CRITICAL của nó quá mạnh khi chưa có exploit; cần triage theo reachability/tác động. test tĩnh xanh không thay test HTTP thật, kiểm tra advisory hoặc nghiệm thu nhiều ngày.
- API vẫn cần rate-limit/timeout ingress, backup/restore, quản lý secret ổn định và monitoring trước public ở M08. HMAC dùng thư viện chuẩn; key process tạm làm cursor hết hiệu lực sau restart nếu chưa cấu hình secret bền. refresh feed là cách phục hồi, không coi cursor là dữ liệu bền.
- snapshot keyset chống bài mới chen giữa trang; chỉnh ngày bài đang phân trang vẫn có thể đổi vị trí. đây là giới hạn đã đặc tả, không hứa snapshot MVCC xuyên nhiều HTTP request.
- HMAC cursor không bắt buộc để giữ bí mật với feed công khai; giữ implementation thư viện sẵn có để bảo vệ tính nhất quán và tránh đổi contract vô ích. không thêm JWT/auth chỉ vì có cursor. không kiểm thử phá thuật toán mật mã hoặc dò khóa trong đợt này.
- evidence M03 lịch sử có builder digest khác cấu hình toolchain đang lưu. không dùng nó làm chứng nhận binary hiện tại; lượt review mới ghi đúng digest/artifact/lệnh thực sự chạy. `infra/` cũ được ghi rõ là placeholder, cấu hình thực thi chỉ ở `ops/`.

## trạng thái sau kiểm chứng

đã đóng lỗi import và kiểm chứng DB/JAR/FE, giữ [evidence review](../progress/evidence/M00-M03-review.json) tại thời điểm đó. M04 tiếp tục hoàn thành adapter/lấy mẫu theo [ba câu trả lời của anh](../progress/M04_INPUTS.md), kết quả riêng ở [báo cáo M04](10_M04_COLLECTORS.md); không thay kết quả review lịch sử bằng số test mới.

M05 tiếp theo làm lịch/checkpoint recovery/Redis. chưa bật gửi Telegram hoặc deploy public trong lượt audit/M04. dependency audit frontend bổ sung cuối lượt: npm audit 0 advisory; HTTP frontend→backend qua container tách biệt vẫn pass trên JAR cuối.
