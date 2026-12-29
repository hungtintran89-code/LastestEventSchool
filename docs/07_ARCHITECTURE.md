# 07 — mô hình thực hiện và cấu trúc dự án

**React/Java foundation M01 đã build/test local và GitHub CI trên main/PR; chưa deploy.** cây dưới thể hiện đích tổ chức mã; contract/schema/adapter/job/UI đầy đủ còn ở milestone sau. [lệnh local](../ops/local/README.md), [kết quả thực tế](../progress/STATUS.md), [roadmap](08_MILESTONES.md). lựa chọn công nghệ ở [tech stack](03_TECHNICAL_PLAN.md).

## 1. sơ đồ phần nào làm gì

```mermaid
flowchart TB
    U["sinh viên / 1–2 người dùng ban đầu"] --> FE["FE: React + Vite + Tailwind\nCloudflare Pages hoặc Nginx"]
    FE -->|"GET REST qua HTTPS"| EDGE["Cloudflare / đường public\nphụ thuộc domain và nơi chạy"]
    subgraph HOST["máy/server sẵn có — Docker Compose; phải được bật"]
        EDGE --> NG["Nginx\nchỉ public route được phép"]
        subgraph JVM["BE Spring Boot — một JVM ban đầu"]
            API["REST API: danh sách / nguồn / cấu hình công khai"]
            JOB["scheduler + ingestion\nkiểm tra mỗi giờ, đọc bù"]
            CR["module crawler Java\nHTTP, parser, adapter nguồn"]
            NT["outbox dispatcher\ngửi Telegram, retry có giới hạn"]
            JOB --> CR
        end
        NG --> API
        API --> DB[("PostgreSQL\nbài + phiên bản + job + outbox + khóa")]
        API --> R[("Redis cache\ncó thể dựng lại")]
        JOB --> DB
        NT --> DB
        DB --> BK["backup / restore\nphải có bản ngoài máy"]
    end
    CR --> SRC["Facebook / website SGU công khai"]
    NT --> TG["Telegram Bot API → kênh nhận tin"]
    FE -->|"nút Nhận tin: mở link kênh"| TG
```

Cloudflare là đường vào/CDN, không phải máy chạy JVM. PostgreSQL/Redis không mở public. Nginx không bắt buộc nếu một provider đã đảm nhận ingress, nhưng giữ cấu hình riêng cho hướng tự host anh muốn.

### bản đồ trách nhiệm

| phần | chịu trách nhiệm | không làm |
| --- | --- | --- |
| FE | render, phân trang, trạng thái, mở bài gốc/link Telegram | không giữ bot token, không tự crawl Facebook, không truy cập DB trực tiếp |
| REST API | validation truy vấn, DTO công khai, đọc DB/cache | không chạy một lượt crawl ngay trong request sinh viên |
| ingestion/job | lịch, `K0`, chống trùng, đọc bù, transaction, tạo outbox | không coi Redis là kho bài chính |
| crawler library | tải/giải mã/chuẩn hóa bản ghi và tình trạng nguồn | không tự ghi DB, gửi Telegram hoặc chứa quy tắc UI |
| PostgreSQL | dữ liệu bền, unique, phiên bản, checkpoint/run, outbox và khóa | không chứa bot token trong bảng cấu hình công khai |
| Redis | cache ngắn hạn, hỗ trợ tối ưu | không quyết định duy nhất bài đã đăng/gửi; Redis mất không làm mất lịch sử |
| Ops | Compose/network/secret/deploy/backup/log/monitoring | không trộn file hạ tầng vào component FE |

## 2. cây thư mục đề xuất

