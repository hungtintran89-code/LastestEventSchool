# M04 — nguồn và an toàn

phạm vi đã được anh xác nhận ở [M04 inputs](../../progress/M04_INPUTS.md). parser chỉ đọc HTML/JSON trơ, không thực thi script, tải ảnh/PDF, dùng tài khoản cá nhân hay vượt challenge.

- Jsoup 1.24.1 được chọn từ metadata Maven Central chính thức, ghim patch trước khi resolve/quét. Jackson theo BOM hiện hành; không lấy dependency từ repo cào mới.
- khảo sát đầu: FIT trả trang “request is being verified”; phải ghi BLOCKED khi live xác nhận, không dựng selector giả rồi nhận đã kiểm chứng. CTSV công khai danh sách thông báo/hoạt động, nhiều link trỏ thẳng PDF; adapter chỉ lấy tiêu đề/ngày/link/metadata, không bịa nội dung PDF chưa đọc.
- dữ liệu raw tạm ở `private_*` không đưa Git; fixture đưa vào test phải bỏ script/form/token, giữ provenance và phân biệt tổng hợp với mảnh HTML nguồn thật.
- baseline Python ở tools/facebook_collector giữ nguyên manifest. Java port phải giữ batch dư/Relay fragment/warnings và báo rõ giới hạn live; không tự biến lỗi/challenge thành Page rỗng thành công.

cập nhật sau khảo sát: web research service vẫn thấy FIT verification page; normal HTTPS từ máy/container lấy được HTML thật mà không cookie, đổi IP, proxy hay thực thi challenge. trang chủ dùng Thim `.thim-list-posts .item-post`, không phải danh sách `article` tổng quát; đã thêm fixture thực và parser tương ứng. ngày là `.article-date` day/month/year, precision DAY; detail là `article .entry-content`. homepage trộn nhiều chuyên mục, có bài cũ theo từng mục; luôn sort theo ngày và giữ cảnh báo `HOMEPAGE_CATEGORY_WINDOW`, không coi thứ tự DOM là thứ tự mới nhất toàn site. danh mục `/site/category/thong-bao/` là đường đọc tiếp do chính menu công khai dẫn.

FIT công bố RSS `/site/feed/` trong HTML; có thể đánh giá để giảm lệ thuộc theme sau, nhưng chưa dùng/kiểm chứng RSS trong M04 này. không tự nhận một endpoint vừa tìm thấy là đã chạy được.

đối chiếu lần Java live đầu với archive cũ: 10 bài trùng ID đều khớp nội dung và timestamp; 5 link `pfbid` đổi alias. vì vậy Java chuẩn hóa link theo numeric ID; quyết định và tác động ở [contract](../../contracts/README.md). chi tiết so sánh ban đầu ở `live_historical_comparison.json`; khác alias không tự chứng minh đổi nội dung.
