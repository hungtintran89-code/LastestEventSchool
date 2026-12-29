# 03 — tech stack LatestEventSchool

**cập nhật 28/12/2026.** M01 đã hiện thực phần nền React/Java; trạng thái kiểm chứng ở [STATUS](../progress/STATUS.md). các thành phần DB/crawler/lịch/Telegram/deploy trong bảng dưới vẫn là kế hoạch tới milestone sở hữu. xem [ý tưởng](../idea/01_PROJECT_IDEA.md) và [mô hình/cây thư mục](07_ARCHITECTURE.md).

## 1. đầu vào của anh

| nhóm | đã ghi nhận |
| --- | --- |
| mục tiêu | web đơn giản, có chất portfolio, dùng thật ban đầu 1–2 người; có nút liên quan thông báo Telegram; làm nhiều giờ/ngày |
| FE/UI | React hoặc Next.js; giao diện đã gen từ Stitch, muốn tái sử dụng nếu phù hợp |
| BE | Java Spring Boot |
| tổ chức | tách FE, BE, crawler và Ops thành phần rõ ràng; em đề xuất một monorepo để đồng bộ thay đổi |
| DB | PostgreSQL + JPA + migration |
| crawler | ưu tiên chuyển Java nếu làm được, chấp nhận giữ Python nếu chưa đạt; dùng Redis; giao em chọn lịch |
| quy mô | phục vụ ít người trước, sau có thể mở công khai; chưa có con số tải lớn để thiết kế capacity |
| hạ tầng | đang cân nhắc Cloudflare/Nginx/server hoặc Render/Supabase/Vercel; **0đ tiền thuê dịch vụ** |
| quy trình | GitHub, đã học Docker Compose và CI/CD; muốn có pipeline sớm |
| chất lượng | có test, giám sát, cảnh báo và backup; tên công cụ cụ thể chưa được anh chỉ định |

đã có Stitch [code.html](../code.html) và [screen.png](../screen.png); đã đọc HTML như văn bản và xem ảnh. chưa có máy chủ sẵn có/cấu hình/khả năng bật liên tục, domain, Telegram channel/chat và nơi backup ngoài máy. các đầu vào triển khai này không chặn scaffold local; không đưa secret vào tài liệu.

## 2. stack em đề xuất

| tầng | chọn cho v1 | lý do/cách dùng |
| --- | --- | --- |
| FE | React + TypeScript + Vite | trang bảng tin/portfolio nhỏ, build ra file tĩnh, BE riêng rõ ràng |
| UI | Tailwind CSS 4, Lucide icons; component tự xây nhỏ | tái sử dụng bố cục/token Stitch; chỉ thêm shadcn/ui khi thực sự cần component phức tạp |
| dữ liệu FE | TanStack Query, native fetch | loading/error/cache phía trình duyệt; không cần Redux cho bảng tin hiện tại |
| BE | JDK 21 LTS, Spring Boot 4.2.x, Maven Wrapper | Spring MVC, validation, cấu hình theo môi trường; một ứng dụng Java chia module nghiệp vụ |
| API | REST `/api/v1`, OpenAPI bằng springdoc 3.x | FE chỉ cần danh sách, trạng thái nguồn, cấu hình công khai; GraphQL chưa giải quyết nhu cầu bổ sung |
| persistence | Spring Data JPA/Hibernate + PostgreSQL 17.x | unique/index/transaction ở DB; quản lý ngày đăng, nội dung, lịch sử và lượt chạy |
| migration | Flyway Community | SQL có phiên bản, `ddl-auto=validate`; migration là nơi đổi schema, không dùng Hibernate tự sửa production |
| crawler | Java HttpClient + Jackson theo BOM + Jsoup | module thu thập/parse riêng; giữ Python làm baseline đối chứng tới khi bản Java đạt |
| lịch | Spring `@Scheduled` + khóa advisory session PostgreSQL | quét nguồn đến hạn mỗi phút, mặc định cách một giờ sau lượt thành công; cùng kết nối giữ khóa và ghi sync |
| Redis | Jedis theo BOM, Redis ghim digest | cache JSON ngắn, lỗi thì đọc DB; không giữ kho bài, quyền admin hoặc trạng thái gửi tin |
| Telegram | Bot API qua HTTP, outbox trong PostgreSQL | chỉ BE giữ bot token; lưu yêu cầu gửi cùng transaction thêm bài để có thể gửi lại |
| runtime/Ops | Docker Compose + Nginx; Cloudflare khi public | tách cấu hình Ops, network/volume rõ; bước đầu một JVM cho API và lịch để giảm tài nguyên |
| CI/CD | GitHub Actions | PR kiểm tra, main build artifact/image, deploy theo môi trường khi máy đích đã sẵn sàng |
| test | JUnit/Mockito, Testcontainers, HTTP fixtures; Vitest/Testing Library, Playwright | test nghiệp vụ và tích hợp DB thật; live Facebook là kiểm chứng riêng, không chạy bằng secrets trên PR lạ |
| quan sát | Actuator/Micrometer, log có cấu trúc; Prometheus/Grafana profile tùy chọn | có health/job metrics từ đầu; chưa bật cả bộ quan sát trên máy chưa biết RAM |
| bảo trì | ESLint/Prettier, Spotless, Dependabot, Trivy | format, cập nhật phụ thuộc, rà image; xử lý phát hiện thật, không tắt kiểm tra cho xanh |

