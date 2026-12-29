# M04 — bộ đọc nguồn Java và kết quả nghiệm thu

**kết luận:** hoàn thành phạm vi adapter/lấy mẫu M04. Java đọc được 4 nguồn đã chốt trong lượt nghiệm thu ngày **29/12/2026, khoảng 03:08 giờ Việt Nam**. chưa đủ căn cứ gọi nguồn Facebook ổn định lâu dài hoặc cam kết lấy đủ 99%.

| nguồn | cửa sổ nhận được | nội dung đã nhận | giới hạn |
| --- | ---: | --- | --- |
| [Page SGU](https://www.facebook.com/TruongDaihocSaiGon.SGU) | 6 bài / 2 request | 4 bài có caption, 2 bài chỉ có ảnh giữ ID/link | API còn SOURCE_WARNING; chưa OCR |
| [Page tuổi trẻ CNTT](https://www.facebook.com/TuoitrekhoaCongngheThongtinSGU) | 6 bài / 2 request | cả 6 có caption | API còn SOURCE_WARNING |
| [website FIT](https://fit.sgu.edu.vn/site/) | 22 mục / 6 request | đọc HTML đầy đủ cho 5 mục mới nhất; 17 mục dư giữ metadata | homepage trộn nhiều chuyên mục; ngày không có giờ |
| [CTSV](https://ctsv.sgu.edu.vn/) | 15 mục / 2 request | 1 mục HTML có text; 14 mục trỏ PDF giữ tiêu đề/ngày/link | chưa tải/đọc PDF; ngày không có giờ |

**49 mục được giữ trong JSON; bản xem chọn 5 mục mới nhất mỗi nguồn trong cửa sổ đã đọc.** không cắt kho còn 5. xem [bản đọc](../experiments/m04/latest_posts.md), [JSON](../experiments/m04/latest_posts.json), [bằng chứng](../progress/evidence/M04-validation.json).

## đã sửa/làm gì

- port protocol/parser Python đã review sang Java: JSON/NDJSON, Relay caption đến muộn, streamed edges/cursor, bài chia sẻ/ảnh/video, thiếu ngày và partial. giữ mọi bài dư; lỗi detail không xóa dữ liệu đã nhận.
- đối chiếu 10 bài có sẵn trong archive: **caption và timestamp đều khớp**. phát hiện 5 alias `pfbid` thay đổi dù cùng ID; chuẩn hóa permalink numeric ID để tránh bản sửa giả. khóa chống trùng sau này vẫn là `sourceKey + externalId`.
- sửa FIT sau lỗi live ban đầu: theme Thim dùng `.item-post` và `.article-date`, không phải list `article` tổng quát. đã bổ sung fixture HTML thật, parser và test; giữ lượt thất bại trong lịch sử.
- CTSV lấy ngày từ nhãn ngày đăng, không lấy ngày trong tiêu đề. website date-only có `publicationPrecision=DAY`; Markdown hiện ngày Việt Nam, không giả giờ 00:00 là giờ đăng thật.
- HTTP cố định HTTPS/host, kiểm IP công khai, deadline/giới hạn body 5MiB và request, không cookies/account/proxy, không chạy JS/tải assets. challenge/rate-limit dừng và báo mã lỗi.

## workflow hiện chạy

`chạy mẫu có chủ ý → kiểm hash bản đã review/quét → GET/POST nguồn công khai → parse/chuẩn hóa → giữ batch dư + warnings → sort ngày giảm dần → JSON toàn bộ + Markdown xem 5 mục`.

adapter không ghi DB/gửi Telegram. mẫu không phải payload importer M03; không chép thẳng vào DB rồi nhận là đã có sync engine. command: `python -B ops/local/collector_sample.py --live --limit 5`; lệnh/test chi tiết ở [local runbook](../ops/local/README.md).

## kiểm chứng và an toàn

- **95 JUnit pass**: 39 crawler + 56 backend, có PostgreSQL tạm; không test skip. **27 test CI guard/preflight pass**; FE review có 13 test pass.
- parser Java so với **kết quả Python chạy thật offline**, không tự viết expected rồi nhận là đối chứng. fixture/provenance ở [crawler fixtures](../crawler/src/test/resources/fixtures/README.md).
- packaged CLI dry-run/import/re-import 48 bài lịch sử: 0 trùng, 0 outbox; API đọc đủ 48 qua 4 trang, DB ngắt trả 503 an toàn.
- Defender quét source/Jsoup/launcher và JAR cuối: không phát hiện mối đe dọa. OSV kiểm 79 thư viện Maven runtime đóng gói: 0 advisory khớp tại thời điểm kiểm tra. hash guard chặn artifact/launcher đổi khỏi hồ sơ review. **không phải chứng nhận tuyệt đối không có malware/lỗ hổng**; chưa quét CVE OS image/build plugins.

## phần cần làm tiếp

M05: sync DB/K0, đọc nhóm tiếp, lịch/khóa job/recovery/Redis; thêm migration và public DTO cho precision trước ingest website. chuẩn hóa alias cũ là thay đổi kỹ thuật, không coi là bài mới. M06 làm bảng tin; M07 Telegram; M08 triển khai/backup/egress/rate-limit. M09 đối chiếu nguồn nhiều ngày, đo bài thiếu/độ trễ trước khi tuyên bố mức ổn định.

ngân sách sample 8 HTTP attempts/nguồn, tối đa 4 batch; website tối đa 5 HTML detail/batch. đây là cấu hình thử nghiệm kỹ thuật, chưa phải ngân sách recovery M05. DNS check chưa pin IP của Java HttpClient; không cung cấp fetch URL tùy ý cho người dùng. warning Facebook là cảnh báo phản hồi nguồn, **không phải cảnh báo virus** và không được giấu để làm báo cáo xanh.
