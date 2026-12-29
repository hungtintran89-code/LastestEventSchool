# chạy nền ứng dụng M01

## bộ lọc cộng ĐRL (D-26)

trên bảng tin chọn **Có thông tin cộng ĐRL**, chọn **Tất cả bài** để bỏ lọc. bộ lọc kết hợp với khoa/toàn trường và vẫn sắp mới → cũ; không kết luận từ 20 thẻ đang hiện.

trong `/admin` → **Nhãn ĐRL**: đọc caption/link gốc, xem lý do/bằng chứng, nhập ghi chú rồi chọn Có/Không hoặc Trả về tự động. bài thiếu chữ để chờ kiểm tra, không gán false. danh sách duyệt tự quay về trang đầu sau sửa để tránh bỏ qua bài khi hàng chờ thay đổi.

Compose dev bật riêng `APP_DRL_ENABLED=true`: mỗi 15 giây xử lý tối đa 50 bài cần phân loại từ DB, không gọi AI/Facebook. giữ `APP_SYNC_ENABLED=false` và Telegram tắt như trước. môi trường khác mặc định chưa bật worker; admin vẫn có thể bấm Phân loại bài đang chờ. khi đổi luật phải tăng `DrlClassifier.VERSION`; khi thay nội dung bài, nhãn cũ ngừng có hiệu lực ngay và override admin cần xét lại. nhãn có thể thay đổi giữa các trang; Làm mới để xem kết quả mới nhất.

đặc tả tại [D-26](../../docs/13_DRL_FILTER.md), bằng chứng tại [M06-T07](../../progress/tasks/M06-T07.md).

hai đường chạy dùng cùng phiên bản ở [toolchains.json](../toolchains.json). không cần PostgreSQL, Redis, tài khoản Facebook hoặc Telegram cho M01.

## chạy stack đầy đủ trên máy anh (PostgreSQL 17 + Redis 8 + Backend + Frontend M06)

khác với `preview.compose.yml` (chỉ là màn hình nền M01 không có DB), [dev.compose.yml](dev.compose.yml) dựng đủ 4 container cục bộ trên Docker Desktop (chỉ bind loopback `127.0.0.1:5173`, PostgreSQL lưu bền bằng volume `latestevent_local_pgdata`, mật khẩu lưu trong `ops/secrets/*.env` đã `.gitignore`):

1. dừng bản preview M01 cũ (nếu đang giữ cổng `5173`):

```powershell
docker compose -f ops/local/preview.compose.yml down
```

2. tạo tự động mật khẩu DB/Redis/HMAC cục bộ (`ops/secrets/local.env`):

```powershell
python -B ops/local/dev_init.py
```

3. *(tùy chọn, cần khi muốn đăng nhập `/admin`)* tạo tài khoản quản trị riêng (`ops/secrets/admin.env`, chỉ lưu BCrypt hash):

```powershell
python -B ops/local/admin_credentials.py --username admin
```

4. khởi động cả 4 dịch vụ (dùng đúng image digest đã ghim):

```powershell
docker compose -f ops/local/dev.compose.yml up -d --pull never
```

5. *(tùy chọn)* nạp thử 48 bài mẫu lịch sử từ `experiments/facebook_archive.json` vào PostgreSQL local (chạy lặp an toàn, 0 outbox):

```powershell
python -B ops/local/dev_init.py --import-sample
```

6. mở trình duyệt:
   - bảng tin sinh viên: **http://127.0.0.1:5173/**
   - trang quản trị ẩn: **http://127.0.0.1:5173/admin**

`dev.compose.yml` bật riêng `VITE_USE_POLLING=true` để Vite nhận thay đổi trên Windows/Docker bind mount. không bật mặc định cho CI/production. nếu đang chạy container cũ, chạy `docker compose -f ops/local/dev.compose.yml up -d --no-deps frontend --pull never`; không cần xóa DB/cache hoặc cài lại dependency. kiểm tra bản đang phục vụ từ web thật, không chỉ đọc file host.

7. dừng khi xong (giữ nguyên dữ liệu DB; thêm `-v` nếu muốn xóa sạch volume DB local):

