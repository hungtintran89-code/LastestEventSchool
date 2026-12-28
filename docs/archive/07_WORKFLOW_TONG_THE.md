> **tài liệu lịch sử — không dùng làm đặc tả hiện hành.** xem [hồ sơ chính](../README.md). nội dung dưới giữ bối cảnh khảo sát/đề xuất trước đây; các quyết định mới có thể đã thay thế.

# Workflow tổng thể của dự án (Bản sườn v1)

**Mục đích:** tóm tắt nhanh quy trình triển khai và luồng hoạt động tổng quan của **bản sườn v1 siêu gọn** (1 trang web công khai duy nhất, không Đăng nhập, không Admin UI, không AI). *(Chi tiết kỹ thuật từng bước cào–xử lý–lưu–đẩy lên web nằm tại [08_WORKFLOW_HE_THONG.md](08_WORKFLOW_HE_THONG.md).)*

---

## 1. Luồng tổng quan của bản sườn v1

```mermaid
flowchart LR
    S["Nguồn web công khai SGU\n(Khoa CNTT · Phòng CTSV)"] --> C["Bộ thu thập chạy nền\n(Lấy tiêu đề · thời gian · link gốc\nChuẩn hóa & chống trùng URL)"]
    C --> D[("Cơ sở dữ liệu")]
    D --> W["1 Trang web công khai duy nhất\n(Không cần đăng nhập\nSắp xếp MỚI NHẤT → CŨ NHẤT)"]
    W --> U["Sinh viên bấm 1 link\nmở thẳng bài viết gốc"]
```

---

## 2. Lộ trình nâng cấp các phiên bản

| Phiên bản | Phạm vi chính | Ghi chú |
| --- | --- | --- |
| **v1 (Sườn hiển thị — hiện tại)** | 1 trang web công khai duy nhất · Danh sách mới → cũ + 1 link bài gốc · Bộ thu thập nguồn web chạy nền (`fit`, `ctsv`) | **0% Auth, 0% Admin UI, 0% AI**, chưa cầu kỳ UI |
| **v2 (Auth, Quản trị, Lọc & UI)** | Đăng ký/Đăng nhập & phân quyền · Khu quản trị (nguồn, thêm tay tin Facebook, sửa/ẩn tin) · Tìm kiếm/lọc cơ bản · Trau chuốt UI · Thêm nguồn `daotao`/`thongtindaotao` | Xây trên nền v1 đã chạy ổn định |
| **v3 (Gắn lớp AI nhận biết)** | AI phân loại chủ đề (`Đào tạo`, `SHCD/SHCH`, `Hoạt động`, `Học bổng`), gắn tín hiệu (`+ĐRL`, `share bài`, `Khẩn`), mô tả 1–2 dòng và gợi ý gom trùng | Dựa trên dữ liệu thật đã thu được |
| **v4 (Mở rộng quy mô)** | Mở thêm từng khoa (có CTV hỗ trợ nguồn), lưu bài theo tài khoản, kênh báo tin mới (Telegram / Web Push / Email) | Chỉ làm khi có nhu cầu kiểm chứng |

---

## 3. Bản đồ tài liệu trong dự án

| File | Vai trò |
| --- | --- |
| `README.md` | Mục lục tổng và bảng thuật ngữ |
| `Y_TUONG_DU_AN.md` | Mô tả đầy đủ ý tưởng bản sườn v1 và phần để lại sau |
| `docs/00_TOM_TAT_Y_TUONG.md` | Bản tóm tắt 1 trang để đọc nhanh |
| `docs/01_DANH_GIA_KHA_THI.md` | Đánh giá khả thi FE/BE/Ops, rủi ro và điều kiện lên v2 |
| `docs/02_TRAI_NGHIEM_VA_WORKFLOW.md` | Giao diện 1 trang v1, trải nghiệm sinh viên và xử lý lỗi |
| `docs/03_PHAM_VI_MVP.md` | Ranh giới v1 vs v2/v3/v4, quy tắc hiển thị & nghiệm thu v1 |
| `docs/04_KHAO_SAT_NGUON.md` | Kết quả kiểm tra thực tế các nguồn SGU |
| `docs/05_KIEM_CHUNG_VA_RA_MAT.md` | Kế hoạch thử bản sườn v1 và chỉ số đo gọn |
| `docs/06_VAN_HANH_VA_MO_RONG.md` | Nhịp vận hành nhẹ (< 30 phút/tuần) và lộ trình mở rộng |
| `docs/07_WORKFLOW_TONG_THE.md` | Tóm tắt tổng quan và bản đồ tài liệu |
| `docs/08_WORKFLOW_HE_THONG.md` | Sơ đồ chi tiết quy trình kỹ thuật bên trong hệ thống v1 |
