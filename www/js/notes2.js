/* Michel — «Читать ноты с нуля»: тренажёры чтения (назови ноту, найди на клавиатуре, длительности,
   тональности, сыграй написанное). Теория — в теме «Нотная грамота с нуля» (notes.js). */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const LET = 'CDEFGAB', RU = { C: 'до', D: 'ре', E: 'ми', F: 'фа', G: 'соль', A: 'ля', B: 'си' };
  const rnd = n => Math.floor(Math.random() * n), pickOf = a => a[rnd(a.length)];
  const cfg = { clef: 'g', ext: false, acc: false };
  let G = null, lt = null, streak = 0, pending = null;

  const RANGES = { g: [['E', 4], ['G', 5]], ge: [['C', 4], ['A', 5]], f: [['G', 2], ['B', 3]], fe: [['F', 2], ['C', 4]] };
  function rndNote(clef) {
    const r = RANGES[clef + (cfg.ext ? 'e' : '')], lo = NT.dnum(r[0][0], r[0][1]), hi = NT.dnum(r[1][0], r[1][1]), d = lo + rnd(hi - lo + 1);
    return { L: LET[d % 7], o: Math.floor(d / 7) };
  }
  function withAcc(n) {
    let alt = 0;
    if (cfg.acc && Math.random() < 0.5) {
      const ok = [];
      if (!'EB'.includes(n.L)) ok.push(1);
      if (!'CF'.includes(n.L)) ok.push(-1);
      alt = pickOf(ok);
    }
    return Object.assign({ alt }, n, { alt });
  }
  const accCh = a => (a === 1 ? '#' : a === -1 ? 'b' : '');
  const keyStr = n => n.L + accCh(n.alt) + n.o;
  const midiN = n => NT.midiOf(n.L, n.o, n.alt || 0);
  const nameN = n => NT.ruName(n.L, n.alt || 0) + ' (' + n.L + accCh(n.alt) + n.o + ')';
  const pickClef = () => (cfg.clef === 'both' ? pickOf(['g', 'f']) : cfg.clef);
  const staff = (clef, items, extra) => NT.render(Object.assign({ staves: [{ clef, items }], minW: 14, maxW: 440 }, extra || {})).svg;

  const vo = (m, t, d, v) => A.voice({ midi: m, dur: d || 0.5, wave: 'triangle', o2: 0.5, wave2: 'sawtooth', det: 4, cut: 3200, res: 1, fenv: 1, fd: 0.2, vol: v || 0.3, a: 0.004, d: 0.3, s: 0.35, r: 0.3 }, t, A.out());
  const sound = m => { A.init(); vo(m, A.now() + 0.01, 0.7, 0.3); };

  /* ---------- клавиатура: 2 октавы от C ---------- */
  function keys(base) {
    const WH = [0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23], BL = [1, 3, 6, 8, 10, 13, 15, 18, 20, 22];
    let h = '<div class="ntkeys tkeys" id="ntkeys" data-base="' + base + '">';
    WH.forEach(o => { h += '<div class="tk" data-o="' + o + '"><span>' + (o % 12 === 0 ? 'C' + (Math.floor((base + o) / 12) - 1) : '') + '</span></div>'; });
    BL.forEach(o => { h += '<div class="tk blk" data-o="' + o + '" style="left:' + ((WH.indexOf(o - 1) + 1) * 100 / 14 - 2.4) + '%"></div>'; });
    return h + '</div>';
  }
  const kEl = m => { const k = $('#ntkeys'); if (!k) return null; return k.querySelector('.tk[data-o="' + (m - (+k.dataset.base)) + '"]'); };
  const flash = (m, c, ms) => { const e = kEl(m); if (e) { e.classList.add(c); setTimeout(() => e.classList.remove(c), ms || 700); } };
  const baseFor = clef => (clef === 'f' ? 36 : 60);   // C2 или C4

  /* ---------- очередь ошибок: промах возвращается через 10 минут, 1 день, 3 дня ---------- */
  const STEP = [10 * 60000, 86400000, 3 * 86400000];
  const missL = () => { const S = Store.S; return S.ntMiss || (S.ntMiss = []); };
  const qKey = q => JSON.stringify(q);
  function addMiss(q) {
    const L = missL(), k = qKey(q); let m = L.find(x => x.k === k);
    if (!m) { m = { k, q }; L.push(m); if (L.length > 150) L.shift(); }
    m.box = 0; m.due = Date.now() + STEP[0]; Store.save();
  }
  function passMiss(k) {
    const L = missL(), m = L.find(x => x.k === k); if (!m) return;
    m.box = (m.box || 0) + 1;
    if (m.box >= 3) L.splice(L.indexOf(m), 1); else m.due = Date.now() + STEP[m.box];
    Store.save();
  }
  const dueMiss = () => missL().filter(m => m.due <= Date.now());

  /* ---------- Тропа чтения: ноты вводятся порциями, дальше — только после освоения (9 из 10) ---------- */
  const PATH = {
    g: [
      { t: 'Пять нот от «до»', nw: ['C4', 'D4', 'E4', 'F4', 'G4'], tip: 'Две опоры: «соль» (G4) — на ней завит ключ; «до» (C4) — на короткой линейке под станом. Остальное — шаги от них.' },
      { t: 'Ещё три вверх', nw: ['A4', 'B4', 'C5'], tip: '«Ля» — промежуток над солью; «си» — третья линия; «до» второй октавы — третий промежуток.' },
      { t: 'Весь стан', nw: ['D5', 'E5', 'F5'], tip: 'Линии снизу: ми, соль, си, ре, фа. Промежутки: фа, ля, до, ми.' },
      { t: 'Над станом', nw: ['G5', 'A5'], tip: '«Соль» — прямо над пятой линией, «ля» — на первой добавочной линейке над станом.' },
      { t: 'Диезы и бемоли', acc: true, nw: ['F#4', 'Bb4', 'C#5'], tip: 'Знак перед нотой сдвигает её на полутон (чёрная клавиша). Теперь называй букву и знак.' }
    ],
    f: [
      { t: 'Пять нот от «фа»', nw: ['C3', 'D3', 'E3', 'F3', 'G3'], tip: 'Опора — «фа» (F3): линия между двумя точками ключа. «Соль» (G3) — четвёртый промежуток.' },
      { t: 'Ещё три вверх', nw: ['A3', 'B3', 'C4'], tip: '«Ля» — верхняя линия; «до» первой октавы — на добавочной линейке над станом.' },
      { t: 'Нижние линии', nw: ['G2', 'A2', 'B2'], tip: '«Соль» — самая нижняя линия, «ля» — промежуток над ней, «си» — вторая линия.' },
      { t: 'Под станом', nw: ['F2', 'E2', 'D2'], tip: '«Фа» — промежуток под нижней линией, «ми» — на добавочной линейке под станом.' },
      { t: 'Диезы и бемоли', acc: true, nw: ['F#3', 'Bb2', 'C#3'], tip: 'Знак перед нотой сдвигает её на полутон. Называй букву и знак.' }
    ]
  };
  const PS = () => { const S = Store.S; if (!S.ntPath) S.ntPath = { g: 1, f: 1, w: { g: [], f: [] }, intro: { g: 0, f: 0 } }; return S.ntPath; };
  const pl = (n, a) => (n % 10 === 1 && n % 100 !== 11 ? a[0] : n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 10 || n % 100 >= 20) ? a[1] : a[2]);
  const parseNn = s => { const m = /^([A-G])(#|b)?(\d)$/.exec(s); return { L: m[1], alt: m[2] === '#' ? 1 : m[2] === 'b' ? -1 : 0, o: +m[3] }; };
  const lvOf = c => Math.min(PS()[c], PATH[c].length);

  /* «как найти»: считаем шагами от ближайшего ориентира */
  const LM = { g: [['C', 4], ['G', 4], ['C', 5], ['G', 5]], f: [['G', 2], ['F', 3], ['C', 3], ['C', 4]] };
  function howTo(n, clef) {
    const dn = NT.dnum(n.L, n.o); let best = null;
    LM[clef].forEach(l => { const d = dn - NT.dnum(l[0], l[1]); if (!best || Math.abs(d) < Math.abs(best.d)) best = { d, l }; });
    const lmName = RU[best.l[0]] + ' (' + best.l[0] + best.l[1] + ')';
    let t = best.d === 0 ? 'Это сама опорная нота — «' + lmName + '».' : 'Считай от опоры «' + lmName + '»: ' + Math.abs(best.d) + ' ' + pl(Math.abs(best.d), ['шаг', 'шага', 'шагов']) + ' ' + (best.d > 0 ? 'вверх' : 'вниз') + ' (каждая линия и каждый промежуток — один шаг).';
    if (n.alt) t += ' Знак перед нотой: ' + (n.alt > 0 ? '♯ — на полутон выше' : '♭ — на полутон ниже') + '.';
    return t;
  }

  /* ---------- общие ---------- */
  const box = h => { const e = $('#ntg'); if (e) e.innerHTML = h; };
  function reward(ok, xp) {
    const r = Store.answer(ok); if (ok) Store.addXP(xp || 1); Store.save();
    if (G && G.q) { if (!ok) addMiss(G.q); else if (G.rev) passMiss(G.rev); }
    if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!');
    streak = ok ? streak + 1 : 0;
  }
  const next = id => '<button class="chip on" data-a="ntg" data-v="' + (G && G.rev ? 'rev' : G && G.path ? 'path:' + G.path : id) + '">Дальше ›</button> <button class="chip" data-a="ntend">Меню</button>';
  const okTxt = t => '<b style="color:#8be28b">✓ Верно!</b> ' + t + (streak > 1 ? ' <span class="dim">· подряд: ' + streak + '</span>' : '');
  const badTxt = t => '<b style="color:#ff6b5e">' + t + '</b>';

  function page() {
    return '<h1>Читать ноты</h1><div class="sub">Тренажёры чтения с листа. Теория с нуля — в теме «Нотная грамота» на вкладке «Путь».</div>' +
      '<button class="btn cold mt" data-a="ntcourse">📖 Открыть курс «Нотная грамота с нуля»</button>' +
      '<div class="card mt" id="ntg"></div><div class="card mt" id="ntcfg"></div><div style="height:30px"></div>';
  }
  function cfgBox() {
    const ch = (k, v, t) => '<button class="chip ' + (cfg[k] === v ? 'on' : '') + '" data-a="ntcfg" data-v="' + k + ':' + v + '">' + t + '</button>';
    const e = $('#ntcfg'); if (!e) return;
    e.innerHTML = '<div class="lbl" style="margin-top:0">Настройки свободных игр</div><div class="sub small">Ключ</div><div class="chips" style="margin-top:6px">' + ch('clef', 'g', 'Скрипичный') + ch('clef', 'f', 'Басовый') + ch('clef', 'both', 'Оба') + '</div>' +
      '<div class="sub small" style="margin-top:10px">Диапазон</div><div class="chips" style="margin-top:6px">' + ch('ext', false, 'Основной (линии+промежутки)') + ch('ext', true, 'Шире (добавочные)') + '</div>' +
      '<div class="sub small" style="margin-top:10px">Знаки</div><div class="chips" style="margin-top:6px">' + ch('acc', false, 'Без знаков') + ch('acc', true, 'С диезами и бемолями') + '</div>';
  }
  function menu() {
    G = null;
    const due = dueMiss().length, all = missL().length;
    const rev = all ? '<div class="chips" style="margin-top:0;margin-bottom:10px">' + (due ? '<button class="chip on" data-a="ntg" data-v="rev">🔁 Повторить ошибки (' + due + ')</button>' : '<span class="sub small">🔁 Ошибки в очереди: ' + all + ' — вернутся позже (через 10 минут, день, 3 дня)</span>') + '</div>' : '';
    const prow = c => { const P = PS(), len = PATH[c].length, done = P[c] > len, lv = lvOf(c), w = P.w[c], ok = w.reduce((a, b) => a + b, 0);
      return '<div class="card tap" style="margin:8px 0" data-a="ntg" data-v="path:' + c + '"><div class="row sb"><div><b>' + (c === 'g' ? 'Скрипичный ключ' : 'Басовый ключ') + '</b><div class="sub small">' + (done ? 'Пройдено ✓ — можно повторять' : 'Уровень ' + lv + ' из ' + len + ' · ' + PATH[c][lv - 1].t) + '</div>' + (done ? '' : '<div class="sub small">Сейчас: ' + ok + ' из ' + w.length + ' верно в серии (нужно 9 из 10)</div>') + '</div><div class="chip on">' + (P.intro[c] < lv || w.length === 0 && lv === 1 && !P.intro[c] ? 'Начать' : 'Дальше') + ' ›</div></div></div>'; };
    box('<div class="lbl" style="margin-top:0">🎯 Тропа чтения (по шагам)</div><div class="sub small">Ноты вводятся порциями. Следующий уровень откроется, когда в 9 из 10 ответов ты не ошибёшься.</div>' + prow('g') + prow('f') + '<div class="lbl">Свободные игры</div>' + rev + '<div class="lbl" style="display:none">Игры</div><div class="chips" style="margin-top:0"><button class="chip on" data-a="ntg" data-v="name">Назови ноту</button><button class="chip on" data-a="ntg" data-v="key">Найди на клавиатуре</button><button class="chip on" data-a="ntg" data-v="dur">Длительности</button><button class="chip on" data-a="ntg" data-v="sig">Тональности</button><button class="chip on" data-a="ntg" data-v="ear">Слух → ноты</button><button class="chip on" data-a="ntg" data-v="chord">Аккорд на нотах</button><button class="chip on" data-a="ntg" data-v="seq">Сыграй написанное</button></div><div class="sub small" style="margin-top:8px">За верные ответы идут очки и цель дня. Начни с «Назови ноту» в скрипичном ключе без знаков.</div>');
  }

  /* ---------- 1. Назови ноту ---------- */
  const qNote = (t, n, clef) => ({ t, L: n.L, o: n.o, alt: n.alt || 0, clef });
  function gName(q) {
    const clef = q ? q.clef : pickClef(), n = q ? { L: q.L, o: q.o, alt: q.alt } : withAcc(rndNote(clef)), need = cfg.acc || !!n.alt;
    G = { t: 'name', n, clef, acc: 0, done: 0, need, q: qNote('name', n, clef) };
    const accRow = need ? '<div class="sub small">Знак:</div><div class="ntbtns s2" id="ntacc"><button class="chip on" data-a="ntacc" data-v="0">без знака</button><button class="chip" data-a="ntacc" data-v="1">♯ диез</button><button class="chip" data-a="ntacc" data-v="-1">♭ бемоль</button></div>' : '';
    box('<b>Какая это нота?</b><div class="ntq"><div class="ntfig">' + staff(clef, [{ sp: 2 }, { k: keyStr(n), d: 'w' }, { sp: 2 }]) + '</div></div>' + accRow +
      '<div class="ntbtns s7">' + LET.split('').map(l => '<button class="chip" data-a="ntname" data-v="' + l + '">' + RU[l] + '<small>' + l + '</small></button>').join('') + '</div>' +
      '<div class="chips" style="margin-top:0"><button class="chip" data-a="nthear">🔊 Послушать</button><button class="chip" data-a="ntend">Выйти</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
  }
  ACT.ntacc = el => { if (!G || G.t !== 'name') return; G.acc = +el.dataset.v; document.querySelectorAll('#ntacc .chip').forEach(b => b.classList.toggle('on', b === el)); };
  ACT.ntname = el => {
    if (!G || G.t !== 'name' || G.done) return; G.done = 1;
    const ok = el.dataset.v === G.n.L && (G.need ? G.acc === (G.n.alt || 0) : true);
    sound(midiN(G.n)); reward(ok, 1);
    let h = ok ? okTxt(esc(nameN(G.n))) : badTxt('Это ' + esc(nameN(G.n)));
    if (!ok) {
      h += '<div class="sub small" style="margin-top:6px">' + esc(howTo(G.n, G.clef)) + '</div>';
      const fg = document.querySelector('#ntg .ntfig'); if (fg) fg.innerHTML = staff(G.clef, [{ sp: 2 }, { k: keyStr(G.n), d: 'w', col: 'ok', lab: [RU[G.n.L] + (G.n.alt ? (G.n.alt > 0 ? '♯' : '♭') : ''), G.n.L + accCh(G.n.alt) + G.n.o] }, { sp: 2 }]);
    }
    if (G.path) h += pathStat(G.path, ok);
    $('#ntres').innerHTML = h + '<div style="margin-top:8px">' + next('name') + '</div>';
  };
  const pathStat = (c, ok) => pathStep(c, ok);
  ACT.nthear = () => { if (!G) return; if (G.n) sound(midiN(G.n)); else if (G.c) { A.init(); const t0 = A.now() + 0.02; G.c.ns.forEach(n => vo(midiN(n), t0, 1.2, 0.2)); } };

  /* ---------- Тропа: выбор ноты и вводный экран ---------- */
  let lastP = '';
  function pickPath(c) {
    const lv = lvOf(c), L = PATH[c][lv - 1], upto = L.acc ? PATH[c].length - 1 : lv;
    let pool = []; for (let i = 0; i < upto; i++) pool = pool.concat(PATH[c][i].nw);
    const fresh = L.acc ? [] : L.nw;
    let s2, tries = 0;
    do { s2 = (fresh.length && Math.random() < 0.5) ? pickOf(fresh) : pickOf(pool); tries++; } while (s2 === lastP && tries < 5);
    lastP = s2; const n = parseNn(s2);
    if (L.acc) { const ok = []; if (!'EB'.includes(n.L)) ok.push(1); if (!'CF'.includes(n.L)) ok.push(-1); if (Math.random() < 0.6 && ok.length) n.alt = pickOf(ok); }
    return n;
  }
  function pathIntro(c) {
    const P = PS(), lv = lvOf(c), L = PATH[c][lv - 1];
    const items = [{ sp: 1 }].concat(L.nw.map(k => ({ k, d: 'q', lab: [RU[k[0]] + (k[1] === '#' ? '♯' : k[1] === 'b' ? '♭' : ''), k] })), [{ sp: 1 }]);
    G = { t: 'intro', c };
    box('<b>Уровень ' + lv + ' из ' + PATH[c].length + ': ' + L.t + '</b><div class="sub small" style="margin-top:4px">' + (c === 'g' ? 'Скрипичный ключ' : 'Басовый ключ') + '</div><div class="ntq"><div class="ntfig">' + staff(c, items, { maxW: 440 }) + '<div class="cap">' + (L.acc ? 'Примеры нот со знаками' : 'Новые ноты этого уровня') + '</div></div></div><p style="margin:6px 0">' + L.tip + '</p>' +
      '<div class="chips"><button class="chip on" data-a="ntpathgo" data-v="' + c + '">Понятно, поехали ›</button><button class="chip" data-a="ntend">Назад</button></div>');
  }
  ACT.ntpathgo = el => { const P = PS(), c = el.dataset.v; P.intro[c] = lvOf(c); Store.save(); gPath(c); };
  function gPath(c) {
    const P = PS(); if (P.intro[c] < lvOf(c)) { pathIntro(c); return; }
    const n = pickPath(c); gName({ t: 'name', L: n.L, o: n.o, alt: n.alt, clef: c }); G.path = c;
    const sub = document.querySelector('#ntg b'); if (sub) sub.innerHTML = 'Ур. ' + lvOf(c) + ' · ' + sub.innerHTML;
  }
  function pathStep(c, ok) {
    const P = PS(), w = P.w[c], len = PATH[c].length; w.push(ok ? 1 : 0); while (w.length > 10) w.shift();
    const sum = w.reduce((a, b) => a + b, 0); let up = '';
    if (w.length === 10 && sum >= 9) {
      if (P[c] <= len) { P[c]++; P.w[c] = []; up = P[c] > len ? '<div style="margin-top:6px"><b style="color:#8be28b">🏆 Тропа пройдена!</b> Ты читаешь все ноты этого ключа.</div>' : '<div style="margin-top:6px"><b style="color:#8be28b">⬆ Новый уровень!</b> Дальше — «' + PATH[c][lvOf(c) - 1].t + '».</div>'; }
    }
    Store.save();
    return up || '<div class="sub small" style="margin-top:6px">В серии: ' + sum + ' из ' + w.length + ' верно (для уровня нужно 9 из 10)</div>';
  }

  /* ---------- 2. Найди на клавиатуре ---------- */
  function gKey(q) {
    const clef = q ? q.clef : pickClef(), n = q ? { L: q.L, o: q.o, alt: q.alt } : withAcc(rndNote(clef));
    G = { t: 'key', n, clef, done: 0, q: qNote('key', n, clef) };
    box('<b>Найди эту ноту на клавиатуре</b><div class="ntq"><div class="ntfig">' + staff(clef, [{ sp: 2 }, { k: keyStr(n), d: 'w' }, { sp: 2 }]) + '</div></div>' + keys(baseFor(clef)) +
      '<div class="chips"><button class="chip" data-a="ntend">Выйти</button> <button class="chip" data-a="nthint">💡 Подсказка</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
  }
  ACT.nthint = () => { if (G && G.n) { const m = midiN(G.n), k = kEl(m); if (k) { k.classList.add('want'); setTimeout(() => k.classList.remove('want'), 1400); } } };

  /* ---------- 3. Длительности ---------- */
  const DUR = [['w', 0, 4, 'целая'], ['h', 0, 2, 'половинная'], ['q', 0, 1, 'четвертная'], ['e', 0, 0.5, 'восьмая'], ['s', 0, 0.25, 'шестнадцатая'], ['h', 1, 3, 'половинная с точкой'], ['q', 1, 1.5, 'четвертная с точкой']];
  const bt = v => ({ 4: '4', 3: '3', 2: '2', 1.5: '1½', 1: '1', 0.5: '½', 0.25: '¼' }[v]);
  function gDur(q) {
    const rest = q ? q.rest : Math.random() < 0.3, di = q ? q.di : rnd(DUR.length), d = DUR[di], n = q ? { L: q.L, o: q.o } : rndNote('g');
    G = { t: 'dur', d, rest, done: 0, q: { t: 'dur', di, rest, L: n.L, o: n.o } };
    const it = rest ? { r: 1, d: d[0], dot: d[1] } : { k: keyStr(Object.assign({ alt: 0 }, n)), d: d[0], dot: d[1] };
    let opts = [d[2]]; DUR.map(x => x[2]).sort(() => Math.random() - 0.5).forEach(v => { if (opts.length < 4 && !opts.includes(v)) opts.push(v); });
    opts = opts.sort((a, b) => b - a);
    box('<b>Сколько долей ' + (rest ? 'длится эта пауза' : 'звучит эта нота') + '?</b><div class="sub small">Доля = четвертная нота.</div><div class="ntq"><div class="ntfig">' + staff('g', [{ sp: 2 }, it, { sp: 2 }]) + '</div></div>' +
      '<div class="ntbtns">' + opts.map(v => '<button class="chip" data-a="ntdur" data-v="' + v + '">' + bt(v) + '</button>').join('') + '</div><div class="chips" style="margin-top:0"><button class="chip" data-a="ntend">Выйти</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
  }
  ACT.ntdur = el => {
    if (!G || G.t !== 'dur' || G.done) return; G.done = 1;
    const ok = +el.dataset.v === G.d[2]; reward(ok, 1);
    $('#ntres').innerHTML = (ok ? okTxt('') : badTxt('Нет: это ' + (G.rest ? 'пауза ' : '') + G.d[3] + ' — ' + bt(G.d[2]) + ' ' + (G.d[2] === 1 ? 'доля' : 'долей'))) + '<div style="margin-top:8px">' + next('dur') + '</div>';
  };

  /* ---------- 4. Тональности ---------- */
  const KS = { 0: 'C мажор / Am', 1: 'G мажор / Em', 2: 'D мажор / Bm', 3: 'A мажор / F#m', 4: 'E мажор / C#m', 5: 'B мажор / G#m', '-1': 'F мажор / Dm', '-2': 'Bb мажор / Gm', '-3': 'Eb мажор / Cm', '-4': 'Ab мажор / Fm' };
  function gSig(q) {
    const keysL = Object.keys(KS), ks = q ? q.ks : +pickOf(keysL), clef = q ? q.clef : pickClef();
    let opts = [ks]; keysL.slice().sort(() => Math.random() - 0.5).forEach(k => { if (opts.length < 4 && !opts.includes(+k)) opts.push(+k); }); opts = opts.sort(() => Math.random() - 0.5);
    G = { t: 'sig', ks, done: 0, q: { t: 'sig', ks, clef } };
    box('<b>Какая это тональность?</b><div class="sub small">Посмотри, сколько знаков и диезы это или бемоли. Порядок диезов: фа, до, соль, ре, ля, ми, си.</div><div class="ntq"><div class="ntfig">' + staff(clef, [{ sp: 8 }], { key: ks, minW: 16 }) + '</div></div>' +
      '<div class="ntbtns s2" style="grid-template-columns:1fr 1fr">' + opts.map(k => '<button class="chip" data-a="ntsig" data-v="' + k + '">' + KS[k] + '</button>').join('') + '</div><div class="chips" style="margin-top:0"><button class="chip" data-a="ntend">Выйти</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
  }
  ACT.ntsig = el => {
    if (!G || G.t !== 'sig' || G.done) return; G.done = 1;
    const ok = +el.dataset.v === G.ks; reward(ok, 2);
    const n = Math.abs(G.ks), what = G.ks === 0 ? 'нет знаков' : n + (G.ks > 0 ? ' диез' : ' бемол') + (n > 1 && n < 5 ? 'а' : n >= 5 ? 'ов' : '');
    $('#ntres').innerHTML = (ok ? okTxt(KS[G.ks]) : badTxt('Это ' + KS[G.ks] + ' (' + what + ')')) + '<div style="margin-top:8px">' + next('sig') + '</div>';
  };

  /* ---------- 5. Сыграй написанное ---------- */
  function gSeq(n) {
    n = Math.max(3, Math.min(8, n || 3));
    const clef = pickClef(), r = RANGES[clef + (cfg.ext ? 'e' : '')], lo = NT.dnum(r[0][0], r[0][1]), hi = NT.dnum(r[1][0], r[1][1]);
    let d = lo + rnd(hi - lo + 1); const seq = [];
    for (let i = 0; i < n; i++) { seq.push({ L: LET[d % 7], o: Math.floor(d / 7), alt: 0 }); d = Math.max(lo, Math.min(hi, d + pickOf([-2, -1, -1, 1, 1, 2]))); }
    G = { t: 'seq', clef, seq, n, pos: 0, done: 0 };
    drawSeq();
  }
  function drawSeq() {
    const items = G.seq.map((x, i) => ({ k: keyStr(x), d: 'q', col: i < G.pos ? 'ok' : (i === G.pos ? 'hl' : '') }));
    box('<b>Сыграй ноты по порядку слева направо</b><div class="sub small">' + G.pos + ' из ' + G.n + '</div><div class="ntq"><div class="ntfig">' + staff(G.clef, items, { maxW: 440 }) + '</div></div>' + keys(baseFor(G.clef)) +
      '<div class="chips"><button class="chip" data-a="ntend">Выйти</button> <button class="chip" data-a="nthintseq">💡 Подсказка</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
  }
  ACT.nthintseq = () => { if (G && G.t === 'seq' && G.pos < G.n) { const k = kEl(midiN(G.seq[G.pos])); if (k) { k.classList.add('want'); setTimeout(() => k.classList.remove('want'), 1400); } } };

  /* ---------- 6. Аккорд на нотах ---------- */
  function mkChord() {
    for (let tries = 0; tries < 60; tries++) {
      const L = pickOf(LET), minor = Math.random() < 0.5; let ra = 0;
      if (cfg.acc && Math.random() < 0.45) ra = pickOf([1, -1]);
      if ((ra === 1 && 'EB'.includes(L)) || (ra === -1 && 'CF'.includes(L))) continue;
      const iv = minor ? [0, 3, 7] : [0, 4, 7], li = LET.indexOf(L), ns = []; let okc = true;
      for (let k = 0; k < 3; k++) {
        const idx = li + 2 * k, Ln = LET[idx % 7], on = 4 + Math.floor(idx / 7), alt = NT.midiOf(L, 4, ra) + iv[k] - NT.midiOf(Ln, on, 0);
        if (Math.abs(alt) > 1) { okc = false; break; } ns.push({ L: Ln, o: on, alt });
      }
      if (okc) return { ns, name: L + accCh(ra) + (minor ? 'm' : ''), ru: NT.ruName(L, ra) + (minor ? ' минор' : ' мажор') };
    }
    return { ns: [{ L: 'C', o: 4, alt: 0 }, { L: 'E', o: 4, alt: 0 }, { L: 'G', o: 4, alt: 0 }], name: 'C', ru: 'до мажор' };
  }
  function gChord(q) {
    const c = q ? { ns: q.ns, name: q.name, ru: q.ru } : mkChord(), opts = [c.name]; let guard = 0;
    while (opts.length < 4 && guard++ < 80) { const x = mkChord().name; if (!opts.includes(x)) opts.push(x); }
    opts.sort(() => Math.random() - 0.5); G = { t: 'chord', c, done: 0, q: { t: 'chord', ns: c.ns, name: c.name, ru: c.ru } };
    box('<b>Какой это аккорд?</b><div class="sub small">Три ноты «через одну». Корень — нижняя нота; если средняя на полутон ниже обычного — это минор (m).</div><div class="ntq"><div class="ntfig">' + staff('g', [{ sp: 2 }, { k: c.ns.map(keyStr), d: 'w' }, { sp: 2 }]) + '</div></div>' +
      '<div class="ntbtns">' + opts.map(o => '<button class="chip" data-a="ntchord" data-v="' + o + '">' + o + '</button>').join('') + '</div><div class="chips" style="margin-top:0"><button class="chip" data-a="nthear">🔊 Послушать</button><button class="chip" data-a="ntend">Выйти</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
  }
  ACT.ntchord = el => {
    if (!G || G.t !== 'chord' || G.done) return; G.done = 1;
    const ok = el.dataset.v === G.c.name; reward(ok, 2); A.init(); const t0 = A.now() + 0.02; G.c.ns.forEach(n => vo(midiN(n), t0, 1.2, 0.2));
    $('#ntres').innerHTML = (ok ? okTxt(esc(G.c.name + ' — ' + G.c.ru)) : badTxt('Это ' + esc(G.c.name) + ' — ' + esc(G.c.ru))) + '<div style="margin-top:8px">' + next('chord') + '</div>';
  };

  /* ---------- 7. Слух → ноты: услышь и выбери, как это записано ---------- */
  const SC = [0, 2, 4, 5, 7, 9, 11]; // до-мажорные ступени
  const stepMidi = i => 60 + Math.floor(i / 7) * 12 + SC[((i % 7) + 7) % 7];
  const stepKey = i => LET[((i % 7) + 7) % 7] + (4 + Math.floor(i / 7));
  const RH = [['q', 'q', 'q', 'q'], ['q', 'q', 'h'], ['h', 'q', 'q'], ['q', 'e', 'e', 'q', 'q'], ['e', 'e', 'e', 'e', 'h'], ['q', 'q', 'e', 'e', 'q'], ['h', 'h'], ['q', 'h', 'q'], ['e', 'e', 'q', 'e', 'e', 'q']];
  function gEar() {
    const rhythm = Math.random() < 0.5; let opts, ans;
    if (!rhythm) {
      const mk = () => { let i = rnd(5), a = [i]; for (let k = 1; k < 4; k++) { i = Math.max(0, Math.min(9, i + pickOf([-2, -1, 1, 2]))); a.push(i); } return a; };
      const good = mk(), set = [good];
      let g = 0; while (set.length < 3 && g++ < 200) { const c = mk(); if (!set.some(x => x.filter((v, k) => v !== c[k]).length < 2)) set.push(c); }
      opts = set.map((a, k) => ({ a, good: k === 0 })).sort(() => Math.random() - 0.5);
    } else {
      const ix = RH.map((_, i) => i).sort(() => Math.random() - 0.5).slice(0, 3);
      opts = ix.map((i, k) => ({ a: RH[i], good: k === 0 })).sort(() => Math.random() - 0.5);
    }
    ans = opts.findIndex(o => o.good); G = { t: 'ear', rhythm, opts, ans, done: 0, heard: 0 };
    const fig = o => '<div class="ntfig tap" data-a="ntear" data-v="' + opts.indexOf(o) + '">' + (rhythm ? staff('g', o.a.map(d => ({ k: 'B4', d })), { time: [4, 4], maxW: 440 }) : staff('g', o.a.map(i => ({ k: stepKey(i), d: 'q' })), { maxW: 440 })) + '</div>';
    box('<b>' + (rhythm ? 'Какой ритм ты слышишь?' : 'Какая мелодия звучит?') + '</b><div class="sub small">' + (rhythm ? 'Нажми «Послушать», потом выбери запись, которая совпадает по длительностям.' : 'Нажми «Послушать» (ноты идут по порядку), потом выбери запись, где ноты поднимаются и опускаются так же.') + '</div>' +
      '<div class="chips"><button class="chip on" data-a="ntearplay">🔊 Послушать</button></div><div class="ntq">' + opts.map(fig).join('') + '</div><div class="chips" style="margin-top:0"><button class="chip" data-a="ntend">Выйти</button></div><div id="ntres" class="sub" style="margin-top:8px"></div>');
    setTimeout(() => ACT.ntearplay(), 250);
  }
  ACT.ntearplay = () => {
    if (!G || G.t !== 'ear') return; A.init(); const o = G.opts[G.ans], t0 = A.now() + 0.05; let t = 0; const spb = 0.55;
    if (G.rhythm) o.a.forEach(d => { const du = { w: 4, h: 2, q: 1, e: 0.5 }[d]; vo(83, t0 + t * spb, 0.12, 0.28); t += du; });
    else o.a.forEach(i => { vo(stepMidi(i), t0 + t * spb, 0.5, 0.3); t += 1; });
    G.heard = 1;
  };
  ACT.ntear = el => {
    if (!G || G.t !== 'ear' || G.done) return; if (!G.heard) { UI.toast('Сначала послушай 🔊'); return; }
    G.done = 1; const i = +el.dataset.v, ok = i === G.ans; reward(ok, 2);
    const figs = document.querySelectorAll('#ntg .ntfig.tap'); figs[G.ans].style.borderColor = '#8be28b'; if (!ok) figs[i].style.borderColor = '#ff6b5e';
    $('#ntres').innerHTML = (ok ? okTxt('Ты верно связал звук с записью.') : badTxt('Звучала другая запись (зелёная). Нажми «Послушать» и сравни.')) + '<div style="margin-top:8px"><button class="chip" data-a="ntearplay">🔊 Ещё раз</button> ' + next('ear') + '</div>';
  };

  /* ---------- нажатия на клавиши ---------- */
  function press(m) {
    if (!G) return;
    if (G.t === 'key' && !G.done) {
      G.done = 1; const want = midiN(G.n), ok = m === want; reward(ok, 1);
      flash(m, ok ? 'good' : 'bad'); if (!ok) flash(want, 'want', 1500);
      $('#ntres').innerHTML = (ok ? okTxt(esc(nameN(G.n))) : badTxt('Это была ' + esc(nameN(G.n)) + '. Нажата другая клавиша.')) + '<div style="margin-top:8px">' + next('key') + '</div>';
    } else if (G.t === 'seq' && !G.done) {
      const want = midiN(G.seq[G.pos]);
      if (m === want) {
        G.pos++; flash(m, 'good', 250);
        if (G.pos >= G.n) { G.done = 1; reward(true, 2 + G.n); drawSeq(); $('#ntres').innerHTML = okTxt('Фраза из ' + G.n + ' нот сыграна.') + '<div style="margin-top:8px"><button class="chip on" data-a="ntseq" data-v="' + (G.n + 1) + '">Длиннее: ' + Math.min(8, G.n + 1) + '</button> <button class="chip" data-a="ntseq" data-v="' + G.n + '">Новая</button> <button class="chip" data-a="ntend">Меню</button></div>'; }
        else { const r = $('.sub.small'); drawSeqLight(); }
      } else {
        reward(false); addMiss(qNote('key', G.seq[G.pos], G.clef)); G.done = 1; flash(m, 'bad'); flash(want, 'want', 1500);
        $('#ntres').innerHTML = badTxt('Нужна была ' + esc(nameN(G.seq[G.pos])) + '.') + '<div style="margin-top:8px"><button class="chip on" data-a="ntseq" data-v="' + G.n + '">Ещё раз</button> <button class="chip" data-a="ntend">Меню</button></div>';
      }
    }
  }
  /* лёгкая перерисовка нот без пересоздания клавиатуры */
  function drawSeqLight() {
    const fig = document.querySelector('#ntg .ntfig'), subs = document.querySelectorAll('#ntg .sub.small');
    if (!fig) { drawSeq(); return; }
    const items = G.seq.map((x, i) => ({ k: keyStr(x), d: 'q', col: i < G.pos ? 'ok' : (i === G.pos ? 'hl' : '') }));
    fig.innerHTML = staff(G.clef, items, { maxW: 440 }); if (subs[0]) subs[0].textContent = G.pos + ' из ' + G.n;
  }
  function down(e) {
    const k = e.target.closest && e.target.closest('#ntkeys .tk'); if (!k) return;
    e.preventDefault(); A.init(); const m = (+$('#ntkeys').dataset.base) + (+k.dataset.o);
    vo(m, A.now() + 0.01, 0.6, 0.3); k.classList.add('dn'); setTimeout(() => k.classList.remove('dn'), 160); press(m);
  }

  /* ---------- карточка на главной ---------- */
  UI.ntHomeCard = () => {
    try {
      const P = PS(), lg = lvOf('g'), lf = lvOf('f'), doneG = P.g > PATH.g.length, doneF = P.f > PATH.f.length;
      const c = (P.g <= P.f && !doneG) || doneF ? 'g' : 'f', done = doneG && doneF;
      const due = dueMiss().length;
      return '<div class="card tap" data-a="ntpath" data-v="' + c + '"><div class="row sb"><div><div class="sub">Тропа чтения нот</div><h3 style="font-size:19px;margin:3px 0">' + (done ? 'Тропа пройдена ✓' : (c === 'g' ? 'Скрипичный' : 'Басовый') + ' ключ · уровень ' + lvOf(c) + ' из 5') + '</h3><div class="sub">' + (due ? 'Ошибок к повтору: ' + due + ' · ' : '') + 'Скрипичный ' + (doneG ? '✓' : lg + '/5') + ' · Басовый ' + (doneF ? '✓' : lf + '/5') + '</div></div><div style="font-size:32px">🎼</div></div></div>';
    } catch (e) { return ''; }
  };
  ACT.ntpath = el => { pending = el.dataset.v; ACT.nt(); };

  /* ---------- вход ---------- */
  ACT.nt = () => {
    G = null; streak = 0; UI.push(page);
    setTimeout(() => {
      const p = $('#page'); if (!p) return;
      p.addEventListener('pointerdown', down); cfgBox(); menu(); if (pending) { const c = pending; pending = null; gPath(c); }
      lt = setInterval(() => Store.labMinute && Store.labMinute(), 60000);
      UI.cleanup = () => { clearInterval(lt); p.removeEventListener('pointerdown', down); G = null; };
    }, 0);
  };
  function review() {
    const m = dueMiss().sort((a, b) => a.due - b.due)[0];
    if (!m) { menu(); UI.toast('Ошибки на сегодня повторены 👍'); return; }
    const q = m.q, f = { name: gName, key: gKey, dur: gDur, sig: gSig, chord: gChord }[q.t];
    if (!f) { missL().splice(missL().indexOf(m), 1); Store.save(); return review(); }
    f(q); G.rev = m.k;
    const sub = document.querySelector('#ntg b'); if (sub) sub.innerHTML = '🔁 Повтор: ' + sub.innerHTML;
  }
  ACT.ntg = el => { const t = el.dataset.v; if (t.indexOf('path:') === 0) gPath(t.slice(5)); else if (t === 'rev') review(); else if (t === 'name') gName(); else if (t === 'key') gKey(); else if (t === 'dur') gDur(); else if (t === 'sig') gSig(); else if (t === 'chord') gChord(); else if (t === 'ear') gEar(); else gSeq(3); };
  ACT.ntseq = el => gSeq(+el.dataset.v);
  ACT.ntend = () => menu();
  ACT.ntcfg = el => { const [k, v] = el.dataset.v.split(':'); cfg[k] = k === 'clef' ? v : v === 'true'; cfgBox(); };
  ACT.ntcourse = () => { if (UI.cleanup) { UI.cleanup(); UI.cleanup = null; } ACT.unit({ dataset: { v: 'uNt' } }); };
  ACT.ntplay = el => NT.play(el.dataset.v);
  ACT.ntchk = el => {
    const c = el.closest('.ntc'); if (!c || c.dataset.ok) return;
    const ok = el.dataset.v === c.dataset.ans, r = c.querySelector('.cr');
    if (!c.dataset.tried) { c.dataset.tried = 1; Store.answer(ok); Store.save(); }
    if (ok) { c.dataset.ok = 1; el.classList.add('good'); r.innerHTML = '<b style="color:#8be28b">✓ Верно.</b> ' + r.dataset.why; }
    else { el.classList.add('bad'); el.disabled = true; r.innerHTML = '<b style="color:#ff6b5e">Не совсем.</b> Подумай ещё и выбери другой вариант.'; }
  };
  if (window.__MICHEL_DEBUG) window.__ntG = () => G;
})();
