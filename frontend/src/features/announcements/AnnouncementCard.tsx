import {
  ExternalLinkIcon,
  GlobeIcon,
  ImageIcon,
  ShareGlobeIcon,
} from '../../components/Icons';
import type { AnnouncementItem } from '../../lib/api/types';
import { formatAnnouncementTime, safeExternalHttpsUrl } from '../../lib/format';

interface AnnouncementCardProps {
  item: AnnouncementItem;
  isNewest: boolean;
}

export function AnnouncementCard({ item, isNewest }: AnnouncementCardProps) {
  const timeInfo = formatAnnouncementTime(
    item.displayTime,
    item.dateBasis,
    item.publicationPrecision,
  );
  const safeHref = safeExternalHttpsUrl(item.originalUrl);
  const isWebsite = item.sourceKind === 'WEBSITE';
  const isNoCaption = item.contentState === 'NO_CAPTION';
  const isUnavailable = item.contentState === 'UNAVAILABLE';
  const showExcerpt =
    !isNoCaption &&
    !isUnavailable &&
    item.excerpt.trim().length > 0 &&
    item.excerpt.trim() !== item.label.trim();

  return (
    <li
      className={`notice-card${isNewest ? ' notice-card--newest' : ''}`}
      data-testid="announcement-card"
    >
      <div className="notice-card-head">
        <span className="notice-source-name" title={item.sourceName}>
          {item.sourceName}
        </span>
        <span
          className={`kind-badge${isWebsite ? ' kind-badge--website' : ''}`}
        >
          {isWebsite ? <GlobeIcon size={13} /> : <ShareGlobeIcon size={13} />}
          <span>{isWebsite ? 'Website' : 'Facebook'}</span>
        </span>
      </div>

      <div className="notice-card-body">
        {item.hasDrl === true && (
          <span
            className="pill-ok"
            title="Xem điều kiện và đối tượng được ghi nhận điểm tại bài gốc"
          >
            Có thông tin cộng ĐRL
          </span>
        )}
        <div>
          {isNoCaption ? (
            <div className="notice-media-note">
              <ImageIcon size={18} />
              <h3 className="notice-title" style={{ fontStyle: 'italic' }}>
                Bài đăng có hình ảnh — mở bài gốc để xem
              </h3>
            </div>
          ) : (
            <>
              <h3 className="notice-title">{item.label}</h3>
              {showExcerpt && <p className="notice-excerpt">{item.excerpt}</p>}
              {isUnavailable && (
                <p className="notice-excerpt" style={{ fontStyle: 'italic' }}>
                  Nội dung dạng tệp đính kèm hoặc chưa đọc được chữ — mở bài gốc
                  để xem đầy đủ.
                </p>
              )}
            </>
          )}
        </div>

        <div className="notice-card-foot">
          <time
            dateTime={item.displayTime}
            title={timeInfo.title}
            className="notice-time"
          >
            {timeInfo.label}
          </time>
          {safeHref ? (
            <a
              href={safeHref}
              target="_blank"
              rel="noopener noreferrer"
              className="open-link"
            >
              <span>Mở bài gốc</span>
              <ExternalLinkIcon size={15} />
            </a>
          ) : (
            <span className="pill-muted">Liên kết không hợp lệ</span>
          )}
        </div>
      </div>
    </li>
  );
}
