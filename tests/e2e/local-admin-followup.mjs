// Append to the reviewed CDP helper prefix in m06-e2e.mjs.
// Runs inside the user's existing local checker container; never reads credentials or cookies.
async function localAdminFollowup() {
  const result = { checkedAt: new Date().toISOString(), checksPassed: false, checks: [] };
  const marker = 'M06 local browser acceptance ' + Date.now();
  let cdp, baseline, feedbackRemoved = false;
  const out = '/out/result-real-admin-followup.json';
  const json = (url) => cdp.eval(`(async()=>{const r=await fetch(${JSON.stringify(url)},{cache:'no-store'});if(!r.ok)throw new Error('Read failed: '+r.status);return r.json();})()`);
  const body = () => cdp.eval('document.body.innerText');
  const ready = () => cdp.waitFor(`Boolean(document.querySelector('.admin-shell')) && ![...document.querySelectorAll('button')].some(b=>/^Đang (kiểm|đồng bộ|lưu|cập nhật|xem trước)/.test(b.textContent.trim()))`, 'admin idle', 150000);
  async function click(label, rowText = null) {
    const expression = `(()=>{const root=${rowText ? `[...document.querySelectorAll('.admin-row')].find(r=>r.innerText.includes(${JSON.stringify(rowText)}))` : 'document'};if(!root)throw new Error('Row unavailable');const buttons=[...root.querySelectorAll('button')];const b=buttons.find(b=>b.textContent.trim()===${JSON.stringify(label)})||buttons.find(b=>b.textContent.trim().startsWith(${JSON.stringify(label)}));if(!b||b.disabled)throw new Error('Button unavailable: '+${JSON.stringify(label)});b.click();})()`;
    await cdp.eval(expression);
    await new Promise(r => setTimeout(r, 350));
    if (await cdp.eval('Boolean(document.querySelector(".admin-shell"))')) await ready();
  }
  async function fill(selector, value) {
    await cdp.eval(`(()=>{const e=document.querySelector(${JSON.stringify(selector)});if(!e||e.type==='password')throw new Error('Field unavailable');const p=e.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:e.tagName==='SELECT'?HTMLSelectElement.prototype:HTMLInputElement.prototype;Object.getOwnPropertyDescriptor(p,'value').set.call(e,${JSON.stringify(value)});e.dispatchEvent(new Event(e.tagName==='SELECT'?'change':'input',{bubbles:true}));})()`);
  }
  async function noError() {
    assert.equal(await cdp.eval('document.querySelector("[role=alert]")?.innerText||""'), '', 'UI returned an error');
  }
  async function admin() {
    await cdp.navigate(FRONTEND_BASE + '/admin');
    await cdp.waitFor(`document.body.innerText.includes('Đang đăng nhập với tài khoản') && document.querySelectorAll('.admin-row').length>=2`, 'authenticated workspace');
  }
  async function screenshot(name) {
    const shot = await cdp.send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
    fs.writeFileSync('/out/' + name + '.png', Buffer.from(shot.data, 'base64'));
  }
  const scope = sources => sources.map(s => ({ id: s.id, name: s.name, url: s.url, kind: s.kind, universityWide: s.universityWide, facultyIds: [...s.facultyIds].sort(), enabled: s.enabled })).sort((a,b)=>a.id.localeCompare(b.id));
  try {
    const tabs = await (await waitForHttp('http://127.0.0.1:9222/json/list')).json();
    const tab = tabs.find(t => t.type === 'page' && t.url.startsWith(FRONTEND_BASE + '/'));
    assert(tab, 'Only the existing local app tab may be used');
    cdp = new CdpClient(tab.webSocketDebuggerUrl); await cdp.connect(); await cdp.setViewport(1440,1000);
    await admin();
    baseline = { sources: await json('/api/admin/sources'), faculties: await json('/api/admin/faculties') };
    const common = baseline.sources.find(s => s.url.includes('TruongDaihocSaiGon.SGU'));
    const cntt = baseline.sources.find(s => s.url.includes('TuoitrekhoaCongngheThongtinSGU'));
    assert(common?.enabled && cntt?.enabled && common.universityWide && cntt.facultyIds.length === 1);
    const faculty = baseline.faculties.find(f => f.id === cntt.facultyIds[0]); assert(faculty);
    for (const source of [common, cntt]) {
      const checkpoint = await json('/api/admin/sources/' + source.id + '/checkpoint');
      assert.equal(checkpoint.needs_recovery, false); assert.equal(checkpoint.consecutive_failures, 0);
      result.checks.push({ action: 'checkpoint healthy', sourceId: source.id, checkpoint });
      await click('Sửa phạm vi', source.name);
      await click('Lưu phạm vi'); await noError();
    }
    assert.deepEqual(scope(await json('/api/admin/sources')), scope(baseline.sources));
    result.checks.push({ action: 'save existing source scopes without changes', passed: true });

    await click('Tắt nguồn', cntt.name); await noError();
    assert.equal((await json('/api/admin/sources')).find(s=>s.id===cntt.id).enabled, false);
    await click('Bật nguồn', cntt.name); await noError();
    assert.equal((await json('/api/admin/sources')).find(s=>s.id===cntt.id).enabled, true);
    result.checks.push({ action: 'disable and restore CNTT source', passed: true });

    await click('Danh mục khoa'); await click('Sửa', faculty.name);
    assert.equal(await cdp.eval('document.getElementById("fac-key").value'), faculty.key);
    await click('Lưu cập nhật'); await noError();
    assert.deepEqual(await json('/api/admin/faculties'), baseline.faculties);
    result.checks.push({ action: 'save existing faculty without changes', passed: true });

    await click('Nguồn tin');
    await fill('#src-name', common.name); await fill('#src-url', common.url);
    await click('Xem trước nguồn'); await noError();
    await cdp.waitFor(`document.body.innerText.includes('Xem trước') && document.querySelectorAll('.admin-row').length>=2`, 'preview result');
    await screenshot('real-admin-preview');
    await click('Lưu nguồn mới');
    assert((await body()).includes('Nguồn này đã có trong danh sách'), 'Existing Page must open edit, not claim a new source');
    assert.deepEqual(scope(await json('/api/admin/sources')), scope(baseline.sources));
    await click('Hủy sửa');
    result.checks.push({ action: 'preview real Page and duplicate source protection', passed: true });
    await screenshot('real-admin-sources');

    await cdp.navigate(FRONTEND_BASE + '/');
    await cdp.waitFor('document.querySelectorAll("[data-testid=announcement-card]").length>0', 'actual public feed');
    await click('Gửi góp ý nâng cấp'); await fill('#feedback-category', 'BUG_REPORT'); await fill('#feedback-message', marker);
    await click('Gửi góp ý');
    await cdp.waitFor(`document.body.innerText.includes('Góp ý đã được ghi nhận')`, 'feedback accepted'); await click('Đóng');
    await admin(); await click('Góp ý người dùng');
    await cdp.waitFor(`document.body.innerText.includes(${JSON.stringify(marker)})`, 'own test feedback');
    const own = (await json('/api/admin/feedback')).find(f=>f.message===marker); assert(own);
    await click('Đánh dấu đã đọc', marker); await noError();
    assert.equal((await json('/api/admin/feedback')).find(f=>f.id===own.id).status, 'READ');
    await click('Lưu trữ', marker); await noError();
    await fill('#fb-status-filter','ARCHIVED');
    await cdp.waitFor(`document.body.innerText.includes(${JSON.stringify(marker)})`, 'archived filter');
    assert.equal((await json('/api/admin/feedback?status=ARCHIVED')).find(f=>f.id===own.id).status, 'ARCHIVED');
    await click('Đánh dấu mới', marker); await noError();
    await fill('#fb-status-filter','NEW'); await cdp.waitFor(`document.body.innerText.includes(${JSON.stringify(marker)})`, 'new filter');
    assert.equal((await json('/api/admin/feedback?status=NEW')).find(f=>f.id===own.id).status, 'NEW');
    await click('Xóa', marker); await noError();
    assert(!(await json('/api/admin/feedback')).some(f=>f.id===own.id)); feedbackRemoved = true;
    result.checks.push({ action: 'public feedback submit, read, archive, filter, restore and delete only own test record', passed: true });
    await fill('#fb-status-filter',''); await click('Nguồn tin');
    assert.deepEqual(scope(await json('/api/admin/sources')), scope(baseline.sources));
    assert.deepEqual(await json('/api/admin/faculties'), baseline.faculties);
    await cdp.setViewport(390,844,true);
    assert.equal(await cdp.eval('document.documentElement.scrollWidth>innerWidth'),false,'Admin mobile overflow');
    await screenshot('real-admin-mobile'); await cdp.setViewport(1440,1000);
    result.checks.push({ action: 'admin mobile layout and original source/faculty configuration preserved', passed: true });
    assert.equal(cdp.exceptions.length,0,'Uncaught browser exception');
    await click('Đăng xuất');
    await cdp.waitFor('Boolean(document.getElementById("admin-username"))','logout screen');
    const denied = await cdp.eval(`(async()=>{const r=await fetch('/api/admin/sources',{cache:'no-store'});return r.status;})()`);
    assert.equal(denied,401); result.checks.push({ action: 'logout and anonymous admin API rejected', passed: true });
    await cdp.navigate(FRONTEND_BASE + '/');
    await cdp.waitFor('document.querySelectorAll("[data-testid=announcement-card]").length>0','public feed after logout');
    await screenshot('real-public-final');
    result.checksPassed = true;
  } catch (e) {
    result.error = String(e.message); process.exitCode = 1;
  } finally {
    // Restore only source toggles and the feedback record created by this exact run, via the UI.
    if (cdp && !result.checksPassed) {
      try {
        await admin();
        for (const s of baseline?.sources || []) {
          const current = (await json('/api/admin/sources')).find(v=>v.id===s.id);
          if (s.enabled && current && !current.enabled) { await click('Nguồn tin'); await click('Bật nguồn',s.name); await noError(); }
        }
        if (!feedbackRemoved) {
          const own = (await json('/api/admin/feedback')).find(f=>f.message===marker);
          if (own) { await click('Góp ý người dùng'); await fill('#fb-status-filter',''); await cdp.waitFor(`document.body.innerText.includes(${JSON.stringify(marker)})`,'cleanup own feedback'); await click('Xóa',marker); await noError(); }
        }
        result.cleanupPassed = true;
      } catch (e) { result.cleanupPassed = false; result.cleanupError = String(e.message); }
    }
    if (cdp) { result.uncaughtExceptions=cdp.exceptions; result.finalText=(await body()).slice(0,16000); cdp.close(); }
    fs.writeFileSync(out,JSON.stringify(result,null,2)); console.log(JSON.stringify(result));
  }
}
await localAdminFollowup();
