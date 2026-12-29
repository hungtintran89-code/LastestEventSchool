import { useCallback, useEffect, useState } from 'react';
import {
  fetchDrlReviews,
  processDrlBatch,
  saveDrlReview,
} from '../../lib/api/adminApi';
import type { DrlReviewItem, DrlReviewPage } from '../../lib/api/types';
import { adminErrorMessage } from '../../lib/adminWorkflow';
import { safeExternalHttpsUrl } from '../../lib/format';

const reasons: Record<string, string> = {
  INCOMPLETE_CONTENT: 'Chưa đọc đủ chữ hoặc bài chỉ có hình ảnh.',
  AMBIGUOUS_CONTEXT: 'Có câu hỏi, điều kiện chưa rõ hoặc thông tin mâu thuẫn.',
  EXPLICIT_AWARD: 'Có câu xác nhận cộng/ghi nhận điểm từ hoạt động.',
  EXPLICIT_NO_AWARD: 'Bài nêu rõ không cộng/ghi nhận điểm.',
  ASSESSMENT_NOTICE:
    'Thông báo chấm/nộp/đánh giá điểm, không phải cơ hội cộng điểm.',
  AWARD_NOT_CONFIRMED: 'Có nhắc ĐRL nhưng chưa xác nhận quyền lợi cộng điểm.',
  NO_AWARD_EVIDENCE: 'Nội dung đã đọc không nêu quyền lợi cộng ĐRL.',
  CONTENT_CHANGED:
    'Nội dung đã thay đổi; cần kiểm tra lại kết luận cũ của admin.',
  ADMIN_DECISION: 'Admin đã kiểm tra và xác nhận.',
};
const statuses = {
  PENDING: 'Chưa xử lý',
  REVIEW: 'Cần kiểm tra',
  CLASSIFIED: 'Đã xác định',
};

function ReviewItem({
  item,
  busy,
  onSave,
}: {
  item: DrlReviewItem;
  busy: boolean;
  onSave: (
    item: DrlReviewItem,
    value: boolean | null,
    note: string,
    automatic?: boolean,
  ) => Promise<void>;
}) {
  const [note, setNote] = useState('');
  const href = safeExternalHttpsUrl(item.originalUrl);
  return (
    <article className="admin-card drl-review-item">
      <h3>
        {item.title || item.content.slice(0, 120) || 'Bài không có caption'}
      </h3>
      <p className="picker-empty">
        {item.sourceName} ·{' '}
        {item.hasDrl === true
          ? 'Có thông tin cộng ĐRL'
          : item.hasDrl === false
            ? 'Không thuộc bài cộng ĐRL'
            : 'Chưa xác định'}{' '}
        · {item.method === 'ADMIN' ? 'Admin đánh giá' : 'Tự động'} ·{' '}
        {statuses[item.status]}
      </p>
      <p className="picker-empty">
        Lý do: {reasons[item.reason ?? ''] || item.reason || 'Chưa xử lý'}
        {item.evidence ? ` · Bằng chứng/ghi chú: ${item.evidence}` : ''}
      </p>
      <details>
        <summary>Đọc toàn bộ nội dung đã lưu ({item.contentState})</summary>
        <p className="drl-caption">
          {item.content || 'Chưa có chữ để phân loại. Mở bài gốc và kiểm tra.'}
        </p>
      </details>
      {href && (
        <a href={href} target="_blank" rel="noopener noreferrer">
          Mở bài gốc
        </a>
      )}
      <div className="field">
        <label htmlFor={`drl-note-${item.id}`}>
          Lý do/bằng chứng khi sửa nhãn (5–2000 ký tự)
        </label>
        <textarea
          id={`drl-note-${item.id}`}
          value={note}
          maxLength={2000}
          onChange={(e) => setNote(e.target.value)}
        />
      </div>
      <div className="admin-actions">
        <button
          className="btn btn-primary btn-sm"
          disabled={busy || note.trim().length < 5}
          onClick={() => void onSave(item, true, note)}
        >
          Có cộng/ghi nhận ĐRL
        </button>
        <button
          className="btn btn-secondary btn-sm"
          disabled={busy || note.trim().length < 5}
          onClick={() => void onSave(item, false, note)}
        >
          Không phải bài cộng ĐRL
        </button>
        <button
          className="btn btn-secondary btn-sm"
          disabled={busy}
          onClick={() => void onSave(item, null, '', true)}
        >
          Trả về tự động
        </button>
      </div>
    </article>
  );
}

