#!/usr/bin/env node
/* Drives the phone page in headless Chrome against the fake server, over the DevTools protocol. No npm packages.
     node tools/phone-dev/browser-check.js [--shot path.png]
   Needs Chrome at the usual Windows path, or CHROME=<path>. Checks add, an offer, More options, edit, erase,
   erase of one day of a repeating plan, and a failed call. With --shot it also draws the page as the mock does
   (docs/screenshots/phone-editor.png) and saves it. This is a check for the person building the page, not part of the frame. */
'use strict';
const http = require('http');
const net = require('net');
const crypto = require('crypto');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { spawn } = require('child_process');
const assert = require('assert');
const { createServer } = require('./server.js');

const CHROME = process.env.CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const shotIdx = process.argv.indexOf('--shot');
const SHOT = shotIdx > 0 ? process.argv[shotIdx + 1] : null;
const WIDTH = +(process.env.WIDTH || 390), HEIGHT = +(process.env.HEIGHT || 844);

// ---------- a tiny WebSocket client ----------
function wsConnect(url) {
  return new Promise((resolve, reject) => {
    const u = new URL(url);
    const key = crypto.randomBytes(16).toString('base64');
    const sock = net.connect(+u.port, u.hostname, () => {
      sock.write('GET ' + u.pathname + ' HTTP/1.1\r\nHost: ' + u.host + '\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: ' + key + '\r\nSec-WebSocket-Version: 13\r\n\r\n');
    });
    let buf = Buffer.alloc(0), upgraded = false;
    const handlers = [];
    const api = { send(obj) {
      const data = Buffer.from(JSON.stringify(obj)), n = data.length, mask = crypto.randomBytes(4);
      const head = n < 126 ? Buffer.from([0x81, 0x80 | n]) : n < 65536 ? Buffer.from([0x81, 0x80 | 126, n >> 8, n & 255]) : (() => { const h = Buffer.alloc(10); h[0] = 0x81; h[1] = 0x80 | 127; h.writeBigUInt64BE(BigInt(n), 2); return h; })();
      const masked = Buffer.alloc(n); for (let i = 0; i < n; i++) masked[i] = data[i] ^ mask[i % 4];
      sock.write(Buffer.concat([head, mask, masked]));
    }, on(fn) { handlers.push(fn); }, close() { sock.destroy(); } };
    let frag = [];
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      if (!upgraded) {
        const i = buf.indexOf('\r\n\r\n'); if (i < 0) return;
        upgraded = true; buf = buf.slice(i + 4); resolve(api);
      }
      for (;;) {
        if (buf.length < 2) return;
        let len = buf[1] & 127, off = 2;
        if (len === 126) { if (buf.length < 4) return; len = buf.readUInt16BE(2); off = 4; }
        else if (len === 127) { if (buf.length < 10) return; len = Number(buf.readBigUInt64BE(2)); off = 10; }
        if (buf.length < off + len) return;
        const fin = buf[0] & 0x80, op = buf[0] & 15, payload = buf.slice(off, off + len);
        buf = buf.slice(off + len);
        if (op === 8) return;
        if (op === 1 || op === 0) { frag.push(payload); if (fin) { const t = Buffer.concat(frag).toString('utf8'); frag = []; handlers.forEach((h) => h(JSON.parse(t))); } }
      }
    });
    sock.on('error', reject);
  });
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
function getJson(url) { return new Promise((ok, bad) => http.get(url, (r) => { let s = ''; r.on('data', (c) => (s += c)); r.on('end', () => { try { ok(JSON.parse(s)); } catch (e) { bad(e); } }); }).on('error', bad)); }