pin M01: Java target 21, Boot 4.2.1, Maven 3.9.16/Wrapper 3.4.0; React 19.3.1, Vite 8.4.6, TypeScript 6.0.3, Node 24.24.0/npm 11.21.3. nguồn chính xác ở [toolchains](../ops/toolchains.json), root `pom.xml` và `frontend/package-lock.json`; builder ghim image digest. TypeScript chọn bản tương thích peer range của bộ lint. Tailwind/Query/springdoc/JPA/Flyway/Redis chưa được thêm vào dependency M01. [lệnh local](../ops/local/README.md), [review](../research/m01/README.md).

phần chưa triển khai giữ baseline major/minor trong bảng, ghim patch và rà advisory/license khi thêm. không dùng tag `latest` cho deploy. JPA/Jackson/Flyway/driver theo BOM tương thích; Flyway cần cả module PostgreSQL và JDBC driver. [Spring Boot](https://spring.io/projects/spring-boot/), [yêu cầu Java](https://docs.spring.io/spring-boot/system-requirements.html), [springdoc compatibility](https://springdoc.org/), [Flyway PostgreSQL](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database).

Node trong Docker tách khỏi host; không tự thay Node/Java toàn máy của anh. phiên bản mới phải qua peer compatibility, build/tests và review trước khi cập nhật pin. [React versions](https://react.dev/versions), [Node releases](https://nodejs.org/en/about/previous-releases), [Vite](https://vite.dev/guide/), [Tailwind + Vite](https://tailwindcss.com/docs/installation/using-vite).

### vì sao chưa chọn Next.js?

anh đã chọn BE Java riêng; UI hiện tại nhỏ, chưa yêu cầu SEO sâu hay trang chi tiết render server. React/Vite giúp v1 chỉ cần hosting tĩnh. nếu sau này cần SSR/SEO rõ ràng, có thể thay FE bằng Next.js mà giữ REST/DB/worker. Next.js cũng có static export nhưng các tính năng cần server không hoạt động trong chế độ đó. [tài liệu Next.js](https://nextjs.org/docs/app/getting-started/deploying).

### dùng thiết kế Stitch thế nào?

giữ thiết kế HTML/ảnh đã cung cấp làm đầu vào. HTML có Tailwind CDN/config inline, ảnh là bảng tin xanh hai cột và sidebar; M06 sẽ chuyển thành component và CSS build, sửa semantic/accessibility/responsive, thêm trạng thái và nối API. không coi HTML có sẵn là app React đã build hoặc toàn bộ scripts đã được rà production. xem [đầu vào thiết kế](../frontend/design/README.md); bổ sung CTA Telegram. D-22 bổ sung quản lý khoa/nguồn chỉ dành admin và lựa chọn khoa cho người dùng; cơ chế xác thực/phân quyền admin cần thiết kế trước khi triển khai. tài khoản sinh viên, CMS đầy đủ và AI chưa nằm trong phạm vi này.

## 3. ngân sách 0đ và các phương án hosting

**phương án chính có điều kiện:** tận dụng máy/server sẵn có chạy Compose, PostgreSQL, Redis, Java và Nginx; FE có thể ở cùng máy hoặc Cloudflare Pages. 0đ là không thuê dịch vụ mới, **không bao gồm điện, mạng, ổ đĩa hay domain**. máy dừng/ngủ/mất mạng thì crawler cũng dừng. chưa xác nhận anh có máy bật liên tục nên không hứa 24/7.

| lựa chọn | đánh giá cho dự án |
| --- | --- |
| Cloudflare Pages | hợp FE tĩnh, có subdomain `pages.dev`; Free có giới hạn build. không chạy JVM Java như server Compose. [giới hạn Pages](https://developers.cloudflare.com/pages/platform/limits/) |
| Cloudflare Tunnel | đường vào service trên máy sẵn có; không thay máy chủ. Quick Tunnel không cần domain nhưng URL tạm, chỉ phù hợp test. endpoint public ổn định cần giải quyết domain/tunnel và cấu hình thực tế. [Quick Tunnels](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/) |
| Render Free | dùng demo Java được nhưng web service ngủ sau 15 phút không có traffic, filesystem tạm; không chọn làm nơi duy nhất giữ DB/file hoặc bảo đảm job hourly. [Render Free](https://render.com/docs/free) |
| Supabase Free | phương án PostgreSQL managed nếu muốn chuyển DB; hiện 500MB DB, có thể pause khi ít hoạt động, không gồm automatic backup. phải tự backup và kiểm tra kết nối/pooling với JPA. [pricing](https://supabase.com/pricing), [project pausing](https://supabase.com/docs/guides/platform/free-project-pausing) |
| Vercel Hobby | có thể host FE cá nhân, chưa cần nếu đã dùng Pages. không thay Java worker luôn chạy; Hobby dành cho personal/non-commercial. [Hobby](https://vercel.com/docs/plans/hobby), [điều khoản](https://vercel.com/legal/terms) |

không triển khai đồng thời mọi nhà cung cấp. public demo không có máy sẵn có có thể dùng FE free + API Render + DB Supabase, chấp nhận cold start/giới hạn; lịch crawler vẫn cần nơi chạy độc lập. **chưa có phương án đã xác minh vừa 0đ thuê dịch vụ, vừa mọi thành phần luôn chạy, vừa không cần thiết bị sẵn có.**

## 4. chính sách dữ liệu và job

- giữ mọi bài hợp lệ đã lấy, metadata và phiên bản caption; không giới hạn DB ở 5 bài. PostgreSQL là nguồn chính, Redis hỏng thì API đọc DB.
- unique Facebook theo Page ID + post ID; website theo nguồn + ID/URL chuẩn. JPA update có kiểm tra; DB unique/transaction chống race.
- lịch mỗi giờ, chốt `K0` trước lượt; nhóm 5 dùng phát hiện/đọc bù, **không vứt bài thứ 6** do nguồn trả theo batch. không đánh dấu kiểm tra xong khi hết budget.
- M05 dùng TTL cache mặc định 30 giây, tối đa 60, invalidate sau commit; Redis không thay unique DB, outbox hoặc khóa nguồn. Jedis được chọn để kiểm soát timeout/fail-open rõ và tránh Redis trở thành health dependency bắt buộc. [Jedis](https://redis.io/docs/latest/develop/clients/jedis/).
- lịch Java chỉ hoạt động khi tiến trình sống. M05 chọn khóa session PostgreSQL thay đề xuất ShedLock ban đầu để mất khóa thì cùng kết nối ghi cũng mất; K0/checkpoint/spool xử lý đọc bù riêng. chi tiết và giới hạn ở [thiết kế M05](11_M05_IMPLEMENTATION.md), [Spring scheduling](https://docs.spring.io/spring-framework/reference/integration/scheduling.html).
- mặc định đề xuất: không tải ảnh/video/PDF; giữ link. raw snapshot thành công tối đa 7 ngày, lỗi đã làm sạch tối đa 14 ngày; log 7 ngày, xoay theo dung lượng. bài/phiên bản không tự xóa trong v1; chỉnh retention khi có số đo.
- `pg_dump` hằng ngày: đề xuất 7 bản ngày + 4 bản tuần nếu dung lượng cho phép; có đích ngoài máy và thử restore trước public. cùng ổ đĩa không đủ bảo vệ khi máy hỏng. nơi lưu ngoài máy còn thiếu đầu vào, không hứa đã có backup.

## 5. kiểm chứng chuyển Java và thứ tự làm

port HTTP/JSON sang Java là khả thi về phương pháp, **chưa phải bằng chứng lấy Facebook đầy đủ/ổn định hơn**. giữ nguyên collector Python đã rà soát; lấy fixtures/cases làm test đối chứng. bản Java phải qua parser/Relay/caption/cursor/an toàn mạng và test đọc bù/lưu bài dư. live chạy nhỏ trong môi trường cô lập sau review/scan; đạt mới đổi đường chạy. nếu chưa đạt thì giữ Python, chưa xóa bản đang dùng.

trình tự chi tiết đã được chia ở [M00–M09](08_MILESTONES.md): scaffold/CI → contract/schema → API và adapters có thể tách phần làm → sync/UI → Telegram/deploy → kiểm chứng thật. chưa thêm Kafka, Kubernetes, GraphQL hoặc CMS khi chưa có nhu cầu đo được.

**còn phải đóng trước code/deploy đầy đủ:** dependency lock/compatibility, schema/API, budget/catch-up, đầu vào server/domain/Telegram, nơi backup và đường CD. `T-*` được ánh xạ milestone trong checklist; đọc [STATUS](../progress/STATUS.md) khi tiếp tục conversation mới.
