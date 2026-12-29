# M01 — nền ứng dụng và CI

phạm vi test: FE/BE health, build, CI và kiểm thử bảo mật/pentest cho nền M01.

- [kịch bản và kết quả kiểm thử](TEST_CASES.md).
- [bộ pentest bảo mật M01](pentest_m01.py): chạy độc lập bằng `python -B test/M01/pentest_m01.py` (không cần Docker/mạng; kiểm tra 12 vector bảo mật CI, supply-chain, Docker sandbox, backend và frontend).
- vị trí test tự động chính: `frontend/tests; backend/src/test/java; tests/ci; tests/integration`.
- có runner điều phối `run.py`; dùng `--list` để xem lệnh, chạy không cờ để thực thi. runner dùng test hiện có, không copy test.

JUnit/Vitest ở module để IDE, Maven và CI nhận đúng; test tích hợp bổ sung có thể viết tại đây rồi đăng ký command trong [test matrix](../../tests/test-matrix.json).
