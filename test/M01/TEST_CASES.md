# M01 — kịch bản kiểm thử

file kế hoạch và ghi nhận kết quả kiểm thử M01; chỉ điền trạng thái khi đã chạy thật, không đánh dấu pass từ mô tả.

## 1. Kịch bản chức năng nền (M01-C01 – M01-C03)

| mã | kiểm tra | kết quả mong đợi | thực tế / bằng chứng |
| --- | --- | --- | --- |
| M01-C01 | FE loading/lỗi/retry/hủy request | bổ sung chi tiết khi làm | đã chạy lại `frontend-check` (Vitest 11/11 pass, gồm kiểm tra Content-Type JSON và timeout mặc định) |
| M01-C02 | health/readiness hoạt động, env/beans trả 404 | bổ sung chi tiết khi làm | **PASS** — `FoundationHealthTest` mở rộng kiểm tra `/actuator`, `env`, `beans`, `heapdump`, `mappings`, `configprops`, `loggers`, `shutdown` đều 404 + security headers |
| M01-C03 | frontend proxy kết nối backend JAR | bổ sung chi tiết khi làm | **PASS** — đã chạy lại `foundation_smoke.py` sau M03 (`checks_passed: true`, `backend_health: UP`, `frontend_proxy_to_backend: UP`, `actuator_env_exposed: false`) |

## 2. Bộ kiểm thử bảo mật / pentest không nhân nhượng cho M01 (`M01-SEC-01` – `M01-SEC-12`)

**Lệnh chạy thực tế:** `python -B test/M01/pentest_m01.py`  
**Tệp kiểm thử tự động:** [pentest_m01.py](pentest_m01.py)  
**Lần chạy gần nhất (sau hardening backend M03):** 29/12/2026 (`Ran 12 tests` → **10 PASS, 2 FAIL**; đã đóng thêm `M01-SEC-09` và `M01-SEC-10`; chỉ còn 2 mục cố ý giữ theo lộ trình: `M01-SEC-06` `/tmp noexec` trên build container và phần Maven CVE CI gate ở `M01-SEC-12`).

