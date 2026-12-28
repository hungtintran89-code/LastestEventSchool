> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# đồng bộ 5 bài/Page, 3 lần/ngày

## đánh giá

phù hợp thử nghiệm cá nhân nếu Page đăng thưa. chưa thể bảo đảm không bỏ sót: phải tính số bài mới giữa **hai lần chạy thành công**, kể cả lúc máy tắt hoặc Facebook lỗi. hơn 5 bài mới có thể vượt cửa sổ; lịch lấy không sửa được dữ liệu mà nguồn luôn trả thiếu.

**không nên chọn cả file theo đa số 2/3.** hai phản hồi có thể cùng cũ/thiếu; bài mới có thể xuất hiện giữa các lượt. “hai file giống nhau” chỉ chứng minh tính lặp lại, không chứng minh đầy đủ.

## workflow em đề xuất

1. lịch dự kiến 07:00, 13:00, 20:00; mỗi Page chọn 5 bài theo ngày đăng trong cửa sổ nhận được.
2. lưu snapshot A trong thư mục của lượt chạy. kiểm tra ID, ngày đăng, nội dung và trạng thái nguồn.
3. chỉ lấy B khi phản hồi lỗi/thiếu hoặc có điểm bất thường. C dùng khi A/B mâu thuẫn chưa giải thích được; gặp chặn truy cập/429 thì dừng, không cố gửi thêm.
4. đối chiếu **từng ID**. giữ hợp các bài quan sát được để xác minh; không vứt bài chỉ xuất hiện ở một lượt. bài chưa rõ đưa vào danh sách chờ, giữ bảng tin đã xác nhận.
5. so với **toàn bộ kho ID đã lưu**, không chỉ 5 mục đang hiện. bài mới thì thêm; bài cũ thay nội dung thì cập nhật/lưu phiên bản.
6. bảng tin chọn 5 bài mới nhất từ kho hợp lệ; bài cũ xuống dưới, lịch sử vẫn giữ. khi làm BE, tách trạng thái “đã thấy”, “đã duyệt”, “đã hiển thị”.

snapshot đề xuất: `runs/<timestamp>/<page>/a.json`, `b.json`, `c.json` nếu cần. so theo ID và nội dung, không so nguyên file vì thời gian crawl/metadata có thể luôn khác.

## phát hiện nguy cơ hụt

đã có kho mà cả 5 bài đều chưa từng thấy → chưa biết có bao nhiêu bài nằm ngoài cửa sổ. báo “cần đối chiếu”, không tuyên bố đã đồng bộ đủ. có thể chạy riêng `--reconcile` để đọc rộng; đây là phương án phục hồi chủ động, không tự bật trong lượt thường.

## đã thực hiện trong 0.2.2

- lượt thường chọn và chuyển vào kho tối đa **5 bài/Page**, tối đa 2 batch; nguồn hiện trả 3 bài/batch nên có thể nhận 6 ứng viên rồi chọn 5 theo thời gian.
- giữ nguyên lịch sử đã có; thêm cảnh báo khi 5 mục không trùng ID nào trong kho cũ.
- giữ `--reconcile` riêng với ngưỡng 24 ứng viên/8 batch để phục hồi khi cần.

**kiểm chứng:** 49 test offline qua; lượt chạy thật chọn/lưu 5 bài cho mỗi Page, không tạo trùng, kho cũ vẫn 48 bài. kiểm tra chéo JSON/Markdown/kho đạt. Defender không phát hiện mối đe dọa; mã chạy trong Docker hạn chế quyền. API vẫn có cảnh báo và hai bài ảnh trong bản xem còn thiếu caption.

**chưa triển khai:** lịch nền 3 lần/ngày, cơ chế A/B/C, giao diện duyệt và xuất bản lên web. đây là đề xuất để anh đánh giá; bộ hiện tại vẫn là công cụ lấy dữ liệu ra file.