async function main() {
  const server = createServer();
  await new Promise((ok) => server.listen(0, '127.0.0.1', ok));
  const base = 'http://127.0.0.1:' + server.address().port;
  const post = (p, b) => fetch(base + p, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(b || {}) }).then((r) => r.json());
  const state = () => fetch(base + '/dev/state').then((r) => r.json());

  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'pamcal-chrome-'));
  const port = 9300 + Math.floor(Math.random() * 500);
  const chrome = spawn(CHROME, ['--headless=new', '--disable-gpu', '--no-first-run', '--hide-scrollbars', '--remote-debugging-port=' + port, '--user-data-dir=' + profile, '--window-size=' + WIDTH + ',' + HEIGHT, 'about:blank'], { stdio: 'ignore' });
  let cdp = null, id = 0;
  const pending = {};
  const failures = [];
  const consoleMsgs = [], outside = [];
  try {
    let targets = null;
    for (let i = 0; i < 50 && !targets; i++) { try { targets = await getJson('http://127.0.0.1:' + port + '/json'); } catch (e) { await sleep(200); } }
    const page = targets.find((t) => t.type === 'page');
    cdp = await wsConnect(page.webSocketDebuggerUrl);
    cdp.on((m) => {
      if (m.id && pending[m.id]) { pending[m.id](m); delete pending[m.id]; }
      if (m.method === 'Runtime.consoleAPICalled') consoleMsgs.push(m.params.type + ': ' + m.params.args.map((a) => a.value).join(' '));
      if (m.method === 'Runtime.exceptionThrown') consoleMsgs.push('EXCEPTION: ' + JSON.stringify(m.params.exceptionDetails.exception && m.params.exceptionDetails.exception.description));
      if (m.method === 'Network.requestWillBeSent' && !m.params.request.url.startsWith(base) && !m.params.request.url.startsWith('data:')) outside.push(m.params.request.url);
    });
    const cmd = (method, params) => new Promise((ok) => { const i = ++id; pending[i] = ok; cdp.send({ id: i, method, params: params || {} }); });
    const evalJs = async (expr) => {
      const r = await cmd('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
      if (r.result.exceptionDetails) throw new Error('page error: ' + JSON.stringify(r.result.exceptionDetails.exception && r.result.exceptionDetails.exception.description));
      return r.result.result.value;
    };
    await cmd('Page.enable'); await cmd('Runtime.enable'); await cmd('Network.enable');
    await cmd('Emulation.setDeviceMetricsOverride', { width: WIDTH, height: HEIGHT, deviceScaleFactor: 1, mobile: true });
    await cmd('Emulation.setTouchEmulationEnabled', { enabled: true });
    await cmd('Emulation.setTimezoneOverride', { timezoneId: 'America/Chicago' });

    const waitFor = async (expr, what, ms) => {
      const end = Date.now() + (ms || 4000);
      while (Date.now() < end) { try { if (await evalJs(expr)) return; } catch (e) { /* page not ready */ } await sleep(60); }
      throw new Error('timed out waiting for ' + what);
    };
    const tapSel = async (sel) => {          // a real touch at the middle of the element
      const box = await evalJs('(function(){var e=document.querySelector(' + JSON.stringify(sel) + ');if(!e)return null;e.scrollIntoView({block:"center"});var r=e.getBoundingClientRect();return {x:r.left+r.width/2,y:r.top+r.height/2,w:r.width,h:r.height}})()');
      if (!box) throw new Error('nothing matches ' + sel);
      await cmd('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: box.x, y: box.y }] });
      await cmd('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
      return box;
    };
    const tapText = async (sel, text) => {
      const idx = await evalJs('Array.prototype.findIndex.call(document.querySelectorAll(' + JSON.stringify(sel) + '),function(e){return e.textContent.trim()===' + JSON.stringify(text) + ' || e.textContent.indexOf(' + JSON.stringify(text) + ')>=0})');
      if (idx < 0) throw new Error('no ' + sel + ' with text ' + text);
      return tapNth(sel, idx);
    };
    const tapNth = async (sel, idx) => {
      const box = await evalJs('(function(){var e=document.querySelectorAll(' + JSON.stringify(sel) + ')[' + idx + '];e.scrollIntoView({block:"center"});var r=e.getBoundingClientRect();return {x:r.left+r.width/2,y:r.top+r.height/2}})()');
      await cmd('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: box.x, y: box.y }] });
      await cmd('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    };
    const typeText = async (t) => { for (const ch of t) { await cmd('Input.dispatchKeyEvent', { type: 'keyDown', text: ch, key: ch }); await cmd('Input.dispatchKeyEvent', { type: 'keyUp', key: ch }); } };
    const clearInput = async () => { await evalJs('(function(){var i=document.querySelector(".pin");i.value="";i.dispatchEvent(new Event("input",{bubbles:true}))})()'); };
    const step = async (name, fn) => {
      await sleep(250);   // let the page finish redrawing after the last step
      try { await fn(); console.log('ok   ' + name); }
      catch (e) { failures.push(name); console.log('FAIL ' + name + '\n       ' + e.message); if (process.env.DEBUG) { const shot = await cmd('Page.captureScreenshot', { format: 'png' }); fs.writeFileSync(process.env.DEBUG + '/fail-' + failures.length + '.png', Buffer.from(shot.result.data, 'base64')); } if (process.env.DEBUG) console.log('       notice=' + (await evalJs('document.getElementById("noticetext").textContent+" hidden="+document.getElementById("notice").hidden').catch(()=>'?')) + ' console=' + consoleMsgs.slice(-3).join(' // ') + ' log=' + JSON.stringify((await state()).log.slice(-6))); }
    };
    const rowFor = (day) => '.pday[data-date$="-' + String(day).padStart(2, '0') + '"]';
    const rowText = (day) => evalJs('document.querySelector(' + JSON.stringify(rowFor(day)) + ').innerText.replace(/\\n/g," | ")');

    // ---------- scenario ----------
    await post('/dev/reset', { empty: true });
    const today = (await state()).today, ty = +today.slice(0, 4), tm = +today.slice(5, 7), td = +today.slice(8, 10);
    const dateOf = (d) => ty + '-' + String(tm).padStart(2, '0') + '-' + String(d).padStart(2, '0');
    const dim = new Date(ty, tm, 0).getDate();
    const d1 = Math.min(td + 1, dim - 3), d2 = d1 + 1;   // two days after today that exist in this month
    await fetch(base + '/api/plans', { method: 'POST', body: JSON.stringify({ date: dateOf(d2), text: 'Trash day', repeat: 'week' }) });

    await cmd('Page.navigate', { url: base + '/' });
    await step('page loads, shows a row per day, marks today', async () => {
      await waitFor('document.querySelectorAll(".pday").length>=28', 'rows');
      assert.strictEqual(await evalJs('document.querySelectorAll(".pday").length'), dim);
      assert.strictEqual(await evalJs('document.querySelectorAll(".pday.today").length'), 1);
      assert.strictEqual(await evalJs('document.querySelector(".pday.today").getAttribute("data-date")'), today);
      assert.ok((await evalJs('document.getElementById("title").textContent')).length > 6);
    });
    await step('POST /api/time was sent once, from the phone clock and zone', async () => {
      await sleep(200);
      assert.strictEqual((await state()).timeCalls, 1);
      assert.strictEqual((await evalJs('document.getElementById("notice").hidden')), true);
    });
    await step('no request goes outside the fake server', async () => { assert.deepStrictEqual(outside, []); });
    await step('tap targets are at least 44 px and inputs at least 16 px', async () => {
      const small = await evalJs('(function(){var out=[];document.querySelectorAll("button").forEach(function(b){if(b.hidden||b.offsetParent===null)return;var r=b.getBoundingClientRect();if(r.width<44||r.height<44)out.push(b.className+" "+Math.round(r.width)+"x"+Math.round(r.height))});return out})()');
      assert.deepStrictEqual(small, []);
    });

    await step('add: plus opens a box, typing + offer chip + Save adds the plan', async () => {
      await tapSel(rowFor(d1) + ' .plus');
      await waitFor('document.querySelector(".pin")', 'the box');
      assert.strictEqual(await evalJs('document.activeElement===document.querySelector(".pin")'), true, 'box has focus');
      assert.ok(+(await evalJs('parseFloat(getComputedStyle(document.querySelector(".pin")).fontSize)')) >= 16, 'input at least 16px');
      await typeText('Bake cookies at 3pm');
      await sleep(120);
      assert.strictEqual(await evalJs('document.querySelectorAll(".chip-offer").length'), 0, 'no chip before 300 ms');
      await waitFor('document.querySelectorAll(".chip-offer").length===1', 'the chip', 2000);
      assert.strictEqual(await evalJs('document.querySelector(".chip-offer").textContent'), 'Set the time to 3:00 PM');
      assert.ok((await evalJs('document.querySelector(".offer .note").textContent')).indexOf('at 3pm') > 0);
      await tapSel('.chip-offer');
      await waitFor('document.querySelector(".pin").value==="Bake cookies"', 'text after the offer');
      assert.strictEqual(await evalJs('document.querySelectorAll(".chip-set").length'), 1);
      assert.strictEqual(await evalJs('document.querySelector(".chip-set").textContent'), '3:00 PM');
      await tapSel('.psave');
      await waitFor('document.querySelector(' + JSON.stringify(rowFor(d1) + ' .plan') + ')', 'plan in row');
      assert.strictEqual(await evalJs('document.querySelector(".pin")'), null, 'box closed');
      assert.ok((await rowText(d1)).includes('3pm Bake cookies'), await rowText(d1));
      const p = (await state()).plans.find((x) => x.text === 'Bake cookies');
      assert.ok(p && p.time === 900 && p.startDate === dateOf(d1), 'saved with the time');
    });
    await step('add: Save with no words does nothing', async () => {
      await tapSel(rowFor(d1) + ' .plus');
      await waitFor('document.querySelector(".pin")', 'the box');
      const n = (await state()).plans.length;
      await tapSel('.psave'); await sleep(250);
      assert.strictEqual((await state()).plans.length, n);
      await tapText('.link', 'Cancel');
      await waitFor('!document.querySelector(".pin")', 'closed');
    });
    await step('More options: Time, Days, Repeats, with the same words and rules', async () => {
      await tapSel(rowFor(d1) + ' .plus');
      await waitFor('document.querySelector(".pin")', 'the box');
      await typeText('Hair');
      await tapText('.link', 'More options');
      await waitFor('document.querySelector(".opts")', 'options');
      assert.deepStrictEqual(await evalJs('Array.prototype.map.call(document.querySelectorAll(".olabel"),function(e){return e.textContent})'), ['Time', 'Days', 'Repeats']);
      assert.deepStrictEqual(await evalJs('Array.prototype.map.call(document.querySelectorAll(".opt"),function(e){return e.textContent})'),
        ['No time', 'Pick a time', 'One day', 'More than one day', 'Never', 'Every week', 'Every 2 weeks', 'Every month', 'Every year']);
      await tapText('.opt', 'Pick a time');
      await waitFor('document.querySelector(".pgrid.hrs")', 'picker');
            await tapText('.pk', '2'); await tapText('.pk', ':30'); await tapText('.pk', 'PM');
      assert.ok((await evalJs('document.body.innerText')).includes('2:30 PM'));
      await tapText('.opt', 'Every week');
      assert.ok((await evalJs('document.querySelector(".ocap").textContent')).startsWith('Every '));
      await tapText('.opt', 'More than one day');
      assert.strictEqual(await evalJs('document.querySelector(".orow").className'), 'orow off', 'Time row greyed');
      assert.strictEqual(await evalJs('Array.prototype.filter.call(document.querySelectorAll(".opt"),function(e){return e.disabled}).map(function(e){return e.textContent}).join(",")'),
        'No time,2:30 PM,Every week,Every 2 weeks,Every month'.replace('2:30 PM', 'Pick a time') , 'time and week/2week/month disabled');
    });
    await step('More options: a repeat is reset to Never when days are added, Through starts a day later', async () => {
      assert.ok((await evalJs('document.querySelector(".through b").textContent')).length > 5);
      assert.strictEqual(await evalJs('document.querySelectorAll(".through .pbtn")[0].disabled'), true, 'cannot go before the next day');
      await tapSel('.through .pbtn:last-of-type'); await waitFor('!document.querySelectorAll(".through .pbtn")[0].disabled', 'back arrow enabled');
      assert.strictEqual(await evalJs('document.querySelectorAll(".through .pbtn")[0].disabled'), false);
      await tapText('.opt', 'One day');
      assert.strictEqual(await evalJs('document.querySelector(".through")'), null);
      await tapText('.link', 'Cancel');
    });
    await step('edit: tap a plan, change the words, Save', async () => {
      await tapSel(rowFor(d1) + ' .plan');
      await waitFor('document.querySelector(".pin")', 'the box');
      assert.strictEqual(await evalJs('document.querySelector(".pin").value'), 'Bake cookies');
      assert.ok((await evalJs('document.querySelector(".links").textContent')).includes('Erase'));
      await clearInput(); await evalJs('document.querySelector(".pin").focus()');
      await typeText('Bake pies');
      await tapSel('.psave');
      await waitFor('document.querySelector(' + JSON.stringify(rowFor(d1)) + ').innerText.indexOf("Bake pies")>0', 'edited');
      const p = (await state()).plans.find((x) => x.text === 'Bake pies');
      assert.ok(p && p.time === 900, 'time kept');
    });
    await step('erase: asks once, "Keep it" keeps it, "Erase" erases', async () => {
      await tapSel(rowFor(d1) + ' .plan');
      await waitFor('document.querySelector(".pin")', 'the box');
      await tapText('.link', 'Erase');
      await waitFor('document.querySelector(".confirm")', 'the question');
      assert.strictEqual(await evalJs('document.querySelector(".confirm p").textContent'), 'Erase this plan?');
      await tapText('.opt', 'Keep it');
      await waitFor('!document.querySelector(".confirm")', 'question gone');
      assert.ok((await state()).plans.some((x) => x.text === 'Bake pies'));
      await tapText('.link', 'Erase');
      await waitFor('document.querySelector(".confirm")', 'the question');
      await tapText('.opt', 'Erase');
      await waitFor('document.querySelector(' + JSON.stringify(rowFor(d1)) + ').innerText.indexOf("Bake pies")<0', 'erased');
      assert.ok(!(await state()).plans.some((x) => x.text === 'Bake pies'));
    });
    await step('erase a repeating plan: "Just this day" leaves the others, "Every time" takes all', async () => {
      const nextWeek = d2 + 7 <= dim ? d2 + 7 : null;
      await tapSel(rowFor(d2) + ' .plan');
      await waitFor('document.querySelector(".pin")', 'the box');
      assert.ok((await evalJs('document.querySelector(".pextra .hint").textContent')).includes('every time'));
      await tapText('.link', 'Erase');
      await waitFor('document.querySelector(".confirm")', 'the question');
      assert.strictEqual(await evalJs('document.querySelector(".confirm p").textContent'), 'Erase just this day, or every time?');
      assert.deepStrictEqual(await evalJs('Array.prototype.map.call(document.querySelectorAll(".confirm .opt"),function(e){return e.textContent})'), ['Keep it', 'Just this day', 'Every time']);
      await tapText('.opt', 'Just this day');
      await sleep(500);
      assert.strictEqual((await state()).skips.length, 1, 'one day skipped');
      assert.ok(!(await rowText(d2)).includes('Trash day'), 'this day is gone');
      if (nextWeek) assert.ok((await rowText(nextWeek)).includes('Trash day'), 'next week remains');
      if (d2 - 7 >= 1) assert.ok(!(await rowText(d2 - 7)).includes('Trash day'));
      if (nextWeek) {
        await tapSel(rowFor(nextWeek) + ' .plan');
        await waitFor('document.querySelector(".pin")', 'the box');
        await tapText('.link', 'Erase'); await waitFor('document.querySelector(".confirm")', 'the question');
        await tapText('.opt', 'Every time');
        await sleep(500);
        assert.ok(!(await rowText(nextWeek)).includes('Trash day'), 'all gone');
        assert.strictEqual((await state()).plans.length, 0);
      }
    });
    await step('a failed call says so in plain words and keeps what was typed', async () => {
      await tapSel(rowFor(d1) + ' .plus');
      await waitFor('document.querySelector(".pin")', 'the box');
      await typeText('Pick up pie');
      await post('/dev/down', { down: true });
      await tapSel('.psave');
      await waitFor('!document.getElementById("notice").hidden', 'the notice');
      assert.strictEqual(await evalJs('document.getElementById("noticetext").textContent'), 'Not saved yet: the calendar is not answering. Its Wi-Fi may have turned off. On the calendar, tap Use my phone, then tap Try again here. Your words are kept.');
      assert.strictEqual(await evalJs('document.querySelector(".pin").value'), 'Pick up pie', 'words kept');
      assert.strictEqual(await evalJs('document.querySelector(".psave").disabled'), false, 'Save works again');
      await post('/dev/down', { down: false });
      await tapSel('.psave');
      await waitFor('document.getElementById("notice").hidden && !document.querySelector(".pin")', 'saved after the frame came back');
      assert.ok((await rowText(d1)).includes('Pick up pie'));
    });
    await step('the open page checks in about once a minute, and not while hidden', async () => {
      const pings = async () => (await state()).log.filter((l) => l === 'GET /api/ping').length;
      // Every minute by default; shortened here so the check takes a second, not minutes.
      await evalJs('window.PAMCAL_PING_MS=150; document.dispatchEvent(new Event("visibilitychange")); true');
      const a = await pings(); await sleep(800); const b = await pings();
      assert.ok(b - a >= 3, 'checks in while on screen: ' + (b - a));
      await evalJs('Object.defineProperty(document,"visibilityState",{configurable:true,get:function(){return "hidden"}}); document.dispatchEvent(new Event("visibilitychange")); true');
      const c = await pings(); await sleep(700); const d = await pings();
      assert.strictEqual(d - c, 0, 'quiet while hidden');
      await evalJs('delete document.visibilityState; document.dispatchEvent(new Event("visibilitychange")); true');
      await sleep(100);
      assert.ok((await pings()) > d, 'checks in at once when shown again');
      await evalJs('window.PAMCAL_PING_MS=0; document.dispatchEvent(new Event("visibilitychange")); true');
      assert.strictEqual(await evalJs('document.getElementById("notice").hidden'), true, 'no notice for a check-in');
    });
    await step('a refusal from the frame shows its words in the page', async () => {
      // A refusal the page cannot see coming: the plan is erased (from another phone, say) while
      // this one edits it. (Over-long words no longer reach the server: the page itself keeps 120.)
      await tapSel(rowFor(d1) + ' .plan');
      await waitFor('document.querySelector(".pin")', 'the box');
      const p = (await state()).plans.find((x) => x.text === 'Pick up pie');
      assert.ok(p, 'the plan to edit');
      await fetch(base + '/api/plans/' + p.id, { method: 'DELETE' });
      await clearInput(); await evalJs('document.querySelector(".pin").focus()');
      await typeText('Pick up two pies');
      await tapSel('.psave');
      await waitFor('!document.getElementById("notice").hidden', 'the notice');
      assert.strictEqual(await evalJs('document.getElementById("noticetext").textContent'), 'That plan is not on the calendar any more.');
      assert.strictEqual(await evalJs('document.querySelector(".pin").value'), 'Pick up two pies', 'the words stay in the box');
      await tapText('.link', 'Cancel');
    });
    await step('time call fails first, then is tried once more after the first good call', async () => {
      await post('/dev/reset', { empty: true });
      await post('/dev/down', { down: true });
      // while down the month call also fails; bring the frame back, press Try again, and the time call must follow
      await cmd('Page.navigate', { url: base + '/' });
      await waitFor('!document.getElementById("notice").hidden', 'the notice');
      assert.strictEqual(await evalJs('document.getElementById("noticetext").textContent'), 'The calendar is not answering. Its Wi-Fi may have turned off. On the calendar, tap Use my phone, then tap Try again here.');
      assert.strictEqual((await state()).timeCalls, 0);
      await post('/dev/down', { down: false });
      await tapSel('#again');
      await waitFor('document.querySelectorAll(".pday").length>=28', 'rows');
      await sleep(300);
      assert.strictEqual((await state()).timeCalls, 1, 'the time call was retried');
    });
    await step('no console errors', async () => { assert.deepStrictEqual(consoleMsgs.filter((m) => /error|EXCEPTION/i.test(m) && !/Failed to load resource/i.test(m)), []); });

    if (SHOT) {
      // the picture the mock draws: December 2026, today Tuesday the 15th, Wednesday the 16th open with words typed
      await post('/dev/reset', { empty: true });
      await post('/dev/clock', {}).catch(() => 0);
      const days = (await state());
      if (days.today !== '2026-12-15') console.log('note: today is ' + days.today + ', not 2026-12-15; the picture will differ');
      const add = (date, text, extra) => fetch(base + '/api/plans', { method: 'POST', body: JSON.stringify(Object.assign({ date, text }, extra || {})) });
      await add('2026-12-03', 'Trash day', { repeat: 'week' });
      await add('2026-12-15', 'Water the ferns'); await add('2026-12-15', 'Lunch with Ann', { time: 750 });
      for (const t of ['Groceries', 'Library books due', 'Call Dottie', 'Wrap presents']) await add('2026-12-18', t);
      await add('2026-12-20', 'Church potluck');
      await cmd('Page.navigate', { url: base + '/' });
      await waitFor('document.querySelectorAll(".pday").length===31', 'rows');
      await tapSel('.pday[data-date="2026-12-16"] .plus');
      await waitFor('document.querySelector(".pin")', 'the box');
      await typeText('Pick up pie from Dottie 3:00');
      await waitFor('document.querySelectorAll(".chip-offer").length>=0', 'x');
      await sleep(800);
      await evalJs('document.querySelector(".pin").blur();var h=document.getElementById("top").offsetHeight;window.scrollTo(0,document.querySelector(\'.pday[data-date="2026-12-13"]\').offsetTop-h)');
      await sleep(300);
      const r = await cmd('Page.captureScreenshot', { format: 'png' });
      fs.mkdirSync(path.dirname(SHOT), { recursive: true });
      fs.writeFileSync(SHOT, Buffer.from(r.result.data, 'base64'));
      console.log('saved ' + SHOT);
    }
  } finally {
    if (cdp) cdp.close();
    chrome.kill();
    server.close();
    setTimeout(() => { try { fs.rmSync(profile, { recursive: true, force: true }); } catch (e) { /* chrome still has it */ } process.exit(failures.length ? 1 : 0); }, 800);
  }
  if (failures.length) console.log('\nFAILED: ' + failures.join('; ')); else console.log('\nall browser checks passed');
}
main().catch((e) => { console.error(e); process.exit(2); });
