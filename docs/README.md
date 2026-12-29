# hồ sơ triển khai LatestEventSchool

**cập nhật: 29/12/2026.** đọc theo thứ tự dưới đây. đây là nơi lưu quyết định để những lần làm việc sau không phải hỏi lại nội dung đã chốt.

conversation mới bắt đầu ở [STATUS](../progress/STATUS.md). kế hoạch và phụ thuộc từng phần ở [roadmap M00–M09](08_MILESTONES.md), state/task do `progress/` sở hữu.

| thứ tự | tài liệu chính | câu hỏi được trả lời |
| --- | --- | --- |
| 1 | [sản phẩm](01_PRODUCT.md) | làm cho ai, làm gì, chưa làm gì? |
| 2 | [workflow chung](02_WORKFLOW.md) | tin đi từ nguồn lên web thế nào; lấy Facebook ra sao? |
| 3 | [tech stack](03_TECHNICAL_PLAN.md) | lựa chọn của anh, phương án em đề xuất, ràng buộc 0đ |
| 4 | [vận hành](04_OPERATIONS.md) | chạy lịch, xử lý lỗi, sao lưu và triển khai thế nào? |
| 5 | [checklist thực hiện](05_IMPLEMENTATION_CHECKLIST.md) | làm bước nào trước; nghiệm thu bằng gì? |
| 6 | [quyết định và việc còn mở](06_DECISIONS.md) | đã thống nhất gì; còn thiếu đầu vào nào? |
| 7 | [mô hình/cấu trúc dự án](07_ARCHITECTURE.md) | sơ đồ phần nào làm gì, cây thư mục, CI/CD, đường mở rộng |
| 8 | [milestone và cách làm từng phần](08_MILESTONES.md) | phụ thuộc, điểm góp ý, test gate và quản lý thay đổi |
| 9 | [review M00–M03](09_REVIEW_M00_M03.md) | đánh giá kiến trúc, lỗi đã tái hiện/sửa và giới hạn kiểm thử |
| 10 | [kết quả M04](10_M04_COLLECTORS.md) | bộ đọc 4 nguồn Java, mẫu thật, kiểm chứng và phần còn thiếu |
| 11 | [thiết kế đồng bộ M05](11_M05_IMPLEMENTATION.md) | khóa, K0, spool, ngân sách, admin và cache |
| 12 | [chạy M05](12_M05_RUNBOOK.md) | cấu hình, API quản trị, thử nguồn và recovery |

## cách phân biệt trạng thái

- **đã chốt:** yêu cầu/luồng được thống nhất; chưa có nghĩa đã code.
- **đã thực hiện:** có mã hoặc đầu ra kiểm tra được; dẫn tới bằng chứng.
- **đề xuất:** phương án để bàn tiếp, chưa dùng như quyết định cuối.
- **còn mở:** chưa đủ đặc tả để triển khai phần đó; được theo dõi bằng mã `T-*`.
- **lịch sử:** giữ để tra cứu bối cảnh; không lấy làm yêu cầu hiện hành.

## trạng thái thật hiện tại

| phần | trạng thái |
| --- | --- |
| ý tưởng, phạm vi v1, quy tắc bảng tin | đã ghi thành yêu cầu sản phẩm |
| workflow Facebook mỗi giờ, nhóm 5 bài, giữ toàn bộ bài thu được | Java M05 có triển khai và kiểm thử; kết quả gate theo STATUS; Python 0.2.2 giữ làm baseline |
| công cụ Facebook xuất JSON/Markdown | đã có bản thử nghiệm; [hướng dẫn](../tools/facebook_collector/README.md), [bằng chứng](../experiments/facebook_validation_report.json) |
| React foundation + Spring Boot health + Maven library | đã scaffold/build/test local trong M01; [lệnh chạy](../ops/local/README.md), [bằng chứng](../progress/STATUS.md) |
| DB, REST feed và import CLI | M02/M03 đã build/test thật; [review và sửa lỗi](09_REVIEW_M00_M03.md) |
| adapter Java/website | M04 có parser/adapter và test; gate/live từng nguồn theo [STATUS](../progress/STATUS.md) |
| UI Stitch đầy đủ | M06 chưa triển khai, hiện mới UI foundation |
| lịch và đọc bù | mã M05 có scheduler/checkpoint/spool, mặc định tắt; chưa chạy polling dài ngày |
| máy chủ public, theo dõi nhiều ngày | chưa triển khai/nghiệm thu, thuộc M08/M09 |
| cây thư mục, progress, test và CI | M00/M01 hoàn thành; hai workflow GitHub đã qua trên main và PR #5; [bằng chứng](../progress/evidence/M01-github-validation.json) |

**chưa thể gọi toàn bộ dự án là hoàn thiện.** kết quả M00–M05 và checkpoint tiếp tục theo STATUS; giao diện bảng tin, Telegram và triển khai thực tế thuộc M06–M09. cấu hình máy đích và các phần `T-*` còn mở theo milestone sở hữu; không dùng kết quả thử giới hạn để đóng nghiệm thu dài ngày.

## quy tắc cập nhật sau mỗi buổi bàn

1. cập nhật đúng tài liệu chủ đề; không tạo một file mới chỉ để lặp lại quyết định.
2. ghi quyết định mới/thay đổi vào [sổ quyết định](06_DECISIONS.md); ghi rõ mục nào bị thay thế và ảnh hưởng tới mã.
3. cập nhật checklist, trạng thái và link bằng chứng nếu đã làm/test. đề xuất chưa chạy không được đánh dấu đã thực hiện.
4. thông số mới phải có đơn vị, múi giờ, điều kiện dừng và cách xử lý lỗi. quyết định còn thiếu đưa vào `T-*`, không đoán thành yêu cầu của anh.
5. trước khi hỏi lại: đọc sổ quyết định và đặc tả hiện hành. lựa chọn nhỏ, đảo ngược được có thể tự xử lý và ghi lại; quyết định ảnh hưởng phạm vi/chi phí cần giải quyết khi tới bước đó.
6. kiểm tra lại liên kết và bằng chứng theo [hướng dẫn kiểm tra tài liệu](../research/documentation/README.md).

`idea/` là bản đọc nhanh; `tools/` ghi cách chạy mã hiện tại; `experiments/` và `research/` giữ bằng chứng. nếu mô tả mã khác mục tiêu, ghi thành việc phải sửa; không coi mã cũ là quyết định sản phẩm mới.

tra cứu bản cũ tại [khu lịch sử](archive/README.md). khi anh đưa chỉ đạo mới, cập nhật đặc tả chính và sổ quyết định trước; không âm thầm để hai phiên bản mâu thuẫn.