```powershell
docker compose -f ops/local/dev.compose.yml down
```

## xem giao diện ngay trên máy anh (preview nền M01)

đã có backend JAR và frontend dependency từ M01, bật Docker Desktop rồi chạy tại root:

```powershell
docker compose -f ops/local/preview.compose.yml up -d --pull never
```

mở **http://127.0.0.1:5173**. đây là màn hình nền M01 (kết nối health, loading/error/retry, bảng tin trống), chưa phải thiết kế Stitch/bảng tin hoàn chỉnh. chỉ frontend bind loopback trên máy anh; backend ở network nội bộ. dừng khi xong:

```powershell
docker compose -f ops/local/preview.compose.yml down
```

preview dùng image ghim digest trong [toolchains](../toolchains.json), không tải lại với `--pull never`. nếu máy mới thiếu dependency/JAR, làm bước cài/build phía dưới trước; đây không phải cấu hình deploy M08. trên Linux đặt `LOCAL_UID`/`LOCAL_GID` theo user hiện tại nếu cần quyền ghi cache Vite.

## kiểm tra bằng Docker — phù hợp máy hiện tại

chạy từ root, cần Docker Desktop Linux containers và Python 3.9+. helper chỉ mount module/cache cần thiết, không mount home, secret hoặc Docker socket vào container con. container chạy không phải root, có giới hạn tài nguyên và được dọn khi kết thúc; lần đầu cần mạng để tải image/dependency.

```powershell
python -B research/m01/review_npm_lock.py
python -B ops/local/foundation.py frontend-install
python -B ops/local/foundation.py frontend-audit
python -B ops/local/foundation.py wrapper-bootstrap
python -B ops/local/foundation.py wrapper-check
python -B ops/local/foundation.py java-build
python -B ops/local/foundation.py frontend-check
python -B tests/integration/foundation_smoke.py
```

`frontend-install` luôn tắt lifecycle scripts. `java-build` cho phép Maven tải dependency từ Central với checksum nghiêm ngặt; `java-check` chạy `verify` **không có mạng** khi cache đã đủ. để chuẩn bị cache rồi quét trước khi chạy offline, dùng `java-resolve` và `java-tooling-resolve` (formatter/Surefire/JUnit dùng classloader riêng). `java-resolve` có thể chậm vì tải cả plugin kế thừa chưa dùng; không bắt buộc cho mọi lần build. `java-format`/`frontend-format` sửa format, các lệnh check không tự sửa nguồn. không chạy install/build mới nếu bước rà soát có phát hiện chưa xử lý.

trên Windows, trước khi thực thi dependency mới, quét thư mục tooling staging, `.cache/m2` và `frontend/` bằng Windows Security/Defender, giữ nguyên chế độ bảo vệ. checksum/audit/quét không bảo đảm tuyệt đối không có mã độc; xem [ghi nhận an toàn](../../research/m01/README.md). CI Linux dùng isolation, integrity và npm audit; chưa có Defender trên CI.

## phát triển trực tiếp bằng toolchain local

cần JDK 21 (target bytecode 21), Node **24.24.0**, npm **11.21.3**. enforcer cho phép JDK 21–25 nhưng bản kiểm chứng M01 dùng JDK 21 trong Linux container; chưa test launcher Windows/JDK 25. `JAVA_HOME` phải trỏ JDK có `javac`; Java 8 hiện có trên PATH của máy anh không dùng được. chỉ sửa biến của terminal đang làm việc, không cần đổi cấu hình Java toàn máy. Node host 24.14.0 chưa đủ baseline; có thể dùng Docker cho kiểm tra trước khi cài phiên bản phù hợp.

từ root:

```powershell
.\mvnw.cmd verify
java -jar backend/target/latesteventschool-backend.jar --spring.profiles.active=local
```

terminal khác, tại `frontend/`:

```powershell
npm ci --ignore-scripts
npm run dev
```

