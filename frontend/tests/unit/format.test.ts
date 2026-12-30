import { afterEach, describe, expect, it } from 'vitest';
import type { FacultyItem } from '../../src/lib/api/types';
import {
  formatAnnouncementTime,
  formatHeaderTimestamp,
  safeExternalHttpsUrl,
  sourceStatusLabel,
} from '../../src/lib/format';
import {
  loadStoredScope,
  resolveInitialScopeSelection,
  saveStoredScope,
} from '../../src/lib/storage';

describe('formatAnnouncementTime', () => {
  it('formats SECOND precision in Asia/Ho_Chi_Minh timezone across UTC day boundary', () => {
    // 2026-04-10T18:30:00Z => 2026-04-11 01:30 VN (UTC+7)
    const res = formatAnnouncementTime(
      '2026-04-10T18:30:00Z',
      'PUBLISHED',
      'SECOND',
    );
    expect(res.label).toBe('11/04 · 01:30');
    expect(res.title).toContain('11/04/2026 · 01:30 (giờ VN)');
  });

  it('formats DAY precision without fabricating 00:00', () => {
    const res = formatAnnouncementTime(
      '2026-04-15T00:00:00Z',
      'PUBLISHED',
      'DAY',
    );
    expect(res.label).toBe('15/04/2026');
    expect(res.label).not.toContain('00:00');
    expect(res.title).toContain('chỉ có ngày đăng');
  });

  it('labels FIRST_SEEN or UNKNOWN dates transparently as discovered time', () => {
    const res = formatAnnouncementTime(
      '2026-04-15T02:15:00Z',
      'FIRST_SEEN',
      'UNKNOWN',
    );
    expect(res.label).toBe('Phát hiện 15/04 · 09:15');
    expect(res.title).toContain('Ngày đăng không rõ');
  });

  it('handles invalid timestamps safely', () => {
    const res = formatAnnouncementTime('not-a-date', 'PUBLISHED', 'SECOND');
    expect(res.label).toBe('Chưa rõ thời gian');
  });
});

describe('safeExternalHttpsUrl', () => {
  it('accepts clean HTTPS URLs', () => {
    expect(safeExternalHttpsUrl('https://ctsv.sgu.edu.vn/thong-bao-1')).toBe(
      'https://ctsv.sgu.edu.vn/thong-bao-1',
    );
  });

  it('rejects javascript, data, http, and credential-bearing URLs', () => {
    expect(safeExternalHttpsUrl('javascript:alert(1)')).toBeNull();
    expect(
      safeExternalHttpsUrl('data:text/html,<script>1</script>'),
    ).toBeNull();
    expect(safeExternalHttpsUrl('http://ctsv.sgu.edu.vn/a')).toBeNull();
    expect(safeExternalHttpsUrl('https://user:pass@example.com/a')).toBeNull();
    expect(safeExternalHttpsUrl('not-a-url')).toBeNull();
    expect(safeExternalHttpsUrl(null)).toBeNull();
  });
});

describe('sourceStatusLabel and formatHeaderTimestamp', () => {
  it('maps statuses clearly in Vietnamese', () => {
    expect(sourceStatusLabel('OK', false)).toBe('Hoạt động');
    expect(sourceStatusLabel('OK', true)).toBe('Cập nhật chậm');
    expect(sourceStatusLabel('ERROR', false)).toContain('giữ tin cũ');
    expect(sourceStatusLabel('DISABLED', false)).toContain('Chưa bật');
  });

  it('formats header timestamp in VN time', () => {
    expect(formatHeaderTimestamp('2026-04-15T01:05:00Z')).toBe(
      'Cập nhật lúc 08:05 · 15/04/2026',
    );
    expect(formatHeaderTimestamp(null)).toBe('Đang tải dữ liệu…');
  });
});

describe('scope selection storage', () => {
  const faculties: FacultyItem[] = [
    { id: 'fac-cntt', key: 'sgu-cntt', name: 'Khoa Công nghệ Thông tin' },
    { id: 'fac-toan', key: 'sgu-toan', name: 'Khoa Toán - Ứng dụng' },
  ];

  afterEach(() => {
    window.localStorage.clear();
  });

  it('defaults to Toàn trường only on first visit when no preference is stored', () => {
    expect(loadStoredScope()).toBeNull();
    expect(resolveInitialScopeSelection(faculties, null)).toEqual({
      includeCommon: true,
      facultyIds: [],
    });
  });

  it('persists includeCommon=false for external-only channels and drops removed IDs', () => {
    saveStoredScope({
      includeCommon: false,
      facultyIds: ['fac-cntt', 'fac-toan', 'fac-deleted'],
    });
    const stored = loadStoredScope();
    expect(resolveInitialScopeSelection(faculties, stored)).toEqual({
      includeCommon: false,
      facultyIds: ['fac-cntt', 'fac-toan'],
    });
  });

  it('migrates legacy v1 faculty array storage with includeCommon=true', () => {
    window.localStorage.setItem(
      'sgu_notice_selected_faculties_v1',
      JSON.stringify(['fac-toan']),
    );
    const stored = loadStoredScope();
    expect(resolveInitialScopeSelection(faculties, stored)).toEqual({
      includeCommon: true,
      facultyIds: ['fac-toan'],
    });
  });
});
