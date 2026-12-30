# M08 — vận hành VM LatestEventSchool

đích hiện tại: SSH `server-notice`, VirtualBox `Server-LatestEventSchool`, Debian 13, dữ liệu tại `/opt/latesteventschool`. Nginx phục vụ FE và proxy API trên loopback; Cloudflare Quick Tunnel đưa HTTPS ra ngoài. không mở PostgreSQL/Redis ra host hoặc internet.

## những phần đã chạy thật ngày 30/12/2026

- nạp DB local vào VM rỗng: 148 bài, 5 nguồn, 4 khoa, 7 migration; đủ 4 bài phục hồi M07-T06.
- có backup trước nhập; lượt đầu lỗi truyền stdin SQL đã tự rollback, bản sửa chạy lại thành công.
- backup sau nhập có SHA-256/TOC; restore sang DB `sgu_restore_<random>` được đủ số lượng và tự dọn DB thử.
- Redis dừng nhưng API vẫn 200 và 3 bài; Redis bật lại khỏe. ba probe lỗi giả lập tạo ALERT, probe đúng tạo RECOVERED.
- anh xác nhận mở bằng 4G; access log thật ghi chuỗi API 200 cùng thời điểm 12:40. path SPA được Nginx chuyển thành `/index.html`, không dùng marker SPA để khẳng định định danh request.
- HTTPS public: `/` và API feed 200, `/actuator/health` và `/actuator/metrics` 404, `/api/admin/sources` 401.

bằng chứng có cấu trúc: [M08 VM operations](../../progress/evidence/M08-vm-operations.json). trạng thái còn mở theo [STATUS](../../progress/STATUS.md), không coi mọi task M08 đã hoàn thành.

## cron đã cài cho user tin

```cron
* * * * * /usr/bin/python3 /opt/latesteventschool/maintenance.py --root /opt/latesteventschool heartbeat >/dev/null 2>&1
0 2 * * * /usr/bin/python3 /opt/latesteventschool/maintenance.py --root /opt/latesteventschool backup >/dev/null 2>&1
30 3 * * 0 /usr/bin/python3 /opt/latesteventschool/maintenance.py --root /opt/latesteventschool restore-check >/dev/null 2>&1
```

