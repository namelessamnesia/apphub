/* Michel — интерфейс: каркас, главная, путь, занятие (FSRS), ещё/настройки. */
(function () {
  'use strict';
  const S = () => Store.S;
  const $ = s => document.querySelector(s);
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const shuffle = a => { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
  const pick = a => a[Math.floor(Math.random() * a.length)];
  const ACT = {};
  const UI = window.UI = { $, esc, shuffle, pick, ACT, screens: {}, tab: 'home', stack: [], cleanup: null };

  /* ---------- тост, кольца ---------- */
  let tt = null;
  UI.toast = function (m) { const t = $('#toast'); t.textContent = m; t.classList.add('on'); clearTimeout(tt); tt = setTimeout(() => t.classList.remove('on'), 2200); };
  UI.ring = function (pct, size, sw, col) {
    const r = (size - sw) / 2, c = 2 * Math.PI * r;
    return '<svg width="' + size + '" height="' + size + '"><circle cx="' + size / 2 + '" cy="' + size / 2 + '" r="' + r + '" fill="none" stroke="rgba(255,255,255,.1)" stroke-width="' + sw + '"/><circle cx="' + size / 2 + '" cy="' + size / 2 + '" r="' + r + '" fill="none" stroke="' + col + '" stroke-width="' + sw + '" stroke-linecap="round" stroke-dasharray="' + c + '" stroke-dashoffset="' + c * (1 - Math.min(1, pct)) + '"/></svg>';
  };
  UI.play = (demo, label, cls) => demo ? '<button class="play ' + (cls || '') + '" data-a="demo" data-v="' + esc(demo) + '">▶ ' + (label || 'Послушать') + '</button>' : '';
  ACT.demo = el => { A.init(); A.demo(el.dataset.v); };

  /* ---------- страницы (оверлей) и экраны-вкладки ---------- */
  UI.push = function (fn) { UI.stack.push(fn); UI.renderPage(); };
  UI.pop = function () { if (UI.cleanup) { UI.cleanup(); UI.cleanup = null; } A.stop && A.stop(); UI.stack.pop(); if (UI.stack.length) UI.renderPage(); else { $('#page').hidden = true; UI.render(); } };
  UI.closeAll = function () { if (UI.cleanup) { UI.cleanup(); UI.cleanup = null; } A.stop && A.stop(); UI.stack = []; $('#page').hidden = true; UI.render(); };
  UI.renderPage = function () {
    const p = $('#page'), fn = UI.stack[UI.stack.length - 1]; if (!fn) return;
    p.hidden = false; const st = p.scrollTop;
    p.innerHTML = '<button class="back" data-a="back">‹ Назад</button>' + fn(); p.classList.remove('noscroll');
    p.scrollTop = st;
  };
  UI.refresh = function () { if (UI.stack.length) UI.renderPage(); else UI.render(); };
  UI.setPage = html => { const p = $('#page'); p.innerHTML = '<button class="back" data-a="back">‹ Назад</button>' + html; };
  UI.render = function () {
    const v = $('#view'); const fn = UI.screens[UI.tab]; const st = v.scrollTop;
    v.innerHTML = fn ? fn() : ''; v.scrollTop = st;
    const T = [['home', 'Главная'], ['path', 'Путь'], ['games', 'Игры'], ['studio', 'Студия'], ['more', 'Ещё']];
    $('#tabs').innerHTML = T.map(t => '<button class="' + (UI.tab === t[0] ? 'on' : '') + '" data-a="tab" data-v="' + t[0] + '">' + t[1] + '</button>').join('');
  };
  ACT.tab = el => { if (UI.stack.length) UI.closeAll(); UI.tab = el.dataset.v; $('#view').scrollTop = 0; UI.render(); A.stop && A.stop(); };
  ACT.back = () => UI.pop();
  document.addEventListener('click', e => {
    const t = e.target.closest('[data-a]'); if (!t) return;
    const f = ACT[t.dataset.a]; if (f) { try { A.init(); } catch (er) { } f(t, e); }
  });

  /* ---------- курс ---------- */
  const U = window.COURSE;
  const Course = UI.Course = {
    units: U,
    cards() { const out = []; U.forEach((u, ui) => u.cards.forEach((c, i) => out.push({ id: u.id + '.' + i, uid: u.id, ui, c }))); return out; },
    byId(id) { const [uid, i] = id.split('.'); const u = U.find(x => x.id === uid); return u ? { id, uid, ui: U.indexOf(u), c: u.cards[+i] } : null; },
    us(uid) { const s = S(); if (!s.units[uid]) s.units[uid] = { l: [], m: false }; return s.units[uid]; },
    seen(u) { let n = 0; u.cards.forEach((c, i) => { if (Store.cardState(u.id + '.' + i)) n++; }); return n; },
    lessonsRead(u) { const st = Course.us(u.id); return u.lessons.filter((x, i) => st.l[i]).length; },
    done(u) { return Course.lessonsRead(u) >= u.lessons.length && Course.seen(u) >= Math.ceil(u.cards.length * 0.8); },
    pct(u) { return (Course.lessonsRead(u) + Course.seen(u)) / (u.lessons.length + u.cards.length); },
    unlocked(i) { if (S().settings.unlockAll || i === 0 || U[i].free) return true; let j = i - 1; while (j > 0 && U[j].free) j--; return Course.done(U[j]); },
    current() { for (let i = 0; i < U.length; i++) if (!U[i].free && Course.unlocked(i) && !Course.done(U[i])) return U[i]; return U[U.length - 1]; },
    dueIds() { const now = Date.now(); return Course.cards().filter(x => { const s = Store.cardState(x.id); return s && s.due <= now; }).sort((a, b) => Store.cardState(a.id).due - Store.cardState(b.id).due).map(x => x.id); },
    newIds(limit, onlyUnit) {
      const out = [];
      for (let i = 0; i < U.length && out.length < limit; i++) {
        if (!Course.unlocked(i) || (onlyUnit && U[i].id !== onlyUnit) || (U[i].free && !onlyUnit)) continue;
        U[i].cards.forEach((c, k) => { const id = U[i].id + '.' + k; if (out.length < limit && !Store.cardState(id)) out.push(id); });
      }
      return out;
    },
    newLeft() { return Math.max(0, S().settings.newPerDay - (Store.day().newc || 0)); }
  };

  /* ---------- ГЛАВНАЯ ---------- */
  UI.screens.home = function () {
    const s = S(), d = Store.day(), goal = s.settings.goal, due = Course.dueIds().length, nw = Math.min(Course.newLeft(), Course.newIds(99).length);
    const cur = Course.current(), lv = Store.level(), picks = UI.questPicks(), sec = window.SECRETS[(Math.floor(Date.now() / 86400000) + 3) % window.SECRETS.length];
    const tip = window.TIPS[(Math.floor(Date.now() / 86400000)) % window.TIPS.length];
    const done = d.a >= goal, name = s.name || 'продюсер';
    return '<div style="font-family:var(--head);font-stretch:85%;font-size:28px;color:var(--dim);margin-top:4px">Привет,</div><h1 style="font-size:36px;text-transform:none">' + esc(name) + '!</h1>' +
      '<div class="orbs"><div class="orb o1"><b>' + due + '</b><span>повторить</span></div><div class="orb o2"><b>' + nw + '</b><span>новых</span></div><div class="orb o3"><b>' + s.streak.count + '</b><span>серия дней</span></div></div>' +
      '<div class="card center"><div class="sub">Цель на сегодня</div><div class="ring">' + UI.ring(d.a / goal, 200, 14, 'var(--ok)') + '<div class="c"><b>' + d.a + '</b><span>из ' + goal + ' ответов</span></div></div><div class="sub">' + (done ? 'Цель выполнена — отличная работа!' : 'Ещё ' + (goal - d.a) + ' — и день в кармане') + '</div>' +
      (s.settings.cue ? '<div class="small dim mt">Сигнал: ' + esc(s.settings.cue) + '</div>' : '') + '</div>' +
      '<button class="go" data-a="session">Начать занятие</button>' +
      '<div class="card tap" data-a="unit" data-v="' + cur.id + '"><div class="row sb"><div><div class="sub">Продолжить урок</div><h3 style="font-size:21px;margin:3px 0">' + esc(cur.title) + '</h3><div class="sub">' + esc(cur.sub) + '</div></div><div class="mini-ring" style="width:56px;height:56px">' + UI.ring(Course.pct(cur), 56, 6, 'var(--acc)') + '<b>' + Math.round(Course.pct(cur) * 100) + '%</b></div></div></div>' +
      (UI.ntHomeCard ? UI.ntHomeCard() : '') + UI.questCard(picks, lv) +
      '<div class="lbl">Секрет дня · из интервью Геса</div><div class="card glow tap" data-a="secrets"><h3>' + esc(sec.t) + '</h3><p class="sub" style="margin:6px 0 0">' + esc(sec.p) + '</p></div>' +
      '<div class="lbl">Как работает мозг</div><div class="card tap" data-a="tips"><h3>' + esc(tip[0]) + '</h3><p class="sub" style="margin:6px 0 0">' + esc(tip[1]) + '</p></div>';
  };
  UI.questPicks = () => Store.questPicks(UI.GAME_IDS ? UI.GAME_IDS() : []);
  UI.questCard = function (picks, lv) {
    const s = S(), q = s.quest, G = UI.GAMES || [];
    return '<div class="card"><div class="row sb"><div><h3 style="font-size:20px">Задание дня</h3><div class="sub">+5 ⭐ за игру и +15 ⭐ за все три</div></div><div class="center"><div style="font-size:22px;font-weight:700"><span class="warn">⭐</span> ' + s.xp + '</div><div class="sub small">' + lv.name + '</div></div></div>' +
      picks.map(id => { const g = G.find(x => x.id === id); if (!g) return ''; const dn = q.done.includes(id); return '<div class="row sb" style="padding:11px 0;border-top:1px solid rgba(255,255,255,.07)" data-a="game" data-v="' + id + '"><div class="row"><span class="' + (dn ? 'ok' : 'dim') + '">' + (dn ? '●' : '○') + '</span><div><div style="font-weight:600;font-size:17px">' + esc(g.name) + '</div><div class="sub small">' + esc(g.sub) + '</div></div></div><span class="warn" style="font-size:14px">' + (dn ? 'Готово' : 'Играть ›') + '</span></div>'; }).join('') +
      '<div class="sub small mt">Недельный вызов: ' + s.week.days + '/5 дней с полным заданием → +50 ⭐</div><div class="prog" style="margin-bottom:0">' + [0, 1, 2, 3, 4].map(i => '<i class="' + (i < s.week.days ? 'ok' : '') + '"></i>').join('') + '</div></div>';
  };

  /* ---------- ПУТЬ ---------- */
  UI.screens.path = function () {
    return '<h1>Путь</h1><div class="sub" style="margin-bottom:16px">Каждая следующая тема открывается, когда прочитаны уроки и выучено 80% карточек предыдущей</div>' +
      U.map((u, i) => {
        const lock = !Course.unlocked(i), done = Course.done(u), pct = Course.pct(u), cur = !lock && !done && Course.current() === u;
        return '<div class="unit ' + (done ? 'done' : lock ? 'lock' : cur ? 'cur' : '') + '" data-a="unit" data-v="' + u.id + '"><div class="n">' + String(i + 1).padStart(2, '0') + '</div><div class="ico">' + u.ico + '</div><div class="grow"><div style="font-weight:700;font-size:18px">' + esc(u.title) + '</div><div class="sub small">' + esc(u.sub) + '</div><div class="sub small mono">' + Course.seen(u) + ' из ' + u.cards.length + ' карточек</div></div>' +
          (lock ? '<span class="warn" style="font-size:22px">🔒</span>' : '<div class="mini-ring">' + UI.ring(done ? 1 : pct, 46, 5, done ? 'var(--ok)' : 'rgba(255,255,255,.4)') + '<b>' + (done ? '✓' : Math.round(pct * 100)) + '</b></div>') + '</div>';
      }).join('');
  };
  ACT.unit = el => {
    const u = U.find(x => x.id === el.dataset.v), i = U.indexOf(u);
    if (!Course.unlocked(i)) { UI.toast('Сначала заверши предыдущую тему'); return; }
    UI.openUnit = u.id; UI.push(unitPage);
  };
  function unitPage() {
    const u = U.find(x => x.id === UI.openUnit), st = Course.us(u.id), m = u.mission, ms = S().recipes['m_' + u.id] || [];
    return '<div class="row"><div class="ico" style="font-family:var(--head);font-size:44px;color:var(--acc)">' + u.ico + '</div><div><h1 style="font-size:32px">' + esc(u.title) + '</h1><div class="sub">' + esc(u.sub) + '</div></div></div>' +
      '<button class="btn cold mt" data-a="reader">📖 Читать по порядку (режим чтения)</button><div class="lbl">Уроки</div>' + u.lessons.map((l, i) => '<div class="lesson ' + (UI.openLesson === u.id + i ? 'open' : '') + '"><button data-a="lesson" data-v="' + i + '"><span>' + (st.l[i] ? '<span class="ok">✓ </span>' : '') + esc(l.t) + '</span><span class="dim">' + (UI.openLesson === u.id + i ? '−' : '+') + '</span></button>' + (UI.openLesson === u.id + i ? '<div class="body">' + l.p + '<button class="btn sm cold" data-a="lread" data-v="' + i + '">' + (st.l[i] ? 'Прочитано ✓' : 'Понял — отметить') + '</button></div>' : '') + '</div>').join('') +
      '<div class="lbl">Карточки</div><div class="card"><div class="row sb"><div><b>' + Course.seen(u) + ' из ' + u.cards.length + '</b><div class="sub small">выучено в этой теме</div></div><button class="btn sm primary" data-a="session" data-v="' + u.id + '">Учить ›</button></div><div class="bar mt"><i style="width:' + Course.seen(u) / u.cards.length * 100 + '%"></i></div></div>' +
      '<div class="lbl">Миссия · ' + m.min + ' мин · ' + esc(m.where) + '</div><div class="card' + (st.m ? '' : ' glow') + '"><h3>' + esc(m.t) + '</h3>' + m.steps.map((s, i) => '<div class="step" data-a="mstep" data-v="' + i + '"><div class="chk ' + (ms[i] ? 'on' : '') + '">' + (ms[i] ? '✓' : '') + '</div><div>' + esc(s) + '</div></div>').join('') +
      '<button class="btn ' + (st.m ? 'ghost' : 'primary') + ' mt" data-a="mdone">' + (st.m ? 'Миссия выполнена ✓' : 'Миссия выполнена (+30 ⭐)') + '</button></div>';
  }
  /* режим чтения: уроки по порядку, затем миссия */
  ACT.reader = () => { UI.rpos = 0; UI.push(readerPage); };
  function readerPage() {
    const u = U.find(x => x.id === UI.openUnit), n = u.lessons.length, i = UI.rpos, st = Course.us(u.id);
    const bar = '<div class="prog mt">' + u.lessons.map((l, k) => '<i class="' + (k < i ? 'ok' : k === i ? 'on' : '') + '"></i>').join('') + '<i class="' + (i > n - 1 ? 'on' : '') + '"></i></div>';
    if (i >= n) { const m = u.mission; return '<span class="chip">' + esc(u.title) + '</span>' + bar + '<h2 style="margin-top:6px">Теперь сделай руками</h2><div class="card glow"><h3>' + esc(m.t) + '</h3><div class="sub small">' + m.min + ' мин · ' + esc(m.where) + '</div>' + m.steps.map((s2, k) => '<div class="step"><div class="chk">' + (k + 1) + '</div><div>' + esc(s2) + '</div></div>').join('') + '</div><button class="btn primary" data-a="session" data-v="' + u.id + '">К карточкам этой темы</button><button class="btn mt" data-a="rprev">‹ Перечитать</button>'; }
    const l = u.lessons[i];
    return '<span class="chip">' + esc(u.title) + ' · ' + (i + 1) + '/' + n + '</span>' + bar + '<h2 style="margin-top:6px">' + esc(l.t) + '</h2><div class="card" style="font-size:16.5px;line-height:1.55">' + l.p + '</div><div class="grid2"><button class="btn" data-a="rprev" ' + (i ? '' : 'disabled') + '>‹ Назад</button><button class="btn primary" data-a="rnext2">' + (st.l[i] ? 'Дальше ›' : 'Понял ›') + '</button></div>';
  }
  ACT.rprev = () => { UI.rpos = Math.max(0, UI.rpos - 1); UI.renderPage(); $('#page').scrollTop = 0; };
  ACT.rnext2 = () => { const st = Course.us(UI.openUnit); if (!st.l[UI.rpos]) { st.l[UI.rpos] = 1; Store.addXP(5); Store.day().lesson++; Store.save(); } UI.rpos++; UI.renderPage(); $('#page').scrollTop = 0; };
  ACT.lesson = el => { const u = UI.openUnit, k = u + el.dataset.v; UI.openLesson = UI.openLesson === k ? null : k; UI.refresh(); };
  ACT.lread = el => { const st = Course.us(UI.openUnit), i = +el.dataset.v; if (!st.l[i]) { st.l[i] = 1; Store.addXP(5); Store.day().lesson++; Store.save(); UI.toast('+5 ⭐ Урок прочитан'); } UI.refresh(); };
  ACT.mstep = el => { const k = 'm_' + UI.openUnit, s = S(); if (!s.recipes[k]) s.recipes[k] = []; const i = +el.dataset.v; s.recipes[k][i] = s.recipes[k][i] ? 0 : 1; Store.save(); UI.refresh(); };
  ACT.mdone = () => { const st = Course.us(UI.openUnit); if (st.m) return; st.m = true; Store.addXP(30); Store.day().mission++; const up = Store.save(); UI.toast('Миссия выполнена! +30 ⭐'); UI.refresh(); };

  /* ---------- ЗАНЯТИЕ (карточки по FSRS) ---------- */
  let sess = null;
  ACT.session = el => {
    const only = el && el.dataset && el.dataset.v;
    let due = Course.dueIds().slice(0, 60);
    if (only) due = due.filter(id => id.startsWith(only + '.'));
    const nlim = only ? Math.max(Course.newLeft(), 5) : Course.newLeft();
    const nw = Course.newIds(nlim, only || null);
    const q = shuffle(due).concat(nw);
    if (!q.length) {
      // нечего повторять — предлагаем потренироваться на выученных карточках
      UI.push(() => '<h1>На сегодня всё</h1><div class="card"><p>Новые карточки на сегодня закончились, и повторять пока нечего. Это нормально: мозгу нужны паузы между повторами.</p><p class="sub">Можно потренироваться в играх — они тоже идут в цель дня.</p></div><button class="btn primary" data-a="tab" data-v="games">К играм</button>');
      return;
    }
    sess = { q: q.map(id => ({ id, retry: false })), i: 0, ok: 0, n: 0, xp: 0, t0: 0, answered: false, only: only || null, seen: {} };
    UI.push(sessPage);
  };
  function sessPage() {
    if (!sess) return '';
    if (sess.i >= sess.q.length) return sessEnd();
    const it = sess.q[sess.i], cd = Course.byId(it.id), c = cd.c, isNew = !Store.cardState(it.id) && !sess.seen[it.id];
    if (!sess.opts || sess.optsFor !== sess.i) { sess.opts = shuffle([c.a].concat(c.w)); sess.optsFor = sess.i; sess.answered = false; sess.t0 = Date.now(); }
    const total = sess.q.length;
    return '<div class="row sb"><span class="chip">' + esc(U[cd.ui].title) + '</span><span class="sub mono">' + (sess.i + 1) + ' / ' + total + '</span></div><div class="prog mt">' + sess.q.map((x, i) => '<i class="' + (i < sess.i ? 'ok' : i === sess.i ? 'on' : '') + '"></i>').join('').slice(0, 4000) + '</div>' +
      (isNew ? '<span class="chip" style="color:var(--acc2)">новая карточка</span>' : it.retry ? '<span class="chip" style="color:var(--warn)">ещё раз</span>' : '') +
      '<div class="q">' + esc(c.q) + '</div>' + (c.d ? '<div class="mt" style="margin-bottom:14px">' + UI.play(c.d, 'Послушать пример') + '</div>' : '') +
      sess.opts.map((o, i) => '<button class="opt" data-a="sans" data-v="' + i + '">' + esc(o) + '</button>').join('') + '<div id="fb"></div>';
  }
  ACT.sans = el => {
    if (sess.answered) return; sess.answered = true;
    const it = sess.q[sess.i], cd = Course.byId(it.id), c = cd.c, idx = +el.dataset.v, ok = sess.opts[idx] === c.a;
    document.querySelectorAll('.opt').forEach((b, i) => { b.classList.add('dis'); if (sess.opts[i] === c.a) b.classList.add('good'); else if (i === idx) b.classList.add('wrong'); });
    const sec = (Date.now() - sess.t0) / 1000; const first = !sess.seen[it.id] && !it.retry; sess.seen[it.id] = 1;
    if (first) { const wasNew = !Store.cardState(it.id); Store.reviewCard(it.id, ok ? (sec < 6 ? 4 : 3) : 1); if (wasNew) { Store.day().newc = (Store.day().newc || 0) + 1; Store.save(); } }
    const r = Store.answer(ok, ok ? 3 : 0); sess.n++; if (ok) { sess.ok++; sess.xp += 3; }
    if (!ok) { const pos = Math.min(sess.q.length, sess.i + 4); sess.q.splice(pos, 0, { id: it.id, retry: true }); }
    if (c.d) setTimeout(() => A.demo(c.d), 250);
    $('#fb').innerHTML = '<div class="fb"><b class="' + (ok ? 'g' : 'r') + '">' + (ok ? 'Верно!' : 'Не совсем.') + '</b> ' + (ok ? '' : 'Правильно: <b>' + esc(c.a) + '</b>. ') + esc(c.e || '') + '</div><button class="btn primary mt" data-a="snext">Дальше</button>' + (r.goalNow ? '<div class="fb ok mt">🎯 Цель дня выполнена! +10 ⭐</div>' : '') + (r.streakUp ? '<div class="fb ok mt">🔥 День засчитан в серию</div>' : '');
    $('#page').scrollTo({ top: 99999, behavior: 'smooth' });
  };
  ACT.snext = () => { sess.i++; sess.opts = null; A.stop(); UI.renderPage(); $('#page').scrollTop = 0; };
  function sessEnd() {
    const acc = sess.n ? Math.round(sess.ok / sess.n * 100) : 0, nd = Course.dueIds().length;
    return '<h1>Готово</h1><div class="card center"><div class="big">' + acc + '%</div><div class="sub">точность · ' + sess.n + ' ответов · +' + sess.xp + ' ⭐</div></div>' +
      '<div class="card"><div class="sub">Серия: <b class="warn">' + S().streak.count + '</b> дн. · Сегодня: <b>' + Store.day().a + '/' + S().settings.goal + '</b></div><p class="sub" style="margin:8px 0 0">' + (acc >= 85 ? 'Отличный результат. Теперь самое полезное — применить: открой миссию темы и сделай руками.' : 'Ошибки — это нормально: карточка вернётся в нужный момент. Главное — вернуться завтра.') + '</p></div>' +
      '<button class="btn primary" data-a="closeall">Закончить</button><button class="btn mt" data-a="tab" data-v="games">Поиграть в игры</button>';
  }
  ACT.closeall = () => UI.closeAll();

  /* ---------- ЕЩЁ ---------- */
  UI.screens.more = function () {
    const s = S(), lv = Store.level(), all = Course.cards().length, seen = Course.cards().filter(x => Store.cardState(x.id)).length;
    let a = 0, c = 0; Object.values(s.days).forEach(d => { a += d.a; c += d.c; });
    const nxt = lv.to ? Math.round((s.xp - lv.from) / (lv.to - lv.from) * 100) : 100;
    return '<h1>Ещё</h1><div class="card"><div class="row sb"><div><div class="sub">Уровень</div><h3 style="font-size:24px">' + lv.name + '</h3></div><div class="warn" style="font-size:24px;font-weight:700">⭐ ' + s.xp + '</div></div><div class="bar mt"><i style="width:' + nxt + '%"></i></div><div class="sub small mt">' + (lv.to ? 'До следующего уровня: ' + (lv.to - s.xp) + ' ⭐' : 'Максимальный уровень') + '</div></div>' +
      '<div class="grid3"><div class="card center"><b style="font-size:24px">' + seen + '</b><div class="sub small">из ' + all + ' карточек</div></div><div class="card center"><b style="font-size:24px">' + (a ? Math.round(c / a * 100) : 0) + '%</b><div class="sub small">точность</div></div><div class="card center"><b style="font-size:24px">' + s.streak.best + '</b><div class="sub small">рекорд серии</div></div></div>' +
      '<div class="lbl">Разделы</div>' +
      [['secrets', 'Секреты Геса', 'Что он говорил о работе — по интервью'], ['glossary', 'Глоссарий', 'Все термины с пояснениями'], ['tips', 'Как работает мозг', 'Почему здесь всё устроено именно так'], ['settings', 'Настройки', 'Цели, повторения, напоминание, данные']].map(x => '<div class="card tap row sb" data-a="' + x[0] + '"><div><h3>' + x[1] + '</h3><div class="sub small">' + x[2] + '</div></div><span class="dim">›</span></div>').join('') +
      '<p class="sub small center mt">Michel · учебный проект. Материалы по Гесаффельштайну — пересказ интервью из сборника, не дословные цитаты. Названия синтезаторов и плагинов принадлежат их владельцам.</p>';
  };
  ACT.secrets = () => { UI.secIdx = UI.secIdx || 0; UI.secFlip = false; UI.push(secretsPage); };
  function secretsPage() {
    const L = window.SECRETS, i = UI.secIdx % L.length, x = L[i];
    S().secretsSeen[i] = 1; Store.save();
    return '<h1>Секреты Геса</h1><div class="sub">Метод, а не магия · ' + (i + 1) + ' из ' + L.length + '</div><div class="card glow flip mt" style="flex-direction:column"><h2 style="margin:0 0 12px">' + esc(x.t) + '</h2><p style="font-size:17px">' + esc(x.p) + '</p><div class="chip">' + esc(x.s) + '</div></div><div class="grid2"><button class="btn" data-a="secnav" data-v="-1">‹ Назад</button><button class="btn primary" data-a="secnav" data-v="1">Дальше ›</button></div><p class="sub small mt">Пересказ по сборнику интервью (Gesaffelstein Interviews). Кавычки не означают дословную цитату.</p>';
  }
  ACT.secnav = el => { const n = window.SECRETS.length; UI.secIdx = (UI.secIdx + +el.dataset.v + n) % n; UI.renderPage(); };
  ACT.glossary = () => { UI.gq = ''; UI.push(glossPage); };
  function gItem(x) { return '<div class="card" style="padding:12px 16px;margin-bottom:8px"><b>' + esc(x[0]) + '</b><div class="sub">' + esc(x[1]) + '</div>' + (x[2] ? '<div style="margin-top:6px;font-size:14.5px"><span class="acc">Простыми словами:</span> ' + esc(x[2]) + '</div><div style="font-size:14.5px"><span class="ok">Зачем:</span> ' + esc(x[3]) + '</div>' : '') + '</div>'; }
  function glossPage() {
    const q = (UI.gq || '').toLowerCase();
    const L = window.GLOSSARY.filter(x => !q || x[0].toLowerCase().includes(q) || x[1].toLowerCase().includes(q));
    return '<h1>Глоссарий</h1><input type="search" id="gq" placeholder="Поиск термина" value="' + esc(UI.gq || '') + '" class="mt">' + '<div id="gl" class="mt">' + L.map(x => gItem(x)).join('') + '</div>';
  }
  document.addEventListener('input', e => { if (e.target.id === 'gq') { UI.gq = e.target.value; const q = UI.gq.toLowerCase(); $('#gl').innerHTML = window.GLOSSARY.filter(x => !q || x[0].toLowerCase().includes(q) || x[1].toLowerCase().includes(q)).map(x => gItem(x)).join(''); } });
  ACT.tips = () => UI.push(() => '<h1>Мозг</h1><div class="sub" style="margin-bottom:12px">Почему приложение устроено так</div>' + window.TIPS.map(t => '<div class="card"><h3>' + esc(t[0]) + '</h3><p class="sub" style="margin:6px 0 0">' + esc(t[1]) + '</p></div>').join(''));

  /* ---------- НАСТРОЙКИ ---------- */
  function seg(key, vals, labels, cur) { return '<div class="pills">' + vals.map((v, i) => '<button class="pill ' + (String(cur) === String(v) ? 'on' : '') + '" data-a="set" data-k="' + key + '" data-v="' + v + '">' + labels[i] + '</button>').join('') + '</div>'; }
  ACT.settings = () => UI.push(settingsPage);
  function settingsPage() {
    const s = S().settings;
    return '<h1>Настройки</h1>' +
      '<div class="lbl">Новых карточек в день</div>' + seg('newPerDay', [5, 8, 12, 15], [5, 8, 12, 15], s.newPerDay) +
      '<div class="lbl">Цель на день (ответов)</div>' + seg('goal', [20, 30, 50, 80], [20, 30, 50, 80], s.goal) +
      '<div class="lbl">Целевая точность памяти</div>' + seg('retention', [0.85, 0.9, 0.95], ['85%', '90%', '95%'], s.retention) + '<div class="sub small mt">Выше — повторы чаще, но запоминание надёжнее (параметр FSRS).</div>' +
      '<div class="lbl">Громкость</div><input type="range" min="0.2" max="1" step="0.05" value="' + s.volume + '" data-a="vol" id="vol">' +
      '<div class="lbl">Сигнал привычки («если — то»)</div><input type="text" id="cue" placeholder="Например: после кофе открываю Michel" value="' + esc(s.cue) + '"><div class="sub small mt">Привязка к уже существующей привычке повышает шанс, что ты вернёшься.</div>' +
      '<div class="lbl">Напоминание</div>' + seg('reminder', [0, 1], ['Выкл', 'Вкл'], s.reminder ? 1 : 0) + (s.reminder ? '<div class="row mt"><div class="sub">Время</div><input type="time" id="rtime" value="' + s.remindTime + '" style="background:rgba(255,255,255,.06);border:1px solid var(--line);border-radius:14px;padding:10px;color:#fff;font-size:17px"></div>' : '') +
      '<div class="sub small mt">Придёт в выбранное время, если цель дня ещё не выполнена. Время может сдвигаться на несколько минут.</div>' +
      '<div class="lbl">Темы</div>' + seg('unlockAll', [0, 1], ['По порядку', 'Открыть все'], s.unlockAll ? 1 : 0) +
      '<div class="lbl">Версия</div><div class="card"><div class="row sb"><span>Michel 1.3.0</span><span class="dim small">иконка: нота-M · нотная грамота ✓</span></div></div>' + '<div class="lbl">Данные</div><div class="grid2"><button class="btn" data-a="export">Экспорт</button><button class="btn" data-a="import">Импорт</button></div><div id="io"></div>' +
      '<button class="btn danger mt" data-a="reset">' + (UI.resetArm ? 'Нажми ещё раз, чтобы сбросить' : 'Сбросить прогресс') + '</button>';
  }
  ACT.set = el => {
    const k = el.dataset.k, v = el.dataset.v, s = S().settings;
    s[k] = (k === 'reminder' || k === 'unlockAll') ? v === '1' : parseFloat(v); Store.save();
    if (k === 'reminder') UI.applyReminder(true);
    UI.renderPage();
  };
  document.addEventListener('input', e => {
    if (e.target.id === 'vol') { S().settings.volume = +e.target.value; A.setVolume(+e.target.value); Store.save(); }
    if (e.target.id === 'cue') { S().settings.cue = e.target.value; Store.save(); }
  });
  document.addEventListener('change', e => { if (e.target.id === 'rtime') { S().settings.remindTime = e.target.value || '20:00'; Store.save(); UI.applyReminder(true); } });
  ACT.export = () => { $('#io').innerHTML = '<textarea id="iot" readonly class="mt" style="min-height:90px"></textarea><button class="btn sm mt" data-a="copy">Копировать</button>'; $('#iot').value = Store.exportData(); $('#iot').select(); };
  ACT.copy = () => { const t = $('#iot'); t.select(); try { navigator.clipboard.writeText(t.value); } catch (e) { document.execCommand && document.execCommand('copy'); } UI.toast('Скопировано'); };
  ACT.import = () => { $('#io').innerHTML = '<textarea id="iot" class="mt" placeholder="Вставь сюда экспортированные данные" style="min-height:90px"></textarea><button class="btn sm primary mt" data-a="doimport">Загрузить</button>'; };
  ACT.doimport = () => { try { Store.importData($('#iot').value); UI.toast('Прогресс загружен'); UI.closeAll(); } catch (e) { UI.toast('Не удалось прочитать данные'); } };
  ACT.reset = () => { if (!UI.resetArm) { UI.resetArm = true; UI.renderPage(); setTimeout(() => { UI.resetArm = false; }, 4000); return; } UI.resetArm = false; Store.reset(); UI.closeAll(); UI.toast('Прогресс сброшен'); UI.onboard && UI.onboard(); };

  UI.applyReminder = async function (ask) {
    const LN = window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.LocalNotifications; const s = S().settings;
    if (!LN) { if (ask && s.reminder) UI.toast('Напоминания работают в установленном приложении'); return; }
    try {
      await LN.cancel({ notifications: [{ id: 1 }] });
      if (!s.reminder) return;
      const p = await LN.requestPermissions(); if (p.display !== 'granted') { UI.toast('Разреши уведомления в настройках Android'); return; }
      const [h, m] = (s.remindTime || '20:00').split(':').map(Number), n = new Date(); let at = new Date(n.getFullYear(), n.getMonth(), n.getDate(), h, m, 0);
      if (at <= n || Store.day().a >= s.goal) at = new Date(at.getTime() + 86400000);
      await LN.schedule({ notifications: [{ id: 1, title: 'Michel', body: s.cue || 'Время послушать, покрутить ручки и закрепить слух', schedule: { at, every: 'day', allowWhileIdle: true } }] });
    } catch (e) { }
  };
})();
