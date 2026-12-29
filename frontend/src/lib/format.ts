import type {
  DateBasis,
  FeedbackCategory,
  FeedbackStatus,
  PublicationPrecision,
  SourceStatus,
} from './api/types';

const VN_TZ = 'Asia/Ho_Chi_Minh';

function parts(iso: string): {
  day: string;
  month: string;
  year: string;
  hour: string;
  minute: string;
} | null {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return null;
  const formatter = new Intl.DateTimeFormat('en-GB', {
    timeZone: VN_TZ,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
  const map: Record<string, string> = {};
  for (const part of formatter.formatToParts(date)) {
    map[part.type] = part.value;
  }
  return {
    day: map.day ?? '01',
    month: map.month ?? '01',
    year: map.year ?? '1970',
    hour: map.hour === '24' ? '00' : (map.hour ?? '00'),
    minute: map.minute ?? '00',
  };
}

export function formatAnnouncementTime(
  displayTime: string,
  dateBasis: DateBasis,
  precision: PublicationPrecision,
): { label: string; title: string } {
  const p = parts(displayTime);
  if (!p) {
    return { label: 'Chưa rõ thời gian', title: 'Chưa rõ thời gian' };
  }
  if (dateBasis === 'FIRST_SEEN' || precision === 'UNKNOWN') {
    const full = `${p.day}/${p.month}/${p.year} · ${p.hour}:${p.minute} (giờ VN)`;
    return {
      label: `Phát hiện ${p.day}/${p.month} · ${p.hour}:${p.minute}`,
      title: `Ngày đăng không rõ; phát hiện lúc ${full}`,
    };
  }
  if (precision === 'DAY') {
    const full = `${p.day}/${p.month}/${p.year} (chỉ có ngày đăng)`;
    return {
      label: `${p.day}/${p.month}/${p.year}`,
      title: full,
    };
  }
  const full = `${p.day}/${p.month}/${p.year} · ${p.hour}:${p.minute} (giờ VN)`;
  return {
    label: `${p.day}/${p.month} · ${p.hour}:${p.minute}`,
    title: full,
  };
}

export function formatShortClock(iso: string | null): string {
  if (!iso) return 'Chưa có';
  const p = parts(iso);
  if (!p) return 'Chưa rõ';
  return `${p.hour}:${p.minute} · ${p.day}/${p.month}`;
}

export function formatHeaderTimestamp(iso: string | null): string {
  if (!iso) return 'Đang tải dữ liệu…';
  const p = parts(iso);
  if (!p) return 'Chưa rõ thời gian';
  return `Cập nhật lúc ${p.hour}:${p.minute} · ${p.day}/${p.month}/${p.year}`;
}

export function safeExternalHttpsUrl(raw: string | null): string | null {
  if (!raw) return null;
  try {
    const parsed = new URL(raw);
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password) {
      return null;
    }
    return parsed.toString();
  } catch {
    return null;
  }
}

export function sourceStatusLabel(
  status: SourceStatus,
  stale: boolean,
): string {
  switch (status) {
    case 'OK':
      return stale ? 'Cập nhật chậm' : 'Hoạt động';
    case 'WARNING':
      return 'Có cảnh báo nguồn';
    case 'ERROR':
      return 'Lỗi cập nhật (giữ tin cũ)';
    case 'DISABLED':
      return 'Chưa bật tự động';
    case 'NEVER_FETCHED':
      return 'Chưa lấy dữ liệu';
  }
}

export function feedbackCategoryLabel(cat: FeedbackCategory): string {
  switch (cat) {
    case 'FEATURE_REQUEST':
      return 'Đề xuất tính năng';
    case 'NEW_SOURCE':
      return 'Đề xuất thêm nguồn / khoa';
    case 'BUG_REPORT':
      return 'Báo lỗi hiển thị / dữ liệu';
    case 'OTHER':
      return 'Góp ý khác';
  }
}

export function feedbackStatusLabel(status: FeedbackStatus): string {
  switch (status) {
    case 'NEW':
      return 'Mới';
    case 'READ':
      return 'Đã đọc';
    case 'ARCHIVED':
      return 'Đã lưu trữ';
  }
}
