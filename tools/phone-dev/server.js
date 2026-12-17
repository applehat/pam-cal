#!/usr/bin/env node
/* A fake PamCal frame, for trying the phone page on a desktop. No npm packages. Node 18.
   Serves app/src/main/assets/phone/ and fakes every call in tools/phone-dev/API.md, with everything in memory.
   Run:  node tools/phone-dev/server.js [port]      (default 8080)
   It is not the real server. The real one is Kotlin, in the app. This file is the reference for what the calls do. */
'use strict';
const http = require('http');
const fs = require('fs');
const path = require('path');

const PAGE_DIR = path.resolve(__dirname, '..', '..', 'app', 'src', 'main', 'assets', 'phone');
const MIME = { '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'application/javascript; charset=utf-8', '.png': 'image/png', '.ttf': 'font/ttf', '.txt': 'text/plain; charset=utf-8' };
const REPEATS = ['none', 'week', '2week', 'month', 'year'];
const DAY_MS = 86400000;

// ---------- dates (plain YYYY-MM-DD strings, worked out in UTC so nothing depends on this computer's zone) ----------
const pad = (n) => (n < 10 ? '0' : '') + n;
const isDate = (s) => typeof s === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(s) && fmt(parse(s)) === s;
const parse = (s) => new Date(Date.UTC(+s.slice(0, 4), +s.slice(5, 7) - 1, +s.slice(8, 10)));
const fmt = (d) => d.getUTCFullYear() + '-' + pad(d.getUTCMonth() + 1) + '-' + pad(d.getUTCDate());
const addDays = (s, n) => fmt(new Date(parse(s).getTime() + n * DAY_MS));
const diffDays = (a, b) => Math.round((parse(b) - parse(a)) / DAY_MS);
const lastDay = (y, m) => new Date(Date.UTC(y, m, 0)).getUTCDate();
const DOW = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

function ymd(s) { return { y: +s.slice(0, 4), m: +s.slice(5, 7), d: +s.slice(8, 10) }; }
// the day a monthly or yearly plan lands on in a month, clamped to the month's last day
function clampDay(y, m, d) { return Math.min(d, lastDay(y, m)); }

// ---------- which plans fall on a day ----------
function occursOn(p, date, skips) {
  if (skips.has(p.id + '|' + date)) return false;
  if (date < p.startDate) return false;
  const len = p.endDate ? diffDays(p.startDate, p.endDate) : 0;
  const s = ymd(p.startDate), t = ymd(date);
  switch (p.repeat) {
    case 'none': return date <= (p.endDate || p.startDate);
    case 'week': return diffDays(p.startDate, date) % 7 === 0;
    case '2week': return diffDays(p.startDate, date) % 14 === 0;
    case 'month': return t.d === clampDay(t.y, t.m, s.d);
    case 'year': {
      for (let y = t.y; y >= t.y - 1 && y >= s.y; y--) {
        const start = y + '-' + pad(s.m) + '-' + pad(clampDay(y, s.m, s.d));
        if (date >= start && date <= addDays(start, len)) return true;
      }
      return false;
    }
  }
  return false;
}

// ---------- holidays: a few, enough to see them on the page ----------
function holidayFor(date) {
  const { y, m, d } = ymd(date);
  const md = pad(m) + '-' + pad(d);
  const fixed = { '01-01': "New Year's Day", '02-14': "Valentine's Day", '07-04': 'Independence Day', '10-31': 'Halloween', '11-11': 'Veterans Day', '12-24': 'Christmas Eve', '12-25': 'Christmas Day', '12-31': "New Year's Eve" };
  if (fixed[md]) return fixed[md];
  const nth = (n, dow) => { const first = parse(y + '-' + pad(m) + '-01').getUTCDay(); return 1 + ((dow - first + 7) % 7) + 7 * (n - 1); };
  if (m === 11 && d === nth(4, 4)) return 'Thanksgiving';
  if (m === 5 && d === nth(2, 0)) return "Mother's Day";
  if (m === 6 && d === nth(3, 0)) return "Father's Day";
  return null;
}

// ---------- the store ----------
function createStore() {
  let nextId = 1;
  const plans = [];
  const skips = new Set();
  const clock = { offsetMs: 0, zone: null };
  const st = { plans, skips, clock };

  st.nowMs = () => Date.now() + clock.offsetMs;
  st.today = () => {
    try {
      const parts = new Intl.DateTimeFormat('en-CA', { timeZone: clock.zone || undefined, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date(st.nowMs()));
      const g = (t) => parts.find((x) => x.type === t).value;
      return g('year') + '-' + g('month') + '-' + g('day');
    } catch (e) { return fmt(new Date(st.nowMs())); }
  };
  st.add = (o) => { const p = Object.assign({ id: nextId++, position: plans.length }, o); plans.push(p); return p; };
  st.find = (id) => plans.find((p) => p.id === id);
  st.timeCalls = 0;
  st.reset = (empty) => {
    plans.length = 0; skips.clear(); nextId = 1; clock.offsetMs = 0; clock.zone = null; st.timeCalls = 0;
    if (empty) return;
    const t = st.today(), y = +t.slice(0, 4), m = t.slice(5, 7);
    const day = (n) => y + '-' + m + '-' + pad(Math.min(n, lastDay(y, +m)));
    st.add({ startDate: day(3), endDate: null, time: null, text: 'Trash day', repeat: 'week' });
    st.add({ startDate: day(4), endDate: null, time: 570, text: 'Dr. Lewis', repeat: 'none' });
    st.add({ startDate: addDays(t, 0), endDate: null, time: null, text: 'Water the ferns', repeat: 'none' });
    st.add({ startDate: addDays(t, 0), endDate: null, time: 750, text: 'Lunch with Ann', repeat: 'none' });
    st.add({ startDate: addDays(t, 3), endDate: null, time: null, text: 'Groceries', repeat: 'none' });
    st.add({ startDate: addDays(t, 3), endDate: null, time: null, text: 'Library books due', repeat: 'none' });
    st.add({ startDate: addDays(t, 3), endDate: null, time: null, text: 'Call Dottie', repeat: 'none' });
    st.add({ startDate: addDays(t, 5), endDate: null, time: null, text: 'Church potluck', repeat: 'none' });
    st.add({ startDate: addDays(t, 7), endDate: addDays(t, 10), time: null, text: 'Kids visiting', repeat: 'none' });
    st.add({ startDate: y + '-' + m + '-27', endDate: null, time: null, text: "Ruthie's birthday", repeat: 'year' });
  };
  st.month = (y, m) => {
    const n = lastDay(y, m), days = [];
    for (let d = 1; d <= n; d++) {
      const date = y + '-' + pad(m) + '-' + pad(d);
      const on = plans.filter((p) => occursOn(p, date, skips));
      const rank = (p) => (p.endDate ? 0 : p.time == null ? 1 : 2);
      on.sort((a, b) => rank(a) - rank(b) || (rank(a) === 2 ? a.time - b.time : a.position - b.position));
      days.push({ date, holiday: holidayFor(date), items: on.map(item) });
    }
    return { y, m, today: st.today(), days };
  };
  st.reset();
  return st;
}
const item = (p) => ({ id: p.id, text: p.text, time: p.time, startDate: p.startDate, endDate: p.endDate, repeat: p.repeat });

// ---------- offers: a few fixed patterns, a small stand-in for PlanParser ----------
function tidy(t) {
  return t.replace(/\s+/g, ' ').replace(/\s+([,.])/g, '$1').replace(/[\s,]+$/, '').replace(/\s+(at|on|for|until|through|till)$/i, '').trim();
}
function cut(text, a, b) { return tidy(text.slice(0, a) + ' ' + text.slice(b)); }
function guessHour(h) { return h >= 7 && h <= 11 ? h : h === 12 ? 12 : h <= 6 ? h + 12 : h; }
function findOffers(date, text) {
  const out = [];
  const low = text;
  let m;
  const note = (s) => 'Takes “' + s + '” out of the words.';
  // times
  let t = null;
  if ((m = /\b(?:at\s+)?noon\b/i.exec(low))) t = { m, min: 720 };
  else if ((m = /\bmidnight\b/i.exec(low))) t = { m, min: 0 };
  else if ((m = /\b(?:at\s+)?(\d{1,2})(?::(\d\d))?\s*([ap])(?:\.?m\.?)?(?![a-z])/i.exec(low)) && +m[1] >= 1 && +m[1] <= 12) {
    const h = +m[1] % 12 + (m[3].toLowerCase() === 'p' ? 12 : 0);
    t = { m, min: h * 60 + (m[2] ? +m[2] : 0) };
  } else if ((m = /\bat\s+(\d{1,2})(?::(\d\d))?(?:\s*o'?clock)?(?:\s+(?:in the (morning|afternoon|evening)|tonight|today))?(?=\s*(?:[,.]|$))/i.exec(low)) && +m[1] >= 1 && +m[1] <= 12) {
    let h = +m[1];
    const w = (m[0].match(/morning|afternoon|evening|tonight/i) || [''])[0].toLowerCase();
    h = w === 'morning' ? h % 12 : w ? h % 12 + 12 : guessHour(h) % 24;
    t = { m, min: h * 60 + (m[2] ? +m[2] : 0) };
  } else if ((m = /\b(\d{1,2}):(\d\d)(?!\d)/.exec(low)) && +m[1] >= 1 && +m[1] <= 12 && +m[2] < 60) {
    t = { m, min: guessHour(+m[1]) % 24 * 60 + +m[2] };
  }
  if (t) {
    const words = t.m[0], h = Math.floor(t.min / 60), mi = t.min % 60;
    const lbl = (h % 12 || 12) + ':' + pad(mi) + (h < 12 ? ' AM' : ' PM');
    out.push({ kind: 'time', label: 'Set the time to ' + lbl, chip: lbl, note: note(words), set: { time: t.min }, textAfter: cut(text, t.m.index, t.m.index + words.length) });
  }
  // repeats
  const dow = DOW[parse(date).getUTCDay()];
  const reps = [
    [/\bevery other week\b|\bevery 2 weeks\b/i, '2week'], [/\bevery week\b|\bweekly\b/i, 'week'], [new RegExp('\\bevery ' + dow + '\\b', 'i'), 'week'],
    [/\bevery month\b|\bmonthly\b/i, 'month'], [/\bevery year\b|\byearly\b|\bannual(?:ly)?\b/i, 'year']
  ];
  let r = null;
  for (const [re, rep] of reps) { const x = re.exec(low); if (x) { r = { x, rep, keep: false }; break; } }
  if (!r && (m = /\b(birthday|anniversary)\b/i.exec(low))) r = { x: m, rep: 'year', keep: true };
  if (r) {
    const label = { week: 'Repeat every week', '2week': 'Repeat every 2 weeks', month: 'Repeat every month', year: 'Repeat every year' }[r.rep];
    out.push({ kind: 'repeat', label, chip: label.replace('Repeat ', '').replace(/^e/, 'E'), note: r.keep ? 'The words stay.' : note(r.x[0]), set: { repeat: r.rep }, textAfter: r.keep ? text : cut(text, r.x.index, r.x.index + r.x[0].length) });
  }
  // runs of days
  let e = null;
  if ((m = /\bfor (\d{1,2}) days\b/i.exec(low)) && +m[1] >= 2 && +m[1] <= 32) e = { m, end: addDays(date, +m[1] - 1) };
  else if ((m = /\b(?:until|through|till)\s+(sunday|monday|tuesday|wednesday|thursday|friday|saturday)\b/i.exec(low))) {
    const want = DOW.findIndex((x) => x.toLowerCase() === m[1].toLowerCase()), cur = parse(date).getUTCDay();
    e = { m, end: addDays(date, ((want - cur + 6) % 7) + 1) };
  } else if ((m = /\b(?:until|through|till)\s+the\s+(\d{1,2})(?:st|nd|rd|th)\b/i.exec(low))) {
    const { y, m: mo } = ymd(date), end = y + '-' + pad(mo) + '-' + pad(Math.min(+m[1], 28));
    if (+m[1] <= lastDay(y, mo) && fmt(parse(y + '-' + pad(mo) + '-' + pad(+m[1]))) > date) e = { m, end: y + '-' + pad(mo) + '-' + pad(+m[1]) };
  }
  if (e && diffDays(date, e.end) >= 1 && diffDays(date, e.end) <= 31) {
    const d = parse(e.end), lbl = 'Through ' + DOW[d.getUTCDay()] + ', ' + MONTHS[d.getUTCMonth()] + ' ' + d.getUTCDate();
    out.push({ kind: 'days', label: lbl, chip: lbl, note: note(e.m[0]), set: { endDate: e.end }, textAfter: cut(text, e.m.index, e.m.index + e.m[0].length) });
  }
  return out;
}

// ---------- the server ----------
function err(res, status, code, message) { send(res, status, { error: code, message }); }
function send(res, status, body) {
  const s = JSON.stringify(body);
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', 'Content-Length': Buffer.byteLength(s) });
  res.end(s);
}
function readJson(req, cb) {
  const chunks = []; let size = 0, dead = false;
  req.on('data', (c) => { size += c.length; if (size > 8192) { dead = true; cb({ code: 'too_large', status: 413, message: 'That is too much to send.' }); req.destroy(); } else chunks.push(c); });
  req.on('end', () => {
    if (dead) return;
    try { const v = JSON.parse(Buffer.concat(chunks).toString('utf8') || 'null'); if (v === null || typeof v !== 'object' || Array.isArray(v)) throw 0; cb(null, v); }
    catch (e) { cb({ code: 'bad_request', status: 400, message: 'PamCal could not read what was sent.' }); }
  });
}

// Checks the fields of a plan. start is the plan's own first day. Returns {error} or {value}.
function checkPlan(b, start, partial) {
  let text = typeof b.text === 'string' ? b.text.trim() : null;
  if (text === null || text === '') return { error: 'Write something first.' };
  if (/[\r\n]/.test(text)) return { error: 'A plan is one line.' };
  if ([...text].length > 120) return { error: 'A plan can be 120 letters at most.' };
  const time = b.time === undefined ? null : b.time;
  if (time !== null && !(Number.isInteger(time) && time >= 0 && time <= 1439)) return { error: 'That time is not right.' };
  const endDate = b.endDate === undefined ? null : b.endDate;
  const repeat = b.repeat === undefined ? 'none' : b.repeat;
  if (!REPEATS.includes(repeat)) return { error: 'That repeat is not one PamCal knows.' };
  if (endDate !== null) {
    if (!isDate(endDate)) return { error: 'That end day is not right.' };
    const n = diffDays(start, endDate);
    if (n < 1 || n > 31) return { error: 'A plan can run up to 31 days after its first day.' };
    if (time !== null) return { error: 'A plan of more than one day has no time.' };
    if (repeat !== 'none' && repeat !== 'year') return { error: 'A plan of more than one day can only repeat every year.' };
  }
  return { value: { text, time, endDate, repeat } };
}

function createServer(opts) {
  opts = opts || {};
  const pageDir = opts.pageDir || PAGE_DIR;
  const store = createStore();
  let down = false;     // fake only: POST /dev/down {"down":true} makes every /api call hang up, to try the failed-call message
  const log = [];       // fake only: the last calls, shown by GET /dev/state
  let delayMs = 0;      // fake only: POST /dev/delay {"ms":500}

  function api(req, res, url) {
    const p = url.pathname, q = url.searchParams, method = req.method;
    let m;
    if (p === '/api/month') {
      if (method !== 'GET') return err(res, 405, 'method_not_allowed', 'Use GET.');
      const ys = q.get('y'), ms = q.get('m');
      if (!/^\d{4}$/.test(ys || '') || !/^\d{1,2}$/.test(ms || '') || +ms < 1 || +ms > 12 || +ys < 2000 || +ys > 2099) return err(res, 400, 'bad_request', 'Give y as a year from 2000 to 2099 and m as 1 to 12.');
      return send(res, 200, store.month(+ys, +ms));
    }
    if (p === '/api/offers') {
      if (method !== 'GET') return err(res, 405, 'method_not_allowed', 'Use GET.');
      const date = q.get('date'), text = q.get('text');
      if (!isDate(date)) return err(res, 400, 'bad_request', 'date must be YYYY-MM-DD.');
      if (text === null || text.length > 400) return err(res, 400, 'bad_request', 'text is missing or too long.');
      return send(res, 200, { offers: findOffers(date, text) });
    }
    if (p === '/api/ping') {
      if (method !== 'GET') return err(res, 405, 'method_not_allowed', 'Use GET.');
      return send(res, 200, { ok: true });
    }
    if (p === '/api/time') {
      if (method !== 'POST') return err(res, 405, 'method_not_allowed', 'Use POST.');
      return readJson(req, (e, b) => {
        if (e) return err(res, e.status, e.code, e.message);
        if (typeof b.epochMs !== 'number' || !Number.isFinite(b.epochMs) || b.epochMs < 1.5e12 || b.epochMs > 4.1e12) return err(res, 400, 'bad_request', 'epochMs must be milliseconds since 1970.');
        if (b.zone !== undefined && b.zone !== null) {
          try { new Intl.DateTimeFormat('en-US', { timeZone: b.zone }); } catch (x) { return err(res, 400, 'bad_request', 'zone is not a time zone PamCal knows.'); }
        }
        store.timeCalls++;
        const before = store.nowMs();
        const changed = Math.abs(b.epochMs - before) > 120000;
        if (changed) store.clock.offsetMs = b.epochMs - Date.now();
        if (typeof b.zone === 'string') store.clock.zone = b.zone;
        return send(res, 200, { ok: true, changed, today: store.today() });
      });
    }
    if (p === '/api/plans') {
      if (method !== 'POST') return err(res, 405, 'method_not_allowed', 'Use POST.');
      return readJson(req, (e, b) => {
        if (e) return err(res, e.status, e.code, e.message);
        if (!isDate(b.date) || b.date < '2000-01-01' || b.date > '2099-12-31') return err(res, 400, 'bad_request', 'date must be YYYY-MM-DD, from 2000 to 2099.');
        const c = checkPlan(b, b.date);
        if (c.error) return err(res, 400, 'bad_request', c.error);
        const plan = store.add(Object.assign({ startDate: b.date }, c.value));
        return send(res, 201, item(plan));
      });
    }
    if ((m = /^\/api\/plans\/(\d+)$/.exec(p))) {
      const plan = store.find(+m[1]);
      if (method !== 'PUT' && method !== 'DELETE') return err(res, 405, 'method_not_allowed', 'Use PUT or DELETE.');
      if (!plan) return err(res, 404, 'not_found', 'That plan is not on the calendar any more.');
      if (method === 'PUT') {
        return readJson(req, (e, b) => {
          if (e) return err(res, e.status, e.code, e.message);
          const c = checkPlan(b, plan.startDate);
          if (c.error) return err(res, 400, 'bad_request', c.error);
          Object.assign(plan, c.value);
          return send(res, 200, item(plan));
        });
      }
      const date = q.get('date');
      if (date !== null) {
        if (!isDate(date)) return err(res, 400, 'bad_request', 'date must be YYYY-MM-DD.');
        if (plan.repeat !== 'none' && occursOn(plan, date, store.skips)) { store.skips.add(plan.id + '|' + date); return send(res, 200, { ok: true }); }
        if (plan.repeat !== 'none') return err(res, 404, 'not_found', 'That plan does not fall on that day.');
        // a plan that does not repeat has no "just this day": the date is ignored and the whole plan goes
      }
      store.plans.splice(store.plans.indexOf(plan), 1);
      for (const k of [...store.skips]) if (k.startsWith(plan.id + '|')) store.skips.delete(k);
      return send(res, 200, { ok: true });
    }
    return err(res, 404, 'not_found', 'There is no such call.');
  }

  function serveFile(req, res, url) {
    if (req.method !== 'GET' && req.method !== 'HEAD') { res.writeHead(405, { Allow: 'GET, HEAD' }); return res.end(); }
    let rel;
    try { rel = decodeURIComponent(url.pathname); } catch (e) { res.writeHead(400); return res.end('Bad address'); }
    if (rel === '/') rel = '/index.html';
    const file = path.resolve(pageDir, '.' + rel);
    if (file !== pageDir && !file.startsWith(pageDir + path.sep)) { res.writeHead(403); return res.end('No'); }
    fs.readFile(file, (e, buf) => {
      if (e) { res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' }); return res.end('Not found'); }
      res.writeHead(200, { 'Content-Type': MIME[path.extname(file)] || 'application/octet-stream', 'Content-Length': buf.length, 'Cache-Control': 'no-cache' });
      res.end(req.method === 'HEAD' ? undefined : buf);
    });
  }

  const server = http.createServer((req, res) => {
    const url = new URL(req.url, 'http://x');
    if (url.pathname.startsWith('/api/')) { log.push(req.method + ' ' + url.pathname + url.search); if (log.length > 200) log.shift(); }
    const go = () => {
      if (url.pathname.startsWith('/dev/')) {            // fake only
        return readJson(req, (e, b) => {
          b = b || {};
          if (url.pathname === '/dev/down') { down = !!b.down; return send(res, 200, { ok: true, down }); }
          if (url.pathname === '/dev/delay') { delayMs = +b.ms || 0; return send(res, 200, { ok: true }); }
          if (url.pathname === '/dev/reset') { store.reset(!!b.empty); down = false; delayMs = 0; return send(res, 200, { ok: true }); }
          if (url.pathname === '/dev/state') return send(res, 200, { today: store.today(), timeCalls: store.timeCalls, log, plans: store.plans, skips: [...store.skips] });
          return err(res, 404, 'not_found', 'There is no such call.');
        });
      }
      if (url.pathname.startsWith('/api/')) {
        if (down) return req.socket.destroy();
        return api(req, res, url);
      }
      return serveFile(req, res, url);
    };
    delayMs ? setTimeout(go, delayMs) : go();
  });
  server.store = store;
  return server;
}

module.exports = { createServer, occursOn, findOffers };

if (require.main === module) {
  const port = +process.argv[2] || 8080;
  createServer().listen(port, () => {
    console.log('Fake PamCal frame on http://localhost:' + port + '/   (plans live in memory; restart to reset)');
  });
}
