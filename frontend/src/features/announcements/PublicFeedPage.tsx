import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertIcon,
  BellIcon,
  ClockIcon,
  RefreshIcon,
} from '../../components/Icons';
import {
  fetchFaculties,
  fetchFeed,
  fetchPublicConfig,
  fetchSources,
} from '../../lib/api/publicApi';
import type {
  AnnouncementItem,
  FacultyItem,
  PublicConfig,
  SourceItem,
} from '../../lib/api/types';
import { formatHeaderTimestamp } from '../../lib/format';
import {
  loadStoredScope,
  resolveInitialScopeSelection,
  saveStoredScope,
  type ScopeSelection,
} from '../../lib/storage';
import { FeedbackWidget } from '../feedback/FeedbackWidget';
import { NotificationSubscribeCard } from '../telegram/NotificationSubscribeCard';
import { AnnouncementCard } from './AnnouncementCard';
import { FacultyPicker } from './FacultyPicker';
import { SourceSidebar } from './SourceSidebar';

const PAGE_SIZE = 20;

export function PublicFeedPage() {
  const [config, setConfig] = useState<PublicConfig | null>(null);
  const [faculties, setFaculties] = useState<FacultyItem[]>([]);
  const [scope, setScope] = useState<ScopeSelection | null>(null);
  const [bootError, setBootError] = useState<string | null>(null);
  const [bootAttempt, setBootAttempt] = useState(0);

  const [items, setItems] = useState<AnnouncementItem[]>([]);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [snapshotAt, setSnapshotAt] = useState<string | null>(null);
  const [feedLoading, setFeedLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [feedError, setFeedError] = useState<string | null>(null);

  const [sources, setSources] = useState<SourceItem[]>([]);
  const [sourcesLoading, setSourcesLoading] = useState(true);
  const [sourcesError, setSourcesError] = useState<string | null>(null);
  const [reloadTick, setReloadTick] = useState(0);
  const [drlOnly, setDrlOnly] = useState(false);

  const loadMoreAbort = useRef<AbortController | null>(null);

  useEffect(() => {
    return () => {
      loadMoreAbort.current?.abort();
    };
  }, []);

  // Step 1: Load public-config and faculty catalog once on mount / retry.
  useEffect(() => {
    const controller = new AbortController();
    setBootError(null);
    Promise.all([
      fetchPublicConfig(controller.signal),
      fetchFaculties(controller.signal),
    ])
      .then(([cfg, facultyList]) => {
        if (controller.signal.aborted) return;
        setConfig(cfg);
        setFaculties(facultyList);
        const initial = resolveInitialScopeSelection(
          facultyList,
          loadStoredScope(),
        );
        setScope(initial);
      })
      .catch(() => {
        if (controller.signal.aborted) return;
        setBootError(
          'Chưa kết nối được máy chủ bảng tin. Vui lòng thử tải lại.',
        );
        setFeedLoading(false);
        setSourcesLoading(false);
      });
    return () => controller.abort();
  }, [bootAttempt]);

  // Step 2: Whenever scope changes, reset cursor and reload feed + sources.
  useEffect(() => {
    if (scope === null) return;
    loadMoreAbort.current?.abort();
    const controller = new AbortController();
    setLoadingMore(false);
    setItems([]);
    setNextCursor(null);

    if (!scope.includeCommon && scope.facultyIds.length === 0) {
      setFeedLoading(false);
      setFeedError(null);
      setSources([]);
      setSourcesLoading(false);
      setSourcesError(null);
      return () => controller.abort();
    }

    const commonOnly = scope.includeCommon && scope.facultyIds.length === 0;
    const filter = commonOnly
      ? { commonOnly: true }
      : {
          facultyIds: scope.facultyIds,
          ...(scope.includeCommon ? {} : { includeCommon: false }),
        };

    setFeedLoading(true);
    setFeedError(null);
    setSourcesLoading(true);
    setSourcesError(null);

    fetchFeed({ limit: PAGE_SIZE, ...filter, drlOnly }, controller.signal)
      .then((page) => {
        if (controller.signal.aborted) return;
        setItems(page.items);
        setNextCursor(page.nextCursor);
        setSnapshotAt(page.snapshotAt);
      })
      .catch(() => {
        if (controller.signal.aborted) return;
        setFeedError('Không thể tải danh sách thông báo lúc này.');
      })
      .finally(() => {
        if (!controller.signal.aborted) setFeedLoading(false);
      });

    fetchSources(filter, controller.signal)
      .then((list) => {
        if (controller.signal.aborted) return;
        setSources(list);
      })
      .catch(() => {
        if (controller.signal.aborted) return;
        setSourcesError('Không tải được trạng thái nguồn.');
      })
      .finally(() => {
        if (!controller.signal.aborted) setSourcesLoading(false);
      });

    return () => controller.abort();
  }, [scope, reloadTick, drlOnly]);

  const handleScopeChange = useCallback((nextScope: ScopeSelection) => {
    saveStoredScope(nextScope);
    setScope(nextScope);
  }, []);

  const handleLoadMore = async () => {
    if (!nextCursor || loadingMore || scope === null) return;
    if (!scope.includeCommon && scope.facultyIds.length === 0) return;
    loadMoreAbort.current?.abort();
    const controller = new AbortController();
    loadMoreAbort.current = controller;
    setLoadingMore(true);
    setFeedError(null);
    const commonOnly = scope.includeCommon && scope.facultyIds.length === 0;
    try {
      const page = await fetchFeed(
        {
          limit: PAGE_SIZE,
          cursor: nextCursor,
          drlOnly,
          ...(commonOnly
            ? { commonOnly: true }
            : {
                facultyIds: scope.facultyIds,
                ...(scope.includeCommon ? {} : { includeCommon: false }),
              }),
        },
        controller.signal,
      );
      if (controller.signal.aborted) return;
      setItems((prev) => {
        const seen = new Set(prev.map((p) => p.id));
        const fresh = page.items.filter((p) => !seen.has(p.id));
        return [...prev, ...fresh];
      });
      setNextCursor(page.nextCursor);
    } catch {
      if (!controller.signal.aborted) {
        setFeedError(
          'Không tải được trang tiếp theo. Bạn có thể bấm Làm mới bảng tin.',
        );
      }
    } finally {
      if (!controller.signal.aborted) setLoadingMore(false);
    }
  };

  const latestSourceSuccess =
    sources
      .map((s) => s.lastSuccessAt)
      .filter((v): v is string => v !== null)
      .sort()
      .at(-1) ?? snapshotAt;

  const selectedNames =
    scope === null
      ? []
      : faculties
          .filter((f) => scope.facultyIds.includes(f.id))
          .map((f) => f.name);

  const includeCommon = scope?.includeCommon ?? true;
  const emptyScopeSelected =
    scope !== null && !scope.includeCommon && scope.facultyIds.length === 0;

  let scopeHeading: string;
  if (emptyScopeSelected) {
    scopeHeading = 'Chưa chọn phạm vi theo dõi';
  } else if (includeCommon && selectedNames.length === 0) {
    scopeHeading = 'Thông báo toàn trường';
  } else if (includeCommon) {
    scopeHeading = `Toàn trường + ${selectedNames.join(', ')}`;
  } else {
    scopeHeading = selectedNames.join(', ');
  }

  let brandSubtitle: string;
  if (emptyScopeSelected) {
    brandSubtitle = 'Chưa chọn kênh theo dõi';
  } else if (selectedNames.length > 0 && includeCommon) {
    brandSubtitle = `Toàn trường · ${selectedNames.join(' · ')}`;
  } else if (selectedNames.length > 0) {
    brandSubtitle = selectedNames.join(' · ');
  } else if (scope !== null) {
    brandSubtitle = 'Thông báo toàn trường';
  } else {
    brandSubtitle = config?.facultyName ?? 'Thông báo và sự kiện';
  }

  const hasStaleOrErrorSource = sources.some(
    (s) => s.status === 'ERROR' || s.stale,
  );

  return (
    <div className="app-shell">
      <a href="#main-feed" className="skip-link">
        Chuyển tới danh sách thông báo
      </a>

      <header className="site-header">
        <div className="container header-inner">
          <a href="/" className="brand-link" aria-label="Bảng tin sự kiện">
            <span className="brand-badge" aria-hidden="true">
              <BellIcon size={20} />
            </span>
            <span>
              <span className="brand-title">Bảng tin sự kiện</span>
              <span className="brand-subtitle">{brandSubtitle}</span>
            </span>
          </a>

          <div className="header-meta">
            <div className="timestamp-pill" role="status" aria-live="polite">
              <ClockIcon size={15} />
              <span>{formatHeaderTimestamp(latestSourceSuccess)}</span>
            </div>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() =>
                bootError
                  ? setBootAttempt((n) => n + 1)
                  : setReloadTick((n) => n + 1)
              }
              disabled={feedLoading && !bootError}
            >
              <RefreshIcon size={14} />
              <span>Làm mới</span>
            </button>
          </div>
        </div>
      </header>

      <main id="main-feed" className="container main-content">
        <section className="hero-bar" aria-labelledby="page-heading">
          <div>
            <h1 id="page-heading" className="hero-title">
              Thông báo mới nhất
            </h1>
            <p className="hero-subtitle">
              Thông báo và sự kiện — xem nhanh tại một nơi, luôn dẫn về bài gốc.
            </p>
          </div>
        </section>

        {bootError ? (
          <div className="banner banner--error" role="alert">
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <AlertIcon size={18} />
              <span>{bootError}</span>
            </div>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => setBootAttempt((n) => n + 1)}
            >
              Thử lại
            </button>
          </div>
        ) : (
          <>
            <div className="feed-toolbar">
              <div className="feed-toolbar-row">
                <div
                  className="drl-filter"
                  role="group"
                  aria-label="Lọc điểm rèn luyện"
                >
                  <button
                    className="btn btn-secondary btn-sm"
                    aria-pressed={!drlOnly}
                    onClick={() => setDrlOnly(false)}
                  >
                    Tất cả bài
                  </button>
                  <button
                    className="btn btn-secondary btn-sm"
                    aria-pressed={drlOnly}
                    onClick={() => setDrlOnly(true)}
                  >
                    Có thông tin cộng ĐRL
                  </button>
                </div>

                {scope !== null && (
                  <FacultyPicker
                    faculties={faculties}
                    includeCommon={scope.includeCommon}
                    selectedIds={scope.facultyIds}
                    onChange={handleScopeChange}
                  />
                )}
              </div>
              {drlOnly && (
                <p className="picker-empty">
                  Chỉ hiện bài đã xác định có thông tin cộng/ghi nhận ĐRL. Xem
                  điều kiện ở bài gốc; bài chưa xác định vẫn nằm trong “Tất cả
                  bài”.
                </p>
              )}
            </div>

            <div className="layout-grid">
              <section
                className="feed-column"
                aria-label="Danh sách thông báo công khai"
              >
                <div className="section-bar">
                  <h2 className="section-bar-title">{scopeHeading}</h2>
                  <span className="section-bar-meta">
                    {feedLoading
                      ? 'Đang tải…'
                      : `Đang hiển thị ${items.length} tin`}
                  </span>
                </div>

                {hasStaleOrErrorSource && !feedLoading && items.length > 0 && (
                  <div className="banner banner--warning" role="status">
                    <span>
                      Một số nguồn đang cập nhật chậm hoặc tạm lỗi — các thông
                      báo đã lưu vẫn được giữ nguyên.
                    </span>
                  </div>
                )}

                {feedError && (
                  <div className="banner banner--error" role="alert">
                    <span>{feedError}</span>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => setReloadTick((n) => n + 1)}
                    >
                      Thử lại
                    </button>
                  </div>
                )}

                {feedLoading ? (
                  <ul
                    className="card-grid"
                    aria-label="Đang tải danh sách thông báo"
                  >
                    {Array.from({ length: 6 }).map((_, idx) => (
                      <li
                        key={idx}
                        className="skeleton-card"
                        aria-hidden="true"
                      >
                        <div className="skeleton-line skeleton-line--short" />
                        <div className="skeleton-line skeleton-line--title" />
                        <div className="skeleton-line" />
                        <div className="skeleton-line skeleton-line--short" />
                      </li>
                    ))}
                  </ul>
                ) : items.length === 0 && !feedError ? (
                  <div className="empty-state">
                    <h2>
                      {emptyScopeSelected
                        ? 'Bạn đang tắt toàn bộ phạm vi theo dõi'
                        : drlOnly && sources.length > 0
                          ? 'Chưa có bài được xác định có thông tin cộng ĐRL'
                          : sources.length === 0
                            ? 'Phạm vi đang chọn chưa có nguồn tin được kết nối'
                            : 'Chưa có thông báo nào trong phạm vi này'}
                    </h2>
                    <p>
                      {emptyScopeSelected
                        ? 'Hãy bật lại Toàn trường hoặc chọn ít nhất 1 khoa/kênh ở bộ lọc phía trên để xem thông báo.'
                        : sources.length === 0
                          ? 'Bạn có thể đổi lựa chọn khoa/kênh hoặc gửi góp ý đề xuất thêm nguồn tin ở cột bên cạnh.'
                          : 'Thông báo mới sẽ xuất hiện ngay sau khi hệ thống đồng bộ từ nguồn chính thức.'}
                    </p>
                  </div>
                ) : (
                  <>
                    <ul className="card-grid">
                      {items.map((item, idx) => (
                        <AnnouncementCard
                          key={item.id}
                          item={item}
                          isNewest={idx === 0}
                        />
                      ))}
                    </ul>

                    <div className="load-more-bar">
                      {nextCursor ? (
                        <button
                          type="button"
                          className="btn btn-secondary"
                          disabled={loadingMore}
                          onClick={handleLoadMore}
                        >
                          {loadingMore ? 'Đang tải thêm…' : 'Xem thêm tin cũ'}
                        </button>
                      ) : (
                        <p className="end-of-feed">
                          Đã hiển thị hết các thông báo hiện có.
                        </p>
                      )}
                    </div>
                  </>
                )}
              </section>

              <aside
                className="sidebar-column"
                aria-label="Thông tin nguồn và tiện ích"
              >
                <SourceSidebar
                  sources={sources}
                  loading={sourcesLoading}
                  error={sourcesError}
                />
                <NotificationSubscribeCard
                  faculties={faculties}
                  includeCommon={includeCommon}
                  selectedFacultyIds={scope?.facultyIds ?? []}
                />
                <FeedbackWidget />
              </aside>
            </div>
          </>
        )}
      </main>

      <footer className="site-footer">
        <div className="container">
          Bảng tin tổng hợp thông báo và sự kiện độc lập. Nội dung tham khảo từ
          nguồn công khai được dẫn; vui lòng mở bài gốc để đối chiếu.
        </div>
      </footer>
    </div>
  );
}
