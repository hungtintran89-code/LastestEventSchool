import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { NotificationSubscribeCard } from '../../src/features/telegram/NotificationSubscribeCard';

const JSON_HEADERS = { 'Content-Type': 'application/json' };
const CNTT_ID = '11111111-1111-4111-8111-111111111111';
const FACULTIES = [
  {
    id: CNTT_ID,
    key: 'sgu-cntt',
    name: 'Khoa Công nghệ Thông tin',
  },
];

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: JSON_HEADERS });
}

describe('NotificationSubscribeCard (Locked Telegram + Email Subscribe/Unsubscribe 6-digit code)', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    window.localStorage.clear();
    window.history.replaceState({}, '', '/');
  });

  it('locks Telegram tab, defaults to Email, and disables actions when SMTP is not configured', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse({
            telegramEnabled: true,
            telegramBotUsername: 'sgunotice_bot',
            emailEnabled: false,
          }),
        ),
      ),
    );

    render(
      <NotificationSubscribeCard
        faculties={FACULTIES}
        selectedFacultyIds={[CNTT_ID]}
      />,
    );

    expect(await screen.findByText('Chưa kích hoạt')).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /Telegram/i })).toBeDisabled();
    expect(screen.getByRole('tab', { name: /Email/i })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    expect(screen.getByRole('button', { name: /Gửi mã nhận/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Gửi mã hủy/i })).toBeDisabled();
  });

  it('supports symmetrical Gửi mã nhận and 6-digit activation flow', async () => {
    let capturedRequest: Record<string, unknown> | null = null;
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL, init?: RequestInit) => {
        const url = String(input);
        if (url === '/api/v1/subscriptions/config') {
          return Promise.resolve(
            jsonResponse({
              telegramEnabled: true,
              telegramBotUsername: 'sgunotice_bot',
              emailEnabled: true,
            }),
          );
        }
        if (url === '/api/v1/subscriptions/request') {
          capturedRequest = JSON.parse(String(init?.body ?? '{}')) as Record<
            string,
            unknown
          >;
          return Promise.resolve(
            jsonResponse(
              {
                subscriptionId: '99999999-9999-4999-8999-999999999999',
                channel: 'EMAIL',
                maskedDestination: 'sv***@gmail.com',
                scopeMode: 'DRL_ONLY',
                commonOnly: false,
                status: 'PENDING_VERIFY',
                expiresAt: '2026-12-29T15:00:00Z',
              },
              202,
            ),
          );
        }
        if (url === '/api/v1/subscriptions/verify') {
          return Promise.resolve(
            jsonResponse({
              subscriptionId: '99999999-9999-4999-8999-999999999999',
              channel: 'EMAIL',
              maskedDestination: 'sv***@gmail.com',
              scopeMode: 'DRL_ONLY',
              commonOnly: false,
              status: 'ACTIVE',
              expiresAt: null,
            }),
          );
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(
      <NotificationSubscribeCard
        faculties={FACULTIES}
        selectedFacultyIds={[CNTT_ID]}
      />,
    );

    expect(
      await screen.findByRole('button', { name: 'Gửi mã nhận' }),
    ).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Gửi mã hủy' })).toBeEnabled();

    fireEvent.click(screen.getByRole('button', { name: 'Chỉ thông báo +ĐRL' }));
    fireEvent.change(screen.getByLabelText(/Địa chỉ Email/i), {
      target: { value: 'sv.cntt@gmail.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi mã nhận' }));

    expect(
      await screen.findByLabelText(/Nhập mã xác nhận 6 số/i),
    ).toBeInTheDocument();
    expect(capturedRequest).toMatchObject({
      channel: 'EMAIL',
      destination: 'sv.cntt@gmail.com',
      scopeMode: 'DRL_ONLY',
      facultyIds: [CNTT_ID],
      commonOnly: false,
    });

    fireEvent.change(screen.getByLabelText(/Nhập mã xác nhận 6 số/i), {
      target: { value: '123456' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận kích hoạt' }));
    expect(
      await screen.findByText(/Kích hoạt thành công/i),
    ).toBeInTheDocument();
    expect(screen.getByText('Đang bật thông báo')).toBeInTheDocument();
    expect(screen.queryByLabelText(/Địa chỉ Email/i)).not.toBeInTheDocument();

    fireEvent.click(
      screen.getByRole('button', { name: 'Đổi mục nhận hoặc hủy đăng ký' }),
    );
    expect(screen.getByLabelText(/Địa chỉ Email/i)).toBeInTheDocument();
  });

  it('supports symmetrical Gửi mã hủy: reports unregistered email clearly and confirms 6-digit unsubscribe code', async () => {
    let unsubAttempt = 0;
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL) => {
        const url = String(input);
        if (url === '/api/v1/subscriptions/config') {
          return Promise.resolve(
            jsonResponse({
              telegramEnabled: false,
              telegramBotUsername: null,
              emailEnabled: true,
            }),
          );
        }
        if (url === '/api/v1/subscriptions/unsubscribe-request') {
          unsubAttempt++;
          if (unsubAttempt === 1) {
            return Promise.resolve(
              jsonResponse(
                {
                  code: 'SUBSCRIPTION_NOT_FOUND',
                  title: 'Not found',
                  detail: 'Subscription not found',
                },
                404,
              ),
            );
          }
          return Promise.resolve(
            jsonResponse(
              {
                subscriptionId: '99999999-9999-4999-8999-999999999999',
                channel: 'EMAIL',
                maskedDestination: 'sv***@gmail.com',
                scopeMode: 'ALL',
                commonOnly: false,
                status: 'PENDING_UNSUBSCRIBE',
                expiresAt: '2026-12-30T15:00:00Z',
              },
              202,
            ),
          );
        }
        if (url === '/api/v1/subscriptions/unsubscribe-verify') {
          return Promise.resolve(
            jsonResponse({
              subscriptionId: '99999999-9999-4999-8999-999999999999',
              channel: 'EMAIL',
              maskedDestination: 'sv***@gmail.com',
              scopeMode: 'ALL',
              commonOnly: false,
              status: 'UNSUBSCRIBED',
              expiresAt: null,
            }),
          );
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(
      <NotificationSubscribeCard
        faculties={FACULTIES}
        selectedFacultyIds={[CNTT_ID]}
      />,
    );

    expect(
      await screen.findByRole('button', { name: 'Gửi mã hủy' }),
    ).toBeEnabled();

    // 1. Unregistered email -> clear Vietnamese message
    fireEvent.change(screen.getByLabelText(/Địa chỉ Email/i), {
      target: { value: 'chua.dki@gmail.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi mã hủy' }));
    expect(
      await screen.findByText('Email này hiện chưa đăng ký nhận thông báo.'),
    ).toBeInTheDocument();

    // 2. Registered email -> sends 6-digit code and verifies unsubscribe
    fireEvent.change(screen.getByLabelText(/Địa chỉ Email/i), {
      target: { value: 'sv.cntt@gmail.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi mã hủy' }));
    expect(
      await screen.findByLabelText(/Nhập mã xác nhận HỦY 6 số/i),
    ).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Nhập mã xác nhận HỦY 6 số/i), {
      target: { value: '654321' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận hủy tin' }));
    expect(
      await screen.findByText(/Đã hủy nhận thông báo cho sv\*\*\*@gmail\.com/i),
    ).toBeInTheDocument();
  });

  it('automatically handles ?unsub= token from email link and clears query string', async () => {
    window.history.replaceState({}, '', '/?unsub=test-unsub-token-123');
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL) => {
        const url = String(input);
        if (url === '/api/v1/subscriptions/config') {
          return Promise.resolve(
            jsonResponse({
              telegramEnabled: false,
              telegramBotUsername: null,
              emailEnabled: true,
            }),
          );
        }
        if (url === '/api/v1/subscriptions/unsubscribe') {
          return Promise.resolve(
            jsonResponse({
              subscriptionId: '99999999-9999-4999-8999-999999999998',
              channel: 'EMAIL',
              maskedDestination: 'sv***@gmail.com',
              scopeMode: 'ALL',
              commonOnly: true,
              status: 'UNSUBSCRIBED',
              expiresAt: null,
            }),
          );
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(
      <NotificationSubscribeCard
        faculties={FACULTIES}
        selectedFacultyIds={[]}
      />,
    );

    expect(
      await screen.findByText(/Đã hủy nhận thông báo cho sv\*\*\*@gmail\.com/i),
    ).toBeInTheDocument();
    expect(window.location.search).toBe('');
  });

  it('sends includeCommon=false when Toàn trường is disabled and blocks subscribe on empty scope', async () => {
    let capturedRequest: Record<string, unknown> | null = null;
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL, init?: RequestInit) => {
        const url = String(input);
        if (url === '/api/v1/subscriptions/config') {
          return Promise.resolve(
            jsonResponse({
              telegramEnabled: false,
              telegramBotUsername: null,
              emailEnabled: true,
            }),
          );
        }
        if (url === '/api/v1/subscriptions/request') {
          capturedRequest = JSON.parse(String(init?.body ?? '{}')) as Record<
            string,
            unknown
          >;
          return Promise.resolve(
            jsonResponse(
              {
                subscriptionId: '99999999-9999-4999-8999-999999999997',
                channel: 'EMAIL',
                maskedDestination: 'ex***@gmail.com',
                scopeMode: 'ALL',
                commonOnly: false,
                status: 'PENDING_VERIFY',
                expiresAt: '2026-12-30T16:30:00Z',
              },
              202,
            ),
          );
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    const { rerender } = render(
      <NotificationSubscribeCard
        faculties={FACULTIES}
        includeCommon={false}
        selectedFacultyIds={[]}
      />,
    );

    expect(
      await screen.findByRole('button', { name: 'Gửi mã hủy' }),
    ).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Gửi mã nhận' })).toBeDisabled();

    rerender(
      <NotificationSubscribeCard
        faculties={FACULTIES}
        includeCommon={false}
        selectedFacultyIds={[CNTT_ID]}
      />,
    );

    expect(screen.getByText('Khoa Công nghệ Thông tin')).toBeInTheDocument();
    expect(screen.queryByText(/Toàn trường \+/)).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Địa chỉ Email/i), {
      target: { value: 'ext.user@gmail.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi mã nhận' }));

    expect(
      await screen.findByLabelText(/Nhập mã xác nhận 6 số/i),
    ).toBeInTheDocument();
    expect(capturedRequest).toMatchObject({
      channel: 'EMAIL',
      destination: 'ext.user@gmail.com',
      facultyIds: [CNTT_ID],
      commonOnly: false,
      includeCommon: false,
    });
  });
});
