# hợp đồng giữa các phần

M02 sở hữu OpenAPI v1, SourceAdapter/SourcePost/SourcePage và fixtures JSON sạch. hiện chỉ có vị trí lưu, chưa có schema được chốt.

- `openapi/`: response/query/error/paging/source-status và public-config; M03 hiện thực theo contract.
- `fixtures/`: dữ liệu mẫu đã làm sạch cho contract và UI mock; được version cùng contract.
- kiểu/domain Java thuộc module sở hữu, FE nhận DTO, không expose JPA entity hoặc Python response thô.

thêm field tùy chọn có thể tương thích. đổi tên/kiểu/ý nghĩa hoặc xóa field cần impact note, cập nhật producer/consumer/tests và version/migration khi cần. không để FE sửa mock một mình rồi coi API đã đổi.
