# 05 — đã sửa gì, kiểm chứng đến đâu?

**nhật ký thử nghiệm, không phải đặc tả mới nhất.** yêu cầu “5 bài là nhóm kiểm tra, giữ toàn bộ bài thu được, chạy mỗi giờ” đã được làm rõ sau các lượt dưới đây; mã 0.2.2 chưa đáp ứng đủ. xem [workflow](../docs/02_WORKFLOW.md) và [việc cần sửa](../docs/05_IMPLEMENTATION_CHECKLIST.md).

**bổ sung 0.2.2:** lượt thường đã chuyển sang 5 bài/Page; bộ kiểm thử hiện có 49 test qua. phần dưới ghi kết quả đợt 0.2.1 với cửa sổ rộng. xem [đề xuất mới](06_FIVE_POST_SYNC_PROPOSAL.md) và [báo cáo lượt hiện tại](../experiments/facebook_fetch_report.json).

cập nhật **28/12/2026**, bộ lấy Facebook **0.2.1**. đây là kết quả thử nghiệm thực tế; FE/BE của website chưa được xây trong đợt này.

## đã sửa

1. **đúng thứ tự:** trộn hai Page rồi xếp theo ngày đăng giảm dần; bản Markdown hiện giờ Việt Nam. trước đây nhóm theo Page nên nhìn như bài cũ đứng trước bài mới.
2. **đọc nội dung:** sửa JSON chứa ngoặc/xuống dòng, ghép khung Relay trả chậm, giữ caption dài, lời dẫn/bài chia sẻ, link bài ảnh/video. thử thêm permalink công khai khi thiếu chữ.
3. **phân trang:** xử lý đúng cursor nằm ở khung riêng; đọc rộng tối đa 24 ứng viên/Page thay vì chỉ giữ 5 bài xem trước. có giới hạn, phát hiện cursor lặp và giữ phần đã lấy khi lỗi giữa chừng.
4. **lưu dùng lâu dài:** kho JSON chống trùng theo Page + ID; giữ lịch sử sửa caption, giữ dữ liệu cũ khi nguồn lỗi/trả rỗng; ghi atomic và chặn chạy chồng.
5. **truy nguyên:** báo cáo từng lượt, metadata, tình trạng caption và nguồn lỗi; kiểm tra hash, Defender và image trước khi chạy. đối chiếu từng ví dụ khi `mock` có nhiều bài, không ghép nhầm hai caption.

## kết quả đã đo

| kiểm tra | kết quả |
| --- | --- |
| kiểm thử offline trong Docker không mạng | **46/46 qua** |
| lượt lấy rộng | **24 bài/Page, 48 bài được lưu** |
| bản xem | **5 bài/Page**, trộn thành danh sách chung mới → cũ |
| lượt lặp đã kiểm tra | 12 bài/Page được đọc lại; **0 bản ghi trùng mới** |
| caption trong bản xem | trường **3/5**, khoa **5/5** có chữ trong phản hồi |
| đối chiếu `mock` hiện có | **2/2 mẫu khớp phần văn bản**; mẫu nghỉ Tết giữ thêm hashtag, mẫu bóng đá bỏ riêng nhãn giao diện “Ẩn bớt” khi so sánh |
| Defender quét mã trước thực thi | không phát hiện mối đe dọa; không phải bảo đảm an toàn tuyệt đối |

## còn thiếu, không được hiểu thành đã đạt 99%

- hai bài ảnh của Page trường vẫn thiếu caption sau thử permalink; chưa OCR chữ trong ảnh.
- Facebook còn trả `missing_required_variable_value`. đây là **cảnh báo API**, không phải Defender báo virus; chưa có bản sửa nguyên nhân được xác minh.
- chưa có danh sách đầy đủ độc lập từ giao diện Page, chưa theo dõi nhiều ngày, chưa quan sát bài mới xuất hiện trong lúc thử. vì vậy chưa đo được tỷ lệ không bỏ sót, độ trễ bài mới hoặc độ chính xác mọi caption.
- lần sửa parser từng làm mất cursor; đã tìm bằng chạy thật, sửa và thêm test theo cấu trúc phản hồi đó. báo cáo lượt chưa đạt được giữ trong `experiments/runs/`.

**đánh giá của em:** đủ làm bản thử nghiệm cá nhân có kiểm tra, chưa đủ cơ sở cam kết nguồn Facebook đầy đủ 99% cho người dùng thật. bước kiểm chứng tiếp theo là đối chiếu mọi bài mới trên hai Page trong ít nhất 7–14 ngày, đo bài bỏ sót/độ trễ/sai nội dung; tăng cửa sổ khi cần và giữ nguồn website bổ sung.

**xem bằng chứng:** [dữ liệu để đọc](../experiments/facebook_latest_posts.md), [báo cáo lượt mới nhất](../experiments/facebook_fetch_report.json), [kết quả test offline](../experiments/facebook_offline_test_report.json), [kiểm tra chéo đầu ra](../experiments/facebook_validation_report.json).
