#!/usr/bin/env node
/* Checks the phone calls against docs/architecture.md "Phone calls" and tools/phone-dev/API.md. Plain node 18, no packages.
     node tools/phone-dev/test.js                      starts the fake server on a free port and tests it
     node tools/phone-dev/test.js http://192.168.43.1:8080   tests the real server on the frame
   The tests only write in March 2031, February 2031, February 2032 and June 2030, and erase what they add. They do send the
   computer's own clock to POST /api/time, so a frame that is right stays right. Exit code is 0 when all pass. */
'use strict';
const assert = require('assert');

const results = { pass: 0, fail: 0 };
let base = null;
const created = [];

async function call(method, path, body, raw) {
  const opts = { method, headers: {} };
  if (body !== undefined) { opts.headers['Content-Type'] = 'application/json'; opts.body = raw ? body : JSON.stringify(body); }
  const res = await fetch(base + path, opts);
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch (e) { /* not json */ }
  return { status: res.status, json, text, headers: res.headers };
}
async function add(date, fields) {
  const r = await call('POST', '/api/plans', Object.assign({ date, text: 'Test plan', time: null, endDate: null, repeat: 'none' }, fields));
  if (r.status === 201 && r.json && r.json.id) created.push(r.json.id);
  return r;
}
async function day(y, m, d) {
  const r = await call('GET', '/api/month?y=' + y + '&m=' + m);
  assert.strictEqual(r.status, 200);
  const date = y + '-' + String(m).padStart(2, '0') + '-' + String(d).padStart(2, '0');
  return r.json.days.find((x) => x.date === date);
}
const texts = (dayObj) => dayObj.items.map((i) => i.text);
function isError(r, status, code) {
  assert.strictEqual(r.status, status, 'status ' + r.status + ' ' + r.text);
  assert.ok(r.json && typeof r.json.error === 'string' && typeof r.json.message === 'string', 'error body is {error, message}: ' + r.text);
  if (code) assert.strictEqual(r.json.error, code);
  assert.ok((r.headers.get('content-type') || '').startsWith('application/json'), 'error is JSON');
}

async function test(name, fn) {
  try { await fn(); results.pass++; console.log('ok   ' + name); }
  catch (e) { results.fail++; console.log('FAIL ' + name + '\n       ' + String(e.message).split('\n').join('\n       ')); }
}

