# M06 — giao diện Stitch, góp ý nâng cấp và `/admin` ẩn

phạm vi test: contract fixtures, unit/component FE (Vitest), API/DB/CSRF/rate-limit BE (JUnit trên PG17 + Redis) và E2E trình duyệt Chromium thật (desktop + mobile).

- runner chuẩn: `python -B test/M06/run.py` (ủy quyền qua [runner.py](../runner.py)).
- kịch bản & kết quả: [TEST_CASES.md](TEST_CASES.md).
- vị trí test tự động chính: `frontend/tests`, `backend/src/test`, `tests/e2e`.
- suite CI đã kích hoạt tại [test-matrix.json](../../tests/test-matrix.json) (`frontend-api-e2e`) và [.github/workflows/application-checks.yml](../../.github/workflows/application-checks.yml).
