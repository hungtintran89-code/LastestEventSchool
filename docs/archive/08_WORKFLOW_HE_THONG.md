> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Workflow kỹ thuật và chức năng bên trong hệ thống (Bản sườn v1)

**Mục đích:** mô tả chi tiết luồng vận hành kỹ thuật bên trong hệ thống **bản sườn v1 siêu gọn** (**0% Đăng nhập, 0% Admin UI, 0% AI**): cào dữ liệu từ nguồn trường bằng cơ chế gì, xử lý và chống trùng ra sao, lưu vào những bảng nào, và đẩy lên 1 trang web công khai hiển thị như thế nào.

---

## 1. Tổng quan luồng chạy toàn hệ thống (End-to-End v1)

```mermaid
flowchart LR
    subgraph SRC["1. Nguồn web công khai SGU"]
        W1["Web Khoa CNTT\n(fit.sgu.edu.vn)"]
        W2["Web Phòng CTSV\n(ctsv.sgu.edu.vn)"]
    end

    subgraph ING["2. Tầng Thu thập & Xử lý (Crawler Worker)"]
        CRON["Bộ lập lịch định kỳ\n(Cron / Scheduler)"]
        FETCH["Gửi HTTP Request\n(có Timeout + Retry)"]
        PARSE["Bóc tách HTML\n(Adapter riêng từng nguồn)"]
        CLEAN["Làm sạch + Chuẩn hóa URL\n+ Chống trùng lặp"]
    end

    subgraph CORE["3. Tầng Lưu trữ & Backend API"]
        DB[("Cơ sở dữ liệu (3 bảng lõi)\nsources · announcements · crawl_logs")]
        API["Backend REST API công khai\nGET /api/announcements\nGET /api/status"]
    end

    subgraph WEB["4. Giao diện Web (1 trang công khai duy nhất)"]
        FE["Bảng tin thông báo\n(Vào xem ngay · Mới nhất → Cũ nhất\nPhân trang · 1 link mở bài gốc)"]
    end

    CRON --> FETCH
    W1 --> FETCH
    W2 --> FETCH
    FETCH --> PARSE --> CLEAN --> DB
    FE <-->|JSON phân trang| API
    API <--> DB
```

---

## 2. Luồng Cào dữ liệu → Xử lý → Lưu DB (Ingestion Pipeline)

```mermaid
flowchart TD
    T1["1. Kích hoạt định kỳ (Cron / Scheduler)\nVD: mỗi 15–30 phút chạy 1 lần"] --> T2["2. Đọc danh sách nguồn đang bật\ntừ bảng sources (is_active = true)"]
    T2 --> T3["3. Chạy độc lập từng Adapter nguồn\n(fit_adapter, ctsv_adapter)"]
    T3 --> T4["4. Tải trang bằng HTTP Client\n(Gắn User-Agent, Timeout ~10s, Retry 1–2 lần)"]
    T4 --> T5{"HTTP 200 OK?"}
    T5 -->|Lỗi / Timeout| ERR["Ghi lỗi vào bảng crawl_logs\nCập nhật trạng thái nguồn = 'ERROR'\n(KHÔNG dừng nguồn còn lại)"]
    T5 -->|OK| P1["5. Parse HTML theo CSS Selector riêng của từng nguồn\nLấy: Tiêu đề · Link gốc · Ngày đăng (nếu có)"]
    P1 --> P2["6. Làm sạch & Chuẩn hóa (Normalize)\n- Cắt khoảng trắng thừa, bỏ ký tự lỗi ở tiêu đề\n- Ghép link tương đối thành URL đầy đủ (https://...)\n- Chuẩn hóa URL (bỏ tham số thừa / dấu '/' cuối)\n- Chuẩn hóa ngày đăng về múi giờ VN (+07:00)\n  (nếu nguồn không ghi ngày như CTSV → dùng thời điểm quét)"]
    P2 --> P3["7. Tạo khóa chống trùng\n(UNIQUE KEY từ URL đã chuẩn hóa)"]
    P3 --> P4{"URL đã có trong bảng\nannouncements?"}
    P4 -->|Đã có| SKIP["Bỏ qua (không insert trùng)"]
    P4 -->|Chưa có| INS["8. INSERT bản ghi mới vào DB\n(is_visible = true, sort_time = mốc thời gian chuẩn)"]
    INS --> LOG["9. Ghi kết quả vào bảng crawl_logs\n(số tin quét được, số tin mới, thời gian chạy)"]
```

**Cơ chế cụ thể cho 2 nguồn v1:**
- **`fit.sgu.edu.vn`:** HTTP GET trang danh sách thông báo (hoặc RSS/WP-JSON nếu xác minh mở sẵn) → trích tiêu đề + `href` + ngày đăng → chuẩn hóa → Insert nếu URL chưa tồn tại.
- **`ctsv.sgu.edu.vn`:** HTTP GET trang chủ → HTML Parser lấy các thẻ liên kết trỏ sang `.pdf` (VD: `data/tbc/tbc41.pdf`) → ghép thành URL đầy đủ `https://ctsv.sgu.edu.vn/data/tbc/tbc41.pdf` → vì danh sách link không ghi ngày đăng chuẩn nên giữ đúng thứ tự trên trang gốc khi quét lần đầu và gắn `sort_time = thời điểm phát hiện` → Insert nếu URL chưa tồn tại *(không tải/đọc nội dung PDF ở v1)*.

---

## 3. Luồng Đẩy dữ liệu từ DB lên 1 trang web hiển thị (Feed Delivery Flow)

Ở v1 dùng cơ chế **Pull qua REST API công khai có phân trang** (không cần Auth Middleware, không cần WebSocket realtime):

```mermaid
flowchart LR
    A["Sinh viên mở / tải lại trang web\nhoặc bấm sang trang tiếp theo"] --> B["FE gửi GET /api/announcements?page=1&limit=20"]
    B --> C["BE Query bảng announcements\nWHERE is_visible = true\nORDER BY sort_time DESC, id DESC\nLIMIT 20 OFFSET ..."]
    C --> D["Trả JSON gồm:\n- items: title, source_name, display_time, source_url\n- pagination: page, total_pages\n- last_updated_at (từ crawl_logs)"]
    D --> E["FE hiển thị danh sách\ntừ MỚI NHẤT → CŨ NHẤT"]
    E --> F["Sinh viên bấm vào mục tin\n→ Mở thẳng source_url trên tab mới"]
```

Khi Crawler vừa insert tin mới vào DB, lần tiếp theo sinh viên mở web hoặc tải lại trang là API tự động trả tin đó lên **đầu danh sách** nhờ `ORDER BY sort_time DESC`.

---

## 4. Điểm nối mở rộng sẵn sàng cho v2 và v3 (chưa code ở v1)

Thiết kế v1 tuy siêu gọn nhưng chừa sẵn các khớp nối sạch để nâng cấp mà không phải đập đi xây lại:
- **Gắn v2 (Auth + Admin UI + Tìm kiếm/Lọc):** thêm bảng `users`, thêm lớp `Auth Middleware` & `Role Guard`, mở nhóm endpoint `/api/auth/*` và `/api/admin/*` (thêm tay tin Facebook, quản lý nguồn), và thêm query parameter `?q=...&source=...` vào `GET /api/announcements`.
- **Gắn v3 (Lớp AI):** chen thêm bước `AI Classifier Worker` đọc các bản ghi mới chưa gắn nhãn trong `announcements` để điền thêm cột `category`, `signals` (`ĐRL`, `share bài`, `SHCD/SHCH`) và `short_hint` — không làm ảnh hưởng đến luồng cào gốc của v1.
