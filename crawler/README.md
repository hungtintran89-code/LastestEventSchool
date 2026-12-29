# crawler — Java library

`src/main/java` cho SPI/model/transport/adapter; `src/test/java` và resources cho parser, phân trang, an toàn mạng. M01 dựng module build được, M02 đóng contract, M04 hiện thực và đối chứng.

đã có SPI/model, parser Facebook JSON/Relay, adapter HTTP ẩn danh cho 2 Page đã chốt và adapter website CTSV/WordPress. [trạng thái và bằng chứng](../progress/STATUS.md) phân biệt code đã build với nguồn đã kiểm chứng thật. không mặc định xem selector WordPress tổng hợp là đã chạy được trên FIT.

- `model/`, `spi/`: hợp đồng, content state, độ chính xác ngày, boundary và warning.
- `transport/`: HTTPS allowlist cố định, kiểm IP công khai, không cookie/proxy/script, giới hạn request/body/thời gian; gặp challenge dừng.
- `facebook/`: protocol MIT đã review, giữ cảnh báo, nối Relay fragment, caption chia sẻ, không cắt bài dư; cursor gắn đúng Page.
- `website/`: CTSV lấy link/tiêu đề/ngày từ 3 mục thông báo; FIT dùng Thim list theo HTML thật, HTML detail theo container đã xác minh. PDF chỉ lưu tham chiếu; gặp challenge phải dừng và báo trạng thái.
- `cli/CollectSample`: opt-in lấy mẫu, không khởi động Spring context, không ghi DB, không gửi thông báo.

test: `python -B test/M04/run.py` (offline). live sample: `python -B ops/local/collector_sample.py --live --limit 5` sau review/quét; kết quả JSON + Markdown trong `experiments/m04/`, giữ toàn bộ bài nhận được, chỉ preview 5. không chạy live trong CI. có thể chọn `--source sgu-ctsv`, `sgu-fit` hoặc handle của một trong hai Page.

đây là reader thử nghiệm có giới hạn, chưa có lịch/chống trùng DB/recovery M05. JS/ảnh/PDF/OCR không chạy; bài chỉ có ảnh giữ ID/link và trạng thái `NO_CAPTION`, không bịa nội dung ảnh. media Facebook hiện là link về bài gốc kèm loại media, không phải URL tải ảnh gốc.

giới hạn an toàn: DNS được kiểm tra trước request nhưng Java HttpClient tự resolve lần nữa, chưa pin IP; M08 cần egress policy khi đưa lên môi trường không tin cậy. chỉ fixed hosts và catalog hiện hành được phép, không phải API fetch URL tùy ý cho người dùng.

Python ở [tools/facebook_collector](../tools/facebook_collector/README.md) là baseline, không bị di chuyển/sửa trong M01. fallback nếu cần phải đáp ứng contract và không cắt mất bài dư; không coi CLI cũ giới hạn 5 bài là đã khớp mục tiêu mới.
