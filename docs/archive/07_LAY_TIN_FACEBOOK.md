> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Lấy tin Facebook cho LatestEventSchool

> **Cập nhật sau khi chạy repo:** đã có kết quả đọc được bài trên hai Page bằng phần đọc bài của mohdtalal3. Xem [kết quả chạy thử và kiểm tra an toàn](08_KET_QUA_CHAY_THU_REPO_FACEBOOK.md). Phần dưới giữ lại đánh giá trước khi chạy; thứ tự ưu tiên và trạng thái thử nghiệm đã được cập nhật trong bản kết quả mới.

**Kiểm tra:** 28/12/2026. **Phạm vi:** hai Page anh cung cấp, anh không có quyền quản trị. Áp dụng cho v1: lấy dòng tiêu đề, ngày và link gốc; chưa thêm AI hoặc tài khoản.

## 1. Đề xuất chốt

**Apify là ứng viên nên thử trước nếu muốn giảm công tự bảo trì. Chưa đủ bằng chứng gọi nó ổn định trên hai Page SGU.** Duy trì website khoa/CTSV làm nguồn chính, Facebook là nguồn có thể tạm gián đoạn mà bảng tin vẫn hoạt động.

Về dài hạn, tích hợp chính thức với quyền phù hợp và sự hợp tác của đơn vị phát hành là hướng ưu tiên. Một tài khoản Facebook cá nhân không thay thế quyền đọc Page qua API.

## 2. So sánh các cách

