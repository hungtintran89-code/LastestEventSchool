import { ExternalLinkIcon, SendIcon } from '../../components/Icons';
import type { PublicConfig } from '../../lib/api/types';
import { safeExternalHttpsUrl } from '../../lib/format';

interface TelegramCardProps {
  config: PublicConfig | null;
}

export function TelegramCard({ config }: TelegramCardProps) {
  const safeChannel =
    config && config.telegramEnabled
      ? safeExternalHttpsUrl(config.telegramChannelUrl)
      : null;

  return (
    <section className="side-card" aria-labelledby="telegram-heading">
      <div className="side-card-head side-card-head--subtle">
        <h2 id="telegram-heading" className="side-card-title">
          <SendIcon size={16} />
          <span>Nhận tin qua Telegram</span>
        </h2>
      </div>
      <div className="side-card-body">
        {safeChannel ? (
          <>
            <p className="picker-empty">
              Tham gia kênh thông báo để nhận tin mới trực tiếp trên Telegram.
            </p>
            <a
              href={safeChannel}
              target="_blank"
              rel="noopener noreferrer"
              className="btn btn-primary btn-sm"
              style={{ width: '100%' }}
            >
              <span>Mở kênh Telegram</span>
              <ExternalLinkIcon size={14} />
            </a>
          </>
        ) : (
          <>
            <div style={{ marginBottom: 8 }}>
              <span className="pill-muted">Chưa kích hoạt</span>
            </div>
            <p className="picker-empty" style={{ marginBottom: 12 }}>
              Kênh thông báo Telegram đang ở giai đoạn chuẩn bị và sẽ mở ở bản
              cập nhật tiếp theo.
            </p>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled
              style={{ width: '100%' }}
            >
              Nhận tin qua Telegram (Chưa kích hoạt)
            </button>
          </>
        )}
      </div>
    </section>
  );
}
