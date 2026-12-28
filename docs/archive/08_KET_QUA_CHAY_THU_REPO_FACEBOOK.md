> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Kết quả chạy thử repo Facebook

> **Cập nhật triển khai:** đã tạo bản collector sửa riêng, chạy lấy 5 bài/Page và xuất dữ liệu theo `mock`. Xem [file thử nghiệm](../../experiments/README.md) và [mã/hướng dẫn](../../tools/facebook_collector/README.md). Phần dưới giữ lịch sử khảo sát repo nguyên trạng và các lỗi đã phát hiện.

**Ngày:** 28/12/2026. **Nguồn thử:** Page trường SGU và Page Tuổi trẻ khoa CNTT anh cung cấp. Không sử dụng tài khoản hoặc cookie cá nhân.

## Kết luận

**Đã có repo đọc được bài công khai: `mohdtalal3/facebook_post_comment_scraper`.** Đề xuất dùng phần đọc bài làm nền cho thử nghiệm v1 trước khi cân nhắc mua Apify; chưa triển khai nguyên web GUI và chưa coi kết quả này là bằng chứng ổn định dài hạn.

## Đã kiểm tra an toàn thế nào?

- Tải mã nguồn của bốn repo theo **commit cố định**; kiểm tra đường dẫn archive, lập hash file và rà mã khởi chạy, truy cập file, kết nối mạng, phụ thuộc.
- Microsoft Defender quét các snapshot nguồn và các bộ wheel đã tải: **không phát hiện mối đe dọa**. Đồng thời đối chiếu hash wheel với PyPI và kiểm tra cảnh báo lỗ hổng công bố.
- Chỉ repo qua bước xem xét mới được chạy. Chạy trong container **non-root**, hệ thống file chỉ đọc, bỏ capabilities, giới hạn CPU/RAM/thời gian; chỉ gắn snapshot và runner ở chế độ đọc, không gắn thư mục cá nhân hoặc Docker socket.
- Chỉ gọi phần đọc bài; không mở web GUI, đăng nhập, nạp cookie trình duyệt, đọc `pickle`, tải ảnh hoặc lấy bình luận. Runner giới hạn đích mạng, số yêu cầu và dừng khi gặp HTTP 401/403/429.

Đây là rà soát có giới hạn và biện pháp giảm rủi ro, **không phải chứng nhận mã nguồn tuyệt đối không có mã độc**. Antivirus không thay thế việc kiểm tra phụ thuộc và cô lập thực thi.

## Kết quả theo repo

