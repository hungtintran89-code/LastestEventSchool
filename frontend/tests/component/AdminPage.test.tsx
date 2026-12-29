import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AdminPage } from '../../src/features/admin/AdminPage';
import * as api from '../../src/lib/api/adminApi';
import type { AdminSourceConfig } from '../../src/lib/api/types';

vi.mock('../../src/lib/api/adminApi', async () => ({
  ...(await vi.importActual('../../src/lib/api/adminApi')),
  fetchAdminSession: vi.fn(),
  fetchAdminFaculties: vi.fn(),
  fetchAdminSources: vi.fn(),
  fetchAdminFeedback: vi.fn(),
  updateAdminSource: vi.fn(),
  triggerAdminSync: vi.fn(),
  fetchAdminSourceRuns: vi.fn(),
  fetchAdminSourceCheckpoint: vi.fn(),
  createAdminSource: vi.fn(),
  deleteAdminSource: vi.fn(),
  deleteAdminFaculty: vi.fn(),
}));
const source: AdminSourceConfig = {
  id: '11111111-1111-4111-8111-111111111111',
  key: 'sgu',
  name: 'University Page',
  kind: 'FACEBOOK_PAGE',
  url: 'https://www.facebook.com/School',
  enabled: false,
  universityWide: false,
  facultyIds: [],
  externalProviderId: null,
  validatedAt: null,
  version: 1,
};

beforeEach(() => {
  vi.clearAllMocks();
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  vi.mocked(api.fetchAdminSession).mockResolvedValue({
    authenticated: true,
    username: 'test-admin',
  });
  vi.mocked(api.fetchAdminSources).mockResolvedValue([source]);
  vi.mocked(api.fetchAdminFaculties).mockResolvedValue([]);
  vi.mocked(api.fetchAdminFeedback).mockResolvedValue([]);
});

describe('admin source prerequisites', () => {
  it('opens an existing source for explicit scope update instead of falsely claiming creation', async () => {
    vi.mocked(api.createAdminSource).mockResolvedValue(source);
    render(<AdminPage />);
    await screen.findByText('University Page');
    fireEvent.change(screen.getByLabelText('Tên hiển thị nguồn'), {
      target: { value: 'University Page' },
    });
    fireEvent.change(screen.getByLabelText('URL nguồn (https://)'), {
      target: { value: source.url },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nguồn mới' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Nguồn này đã có',
    );
    expect(screen.getByRole('button', { name: 'Lưu phạm vi' })).toBeEnabled();
    expect(api.updateAdminSource).not.toHaveBeenCalled();
  });
  it('guides imported sources to scope repair and prevents invalid enable/sync clicks', async () => {
    render(<AdminPage />);
    await screen.findByText('University Page');
    expect(screen.getByRole('button', { name: 'Bật nguồn' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Đồng bộ' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Kiểm chứng' })).toBeEnabled();
    fireEvent.click(screen.getByRole('button', { name: 'Sửa' }));
    expect(screen.getByRole('button', { name: 'Lưu phạm vi' })).toBeDisabled();
    fireEvent.click(
      screen.getByRole('checkbox', { name: /Nguồn toàn trường/ }),
    );
    expect(screen.getByRole('button', { name: 'Lưu phạm vi' })).toBeEnabled();
    vi.mocked(api.updateAdminSource).mockResolvedValue({
      ...source,
      universityWide: true,
      version: 2,
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu phạm vi' }));
    await waitFor(() =>
      expect(api.updateAdminSource).toHaveBeenCalledWith(
        source.id,
        expect.objectContaining({ universityWide: true, facultyIds: [] }),
        1,
      ),
    );
  });
  it('uses the actual run DTO fields for counts', async () => {
    vi.mocked(api.fetchAdminSourceRuns).mockResolvedValue([
      {
        id: 'run',
        mode: 'MANUAL',
        status: 'SUCCESS',
        startedAt: '2026-12-29T00:00:00Z',
        finishedAt: '2026-12-29T00:00:01Z',
        received: 6,
        inserted: 2,
        revised: 1,
        warningCodes: [],
        errorCode: null,
      },
    ]);
    vi.mocked(api.fetchAdminSourceCheckpoint).mockResolvedValue({
      bootstrapped: true,
    });
    render(<AdminPage />);
    await screen.findByText('University Page');
    fireEvent.click(screen.getByRole('button', { name: 'Xem lịch sử' }));
    expect(
      await screen.findByText(/nhận 6, thêm 2, sửa 1/),
    ).toBeInTheDocument();
  });
  it('reports a partial sync as incomplete while retaining saved counts', async () => {
    vi.mocked(api.fetchAdminSources).mockResolvedValue([
      {
        ...source,
        universityWide: true,
        enabled: true,
        validatedAt: '2026-12-29T00:00:00Z',
      },
    ]);
    vi.mocked(api.triggerAdminSync).mockResolvedValue({
      runId: 'run',
      sourceId: source.id,
      status: 'PARTIAL',
      received: 6,
      inserted: 2,
      revised: 0,
      warningCodes: [],
      errorCode: 'BUDGET_EXHAUSTED',
      needsRecovery: true,
    });
    render(<AdminPage />);
    await screen.findByText('University Page');
    fireEvent.click(screen.getByRole('button', { name: 'Đồng bộ' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('chưa hoàn tất');
    expect(screen.getByRole('alert')).toHaveTextContent('thêm mới 2');
  });
  it('requires two-step inline confirmation before deleting a source', async () => {
    vi.mocked(api.deleteAdminSource).mockResolvedValue(undefined);
    render(<AdminPage />);
    await screen.findByText('University Page');
    fireEvent.click(screen.getByRole('button', { name: 'Xóa' }));
    expect(api.deleteAdminSource).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('Không thể hoàn tác');
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận xóa' }));
    await waitFor(() =>
      expect(api.deleteAdminSource).toHaveBeenCalledWith(source.id, 1),
    );
  });
  it('requires two-step confirmation before deleting a faculty', async () => {
    vi.mocked(api.fetchAdminFaculties).mockResolvedValue([
      {
        id: '22222222-2222-4222-8222-222222222222',
        key: 'thong',
        name: 'Thủ khoa thông',
      },
    ]);
    vi.mocked(api.deleteAdminFaculty).mockResolvedValue(undefined);
    render(<AdminPage />);
    await screen.findByText('University Page');
    fireEvent.click(screen.getByRole('tab', { name: /Danh mục khoa/ }));
    await screen.findByText('Thủ khoa thông');
    fireEvent.click(screen.getByRole('button', { name: 'Xóa' }));
    expect(api.deleteAdminFaculty).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận xóa' }));
    await waitFor(() =>
      expect(api.deleteAdminFaculty).toHaveBeenCalledWith(
        '22222222-2222-4222-8222-222222222222',
      ),
    );
  });
});
