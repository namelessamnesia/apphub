/* Michel — Драм-машина: TR-808 / TR-909 (барабаны) + TB-303 (басовая линия), стили, игры. Звук синтезируется в браузере (похоже по характеру, не сэмплы). */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const ROWS = [['k', 'Кик'], ['s', 'Снейр'], ['c', 'Клэп'], ['h', 'Хэт'], ['o', 'Откр. хэт'], ['t', 'Том']];
  const NT = [null, 33, 36, 38, 40, 43, 45, 48];   // A1 C2 D2 E2 G2 A2 C3 — минорная пентатоника, чтобы всё звучало «в ладу»
  const NN = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'], mn = m => NN[m % 12] + (Math.floor(m / 12) - 1);
  const G0 = o => { const g = {}; ROWS.forEach(r => { g[r[0]] = (o[r[0]] || '................').split('').map(c => c === 'x' ? 1 : 0); }); return g; };
  const STY = [
    { id: 'house', name: 'Хаус / техно «четыре в пол»', bpm: 126, m: '909', g: { k: 'x...x...x...x...', c: '....x.......x...', h: 'x.x.x.x.x.x.x.x.', o: '..x...x...x...x.' }, txt: 'Кик бьёт на каждую долю — как ровный шаг. Хэт «между» киками даёт качание. Клэп на 2 и 4 долях. Это основа клубной музыки; бас и мелодия живут между киками.' },
    { id: 'electro', name: 'Электро (Detroit, Kraftwerk)', bpm: 128, m: '808', g: { k: 'x..x......x.x...', s: '....x.......x...', h: 'x.x.x.x.x.x.x.x.' }, txt: 'Кик «спотыкается»: не ровные удары, а синкопа (смещение на слабые доли). Звучит как робот, который танцует. Любимый звук драм-машины TR-808.' },
    { id: 'italo', name: 'Итало-диско', bpm: 120, m: '909', g: { k: 'x...x...x...x...', s: '....x.......x...', c: '....x.......x...', h: 'xxxxxxxxxxxxxxxx', o: '..x...x...x...x.' }, txt: 'Ровный кик, снейр с клэпом вместе на 2 и 4, бегущие шестнадцатые хэты — «блестящий» ритм. Поверх него живёт бегущий октавный бас.' },
    { id: 'dark', name: 'Дарк-диско / EBM', bpm: 118, m: '909', g: { k: 'x...x...x...x..x', c: '....x.......x...', h: 'x.x.x.x.x.x.x.xx', t: '...........x...x' }, txt: 'Тяжёлый ровный кик + сухой клэп, лишний «хвостик» на последней доле и том в конце такта — ощущение марша. Тёмный бас и жёсткая сатурация делают остальное.' },
    { id: 'down', name: 'Даунтемпо / трип-хоп', bpm: 85, m: '808', g: { k: 'x.......x..x....', s: '........x.......', h: 'x.x.x.x.x.x.x.x.' }, txt: 'Медленно и тяжело: кик и снейр редкие, воздух между ними. Чем меньше ударов — тем больше напряжения.' },
    { id: 'trap', name: 'Хип-хоп / трэп на 808', bpm: 140, m: '808', g: { k: 'x..x..x...x.....', s: '........x.......', c: '........x.......', h: 'xxxxxxxxxxxxxxxx' }, txt: 'Длинный гудящий кик 808 работает как бас. Снейр один на счёт «3», а хэты бегут частыми шестнадцатыми.' }
  ];
  const ACID = [[33, 0, 0], [33, 0, 0], [45, 1, 0], [33, 0, 1], [36, 0, 0], [33, 1, 0], [40, 0, 1], [43, 0, 0], [33, 0, 0], [33, 0, 0], [48, 1, 0], [45, 0, 1], [40, 0, 0], [36, 1, 0], [38, 0, 1], [33, 0, 0]].map(x => ({ m: x[0], a: x[1], s: x[2] }));
  const MACH = {
    '808': ['TR-808', 'Roland TR-808 (1980). Звук рождался в аналоговых схемах. Кик — длинный «бум» с гулом, как будто басовая нота; хэты — металлический «цык»; клэп — мягкий.', 'Основа электро, хип-хопа, майами-баса и трэпа. Длинный кик можно подстроить под тональность и использовать как бас.'],
    '909': ['TR-909 (1983)'.replace(' (1983)', ''), 'Roland TR-909 (1983). Барабаны аналоговые, тарелки и хэты — на цифровых записях. Звук резче и жёстче, чем у 808: кик короткий и «бьющий», снейр шумный.', 'Основа хауса и техно. Кик 909 легко прогнать через сатурацию и компрессию — он держит весь клубный ритм.']
  };
  const KEY = 'michel.drm.v1';
  let ctx, nb, Sx, st = {}, tmr, on = false, step_i = 0, nextT = 0, opt = {}, GM = null, lt, prevF = 0;

  /* ---------- состояние ---------- */
  const defState = () => ({ mach: '808', bpm: 126, sw: 0, grid: G0(STY[0].g), acid: ACID.map(x => ({ m: x.m, a: x.a, s: x.s })), acidOn: 1, drumsOn: 1, p: { kd: 1, kt: 0, ss: 1, cut: 700, res: 0.7, env: 0.6, dec: 0.25, saw: 1 } });
  const load = () => { const d = defState(); try { const s = JSON.parse(localStorage.getItem(KEY)); if (s && s.grid && s.acid) { Object.assign(d, s); d.p = Object.assign(defState().p, s.p); } } catch (e) { } return d; };
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(Sx)); } catch (e) { } };

  /* ---------- звук ---------- */
  const noise = (t, d) => { const s = ctx.createBufferSource(); s.buffer = nb; s.loop = true; s.start(t, Math.random()); s.stop(t + d); return s; };
  function lvl(g, t, peak, dec, att) { g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(peak, t + (att || 0.002)); g.gain.exponentialRampToValueAtTime(0.0001, t + dec); }
  function osc(type, f0, f1, sw, t, dec, peak, out) { const o = ctx.createOscillator(), g = ctx.createGain(); o.type = type; o.frequency.setValueAtTime(f0, t); if (f1) o.frequency.exponentialRampToValueAtTime(f1, t + sw); lvl(g, t, peak, dec); o.connect(g); g.connect(out); o.start(t); o.stop(t + dec + 0.05); }
  function nz(type, freq, q, t, dec, peak, out) { const n = noise(t, dec + 0.05), f = ctx.createBiquadFilter(), g = ctx.createGain(); f.type = type; f.frequency.value = freq; f.Q.value = q; lvl(g, t, peak, dec, 0.001); n.connect(f); f.connect(g); g.connect(out); }
  function hit(r, t, m, v) {
    const out = A.out(), P = Sx.p, k = Math.pow(2, P.kt / 12), n8 = m === '808';
    if (r === 'k') {
      if (n8) osc('sine', 150 * k, 46 * k, 0.04, t, 0.95 * P.kd, 0.95 * v, out);
      else { const sh = A.shaper('soft', 0.5), g = ctx.createGain(); g.gain.value = 0.8; sh.connect(g); g.connect(out); osc('sine', 270 * k, 50 * k, 0.045, t, 0.38 * P.kd, 1.0 * v, sh); nz('highpass', 3000, 0.7, t, 0.02, 0.3 * v, out); }
    } else if (r === 's') {
      osc('triangle', n8 ? 180 : 200, n8 ? 160 : 150, 0.08, t, n8 ? 0.14 : 0.1, 0.5 * v, out); if (n8) osc('triangle', 330, 0, 0, t, 0.1, 0.25 * v, out);
      nz('highpass', n8 ? 1800 : 1000, 0.7, t, n8 ? 0.2 : 0.28, (n8 ? 0.4 : 0.6) * P.ss * v, out);
    } else if (r === 'c') {
      [0, 0.011, 0.022, 0.033].forEach((dt, i) => nz('bandpass', n8 ? 1100 : 1400, 1.2, t + dt, i === 3 ? (n8 ? 0.16 : 0.25) : 0.012, 0.6 * v, out));
    } else if (r === 'h' || r === 'o') {
      const g = ctx.createGain(), hp = ctx.createBiquadFilter(), dec = r === 'h' ? (n8 ? 0.04 : 0.05) : (n8 ? 0.3 : 0.45); hp.type = 'highpass'; hp.frequency.value = n8 ? 7000 : 8500; lvl(g, t, 0.16 * v, dec, 0.001); g.connect(hp); hp.connect(out);
      [205.3, 297, 332, 395, 514, 547].forEach(f => { const o = ctx.createOscillator(); o.type = 'square'; o.frequency.value = f * 2; o.connect(g); o.start(t); o.stop(t + dec + 0.05); });
    } else if (r === 't') {
      osc('sine', n8 ? 200 : 180, n8 ? 110 : 100, 0.15, t, n8 ? 0.4 : 0.28, 0.7 * v, out); if (!n8) nz('highpass', 3000, 0.7, t, 0.015, 0.2 * v, out);
    }
  }
  function acid(c, t, sd, nextSlide) {
    const P = opt.p || Sx.p, f = 440 * Math.pow(2, (c.m - 69) / 12), o = ctx.createOscillator(), lp = ctx.createBiquadFilter(), g = ctx.createGain(), sh = A.shaper('soft', 0.5);
    o.type = P.saw ? 'sawtooth' : 'square'; const gate = nextSlide ? sd * 1.12 : sd * 0.6;
    if (c.s && prevF) { o.frequency.setValueAtTime(prevF, t); o.frequency.exponentialRampToValueAtTime(f, t + 0.06); } else o.frequency.setValueAtTime(f, t);
    prevF = f; lp.type = 'lowpass'; lp.Q.value = 1 + P.res * 17; const base = P.cut, top = Math.min(14000, base * Math.pow(2, P.env * (c.a ? 5.5 : 4))), dec = c.a ? Math.min(P.dec, 0.12) : P.dec;
    lp.frequency.setValueAtTime(top, t); lp.frequency.exponentialRampToValueAtTime(base, t + dec);
    const pk = c.a ? 0.5 : 0.3; g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(pk, t + 0.005); g.gain.setValueAtTime(pk, t + gate); g.gain.exponentialRampToValueAtTime(0.0001, t + gate + 0.06);
    o.connect(lp); lp.connect(sh); sh.connect(g); g.connect(A.out()); o.start(t); o.stop(t + gate + 0.1);
  }
  function live() { if (!(opt.main && Sx)) return; opt.grid = Sx.grid; opt.bpm = Sx.bpm; opt.mach = Sx.mach; if (opt.live) { opt.drums = Sx.drumsOn; opt.acid = Sx.acidOn && !GM; } }
  function sched(i, t) {
    live();
    const o = opt, g = o.grid, s = i % 16, sd = 60 / o.bpm / 4, tt = t + (s % 2 ? Sx.sw / 100 * sd : 0);
    if (o.drums) ROWS.forEach(r => { if (g[r[0]][s]) hit(r[0], tt, o.mach, r[0] === 'h' && s % 4 ? 0.6 : 1); });
    if (o.acid) { const al = o.acidLine || Sx.acid, c = al[s]; if (c.m) acid(c, tt, sd, al[(s + 1) % 16].s && al[(s + 1) % 16].m); else prevF = 0; }
    setTimeout(() => ph(s), Math.max(0, (tt - ctx.currentTime) * 1000));
  }
  function ph(s) { if (!on) return; document.querySelectorAll('.dc.ph,.ac.ph').forEach(e => e.classList.remove('ph')); document.querySelectorAll('[data-i="' + s + '"]').forEach(e => { if (e.classList.contains('dc') || e.classList.contains('ac')) e.classList.add('ph'); }); }
  function tick() { while (nextT < ctx.currentTime + 0.15) { if (step_i >= opt.steps) { setTimeout(stop, 600); clearInterval(tmr); return; } sched(step_i, nextT); step_i++; nextT += 60 / opt.bpm / 4; } }
  function start(o) { A.init(); ctx = A.ctx(); if (ctx.state === 'suspended') ctx.resume(); if (!nb) { nb = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate); const d = nb.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; } stop(); opt = Object.assign({ steps: 1e9 }, o); on = true; step_i = 0; prevF = 0; nextT = ctx.currentTime + 0.08; tmr = setInterval(tick, 25); tick(); paintPlay(); }
  function stop() { clearInterval(tmr); on = false; paintPlay(); document.querySelectorAll('.ph').forEach(e => e.classList.remove('ph')); }
  const playMain = () => start({ grid: Sx.grid, bpm: Sx.bpm, mach: Sx.mach, drums: Sx.drumsOn, acid: Sx.acidOn && !GM });
  function nextBarSync() { /* ритм не прерывается: новый рисунок подхватывается со следующего шага */ }
  function paintPlay() { const b = $('#dplay'); if (b) b.textContent = on && opt.main ? '■ Стоп' : '▶ Играть'; }

  /* ---------- экран ---------- */
  const sl = (id, lab, min, max, step, v) => '<label class="dsl"><span>' + lab + '</span><input type="range" id="' + id + '" min="' + min + '" max="' + max + '" step="' + step + '" value="' + v + '"></label>';
  function cells(r) { return Sx.grid[r].map((v, i) => '<i class="dc' + (v ? ' on' : '') + (i % 4 === 0 ? ' b4' : '') + '" data-r="' + r + '" data-i="' + i + '"></i>').join(''); }
  function acidHtml() {
    return [0, 1].map(h => '<div class="a8">' + Sx.acid.slice(h * 8, h * 8 + 8).map((c, j) => { const i = h * 8 + j; return '<div class="ac" data-i="' + i + '"><button class="an' + (c.m ? ' on' : '') + '" data-i="' + i + '">' + (c.m ? mn(c.m) : '–') + '</button><button class="aa' + (c.a ? ' on' : '') + '" data-i="' + i + '">A</button><button class="as' + (c.s ? ' on' : '') + '" data-i="' + i + '">S</button></div>'; }).join('') + '</div>').join('');
  }
  function page() {
    const P = Sx.p;
    return '<h1>Драм-машина</h1><div class="sub">Собирай ритм клетками: 16 шагов = один такт. Выбери «машину» — звук меняется. Внизу — басовый секвенсор 303 и игры.</div>' +
      '<div class="card mt"><div class="chips" id="dm"><button class="chip" data-a="drmmach" data-v="808">TR-808</button><button class="chip" data-a="drmmach" data-v="909">TR-909</button></div><div class="sub" id="minfo" style="margin-top:10px"></div></div>' +
      '<div class="card mt"><div class="row sb"><b>Темп</b><span><button class="chip sq" data-a="drmbpm" data-v="-2">−</button> <b id="dbpm">' + Sx.bpm + '</b> BPM <button class="chip sq" data-a="drmbpm" data-v="2">+</button></span></div>' +
      '<div class="row sb" style="margin-top:8px"><b>Свинг</b><span><button class="chip sq" data-a="drmsw" data-v="-5">−</button> <b id="dsw">' + Sx.sw + '</b>% <button class="chip sq" data-a="drmsw" data-v="5">+</button></span></div>' +
      '<div class="sub small" style="margin-top:6px">Свинг — лёгкое «запаздывание» каждого второго шага: ритм перестаёт быть механическим и начинает «качать».</div>' +
      '<div class="drid" id="dgrid">' + ROWS.map(r => '<div class="drow"><span class="dl">' + r[1] + '</span><div class="dcs">' + cells(r[0]) + '</div></div>').join('') + '</div>' +
      '<div class="chips"><button class="chip" id="ddr" data-a="drmtog" data-v="drumsOn">Барабаны</button><button class="chip" id="dac" data-a="drmtog" data-v="acidOn">Бас 303</button><button class="chip" data-a="drmclr">Очистить</button></div>' +
      '<button class="chip on" id="dplay" data-a="drmplay" style="width:100%;margin-top:12px;padding:14px;font-size:16px;font-weight:600">▶ Играть</button></div>' +
      '<div class="card mt"><b>Настройка звука</b>' + sl('p_kd', 'Кик: длина', 0.4, 1.6, 0.05, P.kd) + sl('p_kt', 'Кик: высота (полутона)', -6, 6, 1, P.kt) + sl('p_ss', 'Снейр: «шум»', 0.3, 1.6, 0.05, P.ss) + '<div class="sub small">Длинный низкий кик 808 звучит как бас. Короткий высокий — как «щелчок».</div></div>' +
      '<h2 style="margin-top:20px">Стили</h2><div class="sub">Нажми — загружу ритм, потом крути клетки и слушай разницу.</div><div class="chips" id="dst">' + STY.map(s => '<button class="chip" data-a="drmsty" data-v="' + s.id + '">' + esc(s.name) + '</button>').join('') + '</div><div class="card mt sub" id="stxt">Выбери стиль — расскажу, как устроен ритм.</div>' +
      '<h2 style="margin-top:20px">TB-303: басовая линия</h2><div class="sub">303 — это не барабан, а <b>басовый синтезатор</b> (Roland, 1981). Из него родился «кислотный» звук (acid): бегущий бас с «квакающим» фильтром. Тапни ноту, чтобы сменить её; <b>A</b> — акцент (громче и резче), <b>S</b> — слайд (плавный перелёт к следующей ноте).</div>' +
      '<div class="card mt" id="a303">' + acidHtml() + '<div class="chips"><button class="chip" data-a="drmwave" id="dwv"></button><button class="chip" data-a="drmacidpre">Новая линия</button></div>' +
      sl('p_cut', 'Срез фильтра (светлее / темнее)', 150, 2500, 10, P.cut) + sl('p_res', 'Резонанс (больше «кваканья»)', 0, 1, 0.02, P.res) + sl('p_env', 'Раскрытие фильтра (env mod)', 0, 1, 0.02, P.env) + sl('p_dec', 'Затухание ноты', 0.08, 0.6, 0.01, P.dec) + '</div>' +
      '<div class="card mt"><b>Простыми словами</b><p class="sub" style="margin:6px 0">• <b>Фильтр</b> убирает верхние частоты: чем ниже срез — тем глуше звук.<br>• <b>Резонанс</b> подчёркивает частоту среза — появляется «вау» и «квак».<br>• Когда срез быстро открывается и закрывается на каждой ноте, получается знакомое «уа-уа» 303.<br>• <b>Акцент</b> + <b>слайд</b> — вот и вся магия acid.</p></div>' +
      '<h2 style="margin-top:20px">Игры</h2><div class="card mt" id="gbox"></div>';
  }
  const paint = () => {
    document.querySelectorAll('#dm .chip').forEach(e => e.classList.toggle('on', e.dataset.v === Sx.mach));
    const mm = MACH[Sx.mach]; if (!$('#minfo')) return; $('#minfo').innerHTML = '<b>' + mm[0] + '</b><br>' + esc(mm[1]) + '<br><span class="small">' + esc(mm[2]) + '</span>';
    const e1 = $('#ddr'), e2 = $('#dac'); if (!e1) return; e1.classList.toggle('on', !!Sx.drumsOn); e2.classList.toggle('on', !!Sx.acidOn); $('#dwv').textContent = 'Волна: ' + (Sx.p.saw ? 'пила' : 'квадрат');
  };
  function gbox(h) { const e = $('#gbox'); if (e) e.innerHTML = h; }
  function gameMenu() { gbox('<div class="chips" style="margin-top:0"><button class="chip on" data-a="drmbuild">Собери бит по стилю</button><button class="chip on" data-a="drmab">808 или 909?</button></div><div class="sub small" style="margin-top:8px">«Собери бит»: слушаешь образец стиля и повторяешь его клетками. «808 или 909?»: учим ухо отличать машины.</div>'); }

  /* ---------- игра: собери бит ---------- */
  function build(sty) {
    stop(); const s = sty || STY[Math.floor(Math.random() * STY.length)]; GM = { t: 'b', s: s, tg: G0(s.g), h: 0, back: JSON.stringify(Sx.grid) };
    Sx.grid = G0({}); Sx.bpm = s.bpm; Sx.mach = s.m; ROWS.forEach(r => { const e = document.querySelector('.dcs'); }); redraw(); bg();
  }
  function redraw() { const g = $('#dgrid'); if (g) g.innerHTML = ROWS.map(r => '<div class="drow"><span class="dl">' + r[1] + '</span><div class="dcs">' + cells(r[0]) + '</div></div>').join(''); if ($('#dbpm')) $('#dbpm').textContent = Sx.bpm; paint(); GM && (GM.t === 'b' || GM.t === 'g') && hintPaint(); }
  function bg() { gbox('<b>Задача: ' + esc(GM.s.name) + '</b><div class="sub small" style="margin:4px 0 8px">Машина ' + MACH[GM.s.m][0] + ', ' + GM.s.bpm + ' BPM. Послушай образец (он играет два такта), затем собери такой же ритм в сетке выше и нажми «Проверить».</div><div class="chips" style="margin-top:0"><button class="chip" data-a="drmtarget">▶ Образец</button><button class="chip" data-a="drmhint">💡 Подсказка ' + GM.h + '/3</button><button class="chip on" data-a="drmcheck">Проверить</button></div><div id="gres" class="sub" style="margin-top:8px"></div><div class="chips"><button class="chip" data-a="drmgend">Выйти из игры</button></div>'); }
  function hintPaint() { const g = GM; document.querySelectorAll('.dc').forEach(e => e.classList.remove('hint')); if (!g || (g.t !== 'b' && g.t !== 'g')) return; if (g.t === 'g') g.tg = g.gtg; const rows = [['k'], ['s', 'c'], ['h', 'o', 't']]; for (let n = 0; n < g.h; n++) rows[n].forEach(r => g.tg[r].forEach((v, i) => { if (v) { const e = document.querySelector('.dc[data-r="' + r + '"][data-i="' + i + '"]'); if (e) e.classList.add('hint'); } })); }
  function check() {
    const g = GM; let tp = 0, fp = 0, fn = 0, miss = [];
    ROWS.forEach(r => { const k = r[0], lost = [], extra = []; for (let i = 0; i < 16; i++) { const a = Sx.grid[k][i], b = g.tg[k][i]; if (a && b) tp++; else if (a) { fp++; extra.push(i + 1); } else if (b) { fn++; lost.push(i + 1); } } if (lost.length) miss.push(r[1] + ': не хватает шагов ' + lost.join(', ')); if (extra.length) miss.push(r[1] + ': лишние шаги ' + extra.join(', ')); });
    const sc = tp + fp + fn ? tp / (tp + fp + fn) : 0, ok = sc >= 0.85, res = Store.answer(ok); Store.addXP(ok ? 3 : 0); Store.save();
    $('#gres').innerHTML = (ok ? '<b style="color:#8be28b">✓ Похоже! ' : '<b style="color:#ff6b5e">Совпало ' ) + Math.round(sc * 100) + '%</b> ' + (ok ? 'Ты собрал этот стиль.' : '') + '<br>' + (miss.length ? miss.map(esc).join('<br>') : '') + '<div class="sub small" style="margin-top:6px">' + esc(g.s.txt) + '</div>' + (ok ? '<button class="chip on" data-a="drmbuild" style="margin-top:8px">Ещё стиль</button>' : '');
    if (res && res.goalNow) UI.toast('🎯 Цель дня выполнена!');
  }
  /* ---------- игра: 808 или 909 ---------- */
  function ab() { stop(); GM = { t: 'a', m: Math.random() < 0.5 ? '808' : '909', done: 0 }; gbox('<b>Какая это машина?</b><div class="sub small" style="margin:4px 0 8px">Послушай короткий ритм и выбери. Подсказка: у 808 кик длинный и гудящий, у 909 — короткий и ударный.</div><div class="chips" style="margin-top:0"><button class="chip" data-a="drmabplay">▶ Слушать</button></div><div class="chips"><button class="chip" data-a="drmabans" data-v="808">TR-808</button><button class="chip" data-a="drmabans" data-v="909">TR-909</button></div><div id="gres" class="sub" style="margin-top:8px"></div>'); }
  function abAns(v) { if (!GM || GM.t !== 'a' || GM.done) return; GM.done = 1; const ok = v === GM.m, r = Store.answer(ok); Store.addXP(ok ? 1 : 0); Store.save(); $('#gres').innerHTML = (ok ? '<b style="color:#8be28b">✓ Верно!</b> ' : '<b style="color:#ff6b5e">Это была ' + MACH[GM.m][0] + '.</b> ') + '<div class="sub small">' + (GM.m === '808' ? 'Длинный гудящий кик, мягкий клэп, глуховатый снейр — характер 808.' : 'Короткий бьющий кик, шумный яркий снейр и блестящие хэты — характер 909.') + '</div><button class="chip on" data-a="drmab" style="margin-top:8px">Ещё раз</button>'; if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); }

  /* ---------- действия ---------- */
  function down(e) {
    const t = e.target, c = t.closest && t.closest('.dc');
    if (c) { e.preventDefault(); A.init(); ctx = A.ctx(); const r = c.dataset.r, i = +c.dataset.i; Sx.grid[r][i] = Sx.grid[r][i] ? 0 : 1; c.classList.toggle('on', !!Sx.grid[r][i]); if (Sx.grid[r][i]) { if (!nb) start({ grid: G0({}), bpm: 100, mach: Sx.mach, steps: 0 }); hit(r, ctx.currentTime + 0.01, Sx.mach, 1); } save(); return; }
    const b = t.closest && t.closest('.an,.aa,.as'); if (b) {
      e.preventDefault(); const i = +b.dataset.i, c2 = Sx.acid[i]; A.init(); ctx = A.ctx();
      if (b.classList.contains('an')) { const k = (NT.indexOf(c2.m || null) + 1) % NT.length; c2.m = NT[k] || 0; b.textContent = c2.m ? mn(c2.m) : '–'; b.classList.toggle('on', !!c2.m); if (c2.m) { if (!nb) start({ grid: G0({}), bpm: 100, mach: Sx.mach, steps: 0 }); prevF = 0; acid(c2, ctx.currentTime + 0.01, 0.25, 0); } }
      else if (b.classList.contains('aa')) { c2.a = c2.a ? 0 : 1; b.classList.toggle('on', !!c2.a); } else { c2.s = c2.s ? 0 : 1; b.classList.toggle('on', !!c2.s); }
      save();
    }
  }
  function inp(e) { const id = e.target.id; if (!id || id.indexOf('p_') !== 0) return; Sx.p[id.slice(2)] = +e.target.value; save(); }
  ACT.drm = () => {
    Sx = load(); GM = null; UI.push(page);
    setTimeout(() => { const p = $('#page'); if (!p) return; p.addEventListener('pointerdown', down); p.addEventListener('input', inp); paint(); gameMenu(); lt = setInterval(() => Store.labMinute(), 60000); UI.cleanup = () => { clearInterval(lt); stop(); save(); p.removeEventListener('pointerdown', down); p.removeEventListener('input', inp); GM = null; }; }, 0);
  };
  ACT.drmmach = el => { Sx.mach = el.dataset.v; paint(); live(); save(); };
  ACT.drmbpm = el => { Sx.bpm = Math.max(60, Math.min(180, Sx.bpm + (+el.dataset.v))); $('#dbpm').textContent = Sx.bpm; live(); save(); };
  ACT.drmsw = el => { Sx.sw = Math.max(0, Math.min(50, Sx.sw + (+el.dataset.v))); $('#dsw').textContent = Sx.sw; save(); };
  ACT.drmtog = el => { Sx[el.dataset.v] = Sx[el.dataset.v] ? 0 : 1; paint(); live(); save(); };
  ACT.drmclr = () => { Sx.grid = G0({}); redraw(); live(); save(); };
  ACT.drmplay = () => { if (on && opt.main) stop(); else { start({ grid: Sx.grid, bpm: Sx.bpm, mach: Sx.mach, drums: Sx.drumsOn, acid: Sx.acidOn && !GM, main: 1, live: 1 }); } };
  ACT.drmsty = el => { const s = STY.find(x => x.id === el.dataset.v); if (GM) { GM = null; if (on && !opt.main) stop(); } gameMenu(); Sx.grid = G0(s.g); Sx.bpm = s.bpm; Sx.mach = s.m; redraw(); live(); if (on && opt.main) nextBarSync(); $('#stxt').innerHTML = '<b>' + esc(s.name) + '</b> · ' + s.bpm + ' BPM · ' + MACH[s.m][0] + '<br>' + esc(s.txt); document.querySelectorAll('#dst .chip').forEach(e => e.classList.toggle('on', e === el)); save(); };
  ACT.drmwave = () => { Sx.p.saw = Sx.p.saw ? 0 : 1; paint(); save(); };
  ACT.drmacidpre = () => { const n = [0, 33, 36, 38, 40, 43, 45, 48]; Sx.acid = Sx.acid.map((c, i) => { const r = Math.random(); return { m: r < 0.2 ? 0 : (i % 4 === 0 ? 33 : n[1 + Math.floor(Math.random() * 7)]), a: Math.random() < 0.25 ? 1 : 0, s: Math.random() < 0.25 ? 1 : 0 }; }); $('#a303').querySelectorAll('.a8').forEach(e => e.remove()); $('#a303').insertAdjacentHTML('afterbegin', acidHtml()); save(); };
  ACT.drmbuild = () => build();
  ACT.drmtarget = () => { start({ grid: GM.tg, bpm: GM.s.bpm, mach: GM.s.m, drums: 1, acid: 0, steps: 32 }); };
  ACT.drmhint = () => { if (GM && GM.h < 3) { GM.h++; hintPaint(); bg(); } };
  ACT.drmcheck = () => check();
  ACT.drmgend = () => { stop(); try { Sx.grid = JSON.parse(GM.back); } catch (e) { } GM = null; redraw(); gameMenu(); };
  ACT.drmab = () => ab();
  ACT.drmabplay = () => { const g = G0({ k: 'x...x...x...x...', s: '....x.......x...', h: 'x.x.x.x.x.x.x.x.', c: '..............x.' }); start({ grid: g, bpm: 100, mach: GM.m, drums: 1, acid: 0, steps: 16 }); };
  ACT.drmabans = el => abAns(el.dataset.v);
  /* ================= ЖАНРЫ ================= */
  const BL = s => s.split(' ').map(t => { if (t === '.') return { m: 0, a: 0, s: 0 }; const m = /^([A-G]#?)(\d)([*~]*)$/.exec(t); return { m: 12 * (+m[2] + 1) + { C: 0, 'C#': 1, D: 2, 'D#': 3, E: 4, F: 5, 'F#': 6, G: 7, 'G#': 8, A: 9, 'A#': 10, B: 11 }[m[1]], a: m[3].indexOf('*') >= 0 ? 1 : 0, s: m[3].indexOf('~') >= 0 ? 1 : 0 }; });
  const GEN = [
    { id: 'italo', name: 'Итало-диско', bpm: 120, m: '909', key: 'A минор', g: STY[2].g, bass: 'A1 A2 A1 A2 A1 A2 A1 A2 C2 C3 C2 C3 D2 D3 E2 E3', p: { cut: 1200, res: 0.25, env: 0.35, dec: 0.18, saw: 1 },
      simple: 'Танцевальная музыка конца 70-х — начала 80-х из Италии: яркая, «блестящая», почти космическая. Ритм ровный, бас «подпрыгивает» вверх-вниз.', music: 'Темп 115–125. Кик ровный на каждую долю, клэп/снейр на 2 и 4, хэты частые (шестнадцатые). Бас — «октавный прыжок»: нота и та же нота октавой выше по очереди. Звук чистый, яркий, лёгкая реверберация; сатурации мало. Компрессия — мягкая, чтобы всё «дышало».', refs: 'Для поиска: Giorgio Moroder, Klein & M.B.O., Alexander Robotnick.' },
    { id: 'dark', name: 'Дарк-диско / EBM-диско', bpm: 118, m: '909', key: 'A минор', g: STY[3].g, bass: 'A1 . A1 A1 . A1 . A1 A1 . A1 . C2 . A1 .', p: { cut: 650, res: 0.4, env: 0.5, dec: 0.2, saw: 1 },
      simple: 'Диско, у которого выключили свет: тот же ровный ритм, но бас тяжёлый и тёмный, а звук грязнее.', music: 'Темп 112–122. Кик ровный и тяжёлый, клэп сухой. Бас рубленый, с паузами — он «качает» грудью. Звук жёстче: заметная сатурация на кике и басе, сайдчейн-компрессия (бас приседает под кик). Минор, мало нот.', refs: 'Для поиска по тегам: dark disco, cosmic disco, EBM-диско.' },
    { id: 'down', name: 'Даунтемпо / трип-хоп', bpm: 85, m: '808', key: 'A минор', g: STY[4].g, bass: 'A1 . . . . . . . E2 . . . G2 . . .', p: { cut: 450, res: 0.2, env: 0.3, dec: 0.4, saw: 0 },
      simple: 'Медленная, тягучая, «ночная» музыка. Мало ударов, много воздуха — каждый звук слышно отдельно.', music: 'Темп 70–95. Кик и снейр редкие, хэт тихий. Бас длинный и глубокий (почти синус, срез низкий). Свинг даёт ленивое качание. Компрессия сильная, но незаметная — «склеивает» ритм; сатурация тёплая, ламповая.', refs: 'Для поиска: Massive Attack, Portishead, Tricky.' },
    { id: 'detroit', name: 'Детройт-техно', bpm: 128, m: '909', key: 'A минор', g: { k: 'x...x...x...x...', c: '....x.......x...', h: 'x.x.x.x.x.x.x.x.', o: '..x...x...x...x.' }, bass: 'A1 . . A1 . . A1 . . A1 . . A1 . A2 .', p: { cut: 800, res: 0.5, env: 0.55, dec: 0.15, saw: 1 },
      simple: 'Техно из Детройта: «футуристичная» городская музыка — холодные машины и человеческая мечта о будущем. Ритм ровный, но с живыми синкопами.', music: 'Темп 125–135. Ровный кик 909, открытый хэт на оффбите, бас-синкопа (смещение на слабые доли). Поверх — аккордовые стабы и пэды (длинные «облака»). Лёгкая сатурация на барабанах, реверберация на аккордах.', refs: 'Для поиска: Juan Atkins / Cybotron, Derrick May, Underground Resistance, Drexciya.' },
    { id: 'ebm', name: 'EBM / синтипоп (Fad Gadget, Liaisons Dangereuses)', bpm: 120, m: '909', key: 'A минор', g: { k: 'x...x...x...x...', s: '....x.......x...', h: '..x...x...x...x.' }, bass: 'A1* A1 A1 A1 A1* A1 A1 A1 A1* A1 A1 A1 A1* A1 A2 A1', p: { cut: 900, res: 0.6, env: 0.4, dec: 0.12, saw: 1 },
      simple: 'Электронная музыка начала 80-х: бегущая ровная «машинная» басовая линия и холодные, отстранённые тембры — как звук фабрики.', music: 'Темп 115–130. Бас — ровная секвенция шестнадцатых с акцентами, почти без изменений: гипноз. Кик и снейр простые и сухие, мало реверберации. Сатурация и жёсткая компрессия делают звук «металлическим». Тональность чаще минорная.', refs: 'Для поиска: Fad Gadget, Liaisons Dangereuses, DAF, Front 242.' },
    { id: 'electro', name: 'Электро (Dopplereffekt, Kraftwerk)', bpm: 130, m: '808', key: 'A минор', g: STY[1].g, bass: 'A1 . . A1 . . A1 . E2 . . E2 . . D2 .', p: { cut: 700, res: 0.5, env: 0.5, dec: 0.18, saw: 1 },
      simple: 'Роботизированная электроника: синкопированный ритм и «машинный» бас. Холодно, чётко, без лишней мелодии.', music: 'Темп 125–135. Кик «спотыкается» (нет ровных ударов), снейр на 2 и 4. Бас — короткие ноты с паузами. Голос часто пропускают через вокодер или обработку «робота» (это тема для отдельного урока). Сатурация на 808-кике, сухой звук.', refs: 'Для поиска: Dopplereffekt, Drexciya, Kraftwerk.' }
  ];
  GEN.forEach(g => { g.gg = G0(g.g); g.ab = BL(g.bass); });
  function genList() { return '<h1>Жанры</h1><div class="sub">Для каждого жанра: что это простыми словами, как устроены темп, ритм, бас и обработка — и игра «собери паттерн». Сначала слушаешь и учишься, потом повторяешь сам.</div>' + GEN.map(g => '<div class="card tap mt" data-a="genopen" data-v="' + g.id + '"><h3>' + esc(g.name) + '</h3><div class="sub small">' + g.bpm + ' BPM · ' + MACH[g.m][0] + ' · ' + g.key + '</div><div class="sub small">' + esc(g.simple) + '</div></div>').join(''); }
  let GN = null;
  function genPage() {
    const g = GN;
    return '<h1>' + esc(g.name) + '</h1><div class="sub">' + g.bpm + ' BPM · ' + MACH[g.m][0] + ' · ' + g.key + '</div>' +
      '<div class="card mt"><b>Просто</b><p class="sub" style="margin:6px 0 0">' + esc(g.simple) + '</p></div><div class="card mt"><b>Как музыканту</b><p class="sub" style="margin:6px 0 0">' + esc(g.music) + '</p></div><div class="card mt"><b>Послушай</b><p class="sub small" style="margin:6px 0">' + esc(g.refs) + '</p><div class="chips" style="margin-top:0"><button class="chip on" data-a="genlisten" data-v="all">▶ Всё вместе</button><button class="chip" data-a="genlisten" data-v="d">▶ Только ритм</button><button class="chip" data-a="genlisten" data-v="b">▶ Только бас</button></div></div>' +
      '<h2 style="margin-top:20px">Практика</h2><div class="sub">Шаг 1: собери ритм. Шаг 2: собери бас. Шаг 3: включи всё вместе и послушай, как они склеиваются.</div>' +
      '<div class="card mt"><div class="chips" style="margin-top:0"><button class="chip" data-a="genmode" data-v="learn">Показать образец</button><button class="chip" data-a="genmode" data-v="build">Собрать по слуху</button></div><div id="gres" class="sub" style="margin-top:8px">Выбери режим.</div>' +
      '<div class="row sb" style="margin-top:12px"><b>Темп</b><span><button class="chip sq" data-a="drmbpm" data-v="-2">−</button> <b id="dbpm">' + Sx.bpm + '</b> BPM <button class="chip sq" data-a="drmbpm" data-v="2">+</button></span></div>' +
      '<div class="drid" id="dgrid">' + ROWS.map(r => '<div class="drow"><span class="dl">' + r[1] + '</span><div class="dcs">' + cells(r[0]) + '</div></div>').join('') + '</div>' +
      '<div class="chips"><button class="chip" data-a="gencheck" data-v="d">Проверить ритм</button><button class="chip" data-a="genhint" data-v="d">💡 Ритм</button></div>' +
      '<div class="sub small" style="margin-top:10px">Бас (тапни ноту, A — акцент, S — слайд):</div><div id="a303" style="margin-top:6px">' + acidHtml() + '</div>' +
      '<div class="chips"><button class="chip" data-a="gencheck" data-v="b">Проверить бас</button><button class="chip" data-a="genhint" data-v="b">💡 Бас</button></div>' +
      '<button class="chip on" id="dplay" data-a="genplay" style="width:100%;margin-top:12px;padding:14px;font-size:16px;font-weight:600">▶ Играть мой паттерн</button></div>';
  }
  const gres = h => { const e = $('#gres'); if (e) e.innerHTML = h; };
  function gattach() { setTimeout(() => { const p = $('#page'); if (!p) return; p.addEventListener('pointerdown', down); lt = setInterval(() => Store.labMinute(), 60000); UI.cleanup = () => { clearInterval(lt); stop(); save(); p.removeEventListener('pointerdown', down); GM = null; GN = null; }; }, 0); }
  function redrawAcid() { const a = $('#a303'); if (a) a.innerHTML = acidHtml(); }
  function loadGen(learn) { Sx.bpm = GN.bpm; Sx.mach = GN.m; Object.assign(Sx.p, GN.p); Sx.grid = learn ? G0(GN.g) : G0({}); Sx.acid = learn ? GN.ab.map(x => Object.assign({}, x)) : Sx.acid.map(() => ({ m: 0, a: 0, s: 0 })); GM = { t: 'g', gtg: GN.gg, h: 0, hb: 0 }; redraw(); redrawAcid(); }
  ACT.gen = () => { Sx = load(); GM = null; UI.push(genList); };
  ACT.genopen = el => { GN = GEN.find(g => g.id === el.dataset.v); Sx = Sx || load(); UI.push(genPage); gattach(); setTimeout(() => loadGen(true), 10); };
  ACT.genlisten = el => { const v = el.dataset.v; start({ grid: GN.gg, bpm: GN.bpm, mach: GN.m, drums: v !== 'b', acid: v !== 'd', acidLine: GN.ab, p: GN.p, steps: 48 }); };
  ACT.genmode = el => { if (!(on && opt.main)) stop(); loadGen(el.dataset.v === 'learn'); gres(el.dataset.v === 'learn' ? 'Образец загружен: послушай, поменяй клетки, посмотри, как меняется звук.' : 'Сетка пуста. Послушай жанр сверху и собери ритм и бас сам. Подсказки не отнимают очков, но сначала попробуй без них.'); };
  ACT.genplay = () => { if (on && opt.main) stop(); else start({ grid: Sx.grid, bpm: Sx.bpm, mach: Sx.mach, drums: 1, acid: 1, p: GN.p, main: 1 }); };
  ACT.genhint = el => {
    if (!GM || GM.t !== 'g') GM = { t: 'g', gtg: GN.gg, h: 0, hb: 0 };
    if (el.dataset.v === 'd') { if (GM.h < 3) GM.h++; hintPaint(); gres('Подсказка ' + GM.h + '/3: ' + ['подсвечен кик', 'добавлены снейр и клэп', 'добавлены хэты и том'][GM.h - 1] + ' (жёлтая рамка).'); }
    else { if (GM.hb < 2) GM.hb++; const steps = GN.ab.map((c, i) => c.m ? (i + 1) + ': ' + mn(c.m) : null).filter(Boolean); if (GM.hb === 1) { document.querySelectorAll('.an').forEach((e, i) => e.classList.toggle('hint', !!GN.ab[i].m)); gres('Подсказка 1/2: жёлтым отмечены шаги, где бас играет.'); } else gres('Подсказка 2/2 — шаги и ноты: ' + steps.join(', ') + '.'); }
  };
  ACT.gencheck = el => {
    if (el.dataset.v === 'd') {
      let tp = 0, fp = 0, fn = 0; const miss = [];
      ROWS.forEach(r => { const k = r[0], lost = [], extra = []; for (let i = 0; i < 16; i++) { const a = Sx.grid[k][i], b = GN.gg[k][i]; if (a && b) tp++; else if (a) { fp++; extra.push(i + 1); } else if (b) { fn++; lost.push(i + 1); } } if (lost.length) miss.push(r[1] + ': не хватает шагов ' + lost.join(', ')); if (extra.length) miss.push(r[1] + ': лишние шаги ' + extra.join(', ')); });
      const sc = tp + fp + fn ? tp / (tp + fp + fn) : 0, ok = sc >= 0.85, res = Store.answer(ok); Store.addXP(ok ? 3 : 0); Store.save();
      gres((ok ? '<b style="color:#8be28b">✓ Ритм собран! ' : '<b style="color:#ff6b5e">Ритм совпал на ') + Math.round(sc * 100) + '%</b><br>' + miss.map(esc).join('<br>')); if (res && res.goalNow) UI.toast('🎯 Цель дня выполнена!');
    } else {
      let ok = 0, tot = 0; const bad = []; for (let i = 0; i < 16; i++) { const a = Sx.acid[i].m, b = GN.ab[i].m; if (a || b) { tot++; if (a === b) ok++; else bad.push((i + 1) + ': ' + (b ? 'нужна ' + mn(b) : 'лишняя нота')); } }
      const sc = tot ? ok / tot : 0, pass = sc >= 0.8, res = Store.answer(pass); Store.addXP(pass ? 3 : 0); Store.save();
      gres((pass ? '<b style="color:#8be28b">✓ Бас собран! ' : '<b style="color:#ff6b5e">Бас совпал на ') + Math.round(sc * 100) + '%</b><br>' + bad.map(esc).join('<br>')); if (res && res.goalNow) UI.toast('🎯 Цель дня выполнена!');
    }
  };
})();
