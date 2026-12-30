# đầu vào M08 — đã xác nhận một phần, tiếp tục từng bước

## đã biết

- ngân sách thuê dịch vụ 0đ; dùng GitHub Actions và Docker Compose, FE/BE/Ops tách phần.
- M08 gồm máy đích/domain, production Compose + Nginx/secrets, CD/health/rollback, giám sát và diễn tập backup/restore.
- theo STATUS đang có, M07-T05 còn in_progress, chưa đủ full regression/gửi thật. M08 có thể chuẩn bị độc lập theo spec; chưa tuyên bố bản M07 hiện tại đã nghiệm thu production.
- máy đích đã được anh chỉ định: SSH alias `server-notice`; Cloudflare để public; giữ DB hiện tại; admin qua internet; CD tự động; làm M07 cùng đợt. domain cụ thể và đường Cloudflare chưa xác nhận. không dùng thông tin free tier cũ làm giá hoặc giới hạn hiện tại.

## chỉ đạo mới nhất ngày 30/12/2026

**checkpoint cập nhật sau M07-T06:** anh đã đồng ý dùng Quick Tunnel/link tạm miễn phí và xác nhận SSH vào VM được. em mới hướng dẫn `sudo apt update`, chưa nhận kết quả; chưa hướng dẫn/cài `cloudflared`. sau khi xử lý lỗi Facebook, tiếp tục đúng bước này; không hỏi lại domain như đầu vào bắt buộc của bản chạy thử. hostname ổn định/production vẫn chưa giải quyết.

- **làm từng phần, Cloudflare trước → VM → Nginx rồi mới các phần sau**, chờ anh hoàn thành từng bước, không triển khai gộp hoặc chạy công việc độc lập hàng loạt.
- anh tự chạy lệnh cài đặt có sudo; không yêu cầu mật khẩu trong chat.
- SSH chỉ đọc đã xác nhận Debian 13.8 x86_64, 2 CPU, 3921 MiB RAM, khoảng 52 GiB ổ trống, swap 3168 MiB. Docker/Nginx/cloudflared chưa có; tài khoản SSH không có sudo không tương tác. chưa cài/sửa gì trên VM.
- email test M07 đã được anh chỉ định trong hội thoại; không lưu địa chỉ cá nhân vào progress. chưa có đích Telegram hoặc quyền truy cập cấu hình tích hợp được xác nhận. chưa gửi tin.
- backup: anh giao em đề xuất, chấp nhận lưu VM. đề xuất ban đầu mỗi 6 giờ, giữ 7 ngày, thêm bản trước deploy, mục tiêu phục hồi 2 giờ; chưa diễn tập hoặc nghiệm thu. bản cùng VM chưa đáp ứng backup ngoài máy; cần bàn nơi lưu thêm khi tới bước backup.
- **bước hiện tại:** hỏi anh đã có tên miền trên Cloudflare chưa và tên miền nào. chưa yêu cầu token, tạo Tunnel/DNS, cấu hình VM hoặc mở port.
- hai kiểm tra local khởi chạy trước chỉ đạo làm từng phần đã được dừng đúng container. Java mới qua 41 test crawler, backend chưa hoàn tất; frontend qua format/lint, Vitest/build chưa hoàn tất. không ghi full suite pass hoặc bản chốt đã build.

## thông tin còn mở — hỏi khi tới bước tương ứng

