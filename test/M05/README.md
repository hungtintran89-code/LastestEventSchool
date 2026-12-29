# M05 — đồng bộ, lịch, Redis và admin

chạy tại root: `python -B test/M05/run.py` (Docker đang bật). `--list` chỉ liệt kê, không chạy.

- `backend/src/test/java/vn/sgunotice/SyncEngineIT.java`: 0/2/7 bài mới, dư batch, K0, cursor, rollback/spool, khóa và recovery.
- `SyncSchedulerIT.java`: tối đa hai nguồn đồng thời và lịch đến hạn.
- `RedisCacheIT.java`: Redis thật, TTL/invalidate và ngắt TCP/khôi phục; DB helper cấp môi trường để suite không bị bỏ qua.
- `AdminSecurityIT.java`: session/CSRF/logout/giới hạn thử sai, API nguồn/khoa và quyền ghi.
- `ObservationMergeTest.java`, `ScanProgressTest.java`, `AdminPasswordHashTest.java`: quy tắc giữ dữ liệu và xác minh chức năng.

runner dùng PostgreSQL/Redis dùng một lần, không mở host port, không truy cập Facebook. chạy thật là bước riêng có `--live` theo [runbook](../../docs/12_M05_RUNBOOK.md); không đưa vào PR CI. [kịch bản bổ sung](TEST_CASES.md).

