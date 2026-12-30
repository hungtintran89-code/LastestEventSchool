import { ApiError } from './api/client';
import type { AdminSourceConfig, AdminSyncReport } from './api/types';

const explanations: Record<string, string> = {
  STALE_DRL_REVIEW:
    'Nội dung hoặc nhãn vừa thay đổi. Tải lại và đọc bản mới trước khi lưu.',
  INVALID_DRL_REVIEW: 'Hãy chọn kết luận và nhập lý do từ 5 đến 2000 ký tự.',
  INVALID_DRL_QUERY: 'Bộ lọc duyệt ĐRL không hợp lệ. Tải lại danh sách.',
  INVALID_SOURCE_AUDIENCE:
    'Hãy chọn nguồn toàn trường hoặc gắn ít nhất một khoa trước khi lưu.',
  SOURCE_WITHOUT_AUDIENCE:
    'Nguồn chưa có phạm vi. Chọn “Sửa phạm vi” để gắn khoa hoặc chọn toàn trường.',
  SOURCE_NOT_VALIDATED: 'Hãy kiểm chứng nguồn trước khi bật.',
  SOURCE_NOT_ENABLED:
    'Nguồn đang tắt hoặc chưa được kiểm chứng. Hoàn tất kiểm chứng rồi bật nguồn trước khi đồng bộ.',
  STALE_CONFIGURATION:
    'Cấu hình đã thay đổi. Bấm “Tải lại” rồi thử lại với dữ liệu mới.',
  SOURCE_BUSY: 'Nguồn đang được xử lý. Chờ lượt hiện tại kết thúc rồi thử lại.',
  INSPECTION_BUSY:
    'Một nguồn khác đang được kiểm chứng. Chờ một lát rồi thử lại.',
  SYNC_CAPACITY_BUSY:
    'Đang có hai lượt đồng bộ. Chờ một lượt kết thúc rồi thử lại.',
  SOURCE_COOLDOWN:
    'Nguồn đang chờ lần thử lại sau lỗi. Xem thời điểm thử kế tiếp trong Lịch sử & Checkpoint.',
  SOURCE_IDENTITY_IMMUTABLE:
    'Chỉ sửa tên và phạm vi ở đây. Một Page khác phải được thêm thành nguồn mới.',
  SOURCE_IDENTITY_CHANGED:
    'Page đã đổi định danh. Tạm dừng nguồn để kiểm tra, không gán dữ liệu cũ sang Page khác.',
  UNSUPPORTED_SOURCE_URL:
    'URL chưa được hỗ trợ. Dùng Page Facebook công khai hoặc website CTSV/FIT đã tích hợp.',
  UNSUPPORTED_WEBSITE:
    'Website này chưa có bộ đọc phù hợp. Hiện hỗ trợ CTSV và FIT; hai web Đào tạo chưa tích hợp.',
  INVALID_FACULTY_KEY:
    'Mã khoa chỉ gồm chữ thường không dấu, số và dấu gạch ngang, tối đa 64 ký tự.',
  INVALID_NAME:
    'Tên không được để trống, có ký tự xuống dòng hoặc dài quá 300 ký tự.',
  UNKNOWN_FACULTY:
    'Khoa được chọn không còn tồn tại. Tải lại danh mục rồi chọn lại.',
  DUPLICATE_FACULTY:
    'Mã khoa đã được dùng. Chọn mã khác hoặc sửa khoa hiện có.',
  FACULTY_IN_USE:
    'Khoa này đang gắn với nguồn tin. Hãy sửa phạm vi hoặc xóa nguồn tin đó trước khi xóa khoa.',
  FACULTY_NOT_FOUND: 'Khoa không còn tồn tại. Tải lại danh sách.',
  SOURCE_CONFLICT:
    'Nguồn này đã tồn tại hoặc trùng định danh. Kiểm tra danh sách nguồn trước khi thêm.',
  AUTH_FAILED: 'Tên đăng nhập hoặc mật khẩu chưa đúng.',
  ADMIN_NOT_CONFIGURED: 'Máy chủ chưa cấu hình tài khoản quản trị.',
  SOURCE_AUTH_REQUIRED:
    'Nguồn yêu cầu đăng nhập nên bộ đọc công khai chưa lấy được. Không cần nhập mật khẩu Facebook vào đây.',
  SOURCE_BLOCKED:
    'Nguồn đang từ chối truy cập tự động. Giữ dữ liệu cũ và thử lại sau.',
  SOURCE_RATE_LIMITED:
    'Nguồn đang giới hạn lượt truy cập. Chờ trước khi thử lại.',
  SOURCE_TIMEOUT:
    'Nguồn phản hồi quá chậm. Chưa mất dữ liệu đã lưu; thử lại sau.',
  SOURCE_UNAVAILABLE:
    'Chưa kết nối được tới nguồn. Kiểm tra mạng hoặc thử lại sau.',
  SOURCE_PARSE_ERROR:
    'Nguồn đã thay đổi dữ liệu trả về; bộ đọc cần được kiểm tra. Dữ liệu cũ vẫn được giữ.',
  SOURCE_INVALID_RESPONSE:
    'Phản hồi nguồn chưa đủ để kiểm chứng. Kiểm tra URL hoặc thử lại sau.',
  SPOOL_NOT_CONFIGURED: 'Máy chủ chưa cấu hình thư mục lưu tạm cho đồng bộ.',
  INVALID_TELEGRAM_BOT_USERNAME:
    'Username Bot Telegram chỉ gồm chữ, số, dấu gạch dưới (5–64 ký tự, không cần @).',
  INVALID_TELEGRAM_BOT_TOKEN:
    'Bot Token chưa đúng định dạng BotFather (ví dụ: 123456789:AA...). Kiểm tra xem có dán thừa tiền tố không.',
  INVALID_TELEGRAM_CHAT_ID:
    'Chat ID Telegram phải là dãy số hợp lệ (5–20 chữ số, có thể bắt đầu bằng dấu -).',
  TELEGRAM_NOT_CONFIGURED:
    'Chưa cấu hình Bot Token Telegram. Hãy lưu Bot Token ở khung Cấu hình Telegram bên dưới trước.',
  MAIL_NOT_CONFIGURED:
    'Chưa cấu hình Email SMTP. Hãy bật và lưu thông tin SMTP ở khung Cấu hình Email bên dưới trước.',
  INVALID_SMTP_HOST: 'Tên máy chủ SMTP chưa hợp lệ (ví dụ: smtp.gmail.com).',
  INVALID_SMTP_PORT:
    'Cổng SMTP phải nằm trong khoảng 1–65535 (thường là 587 hoặc 465).',
  INVALID_SMTP_PASSWORD:
    'Mật khẩu SMTP không hợp lệ (không được chứa ký tự xuống dòng).',
  INVALID_EMAIL: 'Địa chỉ email chưa đúng định dạng.',
  INVALID_FROM_NAME:
    'Tên người gửi không được chứa ký tự xuống dòng hoặc dài quá 100 ký tự.',
  INVALID_PUBLIC_BASE_URL:
    'URL công khai phải bắt đầu bằng http:// hoặc https:// (ví dụ: http://127.0.0.1:5173).',
  MAIL_HOST_AND_FROM_REQUIRED:
    'Khi bật Email SMTP cần nhập đủ SMTP Host và Địa chỉ Email gửi (From Address).',
  INVALID_AI_MODEL:
    'Tên model AI chỉ gồm chữ, số, dấu chấm, gạch ngang, gạch dưới (3–64 ký tự).',
  INVALID_AI_API_KEY:
    'Gemini API Key chưa hợp lệ (cần 16–256 ký tự, không chứa khoảng trắng).',
  INVALID_AI_CONFIDENCE:
    'Ngưỡng tin cậy AI phải nằm trong khoảng 0.50 đến 0.99.',
  INVALID_AI_BUDGET:
    'Ngân sách gọi AI mỗi ngày phải nằm trong khoảng 1 đến 500.',
};

