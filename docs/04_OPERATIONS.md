# 04 — vận hành và an toàn

**trạng thái:** chính sách mục tiêu; lịch/triển khai production chưa cài. `T-05` phải được hoàn thiện trước khi ra mắt.

**đầu vào mới:** ngân sách thuê dịch vụ 0đ, GitHub/Compose/CI/CD từ sớm; hướng tự host bằng máy sẵn có là đề xuất có điều kiện. chưa biết máy đích có bật liên tục/có domain hay đường CD hay không. so sánh free tier được kiểm tra tại [tech stack](03_TECHNICAL_PLAN.md), không coi “free” là mọi thành phần luôn chạy.

## vận hành mục tiêu

- Facebook mỗi giờ một lượt/nguồn; tránh chạy chồng cùng nguồn. nhịp website là cấu hình riêng, hoàn thiện cùng adapter.
- một nguồn lỗi không chặn các nguồn khác hoặc API đọc dữ liệu cũ.
- phân biệt đã chạy, đọc được một phần, cần đọc bù, lỗi và thành công trong phạm vi đã kiểm tra. không đặt dấu “đã cập nhật đủ” chỉ vì HTTP 200.
- nếu máy chạy worker tắt thì lịch không tự xảy ra; khi khởi động lại phải phát hiện khoảng gián đoạn và đọc bù. chạy trên máy chủ nào được quyết định ở `T-05`.
- đã đề xuất retention/cache/backup và observability profile trong tech stack; chưa tạo lịch xóa/backup hay bật Prometheus/Grafana. cảnh báo Ops đi đích riêng với tin sinh viên.

## xử lý sự cố

| dấu hiệu | hành động |
| --- | --- |
| timeout/5xx tạm thời | retry hữu hạn theo `T-03`; vẫn lỗi thì lưu kết quả một phần, giữ dữ liệu cũ, báo nguồn |
| 401/403/429 hoặc yêu cầu đăng nhập | dừng nguồn; không xoay proxy/tài khoản để vượt chặn |
| cursor lặp/hết ngân sách | đánh dấu chưa hoàn tất; tiếp tục/khởi động lại an toàn theo thiết kế đọc bù |
| thiếu caption | giữ link và trạng thái thiếu; không bịa nội dung hoặc coi là bài không có chữ |
| nguồn trả rỗng bất thường | phân biệt hết dữ liệu với parser hỏng; không xóa kho hoặc tuyên bố không có bài mới |
| nhiều lượt lỗi liên tiếp | cảnh báo cho chủ dự án; ngưỡng và kênh cảnh báo chốt ở `T-05` |
| ghi DB/API lỗi | ghi nhận riêng với lỗi nguồn; không mất bài chưa lưu hoặc đánh dấu đã xuất bản trước khi ghi thành công |

`missing_required_variable_value` hiện là cảnh báo API có trong bằng chứng thử nghiệm. không phải Defender phát hiện virus; cũng chưa biết chính xác nó ảnh hưởng trường nào. giữ cảnh báo thay vì che đi.

## trước khi thực thi mã nguồn/thư viện mới

rà nguồn gốc và diff, giấy phép/phạm vi dùng, dependency và mã khởi chạy; quét antivirus rồi chạy thử cô lập với quyền tối thiểu, giới hạn tài nguyên và đích mạng. không tự chạy GUI/script cài đặt của repo lạ; không tắt Defender/thêm ngoại lệ để ép chạy. scan sạch không chứng nhận an toàn tuyệt đối.

runner hiện tại kiểm tra manifest/hash, quét Defender, đối chiếu image Docker và chạy non-root/read-only. mã/config thay đổi phải qua rà soát/test rồi mới lập manifest mới; không tự cập nhật hash để bỏ qua rà mã. xem [hướng dẫn thực tế](../tools/facebook_collector/README.md).

## đầu ra bắt buộc của T-05

| phần | cần ghi cụ thể để người khác làm theo được |
| --- | --- |
| hạ tầng/chi phí | nơi chạy FE/BE/DB/worker, giới hạn gói và ngân sách đã chọn; không lấy giá khảo sát cũ làm báo giá hiện tại |
| cấu hình | tên biến, giá trị mẫu không nhạy cảm, nơi cấp secret; không dán token/password vào tài liệu hoặc Git |
| deploy | build/migrate/start/health check, cấu hình lịch và múi giờ, domain/TLS nếu dùng |
| sao lưu | dữ liệu nào, nơi lưu, tần suất/retention, mã hóa/quyền truy cập theo hạ tầng được chọn |
| khôi phục/rollback | lệnh khôi phục đã thử, kiểm tra dữ liệu sau phục hồi, cách quay lại bản trước |
| giám sát | số lượt lỗi, lần thành công cuối, độ trễ, bài mới/sửa, backlog đọc bù; ngưỡng và nơi nhận cảnh báo |

trước ra mắt phải có lần khôi phục thử và đối chiếu dữ liệu, không chỉ có file backup. public API không được trả raw response, secret hoặc log nội bộ; FE không thực thi HTML/JS thô trong caption.

**chưa có trong workspace:** runbook deploy hoàn chỉnh, nhà cung cấp đã chọn, production URL và scheduler hoạt động. không tự ghi lệnh giả vào checklist như thể đã chạy.