| Cách | Đánh giá cho trường hợp của anh |
| --- | --- |
| **Meta Graph API** | Giao diện chính thức, ưu tiên khi đáp ứng điều kiện. Không có quyền quản trị vẫn có hướng xin Page Public Content Access, nhưng cần App Review và business verification; chưa biết dự án cá nhân được duyệt hay không. Không phải chỉ tạo token cá nhân là đọc được. [Điều kiện Meta](https://developers.facebook.com/documentation/development/features-reference/page-public-content-access) |
| **Apify do Apify duy trì** | Có API và nhà cung cấp bảo trì bộ lấy tin. Đáng thử trước trong nhóm dịch vụ, nhưng vẫn phụ thuộc Facebook, nhà cung cấp và chi phí; không bảo đảm đầy đủ, không có số đo riêng cho SGU. [Actor](https://apify.com/apify/facebook-posts-scraper) |
| **Tự chạy repo GitHub** | Kiểm soát được mã và lịch chạy, đổi lại phải tự xử lý phiên đăng nhập nếu cần, thay đổi trang, thư viện và lỗi dữ liệu. Chưa có repo nào trong đợt này được xác nhận chạy ổn định trên hai Page. |
| **Đơn vị phát hành/CTV bổ sung link** | Phương án dự phòng ít phụ thuộc bộ cào. Phải có người thực hiện, giữ nguồn và phạm vi sử dụng phù hợp; v1 chưa có Admin UI thì chưa mặc định có luồng nhập này. |

Thuê một dịch vụ không tự giải quyết quyền thu thập hoặc công bố lại nội dung. Cần kiểm tra điều kiện áp dụng trước khi đưa nguồn vào dịch vụ công khai; đây là đánh giá vận hành, chưa phải kết luận pháp lý.

## 3. Những gì đã kiểm tra thật

- Gửi HTTP GET không đăng nhập tới [Page trường](https://web.facebook.com/TruongDaihocSaiGon.SGU) và [Page Tuổi trẻ CNTT](https://web.facebook.com/TuoitrekhoaCongngheThongtinSGU): cả hai trả **HTTP 200**, có đúng tên Page. Mẫu phản hồi chưa cho permalink bài đăng theo các dấu hiệu đã kiểm tra; **chưa trích được bộ bài đăng sử dụng được**. Không kết luận mọi cách đọc công khai đều thất bại.
- Đọc metadata GitHub và kiểm tra tĩnh mã/tài liệu của sáu repo. File `crawler.py` của repo anh gửi **không qua phân tích cú pháp Python 3**, lỗi câu lệnh `print` ở dòng 62.
- Đọc API công khai của Apify: lấy được metadata, bảng phí và schema build **0.0.442**. Schema có `startUrls`, `resultsLimit`, `captionText`, `onlyPostsNewerThan`, `onlyPostsOlderThan`; **không có `onlyNewPosts`**.
- Chưa chạy Actor Apify vì anh chưa có tài khoản; **chưa phát sinh phí Apify**. Chưa cài/chạy runtime các thư viện scraper, chưa dùng tài khoản/cookie Facebook, chưa đo độ ổn định dài ngày.

Các phép GET và dấu hiệu HTML chỉ là kiểm tra khả năng tiếp cận, không phải phép đo độ đầy đủ. Từ “login” hoặc “checkpoint” xuất hiện trong HTML cũng không đủ để kết luận đang bị checkpoint.

## 4. Các repo đã tìm và đánh giá

Ngày dưới đây là `pushed_at` do GitHub trả về cho toàn repo, không chứng minh lần sửa thuật toán hoặc chất lượng bảo trì.

| Repo | Lần push quan sát | Nhận định |
| --- | --- | --- |
| [harshit776/facebook_crawler](https://github.com/harshit776/facebook_crawler) | 11/08/2019 | Thiên về dữ liệu cá nhân, ảnh/bạn bè; có đăng nhập và Selenium locator cũ. File chính lỗi cú pháp Python 3; metadata chưa nhận diện license. **Loại khỏi nền tảng v1.** |
| [kevinzg/facebook-scraper](https://github.com/kevinzg/facebook-scraper) | 22/06/2024 | Đúng nhóm bài toán Page, nhưng không có push gần đây trong mẫu kiểm tra. Có [issue không trả bài](https://github.com/kevinzg/facebook-scraper/issues/1130) với phản hồi kéo dài sang 2026. **Không chọn làm nguồn chính nếu chưa thử lại.** |
| [moda20/facebook-scraper](https://github.com/moda20/facebook-scraper) | 14/06/2024 | Là fork của kevinzg; chưa thấy căn cứ từ đợt kiểm tra để đánh giá ổn định hơn. **Ưu tiên thấp.** |
| [FaustRen/facebook-graphql-scraper](https://github.com/FaustRen/facebook-graphql-scraper) | 08/12/2026 | Có cập nhật mới hơn; hướng Selenium/GraphQL cần đánh giá riêng chi phí trình duyệt và phụ thuộc vào cấu trúc nội bộ. **Ứng viên thử tự host**, chưa xác nhận hoạt động trên SGU. |
| [pb2106/facebook-scraper](https://github.com/pb2106/facebook-scraper) | 21/11/2026 | Được tác giả nhắc là fork sửa lỗi trong issue nói trên. **Ứng viên thử đối chứng**, lời nhận sửa lỗi chưa phải kết quả thử độc lập. |
| [mohdtalal3/facebook_post_comment_scraper](https://github.com/mohdtalal3/facebook_post_comment_scraper) | 15/11/2026 | Giới thiệu công cụ GraphQL có GUI và cookie. Cần kiểm tra khả năng chạy nền và quản lý phiên; **chưa ưu tiên cho bộ thu thập v1 gọn**. |

Mã nguồn mở giúp kiểm soát và sửa mã; license của repo không cấp quyền truy cập dữ liệu Facebook. Repo có cập nhật mới hoặc nhiều sao cũng chưa chứng minh không bỏ sót bài.

## 5. Kiểm chứng lại đề xuất Apify

**Giá:** trang gói xác nhận Free có **5 USD usage/tháng**, Starter **19 USD/tháng** gồm usage tương ứng. [Bảng gói](https://apify.com/pricing)

Metadata giá Actor đọc trực tiếp tại ngày khảo sát cho mức **FREE**: `post` **0,005 USD/bản ghi**, `actor-start` **0,001 USD/lượt**, `filter-applied` **0,002 USD/bài khi áp dụng lọc ngày**. Header “từ 2 USD/1.000 bài” là mức thấp nhất quảng bá; không phải đơn giá FREE. [Metadata giá](https://api.apify.com/v2/acts/apify~facebook-posts-scraper)

**`onlyNewPosts`:** không có trong schema build đã đọc. Không nên cấu hình cờ đó cho Actor này hoặc hiểu rằng chỉ trả tiền cho bài chưa lưu trong DB. Các Actor cộng đồng có thể dùng cùng tên tính năng với cơ chế và phí khác. [Schema trong build](https://api.apify.com/v2/acts/apify~facebook-posts-scraper/builds/default)

Ví dụ tính phí **giả định**: hai Page, chạy chung một lượt, mỗi lượt trả đủ năm bài/Page, tháng 30 ngày, không bật lọc ngày:

| Tần suất | Bản ghi trả về/tháng, kể cả trùng giữa các lượt | Phí sự kiện ước tính |
| --- | ---: | ---: |
| Một lần/ngày | 300 | 1,53 USD |
| Hai lần/ngày | 600 | 3,06 USD |
| Bốn lần/ngày | 1.200 | 6,12 USD |
| Tám lần/ngày | 2.400 | 12,24 USD |

Công thức: **lượt chạy × 0,001 + bản ghi trả về × 0,005**. Phí lọc ngày và khoản sử dụng khác nếu có chưa tính; đây không phải hóa đơn dự báo. Chống trùng trong DB chỉ giữ bảng tin sạch, không hoàn lại phí cho bản ghi đã được Actor tính ở nhiều lượt.

Vì vậy, con số 60–150 **bài mới** mỗi tháng chưa đủ để suy ra chi phí. Phải đo số bản ghi bị tính, tần suất và tùy chọn trên lượt chạy thực.

## 6. Khi đưa vào dự án v1

**Tác vụ nền → nguồn Facebook độc lập → kiểm tra dữ liệu → chống trùng → lưu → bảng tin chung.**

- Ưu tiên ID bài để chống trùng; dự phòng bằng permalink chuẩn hóa. Giữ tham số định danh như `story_fbid`/`id` nếu URL cần chúng; không xóa mọi query string.
- Facebook thường không có tiêu đề riêng: dùng dòng đầu caption làm tiêu đề trích đoạn. Bài không có chữ dùng nhãn trung tính để mở nguồn; v1 chưa cần AI/OCR.
- Tách ngày nguồn đăng khỏi thời điểm phát hiện. Không khẳng định mẫu đầu vào luôn mới nhất hoặc bao phủ hết bài; kiểm tra bài ghim, bài chia sẻ và bài ảnh.
- Ghi lần lấy thành công, lỗi và chi phí; nguồn Facebook lỗi không chặn nguồn web. Job thành công nhưng rỗng chưa đồng nghĩa Page không có bài mới.
- Cơ chế chỉ lấy bài mới, nếu dùng Actor khác sau này, có thể bỏ qua bài cũ được sửa. Cần quyết định riêng cách kiểm tra cập nhật.

## 7. Cách xác nhận ổn định trước khi chọn

Đề xuất thử **ít nhất bảy ngày** trên đúng hai Page; nếu ít bài mới thì kéo dài. Đối chiếu một tập link do người kiểm tra nhìn thấy với kết quả công cụ, gồm bài chữ, ảnh, chia sẻ, bài ghim và bài sửa nếu có.

Đo: số bài đối chiếu lấy được, link/ngày đúng, số trùng, độ trễ, lỗi/rỗng bất thường, chi phí thực và công sửa. Tỷ lệ job `SUCCEEDED` của nhà cung cấp không thay thế tỷ lệ lấy đủ thông báo SGU.

Đã chuẩn bị một lượt Apify **tối đa ba bài/Page, trần 0,10 USD**, mặc định chỉ xem trước và chưa chạy. Script cùng log kiểm tra nằm trong [thư mục nghiên cứu](../../research/facebook/README.md).

**Kết luận:** hiện ưu tiên thử Apify; nếu muốn tự host, thử đối chứng hai ứng viên có cập nhật mới là FaustRen và pb2106. Chưa chọn repo nào làm nền tảng production; chưa có kết quả để hứa lấy Facebook đầy đủ, tức thời và ổn định lâu dài.
