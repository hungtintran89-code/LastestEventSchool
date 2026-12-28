import { useEffect, useState } from 'react';
import { readBackendHealth } from '../lib/api/health';

type Connection = 'loading' | 'ready' | 'error';

export default function App() {
  const [connection, setConnection] = useState<Connection>('loading');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setConnection('loading');
    readBackendHealth(controller.signal)
      .then(() => {
        if (!controller.signal.aborted) setConnection('ready');
      })
      .catch(() => {
        if (!controller.signal.aborted) setConnection('error');
      });
    return () => controller.abort();
  }, [attempt]);

  return (
    <div className="page">
      <header className="header">
        <a className="brand" href="/" aria-label="Bảng tin SGU — trang chủ">
          <span className="brand-mark" aria-hidden="true">
            S
          </span>
          <span>
            Bảng tin SGU<small>Khoa Công nghệ Thông tin</small>
          </span>
        </a>
        <span className="scope">Dự án độc lập</span>
      </header>
      <main>
        <section className="intro" aria-labelledby="page-title">
          <p className="eyebrow">CNTT · Đại học Sài Gòn</p>
          <h1 id="page-title">Thông báo mới nhất</h1>
          <p>Tin trường, tin khoa — xem nhanh tại một nơi.</p>
        </section>
        <section className="panel" aria-labelledby="connection-title">
          <div>
            <h2 id="connection-title">Kết nối máy chủ</h2>
            <p role="status" aria-live="polite">
              {connection === 'loading' && 'Đang kiểm tra kết nối…'}
              {connection === 'ready' && 'Máy chủ đã sẵn sàng.'}
              {connection === 'error' &&
                'Chưa kết nối được máy chủ. Bạn có thể thử lại.'}
            </p>
          </div>
          <button
            type="button"
            disabled={connection === 'loading'}
            onClick={() => setAttempt((value) => value + 1)}
          >
            Thử lại
          </button>
        </section>
        <section className="empty" aria-labelledby="feed-title">
          <h2 id="feed-title">Bảng tin đang được chuẩn bị</h2>
          <p>Thông báo sẽ xuất hiện khi nguồn dữ liệu được kết nối.</p>
        </section>
      </main>
      <footer>
        Dự án dành cho sinh viên CNTT SGU. Vui lòng xem nguồn gốc khi có thông
        báo.
      </footer>
    </div>
  );
}
