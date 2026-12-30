import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { PublicFeedPage } from '../../src/features/announcements/PublicFeedPage';
afterEach(() => {
  vi.unstubAllGlobals();
  localStorage.clear();
});
it('sends DRL selection on first/next page and faculty changes, clears the old cursor and can return to all posts', async () => {
  const urls: string[] = [];
  const item = (id: string, label: string, hasDrl: boolean) => ({
    id,
    label,
    hasDrl,
    drlStatus: 'CLASSIFIED',
    sourceId: 's',
    sourceName: 'CNTT',
    sourceKind: 'FACEBOOK_PAGE',
    excerpt: label,
    originalUrl: `https://example.com/${id}`,
    publishedAt: '2026-04-01T00:00:00Z',
    firstSeenAt: '2026-04-01T01:00:00Z',
    displayTime: '2026-04-01T00:00:00Z',
    dateBasis: 'PUBLISHED',
    contentState: 'PRESENT',
    publicationPrecision: 'SECOND',
  });
  vi.stubGlobal(
    'fetch',
    vi.fn((raw: string | URL) => {
      const url = String(raw);
      urls.push(url);
      let data: unknown;
      if (url === '/api/v1/public-config')
        data = {
          facultyKey: 'sgu-cntt',
          facultyName: 'CNTT',
          telegramEnabled: false,
          telegramChannelUrl: null,
        };
      else if (url === '/api/v1/faculties')
        data = [{ id: 'faculty-a', key: 'sgu-cntt', name: 'CNTT' }];
      else if (url.startsWith('/api/v1/sources'))
        data = [
          {
            id: 's',
            name: 'CNTT',
            kind: 'FACEBOOK_PAGE',
            status: 'OK',
            stale: false,
            lastSuccessAt: null,
          },
        ];
      else if (url.startsWith('/api/v1/announcements')) {
        const q = new URL(url, 'http://localhost').searchParams;
        data = {
          items:
            q.get('drlOnly') === 'true'
              ? [
                  item(
                    q.has('cursor') ? 'd2' : 'd1',
                    q.has('cursor') ? 'Hoạt động hai' : 'Hoạt động một',
                    true,
                  ),
                ]
              : [item('n', 'Học phí', false)],
          nextCursor:
            q.get('drlOnly') === 'true' && !q.has('cursor') ? 'drl-next' : null,
          snapshotAt: '2026-04-01T02:00:00Z',
        };
      } else throw new Error('Unexpected request ' + url);
      return Promise.resolve(
        new Response(JSON.stringify(data), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      );
    }),
  );
  render(<PublicFeedPage />);
  await screen.findByRole('heading', { name: 'Học phí' });
  fireEvent.click(
    screen.getByRole('button', { name: 'Có thông tin cộng ĐRL' }),
  );
  await screen.findByRole('heading', { name: 'Hoạt động một' });
  fireEvent.click(screen.getByRole('button', { name: 'Xem thêm tin cũ' }));
  await screen.findByRole('heading', { name: 'Hoạt động hai' });
  expect(
    urls.some(
      (u) => u.includes('cursor=drl-next') && u.includes('drlOnly=true'),
    ),
  ).toBe(true);
  fireEvent.click(screen.getByRole('button', { name: /Chọn khoa/ }));
  fireEvent.click(screen.getByLabelText('CNTT'));
  await waitFor(() =>
    expect(
      urls.some(
        (u) =>
          u.includes('facultyIds=faculty-a') &&
          u.includes('drlOnly=true') &&
          !u.includes('cursor='),
      ),
    ).toBe(true),
  );
  fireEvent.click(screen.getByLabelText(/Toàn trường/));
  await waitFor(() =>
    expect(
      urls.some(
        (u) =>
          u.includes('facultyIds=faculty-a') &&
          u.includes('includeCommon=false') &&
          u.includes('drlOnly=true') &&
          !u.includes('cursor='),
      ),
    ).toBe(true),
  );
  fireEvent.click(screen.getByRole('button', { name: 'Tất cả bài' }));
  await screen.findByRole('heading', { name: 'Học phí' });
  expect(
    new URL(
      urls.filter((u) => u.startsWith('/api/v1/announcements')).at(-1)!,
      'http://localhost',
    ).searchParams.has('drlOnly'),
  ).toBe(false);
});
