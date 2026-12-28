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