| mục | thông tin còn thiếu |
| --- | --- |
| máy đích | máy cá nhân/máy phụ/VPS/NAS/dịch vụ có sẵn; OS/version, CPU, RAM, dung lượng ổ đĩa trống |
| thời gian hoạt động | bật 24/7 hay chỉ demo khi mở máy; mất mạng/ngủ/tắt máy có chấp nhận không |
| domain | đã có domain nào, tài khoản Cloudflare/DNS hoặc hosting nào sẵn có; chưa có thì ghi chưa có |
| đường truy cập | mạng nhà/trường hay server cloud; có SSH từ ngoài vào không/chưa rõ; không yêu cầu gửi IP riêng/secret để hỏi cấu hình |
| dữ liệu | chuyển nguyên nguồn/khoa/bài/nhãn/cấu hình hiện có hay khởi tạo trống; dữ liệu nào bắt buộc giữ |
| admin | cần truy cập admin từ internet hay chỉ máy/VPN riêng |
| backup/phục hồi | nơi lưu ngoài máy đang có; mức mất dữ liệu và thời gian ngừng chấp nhận được; backup cấu hình/khóa giải mã secret cần giữ riêng, không dán giá trị vào chat |
| cảnh báo Ops | Telegram/email riêng nào sẵn có để nhận lỗi; chưa có đích thì ghi chưa có, không suy từ nút Telegram sinh viên |

không gửi password, private key, bot/API token hoặc khóa mã hóa trong câu trả lời. sau khi có hạ tầng mới xác định cách cấp quyền/secret an toàn và kiểm chứng giới hạn nhà cung cấp.

## bổ sung theo yêu cầu học Ops và quản lý Nginx

anh yêu cầu 0đ và muốn tự quản Nginx để quan sát request người dùng. đề xuất, **chưa phải phương án đã chốt**:

