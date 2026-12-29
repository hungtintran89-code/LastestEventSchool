# 08 — lộ trình xây từng phần

**kế hoạch hiện hành:** 10 milestone M00–M09, ban đầu mỗi mốc 4 task; follow-up có ID riêng được bổ sung khi cần (ví dụ M03-T05 — review theo yêu cầu anh). trạng thái thực tế duy nhất ở [progress/STATUS](../progress/STATUS.md); chi tiết task trong [state.json](../progress/state.json). đây không phải cam kết tất cả tính năng đã code.

## cây đang có và phần sẽ scaffold

```text
LatestEventSchool/
├── frontend/          # React/Vite/TypeScript + unit/component tests M01
├── backend/           # Maven + Spring Boot health; DB/API nghiệp vụ ở M02/M03
├── crawler/           # Java parser/adapter M04; nguồn động mở rộng ở M05
├── contracts/         # vị trí openapi và fixtures; đóng contract ở M02
├── ops/               # toolchain/local helper; Compose/deploy ở M08
├── .github/           # project-checks + application-checks; CD ở M08
├── progress/          # trạng thái/bàn giao, cập nhật sau mỗi phiên
│   ├── state.json     # nguồn chính: milestone/task/status/evidence/blocker
│   ├── STATUS.md      # trang bắt đầu, sinh từ state
│   ├── milestones/    # phạm vi và gate từng M00–M09
│   ├── tasks/         # task đang/đã làm có ghi chú và bằng chứng
│   ├── templates/    # mẫu task
│   └── SESSION_LOG.md
├── tests/             # test xuyên hệ thống và CI; không thay Maven layout
│   ├── ci/            # kiểm tra plan/policy, chạy được hiện tại
│   ├── contract/      # API/adapter contract
│   ├── integration/   # scenario nhiều thành phần
│   ├── e2e/           # browser ↔ API
│   ├── ops/           # config/deploy/restore
│   ├── live/          # nguồn thật; không nằm trong PR gate
│   ├── fixtures/      # scenario sạch, không secret
│   ├── reports/       # đầu ra tạm, Git ignore
│   └── test-matrix.json
├── docs/ + idea/      # đặc tả và bản đọc nhanh
├── tools/             # Python collector hiện có, chưa bị thay thế
├── experiments/       # bằng chứng thí nghiệm cũ
├── research/          # nghiên cứu, code cách ly không đưa vào build app
├── code.html          # Stitch gốc: đọc như văn bản, không nhúng CDN vào app
└── screen.png         # ảnh thiết kế đã cung cấp
```

M01 hiện thực nền build/app; phần nghiệp vụ và Compose tiếp tục ở mốc tương ứng. giữ test FE ở `frontend/tests`, Java ở `*/src/test`, còn root `tests/` cho test liên phần và CI. không copy unit test sang root chỉ để lấp folder. cây package dự kiến xem [kiến trúc](07_ARCHITECTURE.md); kết quả thực tế luôn xem STATUS.

## milestone và phụ thuộc

| mốc | đầu ra xem được | phụ thuộc | góp ý phù hợp tại mốc |
| --- | --- | --- | --- |
| M00 | hồ sơ, folder, progress và kiểm tra cấu trúc | — | sửa phạm vi/đường đi trước khi code |
| M01 | FE/BE/library build được, health và CI thật | M00 | tooling/local/format; chưa thêm feature |
| M02 | schema + REST/adapter contract + fixture chuẩn | M01 | chốt thiếu ngày, paging, field, unique, outbox |
| M03 | import dữ liệu lặp an toàn + REST đọc thật | M02 | truy vấn, response/error, kiểm tra thứ tự |
| M04 | Java adapter/parser và đối chứng, website adapters | M02 | nguồn/budget/parser; giữ interface ổn định |
| M05 | nguồn động, sync nhóm 5/đọc bù/hourly/lock/Redis, admin auth/API quản lý | M03 + M04 | recovery/ngân sách và quyền ghi admin rõ ràng |
| M06 | UI Stitch nối API, chọn khoa, admin UI tối thiểu, responsive/e2e | M03 + M05 | màu/bố cục/trải nghiệm; không tự đổi API |
| M07 | CTA + Telegram outbox, retry, không spam lịch sử | M05 + M06 | template/đích gửi; phải có test/secret an toàn |
| M08 | stack máy đích, CD, health, backup/restore | M05 + M06 | topology và giới hạn tài nguyên; có thể demo khi Telegram tắt |
| M09 | đối chiếu nhiều ngày, nghiệm thu v1 | M07 + M08 | quyết định public, sửa thiếu sót theo chủ sở hữu |

