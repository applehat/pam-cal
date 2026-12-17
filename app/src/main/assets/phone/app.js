/* PamCal phone page. Plain JavaScript, no libraries, no outside requests.
   Talks to the frame with the calls in docs/architecture.md "Phone calls". Shapes of /api/month and /api/offers are in tools/phone-dev/API.md. */
(function () {
  'use strict';

  var MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  var DAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
  var REPEATS = [
    ['none', 'Never'], ['week', 'Every week'], ['2week', 'Every 2 weeks'], ['month', 'Every month'], ['year', 'Every year']
  ];
  var NO_ANSWER = 'The calendar is not answering. Its Wi-Fi may have turned off. On the calendar, tap Use my phone, then tap Try again here.';
  var NOT_SAVED = 'Not saved yet: the calendar is not answering. Its Wi-Fi may have turned off. On the calendar, tap Use my phone, then tap Try again here. Your words are kept.';
  // While this page is open and on screen it checks in about once a minute, so the calendar keeps
  // its Wi-Fi up (it closes it after ten minutes with no call). window.PAMCAL_PING_MS is for the checks.
  var PING_MS = 60000;
  var MAX_TEXT = 120;
  var MAX_SPAN = 31;
  var ICON_PLUS = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>';
  var ICON_CLOCK = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/></svg>';
  var ICON_PREV = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M15 5l-7 7 7 7"/></svg>';
  var ICON_NEXT = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg>';

  var $ = function (id) { return document.getElementById(id); };
  var listEl = $('list');

  // ---------- state ----------
  var now0 = new Date();
  var state = {
    y: now0.getFullYear(), m: now0.getMonth() + 1,   // month on screen; the phone's own clock until the frame answers
    today: null,                                      // 'YYYY-MM-DD' from the frame
    days: [],                                         // from GET /api/month
    loaded: false,
    editor: null,                                     // the one open editor, or null
    monthSeq: 0,
    timeOk: false, timeTried: false, timeRetried: false
  };
  var retryAction = null;

  // ---------- small helpers ----------
  function el(tag, cls, text) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  }
  function button(cls, text, onclick) {
    var b = el('button', cls, text);
    b.type = 'button';
    if (onclick) b.addEventListener('click', onclick);
    return b;
  }
  function pad(n) { return (n < 10 ? '0' : '') + n; }
  function parseDate(s) { return new Date(+s.slice(0, 4), +s.slice(5, 7) - 1, +s.slice(8, 10), 12, 0, 0); }
  function fmtDate(d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); }
  function addDays(s, n) { var d = parseDate(s); d.setDate(d.getDate() + n); return fmtDate(d); }
  function ordinal(n) {
    var r = n % 100;
    if (r >= 11 && r <= 13) return n + 'th';
    return n + (['th', 'st', 'nd', 'rd'][n % 10] || 'th');
  }
  function longDate(s) { var d = parseDate(s); return DAYS[d.getDay()] + ', ' + MONTHS[d.getMonth()] + ' ' + d.getDate(); }
  function shortTime(min) {
    var h = Math.floor(min / 60), m = min % 60, h12 = h % 12 === 0 ? 12 : h % 12;
    return h12 + (m ? ':' + pad(m) : '') + (h < 12 ? 'am' : 'pm');
  }
  function longTime(min) {
    var h = Math.floor(min / 60), m = min % 60, h12 = h % 12 === 0 ? 12 : h % 12;
    return h12 + ':' + pad(m) + (h < 12 ? ' AM' : ' PM');
  }
  function repeatCaption(rep, base) {
    var d = parseDate(base), wd = DAYS[d.getDay()];
    if (rep === 'week') return 'Every ' + wd;
    if (rep === '2week') return 'Every other ' + wd;
    if (rep === 'month') return 'The ' + ordinal(d.getDate()) + ' of every month' + (d.getDate() > 28 ? '. In a shorter month, the last day.' : '');
    if (rep === 'year') return 'Every ' + MONTHS[d.getMonth()] + ' ' + d.getDate();
    return '';
  }
  function repeatLabel(rep) {
    for (var i = 0; i < REPEATS.length; i++) if (REPEATS[i][0] === rep) return REPEATS[i][1];
    return rep;
  }

  // ---------- talking to the frame ----------
  function zone() {
    try { return Intl.DateTimeFormat().resolvedOptions().timeZone || null; } catch (e) { return null; }
  }

  // Resolves to the parsed JSON body. Rejects with {net:true} when the frame cannot be reached,
  // or {http:status, message} when it answered with an error.
  function call(method, path, body) {
    var ctl = typeof AbortController === 'function' ? new AbortController() : null;
    var timer = setTimeout(function () { if (ctl) ctl.abort(); }, 8000);
    var opts = { method: method, cache: 'no-store', headers: {} };
    if (ctl) opts.signal = ctl.signal;
    if (body !== undefined) { opts.headers['Content-Type'] = 'application/json'; opts.body = JSON.stringify(body); }
    return fetch(path, opts).then(function (res) {
      return res.text().then(function (text) {
        var json = null;
        try { json = text ? JSON.parse(text) : null; } catch (e) { json = null; }
        return { res: res, json: json };
      });
    }).then(function (r) {
      clearTimeout(timer);
      if (!r.res.ok) throw { http: r.res.status, message: r.json && r.json.message ? String(r.json.message) : '' };
      gotAnswer();
      return r.json;
    }, function (e) {
      clearTimeout(timer);
      if (e && e.http) throw e;
      throw { net: true };
    }).catch(function (e) {
      if (e && (e.http || e.net)) throw e;
      throw { net: true };
    });
  }

  function showNotice(text) {
    $('noticetext').textContent = text;
    $('notice').hidden = false;
  }
  function clearNotice() { $('notice').hidden = true; retryAction = null; }
  function showError(e, retry, noAnswer) {
    retryAction = retry || loadMonth;
    if (e && e.net) showNotice(noAnswer || NO_ANSWER);
    else if (e && e.http >= 500) showNotice('PamCal ran into a problem. ' + (e.message || 'Try again in a moment.'));
    else showNotice((e && e.message) || 'PamCal did not accept that.');
  }
  $('again').addEventListener('click', function () {
    var r = retryAction || loadMonth;
    clearNotice();
    r();
  });

  // The frame has no working clock chip. This call is how it learns the date.
  function sendTime() {
    state.timeTried = true;
    state.timeBusy = true;
    return call('POST', '/api/time', { epochMs: Date.now(), zone: zone() }).then(function (r) {
      state.timeOk = true;
      state.timeBusy = false;
      return r;
    }, function () { state.timeBusy = false; return null; });
  }
  // After the first successful call of any kind, retry the time call once if the first one failed.
  function gotAnswer() {
    if (state.timeTried && !state.timeOk && !state.timeBusy && !state.timeRetried) {
      state.timeRetried = true;
      sendTime().then(function (r) { if (r && r.changed) loadMonth(); });
    }
  }

  // ---------- the month ----------
  function loadMonth() {
    var seq = ++state.monthSeq, y = state.y, m = state.m;
    return call('GET', '/api/month?y=' + y + '&m=' + m).then(function (data) {
      if (seq !== state.monthSeq) return;
      if (!data || !data.days) throw { http: 502, message: 'PamCal sent something this page could not read.' };
      clearNotice();
      state.today = data.today || state.today;
      state.days = data.days;
      state.loaded = true;
      render(true);
    }, function (e) {
      if (seq !== state.monthSeq) return;
      showError(e, loadMonth);
    });
  }

  function changeMonth(delta) {
    var m = state.m + delta, y = state.y;
    if (m < 1) { m = 12; y--; }
    if (m > 12) { m = 1; y++; }
    if (y < 2000 || y > 2099) return;
    state.y = y; state.m = m;
    state.days = [];
    renderHeader();
    renderList();
    loadMonth().then(function () { window.scrollTo(0, 0); });
  }
  $('prev').addEventListener('click', function () { changeMonth(-1); });
  $('next').addEventListener('click', function () { changeMonth(1); });
  $('todaybtn').addEventListener('click', function () {
    if (!state.today) return;
    state.y = +state.today.slice(0, 4); state.m = +state.today.slice(5, 7);
    state.days = [];
    renderHeader();
    renderList();
    loadMonth().then(scrollToToday);
  });

  function inCurrentMonth() {
    return !state.today || (+state.today.slice(0, 4) === state.y && +state.today.slice(5, 7) === state.m);
  }
  function renderHeader() {
    $('title').textContent = MONTHS[state.m - 1] + ' ' + state.y;
    $('todaybtn').hidden = inCurrentMonth();
  }
  function headerHeight() { return $('top').offsetHeight; }
  function scrollRowIntoView(row) {
    if (!row) return;
    window.scrollTo(0, Math.max(0, row.offsetTop - headerHeight() - 4));
  }
  function scrollToToday() {
    var row = listEl.querySelector('.pday.today');
    if (row) scrollRowIntoView(row);
  }

  // ---------- drawing the list ----------
  function render(first) {
    var y0 = window.pageYOffset;
    renderHeader();
    renderList();
    if (first && !state.scrolled) {
      state.scrolled = true;
      scrollToToday();
    } else {
      window.scrollTo(0, y0);
    }
  }

  function renderList() {
    // keep the open editor's DOM alive so the typed words and the cursor survive
    if (state.editor && state.editor.el.parentNode) state.editor.el.parentNode.removeChild(state.editor.el);
    listEl.innerHTML = '';
    if (!state.days.length) {
      listEl.appendChild(el('div', 'loading', state.loaded || !$('notice').hidden ? '' : 'Opening the calendar…'));
      return;
    }
    var today = state.today;
    state.days.forEach(function (day) { listEl.appendChild(dayRow(day, today)); });
  }

  function dayRow(day, today) {
    var d = parseDate(day.date);
    var row = el('div', 'pday' + (day.date === today ? ' today' : ''));
    row.setAttribute('data-date', day.date);
    var left = el('div');
    left.appendChild(el('div', 'pd', DAYS[d.getDay()].slice(0, 3)));
    left.appendChild(el('div', 'pn', String(d.getDate())));
    row.appendChild(left);

    var mid = el('div', 'pt');
    if (day.holiday) mid.appendChild(el('span', 'hol', day.holiday));
    (day.items || []).forEach(function (it) {
      if (state.editor && state.editor.mode === 'edit' && state.editor.id === it.id && state.editor.date === day.date) return;   // it is in the box
      var b = el('button', 'plan' + (it.endDate ? ' span' : ''));
      b.type = 'button';
      if (it.time != null) b.appendChild(el('span', 'tm', shortTime(it.time) + ' '));
      b.appendChild(document.createTextNode(it.text));
      if (it.endDate) b.appendChild(el('span', 'cap', 'Through ' + longDate(it.endDate)));
      b.addEventListener('click', function () { openEditor('edit', day.date, it); });
      mid.appendChild(b);
    });
    row.appendChild(mid);

    var openHere = state.editor && state.editor.date === day.date;
    var plus = button('plus' + (openHere && state.editor.mode === 'add' ? ' open' : ''), null, function () {
      if (state.editor && state.editor.mode === 'add' && state.editor.date === day.date) closeEditor();
      else openEditor('add', day.date, null);
    });
    plus.innerHTML = ICON_PLUS;
    plus.setAttribute('aria-label', (openHere && state.editor.mode === 'add' ? 'Close the box for ' : 'Add a plan on ') + longDate(day.date));
    row.appendChild(plus);

    if (openHere) row.appendChild(state.editor.el);
    return row;
  }

  // ---------- the editor ----------
  function openEditor(mode, date, item) {
    if (state.editor) {
      // one box at a time; keep it if it holds words and the same box was tapped again
      var same = state.editor.date === date && (mode === 'add' || state.editor.id === (item && item.id)) && state.editor.mode === mode;
      if (same) { focusInput(); return; }
      discardEditor();
    }
    var ed = {
      mode: mode, date: date,
      id: item ? item.id : null,
      base: item ? item.startDate : date,          // the date the plan's own options count from
      repeating: item ? item.repeat !== 'none' : false,
      text: item ? item.text : '',
      time: item && item.time != null ? item.time : null,
      endDate: item && item.endDate ? item.endDate : null,
      repeat: item ? item.repeat : 'none',
      more: false, picker: false, offers: [], offerSeq: 0, offerTimer: null, offerFor: null,
      confirm: false, busy: false, el: null, input: null, extra: null, save: null
    };
    state.editor = ed;
    buildEditor(ed);
    renderList();
    renderExtra();
    scrollRowIntoView(listEl.querySelector('.pday[data-date="' + date + '"]'));
    focusInput();
    if (ed.text) scheduleOffers(0);
  }

  function focusInput() {
    var ed = state.editor;
    if (ed && ed.input) { try { ed.input.focus(); } catch (e) { /* ignore */ } }
  }

  function discardEditor() {
    var ed = state.editor;
    if (!ed) return;
    clearTimeout(ed.offerTimer);
    ed.offerSeq++;
    if (ed.el.parentNode) ed.el.parentNode.removeChild(ed.el);
    state.editor = null;
  }
  function closeEditor() {
    discardEditor();
    renderList();
  }

  function buildEditor(ed) {
    var wrap = el('div', 'pedit');
    var form = el('form', 'pform');
    form.setAttribute('novalidate', '');
    var input = el('input', 'pin');
    input.type = 'text';
    input.value = ed.text;
    // maxLength counts UTF-16 units, so an emoji would count twice. Allow that many, then keep
    // MAX_TEXT code points, the way the frame counts (API.md).
    input.maxLength = MAX_TEXT * 2;
    input.setAttribute('autocomplete', 'off');
    input.setAttribute('autocapitalize', 'sentences');
    input.setAttribute('autocorrect', 'on');
    input.setAttribute('enterkeyhint', 'done');
    input.setAttribute('aria-label', 'What is happening on ' + longDate(ed.date));
    input.placeholder = 'Write it the way you would on paper';
    input.addEventListener('input', function () {
      var chars = Array.from(input.value);
      if (chars.length > MAX_TEXT) input.value = chars.slice(0, MAX_TEXT).join('');
      ed.text = input.value;
      scheduleOffers(300);
    });
    var save = el('button', 'psave', 'Save');
    save.type = 'submit';
    form.appendChild(input);
    form.appendChild(save);
    form.addEventListener('submit', function (ev) { ev.preventDefault(); doSave(); });
    var extra = el('div', 'pextra');
    ed.offersEl = el('div', 'offers');
    ed.restEl = el('div', 'rest');
    extra.appendChild(ed.offersEl);
    extra.appendChild(ed.restEl);
    wrap.appendChild(form);
    wrap.appendChild(extra);
    ed.el = wrap; ed.input = input; ed.extra = extra; ed.save = save;
  }

  // Offers: wait 300 ms after the last key, then ask the frame's parser.
  function scheduleOffers(delay) {
    var ed = state.editor;
    if (!ed) return;
    clearTimeout(ed.offerTimer);
    ed.offerSeq++;
    var seq = ed.offerSeq;
    if (!ed.text.trim()) { ed.offers = []; ed.offerFor = null; renderOffers(); return; }
    ed.offerTimer = setTimeout(function () { fetchOffers(ed, seq); }, delay);
  }
  function fetchOffers(ed, seq) {
    var text = ed.text;
    call('GET', '/api/offers?date=' + encodeURIComponent(ed.base) + '&text=' + encodeURIComponent(text)).then(function (data) {
      if (state.editor !== ed || seq !== ed.offerSeq) return;
      ed.offers = data && data.offers ? data.offers : [];
      ed.offerFor = text;
      clearNotice();
      renderOffers();
    }, function (e) {
      if (state.editor !== ed || seq !== ed.offerSeq) return;
      showError(e, function () { scheduleOffers(0); });
    });
  }

  function visibleOffers(ed) {
    var seen = {};
    return (ed.offers || []).filter(function (o) {
      if (!o || seen[o.kind]) return false;
      if (o.kind === 'time' && ed.time != null) return false;
      if (o.kind === 'repeat' && ed.repeat !== 'none') return false;
      if (o.kind === 'days' && ed.endDate) return false;
      if (o.kind === 'days' && o.set && o.set.endDate && ed.mode === 'edit' && o.set.endDate <= ed.base) return false;
      seen[o.kind] = true;
      return true;
    });
  }

  function takeOffer(ed, o) {
    var s = o.set || {};
    if (o.kind === 'time' && s.time != null) { ed.time = s.time; }
    if (o.kind === 'repeat' && s.repeat) {
      ed.repeat = s.repeat;
    }
    if (o.kind === 'days' && s.endDate) { ed.endDate = s.endDate; ed.time = null; if (ed.repeat !== 'none' && ed.repeat !== 'year') ed.repeat = 'none'; }
    if (ed.endDate && ed.repeat !== 'none' && ed.repeat !== 'year') ed.repeat = 'none';
    if (typeof o.textAfter === 'string' && ed.offerFor === ed.text) {
      ed.text = o.textAfter;
      ed.input.value = ed.text;
    }
    ed.offers = [];
    renderExtra();
    scheduleOffers(0);
    focusInput();
  }

  // The offer chips and the green chips for what is already set. Redrawn alone when an answer arrives,
  // so a button under a finger is not swapped for a new one mid-tap.
  function renderOffers() {
    var ed = state.editor;
    if (!ed) return;
    if (ed.confirm) { ed.offersEl.innerHTML = ''; ed.offersSig = ''; return; }
    var offers = visibleOffers(ed);
    var setBits = [];
    if (!ed.more) {
      if (ed.time != null) setBits.push(longTime(ed.time));
      if (ed.endDate) setBits.push('Through ' + longDate(ed.endDate));
      if (ed.repeat !== 'none') setBits.push(repeatLabel(ed.repeat));
    }
    var sig = JSON.stringify([offers, setBits, ed.offerFor]);
    if (sig === ed.offersSig) return;
    ed.offersSig = sig;
    var chips = ed.offersEl;
    chips.innerHTML = '';
    offers.forEach(function (o) {
      var wrap = el('div', 'offer');
      var c = el('button', 'chip-offer');
      c.type = 'button';
      c.innerHTML = ICON_CLOCK;
      c.appendChild(document.createTextNode(o.label || ''));
      c.addEventListener('click', function () { takeOffer(ed, o); });
      wrap.appendChild(c);
      if (o.note) wrap.appendChild(el('span', 'note', o.note));
      chips.appendChild(wrap);
    });
    if (setBits.length) {
      var setRow = el('div');
      setBits.forEach(function (t) { setRow.appendChild(setChip(ed, t)); });
      chips.appendChild(setRow);
    }
  }

  function renderExtra() {
    var ed = state.editor;
    if (!ed) return;
    ed.offersSig = null;
    renderOffers();
    var box = ed.restEl;
    box.innerHTML = '';
    if (ed.confirm) { box.appendChild(confirmBox(ed)); return; }

    if (ed.mode === 'edit' && ed.repeating) box.appendChild(el('div', 'hint', 'Changing this plan changes every time it repeats.'));

    var links = el('div', 'links');
    links.appendChild(button('link', ed.more ? 'Fewer options' : 'More options', function () {
      ed.more = !ed.more;
      if (ed.more && ed.input) ed.input.blur();
      renderExtra();
    }));
    links.appendChild(button('link cancel', 'Cancel', closeEditor));
    if (ed.mode === 'edit') links.appendChild(button('link danger', 'Erase', function () { ed.confirm = true; if (ed.input) ed.input.blur(); renderExtra(); }));
    box.appendChild(links);

    if (ed.more) box.appendChild(optionsBox(ed));
  }

  function setChip(ed, text) {
    return button('chip-set', text, function () {
      ed.more = true;
      if (ed.input) ed.input.blur();
      renderExtra();
    });
  }

  function optionsBox(ed) {
    var opts = el('div', 'opts');
    var multi = !!ed.endDate;

    // Time
    var tRow = el('div', 'orow' + (multi ? ' off' : ''));
    tRow.appendChild(el('div', 'olabel', 'Time'));
    var tSeg = el('div', 'seg');
    var noTime = button('opt' + (ed.time == null ? ' on' : ''), 'No time', function () { ed.time = null; ed.picker = false; renderExtra(); });
    var pickBtn = button('opt' + (ed.time != null ? ' on' : ''), ed.time != null ? longTime(ed.time) : 'Pick a time', function () {
      if (ed.time == null) { ed.time = nextWholeHour(); ed.picker = true; }
      else ed.picker = !ed.picker;
      renderExtra();
    });
    if (multi) { noTime.disabled = true; pickBtn.disabled = true; }
    tSeg.appendChild(noTime); tSeg.appendChild(pickBtn);
    tRow.appendChild(tSeg);
    if (ed.picker && ed.time != null && !multi) tRow.appendChild(timePicker(ed));
    opts.appendChild(tRow);

    // Days
    var dRow = el('div', 'orow');
    dRow.appendChild(el('div', 'olabel', 'Days'));
    var dSeg = el('div', 'seg');
    dSeg.appendChild(button('opt' + (!multi ? ' on' : ''), 'One day', function () { ed.endDate = null; renderExtra(); }));
    dSeg.appendChild(button('opt' + (multi ? ' on' : ''), 'More than one day', function () {
      if (!ed.endDate) {
        ed.endDate = addDays(ed.base, 1);
        ed.time = null; ed.picker = false;
        if (ed.repeat !== 'none' && ed.repeat !== 'year') ed.repeat = 'none';
      }
      renderExtra();
    }));
    dRow.appendChild(dSeg);
    if (multi) {
      var th = el('div', 'through');
      th.appendChild(el('span', null, 'Through'));
      th.appendChild(el('b', null, longDate(ed.endDate)));
      var minEnd = addDays(ed.base, 1), maxEnd = addDays(ed.base, MAX_SPAN);
      var back = button('pbtn', null, function () { if (ed.endDate > minEnd) { ed.endDate = addDays(ed.endDate, -1); renderExtra(); } });
      back.innerHTML = ICON_PREV; back.setAttribute('aria-label', 'One day earlier'); back.disabled = ed.endDate <= minEnd;
      var fwd = button('pbtn', null, function () { if (ed.endDate < maxEnd) { ed.endDate = addDays(ed.endDate, 1); renderExtra(); } });
      fwd.innerHTML = ICON_NEXT; fwd.setAttribute('aria-label', 'One day later'); fwd.disabled = ed.endDate >= maxEnd;
      th.appendChild(back); th.appendChild(fwd);
      dRow.appendChild(th);
    }
    opts.appendChild(dRow);

    // Repeats
    var rRow = el('div', 'orow');
    rRow.appendChild(el('div', 'olabel', 'Repeats'));
    var rSeg = el('div', 'seg');
    REPEATS.forEach(function (r) {
      var b = button('opt' + (ed.repeat === r[0] ? ' on' : ''), r[1], function () { ed.repeat = r[0]; renderExtra(); });
      if (multi && r[0] !== 'none' && r[0] !== 'year') b.disabled = true;
      rSeg.appendChild(b);
    });
    rRow.appendChild(rSeg);
    var cap = repeatCaption(ed.repeat, ed.base);
    if (cap) rRow.appendChild(el('div', 'ocap', cap));
    opts.appendChild(rRow);
    return opts;
  }

  function nextWholeHour() {
    var d = new Date();
    return ((d.getHours() + 1) % 24) * 60;
  }

  function timePicker(ed) {
    var pick = el('div', 'pick');
    var h = Math.floor(ed.time / 60), min = ed.time % 60, pm = h >= 12, h12 = h % 12 === 0 ? 12 : h % 12;
    function setHour12(n) { ed.time = ((n % 12) + (pm ? 12 : 0)) * 60 + min; renderExtra(); }
    function setMin(n) { ed.time = h * 60 + n; renderExtra(); }
    function shift(n) { ed.time = (ed.time + n + 1440) % 1440; renderExtra(); }

    var hrs = el('div', 'pgrid hrs');
    for (var i = 1; i <= 12; i++) (function (n) {
      hrs.appendChild(button('pk' + (n === h12 ? ' on' : ''), String(n), function () { setHour12(n); }));
    })(i);
    pick.appendChild(hrs);

    var mins = el('div', 'pgrid mins');
    [0, 15, 30, 45].forEach(function (n) {
      mins.appendChild(button('pk' + (n === min ? ' on' : ''), ':' + pad(n), function () { setMin(n); }));
    });
    mins.appendChild(button('pk', '−5', function () { shift(-5); }));
    mins.appendChild(button('pk', '+5', function () { shift(5); }));
    pick.appendChild(mins);

    var ap = el('div', 'pgrid ap');
    ap.appendChild(button('pk' + (!pm ? ' on' : ''), 'AM', function () { if (pm) { ed.time -= 720; renderExtra(); } }));
    ap.appendChild(button('pk' + (pm ? ' on' : ''), 'PM', function () { if (!pm) { ed.time += 720; renderExtra(); } }));
    pick.appendChild(ap);
    return pick;
  }

  // ---------- save and erase ----------
  function doSave() {
    var ed = state.editor;
    if (!ed || ed.busy) return;
    var text = ed.text.replace(/\s+/g, ' ').trim();
    if (!text) { focusInput(); return; }
    ed.busy = true; ed.save.disabled = true;
    var req;
    var fields = { text: text, time: ed.endDate ? null : ed.time, endDate: ed.endDate || null, repeat: ed.repeat };
    if (ed.mode === 'add') req = call('POST', '/api/plans', { date: ed.date, text: fields.text, time: fields.time, endDate: fields.endDate, repeat: fields.repeat });
    else req = call('PUT', '/api/plans/' + encodeURIComponent(ed.id), fields);
    req.then(function () {
      if (state.editor === ed) { discardEditor(); }
      clearNotice();
      return loadMonth();
    }, function (e) {
      ed.busy = false; ed.save.disabled = false;    // the words stay in the box
      showError(e, function () { doSave(); }, NOT_SAVED);
    });
  }

  function confirmBox(ed) {
    var box = el('div', 'confirm');
    var seg = el('div', 'seg');
    function go(onlyDay) {
      var path = '/api/plans/' + encodeURIComponent(ed.id) + (onlyDay ? '?date=' + encodeURIComponent(ed.date) : '');
      call('DELETE', path).then(function () {
        if (state.editor === ed) discardEditor();
        clearNotice();
        return loadMonth();
      }, function (e) {
        showError(e, function () { go(onlyDay); });
      });
    }
    function keep() { ed.confirm = false; renderExtra(); }
    if (ed.repeating) {
      box.appendChild(el('p', null, 'Erase just this day, or every time?'));
      seg.appendChild(button('opt', 'Keep it', keep));
      seg.appendChild(button('opt danger', 'Just this day', function () { go(true); }));
      seg.appendChild(button('opt danger', 'Every time', function () { go(false); }));
    } else {
      box.appendChild(el('p', null, 'Erase this plan?'));
      seg.appendChild(button('opt', 'Keep it', keep));
      seg.appendChild(button('opt danger', 'Erase', function () { go(false); }));
    }
    box.appendChild(seg);
    return box;
  }

  // ---------- keeping the calendar's Wi-Fi up ----------
  var pingTimer = null;
  function pingEvery() { return +window.PAMCAL_PING_MS || PING_MS; }
  function ping() {
    if (document.visibilityState === 'hidden') return;
    call('GET', '/api/ping').then(function () {}, function () {});   // quiet: a failed save says what to do
  }
  function stopPing() { if (pingTimer) { clearInterval(pingTimer); pingTimer = null; } }
  function startPing() { stopPing(); pingTimer = setInterval(ping, pingEvery()); }
  document.addEventListener('visibilitychange', function () {
    if (document.visibilityState === 'hidden') stopPing();
    else { ping(); startPing(); }
  });
  window.addEventListener('pagehide', stopPing);

  // ---------- start ----------
  renderHeader();
  startPing();
  sendTime().then(function () { return loadMonth(); });
})();
