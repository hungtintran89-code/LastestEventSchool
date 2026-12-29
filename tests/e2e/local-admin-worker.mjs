// Appended to the reviewed CDP helper by admin_browser_check.py; only local app credentials via stdin.
async function localAdminCheck(){
  const {lookup}=await import('node:dns/promises');
  const {address}=await lookup('frontend');
  const chrome=spawn(findChromiumBinary(),['--headless=new','--no-sandbox','--disable-gpu','--disable-dev-shm-usage',`--host-resolver-rules=MAP dev-ui.localhost ${address}`,'--remote-debugging-port=9222','--user-data-dir=/tmp/browser-profile','about:blank'],{stdio:['ignore','ignore','ignore']});
  let cdp;
  const output=(name,value)=>fs.writeFileSync('/out/'+name,JSON.stringify(value,null,2));
  const text=()=>cdp.eval('document.body.innerText.slice(0,24000)');
  async function login(){
    await cdp.navigate(FRONTEND_BASE+'/admin');
    await cdp.waitFor('document.body.innerText.includes("Đang đăng nhập với tài khoản")||Boolean(document.getElementById("admin-username"))','admin state');
    if(await cdp.eval('Boolean(document.getElementById("admin-username"))')){
      await cdp.eval(`(()=>{const set=(id,val)=>{const el=document.getElementById(id);Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,val);el.dispatchEvent(new Event('input',{bubbles:true}));};set('admin-username',${JSON.stringify(ADMIN_USERNAME)});set('admin-password',${JSON.stringify(ADMIN_PASSWORD)});document.querySelector('form').requestSubmit();})()`);
      await cdp.waitFor('document.body.innerText.includes("Đang đăng nhập với tài khoản")||Boolean(document.querySelector("[role=alert]"))','sign-in result');
      if(!await cdp.eval('document.body.innerText.includes("Đang đăng nhập với tài khoản")'))throw new Error('Sign-in failed. Check the credentials locally; they were not saved.');
    }
  }
  try{
    await waitForHttp('http://127.0.0.1:9222/json/version',20000);
    const tabs=await(await waitForHttp('http://127.0.0.1:9222/json/list')).json();cdp=new CdpClient(tabs.find(t=>t.type==='page').webSocketDebuggerUrl);await cdp.connect();await cdp.setViewport(1440,1000);
    await login();output('status.json',{state:'ready',at:new Date().toISOString(),text:await text()});console.log('Browser ready. The assistant can now inspect and test the local admin UI.');
    let previous=null;const deadline=Date.now()+30*60*1000;
    while(Date.now()<deadline){
      await new Promise(r=>setTimeout(r,300));
      let command;try{command=JSON.parse(fs.readFileSync('/out/command.json','utf8'));}catch{continue;}
      if(!command.id||command.id===previous)continue;
      previous=command.id;if(!/^[a-z0-9_-]{1,64}$/.test(command.id))continue;
      if(command.stop)break;
      const result={id:command.id,steps:[]};
      let syncStarted=null;
      try{
        for(const step of command.steps||[]){
          if(step.action==='login')await login();
          else if(step.action==='navigate'){
            if(!['/','/admin'].includes(step.path))throw new Error('Only local public/admin routes are allowed');
            await cdp.navigate(FRONTEND_BASE+step.path);
          }else if(step.action==='fill'){
            await cdp.eval(`(()=>{const el=document.querySelector(${JSON.stringify(step.selector)});if(!el||el.type==='password')throw new Error('Field unavailable');const prototype=el.tagName==='SELECT'?HTMLSelectElement.prototype:HTMLInputElement.prototype;Object.getOwnPropertyDescriptor(prototype,'value').set.call(el,${JSON.stringify(step.value)});el.dispatchEvent(new Event(el.tagName==='SELECT'?'change':'input',{bubbles:true}));})()`);
          }else if(step.action==='click'){
            if(step.text==='Đồng bộ ngay')syncStarted=Date.now();
            if(step.source)await cdp.waitFor(`[...document.querySelectorAll('.admin-row')].some(el=>el.innerText.includes(${JSON.stringify(step.source)}))`,'source row loaded');
            await cdp.eval(`(()=>{let root=document;if(${JSON.stringify(step.source||'')}){root=[...document.querySelectorAll('.admin-row')].find(el=>el.innerText.includes(${JSON.stringify(step.source||'')}));if(!root)throw new Error('Source row not found');}const elements=[...root.querySelectorAll('button,label')];const b=elements.find(el=>el.textContent.trim()===${JSON.stringify(step.text)})||elements.find(el=>el.textContent.trim().startsWith(${JSON.stringify(step.text)}));if(!b&&${Boolean(step.optional)})return;if(!b||b.disabled)throw new Error('Button unavailable or disabled');b.click();})()`);
          }else if(step.action==='check'){
            await cdp.eval(`(()=>{const root=document.querySelector(${JSON.stringify(step.selector)});if(!root)throw new Error('Checkbox unavailable');if(root.checked!==${Boolean(step.checked)})root.click();})()`);
          }else if(step.action==='submit')await cdp.eval(`document.querySelector(${JSON.stringify(step.selector)}).requestSubmit()`);
          else if(step.action==='wait')await new Promise(r=>setTimeout(r,Math.min(step.ms||1000,10000)));
          else if(step.action==='assertNoError'){
            const alert=await cdp.eval('document.querySelector(".admin-shell [role=alert]")?.innerText||""');
            if(alert)throw new Error('Admin action returned an error: '+alert);
          }else if(step.action==='assertLatestSync'){
            if(!syncStarted)throw new Error('No sync click in this scenario; cannot accept an old successful run');
            const run=await cdp.eval(`(async()=>{const get=async(path)=>{const r=await fetch(path,{cache:'no-store'});if(!r.ok)throw new Error('Read-only acceptance request failed: '+r.status);return r.json();};const sources=await get('/api/admin/sources');const source=sources.find(s=>s.name===${JSON.stringify(step.source)});if(!source)throw new Error('Source unavailable');const runs=await get('/api/admin/sources/'+source.id+'/runs');return runs[0];})()`);
            if(!run||run.status!=='SUCCESS'||run.errorCode||!Number.isFinite(Date.parse(run.startedAt))||Date.parse(run.startedAt)<syncStarted-5000||!['received','inserted','revised'].every(k=>Number.isInteger(run[k])&&run[k]>=0))throw new Error('Latest actual sync did not pass: '+JSON.stringify(run));
            result.steps.push({action:step.action,run});
          }else if(step.action==='assertCurrentUi'){
            const current=await cdp.eval(`(async()=>{const r=await fetch('/src/features/admin/AdminPage.tsx',{cache:'no-store'});const body=await r.text();return r.ok&&body.includes('adminWorkflow')&&body.includes('Sửa phạm vi')&&!body.includes('r.receivedCount');})()`);
            if(!current)throw new Error('Running Vite admin module is stale; restart frontend before acceptance');
          }else if(step.action!=='snapshot')throw new Error('Unsupported browser action');
          await new Promise(r=>setTimeout(r,450));
          if(['click','submit'].includes(step.action))await cdp.waitFor('![...document.querySelectorAll("button")].some(b=>/^Đang (kiểm|đồng bộ|lưu|cập nhật|xem trước)/.test(b.textContent.trim())) && ![...document.querySelectorAll(".admin-shell button")].some(b=>b.textContent.trim()==="Tải lại"&&b.disabled)','operation completed',150000);
          result.steps.push({action:step.action,text:await text()});
        }
        result.ok=true;
      }catch(e){result.ok=false;result.error=String(e.message).replaceAll(ADMIN_PASSWORD,'[redacted]');}
      result.text=await text();result.buttons=await cdp.eval('[...document.querySelectorAll("button")].map(b=>({text:b.textContent.trim(),disabled:b.disabled}))');
      const shot=await cdp.send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true});fs.writeFileSync('/out/'+command.id+'.png',Buffer.from(shot.data,'base64'));
      output('result-'+command.id+'.json',result);
      console.log('Browser check '+command.id+': '+(result.ok?'passed':'failed')+'. Result saved locally.');
      if(command.finish){if(!result.ok)process.exitCode=1;break;}
    }
  }finally{if(cdp)cdp.close();chrome.kill('SIGTERM');output('status.json',{state:'stopped',at:new Date().toISOString()});}
}
localAdminCheck().catch(e=>{const error=String(e.message).replaceAll(ADMIN_PASSWORD,'[redacted]');fs.writeFileSync('/out/last-error.json',JSON.stringify({error,at:new Date().toISOString()},null,2));console.error(error);process.exitCode=1;});
