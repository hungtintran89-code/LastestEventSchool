# M00 — hồ sơ và bàn giao

phạm vi test: kiểm tra plan, STATUS, bằng chứng, liên kết.

- [kịch bản để bổ sung](TEST_CASES.md).
- vị trí test tự động chính: `tests/ci`.
- có runner điều phối `run.py`; dùng `--list` để xem lệnh, chạy không cờ để thực thi. runner dùng test hiện có, không copy test.

JUnit/Vitest ở module để IDE, Maven và CI nhận đúng; test tích hợp bổ sung có thể viết tại đây rồi đăng ký command trong [test matrix](../../tests/test-matrix.json).

