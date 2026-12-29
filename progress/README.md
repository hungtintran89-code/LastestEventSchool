# tiến độ và bàn giao giữa các conversation

**đọc đầu tiên:** [STATUS](STATUS.md). trạng thái task có một nguồn chính là [state.json](state.json); STATUS được sinh từ file đó bằng `python -B progress/render_status.py --write`.

## bắt đầu một conversation

AI đọc [vai trò cộng tác trong AGENTS.md](../AGENTS.md) trước: có chính kiến, đánh giá/đề xuất dựa trên bằng chứng; không bịa thông tin hoặc đồng ý vô điều kiện.

1. đọc STATUS: milestone hiện tại, task kế tiếp, những gì còn chưa có.
2. mở file milestone tương ứng trong [milestones/](milestones/) và task đang làm trong [tasks/](tasks/README.md) nếu đã có.
3. đọc [sổ quyết định](../docs/06_DECISIONS.md), tài liệu chủ đề và bằng chứng trước khi hỏi lại hoặc đổi giải pháp.
4. làm task trong phạm vi được giao; không coi mọi task trong roadmap là đã được triển khai.

## khi làm task

- task dùng ID ổn định `Mxx-Tyy`. đổi `planned` → `in_progress` trước khi làm; chỉ một task là checkpoint tiếp tục mặc định.
- khi bắt đầu task có thể tạo bản ghi từ [mẫu](templates/TASK.md) vào `tasks/<ID>.md`: phạm vi, file sửa, test/lệnh thực sự chạy, kết quả, blocker và bước tiếp theo.
- task xong: lưu bằng chứng thật, cập nhật status/evidence trong state, append [session log](SESSION_LOG.md), rồi render STATUS.
- milestone chỉ `done` khi mọi task và phụ thuộc bắt buộc đã `done`, gate đạt và không giấu hạn chế. file/folder có sẵn không chứng minh ứng dụng đã build.
- bị chặn thì ghi `blocked`, lý do và đầu vào thiếu; có thể chuyển sang task khác đã đủ phụ thuộc, không tự dựng secret/URL hay đánh dấu pass cho qua.
- `reopened` ở cấp milestone: khi phát hiện hồi quy, đổi về `in_progress`, ghi log và task sửa mới; giữ lịch sử hoàn thành trước đó. các milestone đã dùng contract phải được kiểm tra impact.

## sau mỗi phiên

theo yêu cầu của anh, khi biết credit dưới 10%: dừng công việc mới, dọn hoặc kết thúc an toàn tiến trình do mình tạo và ghi checkpoint trước khi chờ. nếu AI không đọc được quota thì không tự suy phần trăm; cần tín hiệu hệ thống/anh. conversation tiếp theo đọc STATUS/task/session log để làm tiếp khi quota đã hồi.

chạy `python -B -m unittest discover -s tests/ci -p "test_*.py" -v`, `python -B tests/ci/check_project.py` và `python -B research/documentation/validate_docs.py`. đây là kiểm tra kế hoạch/tài liệu; test ứng dụng làm theo [test matrix](../tests/test-matrix.json), không thay bằng các lệnh này.

state có thể thêm task/mốc mới; giữ ID cũ, ghi lý do và phụ thuộc. mẫu cập nhật phạm vi nằm trong [roadmap](../docs/08_MILESTONES.md). không ghi token, cookie, mật khẩu hoặc dữ liệu tài khoản cá nhân vào progress.
