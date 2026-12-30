import { useEffect, useState } from 'react';
import { MailIcon, SendIcon } from '../../components/Icons';
import { ApiError } from '../../lib/api/client';
import {
  fetchSubscriptionConfig,
  requestSubscription,
  unsubscribeNotification,
  verifySubscription,
} from '../../lib/api/publicApi';
import type {
  FacultyItem,
  SubscriptionChannel,
  SubscriptionConfig,
  SubscriptionReceipt,
  SubscriptionScopeMode,
} from '../../lib/api/types';

interface NotificationSubscribeCardProps {
  faculties: FacultyItem[];
  selectedFacultyIds: string[];
}

interface StoredActiveSub {
  channel: SubscriptionChannel;
  maskedDestination: string;
  scopeMode: SubscriptionScopeMode;
  scopeSummary: string;
}

const STORAGE_KEY = 'sgu_notice_active_subs_v1';

const DEFAULT_CONFIG: SubscriptionConfig = {
  telegramEnabled: false,
  telegramBotUsername: null,
  emailEnabled: false,
};

function loadStoredSubs(): Partial<
  Record<SubscriptionChannel, StoredActiveSub>
> {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Partial<
      Record<SubscriptionChannel, StoredActiveSub>
    >;
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch {
    return {};
  }
}

function saveStoredSubs(
  next: Partial<Record<SubscriptionChannel, StoredActiveSub>>,
): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // Ignore storage quota errors in private browsing modes.
  }
}

function friendlySubError(err: unknown): string {
  if (err instanceof ApiError) {
    switch (err.code) {
      case 'INVALID_TELEGRAM_CHAT_ID':
        return 'Chat ID Telegram phải là dãy số hợp lệ (5–20 chữ số, có thể bắt đầu bằng dấu -).';
      case 'INVALID_EMAIL':
        return 'Địa chỉ email chưa đúng định dạng.';
      case 'TELEGRAM_CHAT_UNREACHABLE':
        return 'Bot chưa nhắn được tới Chat ID này. Hãy mở Bot trên Telegram bấm Start trước rồi thử lại.';
      case 'TELEGRAM_NOT_CONFIGURED':
        return 'Kênh Bot Telegram chưa được cấu hình trên máy chủ.';
      case 'EMAIL_NOT_CONFIGURED':
        return 'Máy chủ gửi Email (SMTP) chưa được cấu hình.';
      case 'SUBSCRIPTION_RATE_LIMITED':
        return 'Bạn vừa gửi quá nhiều yêu cầu. Vui lòng thử lại sau ít phút.';
      case 'VERIFICATION_CODE_MISMATCH':
        return 'Mã xác nhận 6 số chưa đúng. Vui lòng kiểm tra lại.';
      case 'VERIFICATION_EXPIRED':
        return 'Mã xác nhận đã hết hạn. Hãy bấm gửi lại mã mới.';
      case 'VERIFICATION_ATTEMPTS_EXCEEDED':
        return 'Bạn đã nhập sai quá số lần cho phép. Hãy yêu cầu mã mới.';
      case 'SUBSCRIPTION_NOT_FOUND':
        return 'Không tìm thấy đăng ký hoặc liên kết hủy không còn hợp lệ.';
      default:
        return (
          err.message || 'Không thể xử lý yêu cầu lúc này. Vui lòng thử lại.'
        );
    }
  }
  return 'Không thể kết nối máy chủ. Vui lòng thử lại.';
}

