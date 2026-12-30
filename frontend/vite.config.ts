import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

const ALLOWED_PROXY_HOSTS = new Set([
  '127.0.0.1',
  'localhost',
  '::1',
  'backend',
]);

function resolveProxyTarget(raw?: string): string {
  const candidate = raw ?? 'http://127.0.0.1:8080';
  const parsed = new URL(candidate);
  if (parsed.protocol !== 'http:') {
    throw new Error(
      `Unsupported BACKEND_PROXY_TARGET protocol: ${parsed.protocol}`,
    );
  }
  if (!ALLOWED_PROXY_HOSTS.has(parsed.hostname)) {
    throw new Error(`Disallowed BACKEND_PROXY_TARGET host: ${parsed.hostname}`);
  }
  if (
    parsed.username ||
    parsed.password ||
    parsed.search ||
    parsed.hash ||
    parsed.pathname !== '/'
  ) {
    throw new Error('BACKEND_PROXY_TARGET must be a clean origin URL');
  }
  return parsed.origin;
}

export default defineConfig({
  plugins: [react()],
  ...(process.env.VITE_CACHE_DIR
    ? { cacheDir: process.env.VITE_CACHE_DIR }
    : {}),
  server: {
    host: '127.0.0.1',
    // Windows Docker bind mounts can miss filesystem events; opt in only for local Compose.
    ...(process.env.VITE_USE_POLLING === 'true'
      ? { watch: { usePolling: true, interval: 750 } }
      : {}),
    proxy: {
      '/actuator/health': {
        target: resolveProxyTarget(process.env.BACKEND_PROXY_TARGET),
      },
      '/api': {
        target: resolveProxyTarget(process.env.BACKEND_PROXY_TARGET),
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./tests/setup.ts'],
    include: ['tests/**/*.test.{ts,tsx}'],
    restoreMocks: true,
  },
});
