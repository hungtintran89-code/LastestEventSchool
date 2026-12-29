# frontend — React/TypeScript/Vite

React 19.3.1, TypeScript 6.0.3, Vite 8.4.6; Node/npm ghim tại root và `package.json`. không thêm thư viện runtime ngoài React, không dùng Tailwind/Google Fonts/Material Symbols CDN ở runtime (CSP giữ nguyên `default-src 'self'`). [lệnh chạy](../ops/local/README.md), [roadmap](../docs/08_MILESTONES.md).

## tính năng hiện có (M06)

- **bảng tin công khai (`/`):** tái hiện hệ màu/bố cục Stitch (`#0369A1`, `#F0F9FF`, `#1E3A8A`, `#BAE6FD`) bằng CSS thuần và icon SVG nội tuyến; lưới 2 cột (desktop) / 1 cột (mobile) kèm cột phải trạng thái nguồn, thẻ Telegram (`Chưa kích hoạt` khi `telegramEnabled=false`) và hộp thoại **Góp ý nâng cấp** (`POST /api/v1/feedback`).
- **chọn khoa linh hoạt (D-25):** lần đầu mặc định **Toàn trường + Khoa Công nghệ Thông tin** (`sgu-cntt`); mở bảng chọn cho phép tích nhiều khoa cùng lúc (`facultyIds=...`) hoặc bỏ tích hết để xem **Chỉ Toàn trường** (`commonOnly=true`), lưu lại trong `localStorage` và reset cursor khi đổi phạm vi.
- **trung thực dữ liệu nguồn:** hiển thị giờ Việt Nam (`Asia/Ho_Chi_Minh`); bài `publicationPrecision=DAY` chỉ hiện ngày (không bịa `00:00`), bài `FIRST_SEEN`/`UNKNOWN` ghi nhãn `Phát hiện ...`, bài `NO_CAPTION`/`UNAVAILABLE` hiện nhãn trung tính; mọi liên kết ngoài kiểm tra `https://` và mở tab mới (`rel="noopener noreferrer"`).
- **giao diện quản trị ẩn (`/admin`):** tách bundle riêng bằng `React.lazy`, **không có bất kỳ liên kết hay nhắc tới `/admin` nào trên giao diện sinh viên**. chỉ truy cập khi gõ trực tiếp `/admin`; xác thực session + CSRF, quản lý Khoa, Nguồn tin (xem trước/tạo/kiểm chứng/bật-tắt/đồng bộ/lịch sử & checkpoint) và Góp ý người dùng (render văn bản thuần chống XSS).

## kiểm tra

`npm run check` (hoặc `python -B ops/local/foundation.py frontend-check`) chạy Prettier, ESLint (`--max-warnings 0`), Vitest (unit + component), TypeScript và production build (`frontend/dist/`). E2E trình duyệt Chromium thật đặt tại root [tests/e2e/](../tests/e2e/README.md).