```mermaid
flowchart LR
    M00 --> M01 --> M02
    M02 --> M03
    M02 --> M04
    M03 --> M05
    M04 --> M05
    M03 --> M06
    M05 --> M06
    M05 --> M07
    M06 --> M07
    M05 --> M08
    M06 --> M08
    M07 --> M09
    M08 --> M09
```

M03/M04 có thể làm độc lập sau M02. FE có thể dựng mock theo contract trước, nhưng M06 chỉ hoàn thành khi nối API đọc M03 và API admin được bảo vệ M05-T06 theo D-22. Ops có thể chuẩn bị local từ M01; deploy thật M08 không phải đợi có kênh Telegram, tính năng chưa cấu hình phải tắt rõ ràng.

**cập nhật D-22:** M03-T06 là follow-up API danh sách khoa/lọc theo khoa trên schema M02 hiện có. M05 bổ sung T05 cho nguồn/Page động (làm trước sync T01) và T06 cho admin auth/API quản lý khoa–nguồn; M06 bổ sung T05 cho UI admin sau M05-T06, còn bộ chọn khoa nằm trong T02. không đổi ID task cũ hoặc coi endpoint đọc là đã có quyền ghi admin. M04 vẫn giữ kết quả nghiệm thu nguồn ở thời điểm đó; không mở lại chỉ để đổi hồ sơ.

## workflow làm một milestone

đọc STATUS → kiểm tra phụ thuộc → nhận task và đổi state → hiện thực trong phạm vi → chạy test sở hữu và consumer bị ảnh hưởng → ghi bằng chứng → cập nhật quyết định/contract nếu có → đánh dấu task → render STATUS → kiểm tra cấu trúc → bàn giao bước tiếp theo.

mỗi mốc có demo và tiêu chí nhận tại [milestones](../progress/README.md). anh có thể góp ý từng mốc; không cần đợi xong toàn bộ. không tự thêm cổng duyệt thủ công cho mọi task đảo ngược được; thiếu quyền/chi phí/phạm vi mới thì giải thích cụ thể khi gặp.

## cách giảm ảnh hưởng chéo

1. **giao tiếp qua contract:** FE không đọc entity/DB, crawler không ghi DB, sender không nằm trong parser. fixture giúp kiểm thử độc lập.
2. **đổi tương thích trước:** field mới optional/version rõ; migration đã áp dụng không sửa lại, thêm migration mới. thay đổi phá contract phải có impact note và regression của consumers.
3. **feature flag:** nguồn chưa xác minh, Telegram chưa có đích, monitoring nặng chưa đủ RAM đều có thể tắt mà phần khác vẫn chạy. không dùng flag để giấu test đang lỗi.
4. **phân biệt done với bất biến:** được sửa mốc done bằng follow-up task `Mxx-T05...`, lưu lịch sử và mở lại nếu hồi quy. không hứa một thay đổi DB/API sẽ tuyệt đối không ảnh hưởng phần khác.
5. **impact map:** crawler → crawler + ingestion/BE; DB/REST → repository/API/contract/FE; UI → component/e2e; Ops → config/smoke/restore. đổi fixture chung phải chạy mọi consumer.
6. **ngân sách và nguồn thật là gate riêng:** máy tắt thì hourly không chạy; API Facebook cảnh báo thì test offline không chứng minh đủ bài. không chặn phát triển local vì chưa có domain/bot, nhưng chưa được ghi production đã sẵn sàng.

## cập nhật roadmap trong lúc làm

ghi yêu cầu mới, mốc sở hữu, consumer bị ảnh hưởng, contract/migration/test cần đổi và điều kiện nghiệm thu. thêm task ID mới trong state/milestone spec, giữ ID cũ. nếu cần tách mốc, thêm ID và dependency rồi kiểm tra DAG; không đánh số lại tất cả mốc đã bàn giao.

**điểm tiếp tục sau đợt tổ chức này:** M01-T01, pin toolchain và scaffold Maven. ghi nhận các thiếu đầu vào trong state; chưa cài dependency, build Java/FE, gửi Telegram hay deploy trong M00.
