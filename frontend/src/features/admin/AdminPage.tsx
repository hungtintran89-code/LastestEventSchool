import { useCallback, useEffect, useState } from 'react';
import {
  adminLogin,
  adminLogout,
  createAdminSource,
  deleteAdminFeedback,
  fetchAdminFaculties,
  fetchAdminFeedback,
  fetchAdminSession,
  fetchAdminSourceCheckpoint,
  fetchAdminSourceRuns,
  fetchAdminSources,
  previewAdminSource,
  saveAdminFaculty,
  toggleAdminSourceEnabled,
  triggerAdminSync,
  updateAdminFeedbackStatus,
  validateAdminSource,
} from '../../lib/api/adminApi';
import { ApiError } from '../../lib/api/client';
import type {
  AdminFeedbackItem,
  AdminPreviewResult,
  AdminRunItem,
  AdminSession,
  AdminSourceConfig,
  AdminSourceInput,
  AdminSyncReport,
  FacultyItem,
  FeedbackStatus,
  SourceKind,
} from '../../lib/api/types';
import {
  feedbackCategoryLabel,
  feedbackStatusLabel,
  formatShortClock,
  safeExternalHttpsUrl,
} from '../../lib/format';

type AdminTab = 'sources' | 'faculties' | 'feedback';

function friendlyAdminError(err: unknown): string {
  if (err instanceof ApiError) {
    if (err.status === 401)
      return 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.';
    if (err.status === 403)
      return 'Yêu cầu bị từ chối (CSRF hoặc không đủ quyền).';
    if (err.status === 409) return `Xung đột trạng thái: ${err.message}`;
    if (err.status === 422) return `Nguồn không hợp lệ: ${err.message}`;
    if (err.status === 429)
      return 'Quá nhiều yêu cầu liên tiếp. Vui lòng thử lại sau.';
    if (err.status === 503)
      return 'Dịch vụ quản trị hoặc cơ sở dữ liệu tạm thời chưa sẵn sàng.';
    return err.message;
  }
  return 'Không thể kết nối máy chủ quản trị.';
}

