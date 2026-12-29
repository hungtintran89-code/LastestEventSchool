# 01 — sản phẩm và phạm vi

**trạng thái:** yêu cầu nền của v1. quyết định liên quan: `D-01`, `D-02`, `D-03`, `D-04` trong [sổ quyết định](06_DECISIONS.md).

## mục tiêu

bổ sung D-26: nút lọc bài có thông tin cộng/ghi nhận ĐRL từ hoạt động, có quyền admin kiểm tra/sửa nhãn. không gắn true cho hướng dẫn chấm/nộp điểm; không kết luận false khi nội dung chưa đủ. [phạm vi và nghiệm thu](13_DRL_FILTER.md).

một website công khai tổng hợp thông báo trường/khoa cho sinh viên SGU, thí điểm CNTT. theo quyết định `D-22` thay `D-21`, admin (chủ dự án) thêm khoa và cấu hình Page Facebook cho khoa; người dùng chỉ chọn khoa đã có để theo dõi. website có nội dung chung vẫn là nguồn cấu hình dùng chung. mở web là xem được tin và bấm sang bài gốc. đây là yêu cầu mới, chưa phải tính năng đã triển khai.

## v1 có gì?

- một trang bảng tin, ưu tiên điện thoại, có phân trang để xem lịch sử.
- mỗi mục có tiêu đề/nhãn trích dẫn trung thực, tên nguồn, thời gian và link gốc.
- trộn các nguồn, xếp theo ngày đăng mới → cũ; không gom hết một Page trước Page khác.
- bộ lấy tin định kỳ, chống trùng, nhận biết nội dung sửa và giữ dữ liệu khi nguồn lỗi.
- trạng thái cập nhật từng nguồn; ghi rõ đây là dự án độc lập.
- bổ sung theo yêu cầu mới: giao diện gọn có chất portfolio và nút tích hợp Telegram. đề xuất nút mở kênh chung + BE gửi tin mới; hành vi này và luồng outbox xem [mô hình](07_ARCHITECTURE.md), chưa phải bot đã triển khai.

**5 bài là nhóm kiểm tra Facebook, không giới hạn tổng bài trong DB hoặc số tin có thể xem trên web.** kho giữ mọi bài hợp lệ thu được và lịch sử chỉnh sửa; không hứa đã sao lưu toàn bộ Facebook từ trước tới nay.

## chưa làm ở v1

đăng nhập/đăng ký cho sinh viên, CMS quản trị đầy đủ, AI phân loại/tóm tắt, OCR ảnh/PDF, web push và gửi thông báo cá nhân hóa từng người. quản lý khoa/nguồn tối thiểu dành riêng admin được bổ sung theo D-22; cần thiết kế xác thực và phân quyền admin trước khi triển khai chức năng ghi. mở theo dõi nhiều khoa không còn là phần loại trừ tuyệt đối; thứ tự triển khai chi tiết cần cập nhật M05/M06. Telegram cơ bản không đồng nghĩa đã có subscriber/tài khoản hoặc Telegram riêng từng khoa.

## quản lý khoa và Page Facebook — D-22 (thay D-21)

**anh đã chốt:** chỉ admin thêm khoa và cấu hình nguồn; người dùng chỉ chọn khoa để theo dõi, không thêm/sửa khoa hoặc Page. luồng sinh viên tự thêm Page của D-21 đã được thay thế, không triển khai endpoint thêm nguồn công khai. admin ở đây là quản trị web tổng hợp, không đòi hỏi quyền quản trị Page Facebook hoặc mật khẩu Facebook của sinh viên.

**workflow triển khai em đề xuất:** admin thêm khoa → gắn Page công khai → chuẩn hóa/xác minh Page ID và lấy thử giới hạn → admin bật nguồn đã đọc được → hệ thống dùng lịch lấy theo nguồn. người dùng chọn khoa có sẵn → xem tin chung của trường + tin của khoa đã chọn, sort mới → cũ. không bảo đảm nguồn mới sẽ đọc được chỉ vì URL hợp lệ.

**phân bổ thực hiện theo yêu cầu sửa phần nền trước:** M02 đã có quan hệ khoa–nguồn nên giữ migration cũ; M03-T06 bổ sung catalog khoa và read filter/cursor theo khoa. M05-T05 làm danh mục nguồn động, M05-T06 admin auth/API ghi; M06-T02 chọn khoa trên bảng tin, M06-T05 màn hình admin tối thiểu. trạng thái thật theo [STATUS](../progress/STATUS.md), không hiểu phân bổ này là mọi chức năng đã chạy.

