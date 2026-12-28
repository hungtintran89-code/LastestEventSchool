# frontend — React/TypeScript/Vite

React 19.3.1, TypeScript 6.0.3, Vite 8.4.6; Node/npm ghim tại root và `package.json`. M01 có màn hình nền, loading/error/retry và health API qua Vite proxy. không tạo thông báo giả để coi bảng tin đã hoàn thiện. M06 chuyển Stitch và nối feed REST. [lệnh chạy](../ops/local/README.md), [roadmap](../docs/08_MILESTONES.md).

`npm run check` chạy Prettier, ESLint, Vitest, TypeScript và production build. `npm ci --ignore-scripts` dùng lockfile đã rà. đơn vị/component test kiểm tra payload lỗi, HTTP lỗi, retry và hủy request khi unmount. CSS hiện là nền nhỏ; Tailwind/Query chưa cài vì thuộc UI/feed milestone sau.

`src/` chứa UI; unit/component ở `tests/unit/` và `tests/component/`. e2e xuyên FE/API đặt tại root `tests/e2e/`, tránh duy trì hai bộ e2e giống nhau. chưa đưa crawler, DB client hay bot token vào FE.
