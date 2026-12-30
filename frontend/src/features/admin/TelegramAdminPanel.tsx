import { useCallback, useEffect, useState } from 'react';
import {
  cancelSubscriberDelivery,
  fetchAdminIntegrationSettings,
  fetchNotificationSummary,
  processDrlBatch,
  retrySubscriberDelivery,
  sendAdminTestEmail,
  sendAdminTestTelegram,
  triggerAllNotificationDispatch,
  updateAdminAiSettings,
  updateAdminMailSettings,
  updateAdminTelegramSettings,
} from '../../lib/api/adminApi';
import { adminErrorMessage } from '../../lib/adminWorkflow';
import type {
  AdminIntegrationSettings,
  AdminNotificationSummary,
  TelegramOutboxState,
} from '../../lib/api/types';

interface TelegramAdminPanelProps {
  onUnauthorized: (err: unknown) => boolean;
}

const DELIVERY_STATES: Array<TelegramOutboxState | ''> = [
  '',
  'PENDING',
  'RETRY',
  'UNCERTAIN',
  'DEAD',
  'SENT',
  'CANCELLED',
];

const AI_MODEL_PRESETS = [
  'gemini-2.5-flash-lite',
  'gemini-2.5-flash',
  'gemini-4-helium',
  'gemini-2.0-flash',
];

function statePillClass(state: TelegramOutboxState): string {
  if (state === 'SENT') return 'pill-ok';
  if (state === 'UNCERTAIN' || state === 'DEAD' || state === 'RETRY') {
    return 'pill-warn';
  }
  return 'pill-muted';
}

