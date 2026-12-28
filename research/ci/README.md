# khảo sát và rà soát repo mẫu CI/CD và kiểm thử

**ngày kiểm tra:** 28/12/2026. **phạm vi:** tải bản chụp immutable zip theo commit SHA vào `quarantine/` (đã `.gitignore`), **không giải nén binary/symlink, không cài dependency, không thực thi mã**, chạy quét tĩnh bằng [audit_ci_repos.py](audit_ci_repos.py) và quét antivirus bằng Windows Defender (`MpCmdRun.exe -Scan -ScanType 3`).

> lưu ý an toàn: quét tĩnh và antivirus sạch giúp giảm rủi ro rõ rệt nhưng **không chứng nhận an toàn tuyệt đối 100%** (phù hợp chính sách [vận hành](../../docs/04_OPERATIONS.md)).

## kết quả rà soát 5 repo ứng viên

bằng chứng chi tiết: [ci_repo_audit_report.json](ci_repo_audit_report.json).

| repo (commit SHA) | giấy phép | Windows Defender | quét tĩnh (BiDi / obfuscated / npm hooks / high-risk / workflow ngoài test) | kết luận |
| --- | --- | --- | --- | --- |
| `testcontainers/testcontainers-java-spring-boot-quickstart` (`c2fa0b2287a9`) | MIT | sạch (0 mối đe dọa) | 0 / 0 / 0 / 0 / 0 *(2 file wrapper `.jar` bị bỏ qua không giải nén)* | **giữ bản đọc tham khảo** cho mẫu Testcontainers + Flyway + Spring Boot ở M02–M05 |
| `rhysd/actionlint` (`011a6d15e749`) | MIT | sạch (0 mối đe dọa) | 0 / 0 / 0 / 0 / 0 *(20 hit workflow nằm 100% trong `testdata/`; 1 `.zip` testdata bỏ qua)* | **giữ tham khảo** — ứng viên số 1 để lint cú pháp/shell của `.github/workflows/*.yml` |
| `zizmorcore/zizmor` (`20a726c7e15a`) | MIT | sạch (0 mối đe dọa) | 0 / 0 / 0 / 0 / 0 *(50 hit workflow nằm 100% trong `tests/`)* | **giữ tham khảo** — ứng viên số 1 để kiểm toán bảo mật GitHub Actions |
| `gitleaks/gitleaks` (`5f6ec56cfa6f`) | MIT | sạch (0 mối đe dọa) | 0 / 0 / 0 / 1 *(mẫu `scripts/pre-commit.py` gọi `os.system`)* / 0 *(5 archive trong `testdata/` bỏ qua)* | **không dùng mã/script Python trong repo**; nếu tích hợp CI chỉ chạy container image chính thức ghim `@sha256:...` digest |
| `actions/starter-workflows` (`e3c451d60f11`) | NOASSERTION | sạch (0 mối đe dọa) | 0 / 0 / 0 / 4 (`curl \| sh`, `spawn`) / 13 (`pull_request_target`, `self-hosted`) | **đã xóa khỏi `quarantine/`** — chứa nhiều template lỏng hơn chính sách CI hiện tại của dự án |
