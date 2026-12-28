# workflow hiện tại

`project-checks.yml`: guard tests, state/STATUS/matrix, dependency boundary và link/bằng chứng tài liệu. `application-checks.yml`: npm lock/audit, FE format/lint/test/typecheck/build, Maven wrapper/reactor/health test và HTTP integration trên Docker internal network. checkout pin theo [release chính thức](https://github.com/actions/checkout/releases/tag/v6.0.2), token chỉ đọc, không persist credentials.

hai workflow chạy trên PR, push `main` hoặc workflow_dispatch; không skip app build theo đường dẫn thay đổi, nên đổi crawler luôn kiểm tra backend consumer. image builder ghim digest; npm install scripts bị tắt. kết quả run/PR thật xem [M01-T03](../../progress/tasks/M01-T03.md); không dùng log local thay bằng chứng GitHub.

M08 mới nối release/deploy theo hạ tầng được cấp, không dùng runner deploy hoặc secrets production cho PR. chưa có auto-merge/deploy.
