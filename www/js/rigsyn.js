/* Michel — движки двух классических синтезаторов для 3D-студии: JUNO-106 (6 голосов, DCO, HPF, 24-дБ VCF, ENV, LFO, хорус)
   и SH-101 (моно, секвенсор на 100 шагов, арпеджио, hold, key transpose). Всё считается кодом, без сэмплов.
   window.RigSyn = { SynCore, start(ctx,dest,kind), CTL, DEF, JUNO_PATCHES, RECIPES, fmt(kind,id,v,vals) } */
(function () {
  'use strict';

  /* =================== DSP =================== */
  function SynCore(sr, kind) {
    const JUNO = kind === 'juno', NV = JUNO ? 6 : 1, PI = Math.PI;
    const P = {}, M = { lfo: 0, ck: 0, voices: 0, out: 0, seqMode: 0, seqLen: 0, seqPos: -1, arp: 0, hold: 0, kt: 0, ktrans: 0, load: 0, peak: 0 };
    let Q = [], cnt = 0, rs = 2463534242;
    const rnd = () => { rs ^= rs << 13; rs ^= rs >>> 17; rs ^= rs << 5; return (rs >>> 0) / 2147483648 - 1; };
    const tanh3 = x => { if (x > 3) x = 3; else if (x < -3) x = -3; return x * (27 + x * x) / (27 + 9 * x * x); };
    const blep = (t, dt) => t < dt ? (t /= dt, t + t - t * t - 1) : t > 1 - dt ? (t = (t - 1) / dt, t * t + t + t + 1) : 0;
    const f2 = m => 440 * Math.pow(2, (m - 69) / 12);
    const tmap = (v, a, b) => a * Math.pow(b / a, v);
    const p = (k, d) => P[k] === undefined ? (d || 0) : P[k];

    const V = [];
    for (let i = 0; i < NV; i++) V.push({ st: 0, gate: 0, key: -1, p: 60, tp: 60, ph: 0, sph: 0, env: 0, age: 0, z0: 0, z1: 0, z2: 0, z3: 0, lp: 0, amp: 0, det: 0, sust: 0, nr: 7919 * (i + 1), eg: 0, trig: 0,
      dt: 0.01, pw: 0.5, G: 0.1, G4: 1e-4, k: 0, kx: 0, png: 0, aA: 0.01, aD: 0.01, aR: 0.01, S: 0.5, act: 0, lev: 0, pg: 1 });

    /* общее состояние */
    let lfoPh = 0, lfoV = 0, lfoHold = 0, lfoNz = 0, dly = 0, lastP = 60, rr = 0, bendX = 0, modAmt = 0, pedal = 0, nHeld = 0;
    const keys = [];                       // нажатые клавиши (по порядку)

    /* хорус JUNO */
    const CL = 8192, cbuf = new Float32Array(CL); let cw = 0, cph = 0, wlpL = 0, wlpR = 0;

    /* SH-101: секвенсор, арпеджио, hold */
    const sh = { hold: 0, latched: [], arp: 0, seqMode: 0, seq: [], sp: 0, ktHold: 0, leg: 0, ckPh: 0, ckHigh: 0, ai: 0, nextTie: 0, ext: 0, prevNote: -1, loadPrev: -1, ktrans: 0 };

    /* ---------- голоса ---------- */
    const release = v => { v.gate = 0; if (v.st !== 0) v.st = 4; };
    function vStart(v, m, from, det) {
      v.key = m; v.tp = m; v.gate = 1; v.st = 1; v.age = 0; v.png = 96; v.sust = 0; v.det = det || 0;
      v.p = (from !== undefined && from !== null) ? from : m; v.act = 1;
    }
    function freeVoice(mode) {
      let best = -1;
      if (mode === 0) { for (let j = 0; j < NV; j++) { const i = (rr + j) % NV; if (!V[i].act) { best = i; break; } } }
      else for (let i = 0; i < NV; i++) if (!V[i].act) { best = i; break; }
      if (best < 0) { let age = -1; for (let i = 0; i < NV; i++) { const v = V[i], a = v.age + (v.st === 4 ? 1e6 : 0); if (a > age) { age = a; best = i; } } }
      if (mode === 0) rr = (best + 1) % NV;
      return best;
    }
    function portaOn() { return JUNO ? (p('portaSw') > 0.5 && p('assign') !== 0) : false; }

    /* JUNO: нажатие/отпускание */
    function jOn(m) {
      if (!keys.length) dly = 0;
      const i0 = keys.indexOf(m); if (i0 >= 0) keys.splice(i0, 1); keys.push(m); nHeld = keys.length;
      const mode = p('assign') | 0, from = portaOn() ? lastP : null;
      if (mode === 2) { for (let i = 0; i < NV; i++) vStart(V[i], m, from, (i - 2.5) * 0.022); }
      else {
        // та же нота ещё звучит — перезапускаем тот же голос
        let idx = -1; for (let i = 0; i < NV; i++) if (V[i].act && V[i].key === m && V[i].gate) idx = i;
        if (idx < 0) idx = freeVoice(mode);
        vStart(V[idx], m, from, 0);
      }
      lastP = m;
    }
    function jOff(m) {
      const i0 = keys.indexOf(m); if (i0 >= 0) keys.splice(i0, 1); nHeld = keys.length;
      if (p('assign') === 2) {
        if (keys.length) { const t = keys[keys.length - 1]; for (const v of V) { v.tp = t; v.key = t; } lastP = t; }
        else for (const v of V) if (v.gate) { pedal ? (v.sust = 1) : release(v); }
        return;
      }
      for (const v of V) if (v.gate && v.key === m && !v.sust) { pedal ? (v.sust = 1) : release(v); }
    }
    function setPedal(x) { pedal = x ? 1 : 0; if (!pedal) for (const v of V) if (v.sust) { v.sust = 0; if (v.gate) release(v); } }

    /* SH-101: моно-голос */
    const gm = () => p('gateMode') | 0;                         // 0 GATE+TRIG, 1 GATE, 2 LFO
    const pick = () => keys.length ? (gm() === 0 ? keys[keys.length - 1] : Math.min.apply(null, keys)) : -1;
    function shGate(m, retrig, glide) {
      const v = V[0], was = v.gate; v.key = m; v.tp = m;
      const pm = p('portaMode', 1), gl = glide !== false && (pm === 2 || (pm === 0 && was));
      if (!gl) v.p = m;
      v.gate = 1; v.act = 1; if (!was || v.st === 0 || v.st === 4) { v.st = 1; v.age = 0; v.png = 96; } else if (retrig) v.trig = 1;
    }
    function shRel() { const v = V[0]; v.gate = 0; if (v.st !== 0) v.st = 4; }
    function shNoteDirect(m) { sh.prevNote = m; shGate(m, gm() === 0, true); }

    function shStep(on) {
      /* новый шаг тактового сигнала (on=1) или его спад (on=0) */
      const v = V[0];
      if (!on) { if (sh.seqMode === 2) { if (!sh.nextTie) shRel(); } else if (sh.arp) shRel(); return; }
      const trans = sh.ktrans;
      if (sh.seqMode === 2 && sh.seq.length) {
        const s = sh.seq[sh.sp], tie = s.tie && sh.prevNote >= 0;
        M.seqPos = sh.sp;
        sh.sp = (sh.sp + 1) % sh.seq.length;
        sh.nextTie = sh.seq[sh.sp].tie ? 1 : 0;
        if (s.rest) { shRel(); sh.prevNote = -1; }
        else if (tie && v.gate) { v.tp = s.m; v.p = s.m; if (gm() === 0) v.trig = 1; sh.prevNote = s.m; }
        else { v.tp = s.m; v.p = s.m; v.gate = 1; v.act = 1; v.st = 1; v.age = 0; v.png = 96; sh.prevNote = s.m; }
        return;
      }
      if (sh.arp) {
        const pool = (sh.hold ? sh.latched : keys).slice().sort((a, b) => a - b), n = pool.length;
        if (!n) { shRel(); return; }
        let i;
        if (sh.arp === 1) i = sh.ai % n;
        else if (sh.arp === 3) i = n - 1 - (sh.ai % n);
        else { const per = Math.max(1, 2 * n - 2), j = sh.ai % per; i = j < n ? j : per - j; }
        sh.ai++;
        const m = pool[i]; v.tp = m; v.p = m; v.key = m; v.gate = 1; v.act = 1; v.st = 1; v.age = 0; v.png = 96;
      }
    }

    function shOn(m) {
      if (sh.ktHold && sh.seqMode !== 1) { const d = ((m % 12) + 12) % 12; sh.ktrans = d > 6 ? d - 12 : d; M.ktrans = sh.ktrans; return; }
      if (sh.hold && !keys.length) sh.latched = [];
      const i0 = keys.indexOf(m); if (i0 >= 0) keys.splice(i0, 1); keys.push(m);
      if (sh.hold) { if (sh.latched.indexOf(m) < 0) sh.latched.push(m); }
      if (sh.seqMode === 1) {                                  // запись секвенсора
        const prev = sh.loadPrev;
        if (sh.leg && prev >= 0) sh.seq.push({ m, tie: 1, rest: 0 }); else sh.seq.push({ m, tie: 0, rest: 0 });
        sh.loadPrev = m; M.seqLen = sh.seq.length;
        if (sh.seq.length >= 100) { sh.seqMode = 0; M.seqMode = 0; }
        shNoteDirect(m); return;
      }
      if (sh.seqMode === 2) return;                            // во время проигрывания клавиши только транспонируют (key transpose)
      if (sh.arp) return;                                      // арпеджиатор сам берёт ноты из пула
      if (sh.hold && V[0].gate && gm() !== 0) { /* hold: новая нота заменяет старую */ }
      shNoteDirect(pick());
    }
    function shOff(m) {
      const i0 = keys.indexOf(m); if (i0 >= 0) keys.splice(i0, 1);
      if (sh.seqMode === 1) { if (!keys.length) shRel(); return; }
      if (sh.seqMode === 2 || sh.arp) { if (!sh.arp) return; if (!keys.length && !sh.hold) shRel(); return; }
      if (keys.length) { const t = pick(); V[0].tp = t; V[0].key = t; const pm = p('portaMode', 1); if (!(pm === 2 || pm === 0)) V[0].p = t; }
      else if (!sh.hold) shRel();
    }
    function shButton(b, d) {
      if (b === 'load') {
        if (!d) return;
        if (sh.seqMode === 1) { sh.seqMode = 0; shRel(); }
        else { sh.seqMode = 1; sh.seq = []; sh.loadPrev = -1; sh.sp = 0; shRel(); }
      } else if (b === 'play') {
        if (!d) return;
        if (sh.seqMode === 2) { sh.seqMode = 0; shRel(); M.seqPos = -1; }
        else if (sh.seq.length) { if (sh.seqMode === 1) sh.seqMode = 0; sh.seqMode = 2; sh.sp = 0; sh.nextTie = 0; sh.prevNote = -1; sh.ckPh = 0; sh.ckHigh = 1; shRel(); shStep(1); }
      } else if (b === 'up' || b === 'ud' || b === 'down') {
        if (!d) return; const n = b === 'up' ? 1 : b === 'ud' ? 2 : 3;
        sh.arp = sh.arp === n ? 0 : n; sh.ai = 0; if (!sh.arp) { shRel(); if (keys.length && sh.seqMode === 0) shNoteDirect(pick()); }
        else { if (!keys.length) shRel(); }
      } else if (b === 'hold') {
        if (sh.seqMode === 1) { sh.leg = d ? 1 : 0; return; }
        if (!d) return; sh.hold = sh.hold ? 0 : 1;
        if (sh.hold) sh.latched = keys.slice(); else { sh.latched = []; if (!keys.length && sh.seqMode === 0 && !sh.arp) shRel(); }
      } else if (b === 'kt') {
        if (sh.seqMode === 1) { if (d) { sh.seq.push({ m: 0, tie: 0, rest: 1 }); sh.loadPrev = -1; M.seqLen = sh.seq.length; if (sh.seq.length >= 100) { sh.seqMode = 0; } } return; }
        sh.ktHold = d ? 1 : 0;
      }
      M.seqMode = sh.seqMode; M.arp = sh.arp; M.hold = sh.hold; M.kt = sh.ktHold; M.load = sh.seqMode === 1 ? 1 : 0; M.seqLen = sh.seq.length;
    }

    /* ---------- параметры → коэффициенты (раз в 16 сэмплов) ---------- */
    let A = {};      // вычисленные общие значения
    function ctrlGlobal() {
      const u = 16 / sr;
      if (JUNO) {
        const lv = p('lfoRate') / 10; A.lfoHz = 0.1 * Math.pow(300, lv);
        const dT = p('lfoDelay') / 10 * 3; dly += u; A.dly = dT <= 0.001 ? 1 : Math.min(1, dly / dT);
      } else { A.lfoHz = p('extClk') ? 0 : 0.1 * Math.pow(300, p('lfoRate') / 10); }
      A.vol = Math.pow(p('volume') / 10, 2) * 1.25 * (p('power', 1) ? 1 : 0);
      A.tune = p('tune') / 100;
    }
    function ctrlVoice(v) {
      const e = v.env;
      /* высота */
      let semi = A.tune + v.det;
      if (JUNO) {
        semi += (p('rng', 1) - 1) * 12 + p('ktrans');
        const dep = Math.pow(p('dcoLfo') / 10, 2) * 3 * lfoV * A.dly + Math.pow(p('bendLfo') / 10, 2) * 4 * modAmt * lfoV * A.dly;
        semi += dep + bendX * (p('bendDco') / 10) * 12;
      } else {
        semi += (p('range', 1) - 1) * 12 + (sh.seqMode === 2 ? 0 : (p('transpose', 1) - 1) * 12) + sh.ktrans;
        const lm = lfoV; semi += Math.pow(p('vcoMod') / 10, 2) * 12 * lm + Math.pow(p('lfoMod') / 10, 2) * 8 * modAmt * lm + bendX * (p('bendVco') / 10) * 12;
      }
      v.dt = Math.min(0.45, f2(v.p + semi) / sr);
      /* форма импульса */
      if (JUNO) {
        const pv = p('dcoPwm') / 10; v.pw = p('pwmMode') > 0.5 ? 0.5 + 0.43 * pv * lfoV * A.dly : 0.5 - 0.44 * pv;
      } else {
        const pv = p('pw') / 10, md = p('pwMode', 1);        // 0 LFO, 1 MAN, 2 ENV
        v.pw = md === 0 ? 0.5 + 0.43 * pv * lfoV : md === 2 ? 0.5 - 0.44 * pv * e : 0.5 - 0.44 * pv;
      }
      v.pw = Math.max(0.05, Math.min(0.95, v.pw));
      /* фильтр */
      const fv = p('vcfFreq') / 10, pol = JUNO && p('vcfPol') > 0.5 ? -1 : 1;
      const envA = (p('vcfEnv') / 10), lfoA = Math.pow((JUNO ? p('vcfLfo') : p('vcfMod')) / 10, 2) * 4.5, keyA = p('vcfKey') / 10;
      const bendF = bendX * ((JUNO ? p('bendVcf') : p('bendVcf')) / 10) * 3;
      let oct = fv * 10 + envA * pol * e * 9 + lfoA * lfoV * (JUNO ? A.dly : 1) + keyA * ((v.p + (JUNO ? p('ktrans') : sh.ktrans) + (JUNO ? (p('rng', 1) - 1) * 12 : (p('range', 1) - 1) * 12) - 60) / 12) + bendF + (!JUNO ? Math.pow(p('lfoMod') / 10, 2) * 4 * modAmt * lfoV : 0);
      if (!JUNO) oct += (sh.seqMode === 2 ? 0 : (p('transpose', 1) - 1)) * keyA;
      const fc = Math.min(0.46 * sr, 20 * Math.pow(2, oct));
      const g = Math.tan(PI * fc / sr), G = g / (1 + g); v.G = G; v.G4 = G * G * G * G;
      { const r = Math.min(1, p('vcfRes') / 10); v.k = r <= 0.9 ? r * 4.15 : 3.735 + (r - 0.9) * 12.65; v.kx = Math.pow(Math.max(0, Math.min(1, (v.k - 3.6) / 1.2)), 2); }   // выше 9 фильтр звенит сам; kx — сила «пинга»
      /* огибающая */
      const sA = JUNO ? tmap(p('envA') / 10, 0.0015, 3) : tmap(p('envA') / 10, 0.0015, 4), sD = JUNO ? tmap(p('envD') / 10, 0.0015, 12) : tmap(p('envD') / 10, 0.002, 10), sR = JUNO ? tmap(p('envR') / 10, 0.0015, 12) : tmap(p('envR') / 10, 0.002, 10);
      v.aA = 1 - Math.exp(-1.466 / (sA * sr)); v.aD = 1 - Math.exp(-3.5 / (sD * sr)); v.aR = 1 - Math.exp(-3.5 / (sR * sr)); v.S = p('envS') / 10;
      /* портаменто */
      let pt = 0;
      if (JUNO) pt = portaOn() ? tmap(p('porta') / 10, 0.004, 4) : 0;
      else { const pm = p('portaMode', 1); pt = pm === 1 ? 0 : tmap(p('porta') / 10, 0.004, 5); if (sh.arp || sh.seqMode === 2) pt = 0; }
      v.pg = pt > 0 ? 1 - Math.exp(-1 / (pt * sr)) : 1;
    }

    /* ---------- один голос, один сэмпл ---------- */
    function voice(v) {
      /* огибающая */
      if (v.trig) { v.trig = 0; if (v.gate) { v.st = 1; v.png = 96; } }                 // щелчок запуска «пингует» резонанс: звенящий фильтр стартует сразу, как на железе
      if (!JUNO && gm() === 2) {                                  // режим LFO: огибающую перезапускает LFO, пока держишь клавишу
        const eg = v.gate && lfoPhHi ? 1 : 0;
        if (eg && !v.eg) v.st = 1; else if (!eg && v.eg && v.st !== 0) v.st = 4;
        v.eg = eg;
      }
      switch (v.st) {
        case 1: v.env += (1.3 - v.env) * v.aA; if (v.env >= 1) { v.env = 1; v.st = 2; } break;
        case 2: v.env += (v.S - v.env) * v.aD; if (Math.abs(v.env - v.S) < 2e-4) v.st = 3; break;
        case 3: v.env += (v.S - v.env) * 0.01; break;
        case 4: v.env -= v.env * v.aR; if (v.env < 2e-4) { v.env = 0; v.st = 0; } break;
      }
      v.p += (v.tp - v.p) * v.pg;
      /* осцилляторы */
      const dt = v.dt, t = (v.ph += dt) >= 1 ? (v.ph -= 1) : v.ph;
      let s = 0;
      if (JUNO) {
        if (p('saw', 1) > 0.5) s += 0.55 * (2 * t - 1 - blep(t, dt));
        if (p('pulse') > 0.5) { const w = v.pw; let q = t < w ? 1 : -1; q += blep(t, dt); let t2 = t - w; if (t2 < 0) t2 += 1; q -= blep(t2, dt); s += 0.55 * q; }
        const sl = p('sub') / 10; if (sl > 0) { const dts = dt * 0.5; const ts = (v.sph += dts) >= 1 ? (v.sph -= 1) : v.sph; let q = ts < 0.5 ? 1 : -1; q += blep(ts, dts); let t2 = ts - 0.5; if (t2 < 0) t2 += 1; q -= blep(t2, dts); s += 0.5 * sl * q; }
      } else {
        const sq = p('sqLvl') / 10, sw = p('sawLvl') / 10, sb = p('subLvl') / 10;
        if (sw > 0) s += 0.55 * sw * (2 * t - 1 - blep(t, dt));
        if (sq > 0) { const w = v.pw; let q = t < w ? 1 : -1; q += blep(t, dt); let t2 = t - w; if (t2 < 0) t2 += 1; q -= blep(t2, dt); s += 0.55 * sq * q; }
        if (sb > 0) {
          const sw3 = p('subWave') | 0, dts = dt * (sw3 === 0 ? 0.5 : 0.25), ts = (v.sph += dts) >= 1 ? (v.sph -= 1) : v.sph, w = sw3 === 2 ? 0.25 : 0.5;
          let q = ts < w ? 1 : -1; q += blep(ts, dts); let t2 = ts - w; if (t2 < 0) t2 += 1; q -= blep(t2, dts); s += 0.55 * sb * q;
        }
      }
      const nl = p('noise') / 10; if (nl > 0) { v.nr ^= v.nr << 13; v.nr ^= v.nr >>> 17; v.nr ^= v.nr << 5; s += 0.5 * nl * (((v.nr >>> 0) / 2147483648) - 1); }
      /* HPF (JUNO) */
      if (JUNO) {
        const h = p('hpf', 1) | 0;
        if (h === 0) { v.lp += 0.026 * (s - v.lp); s += 0.9 * v.lp; }
        else if (h > 1) { v.lp += (h === 2 ? 0.031 : 0.092) * (s - v.lp); s -= v.lp; }
      }
      /* VCF 24 дБ */
      const G = v.G, g1 = 1 - G, k = v.k;
      const sg = G * G * G * g1 * v.z0 + G * G * g1 * v.z1 + G * g1 * v.z2 + g1 * v.z3;
      let pg = 0; if (v.png > 0) { pg = 0.9 * v.kx * (v.png-- / 96); }
      let u = (s + pg + (rnd() * 1e-5) - k * sg) / (1 + k * v.G4); u = tanh3(u);
      let vv = (u - v.z0) * G, y = vv + v.z0; v.z0 = y + vv;
      vv = (y - v.z1) * G; y = vv + v.z1; v.z1 = y + vv;
      vv = (y - v.z2) * G; y = vv + v.z2; v.z2 = y + vv;
      vv = (y - v.z3) * G; y = vv + v.z3; v.z3 = y + vv;
      /* VCA */
      let a;
      if (p(JUNO ? 'vcaMode' : 'vcaMode') > 0.5) { v.amp += ((v.gate ? 1 : 0) - v.amp) * 0.011; a = v.amp; }
      else { a = v.env; v.amp = a; }
      if (JUNO) a *= (p('vcaLevel') / 10) * 2.0 * (p('assign') === 2 ? 0.5 : 1);       // UNISON: шесть голосов на одну ноту, без поправки громкость скачет в 6 раз
      if (v.st === 0 && v.amp < 1e-4 && !v.gate) v.act = 0;
      return y * a;
    }
    let lfoPhHi = 1;

    /* ---------- главный цикл ---------- */
    function process(oL, oR, n) {
      const cr = 16;
      for (let i = 0; i < n; i++) {
        /* LFO / такт */
        if ((cnt++ & 15) === 0) {
          ctrlGlobal();
          const inc = A.lfoHz * cr / sr, wasHi = lfoPhHi;
          lfoPh += inc; let wrapped = 0; if (lfoPh >= 1) { lfoPh -= 1; wrapped = 1; }
          const shape = JUNO ? 0 : (p('lfoWave') | 0);
          if (wrapped && shape === 2) lfoHold = rnd();
          lfoPhHi = lfoPh < 0.5 ? 1 : 0;
          lfoV = shape === 0 ? (lfoPh < 0.5 ? 4 * lfoPh - 1 : 3 - 4 * lfoPh) : shape === 1 ? (lfoPh < 0.5 ? 1 : -1) : shape === 2 ? lfoHold : (lfoNz += 0.35 * (rnd() - lfoNz));
          M.lfo = lfoPhHi; M.ck = (!JUNO && p('extClk')) ? sh.ckHigh : lfoPhHi;      // лампа RATE: от внешнего такта, если он подключён
          if (!JUNO && !p('extClk')) {                                    // внутренний такт = LFO/CLK RATE
            if (lfoPhHi && !wasHi) { sh.ckHigh = 1; shStep(1); } else if (!lfoPhHi && wasHi) { sh.ckHigh = 0; shStep(0); }
          }
          for (let j = 0; j < NV; j++) { const v = V[j]; if (v.act) { v.age++; ctrlVoice(v); } }
          if (cnt === 16) for (let j = 0; j < NV; j++) ctrlVoice(V[j]);
        }
        let x = 0, nv = 0;
        for (let j = 0; j < NV; j++) { const v = V[j]; if (v.act) { x += voice(v); nv++; } }
        x *= JUNO ? 0.36 : 0.7;
        let L = x, R = x;
        if (JUNO) {
          const cm = p('chorus') | 0;
          cbuf[cw] = x;
          if (cm > 0) {
            cph += (cm === 1 ? 0.513 : 0.863) / sr; if (cph >= 1) cph -= 1;
            const tri = cph < 0.5 ? 4 * cph - 1 : 3 - 4 * cph, c0 = 0.0035 * sr, dep = (cm === 1 ? 0.0011 : 0.0019) * sr;
            const dl = c0 + dep * tri, dr = c0 - dep * tri;
            let rp = cw - dl; if (rp < 0) rp += CL; let i0 = rp | 0, fr = rp - i0; const wl = cbuf[i0 & (CL - 1)] * (1 - fr) + cbuf[(i0 + 1) & (CL - 1)] * fr;
            rp = cw - dr; if (rp < 0) rp += CL; i0 = rp | 0; fr = rp - i0; const wr = cbuf[i0 & (CL - 1)] * (1 - fr) + cbuf[(i0 + 1) & (CL - 1)] * fr;
            wlpL += 0.45 * (wl - wlpL); wlpR += 0.45 * (wr - wlpR);
            L = 0.62 * x + 0.62 * wlpL; R = 0.62 * x + 0.62 * wlpR;
          }
          cw = (cw + 1) & (CL - 1);
        }
        L = tanh3(L * A.vol * 0.9) / 0.9 * 1; R = tanh3(R * A.vol * 0.9) / 0.9 * 1;
        oL[i] = L; oR[i] = R;
        const al = Math.max(Math.abs(L), Math.abs(R)); if (al > M.out) M.out = al; M.voices = nv;
      }
      M.out *= 0.9;
    }

    /* ---------- очередь событий (секвенсор студии) ---------- */
    function ev(e) {
      if (e.e === 'on') on(e.m); else if (e.e === 'off') off(e.m);
      else if (e.e === 'clk') { sh.ckHigh = 1; shStep(1); } else if (e.e === 'cko') { sh.ckHigh = 0; shStep(0); }
    }
    function render(oL, oR, n, start) {
      let pp = 0;
      while (Q.length && Q[0].f < start + n) {
        const e = Q.shift(), k = Math.max(pp, Math.min(n, e.f - start));
        if (k > pp) { process(oL.subarray(pp, k), oR.subarray(pp, k), k - pp); pp = k; }
        ev(e);
      }
      if (pp < n) process(oL.subarray(pp, n), oR.subarray(pp, n), n - pp);
    }
    function on(m) { JUNO ? jOn(m) : shOn(m); }
    function off(m) {
      if (m === undefined) { allOff(); return; }
      JUNO ? jOff(m) : shOff(m);
    }
    function allOff() { keys.length = 0; nHeld = 0; pedal = 0; for (const v of V) { v.sust = 0; if (v.gate) release(v); } if (!JUNO) { sh.latched = []; sh.hold = 0; M.hold = 0; } }
    return {
      P, M, process, render, sh,
      at(f, e, m) { let i = Q.length; while (i && Q[i - 1].f > f) i--; Q.splice(i, 0, { f, e, m }); },
      clearQ() { Q = []; },
      setParam(k, v) { P[k] = v; },
      on, off, allOff, setPedal,
      btn: shButton,
      bend(x, y) { bendX = Math.max(-1, Math.min(1, x)); modAmt = Math.max(0, Math.min(1, y)); },
      setKt(v) { if (JUNO) P.ktrans = v; },
      reset() { for (const v of V) { v.z0 = v.z1 = v.z2 = v.z3 = 0; v.env = 0; v.st = 0; v.act = 0; v.gate = 0; v.amp = 0; } keys.length = 0; }
    };
  }

  /* =================== таблицы регуляторов =================== */
  const hz = x => x < 1 ? x.toFixed(2) + ' Гц' : x < 100 ? x.toFixed(1) + ' Гц' : Math.round(x) + ' Гц';
  const fq = x => x < 1000 ? Math.round(x) + ' Гц' : (x / 1000).toFixed(x < 10000 ? 2 : 1) + ' кГц';
  const sec = x => x < 1 ? Math.round(x * 1000) + ' мс' : x.toFixed(x < 10 ? 2 : 1) + ' с';
  const pc = v => Math.round(v * 10) + '%';
  const tm = (a, b) => v => sec(a * Math.pow(b / a, v / 10));
  const num = v => v.toFixed(1);
  const lab = arr => v => arr[Math.round(v)];

  /* id, тип, min, max, def, имя, подсказка, формат */
  const J = [
    ['lfoRate', 'sl', 0, 10, 4, 'LFO: RATE (скорость)', 'Скорость низкочастотного генератора. Он качает высоту (вибрато), срез фильтра (вау) и ширину импульса. От 0.1 до 30 Гц.', v => hz(0.1 * Math.pow(300, v / 10))],
    ['lfoDelay', 'sl', 0, 10, 0, 'LFO: DELAY (задержка)', 'Через сколько LFO «включается» после нажатия. Нужна для вибрато, которое появляется не сразу, как у скрипача. До 3 секунд.', v => sec(v / 10 * 3)],
    ['rng', 'st', 0, 2, 1, 'DCO: RANGE (октава)', 'Октавный регистр: 16′ — на октаву ниже, 8′ — нормальная высота, 4′ — на октаву выше.', lab(["16′ (бас)", "8′", "4′ (высокий)"])],
    ['dcoLfo', 'sl', 0, 10, 0, 'DCO: LFO (вибрато)', 'Глубина вибрато: сколько LFO качает высоту звука. Для живого вибрато ставь маленькое значение.', v => pc(v)],
    ['dcoPwm', 'sl', 0, 10, 0, 'DCO: PWM (ширина импульса)', 'Если переключатель в MAN, движок задаёт ширину импульса (чем выше, тем уже и «носовее»). Если в LFO, движок задаёт глубину качания ширины. Так получается плывущий «хоровой» тембр.', (v, o) => o && o.pwmMode > 0.5 ? 'глубина ' + pc(v) : 'ширина ' + Math.round(50 - v * 4.4) + '%'],
    ['pwmMode', 'sw', 0, 1, 0, 'PWM MODE (LFO / MAN)', 'MAN: ширину импульса задаёт движок. LFO: ширину качает LFO.', v => v > 0.5 ? 'LFO' : 'MAN'],
    ['pulse', 'bt', 0, 1, 0, 'DCO: прямоугольник (PULSE)', 'Включает импульсную волну. Пустой, «деревянный» тембр, ширина управляется PWM. Можно держать вместе с пилой.', v => v > 0.5 ? 'ВКЛ' : 'ВЫКЛ'],
    ['saw', 'bt', 0, 1, 1, 'DCO: пила (SAW)', 'Включает пилообразную волну. Яркая, богатая гармониками, основа струнных и брасса.', v => v > 0.5 ? 'ВКЛ' : 'ВЫКЛ'],
    ['sub', 'sl', 0, 10, 0, 'DCO: SUB (суб-осциллятор)', 'Громкость прямоугольника на октаву ниже. Добавляет вес и бас.', v => pc(v)],
    ['noise', 'sl', 0, 10, 0, 'DCO: NOISE (шум)', 'Громкость белого шума. Для дыхания, ветра, перкуссии и хриплых атак.', v => pc(v)],
    ['hpf', 'st', 0, 3, 1, 'HPF (фильтр верхних частот)', 'Ступенчатый срез низов. 0 — добавляет басу, 1 — плоско, 2 и 3 — всё сильнее вырезают низ. Помогает, когда аккорд мутнит микс.', lab(['0: бас +', '1: плоско', '2: срез ≈240 Гц', '3: срез ≈720 Гц'])],
    ['vcfFreq', 'sl', 0, 10, 8, 'VCF: FREQ (срез)', 'Частота среза фильтра нижних частот 24 дБ/окт. Ниже — звук темнее и глуше, выше — ярче.', v => fq(20 * Math.pow(2, v))],
    ['vcfRes', 'sl', 0, 10, 0, 'VCF: RES (резонанс)', 'Подчёркивает частоту среза. На максимуме фильтр сам начинает звенеть, как синусоида.', v => pc(v)],
    ['vcfPol', 'sw', 0, 1, 0, 'VCF: полярность огибающей', 'Нормальная: огибающая открывает фильтр. Инверсная: огибающая его закрывает (необычные эффекты).', v => v > 0.5 ? 'инверсия' : 'нормальная'],
    ['vcfEnv', 'sl', 0, 10, 0, 'VCF: ENV (огибающая → срез)', 'Насколько огибающая раскрывает фильтр при нажатии. Главная ручка «вау»-атаки, баса и брасса.', v => pc(v)],
    ['vcfLfo', 'sl', 0, 10, 0, 'VCF: LFO (рычание)', 'Глубина качания среза фильтра от LFO. Эффект «вау» и «рычание».', v => pc(v)],
    ['vcfKey', 'sl', 0, 10, 5, 'VCF: KYBD (трекинг)', 'Следование среза за высотой ноты. На 100% фильтр открывается вслед за нотой, и тембр одинаков на всей клавиатуре.', v => pc(v)],
    ['vcaMode', 'sw', 0, 1, 0, 'VCA: ENV / GATE', 'ENV: громкость ведёт огибающая (ADSR). GATE: звук просто включён, пока держишь клавишу (как орган).', v => v > 0.5 ? 'GATE' : 'ENV'],
    ['vcaLevel', 'sl', 0, 10, 6, 'VCA: LEVEL (уровень голоса)', 'Громкость самих голосов. Чтобы выровнять громкость разных патчей. Слишком высокий уровень искажает.', v => pc(v)],
    ['envA', 'sl', 0, 10, 0.3, 'ENV: A (атака)', 'Время нарастания звука после нажатия. От 1.5 мс до 3 с. Короткая даёт щипок, длинная — медленный пэд.', tm(0.0015, 3)],
    ['envD', 'sl', 0, 10, 3, 'ENV: D (спад)', 'За сколько звук падает от пика до уровня S. От 1.5 мс до 12 с.', tm(0.0015, 12)],
    ['envS', 'sl', 0, 10, 7, 'ENV: S (удержание)', 'Уровень, на котором звук держится, пока зажата клавиша. На нуле звук после спада затихает полностью (щипок, колокол).', v => pc(v)],
    ['envR', 'sl', 0, 10, 2, 'ENV: R (затухание)', 'Как долго звук затихает после отпускания клавиши. От 1.5 мс до 12 с.', tm(0.0015, 12)],
    ['chorus', 'st', 0, 2, 1, 'CHORUS (хорус)', 'Фирменный хорус: звук расщепляется на два слегка плывущих канала и разъезжается по стерео. OFF — без эффекта, I — мягкий, II — сильнее и шире.', lab(['OFF', 'I', 'II'])],
    ['volume', 'kn', 0, 10, 7, 'VOLUME (громкость)', 'Общая громкость синтезатора.', v => pc(v)],
    ['porta', 'kn', 0, 10, 2, 'PORTAMENTO (время)', 'Время «скольжения» между нотами. Работает при включённом переключателе и в режимах Poly 2 и Unison.', v => sec(0.004 * Math.pow(1000, v / 10))],
    ['portaSw', 'sw', 0, 1, 0, 'PORTAMENTO: ON / OFF', 'Включает скольжение. В режиме Poly 1 глайда нет, он слышен в Poly 2 и Unison.', v => v > 0.5 ? 'ВКЛ' : 'ВЫКЛ'],
    ['bendDco', 'sl', 0, 10, 4, 'BENDER: DCO (высота)', 'На сколько рычаг гнёт высоту звука влево-вправо. Максимум ±1 октава.', v => '±' + Math.round(v * 1.2) / 10 + ' окт.'],
    ['bendVcf', 'sl', 0, 10, 0, 'BENDER: VCF (срез)', 'Насколько рычаг влево-вправо ещё и двигает срез фильтра.', v => pc(v)],
    ['bendLfo', 'sl', 0, 10, 3, 'BENDER: LFO (вибрато рычагом)', 'Глубина вибрато, которое включается, когда толкаешь рычаг от себя (назад).', v => pc(v)]
  ];
  const S = [
    ['tune', 'kn', -50, 50, 0, 'TUNE (подстройка)', 'Тонкая настройка высоты, ±50 центов. Чтобы подстроиться под другой инструмент.', v => (v > 0 ? '+' : '') + Math.round(v) + ' ц'],
    ['lfoRate', 'sl', 0, 10, 4, 'LFO/CLK RATE (скорость)', 'Скорость LFO. Она же задаёт темп арпеджио и секвенсора. Индикатор рядом мигает в такт.', v => hz(0.1 * Math.pow(300, v / 10))],
    ['lfoWave', 'st', 0, 3, 0, 'MODULATOR: WAVE FORM', 'Форма LFO: треугольник (плавное вибрато), прямоугольник (трель), RANDOM (случайные скачки, «компьютерные» ноты), NOISE (быстрый шум).', lab(['треугольник', 'прямоугольник', 'RANDOM (S&H)', 'NOISE'])],
    ['vcoMod', 'sl', 0, 10, 0, 'VCO: MOD (вибрато)', 'Глубина качания высоты от LFO. Вибрато, трель или «случайные ноты».', v => pc(v)],
    ['range', 'st', 0, 3, 1, 'VCO: RANGE (октава)', 'Регистр: 16′ (бас), 8′ (норма), 4′, 2′ (высоко).', lab(["16′", "8′", "4′", "2′"])],
    ['pw', 'sl', 0, 10, 0, 'VCO: PULSE WIDTH', 'Ширина импульса. В MAN движок задаёт её сам, в LFO и ENV движок задаёт глубину качания. Чем уже импульс, тем тоньше звук.', (v, o) => o && o.pwMode !== 1 ? 'глубина ' + pc(v) : 'ширина ' + Math.round(50 - v * 4.4) + '%'],
    ['pwMode', 'st', 0, 2, 1, 'VCO: PWM MODE', 'LFO: ширину качает LFO. MAN: задаёт движок. ENV: ширину ведёт огибающая (импульс сужается в начале ноты).', lab(['LFO', 'MAN', 'ENV'])],
    ['sqLvl', 'sl', 0, 10, 7, 'MIXER: прямоугольник', 'Громкость прямоугольной (импульсной) волны в смеси перед фильтром.', v => pc(v)],
    ['sawLvl', 'sl', 0, 10, 0, 'MIXER: пила', 'Громкость пилообразной волны. Ярче и «жужжащее», чем прямоугольник.', v => pc(v)],
    ['subLvl', 'sl', 0, 10, 0, 'MIXER: SUB OSC (громкость)', 'Громкость суб-осциллятора: прямоугольника ниже основного тона. Для жирного баса.', v => pc(v)],
    ['subWave', 'st', 0, 2, 0, 'SUB OSC: форма и высота', 'Переключатель суб-осциллятора: на октаву ниже (квадрат), на две октавы ниже (квадрат), на две октавы ниже (узкий импульс 25%).', lab(['−1 окт, квадрат', '−2 окт, квадрат', '−2 окт, импульс 25%'])],
    ['noise', 'sl', 0, 10, 0, 'MIXER: NOISE (шум)', 'Громкость шума. Для перкуссии, ударов, ветра и хэтов.', v => pc(v)],
    ['vcfFreq', 'sl', 0, 10, 7, 'VCF: FREQ (срез)', 'Частота среза фильтра 24 дБ/окт (10 Гц — 20 кГц). Ниже — глуше, выше — ярче.', v => fq(20 * Math.pow(2, v))],
    ['vcfRes', 'sl', 0, 10, 0, 'VCF: RES (резонанс)', 'Подчёркивает срез. На максимуме фильтр звенит сам: из этого делают «зап»-эффекты и басовые удары.', v => pc(v)],
    ['vcfEnv', 'sl', 0, 10, 0, 'VCF: ENV (огибающая → срез)', 'Насколько огибающая раскрывает фильтр при нажатии. Основа «сочного» баса и ацида.', v => pc(v)],
    ['vcfMod', 'sl', 0, 10, 0, 'VCF: MOD (LFO → срез)', 'Глубина качания среза от LFO. «Рычание» и вау.', v => pc(v)],
    ['vcfKey', 'sl', 0, 10, 5, 'VCF: KYBD (трекинг)', 'Следование среза за высотой ноты, 0–100%. Обычно ставят на максимум, чтобы тембр не менялся вдоль клавиатуры.', v => pc(v)],
    ['vcaMode', 'sw', 0, 1, 0, 'VCA: ENV / GATE', 'ENV: громкостью управляет огибающая. GATE: звук просто включён, пока нажата клавиша.', v => v > 0.5 ? 'GATE' : 'ENV'],
    ['gateMode', 'st', 0, 2, 0, 'ENV: GATE / TRIG', 'GATE+TRIG: огибающая стартует заново на каждую клавишу, даже если играешь легато. GATE: при легато огибающая не перезапускается. LFO: огибающую запускает LFO, пока держишь клавишу.', lab(['GATE+TRIG', 'GATE', 'LFO'])],
    ['envA', 'sl', 0, 10, 0.3, 'ENV: A (атака)', 'Время нарастания, от 1.5 мс до 4 с.', tm(0.0015, 4)],
    ['envD', 'sl', 0, 10, 3, 'ENV: D (спад)', 'Время спада от пика до уровня S, от 2 мс до 10 с.', tm(0.002, 10)],
    ['envS', 'sl', 0, 10, 6, 'ENV: S (удержание)', 'Уровень, на котором звук держится. На нуле нота затихает сама, как щипок.', v => pc(v)],
    ['envR', 'sl', 0, 10, 1.5, 'ENV: R (затухание)', 'Время затухания после отпускания клавиши, от 2 мс до 10 с.', tm(0.002, 10)],
    ['volume', 'kn', 0, 10, 7, 'VOLUME (громкость)', 'Общая громкость.', v => pc(v)],
    ['porta', 'kn', 0, 10, 2, 'PORTAMENTO (время)', 'Время скольжения между нотами, от 0 до 5 с. Действует при режиме AUTO или ON.', v => sec(0.004 * Math.pow(1250, v / 10))],
    ['portaMode', 'st', 0, 2, 1, 'PORTAMENTO MODE', 'OFF — выключено. ON — всегда скользит. AUTO — скользит только когда играешь легато (нажимаешь следующую клавишу, не отпустив предыдущую). При арпеджио глайд не работает.', lab(['AUTO', 'OFF', 'ON'])],
    ['transpose', 'st', 0, 2, 1, 'TRANSPOSE (L / M / H)', 'Сдвиг всего звучания на октаву вниз (L), без сдвига (M) или вверх (H). Во время секвенсора не работает.', lab(['L (−1 окт)', 'M', 'H (+1 окт)'])],
    ['bendVco', 'sl', 0, 10, 4, 'BENDER: VCO (высота)', 'Насколько рычаг гнёт высоту (до ±1200 центов).', v => '±' + Math.round(v * 120) + ' ц'],
    ['bendVcf', 'sl', 0, 10, 0, 'BENDER: VCF (срез)', 'Насколько рычаг двигает срез фильтра.', v => pc(v)],
    ['lfoMod', 'sl', 0, 10, 3, 'LFO MOD (рычагом назад)', 'Глубина вибрато и рычания, когда толкаешь рычаг от себя или жмёшь кнопку на нём.', v => pc(v)]
  ];
  const mk = arr => { const o = {}; arr.forEach(a => { o[a[0]] = { id: a[0], t: a[1], min: a[2], max: a[3], def: a[4], ru: a[5], tip: a[6], f: a[7] }; }); return o; };
  const CTL = { juno: mk(J), sh: mk(S) };
  const DEF = { juno: {}, sh: {} };
  Object.keys(CTL.juno).forEach(k => { DEF.juno[k] = CTL.juno[k].def; });
  Object.keys(CTL.sh).forEach(k => { DEF.sh[k] = CTL.sh[k].def; });
  DEF.juno.assign = 0; DEF.juno.ktrans = 0; DEF.juno.pedal = 0; DEF.sh.power = 1; DEF.sh.extClk = 0;
  const fmt = (kind, id, v, vals) => { const c = CTL[kind][id]; return c ? (c.f ? c.f(v, vals) : num(v)) : num(v); };

  /* =================== патчи JUNO-106 (свои, 6 групп по 8) =================== */
  const jp = o => Object.assign({}, DEF.juno, o);
  const JUNO_PATCHES = {
    A11: ['Тёплый пэд', jp({ saw: 1, pulse: 1, pwmMode: 1, dcoPwm: 4, lfoRate: 2, sub: 2, vcfFreq: 5.5, vcfRes: 1, vcfEnv: 2.5, envA: 5.2, envD: 6, envS: 8, envR: 6, chorus: 2, hpf: 1, vcaLevel: 5 })],
    A12: ['Струнные', jp({ saw: 1, pulse: 0, dcoLfo: 1.2, lfoRate: 5.5, lfoDelay: 4, vcfFreq: 6.5, vcfEnv: 1, envA: 4.2, envD: 5, envS: 9, envR: 5.5, chorus: 2, hpf: 2 })],
    A13: ['Медь', jp({ saw: 1, pulse: 1, dcoPwm: 1.5, vcfFreq: 2.8, vcfRes: 2, vcfEnv: 6, vcfKey: 6, envA: 1.8, envD: 4.2, envS: 6.5, envR: 1.8, chorus: 1, hpf: 1 })],
    A14: ['Хор (воздух)', jp({ saw: 0, pulse: 1, pwmMode: 1, dcoPwm: 3, lfoRate: 1.5, noise: 0.8, vcfFreq: 5, vcfRes: 3, vcfEnv: 1, envA: 6, envD: 5, envS: 8, envR: 7, chorus: 2, hpf: 2 })],
    A15: ['Космос', jp({ saw: 1, pulse: 1, pwmMode: 1, dcoPwm: 6, lfoRate: 1, vcfFreq: 4, vcfRes: 4, vcfEnv: 2, vcfLfo: 3, envA: 7.5, envD: 7, envS: 7, envR: 8.2, chorus: 2, hpf: 1 })],
    A16: ['Орган', jp({ saw: 0, pulse: 1, sub: 6, vcfFreq: 7, vcfKey: 10, vcaMode: 1, envA: 0, envD: 0, envS: 10, envR: 0.6, chorus: 1, hpf: 1, vcaLevel: 5, dcoLfo: 0.8, lfoRate: 6 })],
    A17: ['Стеклянный клавиш', jp({ saw: 0, pulse: 1, dcoPwm: 2.5, vcfFreq: 4, vcfRes: 1.5, vcfEnv: 4, vcfKey: 8, envA: 0.2, envD: 3.6, envS: 2, envR: 3, chorus: 1, hpf: 2 })],
    A18: ['Колокольчики', jp({ saw: 0, pulse: 1, dcoPwm: 3.5, sub: 0, noise: 0.4, vcfFreq: 6.5, vcfRes: 2.5, vcfEnv: 3, vcfKey: 10, rng: 2, envA: 0, envD: 5.2, envS: 0, envR: 5.8, chorus: 2, hpf: 3 })],
    A21: ['Саб-бас', jp({ saw: 0, pulse: 1, sub: 8, dcoPwm: 0, vcfFreq: 1.5, vcfRes: 1, vcfEnv: 4, vcfKey: 3, rng: 0, envA: 0.1, envD: 3.2, envS: 3, envR: 1.2, chorus: 0, hpf: 0, assign: 1, vcaLevel: 6 })],
    A22: ['Бас с хрустом', jp({ saw: 1, pulse: 1, sub: 5, dcoPwm: 1, vcfFreq: 1.2, vcfRes: 4.5, vcfEnv: 6.5, vcfKey: 2, rng: 0, envA: 0, envD: 2.6, envS: 1.5, envR: 1.2, chorus: 0, hpf: 0 })],
    A23: ['Ацидный бас', jp({ saw: 1, pulse: 0, sub: 3, vcfFreq: 0.6, vcfRes: 7.5, vcfEnv: 7.5, vcfKey: 0, rng: 0, envA: 0, envD: 2.2, envS: 0.5, envR: 1.4, chorus: 0, hpf: 1, assign: 1, portaSw: 1, porta: 1.2 })],
    A24: ['Мягкий моно-лид', jp({ saw: 1, pulse: 1, dcoPwm: 2, dcoLfo: 1.4, lfoRate: 5.8, lfoDelay: 3, vcfFreq: 4.5, vcfRes: 2, vcfEnv: 3.5, envA: 0.4, envD: 4, envS: 7, envR: 2.2, chorus: 1, assign: 2, portaSw: 1, porta: 1.5 })],
    A25: ['Юнисон-лид', jp({ saw: 1, pulse: 0, sub: 2, vcfFreq: 5.5, vcfRes: 1.5, vcfEnv: 2.5, envA: 0.3, envD: 3.5, envS: 7.5, envR: 1.8, chorus: 2, assign: 2, portaSw: 1, porta: 1.8 })],
    A26: ['Пила-аккорд', jp({ saw: 1, pulse: 1, dcoPwm: 0.5, vcfFreq: 5.6, vcfRes: 1.5, vcfEnv: 2, vcfKey: 8, envA: 0.5, envD: 3.2, envS: 5.5, envR: 1.5, chorus: 2, hpf: 1 })],
    A27: ['Аккорд-щипок', jp({ saw: 1, pulse: 1, dcoPwm: 2, vcfFreq: 3.8, vcfRes: 2, vcfEnv: 5, vcfKey: 7, envA: 0, envD: 3, envS: 1.2, envR: 2, chorus: 1, hpf: 2 })],
    A28: ['Тёмный стаб', jp({ saw: 1, pulse: 0, sub: 3, vcfFreq: 3.5, vcfRes: 3.5, vcfEnv: 6, vcfKey: 4, envA: 0, envD: 2.8, envS: 0.6, envR: 2.2, chorus: 2, hpf: 1, vcaLevel: 6.5 })],
    A31: ['Вау-свип', jp({ saw: 1, pulse: 1, vcfFreq: 2, vcfRes: 5.5, vcfLfo: 6, lfoRate: 3.2, vcfEnv: 0, envA: 0.5, envD: 4, envS: 9, envR: 3.5, chorus: 2, hpf: 1 })],
    A32: ['Ветер', jp({ saw: 0, pulse: 0, noise: 8, vcfFreq: 3.5, vcfRes: 6, vcfLfo: 3, lfoRate: 1.5, vcfEnv: 3, envA: 7.5, envD: 7, envS: 8, envR: 8.5, chorus: 2, hpf: 2 })],
    A33: ['Лазер', jp({ saw: 1, pulse: 0, noise: 0.3, vcfFreq: 7, vcfRes: 5, vcfEnv: 0, vcfLfo: 8, lfoRate: 8.2, dcoLfo: 8, envA: 0, envD: 4.5, envS: 0, envR: 2.5, chorus: 1, hpf: 1 })],
    A34: ['Хэт-шум', jp({ saw: 0, pulse: 0, noise: 9, vcfFreq: 8.8, vcfRes: 1, vcfEnv: 0, vcfKey: 0, envA: 0, envD: 1.6, envS: 0, envR: 1.4, chorus: 0, hpf: 3, vcaLevel: 5 })]
  };
  const bankNames = { 1: 'Пэды и струнные', 2: 'Басы и лиды', 3: 'Эффекты' };

  /* =================== рецепты (учебные патчи) =================== */
  const RECIPES = {
    juno: [
      { id: 'j_pad', t: 'Классический пэд', why: 'Импульс + пила, ширину импульса качает LFO (PWM), хорус II и медленная атака. Так звучит то самое «плывущее» полотно.', set: JUNO_PATCHES.A11[1], note: 57 },
      { id: 'j_bass', t: 'Бас с суб-осциллятором', why: 'Регистр 16′, суб на 8, фильтр почти закрыт, огибающая раскрывает его на атаке: «пух» на каждой ноте. Хорус выключен, чтобы низ не плыл.', set: JUNO_PATCHES.A21[1], note: 40 },
      { id: 'j_strings', t: 'Струнные', why: 'Одна пила, мягкое вибрато с задержкой, длинные атака и затухание, хорус II.', set: JUNO_PATCHES.A12[1], note: 57 },
      { id: 'j_brass', t: 'Медь', why: 'Огибающая открывает фильтр медленнее, чем громкость: звук «надувается» как труба.', set: JUNO_PATCHES.A13[1], note: 55 },
      { id: 'j_acid', t: 'Ацид-бас (Poly 2 + глайд)', why: 'Узкий срез, высокий резонанс и сильная огибающая фильтра. Поставь Poly 2 и включи Portamento: ноты скользят.', set: JUNO_PATCHES.A23[1], note: 40 },
      { id: 'j_wow', t: 'Вау от LFO', why: 'LFO медленно качает срез фильтра, при высоком резонансе получается «речевой» вау-свип.', set: JUNO_PATCHES.A31[1], note: 52 },
      { id: 'j_air', t: 'Хор и воздух', why: 'Импульс плюс чуть шума, резонанс около середины: дыхание и «ааа».', set: JUNO_PATCHES.A14[1], note: 60 },
      { id: 'j_init', t: 'С нуля (одна пила)', why: 'Чистая заготовка: одна пила, фильтр открыт, хорус I. Крути по одной ручке и слушай, что меняется.', set: DEF.juno, note: 57 }
    ],
    sh: [
      { id: 's_bass', t: 'Классический бас', why: 'Квадрат + суб на две октавы вниз, фильтр почти закрыт, короткая огибающая. Базовый «101-й» бас.', set: { sqLvl: 8, sawLvl: 0, subLvl: 7, subWave: 1, noise: 0, vcfFreq: 2.2, vcfRes: 3, vcfEnv: 5, vcfKey: 3, envA: 0, envD: 3, envS: 1.5, envR: 1.5, range: 1, portaMode: 1, volume: 8 }, note: 40 },
      { id: 's_acid', t: 'Ацид (пила + резонанс)', why: 'Пила, высокий резонанс и сильная огибающая фильтра. Включи портаменто AUTO и играй легато: ноты скользят.', set: { sqLvl: 0, sawLvl: 10, subLvl: 0, vcfFreq: 1.3, vcfRes: 8, vcfEnv: 7, vcfKey: 0, envA: 0, envD: 2.4, envS: 0, envR: 1.4, range: 1, portaMode: 0, porta: 1.2, gateMode: 1, volume: 10 }, note: 40 },
      { id: 's_zap', t: 'Зап / лазер', why: 'Генераторы выключены, резонанс на максимум: фильтр звенит сам. Огибающая быстро роняет срез сверху вниз, получается падающий «пью».', set: { sqLvl: 0, sawLvl: 0, subLvl: 0, noise: 0, vcfFreq: 3.5, vcfRes: 10, vcfEnv: 7.5, vcfKey: 0, envA: 0, envD: 5, envS: 0, envR: 1.5, range: 1, vcaMode: 0 }, note: 60 },
      { id: 's_kick', t: 'Кик из самоосцилляции', why: 'Резонанс 100%, генераторов нет, срез низко. Огибающая подбрасывает срез вверх и роняет: фильтр звенит синусом, частота падает с 200 до 60 Гц. Это бочка.', set: { sqLvl: 0, sawLvl: 0, subLvl: 0, noise: 0, vcfFreq: 1.5, vcfRes: 10, vcfEnv: 3, vcfKey: 0, envA: 0, envD: 5.4, envS: 0, envR: 3, range: 1, vcaMode: 0 }, note: 36 },
      { id: 's_lead', t: 'Лид с вибрато', why: 'Пила и квадрат, мягкое вибрато от LFO на MOD. Рычаг, толкнутый назад, добавляет глубину.', set: { sqLvl: 6, sawLvl: 6, subLvl: 2, vcfFreq: 5.5, vcfRes: 3, vcfEnv: 3, vcfKey: 8, vcoMod: 1.4, lfoRate: 5.5, lfoWave: 0, envA: 0.3, envD: 3.5, envS: 7, envR: 1.5, range: 1, portaMode: 0, porta: 1.5 }, note: 60 },
      { id: 's_pwm', t: 'Плывущий PWM', why: 'Квадрат, ширину импульса качает LFO (PWM MODE: LFO). Тембр «дышит» без хоруса.', set: { sqLvl: 9, sawLvl: 0, subLvl: 3, subWave: 0, pw: 5, pwMode: 0, lfoRate: 3, lfoWave: 0, vcfFreq: 5, vcfRes: 1, vcfEnv: 2, envA: 0.4, envD: 4, envS: 7, envR: 2.2, range: 1, volume: 4.5 }, note: 52 },
      { id: 's_random', t: 'Случайные ноты (S&H)', why: 'LFO в режиме RANDOM, глубина MOD высокая: высота прыгает случайно в такт. Классический «роботный» узор.', set: { sqLvl: 8, sawLvl: 0, subLvl: 0, vcoMod: 4.2, lfoRate: 6.3, lfoWave: 2, vcfFreq: 5, vcfRes: 4, vcfEnv: 3, envA: 0, envD: 3, envS: 3, envR: 1.5, range: 1, gateMode: 2 }, note: 52 },
      { id: 's_hat', t: 'Шум-хэт', why: 'Только шум, фильтр открыт, огибающая очень короткая. Играй как тарелки и хэты.', set: { sqLvl: 0, sawLvl: 0, subLvl: 0, noise: 10, vcfFreq: 10, vcfRes: 1, vcfEnv: 0, vcfKey: 0, envA: 0, envD: 1.7, envS: 0, envR: 1.4, range: 2, vcaMode: 0, volume: 10 }, note: 60 },
      { id: 's_init', t: 'С нуля (один квадрат)', why: 'Чистая заготовка: один квадрат, фильтр открыт. Крути по одной ручке и слушай.', set: DEF.sh, note: 48 }
    ]
  };

  /* =================== загрузка движка =================== */
  const RigSyn = window.RigSyn = { SynCore, CTL, DEF, JUNO_PATCHES, RECIPES, fmt, bankNames, order: { juno: J.map(a => a[0]), sh: S.map(a => a[0]) } };
  RigSyn._mod = null;
  RigSyn.start = async function (ctx, dest, kind) {
    const src = 'const SynCore=' + SynCore.toString() + ';' +
      'class SP extends AudioWorkletProcessor{constructor(o){super();this.c=SynCore(sampleRate,o.processorOptions.kind);this.n=0;this.port.onmessage=e=>{const m=e.data,c=this.c;' +
      'if(m.t==="p")c.setParam(m.k,m.v);else if(m.t==="pp"){for(const k in m.p)c.setParam(k,m.p[k]);}else if(m.t==="on")c.on(m.m);else if(m.t==="off")c.off(m.m);' +
      'else if(m.t==="at")c.at(m.f,m.e,m.m);else if(m.t==="cq")c.clearQ();else if(m.t==="btn")c.btn(m.b,m.d);else if(m.t==="bend")c.bend(m.x,m.y);else if(m.t==="ped")c.setPedal(m.v);else if(m.t==="all")c.allOff();else if(m.t==="kt")c.setKt(m.v);}}' +
      'process(i,o){const ch=o[0];this.c.render(ch[0],ch[1]||ch[0],ch[0].length,currentFrame);this.n+=ch[0].length;if(this.n>=sampleRate/25){this.n=0;this.port.postMessage(Object.assign({},this.c.M,{sh:{seqMode:this.c.sh.seqMode,arp:this.c.sh.arp,hold:this.c.sh.hold,seqLen:this.c.sh.seq.length}}));}return true;}}' +
      'registerProcessor("rig-syn",SP);';
    const mkApi = (send, direct) => ({
      keys: true, kind,
      param(k, v) { send({ t: 'p', k, v }); }, params(p) { send({ t: 'pp', p }); },
      on(m) { send({ t: 'on', m }); }, off(m) { send({ t: 'off', m }); },
      btn(b, d) { send({ t: 'btn', b, d: d ? 1 : 0 }); }, bend(x, y) { send({ t: 'bend', x, y }); },
      pedal(v) { send({ t: 'ped', v: v ? 1 : 0 }); }, allOff() { send({ t: 'all' }); }, setKt(v) { send({ t: 'kt', v }); }
    });
    if (ctx.audioWorklet && typeof AudioWorkletNode !== 'undefined') {
      try {
        const url = URL.createObjectURL(new Blob([src], { type: 'application/javascript' }));
        if (RigSyn._mod !== ctx) { await ctx.audioWorklet.addModule(url); RigSyn._mod = ctx; }
        const node = new AudioWorkletNode(ctx, 'rig-syn', { numberOfInputs: 0, numberOfOutputs: 1, outputChannelCount: [2], processorOptions: { kind } });
        node.connect(dest);
        const send = m => node.port.postMessage(m), api = mkApi(send);
        api.mode = 'worklet'; api.meters = {};
        api.at = (time, e, m) => send({ t: 'at', f: Math.round(time * ctx.sampleRate), e, m });
        api.clear = () => send({ t: 'cq' });
        api.stop = () => { try { node.disconnect(); } catch (e) { } };
        node.port.onmessage = e => { api.meters = e.data; };
        return api;
      } catch (e) { /* упадём на ScriptProcessor */ }
    }
    const core = SynCore(ctx.sampleRate, kind), sp = ctx.createScriptProcessor(1024, 0, 2);
    sp.onaudioprocess = e => { core.render(e.outputBuffer.getChannelData(0), e.outputBuffer.getChannelData(1), 1024, Math.round(e.playbackTime * ctx.sampleRate)); };
    sp.connect(dest);
    const send = m => {
      if (m.t === 'p') core.setParam(m.k, m.v); else if (m.t === 'pp') { for (const k in m.p) core.setParam(k, m.p[k]); }
      else if (m.t === 'on') core.on(m.m); else if (m.t === 'off') core.off(m.m); else if (m.t === 'btn') core.btn(m.b, m.d);
      else if (m.t === 'bend') core.bend(m.x, m.y); else if (m.t === 'ped') core.setPedal(m.v); else if (m.t === 'all') core.allOff(); else if (m.t === 'kt') core.setKt(m.v);
    };
    const api = mkApi(send);
    api.mode = 'script'; Object.defineProperty(api, 'meters', { get() { return Object.assign({}, core.M, { sh: { seqMode: core.sh.seqMode, arp: core.sh.arp, hold: core.sh.hold, seqLen: core.sh.seq.length } }); } });
    api.at = (time, e, m) => core.at(Math.round(time * ctx.sampleRate), e, m); api.clear = () => core.clearQ();
    api.stop = () => { try { sp.disconnect(); } catch (e) { } };
    return api;
  };
})();