export function AdminPage() {
  const [session, setSession] = useState<AdminSession | null>(null);
  const [booting, setBooting] = useState(true);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);
  const [authBusy, setAuthBusy] = useState(false);

  const [tab, setTab] = useState<AdminTab>('sources');
  const [notice, setNotice] = useState<{
    kind: 'success' | 'error';
    text: string;
  } | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);

  const [faculties, setFaculties] = useState<FacultyItem[]>([]);
  const [sources, setSources] = useState<AdminSourceConfig[]>([]);
  const [feedback, setFeedback] = useState<AdminFeedbackItem[]>([]);
  const [feedbackFilter, setFeedbackFilter] = useState<FeedbackStatus | ''>('');

  // Faculty form state
  const [editingFacultyId, setEditingFacultyId] = useState<string | null>(null);
  const [facultyKey, setFacultyKey] = useState('');
  const [facultyName, setFacultyName] = useState('');

  // Source create / preview form state
  const [sourceName, setSourceName] = useState('');
  const [sourceKind, setSourceKind] = useState<SourceKind>('FACEBOOK_PAGE');
  const [sourceUrl, setSourceUrl] = useState('');
  const [universityWide, setUniversityWide] = useState(true);
  const [sourceFacultyIds, setSourceFacultyIds] = useState<string[]>([]);
  const [preview, setPreview] = useState<AdminPreviewResult | null>(null);

  // Source diagnostics panel
  const [inspectedSourceId, setInspectedSourceId] = useState<string | null>(
    null,
  );
  const [runs, setRuns] = useState<AdminRunItem[]>([]);
  const [checkpoint, setCheckpoint] = useState<Record<string, unknown> | null>(
    null,
  );
  const [lastSync, setLastSync] = useState<AdminSyncReport | null>(null);

  const handleUnauthorized = useCallback((err: unknown): boolean => {
    if (err instanceof ApiError && err.status === 401) {
      setSession({ authenticated: false, username: null });
      setAuthError('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
      return true;
    }
    return false;
  }, []);

  const loadWorkspace = useCallback(
    async (statusFilter: FeedbackStatus | '' = feedbackFilter) => {
      try {
        const [facList, srcList, fbList] = await Promise.all([
          fetchAdminFaculties(),
          fetchAdminSources(),
          fetchAdminFeedback(statusFilter),
        ]);
        setFaculties(facList);
        setSources(srcList);
        setFeedback(fbList);
      } catch (err) {
        if (!handleUnauthorized(err)) {
          setNotice({ kind: 'error', text: friendlyAdminError(err) });
        }
      }
    },
    [feedbackFilter, handleUnauthorized],
  );

  useEffect(() => {
    const controller = new AbortController();
    fetchAdminSession(controller.signal)
      .then((res) => {
        if (controller.signal.aborted) return;
        setSession(res);
      })
      .catch(() => {
        if (controller.signal.aborted) return;
        setSession({ authenticated: false, username: null });
      })
      .finally(() => {
        if (!controller.signal.aborted) setBooting(false);
      });
    return () => controller.abort();
  }, []);

  useEffect(() => {
    if (session?.authenticated) {
      void loadWorkspace(feedbackFilter);
    }
  }, [session?.authenticated, feedbackFilter, loadWorkspace]);

  const handleLogin = async (event: React.FormEvent) => {
    event.preventDefault();
    setAuthError(null);
    setAuthBusy(true);
    try {
      await adminLogin(username.trim(), password);
      const nextSession = await fetchAdminSession();
      setPassword('');
      setSession(nextSession);
      setNotice(null);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        setAuthError('Sai tài khoản hoặc mật khẩu quản trị.');
      } else {
        setAuthError(friendlyAdminError(err));
      }
    } finally {
      setAuthBusy(false);
    }
  };

  const handleLogout = async () => {
    setBusyKey('logout');
    try {
      await adminLogout();
    } finally {
      setBusyKey(null);
      setSession({ authenticated: false, username: null });
      setFaculties([]);
      setSources([]);
      setFeedback([]);
      setPreview(null);
      setInspectedSourceId(null);
    }
  };

  const handleSaveFaculty = async (event: React.FormEvent) => {
    event.preventDefault();
    setBusyKey('save-faculty');
    setNotice(null);
    try {
      const saved = await saveAdminFaculty(
        editingFacultyId,
        facultyKey.trim(),
        facultyName.trim(),
      );
      setNotice({
        kind: 'success',
        text: editingFacultyId
          ? `Đã cập nhật khoa ${saved.name}.`
          : `Đã lưu khoa ${saved.name} (${saved.key}).`,
      });
      setEditingFacultyId(null);
      setFacultyKey('');
      setFacultyName('');
      await loadWorkspace();
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const buildSourceInput = (): AdminSourceInput => ({
    name: sourceName.trim(),
    kind: sourceKind,
    url: sourceUrl.trim(),
    universityWide,
    facultyIds: universityWide ? [] : sourceFacultyIds,
  });

  const handlePreviewSource = async () => {
    setBusyKey('preview-source');
    setNotice(null);
    setPreview(null);
    try {
      const result = await previewAdminSource(buildSourceInput());
      setPreview(result);
      setNotice({
        kind: 'success',
        text: `Xem trước thành công: nhận ${result.posts.length} bài mẫu.`,
      });
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleCreateSource = async (event: React.FormEvent) => {
    event.preventDefault();
    setBusyKey('create-source');
    setNotice(null);
    try {
      const created = await createAdminSource(buildSourceInput());
      setNotice({
        kind: 'success',
        text: `Đã tạo nguồn "${created.name}" (mặc định tắt — cần kiểm chứng rồi mới bật).`,
      });
      setSourceName('');
      setSourceUrl('');
      setPreview(null);
      await loadWorkspace();
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleValidateSource = async (src: AdminSourceConfig) => {
    setBusyKey(`validate-${src.id}`);
    setNotice(null);
    try {
      const updated = await validateAdminSource(src.id);
      setNotice({
        kind: 'success',
        text: `Đã kiểm chứng nguồn "${updated.name}" (version ${updated.version}).`,
      });
      await loadWorkspace();
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleToggleEnabled = async (src: AdminSourceConfig) => {
    setBusyKey(`toggle-${src.id}`);
    setNotice(null);
    try {
      const updated = await toggleAdminSourceEnabled(
        src.id,
        !src.enabled,
        src.version,
      );
      setNotice({
        kind: 'success',
        text: updated.enabled
          ? `Đã bật tự động đồng bộ nguồn "${updated.name}".`
          : `Đã tắt nguồn "${updated.name}".`,
      });
      await loadWorkspace();
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleTriggerSync = async (src: AdminSourceConfig) => {
    setBusyKey(`sync-${src.id}`);
    setNotice(null);
    setLastSync(null);
    try {
      const report = await triggerAdminSync(src.id);
      setLastSync(report);
      setNotice({
        kind: 'success',
        text: `Đồng bộ "${src.name}": ${report.status} (nhận ${report.received}, thêm mới ${report.inserted}, cập nhật ${report.revised}).`,
      });
      if (inspectedSourceId === src.id) {
        const [r, cp] = await Promise.all([
          fetchAdminSourceRuns(src.id),
          fetchAdminSourceCheckpoint(src.id),
        ]);
        setRuns(r);
        setCheckpoint(cp);
      }
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleInspectSource = async (src: AdminSourceConfig) => {
    if (inspectedSourceId === src.id) {
      setInspectedSourceId(null);
      return;
    }
    setBusyKey(`inspect-${src.id}`);
    setNotice(null);
    try {
      const [runList, cp] = await Promise.all([
        fetchAdminSourceRuns(src.id),
        fetchAdminSourceCheckpoint(src.id),
      ]);
      setInspectedSourceId(src.id);
      setRuns(runList);
      setCheckpoint(cp);
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleFeedbackStatus = async (
    item: AdminFeedbackItem,
    status: FeedbackStatus,
  ) => {
    setBusyKey(`fb-${item.id}`);
    setNotice(null);
    try {
      await updateAdminFeedbackStatus(item.id, status);
      setNotice({
        kind: 'success',
        text: `Đã chuyển góp ý sang trạng thái "${feedbackStatusLabel(status)}".`,
      });
      await loadWorkspace();
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const handleDeleteFeedback = async (item: AdminFeedbackItem) => {
    setBusyKey(`fb-del-${item.id}`);
    setNotice(null);
    try {
      await deleteAdminFeedback(item.id);
      setNotice({ kind: 'success', text: 'Đã xóa góp ý khỏi danh sách.' });
      await loadWorkspace();
    } catch (err) {
      if (!handleUnauthorized(err)) {
        setNotice({ kind: 'error', text: friendlyAdminError(err) });
      }
    } finally {
      setBusyKey(null);
    }
  };

  const toggleSourceFaculty = (id: string) => {
    setSourceFacultyIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    );
  };

  if (booting) {
    return (
      <main className="admin-shell">
        <div className="container">
          <div className="admin-login-box">
            <p>Đang kiểm tra phiên quản trị…</p>
          </div>
        </div>
      </main>
    );
  }

  if (!session?.authenticated) {
    return (
      <main className="admin-shell">
        <div className="container">
          <section
            className="admin-login-box"
            aria-labelledby="admin-login-title"
          >
            <h1
              id="admin-login-title"
              className="modal-title"
              style={{ marginBottom: 6 }}
            >
              Đăng nhập quản trị
            </h1>
            <p className="picker-empty">
              Khu vực vận hành nguồn tin, danh mục khoa và góp ý người dùng.
            </p>
            <form className="form-stack" onSubmit={handleLogin}>
              <div className="field">
                <label htmlFor="admin-username">Tên đăng nhập</label>
                <input
                  id="admin-username"
                  name="username"
                  type="text"
                  required
                  autoComplete="username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="admin-password">Mật khẩu</label>
                <input
                  id="admin-password"
                  name="password"
                  type="password"
                  required
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />
              </div>
              {authError && (
                <div className="banner banner--error" role="alert">
                  <span>{authError}</span>
                </div>
              )}
              <button
                type="submit"
                className="btn btn-primary"
                disabled={authBusy}
              >
                {authBusy ? 'Đang xác thực…' : 'Đăng nhập'}
              </button>
            </form>
          </section>
        </div>
      </main>
    );
  }

  const facultyNameById = new Map(faculties.map((f) => [f.id, f.name]));
  const newFeedbackCount = feedback.filter((f) => f.status === 'NEW').length;

  return (
    <main className="admin-shell">
      <div className="container">
        <header
          className="admin-card"
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 12,
            flexWrap: 'wrap',
          }}
        >
          <div>
            <h1 className="modal-title">Quản trị Bảng tin SGU</h1>
            <p className="picker-empty" style={{ margin: '4px 0 0' }}>
              Đang đăng nhập với tài khoản{' '}
              <span className="code-chip">{session.username}</span>
            </p>
          </div>
          <div className="admin-actions">
            <a href="/" className="btn btn-secondary btn-sm">
              Xem bảng tin công khai
            </a>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => void loadWorkspace()}
              disabled={busyKey !== null}
            >
              Tải lại
            </button>
            <button
              type="button"
              className="btn btn-danger btn-sm"
              onClick={() => void handleLogout()}
              disabled={busyKey === 'logout'}
            >
              Đăng xuất
            </button>
          </div>
        </header>

        <nav className="admin-tabs" role="tablist" aria-label="Mục quản trị">
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'sources'}
            className={`admin-tab${tab === 'sources' ? ' admin-tab--active' : ''}`}
            onClick={() => setTab('sources')}
          >
            Nguồn tin ({sources.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'faculties'}
            className={`admin-tab${tab === 'faculties' ? ' admin-tab--active' : ''}`}
            onClick={() => setTab('faculties')}
          >
            Danh mục khoa ({faculties.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'feedback'}
            className={`admin-tab${tab === 'feedback' ? ' admin-tab--active' : ''}`}
            onClick={() => setTab('feedback')}
          >
            Góp ý người dùng ({feedback.length}
            {newFeedbackCount > 0 ? ` · ${newFeedbackCount} mới` : ''})
          </button>
        </nav>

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

        {tab === 'sources' && (
          <>
            <section
              className="admin-card"
              aria-labelledby="new-source-heading"
            >
              <h2
                id="new-source-heading"
                className="modal-title"
                style={{ marginBottom: 12 }}
              >
                Thêm hoặc xem trước nguồn tin
              </h2>
              <form className="form-stack" onSubmit={handleCreateSource}>
                <div className="admin-form-grid">
                  <div className="field">
                    <label htmlFor="src-name">Tên hiển thị nguồn</label>
                    <input
                      id="src-name"
                      type="text"
                      required
                      placeholder="Ví dụ: Khoa Công nghệ Thông tin SGU"
                      value={sourceName}
                      onChange={(e) => setSourceName(e.target.value)}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="src-kind">Loại nguồn</label>
                    <select
                      id="src-kind"
                      value={sourceKind}
                      onChange={(e) =>
                        setSourceKind(e.target.value as SourceKind)
                      }
                    >
                      <option value="FACEBOOK_PAGE">
                        Facebook Page công khai
                      </option>
                      <option value="WEBSITE">
                        Website công khai (CTSV / FIT)
                      </option>
                    </select>
                  </div>
                </div>

                <div className="field">
                  <label htmlFor="src-url">URL nguồn (https://)</label>
                  <input
                    id="src-url"
                    type="url"
                    required
                    placeholder="https://www.facebook.com/..."
                    value={sourceUrl}
                    onChange={(e) => setSourceUrl(e.target.value)}
                  />
                </div>

                <div className="field">
                  <label className="picker-option">
                    <input
                      type="checkbox"
                      checked={universityWide}
                      onChange={(e) => setUniversityWide(e.target.checked)}
                    />
                    <span>Nguồn toàn trường (hiển thị cho mọi sinh viên)</span>
                  </label>
                </div>

                {!universityWide && (
                  <div className="field">
                    <label>Gắn với các khoa</label>
                    {faculties.length === 0 ? (
                      <p className="picker-empty">
                        Hãy tạo ít nhất một khoa ở tab Danh mục khoa trước.
                      </p>
                    ) : (
                      <div
                        style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}
                      >
                        {faculties.map((fac) => (
                          <label key={fac.id} className="picker-option">
                            <input
                              type="checkbox"
                              checked={sourceFacultyIds.includes(fac.id)}
                              onChange={() => toggleSourceFaculty(fac.id)}
                            />
                            <span>{fac.name}</span>
                          </label>
                        ))}
                      </div>
                    )}
                  </div>
                )}

                <div className="admin-actions">
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={
                      busyKey !== null ||
                      !sourceUrl.trim() ||
                      !sourceName.trim()
                    }
                    onClick={() => void handlePreviewSource()}
                  >
                    {busyKey === 'preview-source'
                      ? 'Đang xem trước…'
                      : 'Xem trước nguồn'}
                  </button>
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={busyKey !== null}
                  >
                    {busyKey === 'create-source'
                      ? 'Đang lưu…'
                      : 'Lưu nguồn mới'}
                  </button>
                </div>
              </form>

              {preview && (
                <div
                  style={{
                    marginTop: 14,
                    paddingTop: 12,
                    borderTop: '1px solid var(--border)',
                  }}
                >
                  <p style={{ margin: '0 0 8px', fontSize: 13 }}>
                    <strong>Kết quả xem trước:</strong> {preview.posts.length}{' '}
                    bài mẫu
                    {preview.externalId
                      ? ` · Provider ID: ${preview.externalId}`
                      : ''}
                    {preview.warningCodes.length > 0
                      ? ` · Cảnh báo: ${preview.warningCodes.join(', ')}`
                      : ''}
                  </p>
                  <ul className="source-list">
                    {preview.posts.slice(0, 5).map((p) => (
                      <li key={p.externalId} className="source-row">
                        <span style={{ fontSize: 13, fontWeight: 600 }}>
                          {p.title ||
                            p.content.slice(0, 120) ||
                            `[${p.contentState}]`}
                        </span>
                        <span style={{ fontSize: 12, color: 'var(--muted)' }}>
                          {p.publicationPrecision} ·{' '}
                          {formatShortClock(p.publishedAt ?? p.observedAt)}
                        </span>
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </section>

            <section
              className="admin-card"
              aria-labelledby="sources-list-heading"
            >
              <h2
                id="sources-list-heading"
                className="modal-title"
                style={{ marginBottom: 10 }}
              >
                Danh sách nguồn tin
              </h2>
              {sources.length === 0 ? (
                <p className="picker-empty">
                  Chưa có nguồn tin nào được cấu hình.
                </p>
              ) : (
                sources.map((src) => {
                  const safeUrl = safeExternalHttpsUrl(src.url);
                  const scopeLabel = src.universityWide
                    ? 'Toàn trường'
                    : src.facultyIds
                        .map((id) => facultyNameById.get(id) ?? id)
                        .join(', ') || 'Chưa gắn khoa';
                  return (
                    <div key={src.id} className="admin-row">
                      <div style={{ flex: '1 1 320px', minWidth: 0 }}>
                        <div
                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            gap: 8,
                            flexWrap: 'wrap',
                          }}
                        >
                          <strong>{src.name}</strong>
                          <span className="code-chip">{src.kind}</span>
                          <span
                            className={src.enabled ? 'pill-ok' : 'pill-muted'}
                          >
                            {src.enabled ? 'Đang bật' : 'Đang tắt'}
                          </span>
                          <span
                            className={
                              src.validatedAt ? 'pill-ok' : 'pill-warn'
                            }
                          >
                            {src.validatedAt
                              ? 'Đã kiểm chứng'
                              : 'Chưa kiểm chứng'}
                          </span>
                        </div>
                        <p
                          style={{
                            margin: '4px 0',
                            fontSize: 13,
                            color: 'var(--muted)',
                            overflowWrap: 'anywhere',
                          }}
                        >
                          Phạm vi: {scopeLabel} · v{src.version}
                          {safeUrl ? (
                            <>
                              {' · '}
                              <a
                                href={safeUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                              >
                                {safeUrl}
                              </a>
                            </>
                          ) : null}
                        </p>
                      </div>
                      <div className="admin-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={busyKey !== null}
                          onClick={() => void handleValidateSource(src)}
                        >
                          {busyKey === `validate-${src.id}`
                            ? 'Đang kiểm…'
                            : 'Kiểm chứng'}
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={busyKey !== null}
                          onClick={() => void handleToggleEnabled(src)}
                        >
                          {src.enabled ? 'Tắt nguồn' : 'Bật nguồn'}
                        </button>
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          disabled={busyKey !== null}
                          onClick={() => void handleTriggerSync(src)}
                        >
                          {busyKey === `sync-${src.id}`
                            ? 'Đang đồng bộ…'
                            : 'Đồng bộ ngay'}
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={busyKey !== null}
                          onClick={() => void handleInspectSource(src)}
                        >
                          {inspectedSourceId === src.id
                            ? 'Ẩn lịch sử'
                            : 'Lịch sử & Checkpoint'}
                        </button>
                      </div>

                      {inspectedSourceId === src.id && (
                        <div
                          style={{
                            width: '100%',
                            marginTop: 10,
                            padding: 12,
                            borderRadius: 8,
                            background: 'var(--surface-subtle)',
                          }}
                        >
                          {lastSync && lastSync.sourceId === src.id && (
                            <p style={{ margin: '0 0 8px', fontSize: 13 }}>
                              Lần đồng bộ vừa chạy:{' '}
                              <strong>{lastSync.status}</strong> (nhận{' '}
                              {lastSync.received}, thêm {lastSync.inserted}, sửa{' '}
                              {lastSync.revised})
                            </p>
                          )}
                          <h3 style={{ margin: '0 0 6px', fontSize: 14 }}>
                            Lịch sử đồng bộ gần nhất ({runs.length})
                          </h3>
                          {runs.length === 0 ? (
                            <p className="picker-empty">
                              Chưa có lượt chạy nào.
                            </p>
                          ) : (
                            <ul
                              className="source-list"
                              style={{ marginBottom: 10 }}
                            >
                              {runs.slice(0, 8).map((r) => (
                                <li
                                  key={r.id}
                                  className="source-row"
                                  style={{ fontSize: 13 }}
                                >
                                  <span>
                                    <strong>{r.status}</strong> ({r.mode}) ·{' '}
                                    {formatShortClock(r.startedAt)} · nhận{' '}
                                    {r.receivedCount}, thêm {r.insertedCount},
                                    sửa {r.revisedCount}
                                    {r.errorCode
                                      ? ` · Lỗi: ${r.errorCode}`
                                      : ''}
                                  </span>
                                </li>
                              ))}
                            </ul>
                          )}
                          {checkpoint && (
                            <>
                              <h3 style={{ margin: '8px 0 4px', fontSize: 14 }}>
                                Checkpoint
                              </h3>
                              <pre
                                style={{
                                  margin: 0,
                                  fontSize: 12,
                                  overflowX: 'auto',
                                  background: '#fff',
                                  padding: 8,
                                  borderRadius: 6,
                                  border: '1px solid var(--border)',
                                }}
                              >
                                {JSON.stringify(checkpoint, null, 2)}
                              </pre>
                            </>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })
              )}
            </section>
          </>
        )}

        {tab === 'faculties' && (
          <>
            <section
              className="admin-card"
              aria-labelledby="faculty-form-heading"
            >
              <h2
                id="faculty-form-heading"
                className="modal-title"
                style={{ marginBottom: 12 }}
              >
                {editingFacultyId ? 'Cập nhật thông tin khoa' : 'Thêm khoa mới'}
              </h2>
              <form className="form-stack" onSubmit={handleSaveFaculty}>
                <div className="admin-form-grid">
                  <div className="field">
                    <label htmlFor="fac-key">Mã khoa (slug)</label>
                    <input
                      id="fac-key"
                      type="text"
                      required
                      placeholder="sgu-cntt"
                      value={facultyKey}
                      onChange={(e) => setFacultyKey(e.target.value)}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="fac-name">Tên khoa</label>
                    <input
                      id="fac-name"
                      type="text"
                      required
                      placeholder="Khoa Công nghệ Thông tin"
                      value={facultyName}
                      onChange={(e) => setFacultyName(e.target.value)}
                    />
                  </div>
                </div>
                <div className="admin-actions">
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={busyKey !== null}
                  >
                    {editingFacultyId ? 'Lưu cập nhật' : 'Thêm khoa'}
                  </button>
                  {editingFacultyId && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        setEditingFacultyId(null);
                        setFacultyKey('');
                        setFacultyName('');
                      }}
                    >
                      Hủy sửa
                    </button>
                  )}
                </div>
              </form>
            </section>

            <section
              className="admin-card"
              aria-labelledby="faculties-list-heading"
            >
              <h2
                id="faculties-list-heading"
                className="modal-title"
                style={{ marginBottom: 10 }}
              >
                Danh mục khoa hiện có
              </h2>
              {faculties.length === 0 ? (
                <p className="picker-empty">Chưa có khoa nào trong hệ thống.</p>
              ) : (
                faculties.map((fac) => (
                  <div key={fac.id} className="admin-row">
                    <div>
                      <strong>{fac.name}</strong>{' '}
                      <span className="code-chip">{fac.key}</span>
                    </div>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        setEditingFacultyId(fac.id);
                        setFacultyKey(fac.key);
                        setFacultyName(fac.name);
                      }}
                    >
                      Sửa
                    </button>
                  </div>
                ))
              )}
            </section>
          </>
        )}

        {tab === 'feedback' && (
          <section
            className="admin-card"
            aria-labelledby="feedback-admin-heading"
          >
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 12,
                flexWrap: 'wrap',
                marginBottom: 12,
              }}
            >
              <h2 id="feedback-admin-heading" className="modal-title">
                Góp ý nâng cấp từ người dùng
              </h2>
              <div
                className="field"
                style={{ flexDirection: 'row', alignItems: 'center' }}
              >
                <label htmlFor="fb-status-filter">Lọc trạng thái:</label>
                <select
                  id="fb-status-filter"
                  value={feedbackFilter}
                  onChange={(e) =>
                    setFeedbackFilter(e.target.value as FeedbackStatus | '')
                  }
                  style={{ width: 'auto' }}
                >
                  <option value="">Tất cả</option>
                  <option value="NEW">Mới</option>
                  <option value="READ">Đã đọc</option>
                  <option value="ARCHIVED">Đã lưu trữ</option>
                </select>
              </div>
            </div>

            {feedback.length === 0 ? (
              <p className="picker-empty">
                Chưa có góp ý nào trong bộ lọc này.
              </p>
            ) : (
              feedback.map((item) => (
                <article
                  key={item.id}
                  className="admin-row"
                  data-testid="admin-feedback-item"
                >
                  <div style={{ flex: '1 1 380px', minWidth: 0 }}>
                    <div
                      style={{
                        display: 'flex',
                        gap: 8,
                        alignItems: 'center',
                        flexWrap: 'wrap',
                        marginBottom: 6,
                      }}
                    >
                      <span className="code-chip">
                        {feedbackCategoryLabel(item.category)}
                      </span>
                      <span
                        className={
                          item.status === 'NEW'
                            ? 'pill-warn'
                            : item.status === 'READ'
                              ? 'pill-ok'
                              : 'pill-muted'
                        }
                      >
                        {feedbackStatusLabel(item.status)}
                      </span>
                      <span style={{ fontSize: 12, color: 'var(--muted)' }}>
                        {formatShortClock(item.createdAt)}
                      </span>
                    </div>
                    <p
                      style={{
                        margin: '0 0 6px',
                        whiteSpace: 'pre-wrap',
                        overflowWrap: 'anywhere',
                        fontSize: 14,
                      }}
                    >
                      {item.message}
                    </p>
                    {item.contact && (
                      <p
                        style={{
                          margin: 0,
                          fontSize: 12,
                          color: 'var(--muted)',
                        }}
                      >
                        Liên hệ: {item.contact}
                      </p>
                    )}
                  </div>
                  <div className="admin-actions">
                    {item.status === 'NEW' && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={busyKey !== null}
                        onClick={() => void handleFeedbackStatus(item, 'READ')}
                      >
                        Đánh dấu đã đọc
                      </button>
                    )}
                    {item.status !== 'ARCHIVED' ? (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={busyKey !== null}
                        onClick={() =>
                          void handleFeedbackStatus(item, 'ARCHIVED')
                        }
                      >
                        Lưu trữ
                      </button>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={busyKey !== null}
                        onClick={() => void handleFeedbackStatus(item, 'NEW')}
                      >
                        Đánh dấu mới
                      </button>
                    )}
                    <button
                      type="button"
                      className="btn btn-danger btn-sm"
                      disabled={busyKey !== null}
                      onClick={() => void handleDeleteFeedback(item)}
                    >
                      Xóa
                    </button>
                  </div>
                </article>
              ))
            )}
          </section>
        )}
      </div>
    </main>
  );
}