1. ưu tiên máy Linux sẵn có/VM Linux trên máy hiện tại, chạy Nginx + FE build + Java/PostgreSQL/Redis bằng Compose. Cloudflare Tunnel đưa request vào Nginx; không dùng Vite dev server làm production. 0đ tiền thuê dịch vụ, không bao gồm điện/mạng/phần cứng/domain; máy dừng thì ứng dụng/worker dừng.
2. nếu muốn VM ở cloud: xem Oracle Always Free có tạo được máy và đáp ứng xác minh hay không. tài liệu hiện hành nêu A1 tương đương **2 OCPU/12GB RAM**, giới hạn còn tùy tài khoản/vùng và khả năng cấp máy; không coi hạn mức cũ 4 OCPU/24GB là mặc định. có thể thiếu capacity và thu hồi máy idle; phải kiểm tra ARM image trước chọn A1. không nâng Pay As You Go hoặc cấp tài nguyên tính phí khi chưa được anh cho phép. [tài nguyên](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm), [đăng ký/xác minh](https://docs.oracle.com/en-us/iaas/Content/GSG/Tasks/signingup_topic-Sign_Up_for_Free_Oracle_Cloud_Promotion.htm).
3. Vercel Hobby/Cloudflare Pages có thể host FE, nhưng request FE được phục vụ tại đó không đi qua Nginx origin của dự án. để học luồng Nginx đầy đủ hơn, đề xuất Nginx phục vụ cả FE và `/api` cùng origin. không khẳng định mọi runtime Vercel đều không hỗ trợ container; [Vercel có container runtime beta](https://vercel.com/docs/functions/runtimes/container), nhưng đây không phải máy Linux tự quản. [Hobby](https://vercel.com/docs/plans/hobby).
4. phân biệt Cloudflare Tunnel với Cloudflare Containers: Containers nằm trong Workers Paid nên không chọn cho yêu cầu 0đ. Quick Tunnel không cần domain để thử, URL thay khi tạo phiên mới, chỉ phù hợp test; hostname ổn định phải chốt domain/routing. [Tunnel](https://developers.cloudflare.com/tunnel/concepts/), [Quick Tunnel](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/), [Containers pricing](https://developers.cloudflare.com/containers/platform/pricing/).

quan sát: access/error log và thời gian upstream tại Nginx; request ID liên kết Spring log; dashboard log có thể bổ sung sau. Nginx chỉ thấy request thật sự tới origin (CDN có thể trả cache); click trong SPA hoặc mở link Facebook không tự thành request vào Nginx. nếu cần phân tích hành vi phải thiết kế event FE riêng. log không ghi cookie/token/mật khẩu hoặc query xác minh/hủy đăng ký. [logging](https://docs.nginx.com/nginx/admin-guide/monitoring/logging/).

cần anh cho biết trước: có máy phụ/bật thường xuyên không và cấu hình RAM; đã có domain chưa; nếu chọn cloud thì có chấp nhận bước xác minh thẻ của Oracle không (không gửi thông tin thẻ).

## checkpoint phiên

### 30/12/2026 — tiếp tục M08 theo yêu cầu mới

đã rà tổng quan tài liệu, cấu trúc mã và cấu hình hiện có; checkpoint chuyển sang M08-T01, chờ đầu vào B-01. M07 giữ nguyên trạng thái, không tự coi đã nghiệm thu. chi tiết tại [M08-T01](tasks/M08-T01.md).

anh có thể trả lời ngắn theo mẫu sau; mục chưa có ghi **chưa có/chưa rõ**:

1. **máy và uptime:** có máy nào dành chạy web; OS, CPU, RAM, ổ trống; bật 24/7 hay chỉ demo? nếu dùng máy hiện tại, cần xác nhận đó là máy đích trước khi lấy cấu hình làm căn cứ triển khai.
2. **URL và mạng:** đã có domain/DNS/Cloudflare hoặc hosting/server nào chưa; mạng nhà/trường/cloud; có SSH từ ngoài vào hay chưa rõ?
3. **dữ liệu và admin:** chuyển DB hiện tại hay khởi tạo trống; dữ liệu nào bắt buộc giữ; admin từ internet hay chỉ máy/mạng riêng?
4. **phát hành:** sau CI xanh, tự bấm phát hành hay tự triển khai khi merge `main`? em đề xuất bắt đầu bằng phát hành chủ động để kiểm soát bản đầu, rồi tự động hóa sau.
5. **backup/phục hồi:** có chỗ lưu ngoài máy nào; chấp nhận mất tối đa bao nhiêu giờ dữ liệu và ngừng dịch vụ bao lâu khi sự cố?
6. **cảnh báo và thông báo:** Ops nhận lỗi qua Telegram hay email; có đích nhận riêng chưa? bản M08 đầu để thông báo sinh viên tắt hay muốn nghiệm thu M07 và bật cùng lúc?

không dán secret. chuyển DB có cấu hình tích hợp mã hóa cần lưu riêng khóa `APP_CURSOR_HMAC_SECRET` gốc để giải mã sau restore. các lựa chọn hạ tầng từ phiên trước vẫn chỉ là đề xuất; chưa chọn provider hoặc kiểm chứng lại free tier trong phiên này.

### lịch sử phiên trước

hệ thống báo hết credit khi duyệt lệnh `pg_restore --list` để kiểm tra backup; lệnh đó không được thực thi. tín hiệu này không kết luận lệnh nguy hiểm. đã thu kết quả scan đang chạy trước đó: exact artifact M06 staging qua Defender, nhưng workspace hiện đã có phần M07 tiến triển thêm; **không thay JAR hiện tại bằng artifact M06 cũ**. không đổi state M07, không triển khai M08 hoặc gửi thông báo thật. chờ đầu vào và khả năng thực thi được khôi phục.

## checkpoint hiện hành — 30/12/2026, sau vận hành VM

Docker/Nginx/Quick Tunnel đã chạy trên `server-notice`; đã nạp 148 bài, 5 nguồn, 4 khoa. anh cung cấp URL Quick Tunnel hiện tại và xác nhận mở bằng 4G; log API 200 khớp cửa sổ 12:40. sudo không tương tác vẫn chưa có, nhưng user tin dùng Docker và crontab cá nhân được. không còn chờ cài Docker hoặc apt update như phần checkpoint lịch sử.

đã có cron backup/restore/heartbeat, restore và Redis incident đạt; chọn metrics nhẹ, chưa chuyển Named Tunnel/domain hoặc CD. Windows host AC sleep đã tắt; không có cam kết chống tắt máy/reboot/mất điện. backup được anh duyệt copy một lần ra host, vẫn chung phần cứng. task tiếp tục M08-T04 (ngắt job giữa batch/spool); M08-T03 còn CD/rollback và cảnh báo ngoài máy. [bằng chứng](evidence/M08-vm-operations.json), [runbook](../ops/prod/README.md).