export function NotificationSubscribeCard({
  faculties,
  selectedFacultyIds,
}: NotificationSubscribeCardProps) {
  const [subConfig, setSubConfig] =
    useState<SubscriptionConfig>(DEFAULT_CONFIG);
  const [channel, setChannel] = useState<SubscriptionChannel>('TELEGRAM');
  const [scopeMode, setScopeMode] = useState<SubscriptionScopeMode>('ALL');
  const [destination, setDestination] = useState('');
  const [website, setWebsite] = useState('');
  const [pendingReceipt, setPendingReceipt] =
    useState<SubscriptionReceipt | null>(null);
  const [activeSubs, setActiveSubs] = useState<
    Partial<Record<SubscriptionChannel, StoredActiveSub>>
  >(() => loadStoredSubs());
  const [editingActive, setEditingActive] = useState(false);
  const [verifyCode, setVerifyCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{
    kind: 'success' | 'error';
    text: string;
  } | null>(null);

  const selectedFacultyNames = faculties
    .filter((f) => selectedFacultyIds.includes(f.id))
    .map((f) => f.name);
  const scopeSummary =
    selectedFacultyNames.length === 0
      ? 'Chỉ Toàn trường'
      : `Toàn trường + ${selectedFacultyNames.join(', ')}`;

  useEffect(() => {
    const controller = new AbortController();
    fetchSubscriptionConfig(controller.signal)
      .then((cfg) => {
        if (controller.signal.aborted) return;
        setSubConfig(cfg);
        if (!cfg.telegramEnabled && cfg.emailEnabled) {
          setChannel('EMAIL');
        }
      })
      .catch(() => {
        // Fallback safely to unconfigured state when endpoint is absent in isolated mocks.
      });
    return () => controller.abort();
  }, []);

  // Automatically process 1-click email verification (?verifySub=) or unsubscribe (?unsub=).
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const verifyToken = params.get('verifySub');
    const unsubToken = params.get('unsub');
    if (!verifyToken && !unsubToken) return;

    const cleanUrl = `${window.location.pathname}${window.location.hash}`;
    window.history.replaceState({}, '', cleanUrl);

    if (verifyToken) {
      setBusy(true);
      verifySubscription({ token: verifyToken })
        .then((res) => {
          setChannel(res.channel);
          setPendingReceipt(null);
          setEditingActive(false);
          const entry: StoredActiveSub = {
            channel: res.channel,
            maskedDestination: res.maskedDestination,
            scopeMode: res.scopeMode,
            scopeSummary: res.commonOnly
              ? 'Chỉ Toàn trường'
              : 'Toàn trường + Khoa đã chọn',
          };
          setActiveSubs((prev) => {
            const next = { ...prev, [res.channel]: entry };
            saveStoredSubs(next);
            return next;
          });
          setFeedback({
            kind: 'success',
            text: `Đã xác nhận nhận thông báo qua ${res.channel === 'EMAIL' ? 'Email' : 'Telegram'} (${res.maskedDestination}) — mục: ${res.scopeMode === 'DRL_ONLY' ? 'Chỉ +ĐRL' : 'Toàn bộ thông báo'}.`,
          });
        })
        .catch((err) => {
          setFeedback({ kind: 'error', text: friendlySubError(err) });
        })
        .finally(() => setBusy(false));
    } else if (unsubToken) {
      setBusy(true);
      unsubscribeNotification(unsubToken)
        .then((res) => {
          setChannel(res.channel);
          setPendingReceipt(null);
          setEditingActive(false);
          setActiveSubs((prev) => {
            const next = { ...prev };
            delete next[res.channel];
            saveStoredSubs(next);
            return next;
          });
          setFeedback({
            kind: 'success',
            text: `Đã hủy nhận thông báo cho ${res.maskedDestination}.`,
          });
        })
        .catch((err) => {
          setFeedback({ kind: 'error', text: friendlySubError(err) });
        })
        .finally(() => setBusy(false));
    }
  }, []);

  const channelReady =
    channel === 'TELEGRAM' ? subConfig.telegramEnabled : subConfig.emailEnabled;
  const activeForChannel = activeSubs[channel] ?? null;

  const handleRequest = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!channelReady || busy) return;
    setBusy(true);
    setFeedback(null);
    try {
      const receipt = await requestSubscription({
        channel,
        destination: destination.trim(),
        scopeMode,
        facultyIds: selectedFacultyIds,
        commonOnly: selectedFacultyIds.length === 0,
        website,
      });
      setPendingReceipt(receipt);
      setVerifyCode('');
      setFeedback({
        kind: 'success',
        text:
          channel === 'TELEGRAM'
            ? `Đã gửi mã 6 số tới Telegram (${receipt.maskedDestination}). Nhập mã bên dưới để kích hoạt.`
            : `Đã gửi mã 6 số và liên kết xác nhận tới ${receipt.maskedDestination}. Nhập mã bên dưới hoặc bấm link trong thư.`,
      });
    } catch (err) {
      setFeedback({ kind: 'error', text: friendlySubError(err) });
    } finally {
      setBusy(false);
    }
  };

  const handleVerify = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!pendingReceipt || busy) return;
    setBusy(true);
    setFeedback(null);
    try {
      const activated = await verifySubscription({
        subscriptionId: pendingReceipt.subscriptionId,
        code: verifyCode.trim(),
      });
      const entry: StoredActiveSub = {
        channel: activated.channel,
        maskedDestination: activated.maskedDestination,
        scopeMode: activated.scopeMode,
        scopeSummary,
      };
      setActiveSubs((prev) => {
        const next = { ...prev, [activated.channel]: entry };
        saveStoredSubs(next);
        return next;
      });
      setPendingReceipt(null);
      setEditingActive(false);
      setVerifyCode('');
      setDestination('');
      setFeedback({
        kind: 'success',
        text: `Kích hoạt thành công! Tin mới (${activated.scopeMode === 'DRL_ONLY' ? 'Chỉ thông báo +ĐRL' : 'Toàn bộ thông báo'}) sẽ tự động gửi về ${activated.maskedDestination}.`,
      });
    } catch (err) {
      setFeedback({ kind: 'error', text: friendlySubError(err) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="side-card" aria-labelledby="notify-subscribe-heading">
      <div className="side-card-head side-card-head--subtle">
        <h2 id="notify-subscribe-heading" className="side-card-title">
          {channel === 'TELEGRAM' ? (
            <SendIcon size={16} />
          ) : (
            <MailIcon size={16} />
          )}
          <span>Nhận thông báo mới</span>
        </h2>
      </div>

      <div className="side-card-body">
        <div
          className="sub-tabs"
          role="tablist"
          aria-label="Chọn kênh nhận thông báo"
        >
          <button
            type="button"
            role="tab"
            aria-selected={channel === 'TELEGRAM'}
            className={`sub-tab${channel === 'TELEGRAM' ? ' sub-tab--active' : ''}`}
            onClick={() => {
              setChannel('TELEGRAM');
              setPendingReceipt(null);
              setEditingActive(false);
              setFeedback(null);
            }}
          >
            <SendIcon size={14} />
            <span>Telegram</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={channel === 'EMAIL'}
            className={`sub-tab${channel === 'EMAIL' ? ' sub-tab--active' : ''}`}
            onClick={() => {
              setChannel('EMAIL');
              setPendingReceipt(null);
              setEditingActive(false);
              setFeedback(null);
            }}
          >
            <MailIcon size={14} />
            <span>Email</span>
          </button>
        </div>

        {feedback && (
          <div
            className={`banner ${feedback.kind === 'error' ? 'banner--error' : 'banner--success'}`}
            role={feedback.kind === 'error' ? 'alert' : 'status'}
            style={{ marginBottom: 10, padding: '8px 10px', fontSize: 13 }}
          >
            <span>{feedback.text}</span>
          </div>
        )}

        {activeForChannel && !editingActive && !pendingReceipt ? (
          <div className="form-stack">
            <div>
              <span className="pill-ok">Đang bật thông báo</span>
            </div>
            <p className="sub-scope-note" style={{ marginBottom: 0 }}>
              Địa chỉ đang nhận:{' '}
              <strong>{activeForChannel.maskedDestination}</strong>
            </p>
            <p className="sub-scope-note" style={{ marginBottom: 0 }}>
              Mục nhận:{' '}
              <strong>
                {activeForChannel.scopeMode === 'DRL_ONLY'
                  ? 'Chỉ thông báo +ĐRL'
                  : 'Toàn bộ thông báo'}
              </strong>{' '}
              · {activeForChannel.scopeSummary}
            </p>
            <p className="sub-helper">
              Tin mới từ bây giờ sẽ tự động gửi tới địa chỉ trên (không cần nhập
              lại). Bấm link ở cuối mỗi tin để hủy bất kỳ lúc nào.
            </p>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              style={{ width: '100%' }}
              onClick={() => {
                setEditingActive(true);
                setFeedback(null);
              }}
            >
              Đổi mục nhận hoặc địa chỉ khác
            </button>
          </div>
        ) : (
          <>
            <div
              className="sub-scope-bar"
              role="group"
              aria-label="Chọn loại thông báo muốn nhận"
            >
              <button
                type="button"
                className={`sub-scope-btn${scopeMode === 'ALL' ? ' sub-scope-btn--active' : ''}`}
                aria-pressed={scopeMode === 'ALL'}
                onClick={() => setScopeMode('ALL')}
              >
                Toàn bộ thông báo
              </button>
              <button
                type="button"
                className={`sub-scope-btn${scopeMode === 'DRL_ONLY' ? ' sub-scope-btn--active' : ''}`}
                aria-pressed={scopeMode === 'DRL_ONLY'}
                onClick={() => setScopeMode('DRL_ONLY')}
              >
                Chỉ thông báo +ĐRL
              </button>
            </div>

            <p className="sub-scope-note">
              Phạm vi khoa đang chọn: <strong>{scopeSummary}</strong>
            </p>

            {!channelReady && (
              <div style={{ marginBottom: 8 }}>
                <span className="pill-muted">Chưa kích hoạt</span>
              </div>
            )}

            {!pendingReceipt ? (
              <form className="form-stack" onSubmit={handleRequest}>
                <div className="field">
                  <label htmlFor="sub-destination">
                    {channel === 'TELEGRAM'
                      ? 'Telegram Chat ID (số)'
                      : 'Địa chỉ Email nhận thông báo'}
                  </label>
                  <input
                    id="sub-destination"
                    type={channel === 'TELEGRAM' ? 'text' : 'email'}
                    inputMode={channel === 'TELEGRAM' ? 'numeric' : 'email'}
                    required
                    disabled={!channelReady || busy}
                    placeholder={
                      channel === 'TELEGRAM'
                        ? 'Ví dụ: 123456789'
                        : 'Ví dụ: sinhvien@gmail.com'
                    }
                    value={destination}
                    onChange={(e) => setDestination(e.target.value)}
                  />
                </div>

                {channel === 'TELEGRAM' ? (
                  <p className="sub-helper">
                    1. Mở Bot{' '}
                    {subConfig.telegramBotUsername ? (
                      <a
                        href={`https://t.me/${subConfig.telegramBotUsername}`}
                        target="_blank"
                        rel="noopener noreferrer"
                      >
                        @{subConfig.telegramBotUsername}
                      </a>
                    ) : (
                      'Telegram của hệ thống'
                    )}{' '}
                    bấm <strong>Start</strong>. 2. Lấy Chat ID số (ví dụ nhắn{' '}
                    <code>/start</code> cho <code>@userinfobot</code>) rồi dán
                    vào đây để nhận mã 6 số.
                  </p>
                ) : (
                  <p className="sub-helper">
                    Hệ thống gửi 1 mã xác nhận về email trước khi bật thông báo.
                    Mọi email đều có nút hủy đăng ký 1 chạm.
                  </p>
                )}

                <input
                  type="text"
                  name="website"
                  tabIndex={-1}
                  autoComplete="off"
                  className="sr-only-trap"
                  aria-hidden="true"
                  value={website}
                  onChange={(e) => setWebsite(e.target.value)}
                />

                <button
                  type="submit"
                  className="btn btn-primary btn-block"
                  disabled={!channelReady || busy}
                >
                  {!channelReady
                    ? 'Đăng ký nhận tin (Chưa kích hoạt)'
                    : busy
                      ? 'Đang gửi mã…'
                      : 'Gửi mã xác nhận'}
                </button>
                {editingActive && activeForChannel && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    style={{ width: '100%' }}
                    onClick={() => setEditingActive(false)}
                  >
                    Quay lại trạng thái đang bật
                  </button>
                )}
              </form>
            ) : (
              <form className="form-stack" onSubmit={handleVerify}>
                <div className="field">
                  <label htmlFor="sub-verify-code">
                    Nhập mã xác nhận 6 số ({pendingReceipt.maskedDestination})
                  </label>
                  <input
                    id="sub-verify-code"
                    type="text"
                    inputMode="numeric"
                    pattern="[0-9]{6}"
                    maxLength={6}
                    required
                    placeholder="6 chữ số"
                    value={verifyCode}
                    onChange={(e) => setVerifyCode(e.target.value)}
                  />
                </div>
                <div className="sub-code-row">
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={busy}
                  >
                    {busy ? 'Đang xác nhận…' : 'Xác nhận kích hoạt'}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={busy}
                    onClick={() => {
                      setPendingReceipt(null);
                      setVerifyCode('');
                      setFeedback(null);
                    }}
                  >
                    Nhập lại
                  </button>
                </div>
              </form>
            )}
          </>
        )}
      </div>
    </section>
  );
}
