/* Michel — звуковой движок: учебный синт в духе MS-20/K-2, драм-машина, паттерн-плеер, FX и реестр демо-звуков. */
(function () {
  'use strict';
  const A = window.A = {};
  let ctx = null, master = null, analyser = null, noiseBuf = null, pinkBuf = null, vol = 0.8;
  let demoBus = null, demoLoop = null, demoTimer = null;
  const mtof = m => 440 * Math.pow(2, (m - 69) / 12);
  A.mtof = mtof;
  const NOTE = { c: 0, d: 2, e: 4, f: 5, g: 7, a: 9, b: 11 };
  A.n2m = s => { const m = /^([a-gA-G])([#b]?)(-?\d)$/.exec(s); if (!m) return null; return 12 * (+m[3] + 1) + NOTE[m[1].toLowerCase()] + (m[2] === '#' ? 1 : m[2] === 'b' ? -1 : 0); };
  const NAMES = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
  A.mname = m => NAMES[m % 12] + (Math.floor(m / 12) - 1);

  /* ---------- сатурация: кривые ---------- */
  const cc = {};
  A.curve = function (kind, amt) {
    amt = Math.max(0, Math.min(1, amt)); const key = kind + ':' + Math.round(amt * 20);
    if (cc[key]) return cc[key];
    const N = 2048, c = new Float32Array(N), k = 1 + amt * 24;
    for (let i = 0; i < N; i++) {
      const x = i / (N - 1) * 2 - 1; let y;
      switch (kind) {
        case 'hard': y = Math.max(-1, Math.min(1, x * k)); break;
        case 'fold': y = Math.sin(x * (1 + amt * 5) * Math.PI / 2); break;
        case 'crush': { const lv = Math.pow(2, Math.max(2, 9 - amt * 7)); y = Math.round(x * lv) / lv; break; }
        case 'tube': { const b = 0.25, t = v => Math.tanh(k * 0.5 * v); y = (t(x + b) - t(b)) / (t(0.75) - t(b) + 1e-6) * 0.9; break; }
        default: y = Math.tanh(k * x) / Math.tanh(k);
      }
      c[i] = y;
    }
    return (cc[key] = c);
  };

  function makeNoise() { const n = ctx.sampleRate * 2, b = ctx.createBuffer(1, n, ctx.sampleRate), d = b.getChannelData(0); for (let i = 0; i < n; i++) d[i] = Math.random() * 2 - 1; return b; }
  function makePink() {
    const n = ctx.sampleRate * 3, b = ctx.createBuffer(1, n, ctx.sampleRate), d = b.getChannelData(0);
    let b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0;
    for (let i = 0; i < n; i++) {
      const w = Math.random() * 2 - 1;
      b0 = 0.99886 * b0 + w * 0.0555179; b1 = 0.99332 * b1 + w * 0.0750759; b2 = 0.969 * b2 + w * 0.153852;
      b3 = 0.8665 * b3 + w * 0.3104856; b4 = 0.55 * b4 + w * 0.5329522; b5 = -0.7616 * b5 - w * 0.016898;
      d[i] = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362) * 0.11; b6 = w * 0.115926;
    }
    return b;
  }
  const pw = {};
  function pulseWave(d) {
    d = Math.round(d * 100) / 100; if (pw[d]) return pw[d];
    const n = 64, re = new Float32Array(n), im = new Float32Array(n);
    for (let k = 1; k < n; k++) { re[k] = 2 / (k * Math.PI) * Math.sin(k * Math.PI * d); im[k] = 2 / (k * Math.PI) * (1 - Math.cos(k * Math.PI * d)); }
    return (pw[d] = ctx.createPeriodicWave(re, im));
  }

  A.init = function () {
    if (!ctx) {
      const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return null;
      ctx = new AC();
      master = ctx.createGain(); master.gain.value = vol;
      const lim = ctx.createDynamicsCompressor();
      lim.threshold.value = -2; lim.knee.value = 0; lim.ratio.value = 20; lim.attack.value = 0.002; lim.release.value = 0.1;
      analyser = ctx.createAnalyser(); analyser.fftSize = 2048; analyser.smoothingTimeConstant = 0.78;
      master.connect(lim); lim.connect(analyser); analyser.connect(ctx.destination);
      noiseBuf = makeNoise(); pinkBuf = makePink();
    }
    if (ctx.state === 'suspended') ctx.resume();
    return ctx;
  };
  A.ctx = () => ctx; A.out = () => master; A.analyser = () => analyser;
  A.setVolume = v => { vol = v; if (master) master.gain.value = v; };
  A.now = () => ctx ? ctx.currentTime : 0;

  const noiseSrc = (t, dur, pink) => { const s = ctx.createBufferSource(); s.buffer = pink ? pinkBuf : noiseBuf; s.loop = true; s.start(t, Math.random() * 1.5); s.stop(t + dur); return s; };

  /* ---------- синт-голос: 2 VCO + саб + шум → HPF → VCF(+EG) → драйв → VCA(ADSR) ---------- */
  A.voice = function (o, t, out) {
    const c = ctx; t = t || c.currentTime; out = out || master;
    const dur = o.dur === undefined ? 0.4 : o.dur, f = mtof(o.midi), end = t + dur;
    const a = o.a === undefined ? 0.004 : o.a, d = o.d === undefined ? 0.15 : o.d, s = o.s === undefined ? 0.6 : o.s, r = o.r === undefined ? 0.1 : o.r;
    const v = o.vol === undefined ? 0.4 : o.vol, rel = end + r + 0.05;
    const mix = c.createGain(); const kill = [];
    const mk = (type, fr, w) => {
      if (type === 'noise') { const n = noiseSrc(t, rel - t); return n; }
      const x = c.createOscillator(); if (type === 'pulse') x.setPeriodicWave(pulseWave(w || o.pw || 0.5)); else x.type = type;
      if (o.from !== undefined) { x.frequency.setValueAtTime(mtof(o.from), t); x.frequency.exponentialRampToValueAtTime(fr, t + (o.glide || 0.06)); }
      else x.frequency.setValueAtTime(fr, t);
      x.start(t); x.stop(rel); kill.push(x); return x;
    };
    const wave = o.wave || 'sawtooth';
    const o1 = mk(wave, f); const g1 = c.createGain(); g1.gain.value = o.o1 === undefined ? 1 : o.o1; o1.connect(g1); g1.connect(mix);
    const oscs = wave === 'noise' ? [] : [o1];
    if (o.o2) { const o2 = mk(o.wave2 || wave, f * (o.ratio2 || 1)); o2.detune.value = o.det || 0; const g2 = c.createGain(); g2.gain.value = o.o2; o2.connect(g2); g2.connect(mix); oscs.push(o2); }
    if (o.sub) { const sb = mk(o.subWave || 'sine', f / 2); const gs = c.createGain(); gs.gain.value = o.sub; sb.connect(gs); gs.connect(mix); }
    if (o.noise) { const n = noiseSrc(t, rel - t); const gn = c.createGain(); gn.gain.value = o.noise; n.connect(gn); gn.connect(mix); }
    if (o.fm) { const m = c.createOscillator(); m.frequency.setValueAtTime(f * (o.fmRatio || 2), t); const mg = c.createGain(); mg.gain.value = f * o.fm; m.connect(mg); oscs.forEach(x => mg.connect(x.frequency)); m.start(t); m.stop(rel); }
    let node = mix;
    if (o.hp) { const h = c.createBiquadFilter(); h.type = 'highpass'; h.frequency.value = o.hp; h.Q.value = o.hpRes || 0.7; node.connect(h); node = h; }
    const lp = c.createBiquadFilter(); lp.type = o.ftype || 'lowpass'; lp.Q.value = o.res === undefined ? 1 : o.res;
    const base = Math.max(30, o.cut || 2500);
    if (o.sweep) { lp.frequency.setValueAtTime(o.sweep[0], t); lp.frequency.exponentialRampToValueAtTime(o.sweep[1], t + (o.sweepT || dur)); }
    else if (o.fenv) {
      const peak = Math.min(18000, base * Math.pow(2, o.fenv)), fd = o.fd || 0.2;
      lp.frequency.setValueAtTime(base, t); lp.frequency.linearRampToValueAtTime(peak, t + (o.fa || 0.003));
      lp.frequency.exponentialRampToValueAtTime(base, t + (o.fa || 0.003) + fd);
    } else lp.frequency.setValueAtTime(base, t);
    node.connect(lp); node = lp;
    if (o.drive) { const w = c.createWaveShaper(); w.curve = A.curve(o.driveKind || 'soft', o.drive); w.oversample = '4x'; node.connect(w); node = w; const cmp = c.createGain(); cmp.gain.value = 0.7; w.connect(cmp); node = cmp; }
    const amp = c.createGain(), g = amp.gain, sl = Math.max(0.0001, v * s);
    g.setValueAtTime(0.0001, t); g.linearRampToValueAtTime(v, t + a);
    if (end > t + a + d) { g.linearRampToValueAtTime(sl, t + a + d); g.setValueAtTime(sl, end); }
    else if (end > t + a) { g.linearRampToValueAtTime(Math.max(0.0001, v + (sl - v) * ((end - t - a) / d)), end); }
    g.exponentialRampToValueAtTime(0.0001, end + r);
    node.connect(amp); node = amp;
    if (o.lfo) {
      const L = o.lfo, lf = c.createOscillator(); lf.type = L.shape || 'sine'; lf.frequency.value = L.rate || 5;
      const lg = c.createGain(); lf.connect(lg); lf.start(t); lf.stop(rel);
      if (L.to === 'pitch') { lg.gain.value = L.depth || 50; oscs.forEach(x => lg.connect(x.detune)); }
      else if (L.to === 'cut') { lg.gain.value = L.depth || 1200; lg.connect(lp.detune); }
      else { const tg = c.createGain(); tg.gain.value = 1 - (L.depth || 0.6) / 2; lg.gain.value = (L.depth || 0.6) / 2; lg.connect(tg.gain); node.connect(tg); node = tg; }
    }
    node.connect(out);
    return { end: rel };
  };

  /* ---------- ударные ---------- */
  A.kick = function (t, out, kind, vel) {
    const c = ctx; vel = vel === undefined ? 1 : vel; out = out || master; kind = kind || 'tight';
    const P = { tight: [170, 48, 0.07, 0.26], long: [140, 42, 0.12, 0.6], dist: [190, 50, 0.06, 0.34], '808': [120, 38, 0.18, 0.9], punch: [230, 52, 0.04, 0.22] }[kind] || [170, 48, 0.07, 0.26];
    const o = c.createOscillator(), g = c.createGain(); o.type = 'sine';
    o.frequency.setValueAtTime(P[0], t); o.frequency.exponentialRampToValueAtTime(P[1], t + P[2]);
    g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(0.95 * vel, t + 0.002); g.gain.exponentialRampToValueAtTime(0.0001, t + P[3]);
    let n = g;
    if (kind === 'dist') { const w = c.createWaveShaper(); w.curve = A.curve('hard', 0.55); w.oversample = '4x'; g.connect(w); n = w; const m = c.createGain(); m.gain.value = 0.6; w.connect(m); n = m; }
    o.connect(g); n.connect(out); o.start(t); o.stop(t + P[3] + 0.05);
    const cl = noiseSrc(t, 0.03), hp = c.createBiquadFilter(), cg = c.createGain(); hp.type = 'highpass'; hp.frequency.value = 2500;
    cg.gain.setValueAtTime(0.22 * vel, t); cg.gain.exponentialRampToValueAtTime(0.0001, t + 0.02); cl.connect(hp); hp.connect(cg); cg.connect(out);
  };
  A.snare = function (t, out, vel) {
    const c = ctx; vel = vel === undefined ? 1 : vel; out = out || master;
    const n = noiseSrc(t, 0.3), bp = c.createBiquadFilter(), g = c.createGain(); bp.type = 'bandpass'; bp.frequency.value = 2200; bp.Q.value = 0.7;
    g.gain.setValueAtTime(0.7 * vel, t); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.2); n.connect(bp); bp.connect(g); g.connect(out);
    const o = c.createOscillator(), og = c.createGain(); o.type = 'triangle'; o.frequency.setValueAtTime(220, t); o.frequency.exponentialRampToValueAtTime(150, t + 0.08);
    og.gain.setValueAtTime(0.45 * vel, t); og.gain.exponentialRampToValueAtTime(0.0001, t + 0.1); o.connect(og); og.connect(out); o.start(t); o.stop(t + 0.15);
  };
  A.clap = function (t, out, vel) {
    const c = ctx; vel = vel === undefined ? 1 : vel; out = out || master;
    [0, 0.011, 0.022].forEach((dt, i) => {
      const n = noiseSrc(t + dt, 0.25), bp = c.createBiquadFilter(), g = c.createGain(); bp.type = 'bandpass'; bp.frequency.value = 1300; bp.Q.value = 1.1;
      g.gain.setValueAtTime(0.0001, t + dt); g.gain.linearRampToValueAtTime(0.55 * vel, t + dt + 0.001);
      g.gain.exponentialRampToValueAtTime(0.0001, t + dt + (i === 2 ? 0.22 : 0.012)); n.connect(bp); bp.connect(g); g.connect(out);
    });
  };
  A.hat = function (t, out, open, vel) {
    const c = ctx; vel = vel === undefined ? 1 : vel; out = out || master;
    const n = noiseSrc(t, 0.4), hp = c.createBiquadFilter(), g = c.createGain(); hp.type = 'highpass'; hp.frequency.value = 7200;
    g.gain.setValueAtTime(0.3 * vel, t); g.gain.exponentialRampToValueAtTime(0.0001, t + (open ? 0.28 : 0.04)); n.connect(hp); hp.connect(g); g.connect(out);
  };
  A.tom = function (t, out, vel) {
    const c = ctx; vel = vel === undefined ? 1 : vel; out = out || master;
    const o = c.createOscillator(), g = c.createGain(); o.type = 'sine'; o.frequency.setValueAtTime(190, t); o.frequency.exponentialRampToValueAtTime(95, t + 0.2);
    g.gain.setValueAtTime(0.7 * vel, t); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.35); o.connect(g); g.connect(out); o.start(t); o.stop(t + 0.4);
  };

  /* ---------- FX-блоки ---------- */
  A.reverb = function (sec) {
    const c = ctx, n = Math.floor(c.sampleRate * sec), b = c.createBuffer(2, n, c.sampleRate);
    for (let ch = 0; ch < 2; ch++) { const d = b.getChannelData(ch); for (let i = 0; i < n; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / n, 2.6); }
    const cv = c.createConvolver(); cv.buffer = b; return cv;
  };
  A.shaper = function (kind, amt) { const w = ctx.createWaveShaper(); w.curve = A.curve(kind, amt); w.oversample = '4x'; return w; };
  A.compressor = function (th, ratio, att, rel, knee) {
    const k = ctx.createDynamicsCompressor(); k.threshold.value = th; k.ratio.value = ratio; k.attack.value = att; k.release.value = rel; k.knee.value = knee === undefined ? 4 : knee; return k;
  };

  /* Живая FX-шина для студии: драйв → компрессор → delay/reverb sends. set() меняет параметры на лету. */
  A.fxBus = function () {
    const c = ctx, input = c.createGain(), shp = A.shaper('soft', 0), pre = c.createGain(), post = c.createGain(), comp = A.compressor(-24, 6, 0.01, 0.12), cmpMake = c.createGain();
    const dry = c.createGain(), dly = c.createDelay(1.5), fb = c.createGain(), dlyG = c.createGain(), rev = A.reverb(2.4), revG = c.createGain(), sum = c.createGain();
    input.connect(pre); pre.connect(shp); shp.connect(post); post.connect(comp); comp.connect(cmpMake); cmpMake.connect(dry); dry.connect(sum);
    cmpMake.connect(dly); dly.connect(fb); fb.connect(dly); dly.connect(dlyG); dlyG.connect(sum); cmpMake.connect(rev); rev.connect(revG); revG.connect(sum); sum.connect(master);
    fb.gain.value = 0.38; dlyG.gain.value = 0; revG.gain.value = 0; comp.ratio.value = 1; cmpMake.gain.value = 1;
    const st = { drive: 0, kind: 'soft', comp: false, dly: 0, rev: 0, bpm: 128 };
    const api = {
      in: input, st,
      set(p) {
        Object.assign(st, p);
        shp.curve = A.curve(st.kind, st.drive); pre.gain.value = 1 + st.drive * 3; post.gain.value = st.drive > 0.01 ? 1 / (1 + st.drive * 1.6) : 1;
        comp.ratio.value = st.comp ? 8 : 1; comp.threshold.value = st.comp ? -26 : 0; cmpMake.gain.value = st.comp ? 2 : 1;
        dly.delayTime.value = 60 / st.bpm * 0.75; dlyG.gain.value = st.dly * 0.7; revG.gain.value = st.rev * 0.9;
      },
      stop() { try { sum.disconnect(); input.disconnect(); } catch (e) { } }
    };
    api.set({}); return api;
  };

  /* ---------- паттерн-плеер ---------- */
  /* pat: {len:16, kick:[..], clap:[..], hat:[..], ohat:[..], tom:[..], snare:[..], bass:[midi|0], stab:[[midi,...]|0]} значения 0..1 (громкость) */
  A.loop = function (pat, o) {
    A.init(); o = o || {};
    const c = ctx, bus = c.createGain(), drums = c.createGain(), music = c.createGain(), duck = c.createGain();
    bus.connect(master);
    let dIn = drums, last = drums;
    if (o.sat) { const sh = A.shaper(o.sat.kind || 'soft', o.sat.amt), pr = c.createGain(), po = c.createGain(); pr.gain.value = 1 + o.sat.amt * 3; po.gain.value = 1 / (1 + o.sat.amt * 1.8); last.connect(pr); pr.connect(sh); sh.connect(po); last = po; }
    if (o.comp) { const k = A.compressor(-30, 10, 0.004, 0.1, 2), mk = c.createGain(); mk.gain.value = 2.4; last.connect(k); k.connect(mk); last = mk; }
    last.connect(bus);
    music.connect(duck); let mOut = duck;
    if (o.dly || o.rev) {
      if (o.dly) { const d = c.createDelay(1), fb = c.createGain(), g = c.createGain(); d.delayTime.value = 60 / (o.bpm || 128) * 0.75; fb.gain.value = 0.4; g.gain.value = o.dly; mOut.connect(d); d.connect(fb); fb.connect(d); d.connect(g); g.connect(bus); }
      if (o.rev) { const rv = A.reverb(o.revT || 2.6), g = c.createGain(); g.gain.value = o.rev; mOut.connect(rv); rv.connect(g); g.connect(bus); }
    }
    mOut.connect(bus);
    const bpm = o.bpm || 128, spb = 60 / bpm / 4, len = pat.len || 16, sw = o.swing || 0;
    let step = 0, next = c.currentTime + 0.06, stopped = false, count = 0;
    const maxSteps = o.steps || Infinity;
    function sched(i, t) {
      const tt = t + ((i % 2) ? sw * spb : 0), v = k => (pat[k] && pat[k][i]) || 0, kv = v('kick');
      if (kv) { A.kick(tt, drums, o.kickKind || 'tight', kv === true ? 1 : kv); if (o.duck) { const g = duck.gain; g.cancelScheduledValues(tt); g.setValueAtTime(0.18, tt); g.linearRampToValueAtTime(1, tt + (o.duckT || 0.22)); } }
      if (v('clap')) A.clap(tt, drums, v('clap')); if (v('snare')) A.snare(tt, drums, v('snare'));
      if (v('hat')) A.hat(tt, drums, false, v('hat')); if (v('ohat')) A.hat(tt, drums, true, v('ohat')); if (v('tom')) A.tom(tt, drums, v('tom'));
      const bm = pat.bass && pat.bass[i];
      if (bm) A.voice(Object.assign({ midi: bm, dur: spb * 0.9, wave: 'sawtooth', o2: 0.7, det: 9, sub: 0.6, cut: 380, res: 5, fenv: 2.2, fd: 0.16, a: 0.003, d: 0.12, s: 0.7, r: 0.05, vol: 0.5, drive: 0.25 }, o.bass || {}), tt, music);
      const st = pat.stab && pat.stab[i];
      if (st) st.forEach(m => A.voice(Object.assign({ midi: m, dur: spb * 1.7, wave: 'sawtooth', o2: 0.8, det: 14, cut: 1800, res: 3, fenv: 1.2, fd: 0.25, a: 0.004, d: 0.2, s: 0.35, r: 0.18, vol: 0.14 }, o.stab || {}), tt, music));
      if (o.onStep) setTimeout(() => !stopped && o.onStep(i), Math.max(0, (tt - c.currentTime) * 1000));
    }
    const timer = setInterval(() => {
      if (stopped) return;
      while (next < c.currentTime + 0.14) {
        sched(step % len, next); step++; next += spb;
        if (step >= maxSteps) { clearInterval(timer); setTimeout(() => { if (o.onEnd) o.onEnd(); }, Math.max(0, (next - c.currentTime) * 1000 + 250)); break; }
      }
    }, 25);
    return { bus, stop() { stopped = true; clearInterval(timer); try { bus.gain.setTargetAtTime(0.0001, c.currentTime, 0.04); setTimeout(() => { try { bus.disconnect(); } catch (e) { } }, 300); } catch (e) { } } };
  };

  /* ---------- демо-звуки для карточек и игр ---------- */
  const stopDemo = A.stop = function () {
    if (demoLoop) { demoLoop.stop(); demoLoop = null; }
    clearTimeout(demoTimer);
    if (demoBus) { const b = demoBus; demoBus = null; try { b.gain.setTargetAtTime(0.0001, ctx.currentTime, 0.03); setTimeout(() => { try { b.disconnect(); } catch (e) { } }, 250); } catch (e) { } }
  };
  const freshBus = () => { stopDemo(); demoBus = ctx.createGain(); demoBus.connect(master); return demoBus; };

  const SCALES = { major: [0, 2, 4, 5, 7, 9, 11, 12], minor: [0, 2, 3, 5, 7, 8, 10, 12], phryg: [0, 1, 3, 5, 7, 8, 10, 12], harm: [0, 2, 3, 5, 7, 8, 11, 12], chrom: [0, 1, 2, 3, 4, 5, 6, 7], dorian: [0, 2, 3, 5, 7, 9, 10, 12] };
  const CHORDS = { maj: [0, 4, 7], min: [0, 3, 7], dim: [0, 3, 6], min7: [0, 3, 7, 10], sus: [0, 5, 7] };
  const PAT = {
    dark: { len: 16, kick: [1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0], clap: [0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0], hat: [0, 0, 0.4, 0, 0, 0, 0.4, 0, 0, 0, 0.4, 0, 0, 0, 0.4, 0.3], ohat: [0, 0, 0.8, 0, 0, 0, 0.8, 0, 0, 0, 0.8, 0, 0, 0, 0.8, 0],
      bass: [33, 0, 33, 33, 0, 36, 0, 33, 33, 0, 33, 33, 0, 31, 0, 33], stab: [[57, 60, 64], 0, 0, 0, 0, 0, 0, 0, [56, 60, 64], 0, 0, 0, 0, 0, 0, 0] },
    drums: { len: 16, kick: [1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0], snare: [0, 0, 0, 0, 0.9, 0, 0, 0.35, 0, 0.3, 0, 0, 0.9, 0, 0, 0.3], hat: [0.8, 0.25, 0.5, 0.25, 0.8, 0.25, 0.5, 0.25, 0.8, 0.25, 0.5, 0.25, 0.8, 0.25, 0.5, 0.25] },
    sc: { len: 16, kick: [1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0], hat: [0, 0, 0.5, 0, 0, 0, 0.5, 0, 0, 0, 0.5, 0, 0, 0, 0.5, 0], bass: [33, 33, 33, 33, 33, 33, 33, 33, 33, 33, 33, 33, 33, 33, 33, 33], stab: [[57, 60, 64], 0, 0, 0, 0, 0, 0, 0, [57, 60, 64], 0, 0, 0, 0, 0, 0, 0] }
  };
  A.PAT = PAT;
  const R = (a) => a[Math.floor(Math.random() * a.length)];

  A.demo = function (id) {
    if (!id) return; A.init(); const c = ctx, t = c.currentTime + 0.05, [k, arg] = id.split(':'); const bus = freshBus();
    const V = (o, tt) => A.voice(o, tt === undefined ? t : tt, bus);
    switch (k) {
      case 'tone': V({ midi: 69 + 12 * Math.log2((+arg || 440) / 440), wave: 'sine', cut: 18000, res: 0, dur: 1.2, vol: 0.5, a: 0.01, s: 1, d: 0.1, r: 0.2 }); break;
      case 'wave': {
        const m = { sine: 'sine', tri: 'triangle', saw: 'sawtooth', square: 'square', pulse: 'pulse', noise: 'noise' }[arg] || 'sawtooth';
        V({ midi: 45, wave: m, pw: 0.15, cut: 9000, res: 0, dur: 1.4, vol: 0.4, a: 0.01, s: 1, d: 0.1, r: 0.2 }); break;
      }
      case 'det': V({ midi: 45, wave: 'sawtooth', o2: arg === '0' ? 0 : 1, det: +arg || 0, cut: 5000, res: 0, dur: 2, vol: 0.3, a: 0.01, s: 1, r: 0.3 }); if (arg !== '0') V({ midi: 45, wave: 'sawtooth', o2: 1, det: -(+arg), cut: 5000, res: 0, dur: 2, vol: 0.2, a: 0.01, s: 1, r: 0.3 }); break;
      case 'fm': V({ midi: 48, wave: 'sine', fm: arg === 'high' ? 6 : 1.2, fmRatio: 1.41, cut: 12000, res: 0, dur: 1.6, vol: 0.4, a: 0.01, s: 1, r: 0.3 }); break;
      case 'scale': { const sc = SCALES[arg] || SCALES.minor; sc.forEach((s, i) => V({ midi: 57 + s, wave: 'sawtooth', cut: 2400, res: 2, dur: 0.2, vol: 0.28, fenv: 1, fd: 0.1, s: 0.3, d: 0.1, r: 0.08 }, t + i * 0.26)); break; }
      case 'chord': { const ch = CHORDS[arg] || CHORDS.min; ch.forEach(s => V({ midi: 57 + s, wave: 'sawtooth', o2: 0.7, det: 8, cut: 1800, res: 1, dur: 1.8, vol: 0.2, a: 0.04, s: 0.8, r: 0.4 })); break; }
      case 'lpf': case 'hpf': case 'bpf': {
        const ty = { lpf: 'lowpass', hpf: 'highpass', bpf: 'bandpass' }[k];
        V({ midi: 45, wave: 'sawtooth', o2: 0.6, det: 7, sub: 0.2, ftype: ty, sweep: k === 'lpf' ? [180, 6000] : k === 'hpf' ? [60, 2500] : [200, 3200], sweepT: 2.2, res: arg === 'res' ? 16 : 5, dur: 2.4, vol: 0.4, a: 0.02, s: 1, r: 0.3 }); break;
      }
      case 'res': V({ midi: 45, wave: 'sawtooth', ftype: 'lowpass', sweep: [200, 4000], sweepT: 2, res: arg === 'high' ? 20 : 0, dur: 2.2, vol: 0.4, a: 0.02, s: 1, r: 0.3 }); break;
      case 'adsr': {
        const P = { pluck: { a: 0.002, d: 0.18, s: 0, r: 0.1, dur: 0.5 }, pad: { a: 0.7, d: 0.4, s: 0.8, r: 0.9, dur: 1.8 }, gate: { a: 0.002, d: 0.05, s: 1, r: 0.02, dur: 0.35 }, swell: { a: 1.2, d: 0.1, s: 1, r: 0.1, dur: 1.4 } }[arg] || {};
        [57, 64].forEach(m => V(Object.assign({ midi: m, wave: 'sawtooth', o2: 0.6, det: 8, cut: 2200, res: 2, vol: 0.3 }, P))); break;
      }
      case 'lfo': {
        const L = { vib: { to: 'pitch', rate: 5.5, depth: 55 }, trem: { to: 'amp', rate: 6, depth: 0.9, shape: 'sine' }, wah: { to: 'cut', rate: 1.6, depth: 2600 } }[arg];
        V({ midi: 52, wave: 'sawtooth', cut: arg === 'wah' ? 700 : 3500, res: arg === 'wah' ? 9 : 1, lfo: L, dur: 2.4, vol: 0.4, a: 0.02, s: 1, r: 0.2 }); break;
      }
      case 'bass': {
        const P = {
          sub: { midi: 33, wave: 'sine', sub: 0, cut: 600, res: 0, dur: 1.1, vol: 0.7, a: 0.01, s: 1, r: 0.15 },
          acid: { midi: 33, wave: 'sawtooth', cut: 300, res: 15, fenv: 3, fd: 0.2, dur: 0.18, vol: 0.45, s: 0.4, d: 0.12, r: 0.03, drive: 0.3 },
          reese: { midi: 33, wave: 'sawtooth', o2: 1, det: 22, cut: 700, res: 2, dur: 1.5, vol: 0.4, a: 0.02, s: 1, r: 0.2, lfo: { to: 'cut', rate: 0.6, depth: 900 } },
          pluck: { midi: 36, wave: 'square', o2: 0.4, det: 4, sub: 0.5, cut: 250, res: 6, fenv: 3.2, fd: 0.1, dur: 0.25, vol: 0.5, s: 0, d: 0.14, r: 0.05 },
          growl: { midi: 36, wave: 'sawtooth', o2: 0.8, wave2: 'square', det: 5, cut: 500, res: 12, drive: 0.8, driveKind: 'fold', dur: 1.4, vol: 0.4, a: 0.01, s: 1, r: 0.2, lfo: { to: 'cut', rate: 4, depth: 1600 } }
        }[arg];
        if (arg === 'acid') [33, 33, 45, 33, 36, 33, 31, 33].forEach((m, i) => V(Object.assign({}, P, { midi: m, from: i % 3 === 2 ? 33 : undefined }), t + i * 0.2)); else if (arg === 'pluck') [0, 0, 7, 0, 3].forEach((s, i) => V(Object.assign({}, P, { midi: 36 + s }), t + i * 0.28)); else V(P); break;
      }
      case 'kick': { const kk = { tight: 'tight', long: 'long', dist: 'dist', '808': '808', punch: 'punch' }[arg] || 'tight'; for (let i = 0; i < 3; i++) A.kick(t + i * 0.8, bus, kk); break; }
      case 'drum': {
        const f = { kick: () => A.kick(t, bus), snare: () => A.snare(t, bus), clap: () => A.clap(t, bus), hat: () => A.hat(t, bus, false), ohat: () => A.hat(t, bus, true), tom: () => A.tom(t, bus) }[arg] || (() => A.kick(t, bus));
        f(); setTimeout(() => { if (demoBus === bus) f2(); }, 650); const f2 = () => { const tt = c.currentTime + 0.02; ({ kick: () => A.kick(tt, bus), snare: () => A.snare(tt, bus), clap: () => A.clap(tt, bus), hat: () => A.hat(tt, bus, false), ohat: () => A.hat(tt, bus, true), tom: () => A.tom(tt, bus) }[arg] || (() => { }))(); }; break;
      }
      case 'sat': {
        const amt = { clean: 0, soft: 0.45, hard: 0.7, fold: 0.7, crush: 0.8 }[arg] || 0, kind = { fold: 'fold', crush: 'crush', hard: 'hard' }[arg] || 'soft';
        const w = A.shaper(kind, Math.max(0.01, amt)), pr = c.createGain(), po = c.createGain(); pr.gain.value = 1 + amt * 3.5; po.gain.value = 1 / (1 + amt * 2); bus.disconnect(); bus.connect(pr); pr.connect(w); w.connect(po); po.connect(master); demoBus = bus;
        [45, 45, 57, 45].forEach((m, i) => A.voice({ midi: m, wave: 'sawtooth', cut: 1500, res: 3, dur: 0.3, vol: 0.25, fenv: 1.5, s: 0.5, d: 0.2 }, t + i * 0.4, bus)); A.kick(t, bus); A.kick(t + 0.8, bus); A.snare(t + 0.4, bus); A.snare(t + 1.2, bus); break;
      }
      case 'comp': case 'sc': case 'groove': {
        const lp = A.loop(k === 'comp' ? PAT.drums : k === 'sc' ? PAT.sc : PAT.dark, k === 'comp' ? { bpm: 124, comp: arg === 'on' } : k === 'sc' ? { bpm: 126, duck: arg === 'on', duckT: 0.24, bass: { cut: 500, fenv: 0.5, vol: 0.55 } } : { bpm: 126, dly: 0.2, rev: 0.12, duck: false });
        demoLoop = lp; break;
      }
      case 'dly': {
        const dry = arg === 'dry';
        const o = { midi: 57, wave: 'sawtooth', cut: 2500, res: 3, dur: 0.25, vol: 0.35, fenv: 1.5, s: 0.3 };
        const sendD = arg === 'dly' ? (() => { const d = c.createDelay(1), fb = c.createGain(), g = c.createGain(); d.delayTime.value = 0.3; fb.gain.value = 0.45; g.gain.value = 0.7; bus.connect(d); d.connect(fb); fb.connect(d); d.connect(g); g.connect(master); })() : arg === 'rev' ? (() => { const rv = A.reverb(3), g = c.createGain(); g.gain.value = 0.9; bus.connect(rv); rv.connect(g); g.connect(master); })() : null;
        void sendD; void dry;
        V(o); V(Object.assign({}, o, { midi: 60 }), t + 1.6); break;
      }
      case 'eq': {
        const f = +arg || 1000, n = noiseSrc(t, 2.4, true), pk = c.createBiquadFilter(), g = c.createGain(); pk.type = 'peaking'; pk.frequency.value = f; pk.Q.value = 1.1; pk.gain.setValueAtTime(14, t);
        g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(0.5, t + 0.05); g.gain.setValueAtTime(0.5, t + 2.2); g.gain.linearRampToValueAtTime(0.0001, t + 2.4); n.connect(pk); pk.connect(g); g.connect(bus); break;
      }
      case 'pulse': V({ midi: 45, wave: 'pulse', pw: +arg || 0.5, cut: 9000, res: 0, dur: 1.4, vol: 0.4, a: 0.01, s: 1 }); break;
      default: V({ midi: 57, wave: 'sawtooth', dur: 0.5 });
    }
    demoTimer = setTimeout(() => { if (demoBus === bus) stopDemo(); }, 9000);
  };
  A.PATTERNS = PAT; A.SCALES = SCALES; A.CHORDS = CHORDS;
})();
