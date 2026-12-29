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

describe('NotificationSubscribeCard (Telegram Chat ID & Email + ALL/DRL_ONLY)', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    window.localStorage.clear();
    window.history.replaceState({}, '', '/');
  });

  it('shows Chưa kích hoạt and disabled submit when channels are not configured', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse({
            telegramEnabled: false,
            telegramBotUsername: null,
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
    expect(
      screen.getByRole('button', { name: /Chưa kích hoạt/i }),
    ).toBeDisabled();
  });

  it('lets user pick Email + Chỉ thông báo +ĐRL, requests code with selected faculties, and verifies 6-digit code', async () => {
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

    // Wait for config to activate
    expect(
      await screen.findByRole('button', { name: 'Gửi mã xác nhận' }),
    ).toBeEnabled();

    // Switch to Email tab and choose Chỉ thông báo +ĐRL
    fireEvent.click(screen.getByRole('tab', { name: /Email/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Chỉ thông báo +ĐRL' }));
    fireEvent.change(screen.getByLabelText(/Địa chỉ Email/i), {
      target: { value: 'sv.cntt@gmail.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi mã xác nhận' }));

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
      screen.getByRole('button', { name: 'Đổi mục nhận hoặc địa chỉ khác' }),
    );
    expect(screen.getByLabelText(/Địa chỉ Email/i)).toBeInTheDocument();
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

  it('auto-selects Email tab when only Email is enabled on the server', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse({
            telegramEnabled: false,
            telegramBotUsername: null,
            emailEnabled: true,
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

    expect(
      await screen.findByLabelText(/Địa chỉ Email nhận thông báo/i),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Gửi mã xác nhận' }),
    ).toBeEnabled();
  });
});
