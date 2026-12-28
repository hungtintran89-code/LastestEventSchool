> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Trải nghiệm và workflow của sản phẩm (Bản sườn v1)

**Phạm vi:** 1 trang web công khai duy nhất cho sinh viên khoa CNTT SGU (**không Đăng nhập, không Admin UI, không AI**). Chỉ tập trung vào trải nghiệm cốt lõi: mở web xem danh sách thông báo mới nhất → cũ nhất và bấm 1 link mở bài viết gốc.

## 1. Giao diện duy nhất của bản sườn v1

Toàn bộ phần hiển thị cho người dùng ở v1 chỉ gồm **1 trang web duy nhất**, bố cục sạch và dễ đọc trên điện thoại lẫn máy tính (chưa làm giao diện cầu kỳ):

- **Phần đầu trang gọn:** tên trang, mô tả 1 câu (*“Tổng hợp thông báo mới nhất từ các kênh chính thức SGU — bấm vào tiêu đề để đọc bài gốc”*), ghi chú dự án độc lập và thời điểm cập nhật gần nhất.
- **Danh sách thông báo (mới nhất → cũ nhất):** mỗi mục tin hiển thị đúng 4 thông tin tối thiểu để nhận biết:
  1. **Tiêu đề thông báo**
  2. **Tên nguồn** (VD: `Website Khoa CNTT`, `Phòng CTSV`)
  3. **Thời gian** (ngày đăng nguồn nếu có, hoặc thời điểm hệ thống phát hiện)
  4. **1 đường dẫn mở thẳng bài viết/tệp gốc** (mở tab mới).
- **Cuối trang:** thanh **phân trang** (Trang trước / Trang sau) để lướt các thông báo cũ hơn.

## 2. Luồng sử dụng của Sinh viên

```mermaid
flowchart LR
    A["Sinh viên mở website\n(không cần đăng nhập)"] --> B["Xem danh sách thông báo\ntừ MỚI NHẤT → CŨ NHẤT"]
    B --> C["Nhận biết qua:\nTiêu đề · Tên nguồn · Thời gian"]
    C --> D["Bấm 1 link mở thẳng bài viết gốc\n(tab mới) để đọc chi tiết"]
    B --> E["Bấm sang trang tiếp theo\nđể xem tin cũ hơn"]
```

## 3. Luồng dữ liệu từ nguồn trường lên bảng tin (không AI)

### Bước 1 — Quét định kỳ các nguồn web công khai
- Hệ thống tự động chạy theo lịch định kỳ (VD: 15–30 phút/lần) cho từng nguồn đã bật (v1 ưu tiên **Website Khoa CNTT** và **Phòng CTSV**).
- Mỗi nguồn dùng bộ đọc tách biệt; nếu một nguồn bị chậm hoặc timeout thì ghi log lỗi và bỏ qua nguồn đó, các nguồn còn lại vẫn tiếp tục bình thường.

### Bước 2 — Lấy thông tin tối thiểu, chuẩn hóa và chống trùng
- Chỉ lấy 4 trường cần thiết: **tiêu đề, tên nguồn, mốc thời gian và đường dẫn gốc**.
- Làm sạch khoảng trắng/ký tự thừa ở tiêu đề; ghép đường dẫn tương đối thành URL đầy đủ (`https://...`); chuẩn hóa URL để kiểm tra khóa duy nhất.
- Nếu URL đã có trong cơ sở dữ liệu → bỏ qua để không tạo tin trùng.
- Nếu là tin mới → lưu vào cơ sở dữ liệu với mốc thời gian sắp xếp theo múi giờ Việt Nam (`+07:00`). *(Với nguồn không ghi ngày đăng chuẩn như danh sách PDF ở CTSV, dùng thời điểm hệ thống phát hiện và giữ đúng thứ tự trên trang nguồn.)*

### Bước 3 — Hiển thị ngay lên đầu bảng tin
- Khi sinh viên mở hoặc tải lại trang web, hệ thống trả về danh sách thông báo đang hiển thị theo đúng thứ tự **mới nhất đến cũ nhất** (có phân trang).
- Không có bước xử lý AI, không đọc sâu tệp PDF, không sao chép toàn văn nội dung.

## 4. Xử lý khi gặp lỗi ở bản sườn v1

| Tình huống | Người dùng thấy gì? | Chủ dự án xử lý ra sao? |
| --- | --- | --- |
| Một nguồn web tạm timeout / lỗi kết nối | Các tin đã lưu trước đó vẫn xem và mở link bình thường; mốc “cập nhật gần nhất” phản ánh đúng lần thành công cuối | Xem log lỗi quét nguồn, kiểm tra lại kết nối hoặc cấu trúc HTML của nguồn đó |
| Chưa có thông báo nào hoặc tải dữ liệu lỗi | Hiển thị thông báo trạng thái rỗng / lỗi tải kèm nút thử lại | Kiểm tra API và trạng thái cơ sở dữ liệu |
| Một mục tin bị trùng hoặc sai link gốc | Khi bấm vào link sẽ sang trang nguồn báo lỗi | Tạm ẩn hoặc sửa trực tiếp trong DB/cấu hình (sang v2 sẽ thao tác trên giao diện quản trị) |
| Nguồn web chưa tích hợp (như Facebook, Phòng Đào tạo) | Ghi chú rõ ở phần giới thiệu các nguồn hiện đang theo dõi để sinh viên không hiểu nhầm là bao phủ toàn trường | Bổ sung dần ở v2 khi có khu quản trị và xác minh ổn định nguồn |