export function DrlReviewPanel() {
  const [status, setStatus] = useState('REVIEW');
  const [offset, setOffset] = useState(0);
  const [page, setPage] = useState<DrlReviewPage>({
    items: [],
    nextOffset: null,
  });
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError(null);
    fetchDrlReviews(status, offset)
      .then((data) => {
        if (alive) setPage(data);
      })
      .catch((e) => {
        if (alive) setError(adminErrorMessage(e));
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [status, offset, tick]);
  const save = useCallback(
    async (
      item: DrlReviewItem,
      value: boolean | null,
      note: string,
      automatic = false,
    ) => {
      setBusy(true);
      setError(null);
      setNotice(null);
      try {
        await saveDrlReview(item, value, note, automatic);
        setNotice('Đã lưu nhãn ĐRL. Nội dung thay đổi sẽ cần đánh giá lại.');
        setOffset(0);
        setTick((t) => t + 1);
      } catch (e) {
        setError(adminErrorMessage(e));
      } finally {
        setBusy(false);
      }
    },
    [],
  );
  const process = async () => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const data = await processDrlBatch();
      setNotice(`Đã xử lý ${data.processed} bài trong lượt này (tối đa 50).`);
      setOffset(0);
      setTick((t) => t + 1);
    } catch (e) {
      setError(adminErrorMessage(e));
    } finally {
      setBusy(false);
    }
  };
  return (
    <section aria-label="Duyệt nhãn điểm rèn luyện">
      <div className="admin-card">
        <h2 className="modal-title">Duyệt bài có thông tin cộng ĐRL</h2>
        <p className="picker-empty">
          Chỉ chọn Có khi có căn cứ được cộng/ghi nhận điểm từ hoạt động. Hướng
          dẫn chấm điểm không thuộc nhóm này. Nhãn chưa xác định không được coi
          là Không.
        </p>
        <div className="admin-actions">
          <label htmlFor="drl-review-filter">Lọc nhãn</label>
          <select
            id="drl-review-filter"
            value={status}
            disabled={busy}
            onChange={(e) => {
              setStatus(e.target.value);
              setOffset(0);
            }}
          >
            <option value="REVIEW">Cần kiểm tra</option>
            <option value="PENDING">Chưa xử lý</option>
            <option value="CLASSIFIED">Đã xác định</option>
            <option value="ALL">Tất cả</option>
          </select>
          <button
            className="btn btn-secondary btn-sm"
            disabled={busy || loading}
            onClick={() => setTick((t) => t + 1)}
          >
            Tải lại nhãn
          </button>
          <button
            className="btn btn-primary btn-sm"
            disabled={busy || loading}
            onClick={() => void process()}
          >
            {busy ? 'Đang xử lý…' : 'Phân loại bài đang chờ'}
          </button>
        </div>
      </div>
      {error && (
        <div className="banner banner--error" role="alert">
          {error}
        </div>
      )}
      {notice && (
        <div className="banner banner--success" role="status">
          {notice}
        </div>
      )}
      {loading ? (
        <p>Đang tải nhãn ĐRL…</p>
      ) : page.items.length === 0 ? (
        <p className="admin-card">Không có bài trong bộ lọc này.</p>
      ) : (
        page.items.map((item) => (
          <ReviewItem
            key={`${item.id}-${item.version}-${item.contentHash}`}
            item={item}
            busy={busy}
            onSave={save}
          />
        ))
      )}
      <div className="admin-actions">
        <button
          className="btn btn-secondary btn-sm"
          disabled={busy || loading || offset === 0}
          onClick={() => setOffset(Math.max(0, offset - 20))}
        >
          Trang trước
        </button>
        <button
          className="btn btn-secondary btn-sm"
          disabled={busy || loading || page.nextOffset === null}
          onClick={() => setOffset(page.nextOffset ?? 0)}
        >
          Trang sau
        </button>
      </div>
    </section>
  );
}
