# kiểm tra tổ chức tài liệu

[manifest](../../docs/archive/MIGRATION_MANIFEST.json) ghi việc chuyển 12 file và snapshot 2 bản ý tưởng cũ; nội dung được giữ, chỉ thêm nhãn lịch sử và sửa đường dẫn Markdown tương đối.

`reorganize.py` là công cụ di chuyển một lần, chỉ có thao tác trong workspace; không chạy lại trên bộ hồ sơ hiện tại. nó sẽ dừng nếu đích archive đã có.

sau khi cập nhật hồ sơ, từ thư mục gốc chạy:

```powershell
python research/documentation/validate_docs.py
```

script chỉ dùng thư viện chuẩn để đọc tài liệu/hash và ghi [kết quả kiểm tra](validation_report.json). không gọi mạng, không import/chạy collector, không đụng bản repo cách ly. kiểm tra link local, file archive chưa thay đổi và runtime vẫn khớp manifest đã rà soát. nếu chủ động sửa code sau này phải hoàn thành quy trình review/test/scan của collector trước; không sửa manifest để làm phép kiểm tra này xanh.

kiểm tra đường dẫn không thay thế việc đánh giá đặc tả đã đầy đủ. điều kiện giao triển khai nằm ở [checklist](../../docs/05_IMPLEMENTATION_CHECKLIST.md).

validator hiện bao phủ cả progress, module READMEs, tests và .github; bỏ qua dependency/build output và báo cáo test tạm. trạng thái milestone được kiểm tra riêng bởi [project checks](../../tests/ci/README.md), nguồn tiến độ ở [STATUS](../../progress/STATUS.md).
