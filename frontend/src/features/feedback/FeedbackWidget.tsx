import { useEffect, useState } from 'react';
import { CloseIcon, MessageIcon } from '../../components/Icons';
import { ApiError } from '../../lib/api/client';
import { submitFeedback } from '../../lib/api/publicApi';
import type { FeedbackCategory } from '../../lib/api/types';
import { feedbackCategoryLabel } from '../../lib/format';

const CATEGORIES: FeedbackCategory[] = [
  'FEATURE_REQUEST',
  'NEW_SOURCE',
  'BUG_REPORT',
  'OTHER',
];

export function FeedbackWidget() {
  const [open, setOpen] = useState(false);
  const [category, setCategory] = useState<FeedbackCategory>('FEATURE_REQUEST');
  const [message, setMessage] = useState('');
  const [contact, setContact] = useState('');
  const [website, setWebsite] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submitted, setSubmitted] = useState(false);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [open]);

  const resetAndOpen = () => {
    setError(null);
    setSubmitted(false);
    setOpen(true);
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    const trimmed = message.trim();
    if (trimmed.length < 5) {
      setError('Vui lòng nhập nội dung góp ý từ 5 ký tự trở lên.');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await submitFeedback({
        category,
        message: trimmed,
        contact: contact.trim() || undefined,
        website: website || undefined,
      });
      setSubmitted(true);
      setMessage('');
      setContact('');
    } catch (err) {
      if (err instanceof ApiError && err.status === 429) {
        setError(
          'Bạn đã gửi nhiều góp ý liên tiếp. Vui lòng chờ khoảng 15 phút rồi thử lại.',
        );
      } else if (err instanceof ApiError) {
        setError(
          'Không gửi được góp ý. Vui lòng kiểm tra nội dung và thử lại.',
        );
      } else {
        setError('Không thể kết nối máy chủ để gửi góp ý lúc này.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <section className="side-card" aria-labelledby="feedback-card-heading">
        <div className="side-card-head side-card-head--subtle">
          <h2 id="feedback-card-heading" className="side-card-title">
            <MessageIcon size={16} />
            <span>Góp ý nâng cấp</span>
          </h2>
        </div>
        <div className="side-card-body">
          <p className="picker-empty" style={{ marginBottom: 12 }}>
            Muốn đề xuất thêm khoa, Page Facebook hoặc cải tiến giao diện? Nhắn
            trực tiếp cho ban vận hành.
          </p>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            style={{ width: '100%' }}
            onClick={resetAndOpen}
          >
            Gửi góp ý nâng cấp
          </button>
        </div>
      </section>

      {open && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-labelledby="feedback-modal-title"
          onClick={(event) => {
            if (event.target === event.currentTarget) setOpen(false);
          }}
        >
          <div className="modal-dialog">
            <div className="modal-head">
              <h2 id="feedback-modal-title" className="modal-title">
                Gửi góp ý nâng cấp
              </h2>
              <button
                type="button"
                className="btn-ghost"
                aria-label="Đóng hộp góp ý"
                onClick={() => setOpen(false)}
              >
                <CloseIcon size={18} />
              </button>
            </div>

            {submitted ? (
              <div className="form-stack">
                <div className="banner banner--success" role="status">
                  <span>
                    Cảm ơn bạn! Góp ý đã được ghi nhận để xem xét nâng cấp.
                  </span>
                </div>
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() => setOpen(false)}
                >
                  Đóng
                </button>
              </div>
            ) : (
              <form className="form-stack" onSubmit={handleSubmit}>
                <div className="field">
                  <label htmlFor="feedback-category">Chủ đề góp ý</label>
                  <select
                    id="feedback-category"
                    value={category}
                    onChange={(e) =>
                      setCategory(e.target.value as FeedbackCategory)
                    }
                  >
                    {CATEGORIES.map((cat) => (
                      <option key={cat} value={cat}>
                        {feedbackCategoryLabel(cat)}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="feedback-message">
                    Nội dung bạn muốn cải tiến
                  </label>
                  <textarea
                    id="feedback-message"
                    required
                    minLength={5}
                    maxLength={1000}
                    placeholder="Ví dụ: Thêm Page khoa Ngoại ngữ, hoặc thêm bộ lọc tìm nhanh theo từ khóa…"
                    value={message}
                    onChange={(e) => setMessage(e.target.value)}
                  />
                  <div className="field-hint">
                    <span>Tối thiểu 5 ký tự, không gửi mật khẩu cá nhân.</span>
                    <span>{message.trim().length}/1000</span>
                  </div>
                </div>

                <div className="field">
                  <label htmlFor="feedback-contact">
                    Tên hoặc liên hệ (không bắt buộc)
                  </label>
                  <input
                    id="feedback-contact"
                    type="text"
                    maxLength={120}
                    placeholder="Tên hoặc email nếu muốn nhận phản hồi"
                    value={contact}
                    onChange={(e) => setContact(e.target.value)}
                  />
                </div>

                <div className="honeypot-field" aria-hidden="true">
                  <label htmlFor="feedback-website">Website</label>
                  <input
                    id="feedback-website"
                    type="text"
                    tabIndex={-1}
                    autoComplete="off"
                    value={website}
                    onChange={(e) => setWebsite(e.target.value)}
                  />
                </div>

                {error && (
                  <div className="banner banner--error" role="alert">
                    <span>{error}</span>
                  </div>
                )}

                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'flex-end',
                    gap: 8,
                    marginTop: 4,
                  }}
                >
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setOpen(false)}
                  >
                    Hủy
                  </button>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={submitting}
                  >
                    {submitting ? 'Đang gửi…' : 'Gửi góp ý'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </>
  );
}
