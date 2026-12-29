# M04 — kịch bản kiểm thử

đã thực thi theo bằng chứng [M04](../../progress/evidence/M04-validation.json). các test bổ sung viết cạnh suite sở hữu; không nhân bản test chỉ để đổi số đếm.

| mã | kiểm tra | kết quả mong đợi | thực tế / bằng chứng |
| --- | --- | --- | --- |
| M04-C01 | caption/link/date/Relay | khớp Python baseline; caption muộn/share/media giữ đúng | pass `FacebookParserTest` 11 + `FacebookAdapterTest` 5; 10 caption/date live khớp archive |
| M04-C02 | batch dư và cursor | nhận 6 trả 6, cursor gắn nguồn, không nhầm shared story thành bài riêng | pass contract/adapter; live 6 bài/Page, JSON giữ đủ 49 mục/4 nguồn |
| M04-C03 | lỗi/challenge/budget | lỗi không thành feed rỗng success; giữ dữ liệu đã nhận | pass timeout/detail/source/cursor/body-limit/host tests |
| M04-C04 | website thực | đọc đúng CTSV/FIT theo markup thật, date-only rõ ràng, không tải PDF/ảnh | 11 website tests pass; live FIT 22 mục, CTSV 15 |
| M04-C05 | an toàn thực thi/xuất mẫu | hash lệch/scan fail phải chặn; text không render script, ngày Việt Nam đúng | 5 preflight/export tests pass; Defender 0 threat, OSV 79 runtime/0 match |

## thêm test

- tên file/test:
- dữ liệu đầu vào:
- bước chạy/lệnh:
- kết quả mong đợi:
- kết quả thực tế và link report:

