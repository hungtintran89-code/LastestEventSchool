# 02 — workflow chung của dự án

**trạng thái:** luồng mục tiêu đã thống nhất; mức thực hiện hiện tại nằm cuối file. áp dụng cho một khoa trước; chưa chọn framework hay nhà cung cấp hạ tầng.

## toàn hệ thống

```mermaid
flowchart LR
    S["nguồn SGU công khai"] --> C["bộ lấy tin theo lịch"]
    C --> V["kiểm tra và chuẩn hóa"]
    V --> K["đối chiếu ID / URL trong kho"]
    K --> D[("lưu mới / cập nhật phiên bản")]
    D --> A["API danh sách có phân trang"]
    A --> W["web: ngày đăng mới → cũ"]
    W --> O["mở bài gốc"]
```

nguồn lỗi chỉ ảnh hưởng nguồn đó. không xóa dữ liệu cũ hoặc đẩy bài cũ lên đầu vì crawl lại. DB là nơi lưu lịch sử; nhóm 5 bài và file xem trước chỉ giúp kiểm tra.

## workflow Facebook đã chốt

**nhịp mục tiêu: mỗi giờ một lượt cho mỗi Page đang bật.** không cần A/B/C bỏ phiếu trong mọi lượt. lịch chưa được cài.

1. **bắt đầu:** kiểm tra chưa có lượt cùng nguồn đang chạy; tạo mã lượt và đọc tập ID đã lưu **trước lượt này**, gọi là `K0`.
2. **lấy đầu Page:** gom một nhóm 5 bài để kiểm tra. số bài mỗi phản hồi HTTP có thể do Facebook quyết định; nếu nhận 6 thì giữ cả 6, không vứt bài dư.
3. **kiểm tra dữ liệu:** ID, nguồn, link, ngày đăng và tình trạng caption. lỗi thật không được biến thành kết quả “không có bài mới”. bản ghi bất thường được đánh dấu, không ghi đè dữ liệu tốt bằng rỗng.
4. **đối chiếu toàn kho:** so ID bài với `K0`, không chỉ với 5 bài đang hiện. ID mới thì thêm; ID cũ nhưng đổi nội dung thì cập nhật/lưu phiên bản; giống hoàn toàn thì không tạo trùng. bản dư ngoài nhóm 5 cũng phải được xử lý.
5. **quyết định đọc tiếp:** nếu cả 5 bài của nhóm đều chưa có trong `K0`, đọc nhóm phía sau. tiếp tục đến khi gặp vùng bài đã biết, nguồn xác nhận hết, gặp lỗi hoặc chạm ngân sách. trường hợp có dấu hiệu trả sai thứ tự/bài ghim bất thường phải ghi nhận và cân nhắc đối chiếu rộng, không xem một bài cũ là bằng chứng tuyệt đối đã đủ.
6. **không tự nhận đã hoàn tất:** nếu hết ngân sách mà vẫn chưa gặp vùng cũ, lưu phần đã có và đánh dấu cần đọc bù. không tiến mốc “đã kiểm tra xong” qua khoảng chưa kiểm tra. cách tiếp tục và ngân sách triển khai cụ thể thuộc `T-03`.
7. **kết thúc:** ghi số nhận được, số mới, số sửa, lỗi/cảnh báo và thời điểm thành công gần nhất. lấy 5 ID đầu đã xếp đúng ngày làm snapshot tham khảo lần sau; không thay kho bằng snapshot.
8. **hiển thị:** API đọc từ kho, trộn các nguồn và xếp ngày đăng giảm dần. người dùng xem lịch sử bằng phân trang, không bị giới hạn tổng cộng 5 bài.

**lưu ý quan trọng:** ID mới được thêm trong lượt không được biến thành “ID cũ” khi quyết định đọc tiếp cùng lượt. dùng `K0` cố định để tránh dừng sớm. chống trùng trong chính lượt là một tập ID riêng.

## ví dụ

```text
kho đã có:       5, 4, 3, 2, 1
nhóm mới đầu:   12,11,10, 9, 8   → lưu và đọc tiếp
nhóm phía sau:   7, 6, 5, 4, 3   → lưu 7,6; đã gặp vùng bài cũ
kho sau lượt:   12,11,10, 9, 8,7,6,5,4,3,2,1
```

con số trên là ID minh họa; thứ tự thực tế luôn theo **ngày đăng**, không suy ra ngày từ độ lớn ID. gặp lại vùng cũ là điều kiện dừng thực dụng, chưa chứng minh Facebook trả mọi bài.

## xử lý các tình huống

| tình huống | hành động |
| --- | --- |
| nhóm có bài đã lưu, còn vài ID mới | lưu mới/cập nhật, giữ lịch sử; không insert lại toàn bộ nhóm |
| cả 5 bài đều mới | đọc tiếp; chưa biết chỉ có 5 hay nhiều bài mới hơn |
| thiếu 5 bài hoặc thiếu trường cần thiết | kiểm tra nguồn có thực sự hết hay lỗi trả thiếu; giữ dữ liệu tốt, ghi trạng thái chưa xác minh nếu không phân biệt được |
| timeout/lỗi tạm thời | retry có giới hạn theo chính sách, giữ dữ liệu cũ, lượt sau đọc bù |
| đăng nhập/checkpoint/401/403/429 | dừng nguồn, không xoay proxy/tài khoản để cố lấy |
| cảnh báo API kèm dữ liệu | lưu phần hợp lệ và giữ cảnh báo; không coi là bảo đảm đầy đủ |
| caption rỗng trong lượt sau | giữ bản trước kèm dấu cần kiểm tra; không kết luận bài gốc đã bỏ chữ |

## workflow website

đọc nguồn đã cấu hình → ưu tiên RSS/API công khai đã xác minh, nếu không dùng HTML → trích tiêu đề, link và ngày nếu có → chuẩn hóa URL → đối chiếu kho → lưu mới/cập nhật → bảng tin chung. tệp PDF giữ link trước; tải/OCR là phần khác, chưa thuộc v1.

## tích hợp Telegram mới được yêu cầu

đề xuất sau khi lưu bài mới: ghi thêm yêu cầu gửi vào outbox cùng transaction PostgreSQL → dispatcher gửi Telegram → ghi kết quả và retry có kiểm soát. không gửi toàn bộ lịch sử khi import/lần chạy đầu. nút FE đề xuất mở kênh nhận tin; không cho khách gọi lệnh gửi hàng loạt và không lộ bot token. chi tiết/phần còn mở xem [mô hình](07_ARCHITECTURE.md).

## thực hiện hiện tại so với mục tiêu

collector **0.2.2** đã có kho JSON, ID, lịch sử nội dung, sắp xếp, báo cáo và chế độ đọc rộng thủ công. nhưng lượt thường vẫn chọn/lưu tối đa 5 bài/Page và chưa tự đọc bù như luồng trên; chưa có lịch mỗi giờ, DB/API/web hoàn chỉnh. phải làm `I-01` và các bước tiếp theo trong [checklist](05_IMPLEMENTATION_CHECKLIST.md).

chưa đo tỷ lệ bỏ sót nhiều ngày. trường đăng thưa làm giảm rủi ro trôi khỏi cửa sổ 5 bài, không loại bỏ lỗi nguồn hoặc bài không được Facebook trả về.
