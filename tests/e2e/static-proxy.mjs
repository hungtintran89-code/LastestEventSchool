/**
 * Minimal static SPA + reverse proxy server for isolated M06 browser E2E.
 * Serves built frontend/dist read-only and forwards /api and /actuator to backend:8080.
 */
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';

const DIST_DIR = path.resolve(process.env.DIST_DIR || '/dist');
const BACKEND_ORIGIN = new URL(process.env.BACKEND_ORIGIN || 'http://backend:8080');
const PORT = Number(process.env.PORT || '4173');

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
};

function proxyToBackend(req, res) {
  const upstream = http.request(
    {
      hostname: BACKEND_ORIGIN.hostname,
      port: BACKEND_ORIGIN.port || 80,
      path: req.url,
      method: req.method,
      headers: {
        ...req.headers,
        host: BACKEND_ORIGIN.host,
      },
    },
    (upstreamRes) => {
      res.writeHead(upstreamRes.statusCode || 502, upstreamRes.headers);
      upstreamRes.pipe(res);
    },
  );
  upstream.on('error', () => {
    if (!res.headersSent) {
      res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({ code: 'BAD_GATEWAY', detail: 'Backend unreachable' }));
    }
  });
  req.pipe(upstream);
}

function serveStatic(req, res) {
  const url = new URL(req.url || '/', 'http://frontend');
  let pathname;
  try {
    pathname = decodeURIComponent(url.pathname);
  } catch {
    res.writeHead(400);
    res.end('Bad Request');
    return;
  }

  const candidate = path.resolve(DIST_DIR, '.' + pathname);
  const insideDist =
    candidate === DIST_DIR || candidate.startsWith(DIST_DIR + path.sep);
  if (!insideDist) {
    res.writeHead(403);
    res.end('Forbidden');
    return;
  }

  let filePath = candidate;
  if (fs.existsSync(filePath) && fs.statSync(filePath).isDirectory()) {
    filePath = path.join(filePath, 'index.html');
  } else if (!fs.existsSync(filePath)) {
    // SPA fallback for client routes such as /admin
    if (path.extname(pathname)) {
      res.writeHead(404);
      res.end('Not Found');
      return;
    }
    filePath = path.join(DIST_DIR, 'index.html');
  }

  const ext = path.extname(filePath).toLowerCase();
  res.writeHead(200, {
    'Content-Type': MIME[ext] || 'application/octet-stream',
    'Cache-Control': ext === '.html' ? 'no-store' : 'public, max-age=300',
  });
  if (req.method === 'HEAD') {
    res.end();
    return;
  }
  fs.createReadStream(filePath).pipe(res);
}

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '/').split('?')[0];
  if (urlPath.startsWith('/api/') || urlPath === '/api' || urlPath.startsWith('/actuator/')) {
    proxyToBackend(req, res);
    return;
  }
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.writeHead(405);
    res.end('Method Not Allowed');
    return;
  }
  serveStatic(req, res);
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`static-proxy listening on 0.0.0.0:${PORT} -> ${BACKEND_ORIGIN.origin}`);
});
