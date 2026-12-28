# test cho CI/CD và kế hoạch

suite hiện tại dùng Python stdlib, không cài dependency hoặc gọi mạng. `test_project_checks.py` kiểm tra cả trường hợp sai: vòng lặp phụ thuộc, task trùng, done khi thiếu bằng chứng, thiếu suite và workflow thiếu rào chắn. `check_project.py` kiểm tra dự án thật và STATUS.

```powershell
python -B -m unittest discover -s tests/ci -p "test_*.py" -v
python -B tests/ci/check_project.py
python -B tests/ci/check_application.py
```

[workflow](../../.github/workflows/project-checks.yml) chạy các kiểm tra này cùng validator tài liệu. `check_application.py` kiểm tra hướng dependency/pin toolchain và workflow PR không quyền cao/bypass; `test_application_policy.py` thử các cấu hình sai. đây là kiểm tra policy cơ bản, không thay parser/schema GitHub hoặc kiểm toán mọi dòng workflow.

[app workflow](../../.github/workflows/application-checks.yml) chạy build/test Java/React và HTTP integration thật; kết quả local so với GitHub được ghi riêng tại [STATUS](../../progress/STATUS.md). M08 thêm test deploy/health/rollback; không tạo deploy giả hoặc dùng secrets thật trong PR. báo cáo tạm ở tests/reports, bằng chứng bền ở progress/tasks.