export function TelegramAdminPanel({
  onUnauthorized,
}: TelegramAdminPanelProps) {
  const [summary, setSummary] = useState<AdminNotificationSummary | null>(null);
  const [settings, setSettings] = useState<AdminIntegrationSettings | null>(
    null,
  );
  const [stateFilter, setStateFilter] = useState<TelegramOutboxState | ''>('');
  const [testTelegramChatId, setTestTelegramChatId] = useState('');
  const [testEmailAddr, setTestEmailAddr] = useState('');

  // Live Telegram settings form
  const [tgDispatcherEnabled, setTgDispatcherEnabled] = useState(true);
  const [tgBotUsername, setTgBotUsername] = useState('');
  const [tgBotToken, setTgBotToken] = useState('');

  // Live Email SMTP settings form
  const [mailEnabled, setMailEnabled] = useState(false);
  const [mailHost, setMailHost] = useState('smtp.gmail.com');
  const [mailPort, setMailPort] = useState('587');
  const [mailUsername, setMailUsername] = useState('');
  const [mailPassword, setMailPassword] = useState('');
  const [mailFromAddress, setMailFromAddress] = useState('');
  const [mailFromName, setMailFromName] = useState('Bảng tin sự kiện');
  const [mailStartTls, setMailStartTls] = useState(true);
  const [mailSsl, setMailSsl] = useState(false);
  const [mailPublicBaseUrl, setMailPublicBaseUrl] = useState(
    'http://127.0.0.1:5173',
  );

  // Live Gemini DRL AI settings form
  const [aiEnabled, setAiEnabled] = useState(false);
  const [aiModel, setAiModel] = useState('gemini-2.5-flash-lite');
  const [aiApiKey, setAiApiKey] = useState('');
  const [aiDailyBudget, setAiDailyBudget] = useState('30');
  const [aiMinConfidence, setAiMinConfidence] = useState('0.75');

  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [notice, setNotice] = useState<{
    kind: 'success' | 'error';
    text: string;
  } | null>(null);

  const hydrateForms = useCallback((cfg: AdminIntegrationSettings) => {
    setSettings(cfg);
    setTgDispatcherEnabled(cfg.dispatcherEnabled);
    setTgBotUsername(cfg.telegramBotUsername ?? '');
    setTgBotToken('');

    setMailEnabled(cfg.mailEnabled);
    setMailHost(cfg.mailHost ?? '');
    setMailPort(String(cfg.mailPort || 587));
    setMailUsername(cfg.mailUsername ?? '');
    setMailPassword('');
    setMailFromAddress(cfg.mailFromAddress ?? '');
    setMailFromName(cfg.mailFromName || 'Bảng tin sự kiện');
    setMailStartTls(cfg.mailStartTls);
    setMailSsl(cfg.mailSsl);
    setMailPublicBaseUrl(cfg.mailPublicBaseUrl || 'http://127.0.0.1:5173');

    setAiEnabled(cfg.aiEnabled);
    setAiModel(cfg.aiModel || 'gemini-2.5-flash-lite');
    setAiApiKey('');
    setAiDailyBudget(String(cfg.aiDailyBudget || 30));
    setAiMinConfidence(String(cfg.aiMinConfidence || 0.75));
  }, []);

  const load = useCallback(
    async (filter: TelegramOutboxState | '' = stateFilter) => {
      try {
        const [personal, cfg] = await Promise.all([
          fetchNotificationSummary(filter),
          fetchAdminIntegrationSettings(),
        ]);
        setSummary(personal);
        hydrateForms(cfg);
      } catch (err) {
        if (!onUnauthorized(err)) {
          setNotice({ kind: 'error', text: adminErrorMessage(err) });
        }
      }
    },
    [hydrateForms, onUnauthorized, stateFilter],
  );

  useEffect(() => {
    void load(stateFilter);
  }, [load, stateFilter]);

  const handleDispatchPersonal = async () => {
    setBusyKey('dispatch-all');
    setNotice(null);
    try {
      const rep = await triggerAllNotificationDispatch();
      setNotice({
        kind: 'success',
        text: `Đã quét gửi: nhận ${rep.personal.claimed}, gửi thành công ${rep.personal.sent}, thử lại ${rep.personal.retried}, không chắc chắn ${rep.personal.uncertain}, lỗi vĩnh viễn ${rep.personal.dead}.`,
      });
      await load(stateFilter);
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handlePersonalDeliveryAction = async (
    id: string,
    action: 'retry' | 'cancel',
  ) => {
    setBusyKey(`${action}-sub-${id}`);
    setNotice(null);
    try {
      if (action === 'retry') {
        await retrySubscriberDelivery(id);
        setNotice({
          kind: 'success',
          text: 'Đã đưa lượt gửi cá nhân về hàng chờ PENDING.',
        });
      } else {
        await cancelSubscriberDelivery(id);
        setNotice({
          kind: 'success',
          text: 'Đã hủy lượt gửi cá nhân (CANCELLED).',
        });
      }
      await load(stateFilter);
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleTestTelegram = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!testTelegramChatId.trim()) return;
    setBusyKey('test-telegram');
    setNotice(null);
    try {
      const res = await sendAdminTestTelegram(testTelegramChatId.trim());
      setNotice({
        kind: res.delivered ? 'success' : 'error',
        text: res.delivered
          ? `Đã gửi tin Telegram [TEST] thành công (message_id: ${res.messageId ?? 'ok'}).`
          : `Gửi Telegram [TEST] thất bại (${res.errorCode ?? res.status}). Hãy chắc chắn bạn đã bấm Start với Bot.`,
      });
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleTestEmail = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!testEmailAddr.trim()) return;
    setBusyKey('test-email');
    setNotice(null);
    try {
      const res = await sendAdminTestEmail(testEmailAddr.trim());
      setNotice({
        kind: res.delivered ? 'success' : 'error',
        text: res.delivered
          ? `Đã gửi thư Email [TEST] thành công (${res.messageId ?? 'ok'}).`
          : `Gửi thư [TEST] thất bại (${res.errorCode ?? res.status}).`,
      });
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleSaveTelegram = async (
    event: React.FormEvent | null,
    clearBotToken = false,
  ) => {
    event?.preventDefault();
    setBusyKey('save-telegram');
    setNotice(null);
    try {
      const updated = await updateAdminTelegramSettings({
        dispatcherEnabled: tgDispatcherEnabled,
        botUsername: tgBotUsername.trim(),
        botToken: clearBotToken ? '' : tgBotToken.trim(),
        clearBotToken,
      });
      hydrateForms(updated);
      setNotice({
        kind: 'success',
        text: clearBotToken
          ? 'Đã xóa Bot Token Telegram và áp dụng ngay.'
          : 'Đã lưu cấu hình nguồn gửi Telegram Bot (áp dụng ngay, không cần khởi động lại).',
      });
      const personal = await fetchNotificationSummary(stateFilter);
      setSummary(personal);
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleSaveMail = async (
    event: React.FormEvent | null,
    clearPassword = false,
  ) => {
    event?.preventDefault();
    setBusyKey('save-mail');
    setNotice(null);
    try {
      const parsedPort = Number.parseInt(mailPort.trim(), 10);
      const updated = await updateAdminMailSettings({
        enabled: mailEnabled,
        host: mailHost.trim(),
        port: Number.isFinite(parsedPort) ? parsedPort : 587,
        username: mailUsername.trim(),
        password: clearPassword ? '' : mailPassword.trim(),
        clearPassword,
        fromAddress: mailFromAddress.trim(),
        fromName: mailFromName.trim(),
        startTls: mailStartTls,
        ssl: mailSsl,
        publicBaseUrl: mailPublicBaseUrl.trim(),
      });
      hydrateForms(updated);
      setNotice({
        kind: 'success',
        text: clearPassword
          ? 'Đã xóa mật khẩu SMTP và áp dụng ngay.'
          : 'Đã lưu cấu hình nguồn gửi Email SMTP (áp dụng ngay, không cần khởi động lại).',
      });
      const personal = await fetchNotificationSummary(stateFilter);
      setSummary(personal);
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleSaveAi = async (
    event: React.FormEvent | null,
    clearApiKey = false,
  ) => {
    event?.preventDefault();
    setBusyKey('save-ai');
    setNotice(null);
    try {
      const parsedBudget = Number.parseInt(aiDailyBudget.trim(), 10);
      const parsedConfidence = Number.parseFloat(aiMinConfidence.trim());
      const updated = await updateAdminAiSettings({
        enabled: aiEnabled,
        model: aiModel.trim(),
        apiKey: clearApiKey ? '' : aiApiKey.trim(),
        clearApiKey,
        minConfidence: Number.isFinite(parsedConfidence)
          ? parsedConfidence
          : 0.75,
        dailyBudget: Number.isFinite(parsedBudget) ? parsedBudget : 30,
      });
      hydrateForms(updated);
      setNotice({
        kind: 'success',
        text: clearApiKey
          ? 'Đã xóa Gemini API Key và áp dụng ngay.'
          : `Đã lưu cấu hình AI lọc ĐRL (model: ${updated.aiModel}) — áp dụng ngay cho lượt quét tiếp theo.`,
      });
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleRunDrlBatch = async () => {
    setBusyKey('run-drl');
    setNotice(null);
    try {
      const res = await processDrlBatch();
      setNotice({
        kind: 'success',
        text: `Đã chạy bộ lọc ĐRL tự động cho ${res.processed} bài viết chờ/cập nhật model mới.`,
      });
    } catch (err) {
      if (!onUnauthorized(err)) {
        setNotice({ kind: 'error', text: adminErrorMessage(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  return (
    <>
      {notice && (
        <div
          className={`banner ${notice.kind === 'error' ? 'banner--error' : 'banner--success'}`}
          role={notice.kind === 'error' ? 'alert' : 'status'}
          style={{ marginBottom: 16 }}
        >
          <span>{notice.text}</span>
          <button
            type="button"
            className="btn-ghost"
            onClick={() => setNotice(null)}
          >
            Đóng
          </button>
        </div>
      )}

      {summary && (
        <section
          className="admin-card"
          aria-labelledby="sub-personal-heading"
          style={{ marginBottom: 16 }}
        >
          <h2
            id="sub-personal-heading"
            className="modal-title"
            style={{ marginBottom: 10 }}
          >
            Thông báo cá nhân (Telegram Bot &amp; Email SMTP)
          </h2>

          <div
            style={{
              display: 'flex',
              gap: 8,
              flexWrap: 'wrap',
              marginBottom: 12,
            }}
          >
            <span
              className={
                summary.telegramBotConfigured ? 'pill-ok' : 'pill-warn'
              }
            >
              Telegram Bot:{' '}
              {summary.telegramBotConfigured
                ? `@${summary.telegramBotUsername ?? 'đã cấu hình'}`
                : 'Chưa cấu hình'}
            </span>
            <span className={summary.emailConfigured ? 'pill-ok' : 'pill-warn'}>
              Email SMTP:{' '}
              {summary.emailConfigured
                ? (summary.emailHost ?? 'Đã cấu hình')
                : 'Chưa cấu hình'}
            </span>
            {settings && (
              <span
                className={
                  settings.aiEnabled && settings.aiApiKeySet
                    ? 'pill-ok'
                    : 'pill-muted'
                }
              >
                AI ĐRL:{' '}
                {settings.aiEnabled && settings.aiApiKeySet
                  ? settings.aiModel
                  : 'Đang tắt / chưa có key'}
              </span>
            )}
            <span
              className={summary.dispatcherEnabled ? 'pill-ok' : 'pill-muted'}
            >
              Worker gửi nền:{' '}
              {summary.dispatcherEnabled ? 'Đang bật' : 'Đang tắt'}
            </span>
            <span className="pill-ok">
              Đang nhận tin: {summary.activeSubscriptions}
            </span>
            <span className="pill-muted">
              Chờ xác nhận: {summary.pendingVerifySubscriptions}
            </span>
            <span className="pill-muted">
              Đã hủy: {summary.unsubscribedCount}
            </span>
          </div>

          <div
            style={{
              display: 'flex',
              gap: 8,
              flexWrap: 'wrap',
              marginBottom: 12,
            }}
          >
            <span className="code-chip">PENDING: {summary.stats.pending}</span>
            <span className="code-chip">RETRY: {summary.stats.retry}</span>
            <span className="code-chip">SENT: {summary.stats.sent}</span>
            <span className="code-chip">
              UNCERTAIN: {summary.stats.uncertain}
            </span>
            <span className="code-chip">DEAD: {summary.stats.dead}</span>
          </div>

          <div className="admin-actions" style={{ marginBottom: 14 }}>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={busyKey !== null}
              onClick={() => void handleDispatchPersonal()}
            >
              {busyKey === 'dispatch-all' ? 'Đang quét gửi…' : 'Quét gửi ngay'}
            </button>
          </div>

          <div className="admin-form-grid" style={{ marginBottom: 14 }}>
            <form
              onSubmit={handleTestTelegram}
              style={{
                display: 'flex',
                gap: 8,
                flexWrap: 'wrap',
                alignItems: 'center',
              }}
            >
              <input
                type="text"
                inputMode="numeric"
                aria-label="Chat ID nhận tin Telegram thử"
                placeholder="Nhập Chat ID gửi Telegram [TEST]…"
                value={testTelegramChatId}
                disabled={!summary.telegramBotConfigured || busyKey !== null}
                onChange={(e) => setTestTelegramChatId(e.target.value)}
                style={{
                  padding: '6px 10px',
                  borderRadius: 6,
                  border: '1px solid var(--border)',
                  flex: '1 1 180px',
                }}
              />
              <button
                type="submit"
                className="btn btn-secondary btn-sm"
                disabled={!summary.telegramBotConfigured || busyKey !== null}
              >
                {busyKey === 'test-telegram'
                  ? 'Đang gửi…'
                  : 'Gửi Telegram thử [TEST]'}
              </button>
            </form>

            <form
              onSubmit={handleTestEmail}
              style={{
                display: 'flex',
                gap: 8,
                flexWrap: 'wrap',
                alignItems: 'center',
              }}
            >
              <input
                type="email"
                aria-label="Email nhận thư thử"
                placeholder="Nhập email gửi thử [TEST]…"
                value={testEmailAddr}
                disabled={!summary.emailConfigured || busyKey !== null}
                onChange={(e) => setTestEmailAddr(e.target.value)}
                style={{
                  padding: '6px 10px',
                  borderRadius: 6,
                  border: '1px solid var(--border)',
                  flex: '1 1 180px',
                }}
              />
              <button
                type="submit"
                className="btn btn-secondary btn-sm"
                disabled={!summary.emailConfigured || busyKey !== null}
              >
                {busyKey === 'test-email'
                  ? 'Đang gửi…'
                  : 'Gửi Email thử [TEST]'}
              </button>
            </form>
          </div>

          {summary.subscriptions.length > 0 && (
            <div style={{ marginBottom: 14 }}>
              <h3 style={{ margin: '0 0 8px', fontSize: 14 }}>
                Người đăng ký gần nhất (đã che PII)
              </h3>
              <ul className="admin-list">
                {summary.subscriptions.map((sub) => (
                  <li key={sub.id} className="admin-item">
                    <div
                      style={{
                        display: 'flex',
                        gap: 8,
                        flexWrap: 'wrap',
                        alignItems: 'center',
                      }}
                    >
                      <span className="code-chip">{sub.channel}</span>
                      <strong>{sub.maskedDestination}</strong>
                      <span className="code-chip">
                        {sub.scopeMode === 'DRL_ONLY' ? 'Chỉ +ĐRL' : 'Toàn bộ'}
                      </span>
                      <span className="code-chip">
                        {sub.commonOnly
                          ? 'Chỉ Toàn trường'
                          : `Toàn trường + ${sub.facultyCount} khoa`}
                      </span>
                      <span
                        className={
                          sub.status === 'ACTIVE' ? 'pill-ok' : 'pill-muted'
                        }
                      >
                        {sub.status}
                      </span>
                    </div>
                  </li>
                ))}
              </ul>
            </div>
          )}

          <div>
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 10,
                flexWrap: 'wrap',
                marginBottom: 8,
              }}
            >
              <h3 style={{ margin: 0, fontSize: 14 }}>
                Hàng đợi gửi cá nhân ({summary.deliveries.length})
              </h3>
              <div
                className="field"
                style={{ flexDirection: 'row', alignItems: 'center' }}
              >
                <label htmlFor="sub-delivery-filter">Trạng thái:</label>
                <select
                  id="sub-delivery-filter"
                  value={stateFilter}
                  onChange={(e) =>
                    setStateFilter(e.target.value as TelegramOutboxState | '')
                  }
                  style={{ width: 'auto' }}
                >
                  {DELIVERY_STATES.map((st) => (
                    <option key={st || 'ALL'} value={st}>
                      {st || 'Tất cả'}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {summary.deliveries.length === 0 ? (
              <p className="picker-empty" style={{ margin: 0 }}>
                Chưa có lượt gửi cá nhân nào trong bộ lọc này.
              </p>
            ) : (
              <ul className="admin-list">
                {summary.deliveries.map((del) => (
                  <li key={del.id} className="admin-item">
                    <div
                      style={{
                        display: 'flex',
                        gap: 8,
                        flexWrap: 'wrap',
                        alignItems: 'center',
                        marginBottom: 4,
                      }}
                    >
                      <span className="code-chip">{del.channel}</span>
                      <span>{del.maskedDestination}</span>
                      <span className={statePillClass(del.state)}>
                        {del.state}
                      </span>
                      <span className="code-chip">{del.triggerType}</span>
                      {del.lastErrorCode && (
                        <span className="code-chip">{del.lastErrorCode}</span>
                      )}
                    </div>
                    <p style={{ margin: '0 0 6px', fontSize: 13 }}>
                      <strong>{del.sourceName}:</strong> {del.label}
                    </p>
                    <div className="admin-actions">
                      {(del.state === 'RETRY' ||
                        del.state === 'UNCERTAIN' ||
                        del.state === 'DEAD') && (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={busyKey !== null}
                          onClick={() =>
                            void handlePersonalDeliveryAction(del.id, 'retry')
                          }
                        >
                          Gửi lại lượt này
                        </button>
                      )}
                      {(del.state === 'PENDING' ||
                        del.state === 'RETRY' ||
                        del.state === 'UNCERTAIN' ||
                        del.state === 'DEAD') && (
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          disabled={busyKey !== null}
                          onClick={() =>
                            void handlePersonalDeliveryAction(del.id, 'cancel')
                          }
                        >
                          Hủy lượt này
                        </button>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </section>
      )}

      <section
        className="admin-card"
        aria-labelledby="cfg-telegram-heading"
        style={{ marginBottom: 16 }}
      >
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 8,
            flexWrap: 'wrap',
            marginBottom: 10,
          }}
        >
          <h2 id="cfg-telegram-heading" className="modal-title">
            Cấu hình nguồn gửi Telegram Bot
          </h2>
          <span
            className={settings?.telegramBotTokenSet ? 'pill-ok' : 'pill-warn'}
          >
            {settings?.telegramBotTokenSet
              ? 'Bot Token: Đã lưu (mã hóa)'
              : 'Bot Token: Chưa có'}
          </span>
        </div>

        <form
          className="form-stack"
          onSubmit={(e) => void handleSaveTelegram(e, false)}
        >
          <label className="picker-option">
            <input
              type="checkbox"
              checked={tgDispatcherEnabled}
              onChange={(e) => setTgDispatcherEnabled(e.target.checked)}
            />
            <span>Bật worker tự động gửi thông báo nền (mỗi 30 giây)</span>
          </label>

          <div className="admin-form-grid">
            <div className="field">
              <label htmlFor="cfg-tg-username">
                Username Bot Telegram (không có @)
              </label>
              <input
                id="cfg-tg-username"
                type="text"
                placeholder="Ví dụ: sgunotice_bot"
                value={tgBotUsername}
                onChange={(e) => setTgBotUsername(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-tg-token">
                Bot Token mới (để trống nếu giữ nguyên token cũ)
              </label>
              <input
                id="cfg-tg-token"
                type="password"
                autoComplete="new-password"
                placeholder={
                  settings?.telegramBotTokenSet
                    ? 'Đã lưu token — chỉ nhập khi muốn đổi'
                    : 'Dán token từ @BotFather…'
                }
                value={tgBotToken}
                onChange={(e) => setTgBotToken(e.target.value)}
              />
            </div>
          </div>

          <div className="admin-actions">
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={busyKey !== null}
            >
              {busyKey === 'save-telegram'
                ? 'Đang lưu…'
                : 'Lưu cấu hình Telegram'}
            </button>
            {settings?.telegramBotTokenSet && (
              <button
                type="button"
                className="btn btn-danger btn-sm"
                disabled={busyKey !== null}
                onClick={() => void handleSaveTelegram(null, true)}
              >
                Xóa Bot Token
              </button>
            )}
          </div>
        </form>
      </section>

      <section
        className="admin-card"
        aria-labelledby="cfg-mail-heading"
        style={{ marginBottom: 16 }}
      >
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 8,
            flexWrap: 'wrap',
            marginBottom: 10,
          }}
        >
          <h2 id="cfg-mail-heading" className="modal-title">
            Cấu hình nguồn gửi Email (SMTP)
          </h2>
          <span className={settings?.mailPasswordSet ? 'pill-ok' : 'pill-warn'}>
            {settings?.mailPasswordSet
              ? 'Mật khẩu SMTP: Đã lưu (mã hóa)'
              : 'Mật khẩu SMTP: Chưa có'}
          </span>
        </div>

        <form
          className="form-stack"
          onSubmit={(e) => void handleSaveMail(e, false)}
        >
          <label className="picker-option">
            <input
              type="checkbox"
              checked={mailEnabled}
              onChange={(e) => setMailEnabled(e.target.checked)}
            />
            <span>Bật gửi thông báo qua Email (SMTP)</span>
          </label>

          <div className="admin-form-grid">
            <div className="field">
              <label htmlFor="cfg-mail-host">SMTP Host</label>
              <input
                id="cfg-mail-host"
                type="text"
                placeholder="smtp.gmail.com"
                value={mailHost}
                onChange={(e) => setMailHost(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-mail-port">Cổng SMTP (Port)</label>
              <input
                id="cfg-mail-port"
                type="number"
                min={1}
                max={65535}
                value={mailPort}
                onChange={(e) => setMailPort(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-mail-user">Tài khoản SMTP (Username)</label>
              <input
                id="cfg-mail-user"
                type="text"
                placeholder="email-gui-tin@gmail.com"
                value={mailUsername}
                onChange={(e) => setMailUsername(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-mail-pass">
                App Password / Mật khẩu SMTP mới (để trống nếu giữ nguyên)
              </label>
              <input
                id="cfg-mail-pass"
                type="password"
                autoComplete="new-password"
                placeholder={
                  settings?.mailPasswordSet
                    ? 'Đã lưu mật khẩu — chỉ nhập khi muốn đổi'
                    : 'Nhập mật khẩu ứng dụng 16 ký tự…'
                }
                value={mailPassword}
                onChange={(e) => setMailPassword(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-mail-from">
                Địa chỉ Email gửi (From Address)
              </label>
              <input
                id="cfg-mail-from"
                type="email"
                placeholder="email-gui-tin@gmail.com"
                value={mailFromAddress}
                onChange={(e) => setMailFromAddress(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-mail-from-name">Tên người gửi hiển thị</label>
              <input
                id="cfg-mail-from-name"
                type="text"
                placeholder="Bảng tin sự kiện"
                value={mailFromName}
                onChange={(e) => setMailFromName(e.target.value)}
              />
            </div>
          </div>

          <div className="field">
            <label htmlFor="cfg-mail-base-url">
              URL trang web công khai (tạo liên kết xác nhận &amp; hủy 1 chạm)
            </label>
            <input
              id="cfg-mail-base-url"
              type="url"
              placeholder="http://127.0.0.1:5173"
              value={mailPublicBaseUrl}
              onChange={(e) => setMailPublicBaseUrl(e.target.value)}
            />
          </div>

          <div style={{ display: 'flex', gap: 16, flexWrap: 'wrap' }}>
            <label className="picker-option">
              <input
                type="checkbox"
                checked={mailStartTls}
                onChange={(e) => {
                  setMailStartTls(e.target.checked);
                  if (e.target.checked) setMailSsl(false);
                }}
              />
              <span>Dùng STARTTLS (cổng 587)</span>
            </label>
            <label className="picker-option">
              <input
                type="checkbox"
                checked={mailSsl}
                onChange={(e) => {
                  setMailSsl(e.target.checked);
                  if (e.target.checked) setMailStartTls(false);
                }}
              />
              <span>Dùng SSL/TLS trực tiếp (cổng 465)</span>
            </label>
          </div>

          <div className="admin-actions">
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={busyKey !== null}
            >
              {busyKey === 'save-mail' ? 'Đang lưu…' : 'Lưu cấu hình Email'}
            </button>
            {settings?.mailPasswordSet && (
              <button
                type="button"
                className="btn btn-danger btn-sm"
                disabled={busyKey !== null}
                onClick={() => void handleSaveMail(null, true)}
              >
                Xóa mật khẩu SMTP
              </button>
            )}
          </div>
        </form>
      </section>

      <section className="admin-card" aria-labelledby="cfg-ai-heading">
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 8,
            flexWrap: 'wrap',
            marginBottom: 10,
          }}
        >
          <h2 id="cfg-ai-heading" className="modal-title">
            Cấu hình AI lọc điểm rèn luyện (Gemini)
          </h2>
          <span className={settings?.aiApiKeySet ? 'pill-ok' : 'pill-warn'}>
            {settings?.aiApiKeySet
              ? 'API Key: Đã lưu (mã hóa)'
              : 'API Key: Chưa có'}
          </span>
        </div>

        <form
          className="form-stack"
          onSubmit={(e) => void handleSaveAi(e, false)}
        >
          <label className="picker-option">
            <input
              type="checkbox"
              checked={aiEnabled}
              onChange={(e) => setAiEnabled(e.target.checked)}
            />
            <span>
              Bật lớp AI phân loại bài vùng xám ĐRL (chỉ gọi khi bộ luật chưa
              chắc chắn)
            </span>
          </label>

          <div className="admin-form-grid">
            <div className="field">
              <label htmlFor="cfg-ai-model">Tên Model Gemini</label>
              <input
                id="cfg-ai-model"
                type="text"
                list="gemini-model-presets"
                placeholder="gemini-2.5-flash-lite"
                value={aiModel}
                onChange={(e) => setAiModel(e.target.value)}
              />
              <datalist id="gemini-model-presets">
                {AI_MODEL_PRESETS.map((preset) => (
                  <option key={preset} value={preset} />
                ))}
              </datalist>
            </div>

            <div className="field">
              <label htmlFor="cfg-ai-key">
                Gemini API Key mới (để trống nếu giữ nguyên key cũ)
              </label>
              <input
                id="cfg-ai-key"
                type="password"
                autoComplete="new-password"
                placeholder={
                  settings?.aiApiKeySet
                    ? 'Đã lưu API Key — chỉ nhập khi muốn đổi'
                    : 'Dán AIza… từ Google AI Studio'
                }
                value={aiApiKey}
                onChange={(e) => setAiApiKey(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-ai-budget">
                Giới hạn số bài gọi AI / ngày (1–500)
              </label>
              <input
                id="cfg-ai-budget"
                type="number"
                min={1}
                max={500}
                value={aiDailyBudget}
                onChange={(e) => setAiDailyBudget(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="cfg-ai-confidence">
                Ngưỡng tin cậy tối thiểu (0.50–0.99)
              </label>
              <input
                id="cfg-ai-confidence"
                type="number"
                step="0.01"
                min={0.5}
                max={0.99}
                value={aiMinConfidence}
                onChange={(e) => setAiMinConfidence(e.target.value)}
              />
            </div>
          </div>

          <div className="admin-actions">
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={busyKey !== null}
            >
              {busyKey === 'save-ai' ? 'Đang lưu…' : 'Lưu cấu hình AI'}
            </button>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled={busyKey !== null}
              onClick={() => void handleRunDrlBatch()}
            >
              {busyKey === 'run-drl'
                ? 'Đang phân loại…'
                : 'Phân loại lại bài chờ ngay'}
            </button>
            {settings?.aiApiKeySet && (
              <button
                type="button"
                className="btn btn-danger btn-sm"
                disabled={busyKey !== null}
                onClick={() => void handleSaveAi(null, true)}
              >
                Xóa API Key
              </button>
            )}
          </div>
        </form>

        <p className="picker-empty" style={{ marginTop: 12, marginBottom: 0 }}>
          Mọi Token, mật khẩu SMTP và API Key lưu tại đây được mã hóa
          AES-256-GCM trong PostgreSQL và áp dụng ngay không cần khởi động lại.
          {settings && !settings.persistentEncryptionKeyConfigured
            ? ' Cảnh báo: máy chủ chưa đặt khóa bền vững APP_CURSOR_HMAC_SECRET nên secret lưu qua giao diện sẽ mất khi restart.'
            : ''}
        </p>
      </section>
    </>
  );
}
