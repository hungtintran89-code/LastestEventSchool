import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import App from '../../src/app/App';

const JSON_HEADERS = { 'Content-Type': 'application/json' };
const PROBLEM_HEADERS = { 'Content-Type': 'application/problem+json' };

const FACULTIES = [
  {
    id: '11111111-1111-4111-8111-111111111111',
    key: 'sgu-cntt',
    name: 'Khoa Công nghệ Thông tin',
  },
  {
    id: '22222222-2222-4222-8222-222222222222',
    key: 'sgu-toan',
    name: 'Khoa Toán - Ứng dụng',
  },
];

const PUBLIC_CONFIG = {
  facultyKey: 'sgu-cntt',
  facultyName: 'Khoa Công nghệ Thông tin',
  telegramEnabled: false,
  telegramChannelUrl: null,
};

const PAGE_ONE = {
  items: [
    {
      id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa1',
      sourceId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb1',
      sourceName: 'Trường Đại học Sài Gòn',
      sourceKind: 'FACEBOOK_PAGE',
      label: 'Thông báo lịch đăng ký học phần HK2',
      excerpt: 'Sinh viên thực hiện đăng ký học phần đúng thời gian quy định.',
      originalUrl: 'https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/1',
      publishedAt: '2026-04-15T01:30:00Z',
      firstSeenAt: '2026-04-15T01:35:00Z',
      displayTime: '2026-04-15T01:30:00Z',
      dateBasis: 'PUBLISHED',
      contentState: 'PRESENT',
      publicationPrecision: 'SECOND',
    },
    {
      id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa2',
      sourceId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2',
      sourceName: 'Phòng Công tác Sinh viên SGU',
      sourceKind: 'WEBSITE',
      label: 'Kế hoạch đánh giá điểm rèn luyện',
      excerpt: '',
      originalUrl: 'https://ctsv.sgu.edu.vn/diem-ren-luyen',
      publishedAt: '2026-04-14T00:00:00Z',
      firstSeenAt: '2026-04-14T03:00:00Z',
      displayTime: '2026-04-14T00:00:00Z',
      dateBasis: 'PUBLISHED',
      contentState: 'UNAVAILABLE',
      publicationPrecision: 'DAY',
    },
    {
      id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa3',
      sourceId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb3',
      sourceName: 'Khoa Công nghệ Thông tin SGU',
      sourceKind: 'FACEBOOK_PAGE',
      label: 'Bài đăng có hình ảnh — mở bài gốc để xem',
      excerpt: '',
      originalUrl: 'https://www.facebook.com/fit.sgu.edu.vn/posts/3',
      publishedAt: null,
      firstSeenAt: '2026-04-13T04:00:00Z',
      displayTime: '2026-04-13T04:00:00Z',
      dateBasis: 'FIRST_SEEN',
      contentState: 'NO_CAPTION',
      publicationPrecision: 'UNKNOWN',
    },
  ],
  nextCursor: 'cursor-page-2',
  snapshotAt: '2026-04-15T02:00:00Z',
};

const PAGE_TWO = {
  items: [
    {
      id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa4',
      sourceId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb1',
      sourceName: 'Trường Đại học Sài Gòn',
      sourceKind: 'FACEBOOK_PAGE',
      label: 'Thông báo nghỉ lễ 30/4 và 1/5',
      excerpt: 'Lịch nghỉ lễ chính thức toàn trường.',
      originalUrl: 'https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/4',
      publishedAt: '2026-04-10T01:00:00Z',
      firstSeenAt: '2026-04-10T01:05:00Z',
      displayTime: '2026-04-10T01:00:00Z',
      dateBasis: 'PUBLISHED',
      contentState: 'PRESENT',
      publicationPrecision: 'SECOND',
    },
  ],
  nextCursor: null,
  snapshotAt: '2026-04-15T02:00:00Z',
};

const SOURCES = [
  {
    id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb1',
    name: 'Trường Đại học Sài Gòn',
    kind: 'FACEBOOK_PAGE',
    url: 'https://www.facebook.com/TruongDaihocSaiGon.SGU',
    status: 'OK',
    stale: false,
    lastAttemptAt: '2026-04-15T01:55:00Z',
    lastSuccessAt: '2026-04-15T01:55:00Z',
    warningCodes: [],
  },
  {
    id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2',
    name: 'Phòng Công tác Sinh viên SGU',
    kind: 'WEBSITE',
    url: 'https://ctsv.sgu.edu.vn/',
    status: 'ERROR',
    stale: true,
    lastAttemptAt: '2026-04-15T01:50:00Z',
    lastSuccessAt: '2026-04-14T10:00:00Z',
    warningCodes: ['FETCH_TIMEOUT'],
  },
];