async function run() {
  await test('GET / serves the page', async () => {
    const r = await call('GET', '/');
    assert.strictEqual(r.status, 200);
    assert.ok((r.headers.get('content-type') || '').startsWith('text/html'));
    assert.ok(/<title>PamCal<\/title>/.test(r.text));
    for (const f of ['app.css', 'app.js']) assert.ok(r.text.includes(f), 'page links ' + f);
  });
  await test('page files and fonts are served (percent-encoded names)', async () => {
    for (const p of ['/app.css', '/app.js', '/logo.png', '/fonts/Figtree%5Bwght%5D.ttf', '/fonts/Fraunces%5BSOFT%2CWONK%2Copsz%2Cwght%5D.ttf', '/fonts/Fraunces-Italic%5BSOFT%2CWONK%2Copsz%2Cwght%5D.ttf']) {
      const r = await fetch(base + p);
      assert.strictEqual(r.status, 200, p);
      assert.ok((await r.arrayBuffer()).byteLength > 1000, p + ' has content');
    }
  });
  await test('a path that climbs out of the page folder is refused', async () => {
    const r = await fetch(base + '/..%2f..%2fPLAN.md');
    assert.ok(r.status === 403 || r.status === 404, 'status ' + r.status);
  });

  await test('GET /api/month shape', async () => {
    const r = await call('GET', '/api/month?y=2031&m=3');
    assert.strictEqual(r.status, 200);
    assert.ok((r.headers.get('content-type') || '').startsWith('application/json'));
    const j = r.json;
    assert.strictEqual(j.y, 2031); assert.strictEqual(j.m, 3);
    assert.ok(/^\d{4}-\d{2}-\d{2}$/.test(j.today), 'today is YYYY-MM-DD');
    assert.strictEqual(j.days.length, 31);
    j.days.forEach((d, i) => {
      assert.strictEqual(d.date, '2031-03-' + String(i + 1).padStart(2, '0'));
      assert.ok(d.holiday === null || typeof d.holiday === 'string');
      assert.ok(Array.isArray(d.items));
    });
  });
  await test('GET /api/month has 28 days for February 2031 and 29 for 2032', async () => {
    assert.strictEqual((await call('GET', '/api/month?y=2031&m=2')).json.days.length, 28);
    assert.strictEqual((await call('GET', '/api/month?y=2032&m=2')).json.days.length, 29);
  });
  await test('GET /api/month with bad y or m is 400', async () => {
    for (const q of ['', '?y=2031', '?m=3', '?y=2031&m=13', '?y=2031&m=0', '?y=abc&m=3', '?y=31&m=3']) isError(await call('GET', '/api/month' + q), 400, 'bad_request');
  });

  await test('POST /api/plans adds a plan and it shows on its day', async () => {
    const r = await add('2031-03-05', { text: '  Bake cookies  ', time: 900 });
    assert.strictEqual(r.status, 201);
    const p = r.json;
    assert.ok(Number.isInteger(p.id));
    assert.deepStrictEqual({ text: p.text, time: p.time, startDate: p.startDate, endDate: p.endDate, repeat: p.repeat },
      { text: 'Bake cookies', time: 900, startDate: '2031-03-05', endDate: null, repeat: 'none' });
    const d = await day(2031, 3, 5);
    const it = d.items.find((i) => i.id === p.id);
    assert.ok(it, 'plan is on the day');
    assert.deepStrictEqual(Object.keys(it).sort(), ['endDate', 'id', 'repeat', 'startDate', 'text', 'time']);
    assert.strictEqual((await day(2031, 3, 6)).items.some((i) => i.id === p.id), false, 'and not on the next day');
  });
  await test('fields left out count as time null, endDate null, repeat none', async () => {
    const r = await call('POST', '/api/plans', { date: '2031-03-06', text: 'Bare' });
    if (r.json && r.json.id) created.push(r.json.id);
    assert.strictEqual(r.status, 201);
    assert.strictEqual(r.json.time, null); assert.strictEqual(r.json.endDate, null); assert.strictEqual(r.json.repeat, 'none');
  });
  await test('POST /api/plans refuses bad plans with 400', async () => {
    const bad = [
      ['no text', { text: '' }], ['spaces only', { text: '   ' }], ['121 letters', { text: 'x'.repeat(121) }], ['a new line', { text: 'a\nb' }],
      ['time 1440', { time: 1440 }], ['time -1', { time: -1 }], ['time 3.5', { time: 3.5 }], ['time a string', { time: '3pm' }],
      ['repeat daily', { repeat: 'daily' }], ['bad date', { date: '2031-02-30' }], ['date not a date', { date: 'tomorrow' }],
      ['endDate same day', { endDate: '2031-03-05' }], ['endDate earlier', { endDate: '2031-03-04' }], ['endDate 32 days out', { endDate: '2031-04-06' }],
      ['endDate with a time', { endDate: '2031-03-07', time: 600 }], ['endDate with week', { endDate: '2031-03-07', repeat: 'week' }],
      ['endDate with month', { endDate: '2031-03-07', repeat: 'month' }]
    ];
    for (const [name, f] of bad) {
      const before = (await call('GET', '/api/month?y=2031&m=3')).json.days.reduce((n, d) => n + d.items.length, 0);
      const r = await add('2031-03-05', f);
      try { isError(r, 400, 'bad_request'); } catch (e) { throw new Error(name + ': ' + e.message); }
      const after = (await call('GET', '/api/month?y=2031&m=3')).json.days.reduce((n, d) => n + d.items.length, 0);
      assert.strictEqual(after, before, name + ' added something');
    }
  });
  await test('120 letters is allowed, 31 days out is allowed', async () => {
    assert.strictEqual((await add('2031-03-05', { text: 'x'.repeat(120) })).status, 201);
    assert.strictEqual((await add('2031-03-05', { text: 'Long run', endDate: '2031-04-05' })).status, 201);
  });
  await test('POST /api/plans with a body that is not JSON is 400', async () => {
    isError(await call('POST', '/api/plans', '{nope', true), 400, 'bad_request');
  });

  await test('PUT /api/plans/{id} changes the plan and keeps its first day', async () => {
    const a = await add('2031-03-12', { text: 'Dentist', time: 600 });
    const r = await call('PUT', '/api/plans/' + a.json.id, { text: 'Dentist, new office', time: null, endDate: null, repeat: 'week' });
    assert.strictEqual(r.status, 200);
    assert.strictEqual(r.json.text, 'Dentist, new office'); assert.strictEqual(r.json.time, null);
    assert.strictEqual(r.json.repeat, 'week'); assert.strictEqual(r.json.startDate, '2031-03-12');
    const d19 = await day(2031, 3, 19);
    assert.ok(texts(d19).includes('Dentist, new office'), 'a weekly plan now falls a week later');
  });
  await test('PUT /api/plans/{id} checks the same rules', async () => {
    const a = await add('2031-03-13', { text: 'Edit me' });
    isError(await call('PUT', '/api/plans/' + a.json.id, { text: '', time: null, endDate: null, repeat: 'none' }), 400, 'bad_request');
    isError(await call('PUT', '/api/plans/' + a.json.id, { text: 'x', time: 5, endDate: '2031-03-14', repeat: 'none' }), 400, 'bad_request');
    isError(await call('PUT', '/api/plans/' + a.json.id, { text: 'x', time: null, endDate: '2031-03-13', repeat: 'none' }), 400, 'bad_request');
    assert.deepStrictEqual(texts(await day(2031, 3, 13)).filter((t) => t === 'Edit me'), ['Edit me'], 'unchanged after refusals');
  });
  await test('PUT and DELETE on a plan that is not there are 404', async () => {
    isError(await call('PUT', '/api/plans/999999999', { text: 'x', time: null, endDate: null, repeat: 'none' }), 404, 'not_found');
    isError(await call('DELETE', '/api/plans/999999999'), 404, 'not_found');
  });

  await test('DELETE /api/plans/{id} erases the plan', async () => {
    const a = await add('2031-03-14', { text: 'Gone soon' });
    const r = await call('DELETE', '/api/plans/' + a.json.id);
    assert.strictEqual(r.status, 200); assert.deepStrictEqual(r.json, { ok: true });
    assert.ok(!texts(await day(2031, 3, 14)).includes('Gone soon'));
    isError(await call('DELETE', '/api/plans/' + a.json.id), 404, 'not_found');
  });
  await test('DELETE ?date on a plan that does not repeat erases the whole plan', async () => {
    const a = await add('2031-03-15', { text: 'Single' });
    assert.strictEqual((await call('DELETE', '/api/plans/' + a.json.id + '?date=2031-03-15')).status, 200);
    assert.ok(!texts(await day(2031, 3, 15)).includes('Single'));
  });

  await test('a weekly plan shows on every matching weekday after its start and none before', async () => {
    const a = await add('2031-03-07', { text: 'Weekly thing', repeat: 'week' });   // a Friday
    for (const d of [7, 14, 21, 28]) assert.ok(texts(await day(2031, 3, d)).includes('Weekly thing'), 'on the ' + d + 'th');
    for (const d of [6, 8, 13]) assert.ok(!texts(await day(2031, 3, d)).includes('Weekly thing'), 'not on the ' + d + 'th');
    assert.ok(!texts(await day(2031, 2, 28)).includes('Weekly thing'), 'not before its start');
    assert.ok(texts(await day(2031, 4, 4)).includes('Weekly thing'), 'into the next month');
    a.json && 0;
  });
  await test('DELETE ?date skips one day of a repeating plan and leaves the rest', async () => {
    const a = await add('2031-03-03', { text: 'Skippy', repeat: 'week' });         // a Monday
    const r = await call('DELETE', '/api/plans/' + a.json.id + '?date=2031-03-17');
    assert.strictEqual(r.status, 200); assert.deepStrictEqual(r.json, { ok: true });
    assert.ok(!texts(await day(2031, 3, 17)).includes('Skippy'), 'the 17th is missing');
    for (const d of [3, 10, 24, 31]) assert.ok(texts(await day(2031, 3, d)).includes('Skippy'), 'the ' + d + 'th remains');
    isError(await call('DELETE', '/api/plans/' + a.json.id + '?date=2031-03-18'), 404, 'not_found');   // a Tuesday: the plan is not on it
    isError(await call('DELETE', '/api/plans/' + a.json.id + '?date=nope'), 400, 'bad_request');
    assert.strictEqual((await call('DELETE', '/api/plans/' + a.json.id)).status, 200);
    assert.ok(!texts(await day(2031, 3, 24)).includes('Skippy'), 'erasing every time takes the rest');
  });
  await test('every 2 weeks', async () => {
    await add('2031-03-04', { text: 'Biweekly', repeat: '2week' });
    for (const d of [4, 18]) assert.ok(texts(await day(2031, 3, d)).includes('Biweekly'));
    for (const d of [11, 25]) assert.ok(!texts(await day(2031, 3, d)).includes('Biweekly'));
  });
  await test('a monthly plan on the 31st falls on the last day of a shorter month', async () => {
    await add('2031-01-31', { text: 'Month end', repeat: 'month' });
    assert.ok(texts(await day(2031, 1, 31)).includes('Month end'));
    assert.ok(texts(await day(2031, 2, 28)).includes('Month end'), 'February 28');
    assert.ok(!texts(await day(2031, 2, 27)).includes('Month end'));
    assert.ok(texts(await day(2031, 3, 31)).includes('Month end'));
  });
  await test('a yearly plan on February 29 falls on February 28 in a common year', async () => {
    await add('2028-02-29', { text: 'Leap day', repeat: 'year' });
    assert.ok(texts(await day(2031, 2, 28)).includes('Leap day'), '2031');
    assert.ok(texts(await day(2032, 2, 29)).includes('Leap day'), '2032');
    assert.ok(!texts(await day(2032, 2, 28)).includes('Leap day'), 'not both days in 2032');
  });
  await test('a plan of several days shows on every day it covers, with its end date', async () => {
    const a = await add('2031-03-20', { text: 'Visitors', endDate: '2031-03-23' });
    for (const d of [20, 21, 22, 23]) {
      const it = (await day(2031, 3, d)).items.find((i) => i.id === a.json.id);
      assert.ok(it, 'on the ' + d + 'th');
      assert.strictEqual(it.endDate, '2031-03-23'); assert.strictEqual(it.startDate, '2031-03-20'); assert.strictEqual(it.time, null);
    }
    assert.ok(!(await day(2031, 3, 24)).items.some((i) => i.id === a.json.id));
    assert.ok(!(await day(2031, 3, 19)).items.some((i) => i.id === a.json.id));
  });
  await test('a yearly plan of several days shows on its days next year', async () => {
    const a = await add('2031-03-26', { text: 'Annual trip', endDate: '2031-03-28', repeat: 'year' });
    for (const d of [26, 27, 28]) assert.ok((await day(2032, 3, d)).items.some((i) => i.id === a.json.id), '2032-03-' + d);
    assert.ok(!(await day(2032, 3, 29)).items.some((i) => i.id === a.json.id));
  });
  await test('a day lists several-day plans first, then plans with no time, then timed plans earliest first', async () => {
    await add('2030-06-09', { text: 'Late', time: 900 });
    await add('2030-06-09', { text: 'Plain one' });
    await add('2030-06-09', { text: 'Early', time: 540 });
    await add('2030-06-09', { text: 'Plain two' });
    await add('2030-06-08', { text: 'Ribbon', endDate: '2030-06-10' });
    assert.deepStrictEqual(texts(await day(2030, 6, 9)), ['Ribbon', 'Plain one', 'Plain two', 'Early', 'Late']);
  });

  await test('GET /api/offers: "Bake cookies at 3pm" offers 3:00 PM and leaves "Bake cookies"', async () => {
    const r = await call('GET', '/api/offers?date=2026-12-18&text=' + encodeURIComponent('Bake cookies at 3pm'));
    assert.strictEqual(r.status, 200);
    const o = r.json.offers.find((x) => x.kind === 'time');
    assert.ok(o, 'a time offer');
    assert.strictEqual(o.set.time, 900); assert.strictEqual(o.label, 'Set the time to 3:00 PM'); assert.strictEqual(o.textAfter, 'Bake cookies');
    for (const k of ['kind', 'label', 'chip', 'note', 'set', 'textAfter']) assert.ok(k in o, 'has ' + k);
    assert.strictEqual(o.chip, '3:00 PM');
  });
  await test('GET /api/offers keeps her capitals and spelling', async () => {
    const r = await call('GET', '/api/offers?date=2026-12-18&text=' + encodeURIComponent('Bake Cookies at 3pm'));
    assert.strictEqual(r.json.offers.find((x) => x.kind === 'time').textAfter, 'Bake Cookies');
  });
  await test('GET /api/offers gives none for text that is not a time', async () => {
    for (const t of ['Buy 3 pies', 'Bus 12', '350 degrees', 'Call 555-0142', 'at 14 Elm Street', '']) {
      const r = await call('GET', '/api/offers?date=2026-12-18&text=' + encodeURIComponent(t));
      assert.strictEqual(r.status, 200, t);
      assert.deepStrictEqual(r.json, { offers: [] }, JSON.stringify(t));
    }
  });
  await test('GET /api/offers: a repeat, and a run of days', async () => {
    let r = await call('GET', '/api/offers?date=2026-12-18&text=' + encodeURIComponent('Trash day every week'));
    let o = r.json.offers.find((x) => x.kind === 'repeat');
    assert.ok(o); assert.strictEqual(o.set.repeat, 'week'); assert.strictEqual(o.label, 'Repeat every week'); assert.strictEqual(o.textAfter, 'Trash day');
    r = await call('GET', '/api/offers?date=2026-12-24&text=' + encodeURIComponent('Kids visiting until Sunday'));
    o = r.json.offers.find((x) => x.kind === 'days');
    assert.ok(o); assert.strictEqual(o.set.endDate, '2026-12-27'); assert.strictEqual(o.label, 'Through Sunday, December 27'); assert.strictEqual(o.textAfter, 'Kids visiting');
    r = await call('GET', '/api/offers?date=2026-12-18&text=' + encodeURIComponent('Ruthie birthday'));
    o = r.json.offers.find((x) => x.kind === 'repeat');
    assert.ok(o); assert.strictEqual(o.set.repeat, 'year'); assert.strictEqual(o.textAfter, 'Ruthie birthday', 'the words stay');
  });
  await test('GET /api/offers: at most one offer of each kind, and every offer is whole', async () => {
    const r = await call('GET', '/api/offers?date=2026-12-18&text=' + encodeURIComponent('Dentist at 3pm every week for 3 days'));
    const kinds = r.json.offers.map((o) => o.kind);
    assert.strictEqual(new Set(kinds).size, kinds.length);
    for (const o of r.json.offers) assert.ok(['time', 'repeat', 'days'].includes(o.kind) && typeof o.label === 'string' && typeof o.textAfter === 'string');
  });
  await test('GET /api/offers with a bad date or no text is 400', async () => {
    isError(await call('GET', '/api/offers?date=nope&text=x'), 400, 'bad_request');
    isError(await call('GET', '/api/offers?text=x'), 400, 'bad_request');
    isError(await call('GET', '/api/offers?date=2026-12-18'), 400, 'bad_request');
  });

  await test('POST /api/time takes the phone clock', async () => {
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || null;
    const r = await call('POST', '/api/time', { epochMs: Date.now(), zone });
    assert.strictEqual(r.status, 200);
    assert.strictEqual(r.json.ok, true);
    assert.strictEqual(typeof r.json.changed, 'boolean');
    assert.ok(/^\d{4}-\d{2}-\d{2}$/.test(r.json.today));
    const m = await call('GET', '/api/month?y=2031&m=3');
    assert.strictEqual(m.json.today, r.json.today, 'the month agrees about today');
  });
  await test('POST /api/time refuses nonsense', async () => {
    isError(await call('POST', '/api/time', {}), 400, 'bad_request');
    isError(await call('POST', '/api/time', { epochMs: 'now', zone: 'UTC' }), 400, 'bad_request');
    isError(await call('POST', '/api/time', { epochMs: Date.now(), zone: 'Mars/Olympus' }), 400, 'bad_request');
    isError(await call('POST', '/api/time', { epochMs: 5, zone: 'UTC' }), 400, 'bad_request');
  });

  await test('GET /api/ping answers ok, and only GET', async () => {
    const r = await call('GET', '/api/ping');
    assert.strictEqual(r.status, 200);
    assert.deepStrictEqual(r.json, { ok: true });
    isError(await call('POST', '/api/ping', {}), 405, 'method_not_allowed');
  });

  await test('unknown calls are 404 JSON, wrong methods are 405 JSON', async () => {
    isError(await call('GET', '/api/nothing'), 404, 'not_found');
    isError(await call('GET', '/api/plans'), 405, 'method_not_allowed');
    isError(await call('POST', '/api/month?y=2031&m=3', {}), 405, 'method_not_allowed');
    isError(await call('GET', '/api/time'), 405, 'method_not_allowed');
  });
}

async function cleanup() {
  for (const id of created) { try { await call('DELETE', '/api/plans/' + id); } catch (e) { /* gone already */ } }
}

(async () => {
  let server = null;
  base = process.argv[2];
  if (base) base = base.replace(/\/+$/, '');
  else {
    server = require('./server.js').createServer();
    await new Promise((ok) => server.listen(0, '127.0.0.1', ok));
    base = 'http://127.0.0.1:' + server.address().port;
    console.log('Testing the fake server at ' + base);
  }
  if (process.argv[2]) console.log('Testing ' + base);
  try { await run(); } finally { await cleanup(); if (server) server.close(); }
  console.log('\n' + results.pass + ' passed, ' + results.fail + ' failed');
  process.exit(results.fail ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2); });
