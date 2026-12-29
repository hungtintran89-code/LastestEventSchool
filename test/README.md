# test theo milestone

anh bắt đầu tại folder tương ứng: `M00/` đến `M09/`.

- `README.md`: phạm vi và đường dẫn test tự động hiện có.
- `TEST_CASES.md`: nơi ghi/thêm kịch bản, dữ liệu, kết quả và bằng chứng.
- `run.py`: M00–M05 điều phối test thực tế; không copy mã JUnit/Vitest sang đây.
- M06–M09 theo milestone triển khai; nguồn sự thật về suite đang hoạt động là [matrix](../tests/test-matrix.json).

từ root:

```powershell
python -B test/M00/run.py
python -B test/M01/run.py --list
python -B test/M01/run.py
```

M01 cần Docker đang chạy, cache dependency và artifact nền; runner chạy FE check, Maven verify offline, rồi integration thật. lỗi bất kỳ bước nào thì dừng và trả exit code lỗi. `--list` chỉ xem lệnh, không chứng nhận test pass.

unit test giữ tại `frontend/tests` và `*/src/test/java` cho công cụ build nhận đúng. test xuyên hệ thống/CI hiện có ở [tests/](../tests/README.md); folder này là nơi tổ chức theo milestone theo yêu cầu của anh. không đưa secret hoặc dữ liệu cá nhân vào test/fixture; không coi file Markdown là test đã chạy.