```text
LatestEventSchool/
├── frontend/                          # ứng dụng React tách riêng
│   ├── package.json                   # npm + package-lock.json, toolchain pin cụ thể
│   ├── src/
│   │   ├── app/                       # bootstrap, providers, styles/theme
│   │   ├── features/announcements/     # feed, paging, trạng thái dữ liệu
│   │   ├── features/telegram/          # CTA/link công khai, không có bot token
│   │   ├── components/                # component giao diện dùng chung
│   │   └── lib/api/                    # fetch client + types từ OpenAPI
│   └── tests/                         # unit/component; e2e liên phần ở root tests/e2e
├── pom.xml                            # Maven parent, modules backend + crawler
├── backend/                           # Spring Boot executable (mô hình 3 lớp chuẩn)
│   ├── pom.xml
│   └── src/
│       ├── main/java/vn/sgunotice/
│       │   ├── Application.java
│       │   ├── controller/            # tầng 1: REST API controllers (M03)
│       │   ├── service/               # tầng 2: nghiệp vụ đọc feed, import, sync, outbox (M03–M07)
│       │   ├── repository/            # tầng 3: Spring Data JPA repositories
│       │   ├── entity/                # JPA entities (chỉ dùng giữa service <-> repository)
│       │   ├── dto/                   # public API DTOs (chỉ dùng giữa controller <-> service)
│       │   └── config/                # cấu hình Spring/DB/cache/security/CORS khi cần (M03–M05)
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── application-foundation.yml
│       │   ├── application-data.yml
│       │   ├── application-local.yml
│       │   ├── application-prod.yml
│       │   └── db/migration/          # Flyway SQL; chủ sở hữu schema duy nhất
│       └── test/                      # JUnit, DB integration, HTTP fixtures
├── crawler/                           # Java library, chưa là service riêng
│   ├── pom.xml
│   └── src/
│       ├── main/java/vn/sgunotice/crawler/
│       │   ├── spi/                   # SourceAdapter, request/result contract
│       │   ├── facebook/              # public protocol + Relay parser
│       │   ├── website/               # fit, ctsv adapters
│       │   ├── transport/             # timeout/allowlist/response budget
│       │   └── model/                 # SourcePost, PageCursor, Warning
│       └── test/                      # parser/pagination/network guard cases
├── contracts/
│   ├── openapi/                       # hợp đồng REST xuất từ BE, kiểm tra drift
│   └── fixtures/                      # mẫu đã làm sạch, không cookie/token
├── ops/
│   ├── compose/                       # base + local/prod overrides
│   ├── docker/                        # Dockerfiles, image pin/digest
│   ├── nginx/                         # ingress rules
│   ├── cloudflare/                    # cấu hình mẫu, không lưu token tunnel
│   ├── monitoring/                    # Prometheus/Grafana profile tùy chọn
│   ├── backup/                        # dump/restore/retention scripts
│   └── deploy/                        # health checks, rollout/rollback
├── .github/
│   ├── workflows/                     # project-checks hiện có; app CI M01, deploy M08
│   └── dependabot.yml
├── progress/                          # state/STATUS, milestone/task, lịch sử bàn giao
├── tests/                             # contract/integration/e2e/ops/live/ci, test matrix
├── docs/                              # đặc tả, stack, workflow, runbook, quyết định
├── idea/                              # bản đọc nhanh + thiết kế Stitch
├── tools/                             # collector Python hiện có, giữ baseline
├── experiments/                       # dữ liệu/báo cáo thí nghiệm hiện có
└── research/                          # nghiên cứu/an toàn; không đưa repo cách ly vào image
```

backend tổ chức theo **mô hình 3 lớp Java Spring Boot chuẩn** (`controller → service → repository`, tách `dto` cho ranh giới API và `entity` cho ranh giới DB) để dễ đọc, dễ bảo trì và không lồng package phức tạp. Maven dependency: **backend → crawler**, crawler không import backend. FE chỉ phụ thuộc REST contract. tách folder không bắt buộc nhiều repo hoặc microservice.

## 3. luồng tin mới và Telegram

```mermaid
flowchart LR
    J["hourly / recovery"] --> C["crawler: bản ghi hợp lệ + warnings"]
    C --> I["ingestion: so K0 / đọc bù / upsert"]
    I --> TX["transaction PostgreSQL\nlưu bài + yêu cầu gửi mới"]
    TX --> F["REST → FE xem tin"]
    TX --> O["outbox pending"]
    O --> D["dispatcher có claim/lease"]
    D --> T["Telegram"]
    T --> S["ghi message_id / sent hoặc lỗi"]
```

