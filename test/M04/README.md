# M04 — adapter nguồn

phạm vi test: parser, cursor, nội dung và an toàn nguồn.

- [kịch bản để bổ sung](TEST_CASES.md).
- vị trí test tự động chính: `crawler/src/test/java; tests/contract`.
- chạy `python -B test/M04/run.py`: build/check Java offline, có parser/adapter/transport tests; không gọi Facebook/website thật. môi trường Docker và cache dependency đã review cần sẵn có theo [hướng dẫn local](../../ops/local/README.md).
- live sample tách riêng, opt-in: `python -B ops/local/collector_sample.py --live --limit 5`. xem báo cáo nguồn và warning trước khi dùng dữ liệu. không chạy lệnh này trong CI, không tự ghi DB.

JUnit/Vitest ở module để IDE, Maven và CI nhận đúng; test tích hợp bổ sung có thể viết tại đây rồi đăng ký command trong [test matrix](../../tests/test-matrix.json).

