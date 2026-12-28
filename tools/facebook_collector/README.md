# Facebook collector 0.2.2

**phân biệt mã và mục tiêu:** file này mô tả mã đang có. [workflow hiện hành](../../docs/02_WORKFLOW.md) yêu cầu nhóm 5 bài, giữ mọi bài hợp lệ nhận được và tự đọc bù khi cả nhóm đều mới; collector 0.2.2 chưa đáp ứng đủ. xem `I-01` trong [checklist](../../docs/05_IMPLEMENTATION_CHECKLIST.md).

bộ lấy tin thử nghiệm cho hai Page SGU. phần request điều chỉnh từ repo MIT `mohdtalal3/facebook_post_comment_scraper`, commit `0dccf9f378622930994ed9e7e7989f70fb9367a8`; giữ [giấy phép](LICENSE.upstream). parser, kiểm tra, kho dữ liệu và xuất file được viết lại. không chạy GUI/script cài đặt của upstream.

## chạy từ thư mục gốc

máy hiện tại cần Docker đang hoạt động, image đã kiểm tra `latestevent-fb-http:20261228`, Python và Defender được ghim trong manifest.

```powershell
python tools/run_facebook_experiment.py
```

lấy lại toàn bộ cửa sổ cấu hình, bỏ qua dừng sớm theo ID đã biết:

```powershell
python tools/run_facebook_experiment.py --reconcile
```

xuất lại bản xem từ kho hiện có, không gọi Facebook:

```powershell
python tools/run_facebook_experiment.py --render-existing
```

cả ba lệnh kiểm tra hash và quét Defender trước khi thực thi module. mã/config thay đổi, có file lạ hoặc scan không đạt thì dừng. sau khi sửa phải rà mã, kiểm tra phụ thuộc nếu có đổi, quét, test rồi mới ghi manifest được duyệt. không tự làm mới manifest để bỏ qua kiểm tra.

## cấu hình và lịch chạy

`config.json`: hai Page; lượt thường tối đa 2 batch, chọn và lưu tối đa 5 bài/Page. Facebook hiện trả 3 bài/batch dù yêu cầu 5, nên có thể nhận 6 ứng viên rồi chọn 5 theo thời gian. `--reconcile` dùng riêng ngưỡng 24 ứng viên/8 batch, giữ tối đa 24 bài để phục hồi khi cần. cửa sổ công khai không chứng minh bao phủ mọi bài.

mục tiêu đã chốt là mỗi giờ, nhưng **chưa cài lịch nền**; không dùng A/B/C mặc định. mã hiện tại chỉ báo khi cả 5 bài không trùng ID nào trong kho, chưa tự đọc bù. scheduler khi triển khai phải chạy từ thư mục dự án và không chạy chồng; exit code `2` báo lượt có Page chưa đạt yêu cầu. `ok_with_warnings` vẫn exit `0` vì đọc được dữ liệu; cần đọc cảnh báo trong report riêng.

lock là `experiments/.facebook_collector.lock`, tự xóa khi lệnh kết thúc bình thường hoặc gặp lỗi được xử lý. nếu máy mất điện/tiến trình bị kill, kiểm tra chắc chắn không còn collector chạy rồi mới xóa đúng file lock đó; không xóa kho dữ liệu.

## file đầu ra

| file trong `experiments/` | mục đích |
| --- | --- |
| `facebook_latest_posts.md` | đọc và kiểm tra; trộn các Page mới → cũ, giờ Việt Nam |
| `facebook_latest_posts.json` | **mảng chung**, mỗi phần tử chỉ `link`, `context`; tối đa 5 bài/Page |
| `facebook_posts_by_page.json` | cùng bản xem, nhóm theo Page; giữ kiểu dữ liệu của bản cũ |
| `facebook_archive.json` | kho chính: mọi ứng viên đã lưu, ID, ngày đăng, nguồn, caption, lịch sử sửa; nên nhập DB từ đây |
| `facebook_fetch_report.json` | kết quả lượt mới nhất, thứ tự export, nguồn lỗi, cảnh báo, kiểm tra an toàn, đối chiếu `mock` |
| `runs/*.json` | báo cáo từng lượt, kể cả lượt lỗi một phần |
| `facebook_fetch.log` | tiến trình lượt mới nhất |

kho cập nhật theo `Page + post_id` và ghi atomic. Page lỗi không làm rỗng dữ liệu cũ; bản xem có thể chứa dữ liệu từ lần trước, report ghi sức khỏe từng nguồn. caption rỗng/có cờ cắt ngắn không ghi đè caption cũ; nội dung giữ lại được đánh dấu. bài sửa có lịch sử; bài không còn xuất hiện **không tự coi là đã bị xóa**.

`mock` có thể gồm nhiều ví dụ, được đọc như dữ liệu tham chiếu, không `eval`; đối chiếu từng mẫu trong toàn bộ kho. Unicode/khoảng trắng chỉ được chuẩn hóa khi so sánh; nhãn giao diện “Ẩn bớt” cuối mẫu được loại riêng khỏi phép so sánh và ghi rõ trong report. không sửa caption nguồn để ép khớp. caption trong Markdown nằm trong khối chữ thuần; không tải ảnh nhúng hoặc thực thi HTML/JS của bài đăng.

## an toàn và giới hạn

- trước mỗi lượt: đối chiếu hash mã/config/controller và quét Defender. hash kiểm tra thay đổi; scan sạch không chứng nhận an toàn tuyệt đối.
- image phải đúng ID đã kiểm tra. container non-root, read-only, giới hạn RAM/CPU/PID/thời gian, drop capabilities; chỉ mount mã đọc, không mount home, credentials hoặc Docker socket. chỉ ID bài công khai được truyền vào stdin.
- HTTP chỉ cho phép ba hostname Facebook công khai qua HTTPS, kiểm tra địa chỉ đích, giới hạn request/response; dừng khi gặp đăng nhập/checkpoint/401/403/429. không xoay proxy, không dùng tài khoản/cookie cá nhân.
- giữ bài ảnh/video và link, chưa tải media/OCR. fallback chỉ đọc JSON nhúng công khai của permalink, theo ID khớp và giới hạn số lần; có thể vẫn không có caption.
- cảnh báo API `missing_required_variable_value` còn tồn tại, được giữ trong report; khác cảnh báo virus. chưa biết chính xác biến thiếu nên chưa có bản sửa được xác minh cho phần này.
- “mới nhất” là trong cửa sổ công khai đã quan sát và kho đã lưu. **chưa đo recall 99%, chưa bảo đảm mọi bài hoặc toàn bộ caption**. lịch chạy cũng không khắc phục được bài nguồn không trả.

49 test offline chạy trong Docker tắt mạng kiểm tra parser, Relay stream, caption, phân trang, chế độ 5 bài/phục hồi, cảnh báo hụt cửa sổ, sắp xếp, giữ kho, mock nhiều mẫu và chặn truy cập sai. xem [phương án đồng bộ](../../idea/06_FIVE_POST_SYNC_PROPOSAL.md).