| mã | mức độ | bề mặt | kịch bản pentest | file liên quan | kết quả chạy thực tế | ghi chú / hướng xử lý tiếp |
| --- | :---: | --- | --- | --- | :---: | --- |
| M01-SEC-01 | **CRITICAL** | CI Policy | Comment out bước bắt buộc (`# java-build`, `# frontend-audit`) để vượt qua `validate_workflow()` | [check_application.py](../../tests/ci/check_application.py) | **PASS** *(đã vá)* | Đã lọc comment YAML và bắt buộc lệnh gate nằm trên dòng `run:` thực thi |
| M01-SEC-02 | **CRITICAL** | CI Policy | Vượt kiểm tra secret/injection bằng `${{  secrets.X }}`, `secrets['X']`, `toJSON(secrets)` hoặc PR injection `${{ github.event.pull_request.title }}` / `${{ github.head_ref }}` | [check_application.py](../../tests/ci/check_application.py) | **PASS** *(đã vá)* | Đã chặn mọi truy cập `secrets` trong `${{ ... }}` và chặn nội suy ngữ cảnh PR không tin cậy |
| M01-SEC-03 | **HIGH** | CI Policy | Leo thang quyền `permissions: write-all`, `id-token: write`, `contents: write` hoặc thêm `actions/checkout` thứ 2 thiếu `persist-credentials: false` | [check_application.py](../../tests/ci/check_application.py) | **PASS** *(đã vá)* | Đã cấm mọi quyền `write` / `write-all` và kiểm tra từng bước `actions/checkout` |
| M01-SEC-04 | **CRITICAL** | Supply Chain | PR độc hại sửa `distributionUrl` trong `.mvn/wrapper/maven-wrapper.properties` hoặc xóa `distributionSha256Sum` trước khi `wrapper-bootstrap` chạy | [check_application.py](../../tests/ci/check_application.py), [maven-wrapper.properties](../../.mvn/wrapper/maven-wrapper.properties) | **PASS** *(đã vá)* | Đã thêm `validate_maven_wrapper()` khóa URL Apache Maven chính thức + version + SHA-256 64 hex |
| M01-SEC-05 | **HIGH** | Supply Chain | PR xóa `ignore-scripts=true` hoặc đổi `registry` trong `frontend/.npmrc` | [check_application.py](../../tests/ci/check_application.py), [.npmrc](../../frontend/.npmrc) | **PASS** *(đã vá)* | Đã thêm `validate_npmrc()` khóa `ignore-scripts`, `save-exact`, `engine-strict` và registry chính thức |
| M01-SEC-06 | **HIGH** | Docker Sandbox | Container `/tmp` mount cờ `exec` và thiếu `nodev` | [foundation.py](../../ops/local/foundation.py), [foundation_smoke.py](../../tests/integration/foundation_smoke.py) | **FAIL** *(hoãn theo M02)* | Đợi xong M02 để đổi sang `noexec,nosuid,nodev` và kiểm thử chung với JVM/Maven + `DatabaseContractIT` |
| M01-SEC-07 | **HIGH** | Docker Sandbox | Container `frontend-check` / `foundation_smoke.py` mount `frontend/node_modules` ở chế độ ghi (`rw`) | [foundation.py](../../ops/local/foundation.py), [foundation_smoke.py](../../tests/integration/foundation_smoke.py) | **PASS** *(đã vá)* | Đã khóa `frontend/node_modules` sang `readonly` kèm `tmpfs` (`noexec,nosuid,nodev`) cho `.vite-temp`/`.vite`; đã kiểm chứng pass `frontend-check` trong Docker |
| M01-SEC-08 | **MEDIUM-HIGH** | Docker Sandbox | Thử path traversal (`../outside`, `/etc/passwd`, `C:/Windows/win.ini`) vào `foundation.bind()` và `foundation_smoke.mount()` | [foundation.py](../../ops/local/foundation.py), [foundation_smoke.py](../../tests/integration/foundation_smoke.py) | **PASS** | Giữ nguyên làm test hồi quy |
| M01-SEC-09 | **MEDIUM-HIGH** | Backend Config | Đóng discovery index `/actuator`, tắt Whitelabel error page, ẩn `binding-errors` và tên lớp `exception` | [application.yml](../../backend/src/main/resources/application.yml) | **PASS** *(đã vá trong M03)* | Đã khóa `discovery.enabled=false`, `whitelabel.enabled=false`, `include-binding-errors=never`, `include-exception=false` |
| M01-SEC-10 | **MEDIUM** | Backend HTTP | Header bảo mật (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`) và test đầy đủ endpoint actuator nhạy cảm | [SecurityHeadersFilter.java](../../backend/src/main/java/vn/sgunotice/config/SecurityHeadersFilter.java), [FoundationHealthTest.java](../../backend/src/test/java/vn/sgunotice/FoundationHealthTest.java) | **PASS** *(đã vá trong M03)* | Đã bổ sung `SecurityHeadersFilter` và mở rộng `FoundationHealthTest` kiểm tra toàn bộ endpoint actuator nhạy cảm |
| M01-SEC-11 | **MEDIUM** | Frontend / Proxy | Allowlist `BACKEND_PROXY_TARGET` chống SSRF; CSP/Referrer meta ở `index.html`; kiểm tra `Content-Type` JSON và timeout mặc định trong `health.ts` | [vite.config.ts](../../frontend/vite.config.ts), [index.html](../../frontend/index.html), [health.ts](../../frontend/src/lib/api/health.ts) | **PASS** *(đã vá)* | Đã vá đủ 5 hạng mục và chạy xanh `frontend-check` (Prettier + ESLint + Vitest 11/11 + Vite build) |
| M01-SEC-12 | **MEDIUM** | Supply Chain | Chặn URL userinfo/port/query trong `review_npm_lock.py` và bổ sung quét CVE cho Maven trong CI | [review_npm_lock.py](../../research/m01/review_npm_lock.py), [application-checks.yml](../../.github/workflows/application-checks.yml) | **FAIL (1/2 đã vá)** | Đã vá xong `review_npm_lock.py` (`source_checks_passed: true` cho 251 gói); phần cổng quét CVE Maven hoãn để phối hợp cùng workflow M02 |

## thêm test

- tên file/test: `test/M01/pentest_m01.py`
- dữ liệu đầu vào: đọc trực tiếp tệp cấu hình, script và workflow hiện hành của M01 (không gọi mạng, không dùng secret, không ghi sửa mã nguồn)
- bước chạy/lệnh: `python -B test/M01/pentest_m01.py`
- kết quả mong đợi: `OK` (12/12 pass sau khi hoàn tất cả nhóm M02-adjacent)
- kết quả thực tế và link report: chạy ngày 29/12/2026 — **10 PASS** (`M01-SEC-01`..`05`, `07`..`11` + phần `review_npm_lock.py` của `12`), **2 FAIL** (`M01-SEC-06` `/tmp noexec` trên build container và phần quét CVE Maven trong CI của `M01-SEC-12`)
