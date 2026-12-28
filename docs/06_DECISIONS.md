# 06 — quyết định và phần còn mở

**cập nhật: 28/12/2026.** đây là sổ tra cứu để không hỏi lại yêu cầu đã thống nhất. quy tắc chi tiết đặt ở tài liệu được dẫn, không sao chép thành nhiều đặc tả riêng.

## quyết định hiện hành

| mã | nội dung đã thống nhất | nơi ghi chi tiết |
| --- | --- | --- |
| D-01 | thí điểm sinh viên khoa CNTT SGU; có thể mở thêm khoa sau | [sản phẩm](01_PRODUCT.md) |
| D-02 | v1 công khai, không đăng nhập, không Admin UI, không AI; Telegram cơ bản được bổ sung theo D-11 | [sản phẩm](01_PRODUCT.md) |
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

## thay thế các ý tưởng cũ

| nội dung trước đây | trạng thái mới |
| --- | --- |
| lịch Facebook 2–3 lần/ngày | được thay bằng mục tiêu mỗi giờ; scheduler chưa được cài |
| mỗi lượt chỉ lưu 5 bài, web chỉ có 5 bài | đã được anh làm rõ: 5 là nhóm kiểm tra; lịch sử không bị giới hạn |
| A/B/C chọn file được hai lượt trả giống nhau | không dùng mặc định; phản hồi giống nhau không chứng minh đầy đủ |
| Facebook chỉ thêm tay ở giai đoạn sau | đã có collector thử nghiệm; tích hợp vào sản phẩm còn phải triển khai/kiểm chứng |
| URL cũ thì bỏ qua luôn | không tạo trùng nhưng vẫn kiểm tra nội dung sửa |
| mọi hình thức thông báo để sau v1 | anh bổ sung tích hợp Telegram cơ bản; web push/cá nhân hóa vẫn để sau |

## phần cần hoàn thiện trước khi giao code toàn bộ

đây là danh sách đầu việc thiết kế, **không phải bộ câu hỏi bắt anh trả lời ngay**. tiếp tục bàn từng mục và ghi kết quả tại tài liệu sở hữu; không dùng suy đoán làm quyết định đã chốt.

| mã | đầu ra còn thiếu | nơi cập nhật | chặn bước |
| --- | --- | --- | --- |
| T-01 | đã hoàn thiện M01: toolchain/lock, scaffold, script, build/test local và GitHub main/PR; đầu vào hạ tầng tiếp tục ở T-05 | [tech stack](03_TECHNICAL_PLAN.md), [M01-T03](../progress/tasks/M01-T03.md) | đã giải quyết |
| T-02 | schema/unique/index gồm outbox, thiếu ngày, REST/phân trang/trạng thái FE; chốt hành vi nút Telegram và mốc bật gửi | [tech stack](03_TECHNICAL_PLAN.md), [mô hình](07_ARCHITECTURE.md) | DB/API/FE/Telegram |
| T-03 | ngân sách đọc bù, điều kiện dừng với feed không tuần tự, tiếp tục khi cursor hết hạn, retry/khóa job | [kỹ thuật](03_TECHNICAL_PLAN.md) | collector production |
| T-04 | danh mục/selector hoặc endpoint website hiện hành, mức lấy lịch sử ban đầu và bộ mẫu kiểm tra | [kỹ thuật](03_TECHNICAL_PLAN.md) | adapter website |
| T-05 | ngân sách đã rõ 0đ; còn máy/domain/đường CD, secrets, Telegram target, nơi backup ngoài máy và kiểm chứng giới hạn tài nguyên | [vận hành](04_OPERATIONS.md) | chạy user thật |
| T-06 | tiêu chí chấp nhận có số đo: tập bài đối chiếu, độ trễ, xử lý bài bỏ sót và điều kiện bật nguồn Facebook public | [checklist](05_IMPLEMENTATION_CHECKLIST.md) | nghiệm thu/ra mắt |

## cách ghi thay đổi tiếp theo

`T-01` → M01; `T-02` → M02/M07; `T-03` → M05; `T-04` → M04; `T-05` → M08; `T-06` → M09. milestone chưa done không được dùng để ngầm đóng `T-*`. đã thấy HTML/ảnh Stitch trong workspace; React foundation đã build ở M01, chuyển thiết kế Stitch đầy đủ còn ở M06.

anh đã trả lời bộ câu hỏi stack; kết quả ở [tech stack](03_TECHNICAL_PLAN.md). React/Vite/TypeScript và Maven foundation/CI đã nghiệm thu trong M01; Tailwind/feed REST/Flyway/scheduler/ShedLock theo milestone sau. `T-01` đã đóng bằng bằng chứng run GitHub thật, không suy kết quả remote từ local.

ghi ngày, mã quyết định, nội dung mới, quyết định bị thay thế, lý do ngắn, file bị ảnh hưởng và tình trạng triển khai. chỉ thêm mục `T-*` khi thật sự phát sinh khoảng trống mới. sau khi giải quyết một mục, giữ dấu vết và chuyển nó sang đã hoàn thiện thay vì xóa lịch sử.
