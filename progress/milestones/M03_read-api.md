# M03 — kho dữ liệu, import và API đọc

**trạng thái/task thực tế:** xem [STATUS](../STATUS.md) và [state.json](../state.json); file này mô tả phạm vi, không dùng checkbox để tạo trạng thái trùng lặp.

## phụ thuộc và phạm vi

phụ thuộc: [M02](M02_contracts-data.md).

backend announcement/source/query, Redis chưa bắt buộc; dữ liệu nhập từ mẫu/kho hiện có.

## task

- **M03-T01:** làm import có dry-run và upsert an toàn, giữ lịch sử.
- **M03-T02:** triển khai REST feed/status/public-config theo contract.
- **M03-T03:** test thứ tự, phân trang, nhập lại và lỗi dữ liệu.
- **M03-T04:** xuất OpenAPI, fixtures API và mẫu chạy cho FE.

## demo / điều kiện hoàn thành

import kho JSON lặp lại không trùng; API trả danh sách đúng ngày/phân trang và trạng thái nguồn, không cần live crawler.

mọi task phải có bằng chứng thật và test liên quan. tạo folder/tài liệu chưa đủ coi tính năng đã hoàn thành. khi thiếu đầu vào, ghi blocked, không giả giá trị hoặc bỏ qua kiểm tra.

## kiểm chứng bắt buộc

backend integration, HTTP API, import idempotence, không lộ raw/secret, cache chưa là dependency.

xem [test matrix](../../tests/test-matrix.json) và [hướng dẫn test](../../tests/README.md). suite chưa hiện thực phải được chuyển sang active và có lệnh chạy thật khi hoàn thành milestone sở hữu.

## phần có thể góp ý / thay đổi

follow-up **M03-T05**: anh yêu cầu rà đa khía cạnh/pentest local M00–M03, vá lỗi xác minh được trước M04. trạng thái/evidence theo state; giữ lịch sử T01–T04 đã nghiệm thu.

follow-up **M03-T06** theo D-22: thêm public catalog khoa, lọc feed/source status theo khoa gồm nguồn chung + nguồn được gắn khoa; scope cursor theo khoa và nguồn, giữ request cũ tương thích. reuse schema M02; chưa mở API ghi/admin login/UI. kiểm chứng contract, phân trang, nguồn chung/khoa khác, lỗi đầu vào và route chỉ đọc trên DB thật trước khi đóng.

giữ API/DTO v1; tối ưu truy vấn nội bộ không đổi schema hoặc response âm thầm.

thay đổi ảnh hưởng phần khác phải ghi impact theo [quy tắc roadmap](../../docs/08_MILESTONES.md), cập nhật hợp đồng/test và thêm task follow-up có ID mới nếu cần. không sửa lại file migration đã áp dụng hoặc xóa lịch sử milestone đã done.