- nút Telegram đề xuất mở kênh chung để người dùng tự tham gia. nếu anh muốn nút “gửi tin thử”, đặt thao tác đó trong công cụ Ops được bảo vệ; không tạo endpoint gửi hàng loạt cho khách chưa xác thực.
- các bảng logic dự kiến: `sources`, `announcements`, `announcement_revisions`, `crawl_runs`, `source_checkpoints`, `notification_outbox`, `shedlock`. schema/index cụ thể còn thuộc `T-02`.
- unique bài theo nguồn + định danh ngoài; unique sự kiện outbox theo bài + loại sự kiện + đích nhận. khi import lịch sử/lần chạy đầu, không tự bắn toàn bộ bài cũ; mốc bật thông báo phải được ghi rõ.
- outbox ở PostgreSQL, không dùng Redis Pub/Sub làm nơi duy nhất giữ tin cần gửi. dispatcher có retry/backoff, phân biệt lỗi vĩnh viễn, không đánh dấu sent trước phản hồi thành công.
- Telegram không được coi như một transaction chung với DB. nếu gửi thành công nhưng mất phản hồi, có thể phát sinh trạng thái không chắc/nhân đôi khi thử lại; không hứa exactly-once. phải ghi trạng thái để xử lý, giữ message ID khi có.
- nguồn gửi chỉ là bài hợp lệ theo phạm vi công khai; cảnh báo kỹ thuật đi vào chat Ops riêng, không đưa stack trace vào kênh sinh viên. giữ bot token trong secret và che token khỏi URL/log. đây là thiết kế dùng [Telegram Bot API](https://core.telegram.org/bots/api), chưa tạo bot/kênh/gửi tin.

## 4. CI/CD làm sớm thế nào?

```mermaid
flowchart LR
    PR["pull request"] --> CI["format + test + build + scan"]
    CI --> M["merge theo policy repo"]
    M --> B["main: build artifact/image, tag commit SHA"]
    B --> DEP["deploy máy đích đã cấu hình"]
    DEP --> H["migrate tương thích + health/smoke"]
    H --> R["ghi nhận bản deploy / rollback app nếu cần"]
```

1. tạo scaffold tối thiểu rồi CI thật cho FE, Maven và test DB; thay đổi `crawler/` phải kiểm tra cả backend phụ thuộc, thay đổi docs chạy validator. không tạo pipeline xanh bằng cách bỏ qua phần chưa build.
2. main chỉ phát hành artifact/image đã qua kiểm tra. Actions pin phiên bản/commit, secrets chỉ cấp cho job cần; PR không tin cậy không nhận secret hoặc chạy trên máy deploy của anh.
3. CD ưu tiên GitHub-hosted runner qua SSH tới máy đích nếu có đường kết nối an toàn. nếu máy nhà không có inbound, có thể dùng runner deploy riêng **chỉ cho code/workflow tin cậy**, tách khỏi runner PR; chưa xác nhận đường kết nối nên chưa hứa CD hoạt động.
4. CI/CD tự test/build/deploy; **auto-merge PR là cấu hình khác**, chỉ bật khi policy/check bắt buộc đã có và repo hỗ trợ. không tự merge mọi PR/Dependabot major update.
5. migrate Flyway có backup trước thay đổi rủi ro; dùng thay đổi tương thích ngược. quay lại image không tự đảo ngược migration phá dữ liệu. rollback schema phải có kế hoạch riêng.

standard hosted runner cho repo public và self-hosted runner có điều kiện tính phí khác private quota; artifact/cache cũng có giới hạn. phải kiểm tra budget tài khoản và đặt giới hạn để giữ mục tiêu 0đ. [GitHub Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions).

## 5. mở rộng sau này

| khi thực sự cần | thay đổi |
| --- | --- |
| API tăng tải, job ảnh hưởng response | tách worker executable từ module ingestion; API và worker dùng chung contract/DB, chỉ worker bật lịch |
| một máy không đủ | chuyển Compose sang VPS/máy lớn hơn trước; managed DB là lựa chọn sau khi có ngân sách |
| nguồn/khoa tăng | thêm cấu hình/adapter và scope khoa; tăng worker có kiểm soát với khóa theo nguồn |
| SEO/trang nội dung phía server trở thành yêu cầu | thay FE bằng Next.js; REST/DB không phải viết lại |
| hàng đợi nhiều tác vụ độc lập | đánh giá queue broker; outbox/event contract làm điểm nối, chưa cần Kafka cho 1–2 người |

public cho nhiều người không đồng nghĩa tự động chịu mọi lượng truy cập. đo memory, query, job lag, cache hit và chi phí trước khi nâng cấp.

## 6. điều kiện triển khai còn thiếu

đã có Stitch [HTML](../code.html)/[ảnh](../screen.png), chưa chuyển UI đầy đủ ở M06; React M01 là màn hình nền + health. repo private và CI đã kiểm chứng; còn máy chạy/cấu hình/thời gian bật, domain/URL API ổn định, bot/kênh và đích nhận, nơi backup ngoài máy và đường CD. chưa cần dán secret vào chat. kết quả local/GitHub được tách tại progress; Compose/deploy và port collector vẫn theo milestone tương ứng.
