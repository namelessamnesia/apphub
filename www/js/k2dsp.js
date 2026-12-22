/* Michel — движок K-2 MkII: один монофонический «модульный» голос.
   K2Core — самодостаточная функция (без внешних переменных): её исходник уходит в AudioWorklet,
   а при отсутствии worklet тот же код крутится в ScriptProcessor.
   Напряжения: управляющие сигналы в вольтах (1 В/окт), звук внутри миксера ±1, на гнёздах ±5 В. */
(function () {
  'use strict';

  function K2Core(sr) {
    const P = {
      vco1wave: 1.2, pw: 0, vco1scale: 1, sync: 0, vco2wave: 0, vco2pitch: 0, vco2scale: 1, fm: 0, porta: 0, tune: 0,
      mix1: 7, mix2: 0, hpc: 0, hpp: 0, lpc: 8, lpp: 2, ftype: 0, fmMG: 0, fmEG1: 0, hpMG: 0, hpEG2: 0, lpMG: 0, lpEG2: 0,
      mgWave: 5, mgFreq: 4, eg1d: 0, eg1a: 2, eg1r: 3, eg2h: 0, eg2a: 0, eg2d: 3, eg2s: 8, eg2r: 2, vol: 6,
      sigLevel: 5, lowCut: 0, highCut: 10, cvAdj: 5, thresh: 5
    };
    let R = {};                 // маршруты: вход -> источник
    const O = { mg_a: 0, mg_p: 0, eg1: 0, eg1r: 0, eg2: 0, eg2r: 0, kbd: 1, trig: 0, sh: 0, vcaOut: 0, pink: 0, white: 0, trigsw: 0, espPre: 0, espPost: 0, espFV: 0, espEnv: 0, espTrig: 0, sigout: 0, phones: 0 };
    const M = { mg: 0, eg1: 0, eg2: 0, trig: 0, peak: 0, out: 0, clip: 0, esp: 0 };
    const tanh = x => { if (x > 3) return 1; if (x < -3) return -1; const x2 = x * x; return x * (27 + x2) / (27 + 9 * x2); };
    const PI = Math.PI;
    let midi = 48, gate = 0, trigsw = 0, pitchSm = 0, pitchInit = false;
    let ph1 = 0, ph2 = 0, mgph = 0, o1 = 0, o2 = 0;
    // фильтры: s1,s2 для HP и LP
    let gH = 0.01, gL = 0.5, tick = 0;
    // EG
    let e1s = 0, e1v = 0, e1t = 0, e1g = 0;                // 0 idle,1 delay,2 attack,3 sustain,4 release
    let e2s = 0, e2v = 0, e2g = 0, holdT = 0;               // 0 idle,2 attack,3 decay,4 sustain,5 release
    let shV = 0, clkPrev = 0, wPink = [0, 0, 0, 0, 0, 0, 0];
    // ESP
    let espLp1 = 0, espHp1 = 0, espEnv = 0, espZ = 0, espPrev = 0, espFreq = 0, espSince = 0, espTrig = 0, espLpB = 0, espHpB = 0;
    let vcaOutPrev = 0, mainPrev = 0;

    const tm = (k, a, b) => a * Math.pow(b / a, k / 10);
    const co = t => 1 - Math.exp(-1 / (Math.max(0.0005, t) / 3 * sr));        // t = время до ≈95 %
    const val = id => { const s = R[id]; if (!s) return null; const v = O[s]; return v === undefined ? 0 : v; };

    function polyblep(t, dt) {
      if (t < dt) { t /= dt; return t + t - t * t - 1; }
      if (t > 1 - dt) { t = (t - 1) / dt; return t * t + t + t + 1; }
      return 0;
    }
    function oscWave(kind, ph, dt, w) {                   // kind: 0 tri, 1 revsaw, 2 pulse
      if (kind === 0) return 4 * Math.abs(ph - 0.5) - 1;
      if (kind === 1) { let y = 1 - 2 * ph; y += polyblep(ph, dt); return y; }
      let y = ph < w ? 1 : -1;
      y += polyblep(ph, dt); let p2 = ph - w; if (p2 < 0) p2 += 1; y -= polyblep(p2, dt);
      return y;
    }
    const clamp = (x, a, b) => x < a ? a : x > b ? b : x;

    const stH = [0, 0], stL = [0, 0];
    function filt(x, g, R2, st, sat, wantHP) {
      const hp = (x - (R2 + g) * st[0] - st[1]) / (1 + R2 * g + g * g);
      const v1 = g * hp; let bp = v1 + st[0]; bp = sat(bp); st[0] = bp + v1;
      const v2 = g * bp; const lp = v2 + st[1]; st[1] = lp + v2;
      return wantHP ? hp : lp;
    }

    function process(out, n) {
      const fType = P.ftype ? 1 : 0;
      const satK = fType ? 1.0 : 1.7;
      const sat = x => tanh(x * satK) / satK;
      const kpR = fType ? -0.02 : -0.04;
      const sc1 = [-2, -1, 0, 1][P.vco1scale | 0], sc2 = [-1, 0, 1, 2][P.vco2scale | 0];
      const w2i = P.vco2wave | 0;
      const vol = Math.pow(P.vol / 10, 2) * 2.0;
      const eg1A = co(tm(P.eg1a, 0.002, 3)), eg1R = co(tm(P.eg1r, 0.005, 4)), eg1D = Math.pow(P.eg1d / 10, 2) * 2 * sr;
      const eg2A = co(tm(P.eg2a, 0.001, 3)), eg2D = co(tm(P.eg2d, 0.005, 4)), eg2R = co(tm(P.eg2r, 0.005, 4)), hold = Math.pow(P.eg2h / 10, 2) * 2 * sr;
      const sus = P.eg2s / 10;
      const portaK = P.porta < 0.1 ? 1 : 1 - Math.exp(-1 / (Math.pow(P.porta / 10, 2) * 1.2 * sr / 3));
      const mgF = 0.1 * Math.pow(220, P.mgFreq / 10), mgW = P.mgWave / 10;
      const espG = Math.pow(P.sigLevel / 10, 1.5) * 4;
      const espHpK = 1 - Math.exp(-2 * PI * (20 * Math.pow(2, P.lowCut * 0.9)) / sr);
      const espLpK = 1 - Math.exp(-2 * PI * (200 * Math.pow(2, (P.highCut) * 0.58)) / sr);
      const thr = P.thresh / 10 * 3.5;
      const rTotal = R.total, rFreq = R.freq, rExt = R.ext, rHP = R.cutHP, rLP = R.cutLP, rIG = R.igain, rPWM = R.pwm, rE1T = R.eg1trig, rST = R.strig, rVT = R.vtrig, rHZ = R.hzv, rVO = R.voct, rSI = R.shIn, rSC = R.shClk, rVI = R.vcaIn, rVC = R.vcaCtl, rEI = R.espIn;
      for (let i = 0; i < n; i++) {
        /* --- клавиатура / питч --- */
        O.kbd = Math.pow(2, (midi - 36) / 12);
        let pitchOct = (midi - 60) / 12;
        if (rVO) pitchOct = clamp(O[rVO] || 0, -4, 4);
        else if (rHZ) pitchOct = Math.log2(Math.max(0.05, O[rHZ] || 0.05));
        if (!pitchInit) { pitchSm = pitchOct; pitchInit = true; }
        pitchSm += (pitchOct - pitchSm) * portaK;

        /* --- MG --- */
        mgph += mgF / sr; if (mgph >= 1) mgph -= 1;
        const rs = 1 - 2 * mgph, sw = 2 * mgph - 1;
        const triW = 4 * Math.abs(mgph - 0.5) - 1;
        let mgv;
        if (mgW < 0.5) { const k = mgW * 2; mgv = rs * (1 - k) + triW * k; } else { const k = (mgW - 0.5) * 2; mgv = triW * (1 - k) + sw * k; }
        O.mg_a = mgv * 2.5;
        O.mg_p = mgph < (0.8 - 0.6 * mgW) ? 5 : 0;

        /* --- гейты и огибающие --- */
        const gKey = gate || trigsw ? 1 : 0;
        O.trig = gate ? 5 : 0; O.trigsw = trigsw ? 5 : 0;
        let g1 = gKey; if (rE1T) g1 = (O[rE1T] || 0) > 1.5 ? 1 : 0;
        let g2 = gKey; if (rST || rVT) { g2 = ((rST && (O[rST] || 0) > 1.5) || (rVT && (O[rVT] || 0) > 1.5)) ? 1 : 0; }
        // EG1: delay-attack-release
        if (g1 && !e1g) { e1s = eg1D > 1 ? 1 : 2; e1t = 0; }
        if (!g1 && e1g) e1s = 4;
        e1g = g1;
        if (e1s === 1) { e1t++; if (e1t >= eg1D) e1s = 2; }
        else if (e1s === 2) { e1v += (1.25 - e1v) * eg1A; if (e1v >= 1) { e1v = 1; e1s = 3; } }
        else if (e1s === 4) { e1v -= e1v * eg1R; if (e1v < 0.0005) { e1v = 0; e1s = 0; } }
        // EG2: HADSR (hold продлевает гейт)
        if (g2) holdT = hold;
        else if (holdT > 0) holdT--;
        const gx = g2 || holdT > 0 ? 1 : 0;
        if (gx && !e2g) e2s = 2;
        if (!gx && e2g) e2s = 5;
        e2g = gx;
        if (e2s === 2) { e2v += (1.25 - e2v) * eg2A; if (e2v >= 1) { e2v = 1; e2s = 3; } }
        else if (e2s === 3) { e2v += (sus - e2v) * eg2D; if (Math.abs(e2v - sus) < 0.001) e2s = 4; }
        else if (e2s === 4) { e2v += (sus - e2v) * 0.01; }
        else if (e2s === 5) { e2v -= e2v * eg2R; if (e2v < 0.0005) { e2v = 0; e2s = 0; } }
        O.eg1 = e1v * 5; O.eg1r = -e1v * 5; O.eg2 = e2v * 5; O.eg2r = -e2v * 5;

        /* --- Sample & Hold --- */
        const clk = rSC ? ((O[rSC] || 0) > 1.5 ? 1 : 0) : 0;
        if (clk && !clkPrev) shV = rSI ? (O[rSI] || 0) : 0;
        clkPrev = clk; O.sh = shV;

        /* --- шумы --- */
        const wn = Math.random() * 2 - 1;
        wPink[0] = 0.99886 * wPink[0] + wn * 0.0555179; wPink[1] = 0.99332 * wPink[1] + wn * 0.0750759; wPink[2] = 0.969 * wPink[2] + wn * 0.153852;
        wPink[3] = 0.8665 * wPink[3] + wn * 0.3104856; wPink[4] = 0.55 * wPink[4] + wn * 0.5329522; wPink[5] = -0.7616 * wPink[5] - wn * 0.016898;
        const pk = (wPink[0] + wPink[1] + wPink[2] + wPink[3] + wPink[4] + wPink[5] + wPink[6] + wn * 0.5362) * 0.11; wPink[6] = wn * 0.115926;
        O.white = wn * 2.5; O.pink = pk * 2.5;

        /* --- источники модуляции (с учётом нормализации и патча) --- */
        const srcMG = rTotal ? (O[rTotal] || 0) : O.mg_a;
        const srcEG1 = rFreq ? (O[rFreq] || 0) : O.eg1;
        const srcEGH = rHP ? (O[rHP] || 0) : O.eg2;
        const srcEGL = rLP ? (O[rLP] || 0) : O.eg2;

        /* --- VCO --- */
        const modP2 = srcMG / 5 * (P.fmMG / 10) * 1.0 + srcEG1 / 5 * (P.fmEG1 / 10) * 2.0;
        let modP1 = srcEG1 / 5 * (P.fmEG1 / 10) * 2.0;
        if (P.fm) modP1 += o2 * (P.fmMG / 10) * 2.5; else modP1 += srcMG / 5 * (P.fmMG / 10) * 1.0;
        const base = 261.626 * Math.pow(2, pitchSm + P.tune * 10 / 1200);
        const f1 = base * Math.pow(2, sc1 + modP1);
        const f2 = base * Math.pow(2, sc2 + modP2 + P.vco2pitch / 12);
        const d1 = clamp(f1 / sr, 0.00001, 0.45), d2 = clamp(f2 / sr, 0.00001, 0.45);
        ph1 += d1; let wrap1 = 0; if (ph1 >= 1) { ph1 -= 1; wrap1 = 1; }
        ph2 += d2; if (ph2 >= 1) ph2 -= 1;
        if (P.sync && wrap1) ph2 = ph1 / d1 * d2;   // жёсткая синхронизация
        let w1 = clamp(0.5 - P.pw / 10 * 0.45 - (rPWM ? (O[rPWM] || 0) / 5 * 0.4 : 0), 0.04, 0.96);
        // VCO1: плавная смесь tri → saw → pulse → noise
        const t = clamp(P.vco1wave / 10 * 3, 0, 3), ti = Math.min(2, Math.floor(t)), tf = t - ti;
        let a = 0, b = 0;
        const gen = k => k === 0 ? oscWave(0, ph1, d1, 0) : k === 1 ? oscWave(1, ph1, d1, 0) : k === 2 ? oscWave(2, ph1, d1, w1) * 0.8 : wn * 0.9;
        a = gen(ti); b = gen(ti + 1);
        o1 = a * (1 - tf) + b * tf;
        // VCO2
        if (w2i === 0) o2 = oscWave(1, ph2, d2, 0);
        else if (w2i === 1) o2 = oscWave(2, ph2, d2, 0.5) * 0.8;
        else if (w2i === 2) o2 = oscWave(2, ph2, d2, 0.15) * 0.8;
        else o2 = o1 * oscWave(2, ph2, d2, 0.5);                 // RING
        // (o2 для FM берётся из прошлого такта — нормально)

        /* --- микшер → ФВЧ → ФНЧ --- */
        let mixv = o1 * (P.mix1 / 10) + o2 * (P.mix2 / 10) * (w2i === 3 ? 1.2 : 1);
        if (rExt) mixv += (O[rExt] || 0) / 5;
        mixv += wn * 1e-4;
        if ((tick++ & 7) === 0) {
          const hOct = P.hpc * 0.9 + (srcMG / 5 * P.hpMG / 10 * 4) + (srcEGH / 5 * P.hpEG2 / 10 * 4);
          const lOct = P.lpc * 0.93 + (srcMG / 5 * P.lpMG / 10 * 4) + (srcEGL / 5 * P.lpEG2 / 10 * 4);
          const fh = clamp(20 * Math.pow(2, hOct), 10, sr * 0.45), fl = clamp(25 * Math.pow(2, lOct), 20, sr * 0.45);
          gH = Math.tan(PI * fh / sr); gL = Math.tan(PI * fl / sr);
        }
        const rH = 0.75 * (1 - Math.pow(P.hpp / 10, 0.8)) + kpR, rL = 0.75 * (1 - Math.pow(P.lpp / 10, 0.8)) + kpR;
        const hpv = filt(mixv, gH, 2 * rH, stH, sat, true);
        const lpv = filt(hpv, gL, 2 * rL, stL, sat, false);

        /* --- VCA --- */
        let amp = rIG ? clamp((O[rIG] || 0) / 5, 0, 1.2) : e2v;
        const outv = lpv * amp * vol * (1.0 + P.lpp * 0.03);
        O.sigout = O.phones = outv * 5; mainPrev = outv;
        // отдельный VCA
        O.vcaOut = rVI ? (O[rVI] || 0) * (rVC ? clamp((O[rVC] || 0) / 5, 0, 1) : 0) : 0;

        /* --- ESP --- */
        if (rEI) {
          const x = (O[rEI] || 0) / 5 * espG; O.espPre = x * 5;
          espHp1 += (x - espHp1) * espHpK; const hpx = x - espHp1;
          espLp1 += (hpx - espLp1) * espLpK; const bp = espLp1; O.espPost = bp * 5;
          const ax = Math.abs(x) * 5; espEnv += (ax - espEnv) * (ax > espEnv ? 0.05 : 0.0008); O.espEnv = clamp(espEnv, 0, 5);
          espTrig = espEnv > thr ? 5 : 0; O.espTrig = espTrig;
          espSince++; const sgn = bp > 0.001 ? 1 : bp < -0.001 ? -1 : espPrev; if (espPrev < 0 && sgn > 0) { const per = espSince; espSince = 0; const fz = sr / Math.max(per, 2); espFreq += (fz - espFreq) * 0.2; } espPrev = sgn;
          if (espSince > sr * 0.05) espFreq *= 0.999;
          O.espFV = espFreq > 20 ? clamp(Math.log2(espFreq / 55) * (P.cvAdj / 10) * 1.5, 0, 5) : 0;
        } else { O.espPre = O.espPost = O.espFV = O.espEnv = O.espTrig = 0; espEnv *= 0.999; }

        out[i] = tanh(outv * 1.1);
        if ((i & 63) === 0) { M.mg = O.mg_a / 2.5; M.eg1 = e1v; M.eg2 = e2v; M.trig = gate ? 1 : 0; const al = Math.abs(outv); M.out = Math.max(al, M.out * 0.98); if (al > 0.95) M.clip = 1; }
      }
      M.peak = M.clip; M.clip = 0; M.esp = O.espEnv / 5;
    }

    /* очередь нот для секвенсора: события ставятся по номеру сэмпла, чтобы ритм не «плыл» */
    let Q = [];
    function render(out, n, start) {
      let p = 0;
      while (Q.length && Q[0].f < start + n) {
        const e = Q.shift(), k = Math.max(p, Math.min(n, e.f - start));
        if (k > p) { process(out.subarray(p, k), k - p); p = k; }
        if (e.e === 'on') { midi = e.m; gate = 1; } else gate = 0;
      }
      if (p < n) process(out.subarray(p, n), n - p);
    }

    return {
      P, M, O, process, render,
      at(f, e, m) { let i = Q.length; while (i && Q[i - 1].f > f) i--; Q.splice(i, 0, { f, e, m }); },
      clearQ() { Q = []; },
      setParam(k, v) { P[k] = v; },
      setRoutes(r) { R = r || {}; },
      noteOn(m) { midi = m; gate = 1; },
      noteOff() { gate = 0; },
      trigSw(v) { trigsw = v ? 1 : 0; },
      setMidi(m) { midi = m; },
      reset() { stH[0] = stH[1] = stL[0] = stL[1] = 0; e1v = e2v = 0; e1s = e2s = 0; }
    };
  }

  /* ---------- загрузка: AudioWorklet или ScriptProcessor ---------- */
  const K2 = window.K2 = { core: K2Core };
  K2.start = async function (ctx, dest) {
    if (K2.node) return K2.node;
    const msg = {};
    if (ctx.audioWorklet && typeof AudioWorkletNode !== 'undefined') {
      try {
        const src = 'const K2Core=' + K2Core.toString() + ';' +
          'class K2P extends AudioWorkletProcessor{constructor(){super();this.c=K2Core(sampleRate);this.n=0;this.port.onmessage=e=>{const m=e.data,c=this.c;' +
          'if(m.t==="p")c.setParam(m.k,m.v);else if(m.t==="r")c.setRoutes(m.r);else if(m.t==="on")c.noteOn(m.m);else if(m.t==="off")c.noteOff();else if(m.t==="sw")c.trigSw(m.v);else if(m.t==="at")c.at(m.f,m.e,m.m);else if(m.t==="cq")c.clearQ();else if(m.t==="pp"){for(const k in m.p)c.setParam(k,m.p[k]);}}}' +
          'process(i,o){const ch=o[0];const a=ch[0];this.c.render(a,a.length,currentFrame);for(let k=1;k<ch.length;k++)ch[k].set(a);this.n+=a.length;if(this.n>=sampleRate/25){this.n=0;this.port.postMessage(this.c.M);}return true;}}' +
          'registerProcessor("k2-voice",K2P);';
        const url = URL.createObjectURL(new Blob([src], { type: 'application/javascript' }));
        if (K2._mod !== ctx) { await ctx.audioWorklet.addModule(url); K2._mod = ctx; }
        const node = new AudioWorkletNode(ctx, 'k2-voice', { numberOfInputs: 0, numberOfOutputs: 1, outputChannelCount: [1] });
        node.connect(dest);
        const api = {
          mode: 'worklet', meters: {},
          param(k, v) { node.port.postMessage({ t: 'p', k, v }); },
          params(p) { node.port.postMessage({ t: 'pp', p }); },
          routes(r) { node.port.postMessage({ t: 'r', r }); },
          on(m) { node.port.postMessage({ t: 'on', m }); }, off() { node.port.postMessage({ t: 'off' }); },
          sw(v) { node.port.postMessage({ t: 'sw', v }); },
          at(time, e, m) { node.port.postMessage({ t: 'at', f: Math.round(time * ctx.sampleRate), e, m }); }, clear() { node.port.postMessage({ t: 'cq' }); },
          stop() { try { node.disconnect(); } catch (e) { } K2.node = null; }
        };
        node.port.onmessage = e => { api.meters = e.data; };
        return (K2.node = api);
      } catch (e) { /* упадём на ScriptProcessor */ }
    }
    const core = K2Core(ctx.sampleRate), sp = ctx.createScriptProcessor(1024, 0, 1);
    sp.onaudioprocess = e => { core.render(e.outputBuffer.getChannelData(0), 1024, Math.round(e.playbackTime * ctx.sampleRate)); };
    sp.connect(dest);
    const api = {
      mode: 'script', get meters() { return core.M; },
      param(k, v) { core.setParam(k, v); }, params(p) { for (const k in p) core.setParam(k, p[k]); },
      routes(r) { core.setRoutes(r); }, on(m) { core.noteOn(m); }, off() { core.noteOff(); }, sw(v) { core.trigSw(v); },
      at(time, e, m) { core.at(Math.round(time * ctx.sampleRate), e, m); }, clear() { core.clearQ(); },
      stop() { try { sp.disconnect(); } catch (e) { } K2.node = null; }
    };
    return (K2.node = api);
  };
})();
