# chiến lược và nơi viết test

**xem theo milestone:** [test/M00–M09](../test/README.md) có kịch bản và runner M00–M05. unit test vẫn ở module; không copy hai bản test.

**trạng thái hiện tại:** có guard/FE foundation/HTTP integration, DB/import/read API, parser/adapter và suite sync/recovery/Redis/admin. lệnh ở [local/CI](../ops/local/README.md), kết quả nghiệm thu ở [STATUS](../progress/STATUS.md); có suite không có nghĩa đã pass ở một revision mới. browser E2E nghiệp vụ thuộc M06. 49 test Python cũ là bằng chứng riêng, không đổi tên thành test Java.

## ownership

| phần | nơi viết | bật trong milestone |
| --- | --- | --- |
| FE unit/component | frontend/tests/unit, frontend/tests/component | M01 rồi mở rộng M06 |
| BE unit/JPA/HTTP/job/outbox | backend/src/test/java và resources | M01–M07 theo chức năng |
| crawler unit/parser/network guard | crawler/src/test/java và resources | M04; module build từ M01 |
| contract xuyên module | tests/contract và contracts/fixtures | M02 |
| scenario tích hợp nhiều thành phần | tests/integration | health proxy M01; nghiệp vụ M03/M05/M07 |
| browser FE ↔ API | tests/e2e | M06 |
| Compose/deploy/backup | tests/ops | M08 |
| CI/policy/plan | tests/ci | M00, mở rộng ở M01 |
| nguồn/bot thật | tests/live | đo ở M09; không phải gate PR |
| đầu ra | tests/reports, không commit mặc định | theo suite |

giữ layout chuẩn Maven để Maven/IDE chạy test tự nhiên; folder tests ở root điều phối kiểm thử toàn dự án, không kéo mọi file Java ra khỏi module. không viết hai bản cùng test/fixture chỉ để lấp folder.

## nguồn sự thật cho suite

[test-matrix.json](test-matrix.json) ghi suite, milestone sở hữu, trạng thái và command. `planned`/command null nghĩa là **chưa có**, không phải pass. khi milestone sở hữu done, suite phải active, có lệnh chạy thật và được nối CI tương ứng (live là gate có cấp quyền riêng).

không bỏ test lỗi bằng `continue-on-error`, command rỗng, test cộng/trừ vô nghĩa, hoặc skip cả suite rồi báo app đã xanh. đổi crawler phải chạy thêm BE consumer; đổi schema/API chạy contract/API/FE/e2e liên quan; đổi Ops chạy config/smoke/restore đúng môi trường.

## lệnh hiện đã chạy được, không cần cài dependency

```powershell
python -B -m unittest discover -s tests/ci -p "test_*.py" -v
python -B tests/ci/check_project.py
python -B research/documentation/validate_docs.py
```

test kế hoạch không chứng minh app build hoặc crawler đủ bài. `python -B tests/ci/check_application.py` kiểm tra thêm pin toolchain, hướng dependency và chính sách app CI; build/test runtime theo matrix. kiểm thử proxy hiện là HTTP integration, chưa phải browser E2E M06.
