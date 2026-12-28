# LatestEventSchool

bảng tin công khai cho sinh viên khoa CNTT SGU: gom thông báo trường/khoa, xếp ngày đăng mới → cũ và dẫn về bài gốc. v1 chưa có đăng nhập, Admin UI hay AI.

## bắt đầu ở đây

- **tiếp tục từ conversation trước:** [progress/STATUS.md](progress/STATUS.md).
- **lộ trình từng phần:** [M00–M09](docs/08_MILESTONES.md), [nơi viết test](tests/README.md).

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
| `frontend/`, `backend/`, `crawler/`, `ops/`, `contracts/` | React/Java foundation và cấu hình; contract/schema/adapter ở milestone sau |
| `tests/` | kiểm thử liên phần/CI và registry suite; unit Java/FE ở module |
| `.github/` | workflow kiểm tra cấu trúc + build/test ứng dụng; CD ở M08 |
| `tools/` | mã thử nghiệm và hướng dẫn chạy đúng với mã hiện tại |
| `experiments/` | dữ liệu lấy thật, bản xem và báo cáo kiểm chứng |
| `research/` | khảo sát nguồn/repo, kiểm tra an toàn và bằng chứng nghiên cứu |

## trạng thái hiện tại

M01 đã có React/TypeScript/Vite, Spring Boot health API và Maven reactor backend → crawler build/test local đạt. [chạy local và CI](ops/local/README.md), [trạng thái/bằng chứng](progress/STATUS.md). repo: [LastestEventSchool](https://github.com/hungtintran89-code/LastestEventSchool); kết quả GitHub Actions được ghi riêng với kết quả local tại progress.

đã có collector Facebook thử nghiệm riêng xuất JSON/Markdown. chưa có DB, REST bảng tin, adapter Java, lịch hourly, Telegram hoặc deploy. mục tiêu **5 bài là nhóm kiểm tra, kho giữ toàn bộ bài thu được**, có đọc bù; collector Python hiện tại còn phải sửa/port để khớp mục tiêu này. không đổi baseline đó trong M01. mọi buổi bàn tiếp cập nhật vào tài liệu chủ đề và sổ quyết định.

**xem kết quả hiện có:** [bản đọc dữ liệu](experiments/facebook_latest_posts.md), [hướng dẫn công cụ](tools/facebook_collector/README.md), [báo cáo kiểm chứng](experiments/facebook_validation_report.json).
