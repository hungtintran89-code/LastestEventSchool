/**
 * Real headless Chromium E2E suite for M06 driven via Chrome DevTools Protocol (CDP).
 * Runs inside the digest-pinned official Playwright Docker image with zero extra npm deps.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const FRONTEND_BASE = process.env.FRONTEND_BASE_URL || 'http://frontend:4173';
const ADMIN_USERNAME = process.env.E2E_ADMIN_USERNAME || 'e2e-admin';
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD || '';

function findChromiumBinary() {
  const root = '/ms-playwright';
  const entries = fs.readdirSync(root).filter((name) => name.startsWith('chromium-'));
  for (const dir of entries) {
    const candidate = path.join(root, dir, 'chrome-linux64', 'chrome');
    if (fs.existsSync(candidate)) return candidate;
    const alt = path.join(root, dir, 'chrome-linux', 'chrome');
    if (fs.existsSync(alt)) return alt;
  }
  throw new Error('Could not find Chromium binary under /ms-playwright');
}

async function waitForHttp(url, timeoutMs = 30000) {
  const deadline = Date.now() + timeoutMs;
  let lastError;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(url, { signal: AbortSignal.timeout(2000) });
      if (res.ok) return res;
      lastError = new Error(`HTTP ${res.status}`);
    } catch (err) {
      lastError = err;
    }
    await new Promise((r) => setTimeout(r, 250));
  }
  throw new Error(`Timed out waiting for ${url}: ${lastError}`);
}

class CdpClient {
  constructor(wsUrl) {
    this.ws = new WebSocket(wsUrl);
    this.nextId = 1;
    this.pending = new Map();
    this.exceptions = [];
    this.consoleErrors = [];
  }

  async connect() {
    await new Promise((resolve, reject) => {
      this.ws.addEventListener('open', resolve, { once: true });
      this.ws.addEventListener('error', reject, { once: true });
    });
    this.ws.addEventListener('message', (event) => {
      const msg = JSON.parse(String(event.data));
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id);
        this.pending.delete(msg.id);
        if (msg.error) reject(new Error(`CDP ${msg.error.message}`));
        else resolve(msg.result);
      } else if (msg.method === 'Runtime.exceptionThrown') {
        const desc =
          msg.params?.exceptionDetails?.exception?.description ||
          msg.params?.exceptionDetails?.text ||
          'Unknown exception';
        this.exceptions.push(desc);
      } else if (
        msg.method === 'Runtime.consoleAPICalled' &&
        msg.params?.type === 'error'
      ) {
        this.consoleErrors.push(
          (msg.params.args || []).map((a) => a.value ?? a.description).join(' '),
        );
      }
    });
    await this.send('Page.enable');
    await this.send('Runtime.enable');
  }

  send(method, params = {}) {
    const id = this.nextId++;
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      this.ws.send(JSON.stringify({ id, method, params }));
    });
  }

  async eval(expression) {
    const res = await this.send('Runtime.evaluate', {
      expression,
      awaitPromise: true,
      returnByValue: true,
    });
    if (res.exceptionDetails) {
      throw new Error(
        `Page eval failed: ${res.exceptionDetails.exception?.description || res.exceptionDetails.text}`,
      );
    }
    return res.result?.value;
  }

  async waitFor(expression, label, timeoutMs = 15000) {
    const deadline = Date.now() + timeoutMs;
    while (Date.now() < deadline) {
      const val = await this.eval(expression);
      if (val) return val;
      await new Promise((r) => setTimeout(r, 150));
    }
    const snippet = await this.eval('document.body?.innerText?.slice(0, 600) || ""');
    throw new Error(`Timed out waiting for [${label}]. Body snippet:\n${snippet}`);
  }

  async navigate(url) {
    await this.send('Page.navigate', { url });
    await this.waitFor('document.readyState === "complete"', `load ${url}`);
  }

  async setViewport(width, height, mobile = false) {
    await this.send('Emulation.setDeviceMetricsOverride', {
      width,
      height,
      deviceScaleFactor: mobile ? 2 : 1,
      mobile,
    });
  }

  async pressEscape() {
    await this.send('Input.dispatchKeyEvent', {
      type: 'keyDown',
      key: 'Escape',
      code: 'Escape',
      windowsVirtualKeyCode: 27,
    });
    await this.send('Input.dispatchKeyEvent', {
      type: 'keyUp',
      key: 'Escape',
      code: 'Escape',
      windowsVirtualKeyCode: 27,
    });
  }

  close() {
    this.ws.close();
  }
}

async function run() {
  await waitForHttp(`${FRONTEND_BASE}/actuator/health`);
  await waitForHttp(`${FRONTEND_BASE}/`);

  const chromeBin = findChromiumBinary();
  const chrome = spawn(
    chromeBin,
    [
      '--headless=new',
      '--no-sandbox',
      '--disable-gpu',
      '--disable-dev-shm-usage',
      '--remote-debugging-port=9222',
      '--user-data-dir=/tmp/chrome-e2e-profile',
      'about:blank',
    ],
    { stdio: ['ignore', 'pipe', 'pipe'] },
  );

  let chromeStderr = '';
  chrome.stderr.on('data', (chunk) => {
    chromeStderr += chunk.toString();
  });

  try {
    await waitForHttp('http://127.0.0.1:9222/json/version', 20000);
    const listRes = await waitForHttp('http://127.0.0.1:9222/json/list', 10000);
    const targets = await listRes.json();
    const pageTarget = targets.find((t) => t.type === 'page') || targets[0];
    assert.ok(pageTarget?.webSocketDebuggerUrl, 'No Chromium page target found');

    const cdp = new CdpClient(pageTarget.webSocketDebuggerUrl);
    await cdp.connect();

    // 1. Desktop public feed (1280x800)
    await cdp.setViewport(1280, 800, false);
    await cdp.navigate(`${FRONTEND_BASE}/`);

    await cdp.waitFor(
      'document.querySelectorAll("[data-testid=announcement-card]").length === 20',
      'initial 20 cards loaded',
    );

    const initialCheck = await cdp.eval(`(() => {
      const cards = [...document.querySelectorAll('[data-testid="announcement-card"]')];
      const text = document.body.innerText;
      const htmlLower = document.body.innerHTML.toLowerCase();
      const links = [...document.querySelectorAll('a.open-link')];
      const safeLinks = links.every(a =>
        a.href.startsWith('https://') &&
        a.target === '_blank' &&
        a.rel.includes('noopener') &&
        a.rel.includes('noreferrer')
      );
      const tgBtn = [...document.querySelectorAll('button')].find(b => b.textContent.includes('Chưa kích hoạt'));
      return {
        cardCount: cards.length,
        hasCommonPost: text.includes('Thông báo toàn trường mới nhất'),
        hasCnttPost: text.includes('Thông báo riêng Khoa CNTT'),
        hasToanPost: text.includes('Thông báo riêng Khoa Toán'),
        hasDayWithoutMidnight: text.includes('15/04/2026') && !text.includes('15/04/2026 · 00:00'),
        hasFirstSeenLabel: text.includes('Phát hiện'),
        hasNoCaptionLabel: text.includes('Bài đăng có hình ảnh — mở bài gốc để xem'),
        telegramDisabled: Boolean(tgBtn && tgBtn.disabled),
        safeLinks,
        linkCount: links.length,
        adminMentionCount: (htmlLower.match(/\\/admin/g) || []).length + (text.toLowerCase().match(/\\badmin\\b/g) || []).length,
      };
    })()`);

    assert.equal(initialCheck.cardCount, 20);
    assert.equal(initialCheck.hasCommonPost, true, 'Missing university-wide post');
    assert.equal(initialCheck.hasCnttPost, false, 'Unselected Khoa CNTT post leaked into default Toàn trường feed');
    assert.equal(initialCheck.hasToanPost, false, 'Unselected Khoa Toan post leaked into default Toàn trường feed');
    assert.equal(initialCheck.hasDayWithoutMidnight, true, 'DAY precision failed');
    assert.equal(initialCheck.hasFirstSeenLabel, true, 'FIRST_SEEN label missing');
    assert.equal(initialCheck.hasNoCaptionLabel, true, 'NO_CAPTION label missing');
    assert.equal(initialCheck.telegramDisabled, true, 'Telegram should be disabled');
    assert.equal(initialCheck.safeLinks, true, 'External links failed safety attributes');
    assert.equal(initialCheck.adminMentionCount, 0, 'Public DOM leaked admin reference!');

    // 2. Cursor pagination ("Xem thêm tin cũ")
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Xem thêm tin cũ');
      if (!btn) throw new Error('Load more button missing');
      btn.click();
    })()`);
    await cdp.waitFor(
      'document.querySelectorAll("[data-testid=announcement-card]").length === 23 && document.body.innerText.includes("Đã hiển thị hết")',
      'page 2 appended without duplicates',
    );
    const uniqueTitles = await cdp.eval(`(() => {
      const titles = [...document.querySelectorAll('[data-testid="announcement-card"] .notice-title')].map(el => el.textContent.trim());
      return { total: titles.length, unique: new Set(titles).size };
    })()`);
    assert.equal(uniqueTitles.total, 23);
    assert.equal(uniqueTitles.unique, 23, 'Duplicate cards found across cursor pages');

    // 3. Multi-faculty selection + stale banner + toggling Toàn trường OFF + reload persistence
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.includes('Chọn khoa / kênh:'));
      btn.click();
    })()`);
    await cdp.waitFor('Boolean(document.getElementById("faculty-picker-panel"))', 'faculty picker opened');

    // Check Khoa CNTT, then Khoa Toán - Ứng dụng
    await cdp.eval(`(() => {
      const label = [...document.querySelectorAll('.picker-option')].find(el => el.textContent.includes('Công nghệ Thông tin'));
      label.querySelector('input').click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Thông báo riêng Khoa CNTT")',
      'Khoa CNTT selected',
    );
    await cdp.eval(`(() => {
      const label = [...document.querySelectorAll('.picker-option')].find(el => el.textContent.includes('Khoa Toán'));
      label.querySelector('input').click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Thông báo riêng Khoa CNTT") && document.body.innerText.includes("Thông báo riêng Khoa Toán") && document.body.innerText.includes("các thông báo đã lưu vẫn được giữ nguyên")',
      'multi-faculty includes Khoa CNTT & Khoa Toan + stale/error banner',
    );

    // Uncheck Toàn trường -> must hide university-wide posts while keeping selected channels
    await cdp.eval(`(() => {
      const label = [...document.querySelectorAll('.picker-option')].find(el => el.textContent.includes('Toàn trường'));
      label.querySelector('input').click();
    })()`);
    await cdp.waitFor(
      '!document.body.innerText.includes("Thông báo toàn trường mới nhất") && document.body.innerText.includes("Thông báo riêng Khoa CNTT") && document.body.innerText.includes("Thông báo riêng Khoa Toán")',
      'disabling Toàn trường hides common posts while showing selected channels',
    );

    // Escape closes faculty picker
    await cdp.pressEscape();
    await cdp.waitFor('!document.getElementById("faculty-picker-panel")', 'Escape closes picker');

    // Reload page -> localStorage must persist includeCommon=false + selected channels
    await cdp.send('Page.reload', { ignoreCache: false });
    await cdp.waitFor(
      'document.querySelectorAll("[data-testid=announcement-card]").length === 4 && !document.body.innerText.includes("Thông báo toàn trường mới nhất") && document.body.innerText.includes("Thông báo riêng Khoa Toán")',
      'includeCommon=false persisted after reload',
    );

    // Reset back to default (Toàn trường) before DRL step
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.includes('Chọn khoa / kênh:'));
      btn.click();
    })()`);
    await cdp.waitFor('Boolean(document.getElementById("faculty-picker-panel"))', 'faculty picker reopened');
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Mặc định (Toàn trường)');
      btn.click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Thông báo toàn trường mới nhất") && !document.body.innerText.includes("Thông báo riêng Khoa Toán")',
      'reset to default Toàn trường',
    );
    await cdp.pressEscape();

    // 4. Submit Feedback with XSS probe payload
    const xssPayload = '<script>window.__m06Xss=1</script> Mong thêm Page Khoa Ngoại ngữ SGU';
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Gửi góp ý nâng cấp');
      btn.click();
    })()`);
    await cdp.waitFor('Boolean(document.getElementById("feedback-message"))', 'feedback modal opened');
    await cdp.eval(`(() => {
      const setVal = (el, val) => {
        const setter = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value').set;
        setter.call(el, val);
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
      };
      setVal(document.getElementById('feedback-category'), 'NEW_SOURCE');
      setVal(document.getElementById('feedback-message'), ${JSON.stringify(xssPayload)});
      setVal(document.getElementById('feedback-contact'), 'sv-e2e@sgu.edu.vn');
      const submit = [...document.querySelectorAll('.modal-dialog button[type="submit"]')][0];
      submit.click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Góp ý đã được ghi nhận")',
      'feedback persisted with 201',
    );
    await cdp.pressEscape();
    await cdp.waitFor('!document.querySelector(".modal-dialog")', 'Escape closes feedback modal');

    // 5. Hidden /admin flow: wrong password 401 -> real login -> create faculty -> read XSS feedback safely -> mark READ -> logout
    await cdp.navigate(`${FRONTEND_BASE}/admin`);
    await cdp.waitFor('Boolean(document.getElementById("admin-username"))', 'admin login screen');

    // Wrong password rejected
    await cdp.eval(`(() => {
      const setVal = (el, val) => {
        const setter = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value').set;
        setter.call(el, val);
        el.dispatchEvent(new Event('input', { bubbles: true }));
      };
      setVal(document.getElementById('admin-username'), ${JSON.stringify(ADMIN_USERNAME)});
      setVal(document.getElementById('admin-password'), 'wrong-password-123456');
      document.querySelector('form button[type="submit"]').click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Sai tài khoản hoặc mật khẩu")',
      'wrong password shows 401 message',
    );

    // Real admin login
    await cdp.eval(`(() => {
      const setVal = (el, val) => {
        const setter = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value').set;
        setter.call(el, val);
        el.dispatchEvent(new Event('input', { bubbles: true }));
      };
      setVal(document.getElementById('admin-password'), ${JSON.stringify(ADMIN_PASSWORD)});
      document.querySelector('form button[type="submit"]').click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Quản trị Bảng tin sự kiện")',
      'admin authenticated',
    );

    // Create faculty via Admin API
    await cdp.eval(`(() => {
      const tab = [...document.querySelectorAll('[role="tab"]')].find(t => t.textContent.includes('Danh mục khoa'));
      tab.click();
    })()`);
    await cdp.waitFor('Boolean(document.getElementById("fac-key"))', 'faculties tab opened');
    await cdp.eval(`(() => {
      const setVal = (el, val) => {
        const setter = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value').set;
        setter.call(el, val);
        el.dispatchEvent(new Event('input', { bubbles: true }));
      };
      setVal(document.getElementById('fac-key'), 'sgu-ngoai-ngu');
      setVal(document.getElementById('fac-name'), 'Khoa Ngoại ngữ');
      document.querySelector('form button[type="submit"]').click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Khoa Ngoại ngữ") && document.body.innerText.includes("sgu-ngoai-ngu")',
      'new faculty created',
    );

    // Source controls: explicit scope edit, prerequisites and actual AdminRunView field names.
    await cdp.eval(`(()=>{[...document.querySelectorAll('[role="tab"]')].find(t=>t.textContent.startsWith('Nguồn tin')).click();})()`);
    await cdp.waitFor('document.body.innerText.includes("Danh sách nguồn tin")','source tab');
    const scopedControls=await cdp.eval(`(()=>{const row=[...document.querySelectorAll('.admin-row')].find(r=>r.innerText.includes('Trường Đại học Sài Gòn'));return {canEdit:[...row.querySelectorAll('button')].some(b=>b.textContent.trim()==='Sửa'),syncDisabled:[...row.querySelectorAll('button')].find(b=>b.textContent.trim()==='Đồng bộ').disabled};})()`);
    assert.equal(scopedControls.canEdit,true);assert.equal(scopedControls.syncDisabled,true,'Unvalidated source must explain prerequisites before sync');
    await cdp.eval(`(()=>{const row=[...document.querySelectorAll('.admin-row')].find(r=>r.innerText.includes('Trường Đại học Sài Gòn'));[...row.querySelectorAll('button')].find(b=>b.textContent.trim()==='Sửa').click();})()`);
    await cdp.waitFor('document.body.innerText.includes("Cập nhật tên / phạm vi nguồn tin")','source editor');
    await cdp.eval(`(()=>{const input=[...document.querySelectorAll('#new-source-heading + form input[type="checkbox"]')][0];input.click();})()`);
    assert.equal(await cdp.eval(`[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='Lưu phạm vi').disabled`),true,'Unscoped source cannot be saved');
    await cdp.eval(`(()=>{document.querySelector('#new-source-heading + form input[type="checkbox"]').click();[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='Lưu phạm vi').click();})()`);
    await cdp.waitFor('Boolean(document.querySelector("[role=status]")) && document.body.innerText.includes("Đã cập nhật phạm vi")','source scope saved');
    await cdp.eval(`(()=>{const row=[...document.querySelectorAll('.admin-row')].find(r=>r.innerText.includes('Trường Đại học Sài Gòn'));[...row.querySelectorAll('button')].find(b=>b.textContent.trim()==='Xem lịch sử').click();})()`);
    await cdp.waitFor('document.body.innerText.includes("Checkpoint") && /nhận\\s+12, thêm\\s+12/.test(document.body.innerText)','source run counts');

    // Inspect feedback tab & confirm XSS string rendered strictly as plain text
    await cdp.eval(`(() => {
      const tab = [...document.querySelectorAll('[role="tab"]')].find(t => t.textContent.includes('Góp ý người dùng'));
      tab.click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Mong thêm Page Khoa Ngoại ngữ SGU")',
      'feedback visible in admin',
    );
    const xssCheck = await cdp.eval(`(() => ({
      xssExecuted: window.__m06Xss !== undefined,
      hasLiteralScriptText: document.body.innerText.includes('<script>window.__m06Xss=1</script>'),
    }))()`);
    assert.equal(xssCheck.xssExecuted, false, 'XSS payload executed in admin UI!');
    assert.equal(xssCheck.hasLiteralScriptText, true, 'Feedback text was not rendered verbatim');

    // Mark feedback READ
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Đánh dấu đã đọc');
      btn.click();
    })()`);
    await cdp.waitFor(
      'document.body.innerText.includes("Đã chuyển góp ý")',
      'feedback marked READ',
    );

    // DRL classification runs automatically via backend pipeline (Nhãn ĐRL manual tab removed per D-29).
    const clickText = async (text) => cdp.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(b=>b.textContent.trim()===${JSON.stringify(text)});if(!b||b.disabled)throw new Error('Missing enabled button');b.click();})()`);
    const hasManualDrlTab = await cdp.eval(`[...document.querySelectorAll('[role="tab"]')].some(b=>b.textContent.trim()==='Nhãn ĐRL')`);
    assert.equal(hasManualDrlTab, false, 'Manual Nhãn ĐRL tab should be removed from /admin (D-29)');
    const processed = await cdp.eval(`(async()=>{const c=await (await fetch('/api/admin/auth/csrf')).json();const r=await fetch('/api/admin/drl/process',{method:'POST',credentials:'same-origin',headers:{[c.headerName]:c.token}});if(!r.ok)throw new Error('DRL process failed: '+r.status);return r.json();})()`);
    assert.ok(processed.processed >= 1, 'DRL automatic classifier should process pending announcements');
    const drlBefore=await cdp.eval(`(async()=>{const r=await fetch('/api/v1/announcements?drlOnly=true');if(!r.ok)throw new Error('DRL feed failed');return r.json();})()`);
    assert.equal(drlBefore.items.length,1);assert.equal(drlBefore.items[0].hasDrl,true);
    await cdp.navigate(`${FRONTEND_BASE}/`);
    await cdp.waitFor('document.querySelectorAll("[data-testid=announcement-card]").length>1','all posts before DRL filter');
    await clickText('Có thông tin cộng ĐRL');
    await cdp.waitFor(`document.querySelectorAll('[data-testid=announcement-card]').length===1 && !document.body.innerText.includes('Đang tải…')`,'server-side DRL public filter');
    assert.equal(await cdp.eval(`document.querySelector('[data-testid=announcement-card]').innerText.includes('Có thông tin cộng ĐRL')`),true);
    await clickText('Tất cả bài');
    await cdp.waitFor('document.querySelectorAll("[data-testid=announcement-card]").length>1','clear DRL filter');
    await cdp.navigate(`${FRONTEND_BASE}/admin`);
    await cdp.waitFor(`document.body.innerText.includes('Đang đăng nhập với tài khoản')`,'admin before logout');

    // Logout & verify session cleared
    await cdp.eval(`(() => {
      const btn = [...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Đăng xuất');
      btn.click();
    })()`);
    await cdp.waitFor('Boolean(document.getElementById("admin-username"))', 'admin logged out');

    // 6. Mobile responsive check (390x844)
    await cdp.setViewport(390, 844, true);
    await cdp.navigate(`${FRONTEND_BASE}/`);
    await cdp.waitFor(
      'document.querySelectorAll("[data-testid=announcement-card]").length > 0',
      'mobile feed rendered',
    );
    const mobileMetrics = await cdp.eval(`(() => ({
      innerWidth: window.innerWidth,
      scrollWidth: document.documentElement.scrollWidth,
      cardCount: document.querySelectorAll('[data-testid="announcement-card"]').length,
    }))()`);
    assert.ok(
      mobileMetrics.scrollWidth <= mobileMetrics.innerWidth,
      `Horizontal overflow on mobile: scrollWidth=${mobileMetrics.scrollWidth} > innerWidth=${mobileMetrics.innerWidth}`,
    );

    assert.deepEqual(cdp.exceptions, [], `Uncaught page exceptions: ${cdp.exceptions.join('; ')}`);

    console.log(
      JSON.stringify({
        checks_passed: true,
        browser: 'Chromium (mcr.microsoft.com/playwright)',
        desktop_viewport: '1280x800',
        mobile_viewport: '390x844',
        initial_default_cntt_cards: initialCheck.cardCount,
        paginated_total_cards: uniqueTitles.total,
        public_admin_mentions: initialCheck.adminMentionCount,
        multi_faculty_and_common_only_persisted: true,
        feedback_xss_safe_and_admin_read: true,
        admin_auth_csrf_faculty_logout: true,
        drl_classify_review_filter_and_reset: true,
        mobile_horizontal_overflow: mobileMetrics.scrollWidth > mobileMetrics.innerWidth,
        uncaught_js_exceptions: cdp.exceptions.length,
      }),
    );

    cdp.close();
  } finally {
    chrome.kill('SIGTERM');
    if (chromeStderr && process.env.E2E_DEBUG === '1') {
      console.error(chromeStderr);
    }
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
