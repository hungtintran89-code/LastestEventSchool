import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { TelegramAdminPanel } from '../../src/features/admin/TelegramAdminPanel';
import { TelegramCard } from '../../src/features/telegram/TelegramCard';

const JSON_HEADERS = { 'Content-Type': 'application/json' };

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: JSON_HEADERS });
}

describe('TelegramCard (public CTA)', () => {
  it('renders active safe HTTPS link when telegramEnabled=true with valid URL', () => {
    render(
      <TelegramCard
        config={{
          facultyKey: 'sgu-cntt',
          facultyName: 'Khoa CNTT',
          telegramEnabled: true,
          telegramChannelUrl: 'https://t.me/sgu_cntt_demo',
        }}
      />,
    );
    const link = screen.getByRole('link', { name: /Mở kênh Telegram/i });
    expect(link).toHaveAttribute('href', 'https://t.me/sgu_cntt_demo');
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('stays disabled when telegramEnabled=false or URL is unsafe', () => {
    render(
      <TelegramCard
        config={{
          facultyKey: 'sgu-cntt',
          facultyName: 'Khoa CNTT',
          telegramEnabled: true,
          telegramChannelUrl: 'javascript:alert(1)',
        }}
      />,
    );
    expect(
      screen.getByRole('button', { name: /Chưa kích hoạt/i }),
    ).toBeDisabled();
  });
});

describe('TelegramAdminPanel (/admin Thông báo & AI tab)', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows personal notifications + live Telegram/Mail/AI settings without legacy channel boxes, retries delivery, tests Telegram, and updates AI model', async () => {
    let deliveryState = 'UNCERTAIN';
    let aiModel = 'gemini-4-helium';
    const csrfTokens: string[] = [];
    let capturedAiPayload: Record<string, unknown> | null = null;

    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL, init?: RequestInit) => {
        const url = String(input);
        const method = init?.method ?? 'GET';
        const headers = (init?.headers ?? {}) as Record<string, string>;
        if (url === '/api/admin/auth/csrf') {
          return Promise.resolve(
            jsonResponse({ headerName: 'X-CSRF-TOKEN', token: 'cfg-csrf-1' }),
          );
        }
        if (url.startsWith('/api/admin/notifications/summary')) {
          return Promise.resolve(
            jsonResponse({
              telegramBotConfigured: true,
              telegramBotUsername: 'sgunotice_bot',
              emailConfigured: true,
              emailHost: 'smtp.gmail.com',
              dispatcherEnabled: true,
              activeSubscriptions: 2,
              pendingVerifySubscriptions: 0,
              unsubscribedCount: 0,
              stats: {
                pending: deliveryState === 'PENDING' ? 1 : 0,
                processing: 0,
                retry: 0,
                sent: 3,
                uncertain: deliveryState === 'UNCERTAIN' ? 1 : 0,
                dead: 0,
                cancelled: 0,
              },
              subscriptions: [
                {
                  id: '11111111-1111-4111-8111-111111111111',
                  channel: 'EMAIL',
                  maskedDestination: 'hu***@gmail.com',
                  scopeMode: 'ALL',
                  commonOnly: false,
                  facultyCount: 1,
                  status: 'ACTIVE',
                  createdAt: '2026-12-29T12:00:00Z',
                  activatedAt: '2026-12-29T12:01:00Z',
                },
              ],
              deliveries: [
                {
                  id: '99999999-9999-4999-8999-999999999991',
                  subscriptionId: '11111111-1111-4111-8111-111111111111',
                  channel: 'TELEGRAM',
                  maskedDestination: '***4321',
                  announcementId: '88888888-8888-4888-8888-888888888881',
                  sourceName: 'Trường Đại học Sài Gòn',
                  label: 'Thông báo lịch thi cuối kỳ',
                  originalUrl:
                    'https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/1',
                  triggerType: 'NEW_POST',
                  state: deliveryState,
                  attempts: 1,
                  createdAt: '2026-12-29T12:06:00Z',
                  nextAttemptAt: '2026-12-29T12:06:00Z',
                  providerMessageId: null,
                  sentAt: null,
                  lastErrorCode:
                    deliveryState === 'UNCERTAIN'
                      ? 'TELEGRAM_TIMEOUT_UNCERTAIN'
                      : null,
                },
              ],
            }),
          );
        }
        if (url === '/api/admin/settings' && method === 'GET') {
          return Promise.resolve(
            jsonResponse({
              dispatcherEnabled: true,
              telegramBotUsername: 'sgunotice_bot',
              telegramBotTokenSet: true,
              mailEnabled: true,
              mailHost: 'smtp.gmail.com',
              mailPort: 587,
              mailUsername: 'sender@gmail.com',
              mailFromAddress: 'sender@gmail.com',
              mailFromName: 'Bảng tin sự kiện',
              mailStartTls: true,
              mailSsl: false,
              mailPublicBaseUrl: 'http://127.0.0.1:5173',
              mailPasswordSet: true,
              aiEnabled: true,
              aiModel,
              aiMinConfidence: 0.75,
              aiDailyBudget: 30,
              aiApiKeySet: true,
              persistentEncryptionKeyConfigured: true,
            }),
          );
        }
        if (
          url ===
            '/api/admin/notifications/deliveries/99999999-9999-4999-8999-999999999991/retry' &&
          method === 'POST'
        ) {
          csrfTokens.push(headers['X-CSRF-TOKEN'] ?? '');
          deliveryState = 'PENDING';
          return Promise.resolve(
            jsonResponse({
              id: '99999999-9999-4999-8999-999999999991',
              state: 'PENDING',
            }),
          );
        }
        if (
          url === '/api/admin/notifications/test-telegram' &&
          method === 'POST'
        ) {
          csrfTokens.push(headers['X-CSRF-TOKEN'] ?? '');
          return Promise.resolve(
            jsonResponse({
              delivered: true,
              status: 'SENT',
              messageId: '4201',
              errorCode: null,
            }),
          );
        }
        if (url === '/api/admin/settings/ai' && method === 'PUT') {
          csrfTokens.push(headers['X-CSRF-TOKEN'] ?? '');
          capturedAiPayload = JSON.parse(String(init?.body ?? '{}')) as Record<
            string,
            unknown
          >;
          aiModel = String(capturedAiPayload.model ?? aiModel);
          return Promise.resolve(
            jsonResponse({
              dispatcherEnabled: true,
              telegramBotUsername: 'sgunotice_bot',
              telegramBotTokenSet: true,
              mailEnabled: true,
              mailHost: 'smtp.gmail.com',
              mailPort: 587,
              mailUsername: 'sender@gmail.com',
              mailFromAddress: 'sender@gmail.com',
              mailFromName: 'Bảng tin sự kiện',
              mailStartTls: true,
              mailSsl: false,
              mailPublicBaseUrl: 'http://127.0.0.1:5173',
              mailPasswordSet: true,
              aiEnabled: true,
              aiModel,
              aiMinConfidence: 0.75,
              aiDailyBudget: 30,
              aiApiKeySet: true,
              persistentEncryptionKeyConfigured: true,
            }),
          );
        }
        return Promise.resolve(jsonResponse({}, 404));
      }),
    );

    render(<TelegramAdminPanel onUnauthorized={() => false} />);

    expect(
      await screen.findByText('TELEGRAM_TIMEOUT_UNCERTAIN'),
    ).toBeInTheDocument();
    expect(
      screen.queryByText(/Cấu hình kênh & Outbox Telegram/i),
    ).not.toBeInTheDocument();
    expect(
      screen.getByText('Cấu hình nguồn gửi Telegram Bot'),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Cấu hình nguồn gửi Email (SMTP)'),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Cấu hình AI lọc điểm rèn luyện (Gemini)'),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Gửi lại lượt này' }));
    expect(
      await screen.findByText(/Đã đưa lượt gửi cá nhân về hàng chờ PENDING/),
    ).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Chat ID nhận tin Telegram thử'), {
      target: { value: '123456789' },
    });
    fireEvent.click(
      screen.getByRole('button', { name: 'Gửi Telegram thử [TEST]' }),
    );
    expect(await screen.findByText(/message_id: 4201/)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Tên Model Gemini'), {
      target: { value: 'gemini-2.5-flash' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình AI' }));
    expect(
      await screen.findByText(/model: gemini-2\.5-flash/),
    ).toBeInTheDocument();

    expect(capturedAiPayload).toMatchObject({
      enabled: true,
      model: 'gemini-2.5-flash',
      apiKey: '',
      clearApiKey: false,
    });
    expect(csrfTokens).toEqual(['cfg-csrf-1', 'cfg-csrf-1', 'cfg-csrf-1']);
  });
});
