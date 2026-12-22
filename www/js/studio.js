/* Michel — Студия: синт-лаборатория + секвенсор, карта K-2, рецепты, тетрадь идей. */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const S = () => Store.S;

  UI.screens.studio = function () {
    const items = [['rig', '🎛', '3D-студия: K-2, JUNO-106, SH-101 + драм-машина', 'Три объёмных синта и барабаны, общий секвенсор, клавиши, память патчей'], ['k2lab', '🎹', 'Лаборатория K-2 MkII', 'Настоящая панель: ручки, патч-кабели, клавиши, рецепты'], ['k2patch', '🔌', 'Патч-справочник K-2', 'Что с чем соединять: звук, модуляция или тишина'], ['mid', '🎹', 'MIDI-тренажёр (как Synthesia)', 'Загрузи .mid, играй падающие ноты, учи партии'], ['vox', '🎤', 'Вокал и обработка', 'Вокодер, робот, демон, радио: слушай и собирай'], ['gen', '🎚', 'Жанры: собери паттерн', 'Итало, дарк-диско, даунтемпо, Детройт, EBM, электро'], ['nt', '♬', 'Читать ноты с нуля', 'Нотный стан, ключи, диезы, длительности, партитура · игры на чтение'], ['th', '🎵', 'Ноты и аккорды', 'С нуля: ноты, интервалы, лад, аккорды, Бах; пианино и игры'], ['drm', '🥁', 'Драм-машина 808 / 909 / 303', 'Собирай ритмы по стилям, бас 303, игры'], ['trk', '🎼', 'Разборы треков', 'Nameless, A Pledge, Humanity Gone: слои, пианино, повтори партию'], ['lab', '🎛', 'Синт-лаборатория', 'Крути ручки, играй, слушай спектр, секвенсор'], ['k2', '✱', 'Карта K-2', 'Блоки полумодуля и сигнальный путь'], ['recipes', '☰', 'Рецепты', 'Пошаговые приёмы: бас, кик, стаб, вокал, структура'], ['notes', '✎', 'Тетрадь идей', 'Личная партитура, как у Геса']];
    return '<h1>Студия</h1><div class="sub" style="margin-bottom:16px">Здесь ты не запоминаешь, а делаешь. 5 минут в лаборатории засчитываются в серию.</div>' +
      items.map(x => '<div class="card tap row" data-a="' + x[0] + '"><span style="font-size:30px;width:40px;text-align:center;color:var(--acc)">' + x[1] + '</span><div class="grow"><h3>' + x[2] + '</h3><div class="sub small">' + x[3] + '</div></div><span class="dim">›</span></div>').join('');
  };

  /* ---------- ЛАБОРАТОРИЯ ---------- */
  const P = { wave: 'sawtooth', wave2: 'sawtooth', o2: 0.7, det: 8, sub: 0.3, noise: 0, cut: 900, res: 6, fenv: 2, fd: 0.18, a: 0.005, d: 0.2, s: 0.6, r: 0.15, lfoTo: 'cut', lfoRate: 0, lfoDepth: 0.5, drive: 0, dkind: 'soft', comp: false, dly: 0, rev: 0, root: 33, bpm: 126 };
  const PRESETS = {
    'Hacker-бас': { wave: 'sawtooth', o2: 0.7, det: 9, sub: 0.5, cut: 420, res: 5, fenv: 2.2, fd: 0.16, d: 0.12, s: 0.7, r: 0.05, drive: 0.25, lfoRate: 0 },
    'Acid': { wave: 'sawtooth', o2: 0, sub: 0, cut: 300, res: 15, fenv: 3, fd: 0.2, d: 0.12, s: 0.4, r: 0.03, drive: 0.3, lfoRate: 0 },
    'Reese': { wave: 'sawtooth', o2: 1, det: 22, sub: 0.3, cut: 700, res: 2, fenv: 0, d: 0.2, s: 1, r: 0.2, drive: 0.1, lfoTo: 'cut', lfoRate: 0.6, lfoDepth: 0.6 },
    'MS-20 визг': { wave: 'square', o2: 0.8, wave2: 'sawtooth', det: 5, sub: 0, cut: 800, res: 20, fenv: 2.5, fd: 0.3, d: 0.3, s: 0.6, r: 0.2, drive: 0.35, lfoRate: 0 },
    'Тёмный стаб': { wave: 'sawtooth', o2: 0.8, det: 14, sub: 0, cut: 1800, res: 3, fenv: 1.2, fd: 0.25, d: 0.2, s: 0.2, r: 0.2, drive: 0.1, lfoRate: 0, dly: 0.35, rev: 0.25 },
    'Пэд': { wave: 'sawtooth', o2: 0.9, det: 12, sub: 0, cut: 1400, res: 1, fenv: 0, a: 0.7, d: 0.5, s: 0.8, r: 0.9, drive: 0, lfoTo: 'cut', lfoRate: 0.3, lfoDepth: 0.3, rev: 0.4 }
  };
  const KNOBS = [
    ['Срез (cutoff)', 'cut', 60, 12000, 1, v => Math.round(v) + ' Гц', true], ['Резонанс', 'res', 0, 22, 0.1, v => v.toFixed(1) + ' дБ'], ['Env → срез', 'fenv', 0, 5, 0.1, v => v.toFixed(1) + ' окт'], ['Env decay', 'fd', 0.03, 1, 0.01, v => v.toFixed(2) + ' с'],
    ['Осц.2 уровень', 'o2', 0, 1, 0.05, v => Math.round(v * 100) + '%'], ['Расстройка', 'det', 0, 40, 1, v => v + ' ц'], ['Саб', 'sub', 0, 1, 0.05, v => Math.round(v * 100) + '%'], ['Шум', 'noise', 0, 0.6, 0.02, v => Math.round(v * 100) + '%'],
    ['Attack', 'a', 0.002, 1.5, 0.002, v => v.toFixed(2) + ' с', true], ['Decay', 'd', 0.02, 1.2, 0.01, v => v.toFixed(2) + ' с'], ['Sustain', 's', 0, 1, 0.05, v => Math.round(v * 100) + '%'], ['Release', 'r', 0.02, 2, 0.01, v => v.toFixed(2) + ' с'],
    ['LFO скорость', 'lfoRate', 0, 12, 0.1, v => v ? v.toFixed(1) + ' Гц' : 'выкл'], ['LFO глубина', 'lfoDepth', 0, 1, 0.05, v => Math.round(v * 100) + '%'], ['Драйв', 'drive', 0, 1, 0.05, v => Math.round(v * 100) + '%'], ['Delay', 'dly', 0, 1, 0.05, v => Math.round(v * 100) + '%'], ['Reverb', 'rev', 0, 1, 0.05, v => Math.round(v * 100) + '%']
  ];
  const WV = [['sawtooth', 'Пила'], ['square', 'Квадрат'], ['triangle', 'Треуг.'], ['sine', 'Синус'], ['pulse', 'Импульс']];
  const DEG = [null, 0, 12, 7, 3, 10, 5, 1];                    // шаги секвенсора: выкл, тоника, октава, квинта, ♭3, ♭7, кварта, ♭2
  const DEGN = ['', '1', '8', '5', '♭3', '♭7', '4', '♭2'];
  let lab = null;

  function voiceOpts(midi, dur) {
    const o = { midi, dur: dur || 0.4, wave: P.wave, o2: P.o2, wave2: P.wave2, det: P.det, sub: P.sub, noise: P.noise, cut: P.cut, res: P.res, fenv: P.fenv, fd: P.fd, a: P.a, d: P.d, s: P.s, r: P.r, vol: 0.4, pw: 0.3 };
    if (P.drive > 0) { o.drive = 0; }
    if (P.lfoRate > 0) o.lfo = { to: P.lfoTo, rate: P.lfoRate, depth: P.lfoTo === 'cut' ? P.lfoDepth * 3000 : P.lfoTo === 'pitch' ? P.lfoDepth * 100 : P.lfoDepth };
    return o;
  }
  function fx() { if (!lab.bus) { lab.bus = A.fxBus(); } lab.bus.set({ drive: P.drive, kind: P.dkind, comp: P.comp, dly: P.dly, rev: P.rev, bpm: P.bpm }); }
  function noteOn(m) { A.init(); fx(); const c = A.ctx(), t = c.currentTime + 0.005; return A.voice(voiceOpts(m, 99), t, lab.bus.in); }
  // для клавиатуры: удерживаемая нота реализуется короткой нотой с длиной по времени удержания
  function playKey(m) { A.init(); fx(); const t = A.ctx().currentTime + 0.005; A.voice(voiceOpts(m, 0.45), t, lab.bus.in); }

  ACT.lab = () => {
    A.init(); lab = { bus: null, steps: { kick: Array(16).fill(0), clap: Array(16).fill(0), hat: Array(16).fill(0), bass: Array(16).fill(0) }, playing: false, cur: -1, mode: 'spec', timer: null };
    lab.steps.kick = [1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0]; lab.steps.hat = [0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0]; lab.steps.clap = [0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0]; lab.steps.bass = [1, 0, 1, 1, 0, 3, 0, 1, 1, 0, 1, 1, 0, 6, 0, 1];
    UI.push(labPage);
    lab.tick = setInterval(() => Store.labMinute(), 60000);
    const cv = () => $('#scope');
    const draw = () => {
      lab.raf = requestAnimationFrame(draw); const c = cv(); if (!c) return; const an = A.analyser(); if (!an) return;
      const w = c.width = c.clientWidth * 2, h = c.height = c.clientHeight * 2, g = c.getContext('2d'); g.clearRect(0, 0, w, h);
      g.strokeStyle = '#ff4d3d'; g.lineWidth = 3; g.beginPath();
      if (lab.mode === 'spec') { const d = new Uint8Array(an.frequencyBinCount); an.getByteFrequencyData(d); const n = 220; g.fillStyle = 'rgba(255,77,61,.75)'; for (let i = 0; i < n; i++) { const k = Math.floor(Math.pow(i / n, 2.2) * 700) + 1, v = d[k] / 255; g.fillRect(i * w / n, h - v * h, w / n - 1, v * h); } }
      else { const d = new Uint8Array(an.fftSize); an.getByteTimeDomainData(d); for (let i = 0; i < 1024; i++) { const x = i * w / 1024, y = d[i] / 255 * h; i ? g.lineTo(x, y) : g.moveTo(x, y); } g.stroke(); }
    };
    draw();
    UI.cleanup = () => { clearInterval(lab.tick); cancelAnimationFrame(lab.raf); stopSeq(); if (lab.bus) lab.bus.stop(); lab = null; };
  };
  function noteName(m) { return A.mname(m); }
  function labPage() {
    const keys = []; const base = P.root + 12;     // клавиатура: 2 октавы от root+12
    return '<h1>Лаборатория</h1><div class="sub">Подключён учебный синт в духе MS-20: 2 VCO, саб, шум, ФНЧ с огибающей, LFO, драйв, компрессор и sends.</div><div class="card glow tap mt" data-a="k2lab"><h3>Нужен настоящий K-2 MkII с кабелями?</h3><div class="sub small">Полная панель Behringer: каждая ручка с объяснением, патч-кабели, рецепты. Открыть ›</div></div>' +
      '<canvas id="scope" class="scope mt"></canvas><div class="pills mt" style="gap:6px"><button class="pill sm ' + (lab.mode === 'spec' ? 'on' : '') + '" data-a="lmode" data-v="spec">Спектр</button><button class="pill sm ' + (lab.mode === 'wave' ? 'on' : '') + '" data-a="lmode" data-v="wave">Осциллограф</button></div>' +
      '<div class="lbl">Пресеты</div><div class="pills" style="gap:6px">' + Object.keys(PRESETS).map(n => '<button class="pill sm" data-a="lpre" data-v="' + n + '">' + n + '</button>').join('') + '</div>' +
      '<div class="lbl">Осциллятор 1</div><div class="pills" style="gap:6px">' + WV.map(w => '<button class="pill sm ' + (P.wave === w[0] ? 'on' : '') + '" data-a="lwave" data-v="' + w[0] + '">' + w[1] + '</button>').join('') + '</div>' +
      '<div class="lbl">Параметры</div><div class="knobs">' + KNOBS.map(k => '<div class="knob"><label>' + k[0] + '<span id="v_' + k[1] + '">' + k[5](P[k[1]]) + '</span></label><input type="range" data-k="' + k[1] + '" min="' + (k[6] ? Math.log(k[2]) : k[2]) + '" max="' + (k[6] ? Math.log(k[3]) : k[3]) + '" step="' + (k[6] ? 0.01 : k[4]) + '" value="' + (k[6] ? Math.log(P[k[1]]) : P[k[1]]) + '"></div>').join('') + '</div>' +
      '<div class="lbl">LFO → куда</div><div class="pills" style="gap:6px">' + [['cut', 'Срез'], ['pitch', 'Высота'], ['amp', 'Громкость']].map(x => '<button class="pill sm ' + (P.lfoTo === x[0] ? 'on' : '') + '" data-a="llfo" data-v="' + x[0] + '">' + x[1] + '</button>').join('') + '</div>' +
      '<div class="lbl">Искажение и динамика</div><div class="pills" style="gap:6px">' + [['soft', 'Soft'], ['hard', 'Hard'], ['fold', 'Fold'], ['crush', 'Crush'], ['tube', 'Tube']].map(x => '<button class="pill sm ' + (P.dkind === x[0] ? 'on' : '') + '" data-a="ldk" data-v="' + x[0] + '">' + x[1] + '</button>').join('') + '<button class="pill sm red ' + (P.comp ? 'on' : '') + '" data-a="lcomp">Компрессор</button></div>' +
      '<div class="lbl">Клавиши · ' + noteName(base) + '</div>' + keysHtml(base) + '<div class="pills" style="gap:6px"><button class="pill sm" data-a="loct" data-v="-12">Октава −</button><button class="pill sm" data-a="loct" data-v="12">Октава +</button></div>' +
      '<div class="lbl">Секвенсор · 16 шагов</div>' + seqHtml() +
      '<div class="row mt"><button class="btn primary" data-a="lplay" style="flex:2">' + (lab.playing ? '■ Стоп' : '▶ Играть') + '</button><div class="knob grow"><label>BPM<span id="v_bpm">' + P.bpm + '</span></label><input type="range" data-k="bpm" min="90" max="150" step="1" value="' + P.bpm + '"></div></div>' +
      '<div class="sub small mt">Тап по ячейке баса меняет ноту: тоника → октава → квинта → ♭3 → ♭7 → кварта → ♭2 → пусто. Тоника: ' + noteName(P.root) + '.</div>' +
      '<div class="pills mt" style="gap:6px">' + [[28, 'E'], [31, 'G'], [33, 'A'], [34, 'A#'], [36, 'C'], [38, 'D']].map(r => '<button class="pill sm ' + (P.root === r[0] ? 'on' : '') + '" data-a="lroot" data-v="' + r[0] + '">' + r[1] + '</button>').join('') + '</div>';
  }
  function keysHtml(base) {
    const wh = [0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24], bk = { 1: 0, 3: 1, 6: 3, 8: 4, 10: 5, 13: 7, 15: 8, 18: 10, 20: 11, 22: 12 };
    let h = '<div class="keys" id="keys">' + wh.map(o => '<div class="key" data-a="key" data-v="' + (base + o) + '">' + (o % 12 === 0 ? A.mname(base + o) : '') + '</div>').join('');
    Object.keys(bk).forEach(o => { h += '<div class="key blk" data-a="key" data-v="' + (base + +o) + '" style="left:' + ((bk[o] + 1) * (100 / 15) - 3.3) + '%"></div>'; });
    return h + '</div>';
  }
  function seqHtml() {
    const rows = [['kick', 'КИК'], ['clap', 'КЛЭП'], ['hat', 'ХЭТ'], ['bass', 'БАС']];
    return rows.map(r => '<div class="seq"><span class="nm">' + r[1] + '</span>' + lab.steps[r[0]].map((v, i) => '<button class="cell ' + (v ? 'on' : '') + (r[0] === 'bass' ? ' b' : '') + (lab.cur === i ? ' cur' : '') + '" data-a="lcell" data-r="' + r[0] + '" data-v="' + i + '">' + (r[0] === 'bass' && v ? DEGN[v] : '') + '</button>').join('') + '</div>').join('');
  }
  ACT.key = el => playKey(+el.dataset.v);
  ACT.lmode = el => { lab.mode = el.dataset.v; keepScroll(); };
  function keepScroll() { const p = $('#page'), st = p.scrollTop; UI.renderPage(); p.scrollTop = st; }
  ACT.lpre = el => { Object.assign(P, { o2: 0, det: 0, sub: 0, noise: 0, lfoRate: 0, dly: 0, rev: 0, drive: 0, a: 0.005, fenv: 0, lfoTo: 'cut' }, PRESETS[el.dataset.v]); fx(); keepScroll(); playKey(P.root + 12); };
  ACT.lwave = el => { P.wave = el.dataset.v; keepScroll(); playKey(P.root + 12); };
  ACT.llfo = el => { P.lfoTo = el.dataset.v; keepScroll(); };
  ACT.ldk = el => { P.dkind = el.dataset.v; if (P.drive < 0.2) P.drive = 0.5; fx(); keepScroll(); playKey(P.root + 12); };
  ACT.lcomp = () => { P.comp = !P.comp; fx(); keepScroll(); };
  ACT.loct = el => { P.root = Math.max(24, Math.min(48, P.root + (+el.dataset.v))); keepScroll(); };
  ACT.lroot = el => { P.root = +el.dataset.v; keepScroll(); };
  document.addEventListener('input', e => {
    const k = e.target.dataset && e.target.dataset.k; if (!k || !lab) return;
    const kn = KNOBS.find(x => x[1] === k); let v = parseFloat(e.target.value);
    if (kn && kn[6]) v = Math.exp(v); P[k] = v; const el = $('#v_' + k); if (el) el.textContent = kn ? kn[5](v) : Math.round(v);
    if (k === 'bpm') { if (lab.playing) { stopSeq(); startSeq(); } return; }
    fx();
  });
  ACT.lcell = el => {
    const r = el.dataset.r, i = +el.dataset.v, a = lab.steps[r];
    if (r === 'bass') a[i] = (a[i] + 1) % DEG.length; else a[i] = a[i] ? 0 : 1;
    const preview = a[i]; el.classList.toggle('on', !!a[i]); if (r === 'bass') el.textContent = a[i] ? DEGN[a[i]] : '';
    A.init(); fx(); const t = A.ctx().currentTime + 0.01, o = lab.bus.in;
    if (!lab.playing && preview) { if (r === 'kick') A.kick(t, o); else if (r === 'clap') A.clap(t, o); else if (r === 'hat') A.hat(t, o, false); else A.voice(voiceOpts(P.root + DEG[a[i]], 0.2), t, o); }
  };
  function startSeq() {
    A.init(); fx(); lab.playing = true; const c = A.ctx(); let step = 0, next = c.currentTime + 0.06; const spb = 60 / P.bpm / 4;
    lab.timer = setInterval(() => {
      while (next < c.currentTime + 0.12) {
        const i = step % 16, t = next, o = lab.bus.in, s = lab.steps;
        if (s.kick[i]) A.kick(t, o); if (s.clap[i]) A.clap(t, o); if (s.hat[i]) A.hat(t, o, false);
        if (s.bass[i]) A.voice(Object.assign(voiceOpts(P.root + DEG[s.bass[i]], spb * 0.9), { dur: spb * 0.9 }), t, o);
        setTimeout(() => { if (!lab || !lab.playing) return; lab.cur = i; document.querySelectorAll('.cell.cur').forEach(x => x.classList.remove('cur')); document.querySelectorAll('.seq').forEach(rw => { const cell = rw.children[i + 1]; if (cell) cell.classList.add('cur'); }); }, Math.max(0, (t - c.currentTime) * 1000));
        step++; next += spb;
      }
    }, 25);
  }
  function stopSeq() { if (!lab) return; lab.playing = false; clearInterval(lab.timer); lab.cur = -1; document.querySelectorAll('.cell.cur').forEach(x => x.classList.remove('cur')); }
  ACT.lplay = el => { if (lab.playing) stopSeq(); else startSeq(); el.textContent = lab.playing ? '■ Стоп' : '▶ Играть'; };

  /* ---------- Карта K-2 ---------- */
  const K2 = {
    VCO1: ['VCO 1', 'Первый осциллятор. WAVEFORM: треугольник, обратная пила, импульс, шум. PW — ширина импульса. SCALE: 32′, 16′, 8′, 4′ (чем больше число, тем ниже октава). Простыми словами: «голос» синта №1.'],
    VCO2: ['VCO 2', 'Второй осциллятор. WAVEFORM: обратная пила, квадрат, узкий импульс или RING. PITCH — подстройка (расстройка). SCALE: 16′, 8′, 4′, 2′. OSC SYNC перезапускает его от VCO 1; FM — VCO 2 модулирует частоту VCO 1.'],
    CTRL: ['Portamento и Master tune', 'PORTAMENTO — плавное «сползание» между нотами (glide). MASTER TUNE — общий строй синта, чтобы совпасть с плагинами и другими инструментами.'],
    MIX: ['Микшер VCO', 'VCO1 LEVEL и VCO2 LEVEL — громкость каждого осциллятора. Начни с одного VCO, потом подмешивай второй.'],
    HPF: ['ФВЧ (high-pass)', 'CUTOFF FREQUENCY — убирает всё ниже среза. PEAK — резонанс. Модуляция среза: MG/T.EXT (LFO) и EG2/EXT. FILTER 1/2 — выбор типа фильтра.'],
    LPF: ['ФНЧ (low-pass)', 'CUTOFF FREQUENCY — убирает всё выше среза: звук темнеет. PEAK — резонанс. Модуляция среза: MG/T.EXT и EG2/EXT (по умолчанию именно они).'],
    VCA: ['VCA', 'Усилитель, управляемый напряжением: громкость ноты. Управляется EG 2; вход INITIAL GAIN и VCA IN/OUT на патч-панели.'],
    EG1: ['EG 1', 'Три стадии: Delay, Attack, Release. По руководству влияет на модуляцию частоты осцилляторов (высоту). Выходы: EG 1 OUT и REV OUT (инвертированный).'],
    EG2: ['EG 2', 'Пять стадий: Hold, Attack, Decay, Sustain, Release. Влияет на срез фильтров и управляет VCA (громкостью). Выходы: EG 2 OUT и REV OUT.'],
    LFO: ['MG (LFO)', 'Генератор модуляции: WAVEFORM (две семейства форм), FREQUENCY 0,1–22 Гц, светодиод мигает со скоростью. Выходы: MG OUT. Вибрато, вау, тремоло, PWM.'],
    NOISE: ['Шум и S&H', 'Генератор шума: PINK и WHITE. Sample & Hold: S&H IN (что «хватать»), CLOCK (когда), S&H OUT. Шум + S&H + MG → случайные ступени.'],
    ESP: ['ESP (внешний сигнал)', 'SIGNAL IN принимает внешний звук. LOW CUT / HIGH CUT — полосовой фильтр. ENV OUT — огибающая-следилка, F-V CV OUT — частота в напряжение, TRIG OUT срабатывает выше THRESHOLD LEVEL. Идея: кик из FL → ENV OUT → CUTOFF.'],
    PATCH: ['Патч-панель', 'Печатные линии — внутренние связи. Кабель 3,5 мм заменяет связь. Входы: TOTAL, FREQ, CUTOFF FREQ (HP и LP), INITIAL GAIN, PWM IN. Выходы: MG OUT, EG 1/2 OUT, KBD CV OUT, TRIG OUT. MkII — 1 В/окт.'],
    BACK: ['Задняя панель', 'OUTPUT (6,35 мм, моно) — в аудиоинтерфейс. USB-B — компьютер (USB-MIDI, драйверы не нужны). MIDI IN/THRU (5-pin DIN). 4 переключателя MIDI CHANNEL (1–16). DC INPUT 12 В. POWER. PHONES и VOLUME — на лицевой панели.'],
    MIDI: ['Подключение к FL', 'Options → MIDI Settings → Output порт K-2. В Channel Rack плагин MIDI Out → порт K-2 и канал как на синте. Аудио записывай через Input на дорожке Mixer.']
  };
  ACT.k2 = () => { UI.k2 = UI.k2 || 'LPF'; UI.push(k2Page); };
  function k2Page() {
    const x = K2[UI.k2];
    const b = k => '<button class="' + (UI.k2 === k ? 'on' : '') + '" data-a="k2sel" data-v="' + k + '">' + K2[k][0] + '</button>';
    return '<h1>Карта K-2</h1><div class="sub">Нажми блок — узнаешь, что он делает. Названия ручек — из официального Quick Start Guide Behringer K-2 MkII. Корпус — дань Korg MS-20.</div>' +
      '<div class="lbl">Сигнальный путь</div><div class="flow">' + ['VCO1', 'VCO2', 'MIX', 'HPF', 'LPF', 'VCA'].map(b).join('<i>→</i>') + '</div><div class="sub small center">порядок фильтров — как в MS-20: сначала ФВЧ, потом ФНЧ</div>' +
      '<div class="lbl">Модуляция</div><div class="flow">' + ['EG1', 'EG2', 'LFO', 'NOISE', 'CTRL'].map(b).join('') + '</div>' +
      '<div class="lbl">Подключение</div><div class="flow">' + ['PATCH', 'ESP', 'BACK', 'MIDI'].map(b).join('') + '</div>' +
      '<div class="card glow mt"><h3>' + x[0] + '</h3><p class="sub" style="margin:6px 0 0">' + x[1] + '</p></div><div class="card"><div class="sub small">Идея: звук идёт слева направо. Огибающие и LFO не звучат сами — они двигают параметры блоков (срез, громкость, высоту).</div></div>';
  }
  ACT.k2sel = el => { UI.k2 = el.dataset.v; keepScroll(); };

  /* ---------- Рецепты ---------- */
  ACT.recipes = () => UI.push(() => '<h1>Рецепты</h1><div class="sub" style="margin-bottom:12px">Методы, а не копии треков. Отмечай шаги — прогресс сохраняется.</div>' + window.RECIPES.map(r => { const st = S().recipes[r.id] || [], n = st.filter(Boolean).length; return '<div class="card tap" data-a="recipe" data-v="' + r.id + '"><div class="row sb"><div><h3>' + esc(r.t) + '</h3><div class="sub small">' + esc(r.tag) + ' · ' + n + '/' + r.steps.length + '</div></div><div class="mini-ring">' + UI.ring(n / r.steps.length, 46, 5, 'var(--ok)') + '<b>' + n + '</b></div></div></div>'; }).join(''));
  ACT.recipe = el => { UI.rid = el.dataset.v; UI.push(recipePage); };
  function recipePage() {
    const r = window.RECIPES.find(x => x.id === UI.rid), st = S().recipes[r.id] || [];
    return '<h1 style="font-size:30px">' + esc(r.t) + '</h1><div class="sub">' + esc(r.tag) + '</div><div class="card mt"><p class="sub" style="margin:0">' + esc(r.why) + '</p></div><div class="card">' + r.steps.map((s, i) => '<div class="step" data-a="rstep" data-v="' + i + '"><div class="chk ' + (st[i] ? 'on' : '') + '">' + (st[i] ? '✓' : '') + '</div><div>' + esc(s) + '</div></div>').join('') + '</div>';
  }
  ACT.rstep = el => { const s = S(); const a = s.recipes[UI.rid] || (s.recipes[UI.rid] = []), i = +el.dataset.v; a[i] = a[i] ? 0 : 1; if (a.filter(Boolean).length === window.RECIPES.find(x => x.id === UI.rid).steps.length && !s.recipes['d_' + UI.rid]) { s.recipes['d_' + UI.rid] = 1; Store.addXP(20); Store.day().mission++; UI.toast('Рецепт готов! +20 ⭐'); } Store.save(); keepScroll(); };

  /* ---------- Тетрадь идей ---------- */
  const TPL = 'ИНТРО 0–32: кик + хэты\nРАЗВИТИЕ 32–48: + бас (обрыв роллом снейра)\nОСНОВА 48–80: + стаб\nБРЕЙК 80–96: убрать кик и бас\nОСНОВА 2 96–128: всё + вариация\nАУТРО 128–160: убирать слои';
  ACT.notes = () => { UI.edit = null; UI.push(notesPage); };
  function notesPage() {
    const L = S().ideas;
    if (UI.edit !== null && UI.edit !== undefined) { const it = UI.edit === -1 ? { t: '', bpm: S().settings.bpm || 126, key: 'A min', txt: '' } : L[UI.edit]; return '<h1 style="font-size:30px">' + (UI.edit === -1 ? 'Новая идея' : 'Идея') + '</h1><input type="text" id="n_t" placeholder="Название" value="' + esc(it.t) + '" class="mt"><div class="grid2 mt"><input type="number" id="n_b" placeholder="BPM" value="' + esc(it.bpm) + '"><input type="text" id="n_k" placeholder="Тональность" value="' + esc(it.key) + '"></div><textarea id="n_x" class="mt" style="min-height:220px" placeholder="Что входит и когда, настройки, числа компрессии, ссылки…">' + esc(it.txt) + '</textarea><div class="pills mt"><button class="pill sm" data-a="ntpl">Вставить скелет трека</button></div><button class="btn primary mt" data-a="nsave">Сохранить</button>' + (UI.edit >= 0 ? '<button class="btn danger mt" data-a="ndel">Удалить</button>' : ''); }
    return '<h1>Тетрадь</h1><div class="sub">«Личная партитура»: записывай что войдёт, где и с какими настройками. Это привычка, которая сильно ускоряет.</div><button class="btn primary mt" data-a="nnew">+ Новая идея</button>' + L.map((x, i) => '<div class="card tap mt" data-a="nopen" data-v="' + i + '"><h3>' + esc(x.t || 'Без названия') + '</h3><div class="sub small mono">' + esc(x.bpm) + ' BPM · ' + esc(x.key) + '</div><p class="sub small" style="margin:6px 0 0">' + esc((x.txt || '').slice(0, 110)) + '</p></div>').join('');
  }
  ACT.nnew = () => { UI.edit = -1; UI.renderPage(); }; ACT.nopen = el => { UI.edit = +el.dataset.v; UI.renderPage(); };
  ACT.ntpl = () => { const t = $('#n_x'); t.value = (t.value ? t.value + '\n\n' : '') + TPL; };
  ACT.nsave = () => { const it = { t: $('#n_t').value.trim(), bpm: $('#n_b').value, key: $('#n_k').value, txt: $('#n_x').value, d: Date.now() }; if (UI.edit === -1) { S().ideas.unshift(it); Store.addXP(5); } else S().ideas[UI.edit] = it; Store.save(); UI.edit = null; UI.toast('Сохранено'); UI.renderPage(); };
  ACT.ndel = () => { S().ideas.splice(UI.edit, 1); Store.save(); UI.edit = null; UI.renderPage(); };
})();
