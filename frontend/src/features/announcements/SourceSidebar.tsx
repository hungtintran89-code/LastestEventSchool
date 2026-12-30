import type { SourceItem } from '../../lib/api/types';
import { formatShortClock, sourceStatusLabel } from '../../lib/format';

interface SourceSidebarProps {
  sources: SourceItem[];
  loading: boolean;
  error: string | null;
}

function statusDotClass(source: SourceItem): string {
  if (source.status === 'ERROR') return 'status-dot status-dot--error';
  if (source.status === 'WARNING' || source.stale)
    return 'status-dot status-dot--warning';
  if (source.status === 'OK') return 'status-dot status-dot--ok';
  return 'status-dot status-dot--muted';
}

export function SourceSidebar({ sources, loading, error }: SourceSidebarProps) {
  return (
    <section
      className="side-card side-card--accent-head"
      aria-labelledby="sources-heading"
    >
      <div className="side-card-head">
        <h2 id="sources-heading" className="side-card-title">
          Nguồn đang theo dõi
        </h2>
      </div>
      <div className="side-card-body">
        {loading && sources.length === 0 ? (
          <p className="picker-empty">Đang tải danh sách nguồn…</p>
        ) : error ? (
          <p className="picker-empty" role="alert">
            {error}
          </p>
        ) : sources.length === 0 ? (
          <p className="picker-empty">
            Chưa có nguồn nào được kích hoạt trong phạm vi bạn đang chọn.
          </p>
        ) : (
          <ul className="source-list">
            {sources.map((source) => (
              <li key={source.id} className="source-row">
                <div className="source-row-top">
                  <div className="source-name-wrap">
                    <span
                      className={statusDotClass(source)}
                      aria-hidden="true"
                    />
                    <span className="source-row-name" title={source.name}>
                      {source.name}
                    </span>
                  </div>
                </div>
                <div className="source-row-sub">
                  <span>
                    {source.kind === 'WEBSITE' ? 'Website' : 'Facebook'} ·{' '}
                    {sourceStatusLabel(source.status, source.stale)}
                  </span>
                  <span>{formatShortClock(source.lastSuccessAt)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}
        <p className="side-note">
          Hai cổng website Đào tạo hiện chưa tích hợp bộ đọc tự động; các nguồn
          gặp lỗi vẫn giữ nguyên thông báo cũ.
        </p>
      </div>
    </section>
  );
}