giờ theo timezone VM, hiện UTC+7. cron cá nhân có 5 trường giờ, không thêm cột user. installer quản lý một block riêng và giữ các job khác; xem [Debian crontab](https://manpages.debian.org/bookworm/cron/crontab.5.en.html).

```powershell
ssh server-notice crontab -l
ssh server-notice python3 /opt/latesteventschool/maintenance.py status
```

cài lại block sau khi copy script không cần sudo:

```bash
python3 /opt/latesteventschool/maintenance.py install-cron
```

không dùng `crontab -r`. bản trước lần cài đầu được giữ ở `monitoring/crontab-before-install.txt`.

## heartbeat, metrics và cảnh báo nhẹ

heartbeat ping một gói tới gateway mặc định, kiểm tra JSON health của backend, RAM, disk, tuổi backup và lỗi backup/restore gần nhất. ba lần liên tiếp có check lỗi thì ghi ALERT; hết lỗi ghi RECOVERED. không tự restart ứng dụng, không gửi Telegram/email thật.

- `monitoring/health.json`: mẫu gần nhất và số lần lỗi liên tiếp.
- `monitoring/metrics.prom`: Prometheus text format; chỉ là file, chưa có HTTP exporter hoặc Prometheus scrape được cài.
- `monitoring/maintenance.log`: log xoay tối đa 2 MB/file, 3 bản cũ; cảnh báo cũng gửi syslog cục bộ.
- `monitoring/backup.json`, `restore.json`: bằng chứng lần thành công gần nhất. `*-error.json` báo lần gần nhất lỗi, được xóa sau lần chạy thành công.

```powershell
ssh server-notice cat /opt/latesteventschool/monitoring/health.json
ssh server-notice cat /opt/latesteventschool/monitoring/metrics.prom
ssh server-notice tail -n 30 /opt/latesteventschool/monitoring/maintenance.log
```

ngưỡng: RAM/disk <90%, backup không quá 26 giờ. ping ICMP có thể bị chặn dù HTTP vẫn khỏe; kết quả từng check được tách riêng. cron trong VM không thể gửi cảnh báo khi chính VM/host đã tắt; cần máy giám sát bên ngoài cho trường hợp đó.

## giữ VM không tự dừng vì host idle

cron ping không ngăn Windows sleep và không bật lại VM đã tắt. trên host Windows hiện tại đã đặt **AC sleep=0, AC hibernate=0**, giữ nguyên chính sách pin và màn hình. trước đổi, sleep khi cắm điện là 60 phút. cấu hình cũ lưu trong `.cache/m08/standby-before.txt` và `hibernate-before.txt` (gitignored).

kiểm tra / hoàn tác trên host:

```powershell
powercfg /query SCHEME_CURRENT SUB_SLEEP STANDBYIDLE
powercfg /query SCHEME_CURRENT SUB_SLEEP HIBERNATEIDLE
# hoàn tác sleep AC về mức cũ 60 phút nếu không còn dùng máy làm host VM:
powercfg /change standby-timeout-ac 60
```

theo [Microsoft powercfg](https://learn.microsoft.com/en-us/windows-hardware/design/device-experiences/powercfg-command-line-options), các thiết lập AC/DC được quản lý riêng. VM vẫn có thể dừng do rút điện, host dùng pin rồi sleep, đóng nắp, reboot, thao tác tắt máy hoặc lỗi VirtualBox. chưa đặt tự khởi động VM khi Windows boot; chưa có phép đo uptime qua đêm.

## backup và restore

```powershell
ssh server-notice python3 /opt/latesteventschool/maintenance.py backup
ssh server-notice python3 /opt/latesteventschool/maintenance.py restore-check
```

backup dùng custom-format `pg_dump`, lock chống chạy chồng, file tạm + fsync/rename, kiểm tra TOC và checksum. giữ 7 ngày đối với các bản hoàn chỉnh do tool quản lý. không xóa file khác hoặc symlink. `backup.sh` là lệnh tương thích gọi lại tool này.

restore-check xác minh checksum, tạo tên DB ngẫu nhiên riêng, chạy `pg_restore --exit-on-error`, kiểm tra dữ liệu/schema rồi xóa **DB thử** trong finally. không restore đè DB đang phục vụ. tham khảo [pg_dump 17](https://www.postgresql.org/docs/17/app-pgdump.html) và [pg_restore 17](https://www.postgresql.org/docs/17/app-pgrestore.html).

script diễn tập Redis/alert có mặc định chỉ in kế hoạch. thêm `--apply` để chạy lại bài dừng Redis ngắn và khôi phục trong finally:

```powershell
ssh server-notice python3 /opt/latesteventschool/incident_drill.py
ssh server-notice python3 /opt/latesteventschool/incident_drill.py --apply
```

bản dump đã kiểm thử được anh cho phép chép một lần về `ops/backups/vm-sgunotice-20261230T054019Z-a921eca9.dump`; hash ở evidence. thư mục này gitignored, có thể chứa dữ liệu cá nhân/cấu hình nhạy cảm. bản trên host chống mất VM nhưng vẫn chung máy vật lý; chưa phải backup ngoài địa điểm, chưa có job tự động copy ngoài VM.

## nạp DB lần đầu sang VM khác

`bootstrap_database.py` chỉ nhận dump ngay trong `<root>/imports`, đúng SHA-256, đích không có bài/nguồn/khoa/subscription/feedback. mặc định dry-run; cần `--apply` để thay DB. tự backup đích, dừng backend, restore transaction, kiểm tra số bài và start lại. nếu nhập hoặc cập nhật cấu hình lỗi thì restore bản trước trước khi start lại.

```bash
python3 /opt/latesteventschool/bootstrap_database.py \
  --dump /opt/latesteventschool/imports/source.dump \
  --sha256 SHA256_CUA_DUMP \
  --public-url https://HOSTNAME_CUA_BAN \
  --expected-posts SO_BAI
```

thay các giá trị bằng thông tin dump thật; thêm `--apply` sau khi dry-run đạt. **không chạy lại bootstrap trên VM hiện tại đã có dữ liệu**. script sẽ chặn. schema migration cũ giữ nguyên.

sau bootstrap, tự động dispatch thông báo trên VM được tạm dừng bằng setting `telegram.dispatcher_enabled=false` để tránh phát hàng đợi từ local; không xóa secret, subscription hoặc outbox. trong hệ thống này worker subscription dùng cờ dispatcher chung cho Telegram/email. chỉ bật lại chủ động trong `/admin` sau khi rà queue và đầu nhận. URL email công khai đã cập nhật theo Quick Tunnel anh cung cấp.

## xem log Nginx thật

```powershell
ssh -t server-notice tail -n 20 -F /var/log/nginx/sgu-notice.access.log
```

mở web bằng 4G rồi so thời điểm API/status/request ID. log hiện dùng `$uri` không query để tránh lộ verify/unsubscribe token, vì vậy SPA fallback hiện `/index.html`. peer IP hiện `127.0.0.1` do Tunnel; chưa ghi địa chỉ thiết bị 4G và chưa cấu hình trusted real-IP. không đọc peer loopback thành IP khách.

## kiểm chứng và phạm vi còn mở

```powershell
python -B -m unittest discover -s tests/ops -p 'test_*.py' -v
python -B tests/ci/check_project.py
python -B research/documentation/validate_docs.py
```

14 test ops, 201 JUnit và 3 test recovery M07 đã chạy đạt trong phiên này. chưa chạy lại FE/E2E vì không sửa FE/DTO. chưa có Named Tunnel/domain cố định, CD tự động/rollback image hoặc cảnh báo qua kênh bên ngoài. chọn metrics nhẹ trong đợt này; không đăng ký dịch vụ trả phí. interruption giữa batch/spool khi job đang chạy vẫn cần bài diễn tập riêng; restart backend sau bootstrap không thay thế phép kiểm đó.

[Cloudflare Quick Tunnels](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/) tạo hostname tạm; dừng tiến trình thì URL ngừng hoạt động, tạo tunnel mới sẽ đổi hostname. cron/host không sleep không tự biến Quick Tunnel thành địa chỉ production cố định.


## GHCR Pull-based CD & rollback (M08-T03)

luồng phát hành tự động không cần mở cổng SSH ra GitHub và không lưu SSH private key trên GitHub Secrets:

1. khi `Application checks` xanh trên `main`, workflow `.github/workflows/release-cd.yml` build image **Java 21 JRE** bất biến từ `ops/prod/Dockerfile` (base `eclipse-temurin@sha256:c862c5...` ghim trong `ops/toolchains.json`, gồm `/app/backend.jar` + `/app/frontend-dist`, tuyệt đối không chứa secret) và đẩy lên `ghcr.io/hungtintran89-code/lastesteventschool:<vYYYYMMDD-HHMM-shortsha>` cùng `:latest`.
2. trên server, `/opt/latesteventschool/deploy.sh` (chạy tay hoặc qua `systemd` timer `sgu-notice-cd.timer` mỗi 5 phút):
   - khóa `flock`, kéo image từ `ghcr.io` (không cần PAT nếu package GHCR đặt `Public`; chỉ tạo `/opt/latesteventschool/secrets/ghcr.env` quyền `600` nếu chuyển sang `Private`).
   - so sánh `Image ID` với bản đang chạy trong `/opt/latesteventschool/.env` (trùng thì thoát sạch, 0 downtime).
   - trích `/app/frontend-dist` ra `/opt/latesteventschool/frontend` bằng `docker create` + `docker cp` (không chạy lệnh lạ, `chmod 755/644`) cho Nginx trên host phục vụ.
   - gọi `backup.sh` (`maintenance.py`), lưu snapshot bản cũ vào `/opt/latesteventschool/previous/`, ghim digest `@sha256:...` mới vào `.env`, chạy `docker compose up -d --force-recreate backend`, kiểm `/actuator/health` (`UP`) + Nginx (`/` 200, `/api/v1/sources` 200, `/actuator/health` 404).
   - lỗi smoke gate thì tự động rollback về đúng digest image cũ và gửi cảnh báo Telegram Ops (nếu cấu hình `/opt/latesteventschool/secrets/ops-alert.env`).
3. rollback chủ động 1 lệnh: `/opt/latesteventschool/rollback.sh` (lưu ý: không tự hoàn tác migration DB).

bật timer tự pull mỗi 5 phút trên VM (`sudo` chạy 1 lần):

```bash
sudo cp /opt/latesteventschool/systemd/sgu-notice-cd.service /etc/systemd/system/
sudo cp /opt/latesteventschool/systemd/sgu-notice-cd.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now sgu-notice-cd.timer
systemctl list-timers sgu-notice-cd.timer
```

## điều khiển bật/tắt 1 lệnh trên VM (`ctl.sh` / `sgu`)

`ops/prod/ctl.sh` gộp thao tác bật stack (`docker compose up -d` + Nginx + CD timer), kiểm tra health cục bộ, mở Cloudflare Quick Tunnel (IPv4 + HTTP/2) chạy ngầm, chờ DNS và in ra link công khai để chia sẻ; khi tắt chỉ dừng sạch mà tuyệt đối không dùng `down -v` (giữ nguyên dữ liệu PostgreSQL).

cài đặt 1 lần trên VM:

```bash
chmod +x /opt/latesteventschool/ctl.sh
sudo ln -sf /opt/latesteventschool/ctl.sh /usr/local/bin/sgu
```

sử dụng hằng ngày:

```bash
sgu start          # bật toàn bộ + mở tunnel + in link gửi người khác
sgu status         # xem trạng thái container, Nginx, RAM và link hiện tại
sgu url            # in riêng link HTTPS hiện tại
sgu stop-tunnel    # chỉ ngắt link Internet (hệ thống vẫn cào ngầm trong VM)
sgu stop           # tắt toàn bộ dự án (giữ nguyên database)
sgu poweroff       # ngắt tunnel + tắt êm cả máy ảo VM
```