| Repo | Xử lý thực tế |
| --- | --- |
| [mohdtalal3/facebook_post_comment_scraper](https://github.com/mohdtalal3/facebook_post_comment_scraper/tree/0dccf9f378622930994ed9e7e7989f70fb9367a8) | **Đã chạy:** ba lượt độc lập mỗi Page, giới hạn lần lượt 3, 3 và 10 bài. Cả sáu lượt đều trả dữ liệu. |
| [pb2106/facebook-scraper](https://github.com/pb2106/facebook-scraper/tree/0714d809ab129eca9055e5ddb12887126e0477fe) | **Không cài/chạy:** chuỗi phụ thuộc mặc định `requests-html → pyppeteer → urllib3<2` dẫn tới nhánh có cảnh báo lỗ hổng công bố. |
| [kevinzg/facebook-scraper](https://github.com/kevinzg/facebook-scraper/tree/567711fbab3e014504a1d4f33f882c2b29d71584) | **Không cài/chạy:** cùng vấn đề ràng buộc phụ thuộc cũ nói trên. |
| [FaustRen/facebook-graphql-scraper](https://github.com/FaustRen/facebook-graphql-scraper/tree/d1b5115f35736948db4dead4d60227a63b72e5e3) | **Không cài/chạy:** đã tải wheel để kiểm tra; ràng buộc nguyên trạng giải ra `cryptography 47.0.0` và `setuptools 80.10.2`, có advisory đang công bố. |

Các repo bị dừng **không bị kết luận là mã độc**. Đây là quyết định không thực thi nguyên trạng khi kiểm tra phát hiện rủi ro phụ thuộc. Chưa sửa ràng buộc để ép chúng chạy. Repo `harshit776` đã bị loại từ bước khảo sát trước vì lỗi cú pháp Python 3 và phạm vi không phù hợp.

## Dữ liệu lấy được ở lượt phân trang

| Mẫu kiểm tra | Page trường | Page Tuổi trẻ CNTT |
| --- | ---: | ---: |
| Bài trả về / ID không trùng | 10 / 10 | 10 / 10 |
| Có timestamp | 10/10 | 10/10 |
| Có phần chữ trong kết quả | 7/10 | 9/10 |
| Thứ tự ngày trong mẫu | Mới → cũ | Mới → cũ |
| Ba ID đầu nhất quán qua ba lượt | Có | Có |
| Số yêu cầu HTTP ở lượt 10 bài | 6 | 6 |
| Thời gian cả container ở lượt đó | Khoảng 8 giây | Khoảng 9 giây |

Tên đơn vị gắn với bài trong lượt có quan sát khớp hai Page mục tiêu. Bản ghi có permalink hoặc link theo ID; chưa đối chiếu thủ công toàn bộ bài/link với giao diện Facebook. Không gọi mười bài này là toàn bộ hoặc chắc chắn mới nhất trên Page.

Caption rỗng chưa đủ để kết luận bài gốc không có chữ hoặc parser làm mất chữ. Với v1 cần nhãn dự phòng như **“Bài đăng Facebook — mở nguồn để đọc”**, không tự tạo nội dung thay thế. Repo còn có logic bỏ qua một số bài video/reel; do đó chưa đáp ứng lời hứa lấy mọi định dạng.

## Đề xuất của em

1. Chọn **phần đọc bài của mohdtalal3** để làm adapter thử nghiệm nhỏ, ghim commit; bổ sung timeout, chống trùng theo ID, trạng thái nguồn và log. Giữ nguồn web hoạt động độc lập.
2. Không đưa nguyên GUI lên Internet. Phạm vi kiểm tra lần này chỉ đủ quyết định chạy thử phần đọc bài trong container.
3. Trước khi dùng làm nguồn đáng tin, thử tối thiểu bảy ngày và đối chiếu bài mới, bài ghim, bài chia sẻ, bài sửa, bài video và trường hợp caption rỗng. API nội bộ và mã truy vấn cố định vẫn có thể thay đổi.
4. Giữ Apify làm phương án cân nhắc khi công bảo trì vượt lợi ích. Hiện chưa có tài khoản nên chưa chạy Actor hay phát sinh phí Apify.

**Bằng chứng:** [tóm tắt số đo](../../research/facebook/runtime_summary.json), [kết quả từng lượt](../../research/facebook/runtime_results.json), [rà nguồn](../../research/facebook/source_audit_inventory.json), [phụ thuộc HTTP đã dùng](../../research/facebook/http_dependency_audit.json), [phụ thuộc legacy](../../research/facebook/legacy_dependency_risks.json), [wheel FaustRen](../../research/facebook/faust_wheels_audit.json).

## Bổ sung: có lấy trọn vẹn và dùng lâu dài được không?

**Chưa thể xác nhận lấy trọn vẹn. Có thể phát triển thành nguồn dùng lâu dài nếu có bảo trì và kiểm chứng độ bao phủ.** Số 7/10 và 9/10 chỉ là số bài có phần chữ trong kết quả, không phải tỷ lệ lấy đủ caption. Bài video/reel đang bị bộ đọc bỏ qua; ảnh/album, toàn bộ lịch sử và cập nhật bài cũ chưa được kiểm chứng đầy đủ.

Đã kiểm tra parser bằng dữ liệu giả trong container tắt mạng: JSON hợp lệ chứa caption có dấu `{` hoặc `}` riêng lẻ bị mất khối dữ liệu; trường hợp thường và `{}` cân bằng vẫn giữ được. Phản hồi lỗi giả lập cũng được trả thành danh sách rỗng. Xem [kết quả kiểm tra parser](../../research/facebook/parser_correctness_results.json). Đây chưa phải bằng chứng giải thích các caption rỗng trong mẫu Facebook.

Ưu tiên sửa khi xây adapter: dùng parser JSON đúng chuẩn và giữ lỗi upstream; phân biệt các loại bài; kiểm tra nhiều vị trí caption, tách nội dung chia sẻ; xử lý bài ghim và phân trang; cập nhật bản ghi theo ID thay vì chỉ bỏ qua bài đã lưu; thêm cảnh báo khi nguồn trả thiếu/rỗng bất thường. Mã truy vấn nội bộ cố định vẫn có thể phải bảo trì khi Facebook thay đổi.

Với v1, đề xuất mục tiêu rõ: phát hiện thông báo công khai, lấy ngày và link nguồn, dùng phần chữ đầu làm tiêu đề khi có. Chưa hứa sao lưu đủ mọi thành phần của Facebook. Cần đối chiếu nguồn thực tế qua nhiều ngày trước khi công bố mức bao phủ. Bổ sung này mới kiểm chứng lỗi và đề xuất chỉnh sửa; chưa sửa mã repo hoặc triển khai adapter.