function jsonResponse(body: unknown, status = 200, headers = JSON_HEADERS) {
  return new Response(JSON.stringify(body), { status, headers });
}

afterEach(() => {
  window.localStorage.clear();
  window.history.pushState({}, '', '/');
});

describe('Public Student Feed (/)', () => {
  it('loads default Toàn trường feed, formats edge cases, shows disabled Telegram, and exposes zero admin hints', async () => {
    const requestedUrls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL) => {
        const url = String(input);
        requestedUrls.push(url);
        if (url === '/api/v1/public-config')
          return Promise.resolve(jsonResponse(PUBLIC_CONFIG));
        if (url === '/api/v1/faculties')
          return Promise.resolve(jsonResponse(FACULTIES));
        if (url.startsWith('/api/v1/sources'))
          return Promise.resolve(jsonResponse(SOURCES));
        if (url.includes('cursor=cursor-page-2'))
          return Promise.resolve(jsonResponse(PAGE_TWO));
        if (url.startsWith('/api/v1/announcements'))
          return Promise.resolve(jsonResponse(PAGE_ONE));
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(<App />);

    expect(
      await screen.findByText('Thông báo lịch đăng ký học phần HK2'),
    ).toBeInTheDocument();

    // Default first-visit request uses Toàn trường only (commonOnly=true)
    expect(
      requestedUrls.some(
        (u) =>
          u.includes('/api/v1/announcements') && u.includes('commonOnly=true'),
      ),
    ).toBe(true);

    // Content & precision edge cases
    expect(screen.getByText('14/04/2026')).toBeInTheDocument();
    expect(screen.getByText('Phát hiện 13/04 · 11:00')).toBeInTheDocument();
    expect(
      screen.getByText('Bài đăng có hình ảnh — mở bài gốc để xem'),
    ).toBeInTheDocument();
    expect(screen.getByText(/Nội dung dạng tệp đính kèm/)).toBeInTheDocument();

    // External links always open safely in new tab with rel="noopener noreferrer"
    const links = screen.getAllByRole('link', { name: /Mở bài gốc/i });
    expect(links).toHaveLength(3);
    for (const link of links) {
      expect(link).toHaveAttribute('target', '_blank');
      expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    }

    // Stale/error source banner appears while preserving posts
    expect(
      screen.getByText(/các thông báo đã lưu vẫn được giữ nguyên/),
    ).toBeInTheDocument();

    // Telegram card shows disabled state when telegramEnabled=false
    expect(screen.getByText('Chưa kích hoạt')).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: /Chưa kích hoạt/i }),
    ).toBeDisabled();

    // Hidden Admin invariant: zero mention of /admin or admin anywhere in public DOM
    expect(document.body.innerHTML.toLowerCase()).not.toContain('/admin');
    expect(document.body.textContent?.toLowerCase()).not.toContain('admin');

    // Cursor pagination loads page 2 and reaches end-of-feed
    fireEvent.click(screen.getByRole('button', { name: 'Xem thêm tin cũ' }));
    expect(
      await screen.findByText('Thông báo nghỉ lễ 30/4 và 1/5'),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Đã hiển thị hết các thông báo hiện có.'),
    ).toBeInTheDocument();
  });

  it('supports toggling Toàn trường off to follow only selected channels persisted in localStorage', async () => {
    const requestedUrls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL) => {
        const url = String(input);
        requestedUrls.push(url);
        if (url === '/api/v1/public-config')
          return Promise.resolve(jsonResponse(PUBLIC_CONFIG));
        if (url === '/api/v1/faculties')
          return Promise.resolve(jsonResponse(FACULTIES));
        if (url.startsWith('/api/v1/sources'))
          return Promise.resolve(jsonResponse(SOURCES));
        if (url.startsWith('/api/v1/announcements'))
          return Promise.resolve(jsonResponse(PAGE_TWO));
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(<App />);
    await screen.findByText('Thông báo nghỉ lễ 30/4 và 1/5');

    // Open picker and add both CNTT and Khoa Toán alongside Toàn trường
    fireEvent.click(
      screen.getByRole('button', { name: /Chọn khoa \/ kênh:/i }),
    );
    fireEvent.click(screen.getByLabelText('Khoa Công nghệ Thông tin'));
    fireEvent.click(screen.getByLabelText('Khoa Toán - Ứng dụng'));

    await waitFor(() => {
      expect(
        requestedUrls.some(
          (u) =>
            u.includes('/api/v1/announcements') &&
            u.includes(FACULTIES[0]!.id) &&
            u.includes(FACULTIES[1]!.id) &&
            !u.includes('includeCommon=false'),
        ),
      ).toBe(true);
    });

    // Turn off Toàn trường -> follows ONLY selected faculties/channels (includeCommon=false)
    fireEvent.click(screen.getByLabelText(/Toàn trường \(Page trường, CTSV/i));
    await waitFor(() => {
      expect(
        requestedUrls.some(
          (u) =>
            u.includes('/api/v1/announcements') &&
            u.includes('includeCommon=false'),
        ),
      ).toBe(true);
    });
    expect(window.localStorage.getItem('sgu_notice_scope_v2')).toBe(
      JSON.stringify({
        includeCommon: false,
        facultyIds: [FACULTIES[0]!.id, FACULTIES[1]!.id],
      }),
    );

    // Reset back to default (Toàn trường)
    fireEvent.click(
      screen.getByRole('button', { name: 'Mặc định (Toàn trường)' }),
    );
    await waitFor(() => {
      expect(
        requestedUrls.some(
          (u) =>
            u.includes('/api/v1/announcements') &&
            u.includes('commonOnly=true'),
        ),
      ).toBe(true);
    });
    expect(window.localStorage.getItem('sgu_notice_scope_v2')).toBe(
      JSON.stringify({ includeCommon: true, facultyIds: [] }),
    );
  });

  it('submits user feedback and surfaces 429 rate-limit message clearly', async () => {
    let feedbackCalls = 0;
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL) => {
        const url = String(input);
        if (url === '/api/v1/public-config')
          return Promise.resolve(jsonResponse(PUBLIC_CONFIG));
        if (url === '/api/v1/faculties')
          return Promise.resolve(jsonResponse(FACULTIES));
        if (url.startsWith('/api/v1/sources'))
          return Promise.resolve(jsonResponse(SOURCES));
        if (url.startsWith('/api/v1/announcements'))
          return Promise.resolve(jsonResponse(PAGE_TWO));
        if (url === '/api/v1/feedback') {
          feedbackCalls += 1;
          if (feedbackCalls === 1) {
            return Promise.resolve(
              jsonResponse(
                {
                  id: 'fb-1',
                  category: 'NEW_SOURCE',
                  status: 'NEW',
                  createdAt: '2026-04-15T02:10:00Z',
                },
                201,
              ),
            );
          }
          return Promise.resolve(
            jsonResponse(
              {
                type: 'about:blank',
                title: 'Too Many Requests',
                status: 429,
                detail: 'Rate limit exceeded',
                code: 'RATE_LIMITED',
              },
              429,
              PROBLEM_HEADERS,
            ),
          );
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(<App />);
    await screen.findByText('Thông báo nghỉ lễ 30/4 và 1/5');

    fireEvent.click(screen.getByRole('button', { name: 'Gửi góp ý nâng cấp' }));
    fireEvent.change(screen.getByLabelText('Chủ đề góp ý'), {
      target: { value: 'NEW_SOURCE' },
    });
    fireEvent.change(screen.getByLabelText('Nội dung bạn muốn cải tiến'), {
      target: { value: 'Mong thêm Page Khoa Ngoại ngữ SGU ạ.' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi góp ý' }));
    expect(
      await screen.findByText(/Góp ý đã được ghi nhận/),
    ).toBeInTheDocument();

    // Close and trigger 429 on second submit
    fireEvent.click(screen.getByRole('button', { name: 'Đóng' }));
    fireEvent.click(screen.getByRole('button', { name: 'Gửi góp ý nâng cấp' }));
    fireEvent.change(screen.getByLabelText('Nội dung bạn muốn cải tiến'), {
      target: { value: 'Góp ý thứ hai bị giới hạn tần suất.' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi góp ý' }));
    expect(await screen.findByText(/chờ khoảng 15 phút/)).toBeInTheDocument();
  });

  it('recovers from boot error on retry and aborts pending requests on unmount', async () => {
    let firstAttempt = true;
    const fetchMock = vi.fn((input: string | URL) => {
      const url = String(input);
      if (firstAttempt) {
        return Promise.reject(new TypeError('offline'));
      }
      if (url === '/api/v1/public-config')
        return Promise.resolve(jsonResponse(PUBLIC_CONFIG));
      if (url === '/api/v1/faculties')
        return Promise.resolve(jsonResponse(FACULTIES));
      if (url.startsWith('/api/v1/sources'))
        return Promise.resolve(jsonResponse(SOURCES));
      return Promise.resolve(jsonResponse(PAGE_TWO));
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<App />);
    expect(
      await screen.findByText(/Chưa kết nối được máy chủ bảng tin/),
    ).toBeInTheDocument();

    firstAttempt = false;
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(
      await screen.findByText('Thông báo nghỉ lễ 30/4 và 1/5'),
    ).toBeInTheDocument();

    // Verify abort on unmount
    const pendingFetch = vi.fn().mockReturnValue(new Promise(() => {}));
    vi.stubGlobal('fetch', pendingFetch);
    const view = render(<App />);
    await waitFor(() => expect(pendingFetch).toHaveBeenCalled());
    const init = pendingFetch.mock.calls[0]?.[1] as RequestInit;
    view.unmount();
    expect(init.signal?.aborted).toBe(true);
  });
});

describe('Hidden Admin UI (/admin)', () => {
  it('authenticates with CSRF, renders XSS-like feedback strictly as plain text, updates status, and logs out', async () => {
    window.history.pushState({}, '', '/admin');
    let loggedIn = false;
    let feedbackItems = [
      {
        id: 'fb-xss-1',
        category: 'FEATURE_REQUEST',
        message: '<script>alert("xss")</script> Thêm tìm kiếm nhanh',
        contact: 'sv@sgu.edu.vn',
        status: 'NEW',
        createdAt: '2026-04-15T02:00:00Z',
      },
    ];
    const csrfHeadersSeen: string[] = [];

    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL, init?: RequestInit) => {
        const url = String(input);
        const method = init?.method ?? 'GET';
        const headers = (init?.headers ?? {}) as Record<string, string>;
        if (url === '/api/admin/auth/session') {
          return Promise.resolve(
            jsonResponse({
              authenticated: loggedIn,
              username: loggedIn ? 'admin' : null,
            }),
          );
        }
        if (url === '/api/admin/auth/csrf') {
          return Promise.resolve(
            jsonResponse({ headerName: 'X-CSRF-TOKEN', token: 'csrf-tok-1' }),
          );
        }
        if (url === '/api/admin/auth/login' && method === 'POST') {
          csrfHeadersSeen.push(headers['X-CSRF-TOKEN'] ?? '');
          loggedIn = true;
          return Promise.resolve(jsonResponse({ authenticated: true }));
        }
        if (url === '/api/admin/auth/logout' && method === 'POST') {
          csrfHeadersSeen.push(headers['X-CSRF-TOKEN'] ?? '');
          loggedIn = false;
          return Promise.resolve(new Response(null, { status: 204 }));
        }
        if (url === '/api/admin/faculties')
          return Promise.resolve(jsonResponse(FACULTIES));
        if (url === '/api/admin/sources')
          return Promise.resolve(jsonResponse([]));
        if (url.startsWith('/api/admin/feedback') && method === 'GET') {
          return Promise.resolve(jsonResponse(feedbackItems));
        }
        if (url === '/api/admin/feedback/fb-xss-1/status' && method === 'PUT') {
          csrfHeadersSeen.push(headers['X-CSRF-TOKEN'] ?? '');
          feedbackItems = feedbackItems.map((f) => ({ ...f, status: 'READ' }));
          return Promise.resolve(jsonResponse(feedbackItems[0]));
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(<App />);

    expect(
      await screen.findByRole('heading', { name: 'Đăng nhập quản trị' }),
    ).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Tên đăng nhập'), {
      target: { value: 'admin' },
    });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), {
      target: { value: 'secret-pass' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    expect(
      await screen.findByRole('heading', { name: 'Quản trị Bảng tin sự kiện' }),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Góp ý người dùng/i }));
    expect(
      await screen.findByText(
        '<script>alert("xss")</script> Thêm tìm kiếm nhanh',
      ),
    ).toBeInTheDocument();
    expect(document.querySelectorAll('script')).toHaveLength(0);

    fireEvent.click(screen.getByRole('button', { name: 'Đánh dấu đã đọc' }));
    expect(await screen.findByText(/Đã chuyển góp ý/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }));
    expect(
      await screen.findByRole('heading', { name: 'Đăng nhập quản trị' }),
    ).toBeInTheDocument();
    expect(csrfHeadersSeen).toEqual(['csrf-tok-1', 'csrf-tok-1', 'csrf-tok-1']);
  });
});
