import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { DrlReviewPanel } from '../../src/features/admin/DrlReviewPanel';
import * as api from '../../src/lib/api/adminApi';
vi.mock('../../src/lib/api/adminApi', () => ({
  fetchDrlReviews: vi.fn(),
  saveDrlReview: vi.fn(),
  processDrlBatch: vi.fn(),
}));
const item = {
  id: 'a',
  sourceName: 'CNTT',
  title: 'Hoạt động cần kiểm tra',
  content: '<script>bad()</script> thông tin ĐRL',
  contentState: 'PRESENT' as const,
  originalUrl: 'https://example.com/post',
  hasDrl: null,
  status: 'REVIEW' as const,
  method: 'RULES' as const,
  reason: 'AWARD_NOT_CONFIRMED',
  evidence: null,
  contentHash: 'a'.repeat(64),
  version: 3,
};
beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.fetchDrlReviews).mockResolvedValue({
    items: [item],
    nextOffset: null,
  });
  vi.mocked(api.saveDrlReview).mockResolvedValue(undefined);
});
it('requires a reason, sends the exact content/version for review and renders caption as inert text', async () => {
  render(<DrlReviewPanel />);
  const yes = await screen.findByRole('button', {
    name: 'Có cộng/ghi nhận ĐRL',
  });
  expect(yes).toBeDisabled();
  expect(screen.getByText(item.content)).toBeInTheDocument();
  expect(document.querySelector('script')).toBeNull();
  fireEvent.change(screen.getByLabelText(/Lý do\/bằng chứng/), {
    target: { value: 'Đã kiểm tra câu ghi nhận điểm' },
  });
  fireEvent.click(yes);
  await waitFor(() =>
    expect(api.saveDrlReview).toHaveBeenCalledWith(
      item,
      true,
      'Đã kiểm tra câu ghi nhận điểm',
      false,
    ),
  );
});
