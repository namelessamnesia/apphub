/* Michel — Разборы треков: учебные реконструкции + экранное пианино (играй вместе / повтори партию). */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const PC = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 }, NN = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
  const nm = s => { const m = /^([A-G])(#?)(-?\d)$/.exec(s); return 12 * (+m[3] + 1) + PC[m[1]] + (m[2] ? 1 : 0); };
  // 16 шагов = 1 такт (шаг = 1/16). «.» пауза, «-» продолжить ноту
  const P = s => { const t = s.trim().split(/\s+/), out = []; t.forEach(x => { if (x === '.') out.push(null); else if (x === '-') { const l = out.length - 1; if (l >= 0 && out[l]) out.push({ m: out[l].m, hold: true }); else out.push(null); } else out.push({ m: nm(x) }); }); return out; };
  const BAR = (...b) => [].concat(...b.map(P));
  const LAY = {
    kick: ['🥁', 'Кик', 'Большой барабан: «бум» на каждую долю. Это пульс — под него танцуют и от него считают такт.', 'В жанре обычно «четыре в пол» (бум-бум-бум-бум). Кик часто подстраивают под тональность и подрезают лишний бас, чтобы он не спорил с басовой партией.'],
    hat: ['🔔', 'Хэт', 'Тонкий «тсс» между ударами кика. Даёт ощущение скорости и «шагов».', 'Закрытый хэт — на каждую восьмую или шестнадцатую, открытый — «на оффбит» (между долями кика): так появляется качание.'],
    clap: ['👏', 'Клэп', 'Хлопок: показывает, где вторая и четвёртая доля. Как «хлоп» ладонями в такт.', 'Клэп на 2 и 4 долях — якорь грува. В тёмных жанрах его часто делают коротким и сухим, с небольшой реверберацией.'],
    bass: ['🎸', 'Бас', 'Низкий повторяющийся звук. Его не столько слышно ушами, сколько чувствуешь грудью. Именно он задаёт «настроение».', 'Бас-секвенция из нот лада (здесь — минор) держит гармонию. Саб (синус на октаву ниже) даёт вес, пила + фильтр — зубастость. Лёгкая сатурация делает бас слышимым и на маленьких динамиках.'],
    lead: ['🎹', 'Лид / мелодия', 'Главная «партия», которую запоминает слух: несколько нот, которые легко напеть.', 'Короткая фраза из 4–6 разных нот; повторение + небольшие вариации. Фильтр с открывающимся срезом оживляет её, а задержка (дилей) создаёт эхо.'],
    pad: ['☁️', 'Пэд', 'Длинные мягкие «облака» из нескольких нот сразу. Создают пространство и тревожный фон.', 'Аккорд на весь такт. Медленная атака и долгое затухание. Часто чуть расстроены (детюн) для объёма и пропущены через реверберацию.']
  };
  const MIX = [
    ['Сатурация', 'Это лёгкий «перегруз»: звук слегка искажается, появляются новые обертоны, он становится плотнее, теплее или злее. В треках такого жанра ею «склеивают» кик и бас.'],
    ['Компрессия', 'Компрессор выравнивает громкость: тихое поднимает, громкое прижимает. Сайдчейн — когда бас «приседает» в момент удара кика, чтобы они не мешали друг другу.'],
    ['Тональность', 'Ноты берутся из одного набора (лада). Минор звучит мрачно. Если все ноты в ладу, они не «фальшивят» друг о друга.']
  ];
  const TR = [
    { id: 'nameless', name: 'Nameless', bpm: 125, root: 'A', mood: 'Холодный, механический, давящий. Упор на ритм и тембр, а не на мелодию.', listen: ['Один и тот же басовый ход почти без изменений — гипноз.', 'Кик и бас звучат плотным «кулаком»: слушай, как бас «приседает» под кик.', 'Лид короткий и редкий: пауза важнее нот.'],
      bass: BAR('A1 . A1 A1 . A1 . A1 A1 . A1 . A2 . A1 .', 'A1 . A1 A1 . A1 . G1 G1 . G1 . A1 . E2 .'), lead: BAR('A3 - - . C4 - . . E4 - - - D4 . . .', 'A3 - - . C4 - . . G3 - - - E3 . . .'),
      pad: [['A2', 'E3', 'A3', 'C4'], ['A2', 'E3', 'A3', 'C4']],
      drums: { kick: 'x...x...x...x...', hat: '..x...x...x...x.', clap: '....x.......x...' } },
    { id: 'pledge', name: 'A Pledge', bpm: 118, root: 'A', mood: 'Медленнее и торжественнее. Больше воздуха, длинные ноты, ощущение клятвы.', listen: ['Меньше нот, больше пространства: держи слух на длинных нотах.', 'Пэд меняет аккорд — это «подъём» и «спуск» настроения.', 'Кик мягче и реже, чем в клубном треке.'],
      bass: BAR('A1 - - - . . A1 - F1 - - - . . F1 -', 'C2 - - - . . C2 - G1 - - - . . G1 -'), lead: BAR('E4 - - - D4 - - - C4 - - - B3 - - -', 'A3 - - - C4 - - - E4 - - - A4 - - -'),
      pad: [['A2', 'C3', 'E3', 'A3'], ['F2', 'A2', 'C3', 'F3']],
      drums: { kick: 'x.......x.....x.', hat: '..x...x...x...x.', clap: '........x.......' } },
    { id: 'humanity', name: 'Humanity Gone', bpm: 122, root: 'A', mood: 'Распад и тревога. Нисходящая басовая линия — ощущение «падения».', listen: ['Бас спускается вниз по ступенькам: A → G → F → E → D.', 'Тембр грязный и расстроенный (детюн) — слушай «биения».', 'Лид повисает на одной ноте и только потом сдвигается.'],
      bass: BAR('A1 . . A1 . . A1 . G1 . . G1 . . F1 .', 'F1 . . F1 . . E1 . E1 . . E1 . . D1 E1'), lead: BAR('E4 - - - - - - - F4 - - - E4 - - -', 'D4 - - - - - - - C4 - - - B3 - - -'),
      pad: [['A2', 'C3', 'E3'], ['D2', 'F2', 'A2', 'D3']],
      drums: { kick: 'x...x...x...x..x', hat: 'x.x.x.x.x.x.x.xx', clap: '....x.......x...' } }
  ];
  const KEY = 'michel.trk.v1';
  let T, Sx, tmr, step, nextT, on, mode = 'free', part = 'lead', G = null, hits = 0, tries = 0, lt;
  const LS = () => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } };
  const save = () => { try { const s = LS(); s[T.id] = { bpm: Sx.bpm, tr: Sx.tr, ly: Sx.ly }; localStorage.setItem(KEY, JSON.stringify(s)); } catch (e) { } };
  const fold = m => { while (m < 48) m += 12; while (m > 71) m -= 12; return m; };
  const tonic = () => NN[(PC[T.root] + Sx.tr + 120) % 12];

  /* ---------- звук ---------- */
  const PATCH = {
    bass: { wave: 'sawtooth', o2: 0.7, det: 7, sub: 0.7, cut: 420, res: 5, fenv: 2.2, fd: 0.16, drive: 0.5, vol: 0.5, a: 0.003, d: 0.12, s: 0.6, r: 0.06 },
    lead: { wave: 'sawtooth', o2: 0.6, det: 9, cut: 1700, res: 2, fenv: 1.2, fd: 0.3, vol: 0.28, a: 0.006, d: 0.25, s: 0.5, r: 0.25 },
    pad: { wave: 'sawtooth', o2: 0.8, det: 14, cut: 1100, res: 0.7, vol: 0.09, a: 0.5, d: 0.5, s: 0.8, r: 0.9 },
    key: { wave: 'triangle', o2: 0.5, wave2: 'sawtooth', det: 4, cut: 3200, res: 1, fenv: 1, fd: 0.2, vol: 0.38, a: 0.004, d: 0.3, s: 0.35, r: 0.3 }
  };
  const vo = (p, m, t, dur) => A.voice(Object.assign({}, PATCH[p], { midi: m, dur }), t, A.out());
  function sched(i, t) {
    const sd = 60 / Sx.bpm / 4, k = i % 32, bar = Math.floor(k / 16), s16 = k % 16, L = Sx.ly;
    if (L.kick && T.drums.kick[s16] === 'x') A.kick(t, A.out(), 'tight', 1);
    if (L.hat && T.drums.hat[s16] === 'x') A.hat(t, A.out(), s16 % 4 === 2, 0.7);
    if (L.clap && T.drums.clap[s16] === 'x') A.clap(t, A.out(), 0.8);
    ['bass', 'lead'].forEach(p => {
      const c = T[p][k]; if (!L[p] || !c || c.hold) return;
      let n = 1; while (T[p][k + n] && T[p][k + n].hold && k + n < 32) n++;
      vo(p, c.m + Sx.tr, t, sd * n * 0.92);
    });
    if (L.pad && s16 === 0) T.pad[bar].forEach(n => vo('pad', nm(n) + Sx.tr, t, sd * 15));
    setTimeout(() => lit(k), Math.max(0, (t - A.now()) * 1000));
  }
  function lit(k) {
    if (!on) return; step = k;
    document.querySelectorAll('#steps i').forEach((e, j) => e.classList.toggle('on', j === k));
    if (mode === 'follow') { const c = T[part][k]; paintKeys(c && !c.hold ? fold(c.m + Sx.tr) : null); }
  }
  function tick() { const now = A.now(); while (nextT < now + 0.15) { sched(step_i, nextT); step_i++; nextT += 60 / Sx.bpm / 4; } }
  let step_i = 0;
  function play() {
    A.init(); if (A.ctx().state === 'suspended') A.ctx().resume();
    on = true; step_i = 0; nextT = A.now() + 0.08; hits = 0; tries = 0; tmr = setInterval(tick, 25); tick(); paintPlay();
  }
  function stop(report) {
    clearInterval(tmr); on = false; paintPlay(); paintKeys(null);
    document.querySelectorAll('#steps i').forEach(e => e.classList.remove('on'));
    if (report && mode === 'follow' && tries) { const m = $('#kmsg'); if (m) m.textContent = 'Попал в ноту: ' + hits + ' из ' + tries + ' нажатий.'; }
  }

  /* ---------- пианино ---------- */
  const WH = [0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23];
  function keys() {
    let h = '<div class="tkeys" id="tkeys">';
    WH.forEach(o => { h += '<div class="tk" data-m="' + (48 + o) + '"><span>' + (o % 12 === 0 || [9].includes(o % 12) ? NN[o % 12] + (3 + Math.floor(o / 12)) : NN[o % 12]) + '</span></div>'; });
    [1, 3, 6, 8, 10, 13, 15, 18, 20, 22].forEach(o => { const w = WH.indexOf(o - 1); h += '<div class="tk blk" data-m="' + (48 + o) + '" style="left:' + ((w + 1) * 100 / 14 - 2.4) + '%"></div>'; });
    return h + '</div>';
  }
  const paintKeys = (m, cls) => document.querySelectorAll('#tkeys .tk').forEach(e => { e.classList.toggle('want', m !== null && +e.dataset.m === m); e.classList.remove('bad', 'good'); });
  function flash(m, c) { const e = document.querySelector('#tkeys .tk[data-m="' + m + '"]'); if (e) { e.classList.add(c); setTimeout(() => e.classList.remove(c), 260); } }
  function down(e) {
    const k = e.target.closest && e.target.closest('.tk'); if (!k) return; e.preventDefault();
    A.init(); const m = +k.dataset.m; vo('key', m, A.now() + 0.01, 0.4); k.classList.add('dn'); setTimeout(() => k.classList.remove('dn'), 160);
    if (mode === 'follow' && on) { tries++; const c = T[part][step], p = T[part][(step + 31) % 32]; const ok = [c, p].some(x => x && fold(x.m + Sx.tr) === m); if (ok) hits++; flash(m, ok ? 'good' : 'bad'); }
    if (mode === 'game') gameKey(m);
  }

  /* ---------- игра «Повтори партию» ---------- */
  function seqOf(n) { const out = []; T[part].forEach(c => { if (c && !c.hold) { const m = fold(c.m + Sx.tr); if (!out.length || out[out.length - 1] !== m) out.push(m); } }); return out.slice(0, n); }
  const gm = s => { const e = $('#kmsg'); if (e) e.innerHTML = s; };
  function gameStart(n) {
    A.init(); G = { n: n, seq: seqOf(n), pos: 0, phase: 'show' }; gm('Слушай и смотри на клавиши… (' + n + ' нот)'); let i = 0;
    const next = () => {
      if (!G || G.phase !== 'show') return;
      if (i >= G.seq.length) { G.phase = 'in'; G.pos = 0; paintKeys(null); gm('Теперь ты: повтори ноты по порядку.'); return; }
      const m = G.seq[i++]; vo('key', m, A.now() + 0.01, 0.4); paintKeys(m); setTimeout(next, 520);
    };
    setTimeout(next, 400);
  }
  function gameKey(m) {
    if (!G || G.phase !== 'in') return;
    if (m === G.seq[G.pos]) { flash(m, 'good'); G.pos++; if (G.pos === G.seq.length) { G.phase = 'idle'; const r = Store.answer(true); Store.addXP(2); Store.save(); gm('✓ Верно! Нот: ' + G.n + '. <button class="chip on" data-a="trkg" data-v="' + (G.n + 1) + '">Дальше: ' + (G.n + 1) + (G.n + 1 < 5 ? ' ноты' : ' нот') + '</button>'); if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); } }
    else { flash(m, 'bad'); G.phase = 'idle'; Store.answer(false); const want = A.mname(G.seq[G.pos]); gm('Не та нота. Нужна была <b>' + want + '</b>. <button class="chip on" data-a="trkg" data-v="' + G.n + '">Ещё раз</button> <button class="chip sq" data-a="trkg" data-v="' + Math.max(2, G.n - 1) + '">Проще</button>'); }
  }
  ACT.trkg = el => { mode = 'game'; setModeUI(); gameStart(+el.dataset.v); };

  /* ---------- экраны ---------- */
  function listPage() {
    return '<h1>Разборы треков</h1><div class="sub">Разбираем любимые треки на слои: что играет кик, бас, лид и пэд, зачем нужны сатурация и компрессия — и повторяем партии на экранном пианино.</div>' +
      '<div class="card warn mt"><b>Честно о нотах</b><div class="sub small">Это учебные реконструкции «в духе трека» (по жанру и общему характеру), а не нота-в-ноту. Чтобы разобрать точно, подстрой темп и тональность по оригиналу (в FL Studio — Edit → Tempo detect) и сверяй на слух. Пришлёшь MIDI или скрины партий — сделаю точную версию.</div></div>' +
      TR.map(t => '<div class="card tap mt" data-a="trkopen" data-v="' + t.id + '"><h3>' + esc(t.name) + '</h3><div class="sub small">' + esc(t.mood) + '</div><div class="sub small">~' + t.bpm + ' BPM · ' + t.root + ' минор · 6 слоёв</div></div>').join('');
  }
  function trackPage() {
    const L = Sx.ly;
    return '<h1>' + esc(T.name) + '</h1><div class="sub">' + esc(T.mood) + '</div>' +
      '<div class="card mt"><div class="row sb"><b>Темп</b><span><button class="chip sq" data-a="trkbpm" data-v="-2">−</button> <b id="bpmv">' + Sx.bpm + '</b> BPM <button class="chip sq" data-a="trkbpm" data-v="2">+</button></span></div>' +
      '<div class="row sb" style="margin-top:8px"><b>Тональность</b><span><button class="chip sq" data-a="trktr" data-v="-1">−</button> <b id="tonv">' + tonic() + ' минор</b> <button class="chip sq" data-a="trktr" data-v="1">+</button></span></div>' +
      '<div class="tsteps" id="steps">' + '<i></i>'.repeat(32) + '</div>' +
      '<div class="chips" id="chips">' + Object.keys(LAY).map(k => '<button class="chip' + (L[k] ? ' on' : '') + '" data-a="trklayer" data-v="' + k + '">' + LAY[k][0] + ' ' + LAY[k][1] + '</button>').join('') + '</div>' +
      '<button class="chip on" id="pbtn" data-a="trkplay" style="width:100%;margin-top:12px;padding:14px;font-size:16px;font-weight:600">▶ Играть</button><div class="sub small" style="margin-top:6px">Включай и выключай слои по ходу — так слышно, что делает каждый.</div></div>' +
      '<div class="card mt"><h3>Что слушать</h3>' + T.listen.map(x => '<div class="sub" style="margin:6px 0">• ' + esc(x) + '</div>').join('') + '</div>' +
      '<h2 style="margin-top:20px">Слои простыми словами</h2>' + Object.keys(LAY).map(k => '<div class="card mt"><b>' + LAY[k][0] + ' ' + esc(LAY[k][1]) + '</b><p class="sub" style="margin:6px 0 4px"><b>Просто:</b> ' + esc(LAY[k][2]) + '</p><p class="sub small" style="margin:0"><b>Как музыканту:</b> ' + esc(LAY[k][3]) + '</p></div>').join('') +
      '<h2 style="margin-top:20px">Сведение и тональность</h2>' + MIX.map(x => '<div class="card mt"><b>' + esc(x[0]) + '</b><p class="sub" style="margin:6px 0 0">' + esc(x[1]) + '</p></div>').join('') +
      '<h2 style="margin-top:20px" id="piano">Пианино: повторяй партию</h2><div class="sub">Белые клавиши — ноты C D E F G A B, чёрные — диезы. Подписаны ноты A и C.</div>' +
      '<div class="card mt"><div class="chips" id="modes"><button class="chip" data-a="trkmode" data-v="free">Свободно</button><button class="chip" data-a="trkmode" data-v="follow">Играй с треком</button><button class="chip" data-a="trkmode" data-v="game">Игра: повтори</button></div>' +
      '<div class="chips" style="margin-top:8px"><button class="chip" data-a="trkpart" data-v="lead">Партия: лид</button><button class="chip" data-a="trkpart" data-v="bass">Партия: бас</button></div>' +
      '<div class="sub small" id="mhelp" style="margin:10px 0 6px"></div><div id="kmsg" class="tmsg"></div>' + keys() + '</div>';
  }
  const HELP = { free: 'Просто играй и слушай. Звук — пианино-синт.', follow: 'Запусти «Играть»: нужная клавиша подсвечивается в такт. Нажимай её вовремя — в конце получишь счёт.', game: 'Приложение играет несколько нот партии — повтори их по порядку. Каждый раз на одну ноту длиннее.' };
  function setModeUI() {
    document.querySelectorAll('#modes .chip').forEach(e => e.classList.toggle('on', e.dataset.v === mode));
    document.querySelectorAll('[data-a="trkpart"]').forEach(e => e.classList.toggle('on', e.dataset.v === part));
    const h = $('#mhelp'); if (h) h.textContent = HELP[mode]; paintKeys(null);
    if (mode === 'game' && !(G && G.phase)) gm('<button class="chip on" data-a="trkg" data-v="3">Начать: 3 ноты</button>');
    else if (mode !== 'game') { G = null; gm(''); }
  }
  function paintPlay() { const b = $('#pbtn'); if (b) b.textContent = on ? '■ Стоп' : '▶ Играть'; }

  ACT.trk = () => { UI.push(listPage); };
  ACT.trkopen = el => {
    T = TR.find(t => t.id === el.dataset.v); const s = LS()[T.id] || {};
    Sx = { bpm: s.bpm || T.bpm, tr: s.tr || 0, ly: s.ly || { kick: 1, hat: 1, clap: 1, bass: 1, lead: 1, pad: 1 } };
    mode = 'free'; part = 'lead'; G = null; on = false; A.init();
    UI.push(trackPage); setTimeout(() => {
      const p = $('#page'); if (!p) return; p.addEventListener('pointerdown', down); setModeUI();
      lt = setInterval(() => Store.labMinute(), 60000);
      UI.cleanup = () => { clearInterval(lt); clearInterval(tmr); on = false; save(); p.removeEventListener('pointerdown', down); G = null; };
    }, 0);
  };
  ACT.trkplay = () => { on ? stop(true) : play(); };
  ACT.trkbpm = el => { Sx.bpm = Math.max(70, Math.min(160, Sx.bpm + (+el.dataset.v))); $('#bpmv').textContent = Sx.bpm; };
  ACT.trktr = el => { Sx.tr = Math.max(-6, Math.min(6, Sx.tr + (+el.dataset.v))); $('#tonv').textContent = tonic() + ' минор'; };
  ACT.trklayer = el => { const k = el.dataset.v; Sx.ly[k] = Sx.ly[k] ? 0 : 1; el.classList.toggle('on', !!Sx.ly[k]); };
  ACT.trkmode = el => { if (on) stop(); G = null; mode = el.dataset.v; setModeUI(); };
  ACT.trkpart = el => { part = el.dataset.v; G = null; setModeUI(); };
  window.TRK = { TR, P };
})();
