# LatestEventSchool

bảng tin công khai cho sinh viên khoa CNTT SGU: gom thông báo trường/khoa, xếp ngày đăng mới → cũ và dẫn về bài gốc. v1 chưa có đăng nhập, Admin UI hay AI.

## bắt đầu ở đây

- **AI tham gia dự án:** đọc [AGENTS.md](AGENTS.md) trước; vai trò là kỹ sư cộng tác ngang hàng, phản biện có căn cứ và đề xuất cải thiện, không mặc định đồng ý với chủ dự án.

- **tiếp tục từ conversation trước:** [progress/STATUS.md](progress/STATUS.md).
- **lộ trình từng phần:** [M00–M09](docs/08_MILESTONES.md), [nơi viết test](tests/README.md).
- **test theo từng milestone:** [test/M00–M09](test/README.md); **xem UI local:** [hướng dẫn preview](ops/local/README.md).

- **nắm ý tưởng nhanh:** [idea/README.md](idea/README.md).
- **đọc để triển khai dự án:** [hồ sơ chính](docs/README.md).
- **ba tài liệu mới từ câu trả lời của anh:** [ý tưởng cập nhật](idea/01_PROJECT_IDEA.md), [tech stack](docs/03_TECHNICAL_PLAN.md), [sơ đồ/cây thư mục](docs/07_ARCHITECTURE.md).
- **xem workflow vừa chốt:** [workflow chung](docs/02_WORKFLOW.md).
- **biết phải làm gì tiếp:** [checklist](docs/05_IMPLEMENTATION_CHECKLIST.md) và [quyết định/phần còn mở](docs/06_DECISIONS.md).

## thư mục có vai trò gì?

| thư mục | dùng để |
| --- | --- |
| `idea/` | bản ngắn về mục tiêu, thiết kế và hướng làm |
| `docs/` | đặc tả hiện hành, workflow, kỹ thuật, vận hành, quyết định và checklist |
| `docs/archive/` | phân tích cũ, chỉ tra cứu lịch sử |
| `progress/` | task/milestone, bằng chứng và checkpoint tiếp tục |
| `frontend/`, `backend/`, `crawler/`, `ops/`, `contracts/` | UI foundation, API/schema/import, adapter nguồn và cấu hình; tiến độ thật theo STATUS |
| `tests/` | kiểm thử liên phần/CI và registry suite; unit Java/FE ở module |
| `.github/` | workflow kiểm tra cấu trúc + build/test ứng dụng; CD ở M08 |
| `tools/` | mã thử nghiệm và hướng dẫn chạy đúng với mã hiện tại |
| `experiments/` | dữ liệu lấy thật, bản xem và báo cáo kiểm chứng |
| `research/` | khảo sát nguồn/repo, kiểm tra an toàn và bằng chứng nghiên cứu |

## trạng thái hiện tại

M01 đã có React/TypeScript/Vite, Spring Boot health API và Maven reactor backend → crawler build/test local đạt. [chạy local và CI](ops/local/README.md), [trạng thái/bằng chứng](progress/STATUS.md). repo: [LastestEventSchool](https://github.com/hungtintran89-code/LastestEventSchool); kết quả GitHub Actions được ghi riêng với kết quả local tại progress.

M02/M03 đã có PostgreSQL/Flyway/JPA, import CLI và REST bảng tin được test thật; đã review/sửa lỗi trước M04 tại [báo cáo M00–M03](docs/09_REVIEW_M00_M03.md). M04 có parser/adapter Java và mẫu nguồn riêng ở `experiments/m04/`; kết quả/gate từng nguồn theo [STATUS](progress/STATUS.md), không suy test offline thành độ bao phủ Facebook.

chưa có lịch hourly/đọc bù DB M05, UI bảng tin Stitch M06, Telegram M07 hoặc deploy M08. **5 bài là nhóm kiểm tra, kho giữ toàn bộ bài thu được**, không giới hạn lịch sử bằng 5. Python cũ giữ nguyên làm baseline; dữ liệu adapter M04 chưa tự nhập vào DB hoặc xuất bản web.

**xem kết quả mới:** [mẫu 4 nguồn Java](experiments/m04/latest_posts.md), [báo cáo M04](docs/10_M04_COLLECTORS.md). baseline cũ: [mẫu Python](experiments/facebook_latest_posts.md), [hướng dẫn cũ](tools/facebook_collector/README.md), [kiểm chứng cũ](experiments/facebook_validation_report.json).
