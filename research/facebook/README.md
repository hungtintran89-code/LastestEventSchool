# Thử nghiệm nguồn Facebook

**Bản sửa và dữ liệu mới:** [tools/facebook_collector](../../tools/facebook_collector/README.md), [experiments](../../experiments/README.md). Bản sửa đã qua 15 test offline, chạy thực tế lấy 5 bài/Page, giữ bài video và các mục ảnh thiếu caption; dữ liệu chính dùng đúng `link`/`context`. Các mục dưới là lịch sử thử repo gốc, không phải hướng dẫn chạy bản mới.

## Cập nhật chạy thực tế ngày 28/12/2026

[Báo cáo ngắn](../../docs/archive/08_KET_QUA_CHAY_THU_REPO_FACEBOOK.md): đã rà bốn snapshot ghim commit; chỉ mohdtalal3 được duyệt chạy phần đọc bài trong container. Mỗi Page đã chạy ba lượt giới hạn 3, 3, 10; cả sáu lượt trả dữ liệu. Ba repo còn lại không được cài/chạy do rủi ro phụ thuộc phát hiện trước thực thi.

- [runtime_summary.json](runtime_summary.json): số đo tổng hợp; [runtime_results.json](runtime_results.json): từng lượt và ID/link/ngày, độ dài/hash phần chữ, dấu vết yêu cầu HTTP. Không lưu toàn văn bài viết trong báo cáo.
- [runtime_approval.json](runtime_approval.json): phạm vi được duyệt và lý do không chạy các repo khác. Defender báo không phát hiện mối đe dọa trong nguồn và wheel đã quét; kết quả này không chứng nhận an toàn tuyệt đối.
- [source_audit_inventory.json](source_audit_inventory.json): commit, manifest hash và vị trí cần rà của bốn snapshot; snapshot nằm trong `quarantine/`, được Git bỏ qua.
- [http_dependency_audit.json](http_dependency_audit.json): năm wheel thực sự dùng, đã đối chiếu hash PyPI và kiểm tra metadata advisory; [legacy_dependency_risks.json](legacy_dependency_risks.json), [faust_wheels_audit.json](faust_wheels_audit.json): các rủi ro khiến dừng trước cài đặt.

`run_container_trials.py` chỉ chạy snapshot có phê duyệt đúng commit/hash. Container dùng user 65534, filesystem chỉ đọc, drop capabilities, giới hạn tài nguyên, mount nguồn/runner read-only; không gắn home Windows, cookie, secret hoặc Docker socket. Không mở cổng hoặc chạy GUI của repo. Container thử nghiệm đã được xóa sau mỗi lượt; image thử nghiệm được giữ để tái lập.

Docker Desktop đã được bật để thử; không dừng hoặc sửa container của dự án khác. Python và thư viện trên Windows không được dùng để cài/chạy mã scraper. Bộ mã nghiên cứu chạy mạng trên host chỉ là các script kiểm tra do em viết.

Lặp lại một phép thử đã duyệt, sau khi kiểm tra môi trường và phạm vi tương ứng:

```powershell
python research/facebook/run_container_trials.py --kind mohdtalal3 --limit 3
```

Đây là bộ thử nội bộ, không phải adapter production hoặc lịch thu thập chạy ngầm. Các mục dưới mô tả khảo sát ban đầu trước bước chạy repo.

Đánh giá dễ đọc: [lấy tin Facebook](../../docs/archive/07_LAY_TIN_FACEBOOK.md).

## Khảo sát ban đầu

- `probe_public_sources.py`: GET công khai metadata/sources GitHub, metadata và schema build Apify, hai Page do người dùng chỉ định; phân tích cú pháp tĩnh một số file Python. Không import/chạy mã tải về.
- Kết quả: [public_probe_results.json](public_probe_results.json), có thời điểm kiểm tra, URL, HTTP status, tín hiệu tĩnh, giá và schema. `pushed_at` là thông tin toàn repo, không phải cam kết bảo trì.
- `run_apify_trial.py`: đã chạy chế độ xem trước và kiểm tra ngoại tuyến chống trùng/bỏ hàng lỗi bằng dữ liệu giả. **Chưa chạy Actor**, chưa thử runtime thư viện scraper, chưa kiểm chứng độ ổn định dài ngày.

Không dùng tài khoản/cookie Facebook, proxy, cơ chế né chặn hoặc dữ liệu sau đăng nhập. HTTP 200 và các chuỗi HTML chỉ là dấu hiệu kiểm tra, không chứng minh đọc được feed.

## Chạy lại kiểm tra chỉ đọc

```powershell
python research/facebook/probe_public_sources.py --page-url https://web.facebook.com/TruongDaihocSaiGon.SGU --page-url https://web.facebook.com/TuoitrekhoaCongngheThongtinSGU
```

Lệnh ghi lại báo cáo trên. Không phát sinh lượt chạy Apify.

## Thử Apify khi có tài khoản

Xem trước cấu hình, không cần token và không gọi mạng:

```powershell
python research/facebook/run_apify_trial.py
```

Cấu hình [apify_trial_input.json](apify_trial_input.json): hai Page, tối đa ba bài/Page, không bật lọc ngày/transcript. Chưa có `onlyNewPosts` trong schema đã kiểm tra.

Khi chủ dự án muốn thử: dùng token Apify tạm thời qua biến môi trường `APIFY_TOKEN` hoặc file `research/facebook/apify_token.txt`. Không dán token vào chat. File token và thư mục kết quả riêng được `.gitignore` cục bộ loại khỏi Git; điều đó không thay thế bảo vệ token trên máy. Thu hồi token sau thử nếu không dùng tiếp.

```powershell
python research/facebook/run_apify_trial.py --execute
```

Lệnh trên **tạo đúng một lượt có tính phí/tiêu credit**, gửi `maxTotalChargeUsd=0.10`, đặt timeout 120 giây và không tự thử lại POST tạo lượt. Cần kiểm tra giá/schema và credit trước khi chạy. Không tự tạo lịch định kỳ hay nâng gói.

Script lưu ID ngay khi tạo được lượt. Nếu kết nối đứt sau khi gửi yêu cầu nhưng trước khi nhận ID, kiểm tra Apify Console trước khi chạy lại để tránh tạo lượt thứ hai. Có thể đọc tiếp lượt đã biết ID bằng `--resume-run ID`; thao tác đó không khởi tạo hoặc tự hủy lượt sẵn có.

Kết quả nếu đã chạy nằm trong `private_runs/`: metadata lượt, dữ liệu trả về và bản chuẩn hóa tối thiểu. Đây là bộ thử, chưa phải adapter sản xuất. Thành công một lượt không chứng minh độ đầy đủ hoặc ổn định của nguồn.
