# đầu vào Stitch

đầu vào có sẵn tại [HTML gốc](../../code.html) và [ảnh desktop](../../screen.png); giữ nguyên bản anh cung cấp. HTML được đọc như văn bản, ảnh đã được xem. đây là thiết kế mẫu, không phải tin SGU đã được xác minh.

HTML hiện có Tailwind CDN và cấu hình inline, bố cục hai cột thẻ tin với sidebar xanh. M06 chuyển thành component/stylesheet build, kiểm tra responsive và accessibility, bổ sung Telegram theo quyết định sau. không tự áp lại màu teal của prompt cũ hoặc chạy nguyên script/CDN như bản production.

cập nhật D-22: mẫu gốc chỉ thể hiện CNTT và tin minh họa; chưa có bộ chọn khoa hoặc khu vực admin. giữ nguyên đầu vào gốc; khi làm M06 bổ sung bộ chọn khoa do admin cấu hình, bảng tin chung + khoa, trạng thái nguồn và admin UI riêng sau API được bảo vệ M05. đề xuất phân trang “Xem thêm tin cũ” thay số trang nhảy tùy ý vì API dùng cursor. FE hiện tại vẫn chỉ là foundation/health, chưa phải bảng tin trong ảnh.