mở `http://127.0.0.1:5173`; Vite proxy `/actuator/health` về `http://127.0.0.1:8080`. backend mặc định chỉ bind loopback. script integration tự dựng network nội bộ, không mở port host. chưa dựng lệnh Docker dev mở port vì sẽ làm riêng ở M08 theo môi trường triển khai.

## cấu hình và artifact

- [backend/.env.example](../../backend/.env.example): bảng tham chiếu biến. Spring không tự nạp file `.env`; set biến trong terminal hoặc truyền bằng công cụ triển khai.
- [frontend/.env.example](../../frontend/.env.example): `BACKEND_PROXY_TARGET` chỉ cho Vite dev, không phải secret được nhúng browser. không thêm token vào biến `VITE_*`.
- `local`: bind loopback. `prod`: graceful shutdown; container cần truyền `SERVER_ADDRESS=0.0.0.0` tường minh. chưa phải cấu hình production hoàn chỉnh.
- backend chạy: `backend/target/latesteventschool-backend.jar`; thư viện: `crawler/target/crawler-0.1.0-SNAPSHOT.jar`; FE tĩnh: `frontend/dist/`. jar crawler chưa có adapter, không chạy riêng.
- health công khai tối thiểu: `/actuator/health`, `/actuator/health/readiness`. không expose `/actuator/env` hoặc `/actuator/beans`.
- FE build dùng đường health cùng origin; khi deploy phải route qua Nginx tới backend ở M08. Vite dev proxy không tồn tại trong `dist/`.
- log local ở `research/m01/*.log`; Surefire ở `backend/target/surefire-reports/`; integration ở `tests/reports/foundation-smoke.json`. CI hiện ghi log vào từng step, chưa tự phát hành artifact/deploy.

## chạy và kiểm chứng M03 (import kho JSON + REST API đọc cho FE)

M03 bổ sung CLI import kho JSON (`experiments/facebook_archive.json`), migration Flyway V2 và 3 endpoint đọc công khai (`/api/v1/announcements`, `/api/v1/sources`, `/api/v1/public-config`). chạy kiểm chứng khép kín bằng Docker (không mở port host, PostgreSQL 17 tạm trên tmpfs):

```powershell
python -B test/M03/run.py
```

lệnh trên chạy lần lượt: kiểm tra contract/fixtures (`tests/contract/check_fixtures.py`), suite JUnit + DB + HTTP (`ops/local/database_checks.py`), và smoke end-to-end trên artifact JAR thật (`tests/integration/read_api_smoke.py`, gồm CLI dry-run, import 48 bài, re-import idempotent, gọi toàn bộ REST API và ngắt PostgreSQL thật để xác minh HTTP 503 an toàn).

### mẫu chạy local để FE đọc API thật

khi đã có PostgreSQL local (hoặc container nội bộ với `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` theo [backend/.env.example](../../backend/.env.example)):

1. chạy thử **dry-run** trước (mặc định `dry-run=true`, không ghi DB):

```powershell
java -jar backend/target/latesteventschool-backend.jar `
  --spring.profiles.active=local,data `
  --spring.main.web-application-type=none `
  --app.archive-import.enabled=true `
  --app.archive-import.archive-path=experiments/facebook_archive.json `
  --app.archive-import.allowed-base-dir=experiments `
  --app.archive-import.dry-run=true
```

2. ghi dữ liệu thật (chạy lại nhiều lần vẫn idempotent, 0 dòng outbox):

```powershell
java -jar backend/target/latesteventschool-backend.jar `
  --spring.profiles.active=local,data `
  --spring.main.web-application-type=none `
  --app.archive-import.enabled=true `
  --app.archive-import.archive-path=experiments/facebook_archive.json `
  --app.archive-import.allowed-base-dir=experiments `
  --app.archive-import.dry-run=false
```

3. bật backend API đọc (chỉ bind `127.0.0.1:8080`, Vite dev server proxy sẵn `/actuator/health` và `/api` về `http://127.0.0.1:8080`):

```powershell
java -jar backend/target/latesteventschool-backend.jar --spring.profiles.active=local,data
```