- một Page chỉ có một nguồn, một lịch lấy và một kho bài dùng chung; nhiều người theo dõi không nhân số lần cào theo số người.
- Page chưa đọc được phải hiện lỗi/trạng thái cần kiểm tra; thêm link không bảo đảm mọi Page đều hoạt động hoặc mọi bài đều được Facebook trả.
- danh mục khoa/nguồn do admin quản lý; không còn trạng thái Page do sinh viên tự thêm/chờ xác minh theo luồng cũ. việc gắn nguồn không tự chứng minh đây là Page chính thức của trường; admin vẫn cần kiểm tra xuất xứ.
- bảo vệ chức năng thêm/sửa/bật/tắt ở backend bằng xác thực và phân quyền admin; ẩn nút trên giao diện chưa đủ. giới hạn lượt thử/tổng job vẫn cần, kể cả nguồn do admin nhập.
- đề xuất người dùng chưa cần tài khoản: lưu lựa chọn khoa trên trình duyệt; đổi máy hoặc xóa dữ liệu trình duyệt thì cần chọn lại. theo dõi một/nhiều khoa, đồng bộ nhiều thiết bị và Telegram cá nhân chưa chốt, không tự thêm vào phạm vi.

**phân nhóm anh đã làm rõ — D-23:** nguồn chung cho mọi sinh viên gồm website Thông tin Đào tạo, website Phòng Đào tạo, website Công tác Sinh viên và Page chính Trường Đại học Sài Gòn. mỗi khoa có Page Facebook công khai riêng; anh xác nhận là Page, không phải Group. admin cấu hình khoa/Page, sinh viên chọn khoa. API M03-T06 dùng cờ nguồn chung và liên kết khoa đã lưu, không tự gắn nguồn thật.

M04 đã kiểm chứng Page trường, Page Tuổi trẻ CNTT, CTSV và website FIT. hai website Đào tạo/Thông tin Đào tạo chưa có adapter được nghiệm thu; không hiển thị như đang kết nối thành công. FIT không thuộc danh sách nguồn chung anh vừa xác định: giữ adapter/mẫu thử nghiệm, không tự đưa vào tin toàn trường; việc bật FIT làm nguồn bổ sung riêng cần quyết định của admin, không xóa dữ liệu thử cũ.

**UX em đề xuất, chưa phải quyết định triển khai đã chốt:** lần đầu mở web xem tin toàn trường, bộ chọn khoa rõ ở đầu trang nhưng không chặn đọc tin. sau chọn khoa thì mặc định trộn chung + khoa, có ba chế độ “Tất cả”, “Toàn trường”, “Khoa của bạn”. đề xuất nhớ một khoa trên trình duyệt để lần sau mở đúng bảng tin; không yêu cầu tài khoản sinh viên ở bản đầu. các tab là bộ lọc, không hiển thị lại tin chung thành một khối lặp ở đầu mọi trang. UI/cách nhớ lựa chọn chưa được code.

Page registry động, ghi cấu hình admin, UI và job phân phối vẫn thuộc milestone sau. API lọc tin theo khoa không đồng nghĩa đã có tài khoản hoặc lưu lượt theo dõi của người dùng. API hiện tại khi thiếu facultyId trả feed tổng mọi nguồn, không được dùng nhầm làm “Toàn trường”; chế độ common-only/faculty-only cần bổ sung hợp đồng và backend trước khi nối các tab.

## quy tắc nội dung và thời gian

| tình huống | yêu cầu |
| --- | --- |
| có ngày đăng nguồn | giữ ngày gốc; lưu thời gian chuẩn, hiển thị giờ Việt Nam; sửa bài/crawl lại không đẩy ngày lên hiện tại |
| không có ngày đăng | giữ `published_at` trống, lưu riêng ngày phát hiện; không giả làm ngày nguồn đăng. vị trí hiển thị cụ thể giải quyết tại `T-02` |
| Facebook không có tiêu đề | dùng dòng đầu caption làm nhãn trích dẫn; thiếu caption dùng nhãn trung tính và link gốc |
| bài ảnh/video | giữ link/metadata có được; không tự bịa chữ trong ảnh; ghi rõ caption chưa đọc được |
| cùng bài được crawl lại | không tạo tin trùng; nội dung thay đổi thì cập nhật và lưu phiên bản |
| nhiều nguồn đăng cùng sự kiện | giữ xuất xứ riêng; chưa tự gộp bằng AI |
| bài không còn trong lần lấy sau | không tự xóa hoặc kết luận nguồn đã gỡ |

DB lưu nội dung mà công cụ đọc được để xử lý/đối chiếu. giao diện v1 chỉ cần thông tin nhận biết và link nguồn; không tự công khai toàn bộ dữ liệu thô, danh sách cá nhân hoặc tệp đính kèm.

## trạng thái giao diện phải có

đang tải; có tin; chưa có tin; tải thất bại có thể thử lại; nguồn cập nhật chậm nhưng tin cũ còn xem được. dùng ngày đăng để xếp tin đã có ngày; thiếu ngày là trường hợp riêng cần đặc tả trước khi làm API/FE.

## điều kiện sản phẩm dùng thử được

tin không trùng, ngày không bị đổi theo lúc crawl, link gốc mở đúng, lịch sử còn truy cập được, một nguồn lỗi không làm trắng bảng tin. chưa được quảng bá “không bỏ sót” hoặc “99% đầy đủ” chỉ từ số test code đã qua.