export function adminErrorMessage(err: unknown): string {
  if (err instanceof ApiError) {
    if (explanations[err.code])
      return `${explanations[err.code]} (${err.code})`;
    if (err.status === 401)
      return 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
    if (err.status === 403)
      return 'Phiên kiểm tra bảo mật không còn hợp lệ. Tải lại trang rồi thử lại.';
    if (err.status === 429)
      return 'Quá nhiều yêu cầu. Vui lòng chờ trước khi thử lại.';
    if (err.status === 503)
      return 'Dịch vụ hoặc cơ sở dữ liệu tạm thời chưa sẵn sàng.';
    return `Không hoàn tất được thao tác. Mã lỗi: ${err.code}.`;
  }
  if (err instanceof Error && ['TimeoutError', 'AbortError'].includes(err.name))
    return 'Thao tác phản hồi quá lâu. Tải lại trạng thái nguồn trước khi thử lại.';
  return 'Không kết nối được máy chủ. Kiểm tra kết nối rồi thử lại.';
}

export function hasSourceAudience(source: AdminSourceConfig): boolean {
  return source.universityWide || source.facultyIds.length > 0;
}

export function sourceNextStep(source: AdminSourceConfig): string {
  if (!hasSourceAudience(source))
    return 'Chọn “Sửa phạm vi”: nguồn toàn trường hoặc gắn với khoa.';
  if (!source.validatedAt) return 'Bước tiếp theo: kiểm chứng nguồn.';
  if (!source.enabled) return 'Bước tiếp theo: bật nguồn để có thể đồng bộ.';
  return 'Nguồn đã sẵn sàng và tự đồng bộ theo lịch. Bấm “Đồng bộ” nếu muốn kiểm tra ngay.';
}

export function syncResultMessage(report: AdminSyncReport): string {
  const counts = `nhận ${report.received}, thêm mới ${report.inserted}, cập nhật ${report.revised}`;
  if (report.status === 'SUCCESS') return `Đồng bộ hoàn tất: ${counts}.`;
  const reason = report.errorCode ? ` Mã lỗi: ${report.errorCode}.` : '';
  return `Lượt đồng bộ chưa hoàn tất (${report.status}): ${counts}. Dữ liệu đã lưu vẫn được giữ.${reason} Xem Lịch sử & Checkpoint để xử lý tiếp.`;
}
