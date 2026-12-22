/* Michel — 3D-студия: библиотека ударных (синтез в массив, без чужих сэмплов), киты и готовые паттерны.
   Всё здесь — чистые функции: RigSnd.render(id, sampleRate) -> Float32Array. */
(function (root) {
  'use strict';
  const TAU = Math.PI * 2;

  function rng(seed) { let s = seed >>> 0 || 1; return () => { s ^= s << 13; s ^= s >>> 17; s ^= s << 5; return (s >>> 0) / 2147483648 - 1; }; }
  const buf = (sr, sec) => new Float32Array(Math.ceil(sr * sec));
  const noise = (sr, sec, seed) => { const x = buf(sr, sec), r = rng(seed); for (let i = 0; i < x.length; i++) x[i] = r(); return x; };
  /* RBJ biquad: type = lp | hp | bp */
  function filt(x, sr, type, f, q) {
    const w = TAU * Math.min(f, sr * 0.45) / sr, cs = Math.cos(w), al = Math.sin(w) / (2 * (q || 0.707));
    let b0, b1, b2;
    if (type === 'lp') { b0 = (1 - cs) / 2; b1 = 1 - cs; b2 = b0; } else if (type === 'hp') { b0 = (1 + cs) / 2; b1 = -(1 + cs); b2 = b0; } else { b0 = al; b1 = 0; b2 = -al; }
    const a0 = 1 + al, a1 = -2 * cs, a2 = 1 - al, y = new Float32Array(x.length);
    let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
    for (let i = 0; i < x.length; i++) { const v = (b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0; x2 = x1; x1 = x[i]; y2 = y1; y1 = v; y[i] = v; }
    return y;
  }
  /* огибающая: attack линейный, потом экспонента до −60 дБ за dec секунд */
  function env(x, sr, dec, att, delay) {
    const d = Math.round((delay || 0) * sr), a = Math.max(1, Math.round((att || 0.001) * sr));
    for (let i = 0; i < x.length; i++) { const k = i - d; x[i] *= k < 0 ? 0 : k < a ? k / a : Math.exp(-6.9 * (k - a) / (sr * dec)); }
    return x;
  }
  function add(out, x, g) { const n = Math.min(out.length, x.length); for (let i = 0; i < n; i++) out[i] += x[i] * g; return out; }
  /* тон с падением высоты: f0 -> f1 с постоянной времени tau */
  function sweep(sr, sec, f0, f1, tau, shape) {
    const x = buf(sr, sec); let ph = 0;
    for (let i = 0; i < x.length; i++) { ph += (f1 + (f0 - f1) * Math.exp(-i / (sr * tau))) / sr; const p = ph - Math.floor(ph); x[i] = shape === 'tri' ? 1 - 4 * Math.abs(p - 0.5) : shape === 'sq' ? (p < 0.5 ? 1 : -1) : Math.sin(TAU * p); }
    return x;
  }
  /* «металл»: шесть расстроенных меандров */
  function metal(sr, sec, mul) {
    const F = [205.3, 304.4, 369.6, 522.7, 540, 800], x = buf(sr, sec);
    F.forEach((f, k) => { let ph = k * 0.17; const inc = f * mul / sr; for (let i = 0; i < x.length; i++) { ph += inc; ph -= Math.floor(ph); x[i] += (ph < 0.5 ? 1 : -1) / 6; } });
    return x;
  }
  function drive(x, k) { for (let i = 0; i < x.length; i++) x[i] = Math.tanh(x[i] * k) / Math.tanh(k); return x; }
  /* маленькая комната: 4 гребёнки + 2 всепропускающих */
  function reverb(x, sr, time, mix, gate) {
    const wet = new Float32Array(x.length);
    [0.0297, 0.0371, 0.0411, 0.0437].forEach(d => {
      const n = Math.round(d * sr), line = new Float32Array(n), g = Math.pow(0.001, d / time); let p = 0, lp = 0;
      for (let i = 0; i < x.length; i++) { const o = line[p]; lp += (o - lp) * 0.6; line[p] = x[i] + lp * g; p = (p + 1) % n; wet[i] += o * 0.25; }
    });
    [0.005, 0.0017].forEach(d => {
      const n = Math.round(d * sr), line = new Float32Array(n); let p = 0;
      for (let i = 0; i < wet.length; i++) { const o = line[p], v = wet[i] + o * 0.6; line[p] = v; wet[i] = o - v * 0.6; p = (p + 1) % n; }
    });
    if (gate) { const g = Math.round(gate * sr), f = Math.round(0.012 * sr); for (let i = g; i < wet.length; i++) wet[i] *= Math.max(0, 1 - (i - g) / f); }
    for (let i = 0; i < x.length; i++) x[i] = x[i] + wet[i] * mix;
    return x;
  }
  function finish(x, sr, peak) {
    let m = 0; for (let i = 0; i < x.length; i++) { const a = Math.abs(x[i]); if (a > m) m = a; }
    const k = m > 0 ? peak / m : 0, f = Math.min(x.length, Math.round(sr * 0.004));
    for (let i = 0; i < x.length; i++) x[i] *= k;
    for (let i = 0; i < f; i++) x[x.length - 1 - i] *= i / f;
    return x;
  }

  /* ---------- сами звуки ---------- */
  function kick(sr, o) {
    const x = env(sweep(sr, o.len, o.f0, o.f1, o.tau), sr, o.dec, 0.001);
    if (o.click) add(x, env(filt(noise(sr, o.len, 3), sr, 'hp', 2500), sr, 0.012), o.click);
    if (o.drive) drive(x, o.drive);
    return x;
  }
  function snare(sr, o) {
    const x = env(sweep(sr, o.len, o.f * 1.4, o.f, 0.012, 'tri'), sr, o.tdec);
    add(x, env(sweep(sr, o.len, o.f * 1.83, o.f * 1.8, 0.02), sr, o.tdec * 0.7), 0.5);
    add(x, env(filt(filt(noise(sr, o.len, 11), sr, 'hp', o.hp), sr, 'lp', o.lp), sr, o.ndec), o.nz);
    return x;
  }
  function clap(sr, o) {
    const n = filt(noise(sr, o.len, 5), sr, 'bp', o.f, 1.1), x = buf(sr, o.len);
    [0, 0.011, 0.022].forEach(t => add(x, env(n.slice(), sr, 0.02, 0.0005, t), 1));
    add(x, env(n.slice(), sr, o.tail, 0.0005, 0.033), 0.9);
    return x;
  }
  const hat = (sr, o) => { const x = filt(filt(metal(sr, o.len, o.mul), sr, 'bp', o.bp, 0.8), sr, 'hp', o.hp); add(x, filt(noise(sr, o.len, 9), sr, 'hp', o.hp), o.nz); return env(x, sr, o.dec, 0.001); };
  const tom = (sr, f, dec, air) => { const x = env(sweep(sr, dec, f * 1.6, f, 0.035), sr, dec, 0.001); add(x, env(filt(noise(sr, dec, 13), sr, 'bp', f * 6, 1), sr, 0.03), air); return x; };

  const S = {};
  const def = (id, cat, name, peak, fn) => { S[id] = { id, cat, name, peak, fn }; };
  def('k808', 'kick', '808 бум', 0.95, sr => kick(sr, { len: 1.1, f0: 165, f1: 48, tau: 0.03, dec: 1.0, click: 0.08 }));
  def('k909', 'kick', '909 панч', 0.95, sr => kick(sr, { len: 0.55, f0: 290, f1: 52, tau: 0.028, dec: 0.48, click: 0.35, drive: 1.8 }));
  def('kebm', 'kick', 'EBM жёсткий', 0.9, sr => kick(sr, { len: 0.45, f0: 340, f1: 58, tau: 0.02, dec: 0.4, click: 0.5, drive: 4.5 }));
  def('kit', 'kick', 'Итало мягкий', 0.95, sr => kick(sr, { len: 0.36, f0: 180, f1: 62, tau: 0.022, dec: 0.3, click: 0.18, drive: 1.2 }));
  def('ksub', 'kick', 'Саб длинный', 0.9, sr => kick(sr, { len: 2.0, f0: 110, f1: 41, tau: 0.05, dec: 1.9, drive: 1.6 }));

  def('s808', 'snare', '808 снейр', 0.75, sr => snare(sr, { len: 0.3, f: 180, tdec: 0.14, ndec: 0.22, hp: 1500, lp: 11000, nz: 0.7 }));
  def('s909', 'snare', '909 снейр', 0.8, sr => snare(sr, { len: 0.42, f: 200, tdec: 0.11, ndec: 0.34, hp: 900, lp: 13000, nz: 1.0 }));
  def('sit', 'snare', 'Итало с гейтом', 0.8, sr => { const x = buf(sr, 0.45); add(x, snare(sr, { len: 0.3, f: 210, tdec: 0.1, ndec: 0.16, hp: 1200, lp: 9000, nz: 0.9 }), 1); return reverb(x, sr, 1.6, 1.1, 0.24); });
  def('sel', 'snare', 'Электро-щелчок', 0.75, sr => snare(sr, { len: 0.2, f: 330, tdec: 0.07, ndec: 0.11, hp: 3200, lp: 12000, nz: 0.8 }));

  def('c808', 'clap', '808 клэп', 0.7, sr => clap(sr, { len: 0.35, f: 1100, tail: 0.24 }));
  def('c909', 'clap', '909 клэп', 0.75, sr => clap(sr, { len: 0.45, f: 1350, tail: 0.34 }));
  def('cbig', 'clap', 'Клэп в зале', 0.72, sr => reverb(clap(sr, { len: 1.0, f: 1250, tail: 0.22 }), sr, 1.1, 0.8));

  def('h808', 'ch', '808 хэт', 0.42, sr => hat(sr, { len: 0.09, mul: 2, bp: 10000, hp: 7000, dec: 0.07, nz: 0.1 }));
  def('h909', 'ch', '909 хэт', 0.45, sr => hat(sr, { len: 0.11, mul: 2.7, bp: 9000, hp: 7500, dec: 0.09, nz: 0.55 }));
  def('hnz', 'ch', 'Шумовой хэт', 0.4, sr => env(filt(noise(sr, 0.07, 21), sr, 'hp', 8000), sr, 0.05));

  def('o808', 'oh', '808 открытый', 0.4, sr => hat(sr, { len: 0.6, mul: 2, bp: 10000, hp: 6800, dec: 0.55, nz: 0.1 }));
  def('o909', 'oh', '909 открытый', 0.45, sr => hat(sr, { len: 0.7, mul: 2.7, bp: 9000, hp: 7000, dec: 0.65, nz: 0.6 }));
  def('onz', 'oh', 'Шипящий открытый', 0.38, sr => env(filt(noise(sr, 0.4, 22), sr, 'hp', 7000), sr, 0.36, 0.01));

  def('tl', 'tom', 'Том низкий', 0.75, sr => tom(sr, 85, 0.5, 0.1));
  def('tm', 'tom', 'Том средний', 0.72, sr => tom(sr, 125, 0.4, 0.1));
  def('th', 'tom', 'Том высокий', 0.7, sr => tom(sr, 185, 0.3, 0.1));
  def('t909', 'tom', '909 том', 0.75, sr => drive(tom(sr, 105, 0.35, 0.5), 2));

  def('rim', 'perc', 'Римшот', 0.55, sr => { const x = env(sweep(sr, 0.06, 1750, 1700, 0.01, 'sq'), sr, 0.025); add(x, env(sweep(sr, 0.06, 480, 460, 0.01), sr, 0.035), 1); return filt(x, sr, 'hp', 350); });
  def('cow', 'perc', 'Ковбелл', 0.45, sr => { const x = sweep(sr, 0.4, 540, 540, 1, 'sq'); add(x, sweep(sr, 0.4, 800, 800, 1, 'sq'), 1); return env(filt(x, sr, 'bp', 800, 2.5), sr, 0.34); });
  def('clv', 'perc', 'Клаве', 0.5, sr => env(sweep(sr, 0.09, 2500, 2480, 0.01), sr, 0.06));
  def('shk', 'perc', 'Шейкер', 0.34, sr => env(filt(noise(sr, 0.12, 31), sr, 'bp', 6500, 1.4), sr, 0.09, 0.028));
  def('zap', 'perc', 'Электро-зап', 0.45, sr => env(sweep(sr, 0.22, 3200, 90, 0.03), sr, 0.2));
  def('ind', 'perc', 'Индастриал-удар', 0.6, sr => { const x = drive(metal(sr, 0.45, 0.9), 3); add(x, filt(noise(sr, 0.45, 33), sr, 'bp', 2200, 2), 1.4); return env(x, sr, 0.3); });

  def('cr', 'cym', 'Крэш', 0.4, sr => { const x = filt(metal(sr, 1.6, 3.1), sr, 'hp', 4000); add(x, filt(noise(sr, 1.6, 41), sr, 'hp', 5000), 0.8); return env(x, sr, 1.5, 0.002); });
  def('rd', 'cym', 'Райд', 0.34, sr => { const x = filt(metal(sr, 1.0, 4.4), sr, 'bp', 7000, 0.9); add(x, env(sweep(sr, 1.0, 3050, 3040, 1), sr, 0.5), 0.12); return env(x, sr, 0.9); });
  def('rev', 'cym', 'Обратный крэш', 0.42, sr => { const x = filt(noise(sr, 0.9, 43), sr, 'hp', 3500); env(x, sr, 0.85); x.reverse(); return x; });

  function render(id, sr) { const s = S[id]; return finish(s.fn(sr), sr, s.peak); }

  const TRACKS = [
    { id: 'kick', name: 'КИК', cat: 'kick' }, { id: 'snare', name: 'СНЕЙР', cat: 'snare' }, { id: 'clap', name: 'КЛЭП', cat: 'clap' }, { id: 'ch', name: 'ХЭТ', cat: 'ch' },
    { id: 'oh', name: 'ОТКР', cat: 'oh' }, { id: 'tom', name: 'ТОМ', cat: 'tom' }, { id: 'perc', name: 'ПЕРК', cat: 'perc' }, { id: 'cym', name: 'ТАРЕЛ', cat: 'cym' }
  ];
  const KITS = {
    '808': ['k808', 's808', 'c808', 'h808', 'o808', 'tl', 'cow', 'cr'],
    '909': ['k909', 's909', 'c909', 'h909', 'o909', 't909', 'rim', 'rd'],
    'Итало': ['kit', 'sit', 'c909', 'h808', 'o808', 'th', 'cow', 'cr'],
    'EBM': ['kebm', 'sel', 'cbig', 'hnz', 'onz', 't909', 'ind', 'rev']
  };

  /* ---------- паттерны (свои, учебные) ----------
     drums: по дорожкам, 16 знаков: x — удар, X — акцент. mel: [шаг, миди, длина, слайд] */
  const PATCH = {
    bass: { vco1wave: 3.3, vco1scale: 1, mix1: 7, vco2wave: 0, vco2scale: 1, vco2pitch: 0.12, mix2: 6, lpc: 3.2, lpp: 4, lpEG2: 4.5, eg2a: 0, eg2d: 3, eg2s: 5, eg2r: 1.2, vol: 7 },
    acid: { vco1wave: 3.3, vco1scale: 1, mix1: 8, lpc: 2.4, lpp: 7.2, lpEG2: 6.2, eg2a: 0, eg2d: 2.6, eg2s: 1.2, eg2r: 1.2, porta: 1.5, vol: 7 },
    pulse: { vco1wave: 6.7, pw: 3, vco1scale: 1, mix1: 8, vco2wave: 1, vco2scale: 0, mix2: 5, lpc: 4.2, lpp: 3, lpEG2: 3.5, hpc: 1, eg2a: 0, eg2d: 2.4, eg2s: 3, eg2r: 1.4, vol: 7 },
    lead: { vco1wave: 3.3, vco1scale: 2, mix1: 7, vco2wave: 0, vco2scale: 1, vco2pitch: 0.18, mix2: 7, lpc: 6.4, lpp: 3, lpEG2: 2, eg2a: 0.5, eg2d: 4, eg2s: 6, eg2r: 3.5, porta: 1, vol: 6.5 }
  };
  const P = (name, bpm, kit, drums, patch, mel) => ({ name, bpm, kit, drums, patch, mel });
  const bassline = (notes, len) => notes.map((m, i) => m ? [i, m, len || 1, 0] : null).filter(Boolean);
  const PRESETS = [
    P('Дарк-диско', 118, '909', { kick: 'X...x...X...x...', clap: '....x.......x...', ch: 'x.x.x.x.x.x.x.xx', oh: '..x...x...x...x.', tom: '..............xx' }, 'bass',
      bassline([45, 0, 57, 45, 0, 45, 57, 0, 41, 0, 53, 41, 43, 0, 55, 43])),
    P('EBM', 122, 'EBM', { kick: 'X...X...X...X...', snare: '....X.......X...', ch: 'xxxxxxxxxxxxxxxx', perc: '..........x.....' }, 'acid',
      [[0, 40, 1, 0], [2, 40, 1, 0], [3, 40, 1, 0], [4, 52, 1, 1], [5, 40, 1, 0], [7, 40, 1, 0], [8, 43, 1, 0], [10, 40, 1, 0], [11, 40, 1, 0], [12, 46, 1, 1], [13, 45, 1, 0], [14, 40, 2, 0]]),
    P('Электро', 128, '808', { kick: 'x..x......x.x...', snare: '....x.......x...', ch: 'x.x.x.x.x.x.x.x.', perc: '.......x.......x' }, 'pulse',
      [[0, 45, 1, 0], [3, 45, 1, 0], [6, 48, 2, 0], [10, 52, 1, 0], [11, 45, 1, 0], [14, 43, 2, 0]]),
    P('Итало', 120, 'Итало', { kick: 'x...x...x...x...', snare: '....x.......x...', clap: '....x.......x...', ch: 'xxxxxxxxxxxxxxxx', oh: '..x...x...x...x.' }, 'pulse',
      bassline([45, 57, 45, 57, 45, 57, 45, 57, 41, 53, 41, 53, 43, 55, 43, 55])),
    P('Детройт', 130, '909', { kick: 'X...x...x...x...', clap: '....x.......x...', ch: '.x.x.x.x.x.x.x.x', oh: '..x...x...x...x.', cym: 'x...............' }, 'lead',
      [[0, 57, 3, 0], [3, 60, 3, 0], [6, 52, 2, 0], [10, 55, 2, 1], [12, 57, 4, 0]]),
    P('Тёмный марш', 110, '808', { kick: 'X..x....X..x..x.', clap: '....X.......X...', tom: '......x.......xx', ch: 'x.x.x.x.x.x.x.x.', perc: '..x.......x.....' }, 'bass',
      [[0, 38, 3, 0], [4, 38, 1, 0], [6, 39, 2, 1], [8, 38, 3, 0], [12, 36, 2, 0], [14, 44, 2, 1]])
  ];

  root.RigSnd = { S, render, TRACKS, KITS, PATCH, PRESETS, list: cat => Object.values(S).filter(s => s.cat === cat) };
})(typeof window !== 'undefined' ? window : global);