4. kiểm tra nhanh các endpoint công khai cho FE:
   - `GET http://127.0.0.1:8080/api/v1/announcements?limit=20` (dùng `nextCursor` trả về để tải trang kế tiếp; có thể lọc `&sourceId=<uuid>`)
   - `GET http://127.0.0.1:8080/api/v1/sources`
   - `GET http://127.0.0.1:8080/api/v1/public-config`

## GitHub CI (mô hình 1 Gate Job duy nhất, gọn ~10 cổng)

[Application checks](../../.github/workflows/application-checks.yml) chạy song song các job con (`project-guards`, `frontend`, `backend`), nối sang `e2e` (Chromium E2E `tests/e2e/m06_e2e.py`) và kết thúc bằng **1 Gate Job duy nhất mang tên `application-checks`** (`if: always()`, kiểm tra chặt `needs.<job>.result == success` cho mọi job con). [Project checks](../../.github/workflows/project-checks.yml) vẫn giữ như workflow nhẹ kiểm tra kế hoạch/tài liệu nhanh.

## cấu hình & kiểm chứng M07 (Telegram và outbox bền)

- chạy bộ test tự động M07 bằng HTTP mock cục bộ (không gọi Telegram thật): `python -B test/M07/run.py`
- khi sẵn sàng cấp Bot Token (`@BotFather`) và kênh/chat test thật, tạo file bí mật cục bộ `ops/secrets/telegram.env` (đã `.gitignore`, không nhập token vào chat hoặc git):

```powershell
python -B ops/local/telegram_credentials.py
docker compose -f ops/local/dev.compose.yml up -d backend
```

sau đó mở `http://127.0.0.1:5173/admin` → tab **Telegram** để bật mốc gửi bài mới (`activateFrom`) và bấm **Gửi tin thử [TEST]**.

- **Ruleset trên GitHub chỉ cần khai báo đúng 1 required status check: `application-checks`.**
- khi bổ sung CI cho các mốc sau (M07/M08…), chỉ cần thêm job con mới vào `application-checks.yml`, thêm tên job đó vào `needs` + vòng kiểm tra của gate job `application-checks` (được `check_application.py` kiểm tự động để không quên) — không cần sửa Ruleset trên GitHub.
- cả hai workflow đều dùng runner GitHub-hosted `ubuntu-24.04`, toàn bộ action chính chủ GitHub ghim SHA 40 ký tự (`checkout`, `upload-artifact`, `download-artifact`), quyền `contents: read`, `persist-credentials: false`, không secret và không auto-merge/deploy.

## chạy và kiểm chứng M06 (giao diện Stitch, chọn nhiều khoa, góp ý & `/admin` ẩn)

chạy bộ kiểm chứng đầy đủ M06 (contract fixtures, frontend format/lint/test/build, backend + PG17 + Redis và Chromium E2E thực trên `--internal` network):

```powershell
python -B test/M06/run.py
```

hoặc chạy riêng E2E trình duyệt Chromium thật (yêu cầu đã build `backend/target/latesteventschool-backend.jar` và `frontend/dist/`):

```powershell
python -B tests/e2e/m06_e2e.py
```

báo cáo JSON được xuất tại `tests/reports/m06-e2e.json`. không mở port host, không gọi Facebook hay Telegram thật.

