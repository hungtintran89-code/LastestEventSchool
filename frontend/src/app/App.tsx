import { lazy, Suspense } from 'react';
import { PublicFeedPage } from '../features/announcements/PublicFeedPage';

const AdminPage = lazy(() =>
  import('../features/admin/AdminPage').then((mod) => ({
    default: mod.AdminPage,
  })),
);

function isAdminPath(): boolean {
  return /^\/admin(?:\/|$)/.test(window.location.pathname);
}

export default function App() {
  if (isAdminPath()) {
    return (
      <Suspense
        fallback={
          <main className="admin-shell">
            <div className="container">
              <div className="admin-login-box">
                <p>Đang tải trang quản trị…</p>
              </div>
            </div>
          </main>
        }
      >
        <AdminPage />
      </Suspense>
    );
  }
  return <PublicFeedPage />;
}
