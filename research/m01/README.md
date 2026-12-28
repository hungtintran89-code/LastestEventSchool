# bằng chứng kỹ thuật và an toàn M01

phạm vi: scaffold React/Java và build tools. không clone/chạy thêm repo Facebook, không sửa collector Python đã rà, không thu dữ liệu nguồn hoặc gửi Telegram.

- `toolchain_metadata.json`, `compatible_npm_metadata.json`, `extra_metadata.json`: metadata lấy từ Maven Central/npm/Apache/Node chính thức; trường scripts chỉ là dữ liệu để rà.
- `tooling_review.json`: nguồn và checksum distribution Maven/Wrapper. Maven ZIP đối chiếu SHA-512 Apache; Wrapper ZIP đối chiếu checksum SHA-1 nhà phát hành qua TLS, chỉ dùng để kiểm tra tính nhất quán, không coi SHA-1 là bảo đảm xác thực mạnh. hai script chuẩn được rà thao tác tải/giải nén/xóa tạm; distribution ghim SHA-256 ở wrapper properties. không thực thi entry tùy ý trong archive.
- `npm_lock_review.json`: origin npm chính thức, integrity SHA-512, cờ install script. cài bằng `npm ci --ignore-scripts`; script optional `fsevents` không được chạy. phiên bản direct dependency ghim exact; dependency gián tiếp ở lockfile.
- Windows Defender đã quét tooling staging và frontend, không phát hiện mối đe dọa ở các lượt đã ghi. kết quả cache Maven/build cuối cùng xem [evidence M01](../../progress/evidence/M01-validation.json).
- `frontend-audit.log` là kết quả npm audit tại thời điểm chạy, không phải chứng nhận mã nguồn sạch hoặc cam kết lần sau không có advisory mới.
- build trong official image ghim digest, user không phải root, root filesystem read-only, bỏ capabilities, không mount secret/home/socket; kiểm tra offline sau bước chuẩn bị cache. integration dùng Docker network internal, không publish port host.

checksum, audit và antivirus đều có giới hạn. chưa rà thủ công từng dòng của toàn bộ dependency gián tiếp; chưa có chứng nhận toàn bộ Maven cache không có CVE. `dependency:go-offline` có thể tải plugin/dependency cũ do parent kế thừa dù ứng dụng không dùng; không đánh đồng cache này với runtime jar. Dependabot theo dõi cập nhật sau khi repo có trên GitHub; xử lý advisory theo artifact thực sự bị ảnh hưởng.

`downloads/`, cache và `*.log` được bỏ qua Git; giữ metadata, mã helper và bản tổng hợp trong `progress/evidence/` để review. không dùng lại file staging thay cho tải/checksum của wrapper. các helper nghiên cứu không phải adapter production.

## đưa mã lên GitHub

`review_publish.py` rà file Git sẽ theo dõi, mẫu credential đã biết, file sinh tự động và package thực thi; chỉ báo path/dòng/rule, không in giá trị nghi secret. kết quả ở `publication_review.json`. kiểm tra mẫu có giới hạn, không thay full secret scanner hoặc antivirus. token Apify, cache/dependency, mã cách ly và helper phiên riêng bị Git bỏ qua.

archive/runtime có manifest hash được đặt `-text` để Git giữ nguyên byte; đã đối chiếu 28 blob trong index trước push. nguồn còn lại dùng LF nhất quán để Windows/Linux không lệch Prettier hoặc STATUS. xem [bằng chứng GitHub](../../progress/evidence/M01-github-validation.json) cho SHA và link run/PR.