repo anh cung cấp: [LastestEventSchool](https://github.com/hungtintran89-code/LastestEventSchool), private, nhánh `main`. đã nghiệm thu hai workflow trên main và PR #5; URL/commit/run ở [M01-T03](../../progress/tasks/M01-T03.md) và [evidence](../../progress/evidence/M01-github-validation.json). checkpoint sau M01 là M02-T01; không cần scaffold lại.
# kiểm thử admin trên stack local

## khi admin có nguồn nhập sẵn nhưng bảng tin vẫn trống

bài trong archive vẫn được giữ; nguồn chưa gắn toàn trường/khoa sẽ không xuất hiện trong bộ lọc tương ứng. M06-T06 sửa luồng: **Danh mục khoa → thêm khoa → Nguồn tin → Sửa phạm vi → Kiểm chứng → Bật nguồn → Đồng bộ ngay**. Page SGU chọn toàn trường; Page CNTT gắn khoa CNTT. preview/kiểm chứng có thể làm trước khi gắn khoa; lưu/bật nguồn vẫn yêu cầu phạm vi. thêm lại Page đã có sẽ mở chỉnh sửa, không giả báo tạo một nguồn mới.

`Bật nguồn` và `Đồng bộ ngay` chỉ khả dụng khi đủ điều kiện, kèm hướng dẫn ngay tại nguồn. `PARTIAL`/`FAILED` không còn báo như thành công; xem số bài đã giữ và mã lỗi trong Lịch sử & Checkpoint. nút Telegram vẫn chưa kích hoạt vì M07 chưa triển khai.

để cho AI kiểm thử trực tiếp trên stack `dev.compose.yml` mà không đưa password vào command history hoặc file:

```powershell
python -B ops/local/admin_browser_check.py
```

nhập username/password trong terminal, giữ terminal mở khi có `Browser ready`; Ctrl+C dừng. Chromium dùng cùng web dev và DB hiện có, không mở thêm port; password chỉ qua STDIN/RAM. ảnh/kết quả nằm trong `.cache/local-admin-browser` đã bỏ Git; helper tự dừng tối đa sau 30 phút. không gửi password lại trong chat.

thêm `--run-source-check` để tự chạy kịch bản kiểm chứng → bật (nếu đang tắt) → đồng bộ → lịch sử cho hai Page đã xác nhận, sau đó giữ browser trong RAM để kiểm tra tiếp (Ctrl+C dừng). kịch bản này cập nhật nguồn local, không xóa bài hoặc đổi mật khẩu. chỉ báo đạt khi đúng bản UI đang chạy và **lượt sync vừa bấm** có trạng thái SUCCESS, số đếm hợp lệ; PARTIAL/FAILED không được coi là đạt. `result-*.json` ghi kết quả từng kịch bản; browser còn mở sau một lượt failed để điều tra, nên không dùng exit code của phiên đang mở làm kết quả nghiệm thu.

# lấy mẫu nguồn M04

M05 bổ sung [runbook đồng bộ/admin/Redis](../../docs/12_M05_RUNBOOK.md): `python -B test/M05/run.py` kiểm offline trên PostgreSQL/Redis dùng một lần; `python -B ops/local/sync_trial.py --live` là nghiệm thu nguồn thật có cấp quyền riêng. không dùng lệnh sample M04 để giả đã ingest hoặc bật lịch sản phẩm.

`python -B test/M04/run.py` chạy kiểm thử offline. sau build, review code/phụ thuộc và quét antivirus, dùng `python -B ops/local/collector_sample.py --live --limit 5` để lấy mẫu 4 nguồn đã chốt. lệnh chạy main riêng trong JAR đã build, không mở Spring/DB hoặc Telegram. container non-root/read-only, chỉ mount JAR, giới hạn CPU/RAM/PID/thời gian; output JSON + Markdown được host ghi vào `experiments/m04/`.

`--source sgu-ctsv` / `sgu-fit` / handle Page giúp kiểm tra một nguồn. tối đa 8 HTTP attempts/nguồn, 4 batch; không quét lịch sử sâu hoặc retry liên tục khi bị chặn. status FAILED/PARTIAL làm lệnh trả exit 1 nhưng vẫn lưu các batch đã nhận được; warning là dữ liệu cần xem xét, không phải cảnh báo virus. báo cáo live và gate adapter ở [trạng thái](../../progress/STATUS.md).

launcher kiểm tra hash JAR và mã runtime/launcher với `research/m04/security_review.json` trước mỗi live run. hồ sơ này chỉ được cập nhật sau review, Defender exit 0 và runtime audit thật; artifact vừa build khác hash phải được kiểm tra lại. dùng lại kết quả scan cho đúng byte đã quét, không âm thầm tự chấp nhận binary mới; đây là guard tránh chạy nhầm/tamper, không bảo vệ khi kẻ tấn công sửa được cả code và hồ sơ review. JAR build lại có thể đổi hash dù source giống vì metadata build; cần xác minh/quét bản mới, không chép hash cho test xanh.
