/* Michel — игры: слух, знания, ритм, блиц. Все ответы идут в цель дня и серию. */
(function () {
  'use strict';
  const { $, esc, shuffle, pick, ACT } = UI;
  const S = () => Store.S;
  const R10 = 10;

  /* ---------- генераторы вопросов (MC) ---------- */
  const optsOf = (all, correctKey, n) => { const c = all.find(x => x[0] === correctKey), others = shuffle(all.filter(x => x[0] !== correctKey)).slice(0, n - 1); return shuffle([c].concat(others)); };
  function mc(prompt, plays, list, key, why, n, sub) { const o = optsOf(list, key, n || list.length); return { prompt, sub, plays, options: o.map(x => x[1]), correct: o.findIndex(x => x[0] === key), why, auto: true }; }

  const WAVES = [['sine', 'Синус'], ['tri', 'Треугольник'], ['saw', 'Пила'], ['square', 'Квадрат'], ['noise', 'Шум']];
  const WHY_WAVE = { sine: 'Синус — чистый тон без гармоник.', tri: 'Треугольник мягкий: слабые нечётные гармоники.', saw: 'Пила яркая: есть все гармоники.', square: 'Квадрат «полый»: только нечётные гармоники.', noise: 'Шум — все частоты сразу, без высоты.' };
  const gWave = () => { const k = pick(WAVES)[0]; return mc('Какая это волна?', [{ label: 'Слушать', demo: 'wave:' + k }], WAVES, k, WHY_WAVE[k], 4); };

  const FILT = [['lpf', 'ФНЧ — режет верх'], ['hpf', 'ФВЧ — режет низ'], ['bpf', 'Полосовой']];
  const gFilter = () => { const k = pick(FILT)[0]; return mc('Какой фильтр двигается?', [{ label: 'Слушать', demo: k + ':sweep' }], FILT, k, { lpf: 'Сначала глухо, потом «открывается» верх — это ФНЧ.', hpf: 'Низ уходит, остаётся верх — ФВЧ.', bpf: 'Слышна только полоса, которая ползёт вверх — полосовой.' }[k]); };

  const LFOS = [['vib', 'Вибрато (на высоту)'], ['trem', 'Тремоло (на громкость)'], ['wah', 'Вау (на срез)']];
  const gLfo = () => { const k = pick(LFOS)[0]; return mc('Куда направлен LFO?', [{ label: 'Слушать', demo: 'lfo:' + k }], LFOS, k, { vib: 'Качается высота — вибрато.', trem: 'Качается громкость — тремоло.', wah: 'Качается яркость — вау.' }[k]); };

  const BASSES = [['sub', 'Sub'], ['acid', 'Acid'], ['reese', 'Reese'], ['pluck', 'Pluck'], ['growl', 'Growl']];
  const gBass = () => { const k = pick(BASSES)[0]; return mc('Какой это бас?', [{ label: 'Слушать', demo: 'bass:' + k }], BASSES, k, { sub: 'Sub: почти чистый синус, давит низом.', acid: 'Acid: резонанс и огибающая на срез, слайды.', reese: 'Reese: расстроенные пилы и движущийся фильтр.', pluck: 'Pluck: короткий щипок с быстрым спадом.', growl: 'Growl: искажение и сильная модуляция фильтра.' }[k], 4); };

  const DRUMS = [['kick', 'Кик'], ['snare', 'Снейр'], ['clap', 'Клэп'], ['hat', 'Хэт закрытый'], ['ohat', 'Хэт открытый'], ['tom', 'Том']];
  const gDrum = () => { const k = pick(DRUMS)[0]; return mc('Что это за ударный?', [{ label: 'Слушать', demo: 'drum:' + k }], DRUMS, k, { kick: 'Кик: синус с падающей частотой.', snare: 'Снейр: шум + тональное тело.', clap: 'Клэп: серия коротких шумовых всплесков.', hat: 'Закрытый хэт: короткий шум через ФВЧ.', ohat: 'Открытый хэт: тот же шум, но длиннее.', tom: 'Том: синус с падением, но выше и дольше кика.' }[k], 4); };

  const KICKS = [['tight', 'Короткий и плотный'], ['long', 'Длинный хвост'], ['dist', 'С искажением'], ['808', '808 — глубокий бум']];
  const gKick = () => { const k = pick(KICKS)[0]; return mc('Какой кик?', [{ label: 'Слушать', demo: 'kick:' + k }], KICKS, k, { tight: 'Короткая питч-огибающая и маленький хвост.', long: 'Длинный хвост — больше саб-энергии.', dist: 'Хруст и гармоники — признак искажения.', '808': 'Самый длинный и глубокий хвост.' }[k]); };

  function ab(prompt, goodId, badId, question, why) {
    const flip = Math.random() < 0.5, ids = flip ? [badId, goodId] : [goodId, badId];
    return { prompt, sub: question, plays: [{ label: 'A', demo: ids[0] }, { label: 'B', demo: ids[1] }], options: ['A', 'B'], correct: flip ? 1 : 0, why, auto: false };
  }
  const SATS = [['soft', 'Мягкая (tanh)'], ['hard', 'Жёсткий клиппинг'], ['fold', 'Wavefolder'], ['crush', 'Bitcrusher']];
  const gSat = () => Math.random() < 0.5 ? ab('Где сатурация?', 'sat:' + pick(['soft', 'hard']), 'sat:clean', 'Один фрагмент чистый, другой насыщен. Какой насыщен?', 'Сатурация добавляет гармоники: звук плотнее и грязнее.') : (() => { const k = pick(SATS)[0]; return mc('Какое это искажение?', [{ label: 'Слушать', demo: 'sat:' + k }], SATS, k, { soft: 'Мягкая сатурация: закругляет пики, тепло.', hard: 'Жёсткий клиппинг: срезанные пики, резкость.', fold: 'Wavefolder: волна складывается — металлические обертоны.', crush: 'Bitcrusher: ступенчатая цифровая грязь.' }[k]); })();
  const gComp = () => { const g = ab('Где компрессор?', 'comp:on', 'comp:off', 'В какой версии сжата динамика? (тихие ноты и хвосты громче)', 'Компрессор уменьшает разницу громкостей: тихие детали выходят вперёд, звук плотнее.'); return g; };
  const gSC = () => ab('Где сайдчейн?', 'sc:on', 'sc:off', 'Где бас и аккорд «приседают» под кик?', 'Бас и аккорд проседают на каждом кике — это sidechain-компрессия.');
  const gDet = () => ab('Где два расстроенных осциллятора?', 'det:18', 'det:0', 'Какой звук «толще» и «плывёт»?', 'Расстройка даёт биения — звук толще и живее.');
  const SCALES = [['minor', 'Натуральный минор'], ['major', 'Мажор'], ['phryg', 'Фригийский'], ['harm', 'Гармонический минор']];
  const CHORDS = [['maj', 'Мажорное'], ['min', 'Минорное'], ['dim', 'Уменьшённое']];
  const gScale = () => { if (Math.random() < 0.65) { const k = pick(SCALES)[0]; return mc('Какой лад?', [{ label: 'Слушать', demo: 'scale:' + k }], SCALES, k, { minor: 'Минор: мрачно, но устойчиво.', major: 'Мажор — светлый, открытый.', phryg: 'Фригийский: ♭2 даёт угрозу.', harm: 'Гармонический минор: щель между ♭6 и 7 — драма.' }[k]); } const k = pick(CHORDS)[0]; return mc('Какое трезвучие?', [{ label: 'Слушать', demo: 'chord:' + k }], CHORDS, k, { maj: 'Мажор: светлое звучание (1–3–5).', min: 'Минор: тёмное (1–♭3–5).', dim: 'Уменьшённое: нестабильное и тревожное.' }[k]); };
  const EQS = [['100', '≈ 100 Гц (низ)'], ['400', '≈ 400 Гц (муть)'], ['1000', '≈ 1 кГц (середина)'], ['4000', '≈ 4 кГц (резкость)'], ['10000', '≈ 10 кГц (воздух)']];
  const gEq = () => { const k = pick(EQS)[0]; return mc('Какая частота усилена?', [{ label: 'Слушать', demo: 'eq:' + k }], EQS, k, 'Узнавание частот — ключевой навык: запоминай «цвет» каждой области.', 4); };
  const DLY = [['dry', 'Сухой звук'], ['dly', 'Дилэй (повторы)'], ['rev', 'Реверб (хвост)']];
  const gDly = () => { const k = pick(DLY)[0]; return mc('Что добавлено?', [{ label: 'Слушать', demo: 'dly:' + k }], DLY, k, { dry: 'Без эффектов — после ноты тишина.', dly: 'Дискретные повторы — это delay.', rev: 'Плотный затихающий хвост — это reverb.' }[k]); };

  /* знания */
  const gFix = () => { const f = pick(window.FIX), o = shuffle(f[1].map((t, i) => [i, t])); return { prompt: 'Что крутить?', sub: f[0], plays: [], options: o.map(x => x[1]), correct: o.findIndex(x => x[0] === f[2]), why: f[3], auto: false }; };
  const gTF = () => { const t = pick(window.TF); return { prompt: 'Правда или миф про Гесу?', sub: t[0], plays: [], options: ['Правда', 'Миф'], correct: t[1] ? 0 : 1, why: t[2], auto: false }; };
  function gCardQ() {
    const learned = UI.Course.cards().filter(x => Store.cardState(x.id)), pool = learned.length >= 8 ? learned : UI.Course.cards();
    const x = pick(pool), c = x.c, o = shuffle([c.a].concat(c.w));
    return { prompt: c.q, plays: c.d ? [{ label: 'Слушать', demo: c.d }] : [], options: o, correct: o.indexOf(c.a), why: c.e || '', auto: false };
  }

  /* ---------- каталог ---------- */
  const GAMES = UI.GAMES = [
    { id: 'wave', name: 'Какая волна?', sub: 'Услышал — выбери', ico: '∿', grp: 'ear', gen: gWave },
    { id: 'filt', name: 'Какой фильтр?', sub: 'ФНЧ, ФВЧ или полосовой', ico: '⏚', grp: 'ear', gen: gFilter },
    { id: 'lfo', name: 'Куда LFO?', sub: 'Вибрато, тремоло, вау', ico: '≈', grp: 'ear', gen: gLfo },
    { id: 'bass', name: 'Тип баса', sub: 'Sub, acid, reese…', ico: '▂', grp: 'ear', gen: gBass },
    { id: 'drum', name: 'Ударные', sub: 'Кик, снейр, клэп, хэт', ico: '◉', grp: 'ear', gen: gDrum },
    { id: 'kick', name: 'Какой кик?', sub: 'Tight, long, 808, dist', ico: '●', grp: 'ear', gen: gKick },
    { id: 'sat', name: 'Сатурация', sub: 'Где грязь и какая', ico: '⌇', grp: 'ear', gen: gSat },
    { id: 'comp', name: 'Где компрессор?', sub: 'A/B на барабанах', ico: '⇊', grp: 'ear', gen: gComp },
    { id: 'sc', name: 'Где сайдчейн?', sub: 'Кик «приседает» бас', ico: '≋', grp: 'ear', gen: gSC },
    { id: 'det', name: 'Толще или нет?', sub: 'Расстройка осцилляторов', ico: '⊓', grp: 'ear', gen: gDet },
    { id: 'scale', name: 'Лад и аккорд', sub: 'Тёмные лады на слух', ico: '♪', grp: 'ear', gen: gScale },
    { id: 'eq', name: 'Какая частота?', sub: 'Тренажёр слуха на EQ', ico: '⎍', grp: 'ear', gen: gEq },
    { id: 'dly', name: 'Дилэй или реверб?', sub: 'Что добавлено', ico: '☁', grp: 'ear', gen: gDly },
    { id: 'rhythm', name: 'Ритм-копия', sub: 'Услышал — набей сетку', ico: '▦', grp: 'ear', kind: 'rhythm' },
    { id: 'fix', name: 'Что крутить?', sub: 'Проблема → решение', ico: '🔧', grp: 'know', gen: gFix },
    { id: 'tf', name: 'Правда или миф', sub: 'Про Гесу и его метод', ico: '?', grp: 'know', gen: gTF },
    { id: 'order', name: 'Собери порядок', sub: 'Цепочки сигнала и работы', ico: '⇅', grp: 'know', kind: 'order' },
    { id: 'pairs', name: 'Пары', sub: 'Термин ↔ значение', ico: '⧉', grp: 'know', kind: 'pairs' },
    { id: 'blitz', name: 'Блиц', sub: '60 секунд и 3 жизни', ico: '⚡', grp: 'know', kind: 'blitz' }
  ];
  UI.GAME_IDS = () => GAMES.filter(g => g.id !== 'blitz').map(g => g.id);

  UI.screens.games = function () {
    const rec = S().rec, tile = g => '<button class="tile" data-a="game" data-v="' + g.id + '"><span class="ic">' + g.ico + '</span><div><h3>' + esc(g.name) + '</h3><div class="sub">' + esc(g.sub) + '</div>' + (rec[g.id] ? '<div class="rec">Рекорд: ' + rec[g.id] + '</div>' : '') + '</div></button>';
    return '<h1>Игры</h1><div class="sub" style="margin-bottom:16px">Слух, ритм и знания играючи. Ответы в играх идут в дневную цель и серию.</div>' +
      UI.questCard(UI.questPicks(), Store.level()) +
      '<div class="lbl">Behringer K-2 MkII</div><div class="grid2">' + GAMES.filter(g => g.grp === 'k2').map(tile).join('') + '</div>' +
      '<div class="lbl">На слух</div><div class="grid2">' + GAMES.filter(g => g.grp === 'ear').map(tile).join('') + '</div>' +
      '<div class="lbl">Знания</div><div class="grid2">' + GAMES.filter(g => g.grp === 'know').map(tile).join('') + '</div>';
  };

  /* ---------- раннер ---------- */
  let G = null;
  ACT.game = el => {
    const def = GAMES.find(g => g.id === el.dataset.v); if (!def) return;
    G = { def, i: 0, ok: 0, pts: 0, combo: 0, best: 0, q: null, ans: false, hu: 0 };
    if (def.kind === 'order') return startOrder();
    if (def.kind === 'pairs') return startPairs();
    if (def.kind === 'rhythm') return startRhythm();
    if (def.kind === 'blitz') return startBlitz();
    G.q = def.gen(); UI.push(gamePage);
    if (G.q.auto && G.q.plays[0]) setTimeout(() => playP(G.q.plays[0]), 350);
  };
  const head = (def, i, n) => '<div class="row sb"><span class="chip">' + esc(def.name) + '</span><span class="sub mono">' + (n ? i + 1 + ' / ' + n : '') + ' · ' + G.pts + ' очк.</span></div>' + (n ? '<div class="prog mt">' + Array.from({ length: n }, (_, k) => '<i class="' + (k < i ? 'ok' : k === i ? 'on' : '') + '"></i>').join('') + '</div>' : '');
  function gamePage() {
    if (!G) return '';
    if (G.i >= R10) return resultPage();
    const q = G.q;
    return head(G.def, G.i, R10) + '<div class="q" style="margin-bottom:' + (q.sub ? 6 : 16) + 'px">' + esc(q.prompt) + '</div>' + (q.sub ? '<p class="sub" style="margin-bottom:14px">' + esc(q.sub) + '</p>' : '') + (q.html || '') +
      (q.plays.length ? '<div class="row" style="margin-bottom:14px;flex-wrap:wrap">' + q.plays.map((p, i) => '<button class="play ' + (q.plays.length === 1 ? 'big' : '') + '" data-a="gplay" data-v="' + i + '" ' + (q.plays.length > 1 ? 'style="flex:1"' : '') + '>▶ ' + esc(p.label) + '</button>').join('') + '</div>' : '') +
      (q.hints ? '<div class="hintbar"><button class="pill sm" id="hintb" data-a="ghint">💡 Подсказка&nbsp;<span id="hintn">0/' + (q.hints.length + 1) + '</span></button><span class="sub small">каждая подсказка уменьшает очки</span></div><div id="hintbox"></div>' : '') +
      q.options.map((o, i) => '<button class="opt" data-a="gans" data-v="' + i + '">' + esc(o) + '</button>').join('') + '<div id="fb"></div>';
  }
  const playP = p => { if (p.fn) p.fn(); else A.demo(p.demo); };
  ACT.gplay = el => playP(G.q.plays[+el.dataset.v]);
  ACT.ghint = () => {
    const q = G.q; if (G.ans || !q.hints) return; G.hu = (G.hu || 0) + 1; const n = q.hints.length;
    if (G.hu <= n) { $('#hintbox').insertAdjacentHTML('beforeend', '<div class="hint">💡 ' + esc(q.hints[G.hu - 1]) + '</div>'); if (q.onHint) q.onHint(G.hu); }
    else if (G.hu === n + 1) {
      const wrong = []; document.querySelectorAll('.opt').forEach((b, i) => { if (i !== q.correct) wrong.push(b); });
      shuffle(wrong).slice(0, Math.max(1, wrong.length - 1 > 1 ? 2 : 1)).forEach(b => { b.classList.add('dis'); b.style.opacity = '.25'; });
      $('#hintbox').insertAdjacentHTML('beforeend', '<div class="hint">💡 Убрал лишние варианты.</div>');
    }
    $('#hintn').textContent = Math.min(G.hu, n + 1) + '/' + (n + 1); if (G.hu >= n + 1) $('#hintb').classList.add('dis');
  };
  ACT.gans = el => {
    if (G.ans) return; G.ans = true; const q = G.q, idx = +el.dataset.v, ok = idx === q.correct;
    document.querySelectorAll('.opt').forEach((b, i) => { b.classList.add('dis'); if (i === q.correct) b.classList.add('good'); else if (i === idx) b.classList.add('wrong'); });
    if (ok) { G.ok++; G.combo++; G.best = Math.max(G.best, G.combo); G.pts += (q.hints ? Math.max(4, 10 - 3 * (G.hu || 0)) : 10) + Math.min(G.combo - 1, 5) * 2; } else G.combo = 0;
    const r = Store.answer(ok); let extra = '';
    if (r.goalNow) extra += '<div class="fb ok mt">🎯 Цель дня выполнена! +10 ⭐</div>'; if (r.streakUp) extra += '<div class="fb ok mt">🔥 День засчитан в серию</div>';
    $('#fb').innerHTML = '<div class="fb"><b class="' + (ok ? 'g' : 'r') + '">' + (ok ? 'Верно!' + (G.combo > 2 ? ' Комбо ×' + G.combo : '') : 'Не то.') + '</b> ' + (ok ? '' : 'Правильно: <b>' + esc(q.options[q.correct]).replace(/[.]$/, '') + '</b>. ') + (q.whyHtml || esc(q.why || '')) + '</div>' + extra + '<button class="btn primary mt" data-a="gnext">' + (G.i + 1 >= R10 ? 'Итоги' : 'Дальше') + '</button>';
    $('#page').scrollTo({ top: 99999, behavior: 'smooth' });
    if (q.plays.length > 1) { /* сказать, что было A/B */ }
  };
  ACT.gnext = () => { A.stop(); G.i++; G.ans = false; G.hu = 0; if (G.i < R10) { G.q = G.def.gen(); } UI.renderPage(); $('#page').scrollTop = 0; if (G.i < R10 && G.q.auto && G.q.plays[0]) setTimeout(() => playP(G.q.plays[0]), 300); };

  function finish(total) {
    const acc = total ? G.ok / total : 0, isRec = Store.setRec(G.def.id, G.pts); let bonus = null;
    if (acc >= 0.6) bonus = Store.questDone(G.def.id);
    return { acc, isRec, bonus };
  }
  function resultCard(total, extraNote) {
    if (!G.fin) G.fin = finish(total); const f = G.fin;
    return '<h1>Итоги</h1><div class="card center"><div class="big">' + Math.round(f.acc * 100) + '%</div><div class="sub">' + G.ok + ' из ' + total + ' верно · ' + G.pts + ' очков' + (G.best > 2 ? ' · лучшее комбо ' + G.best : '') + '</div>' + (f.isRec ? '<div class="ok mt">Новый рекорд!</div>' : '') + '</div>' +
      (f.bonus ? '<div class="card glow"><b>Задание дня засчитано +5 ⭐</b>' + (f.bonus.bonus ? '<div class="ok">Все три выполнены: +' + f.bonus.bonus + ' ⭐' + (f.bonus.weekly ? ' и недельный вызов +' + f.bonus.weekly + ' ⭐' : '') + '</div>' : '') + '</div>' : '') + (extraNote || '') +
      '<button class="btn primary" data-a="game" data-v="' + G.def.id + '">Ещё раз</button><button class="btn mt" data-a="closeall">Закончить</button>';
  }
  function resultPage() { return resultCard(R10); }

  /* ---------- Собери порядок ---------- */
  function startOrder() {
    G.rounds = 3; G.list = shuffle(window.ORDER).slice(0, 3); G.r = 0; G.pick = []; G.miss = 0; G.ok = 0; UI.push(orderPage);
  }
  function orderPage() {
    if (G.r >= G.rounds) return resultCard(G.rounds);
    const o = G.list[G.r]; if (!G.items) G.items = shuffle(o.items.map((t, i) => [i, t]));
    return head(G.def, G.r, G.rounds) + '<div class="q" style="margin-bottom:6px">' + esc(o.t) + '</div><p class="sub">' + esc(o.hint) + ' — нажимай по порядку</p>' +
      '<div class="card" style="min-height:70px">' + (G.pick.length ? G.pick.map((i, k) => '<div class="row" style="padding:6px 0"><span class="chip">' + (k + 1) + '</span><span>' + esc(o.items[i]) + '</span></div>').join('') : '<span class="dim">Здесь появится цепочка</span>') + '</div>' +
      G.items.filter(x => !G.pick.includes(x[0])).map(x => '<button class="opt" data-a="opick" data-v="' + x[0] + '">' + esc(x[1]) + '</button>').join('') + '<div id="fb"></div>';
  }
  ACT.opick = el => {
    const o = G.list[G.r], v = +el.dataset.v, next = G.pick.length;
    if (v === next) { G.pick.push(v); G.pts += 5; Store.addXP(1); Store.save(); if (G.pick.length === o.items.length) { const ok = G.miss === 0; if (ok) G.ok++; const res = Store.answer(ok); G.r++; G.pick = []; G.items = null; G.miss = 0; if (res.goalNow) UI.toast('🎯 Цель дня выполнена!'); } UI.renderPage(); }
    else { G.miss++; G.pts = Math.max(0, G.pts - 2); el.classList.add('wrong'); setTimeout(() => el.classList.remove('wrong'), 350); UI.toast('Не тот шаг — подумай ещё'); }
  };

  /* ---------- Пары ---------- */
  function startPairs() {
    const L = shuffle(window.GLOSSARY).slice(0, 6); G.pairs = L; G.defs = shuffle(L.map((x, i) => [i, x[1]])); G.terms = shuffle(L.map((x, i) => [i, x[0]])); G.done = []; G.sel = null; G.miss = 0; G.rounds = 6; UI.push(pairsPage);
  }
  function pairsPage() {
    if (G.done.length >= 6) { G.ok = Math.max(0, 6 - G.miss); G.pts = G.ok * 10; return resultCard(6); }
    return head(G.def, G.done.length, 6) + '<div class="q" style="margin-bottom:6px">Соедини термин и значение</div><p class="sub">Выбери термин, затем его значение</p><div class="grid3" style="grid-template-columns:1fr">' +
      '<div class="pills" style="margin-bottom:10px">' + G.terms.filter(x => !G.done.includes(x[0])).map(x => '<button class="pill ' + (G.sel === x[0] ? 'on' : '') + '" data-a="ptm" data-v="' + x[0] + '">' + esc(x[1]) + '</button>').join('') + '</div></div>' +
      G.defs.filter(x => !G.done.includes(x[0])).map(x => '<button class="opt" data-a="pdf" data-v="' + x[0] + '" style="font-size:15px">' + esc(x[1]) + '</button>').join('');
  }
  ACT.ptm = el => { G.sel = +el.dataset.v; UI.renderPage(); };
  ACT.pdf = el => {
    if (G.sel === null) { UI.toast('Сначала выбери термин'); return; }
    const v = +el.dataset.v, ok = v === G.sel; const res = Store.answer(ok);
    if (ok) { G.done.push(v); G.sel = null; } else { G.miss++; el.classList.add('wrong'); UI.toast('Не пара'); G.sel = null; }
    if (G.done.length >= 6) { const f = finish(6); G.fin = null; }
    UI.renderPage();
  };

  /* ---------- Ритм-копия ---------- */
  function mkPattern(level) {
    const kick = Array(16).fill(0), clap = Array(16).fill(0), hat = Array(16).fill(0);
    [0, 4, 8, 12].forEach(i => kick[i] = 1);
    const extras = Math.min(level, 3), free = shuffle([2, 6, 7, 10, 11, 14, 15]); for (let i = 0; i < extras; i++) kick[free[i]] = 1;
    [4, 12].forEach(i => clap[i] = 1); if (level >= 2 && Math.random() < 0.6) clap[15] = 1;
    const mode = level < 2 ? 0 : pick([0, 1, 2]);
    for (let i = 0; i < 16; i++) { if (mode === 0 && i % 4 === 2) hat[i] = 1; if (mode === 1 && i % 2 === 0 && i % 4 !== 0) hat[i] = 1; if (mode === 2) { if (i % 2 === 1 || i % 4 === 2) hat[i] = 1; } }
    if (level < 2) [0, 4, 8, 12].forEach(i => { kick[i] = 1; });
    return { kick, clap, hat };
  }
  function startRhythm() { G.rounds = 4; G.r = 0; G.pat = mkPattern(0); G.user = { kick: Array(16).fill(0), clap: Array(16).fill(0), hat: Array(16).fill(0) }; G.chk = false; UI.push(rhythmPage); setTimeout(() => playPat(G.pat), 300); }
  function playPat(p) { A.init(); A.stop(); const lp = A.loop({ len: 16, kick: p.kick, clap: p.clap, hat: p.hat }, { bpm: 118, steps: 32, kickKind: 'tight' }); window.__lp = lp; UI.cleanup = () => lp.stop(); }
  function rhythmPage() {
    if (G.r >= G.rounds) return resultCard(G.rounds);
    const rows = [['kick', 'КИК'], ['clap', 'КЛЭП'], ['hat', 'ХЭТ']];
    return head(G.def, G.r, G.rounds) + '<div class="q" style="margin-bottom:6px">Повтори ритм</div><p class="sub">Послушай эталон и набей сетку: 16 шагов = один такт</p>' +
      '<div class="row mt" style="margin-bottom:12px"><button class="play" style="flex:1" data-a="rplay" data-v="t">▶ Эталон</button><button class="play" style="flex:1" data-a="rplay" data-v="u">▶ Мой вариант</button></div>' +
      rows.map(r => '<div class="seq"><span class="nm">' + r[1] + '</span>' + G.user[r[0]].map((v, i) => { let cls = 'cell' + (v ? ' on' : ''); if (G.chk) { const t = G.pat[r[0]][i]; if (v && t) cls += ' hit'; else if (v !== t) cls += ' miss'; } return '<button class="' + cls + '" data-a="rcell" data-r="' + r[0] + '" data-v="' + i + '"></button>'; }).join('') + '</div>').join('') +
      '<div id="fb"></div>' + (G.chk ? '<button class="btn primary mt" data-a="rnext">' + (G.r + 1 >= G.rounds ? 'Итоги' : 'Дальше') + '</button>' : '<button class="btn primary mt" data-a="rcheck">Проверить</button>');
  }
  ACT.rplay = el => { const p = el.dataset.v === 't' ? G.pat : G.user; playPat(p); };
  ACT.rcell = el => { if (G.chk) return; const r = el.dataset.r, i = +el.dataset.v; G.user[r][i] = G.user[r][i] ? 0 : 1; el.classList.toggle('on'); if (G.user[r][i]) { A.init(); const c = A.ctx(), t = c.currentTime + 0.01, b = A.out(); if (r === 'kick') A.kick(t, b); else if (r === 'clap') A.clap(t, b); else A.hat(t, b, false); } };
  ACT.rcheck = () => {
    let miss = 0; ['kick', 'clap', 'hat'].forEach(r => G.user[r].forEach((v, i) => { if (v !== G.pat[r][i]) miss++; }));
    G.chk = true; const ok = miss <= 2; if (ok) { G.ok++; G.pts += Math.max(5, 20 - miss * 5); } const res = Store.answer(ok, ok ? 5 : 0);
    UI.renderPage(); const fb = $('#fb'); if (fb) fb.innerHTML = '<div class="fb"><b class="' + (ok ? 'g' : 'r') + '">' + (miss === 0 ? 'Идеально!' : ok ? 'Почти: ошибок ' + miss : 'Ошибок: ' + miss) + '</b> Зелёные — верные удары, красная рамка — ошибка. Послушай эталон ещё раз.</div>' + (res.goalNow ? '<div class="fb ok mt">🎯 Цель дня выполнена!</div>' : '');
    $('#page').scrollTo({ top: 99999, behavior: 'smooth' });
  };
  ACT.rnext = () => { if (UI.cleanup) { UI.cleanup(); UI.cleanup = null; } G.r++; G.chk = false; if (G.r < G.rounds) { G.pat = mkPattern(G.r); G.user = { kick: Array(16).fill(0), clap: Array(16).fill(0), hat: Array(16).fill(0) }; setTimeout(() => playPat(G.pat), 250); } UI.renderPage(); $('#page').scrollTop = 0; };

  /* ---------- Блиц ---------- */
  function startBlitz() {
    G.t = 60; G.lives = 3; G.over = false; G.ans = false; G.q = gCardQ(); UI.push(blitzPage);
    const iv = setInterval(() => { if (!G || G.over) { clearInterval(iv); return; } G.t -= 0.25; const b = $('#btime'); if (b) b.style.width = Math.max(0, G.t / 60 * 100) + '%'; const l = $('#bleft'); if (l) l.textContent = Math.ceil(Math.max(0, G.t)) + ' с'; if (G.t <= 0) { G.over = true; clearInterval(iv); UI.renderPage(); } }, 250);
    UI.cleanup = () => { G.over = true; clearInterval(iv); };
  }
  function blitzPage() {
    if (G.over || G.lives <= 0) { G.over = true; return resultCard(Math.max(1, G.asked || 1)); }
    const q = G.q;
    return '<div class="row sb"><span class="chip">Блиц</span><span class="sub mono">' + G.pts + ' очк. · <span class="hearts bad">' + '♥'.repeat(G.lives) + '</span></span></div><div class="timer"><i id="btime" style="width:' + G.t / 60 * 100 + '%"></i></div><div class="sub mono" id="bleft" style="text-align:right">' + Math.ceil(G.t) + ' с</div>' +
      '<div class="q" style="font-size:23px">' + esc(q.prompt) + '</div>' + (q.plays.length ? '<div style="margin-bottom:12px">' + UI.play(q.plays[0].demo, 'Слушать') + '</div>' : '') + q.options.map((o, i) => '<button class="opt" data-a="bans" data-v="' + i + '">' + esc(o) + '</button>').join('');
  }
  ACT.bans = el => {
    if (G.ans || G.over) return; G.ans = true; const q = G.q, idx = +el.dataset.v, ok = idx === q.correct; G.asked = (G.asked || 0) + 1;
    document.querySelectorAll('.opt').forEach((b, i) => { b.classList.add('dis'); if (i === q.correct) b.classList.add('good'); else if (i === idx) b.classList.add('wrong'); });
    if (ok) { G.ok++; G.combo++; G.pts += 10 + Math.min(G.combo - 1, 5) * 2; } else { G.combo = 0; G.lives--; }
    const res = Store.answer(ok); if (res.goalNow) UI.toast('🎯 Цель дня выполнена!');
    setTimeout(() => { if (!G || G.over) return; G.ans = false; G.q = gCardQ(); UI.renderPage(); }, ok ? 450 : 1300);
  };
})();
