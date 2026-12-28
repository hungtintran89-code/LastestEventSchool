> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Khảo sát nguồn và bằng chứng

**Ngày kiểm tra:** 28/12/2026, theo thời gian phiên làm việc tại Việt Nam.  
**Phương pháp:** mở trang công khai và kiểm tra phản hồi kỹ thuật cơ bản (HTTP/HTML/liên kết công khai), kết hợp đối chiếu kết quả lập chỉ mục. Không đăng nhập, không thử API có xác thực, không triển khai bộ thu thập sản xuất và không kiểm thử tải.

Kết quả dưới đây được đánh giá trực tiếp theo mục tiêu **bản sườn v1 siêu gọn (1 trang web công khai, không AI, không Admin UI)**: chỉ cần tự động lấy được **tiêu đề thông báo, thời gian (nếu có) và đường dẫn bài viết gốc** từ các website công khai ổn định.

## 1. Bảng tổng hợp cho bản sườn v1

| Nguồn | Quan sát thực tế trong phiên khảo sát | Vai trò ở bản sườn v1 | Ghi chú kỹ thuật cần lưu ý |
| --- | --- | --- | --- |
| [Website khoa CNTT](https://fit.sgu.edu.vn/site/) | Trả HTML công khai, đọc được trang chủ và bài viết; có các mục thông báo đào tạo, CTSV, Đoàn–Hội, học bổng | **Nguồn tự động ưu tiên số 1** | Phù hợp nhất cho bộ đọc v1 (có tiêu đề, ngày đăng, link gốc; cần kiểm tra thêm khả năng có sẵn RSS/WP-JSON để lấy ổn định hơn HTML) |
| [Phòng CTSV](https://ctsv.sgu.edu.vn/) | Phản hồi trực tiếp (`nginx`, HTML/PHP thuần); trang chủ liệt kê rõ tiêu đề và trỏ thẳng tới tệp `.pdf` (VD: `data/tbc/tbc41.pdf`, `data/gdct/gdct17.pdf`) | **Nguồn tự động ưu tiên số 1** | Lấy tiêu đề + ghép link `.pdf` đầy đủ từ HTML rất gọn (không đọc nội dung PDF ở v1); nhiều link không ghi ngày đăng → dùng thời điểm phát hiện để xếp thứ tự |
| [Phòng Đào tạo](https://daotao.sgu.edu.vn/) | Bị quá thời gian chờ (timeout ở cả HTTP và HTTPS tại thời điểm kiểm tra); kết quả lập chỉ mục cho thấy có danh mục thông báo và tệp PDF | **Để v2 (hoặc bật sau khi ổn định)** | Minh chứng rõ bộ thu thập phải có timeout ngắn và tách lỗi từng nguồn |
| [Cổng thông tin đào tạo](https://thongtindaotao.sgu.edu.vn/#/) | Phản hồi trang khung (`Microsoft-IIS/10.0`, Angular SPA hash routing `/#/`); HTML tĩnh ban đầu chưa chứa danh sách thông báo | **Để v2 (chỉ lấy phần công khai nếu có điểm đọc ổn định)** | Không đọc được bằng HTML parser đơn giản; tuyệt đối không đụng phần đăng nhập cá nhân |
| [Fanpage trường do anh cung cấp](https://web.facebook.com/TruongDaihocSaiGon.SGU) | Không đọc tự động được bài đăng công khai; nền tảng chặn thu thập tự động | **Để v2 (thêm tay qua Khu quản trị hoặc CTV đóng góp link)** | Không cào chui bằng cookie/tài khoản cá nhân; ở v1 công khai minh bạch rằng bảng tin mới tổng hợp website trường/khoa |

“Timeout” hoặc “mở lỗi” phản ánh trạng thái tại thời điểm kiểm tra, **không kết luận website ngừng hoạt động vĩnh viễn**.

## 2. Website khoa CNTT (`fit.sgu.edu.vn`): nguồn chuẩn nhất cho v1

Trang chủ hiển thị danh sách thông báo có tiêu đề, ngày đăng rõ ràng và đường dẫn đến từng bài chi tiết (ví dụ [bài thông báo khẩn SHCD khóa 23 ngày 21/12/2026](https://fit.sgu.edu.vn/site/thong-bao-khan-tuan-sinh-hoat-cong-dan-sinh-vien-khoa-23/)).

**Ý nghĩa cho v1:** là nguồn mẫu lý tưởng để kiểm chứng luồng *quét định kỳ → chuẩn hóa URL → sắp xếp mới nhất đến cũ nhất → mở bài gốc*. Khi sang bước kỹ thuật, nên kiểm tra thêm liệu website có mở sẵn `/feed/` hoặc REST endpoint công khai hay không để ít bị gãy khi đổi giao diện HTML.

## 3. Phòng CTSV (`ctsv.sgu.edu.vn`): lấy trực tiếp tiêu đề và link PDF

Trang chủ `ctsv.sgu.edu.vn` trả HTML thuần chứa các liên kết có tiêu đề mô tả rõ sự kiện trỏ thẳng sang tệp PDF, ví dụ: hội thao (`data/tbc/tbc41.pdf`), lịch khám sức khỏe (`data/tbc/tbc38.pdf`), học bổng (`data/tbc/tbc36.pdf`), Tuần SHCD (`data/gdct/gdct17.pdf`).

**Ý nghĩa cho v1:**
- Không cần tải hay OCR tệp PDF — chỉ cần lấy đúng dòng tiêu đề liên kết và ghép thành URL đầy đủ (`https://ctsv.sgu.edu.vn/data/...`) là sinh viên đã nhận biết được thông báo và bấm mở tệp gốc.
- Vì danh sách liên kết ở trang chủ CTSV không ghi ngày đăng thống nhất, v1 dùng `thời điểm phát hiện` và giữ thứ tự quét lần đầu để hiển thị hợp lý.

## 4. Phòng Đào tạo & Cổng thông tin đào tạo: bổ sung ở v2

- `daotao.sgu.edu.vn` (ví dụ mục [đăng ký môn học](https://daotao.sgu.edu.vn/index.php/thong-bao/dang-ki-mon-hoc) và [tài liệu lập chỉ mục](https://daotao.sgu.edu.vn/images/pdf/dang_ki_mon_hoc/262_TB_DKMH_bosung.pdf)) từng timeout khi kiểm tra → chưa nên để chặn tiến độ v1.
- `thongtindaotao.sgu.edu.vn/#/` là Angular SPA → chưa nên đưa headless browser nặng vào v1; chỉ bổ sung khi tìm được điểm đọc công khai nhẹ và ổn định.

## 5. Facebook: giải quyết ở v2 theo hướng bền vững

[Tài liệu Page Feed của Meta](https://developers.facebook.com/docs/graph-api/reference/page/feed/) yêu cầu quyền phù hợp khi đọc Page ngoài quyền quản trị; [hướng dẫn App Review](https://developers.facebook.com/docs/resp-plat-initiatives/appreview/tutorial/rejection_guide) xét duyệt chặt và Meta công khai chống scraping không phép ([How We Combat Scraping](https://about.fb.com/news/2021/04/how-we-combat-scraping/)).

Vì vậy v1 **không phụ thuộc vào Facebook**. Sang v2 khi có Khu quản trị (hoặc form đóng góp link từ cán bộ lớp/CTV có duyệt), việc thêm link bài Facebook nổi bật chỉ mất vài giây mà không vi phạm điều khoản nền tảng.

## 6. Nguồn tiềm năng khác đáng khảo sát thêm ở v2

Ngoài 5 nguồn ban đầu, thực tế sinh viên SGU còn hay cần thông báo từ các trang chuyên trách khác nếu công khai và ổn định (như trang Phòng Kế hoạch – Tài chính về học phí, Phòng Khảo thí về lịch thi, Thư viện hoặc các website Khoa khác khi mở rộng). Nên khảo sát nhanh sau khi v1 chạy ổn định với 2 nguồn cốt lõi.
