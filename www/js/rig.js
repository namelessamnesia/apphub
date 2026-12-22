/* Michel — 3D-студия: K-2 MkII + драм-машина с общим секвенсором. Состояние, звук и нижняя панель редактора. */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const D = window.K2D, K2 = window.K2, R = window.RigSnd, RS = window.RigSyn;
  const SYNS = [['k2', 'K-2'], ['juno', 'JUNO-106'], ['sh', 'SH-101']];
  const KEY = 'michel.rig.v1', K2KEY = 'michel.k2.v1';           // патч синта общий с «Лабораторией K-2»
  const NOTE_LO = 36, NOTE_HI = 60, SLOTS = ['A', 'B', 'C', 'D'];
  const BG = ['dark', 'ochre', 'petrol'], VIEWCHIPS = {
    all: [],
    synth: [['synth', 'Весь'], ['vco', 'Генераторы'], ['filt', 'Фильтры'], ['env', 'Огибающие'], ['patch', 'Патч'], ['esp', 'ESP'], ['keys', 'Клавиши']],
    juno: [['jall', 'Весь'], ['jdco', 'LFO · DCO'], ['jvcf', 'HPF · VCF · VCA'], ['jenv', 'ENV · хорус'], ['jmem', 'Память'], ['jmem2', 'Патчи'], ['jctl', 'Рычаг'], ['keys', 'Клавиши']],
    sh: [['sall', 'Весь'], ['svco', 'Генератор'], ['smix', 'Микшер · VCF'], ['senv', 'VCA · огибающая'], ['sbtn', 'Секвенсор · арпа'], ['sctl', 'Рычаг'], ['keys', 'Клавиши']],
    drum: [['drum', 'Вся'], ['pads', 'Пэды']]
  };
  const TRIM = { k2: 1, juno: 3.5, sh: 4.5 };                        // выравнивание громкости синтов (Juno и SH-101 по сути тише K-2)

  let st, k2, rig, eng, root, ctx, outBus, outClip, drumBus, drumDrive, synthGain, dlySend, dlyNode, dlyFb, bufs = {}, tmr = 0, meterT = 0, labT = 0, saveT = 0, visT = [];
  let engKind = 'k2', swTok = 0, ktHold = false, ktLatch = false, ktT = 0, shLeg = false, seqNotes = [], midiMode = false, armed = false, flash = {}, polyDown = { 1: false, 2: false }, polyLast = { t: 0, w: 0 }, lastDisp = '', lastSig = '';
  let playing = false, nextT = 0, pos = 0, curPos = -1, playPat = 0, queued = -1, openHat = null, held = new Map(), rec = false, recNotes = new Map(), cursor = 0, hold = false, holdNote = 45, pend = null, gen = 0, lsn = null;

  /* ---------- состояние ---------- */
  const emptyPat = () => ({ len: 16, drums: R.TRACKS.map(() => new Array(32).fill(0)), mel: new Array(32).fill(null), slide: new Array(32).fill(0) });
  function fromPreset(p) {
    const o = emptyPat();
    R.TRACKS.forEach((t, i) => { const s = p.drums[t.id]; if (s) for (let k = 0; k < 32; k++) { const c = s[k % 16]; o.drums[i][k] = c === 'X' ? 2 : c === 'x' ? 1 : 0; } });
    p.mel.forEach(([s, m, l, sl]) => { o.mel[s] = { m, len: l }; o.slide[s] = sl; });
    return o;
  }
  function defState() {
    const p0 = R.PRESETS[0];
    return {
      bpm: p0.bpm, swing: 0, master: 0.8, synthVol: 0.75, drumVol: 0.85, delay: 0.15, drive: 0, gate: 0.7,
      synth: 'k2', learn: false,
      juno: { vals: Object.assign({}, RS.JUNO_PATCHES.A11[1]), grp: 0, bank: 1, pat: 1, mem: {}, manual: 0, pend: 0, prot: 0, ch: 1, tape: null, panel: null },
      sh: { vals: Object.assign({}, RS.DEF.sh, RS.RECIPES.sh[0].set), sync: 0 },
      tracks: R.KITS[p0.kit].map(s => ({ snd: s, vol: 0.8, tune: 0, decay: 1, mute: 0, solo: 0 })),
      pats: [fromPreset(p0), emptyPat(), emptyPat(), emptyPat()], cur: 0, sel: 0, tab: 'all', bg: 0, knob: 0, collapsed: false, page: 0, low: NOTE_LO, fresh: true, ldone: {}
    };
  }
  function load() {
    const d = defState(); let s = null;
    try { s = JSON.parse(localStorage.getItem(KEY)); } catch (e) { }
    if (s && s.pats && s.pats.length === 4 && s.tracks && s.tracks.length === R.TRACKS.length) {
      s.tracks.forEach((t, i) => { if (!R.S[t.snd]) t.snd = d.tracks[i].snd; });
      Object.assign(d, s); d.fresh = false;
    }
    fixSyn(d);
    let o = null; try { o = JSON.parse(localStorage.getItem(K2KEY)); } catch (e) { }
    const vals = {}; D.C.forEach(c => { vals[c.id] = c.def; }); Object.assign(vals, o && o.vals || {});
    if (d.fresh && !o) Object.assign(vals, R.PATCH.bass);
    k2 = { vals, cables: (o && o.cables || []).filter(c => D.jack(c.from) && D.jack(c.to)) };
    return d;
  }
  function fixSyn(d) {
    const dj = defState0().juno, ds = defState0().sh;
    if (!SYNS.some(x => x[0] === d.synth)) d.synth = 'k2';
    d.juno = Object.assign(dj, d.juno || {}); d.juno.vals = Object.assign({}, RS.DEF.juno, d.juno.vals); d.juno.mem = d.juno.mem || {};
    d.sh = Object.assign(ds, d.sh || {}); d.sh.vals = Object.assign({}, RS.DEF.sh, d.sh.vals);
    d.sh.vals.extClk = 0; d.sh.vals.power = d.sh.vals.power === 0 ? 0 : 1;
    d.ldone = d.ldone || {}; if (d.lsnSnap) { snapApply(d, d.lsnSnap); delete d.lsnSnap; }
  }
  const defState0 = () => ({ juno: { vals: Object.assign({}, RS.JUNO_PATCHES.A11[1]), grp: 0, bank: 1, pat: 1, mem: {}, manual: 0, pend: 0, prot: 0, ch: 1, tape: null, panel: null }, sh: { vals: Object.assign({}, RS.DEF.sh, RS.RECIPES.sh[0].set), sync: 0 } });
  function saveNow() { if (!st) return; try { localStorage.setItem(KEY, JSON.stringify(st)); localStorage.setItem(K2KEY, JSON.stringify(originalPatch||k2)); } catch (e) { } }
  const save = () => { clearTimeout(saveT); saveT = setTimeout(saveNow, 400); };
  const pat = () => st.pats[st.cur];
  const routes = () => { const r = {}; k2.cables.forEach(c => { r[c.to] = c.from; }); return r; };

  /* ---------- звук ---------- */
  function buffer(id) {
    if (!bufs[id]) { const x = R.render(id, ctx.sampleRate), b = ctx.createBuffer(1, x.length, ctx.sampleRate); b.getChannelData(0).set(x); bufs[id] = b; }
    return bufs[id];
  }
  async function initAudio() {
    ctx = A.init(); if (!ctx) throw new Error('нет Web Audio');
    // общий мягкий потолок: у компрессора на выходе приложения есть подъём уровня, без этого пики клипуют
    outBus = ctx.createGain(); outBus.gain.value = 0.5; outClip = ctx.createWaveShaper(); outClip.curve = softCeil(); outBus.connect(outClip); outClip.connect(A.out());
    drumDrive = ctx.createWaveShaper(); drumBus = ctx.createGain(); drumBus.connect(drumDrive); drumDrive.connect(outBus);
    synthGain = ctx.createGain(); synthGain.connect(outBus);
    dlySend = ctx.createGain(); dlyNode = ctx.createDelay(2); dlyFb = ctx.createGain(); const lp = ctx.createBiquadFilter(); lp.frequency.value = 2600; dlyFb.gain.value = 0.38;
    synthGain.connect(dlySend); dlySend.connect(dlyNode); dlyNode.connect(lp); lp.connect(dlyFb); dlyFb.connect(dlyNode); lp.connect(outBus);
    mix();
    if (K2.node) K2.node.stop();
    await startSynth(st.synth);
  }
  async function startSynth(kind) {
    const tok = ++swTok; panic();
    if (eng) { try { eng.stop(); } catch (er) { } eng = null; }
    if (K2.node) K2.node.stop();
    let e;
    try { e = kind === 'k2' ? await K2.start(ctx, synthGain) : await RS.start(ctx, synthGain, kind); } catch (er) { UI.toast('Звук синта не запустился: ' + er.message); return; }
    if (tok !== swTok || !ctx) { try { e.stop(); } catch (er) { } return; }
    eng = e; engKind = kind; pushAll(); mix();
  }
  function pushAll() { if (!eng) return; if (engKind === 'k2') { eng.params(k2.vals); eng.routes(routes()); } else eng.params(Object.assign({}, st[engKind].vals)); }
  function softCeil() {
    const n = 4096, c = new Float32Array(n);
    for (let i = 0; i < n; i++) { const u = (i / (n - 1) * 2 - 1) * 2, a = Math.abs(u); c[i] = a < 0.6 ? u : Math.sign(u) * (0.6 + 0.25 * Math.tanh((a - 0.6) / 0.25)); }
    return c;
  }
  function mix() {
    if (!ctx || !st) return;
    A.setVolume(st.master);
    drumBus.gain.value = st.drumVol * (1 + st.drive * 0.8);
    if (st.drive > 0.01) { drumDrive.curve = A.curve('soft', st.drive * 0.35); drumDrive.oversample = '2x'; } else drumDrive.curve = null;
    synthGain.gain.value = st.synthVol * st.synthVol * 1.3 * (TRIM[engKind] || 1) * (lsn && lsn.kind === engKind ? lsn.gain : 1);
    dlySend.gain.value = st.delay; dlyNode.delayTime.value = Math.min(1.9, 60 / st.bpm * 0.75);
  }
  const audible = i => { const t = st.tracks[i]; return !t.mute && (!st.tracks.some(x => x.solo) || t.solo); };
  function hit(i, time, accent) {
    if (!ctx) return;
    const t = st.tracks[i], s = ctx.createBufferSource(), g = ctx.createGain(), b = buffer(t.snd);
    s.buffer = b; s.playbackRate.value = Math.pow(2, t.tune / 12);
    const v = t.vol * t.vol * 1.25 * (accent === 2 ? 1.3 : accent === 1 ? 0.92 : 1), dur = b.duration / s.playbackRate.value;
    g.gain.setValueAtTime(v, time);
    if (t.decay < 0.99) { const d = Math.max(0.02, dur * t.decay); g.gain.setValueAtTime(v, time + d * 0.35); g.gain.exponentialRampToValueAtTime(0.0001, time + d); s.stop(time + d + 0.02); }
    s.connect(g); g.connect(drumBus); s.start(time);
    const cat = R.TRACKS[i].cat;
    if (cat === 'ch' && openHat && openHat.t < time) { openHat.g.gain.setTargetAtTime(0.0001, time, 0.008); openHat = null; }     // закрытый хэт глушит открытый
    if (cat === 'oh') openHat = { g, t: time };
  }

  /* ---------- секвенсор ---------- */
  const stepDur = () => 60 / st.bpm / 4;
  const after = (time, fn) => { const lat = ctx.outputLatency || ctx.baseLatency || 0, ms = Math.max(0, (time - ctx.currentTime + lat) * 1000), at = performance.now() + ms; visT.push(setTimeout(() => fn(at), ms)); if (visT.length > 200) visT.splice(0, 100); };
  function schedule(step, time) {
    const p = st.pats[playPat], sd = stepDur(), t = time + (step % 2 ? st.swing * sd : 0);
    p.drums.forEach((row, i) => { if (row[step] && audible(i)) { hit(i, t, row[step]); after(t, at => { if (rig) rig.flashPad(i, at); }); } });
    if (eng && engKind === 'sh' && st.sh.sync) { eng.at(t, 'clk'); eng.at(t + sd * 0.5, 'cko'); }     // тактовый сигнал для арпеджио и секвенсора SH-101
    const n = p.mel[step];
    if (n && eng && (engKind === 'juno' || (!held.size && !(engKind === 'k2' && hold)))) {
      const nx = (step + n.len) % p.len, legato = p.slide[step] && p.mel[nx];
      const end = t + n.len * sd - (1 - st.gate) * sd;
      if (engKind === 'k2') { eng.at(t, 'on', n.m); if (!legato) eng.at(end, 'off'); }
      else { eng.at(t, 'on', n.m); eng.at(legato ? t + n.len * sd + 0.004 : end, 'off', n.m); seqNotes.push({ m: n.m, end }); if (seqNotes.length > 64) seqNotes.splice(0, 32); }
      after(t, () => showKey(n.m, true)); after(legato ? t + n.len * sd : end, () => showKey(n.m, false));
    }
    after(t, () => playhead(step));
  }
  function tick() {
    while (nextT < ctx.currentTime + 0.14) {
      if (pos >= st.pats[playPat].len || (pos === 0)) {
        if (pos >= st.pats[playPat].len) pos = 0;
        if (queued >= 0) { playPat = queued; queued = -1; after(nextT, () => { st.cur = playPat; drawAll(); }); }
      }
      schedule(pos, nextT); pos++; nextT += stepDur();
    }
  }
  function start() {
    if (!ctx) return; if (ctx.state === 'suspended') ctx.resume();
    stopSeq(); if (eng && engKind === 'sh' && st.sh.sync) eng.param('extClk', 1);
    playing = true; pos = 0; playPat = st.cur; queued = -1; nextT = ctx.currentTime + 0.09; tmr = setInterval(tick, 25); tick(); paintTransport();
  }
  function stopSeq() {
    clearInterval(tmr); visT.forEach(clearTimeout); visT = []; playing = false; curPos = -1; queued = -1;
    finishRec();
    if (eng) {
      eng.clear();
      if (engKind === 'k2') { if (!hold && !held.size) eng.off(); }
      else { seqNotes.forEach(n => { if (!held.has(n.m)) eng.off(n.m); }); if (engKind === 'sh') eng.param('extClk', 0); }
    }
    seqNotes = [];
    if (st) for (let m = 0; m < 128; m++) if (!held.has(m)) showKey(m, false);
    paintTransport(); playhead(-1);
  }

  /* ---------- живые ноты и запись ---------- */
  function showKey(m, on) { if (rig) rig.key(m - st.low, on); }
  function jTranspose(m) {
    const d = ((m % 12) + 12) % 12; setX('ktrans', d > 6 ? d - 12 : d); ktHold = false; ktLatch = false; paintLeds();
    tip('KEY TRANSPOSE', (st.juno.vals.ktrans > 0 ? '+' : '') + st.juno.vals.ktrans + ' пт', st.juno.vals.ktrans ? 'Клавиша C теперь звучит как ' + A.mname(60 + st.juno.vals.ktrans) + '. Чтобы вернуть, зажми KEY TRANSPOSE и нажми C.' : 'Транспонирования нет');
  }
  function liveOn(m) {
    if (!eng) return;
    if (engKind === 'juno' && ktHold) { jTranspose(m); showKey(m, true); setTimeout(() => { if (!held.has(m)) showKey(m, false); }, 140); return; }
    if (lsn) lsn.played = true;
    held.set(m, true); if (playing && engKind !== 'juno') eng.clear();
    if (engKind === 'k2' && hold) holdNote = m;
    eng.on(m); showKey(m, true);
    if (engKind === 'sh' && ktLatch) { ktLatch = false; ktHold = false; eng.btn('kt', 0); paintLeds(); }
    if (rec) {
      const p = pat(), step = playing ? (curPos < 0 ? 0 : curPos) % p.len : cursor % p.len;
      p.mel[step] = { m, len: 1 }; recNotes.set(m, { step, t: performance.now() });
      if (!playing) { cursor = (step + 1) % p.len; st.page = cursor >> 4; }
      drawEditor(); save();
    }
  }
  function liveOff(m) {
    if (!held.delete(m)) return;
    showKey(m, false); closeRec(m);
    if (!eng) return;
    if (engKind !== 'k2') { eng.off(m); return; }
    if (hold) return;
    if (held.size) eng.on([...held.keys()].pop()); else eng.off();
  }
  function closeRec(m) {
    const r = recNotes.get(m); if (!r) return; recNotes.delete(m);
    if (playing) { const p = pat(), len = Math.max(1, Math.min(p.len - r.step, Math.round((performance.now() - r.t) / 1000 / stepDur()))); if (p.mel[r.step]) p.mel[r.step].len = len; for (let k = 1; k < len; k++) p.mel[r.step + k] = null; drawEditor(); save(); }
  }
  function finishRec() { [...recNotes.keys()].forEach(closeRec); }
  function panic() {
    [...held.keys()].forEach(m => { held.delete(m); showKey(m, false); }); hold = false; ktHold = false; ktLatch = false; shLeg = false; seqNotes = []; if (lsn) lsn.drone = null;
    if (eng) { eng.clear(); if (engKind === 'k2') { eng.off(); eng.sw(0); } else { eng.allOff(); eng.bend(0, 0); if (engKind === 'sh') eng.param('extClk', 0); } }
  }

  /* ---------- управление синтом ---------- */
  function fmt(c) { const v = k2.vals[c.id]; if (c.steps) return c.steps[Math.round(v)]; if (c.kind === 'sw') return v ? 'ВКЛ' : 'ВЫКЛ'; return (D.F[c.f] || D.F.num)(v); }
  let tipT = 0;
  function tip(title, val, sub, ms) {
    const e = root && root.querySelector('.rig-tip'); if (!e) return;
    e.innerHTML = '<div><b>' + esc(title) + '</b>' + (val === undefined || val === '' ? '' : '<span>' + esc(val) + '</span>') + '</div>' + (sub ? '<small>' + esc(sub) + '</small>' : '');
    e.classList.add('on'); clearTimeout(tipT); if (ms !== 0) tipT = setTimeout(() => e.classList.remove('on'), ms || 1800);
  }
  function setSynth(id, v) {
    const c = D.ctl(id); v = Math.max(c.min, Math.min(c.max, v)); if (c.kind !== 'knob') v = Math.round(v);
    k2.vals[id] = v; if (eng && engKind === 'k2') eng.param(id, v); if (rig) rig.setVal(id, v); save();
  }
  function allSynth() { D.C.forEach(c => rig.setVal(c.id, k2.vals[c.id])); rig.setCables(k2.cables); }
  let exercise=null,originalPatch=null
  function patchProgress(last) {
    if (!root || !rig) return
    const box=root.querySelector('.xguide')
    if(!box)return
    const info=last?XCableHint(...last):null
    if(exercise===null){
      if(info)MichelExplain('k2',{ru:info[0],simple:info[1],music:info[2]})
      return
    }
    const [title,task,hint,why,params,links]=XPatch[exercise]
    const missing=links.filter(([f,t])=>!k2.cables.some(c=>c.from===f&&c.to===t))
    const ok=!missing.length&&links.length===k2.cables.length
    box.hidden=false
    box.querySelector('summary').textContent=(ok?'✓ ':'')+title+' · '+(links.length-missing.length)+'/'+links.length
    box.querySelector('article').innerHTML='<p>'+esc(task)+'</p><p>'+esc(ok?why:hint)+'</p>'+
      (missing.length?'<details><summary>Следующий кабель</summary>'+esc(missing[0].map(id=>D.jack(id).ru).join(' → '))+'</details>':!ok?'Убери лишнее соединение.':'')+
      (info?'<p>'+esc(info.join(' · '))+'</p>':'')+'<button class="rb" data-r="xlisten">♪ Проверить звук</button>'
    if(ok){Store.S.xpatch??={};Store.S.xpatch[exercise]=true;Store.save();audition(48)}
  }
  function jackTap(id) {
    const j = D.jack(id);
    if (!pend) {
      const i = k2.cables.findIndex(c => c.to === id);
      if (i >= 0) { removeCable(i); return; }
      pend = id; rig.setPend(id); tip(j.ru, j.dir === 'out' ? 'выход' : 'вход', 'Теперь коснись ' + (j.dir === 'out' ? 'входа (синее кольцо)' : 'выхода (оранжевое кольцо)'), 0); return;
    }
    const a = D.jack(pend), first = pend; pend = null; rig.setPend(null);
    if (first === id) { tip('Отменил'); return; }
    if (a.dir === j.dir) { tip('Не выйдет', '', 'Кабель идёт от выхода (оранжевый) ко входу (синий)'); return; }
    const from = a.dir === 'out' ? first : id, to = a.dir === 'out' ? id : first;
    const old = k2.cables.findIndex(c => c.to === to); if (old >= 0) k2.cables.splice(old, 1);
    const used = k2.cables.map(c => c.col); let col = 0; while (used.includes(col) && col < 6) col++;
    k2.cables.push({ from, to, col }); if (eng && engKind === 'k2') eng.routes(routes()); rig.setCables(k2.cables); drawEditor(); save();
    patchProgress([from,to]);
    tip(D.jack(from).ru + ' → ' + D.jack(to).ru, '', D.PATCHTXT[from + '>' + to] || 'Чтобы вынуть кабель, коснись его или входа', 4500);
  }
  function removeCable(i) { const c = k2.cables[i]; if (!c) return; k2.cables.splice(i, 1); if (eng && engKind === 'k2') eng.routes(routes()); rig.setCables(k2.cables); drawEditor(); save(); patchProgress(); tip('Кабель вынут', '', D.jack(c.from).ru + ' → ' + D.jack(c.to).ru); }
  function applyPatch(set, cables) {
    D.C.forEach(c => { k2.vals[c.id] = c.def; }); Object.assign(k2.vals, set);
    k2.cables = (cables || []).map((c, i) => ({ from: c[0], to: c[1], col: i % 7 }));
    if (eng && engKind === 'k2') { eng.params(k2.vals); eng.routes(routes()); }
    allSynth(); drawEditor(); save();
  }

  /* ---------- JUNO-106 и SH-101: значения панели, кнопки, память патчей ---------- */
  const SVALS = () => st[st.synth].vals;
  const jKey = (g, b, p) => 'AB'[g] + b + p;
  const jCur = () => jKey(st.juno.grp, st.juno.bank, st.juno.pat);
  const jPatch = k => { const m = st.juno.mem[k]; if (m) return m.v; const f = RS.JUNO_PATCHES[k]; return f ? f[1] : RS.DEF.juno; };
  const jName = k => { const m = st.juno.mem[k]; if (m) return m.n; const f = RS.JUNO_PATCHES[k]; return f ? f[0] : 'пустая ячейка (INIT)'; };
  const jSnap = () => { const v = st.juno.vals, o = {}; Object.keys(RS.CTL.juno).forEach(id => { o[id] = v[id]; }); o.assign = v.assign; return o; };
  const fmtP = id => RS.fmt(st.synth, id, SVALS()[id], SVALS());
  function pushVal(kind, id, v) { if (eng && engKind === kind) eng.param(id, v); if (rig && st.synth === kind) rig.setP(kind, id, v); }
  function setP(id, v) {
    const kind = st.synth, c = RS.CTL[kind][id]; if (!c) return;
    v = Math.max(c.min, Math.min(c.max, v)); v = (c.t === 'st' || c.t === 'sw' || c.t === 'bt') ? Math.round(v) : Math.round(v * 100) / 100;
    st[kind].vals[id] = v; pushVal(kind, id, v); save();
  }
  function setX(id, v) { const kind = st.synth; st[kind].vals[id] = v; if (eng && engKind === kind) eng.param(id, v); save(); }
  function loadVals(kind, set) {
    const o = st[kind].vals; Object.keys(RS.CTL[kind]).forEach(id => { if (set[id] !== undefined) o[id] = set[id]; });
    if (kind === 'juno' && set.assign !== undefined) o.assign = set.assign;
    if (eng && engKind === kind) eng.params(o);
    if (rig && st.synth === kind) Object.keys(RS.CTL[kind]).forEach(id => rig.setP(kind, id, o[id]));
    save();
  }
  function allPanel() { const kind = st.synth; if (kind === 'k2' || !rig) return; const o = st[kind].vals; Object.keys(RS.CTL[kind]).forEach(id => rig.setP(kind, id, o[id])); lastDisp = ''; paintLeds(); }
  function jRecall(g, b, p) {
    const j = st.juno; if (j.manual) j.panel = jSnap();
    j.grp = g; j.bank = b; j.pat = p; j.manual = 0; j.pend = 0; const k = jCur(); j.from = k; loadVals('juno', jPatch(k));
    const f = RS.JUNO_PATCHES[k], mine = !!j.mem[k], bn = RS.bankName(g, b);
    const txt = (mine ? 'Твой записанный патч. ' : (bn ? 'Банк ' + b + ': ' + bn + '. ' : '')) + (!mine && f && f[2] ? f[2] + ' ' : '') + 'Движки панели переехали на значения патча (на железе они остаются на месте).';
    tip(k + ' · ' + jName(k), '', txt, Math.min(9000, 3200 + txt.length * 22));
  }
  function jManual() {
    const j = st.juno; if (j.manual) return; j.manual = 1; j.pend = 0; loadVals('juno', j.panel || RS.DEF.juno);
    tip('MANUAL', '', 'Звук снова берётся с панели: движки вернулись туда, где ты их оставил.', 3000);
  }
  function jWrite(k) {
    const j = st.juno; armed = false;
    if (j.prot) { flash.prt = Date.now() + 1100; tip('Запись запрещена', '', 'Включена защита памяти (Memory Protect, на задней панели). Выключи её в списке «Память» ниже.', 3800); return; }
    const base = j.from ? jName(j.from).replace(/^Мой · /, '') : ''; j.mem[k] = { n: base ? 'Мой · ' + base : 'Мой патч ' + k, v: jSnap() }; j.manual = 0; j.pend = 0; j.bank = +k[1]; j.pat = +k[2]; j.grp = k[0] === 'A' ? 0 : 1; flash.write = Date.now() + 700; if (lsn) lsn.wrote = true;
    tip('Записано в ' + k, '', 'Теперь этот патч доступен кнопками банка и патча. Он сохранится в приложении.', 3200);
  }
  function jTape(op) {
    const j = st.juno, t = Date.now(); flash[op] = t + 800;
    if (op === 'save') { j.tape = JSON.parse(JSON.stringify(j.mem)); tip('SAVE', '', 'Все твои записанные патчи ушли «на кассету» (копия внутри приложения).', 3000); }
    else if (op === 'verify') { const ok = JSON.stringify(j.tape || {}) === JSON.stringify(j.mem); flash.vok = ok; tip('VERIFY', ok ? 'совпадает' : 'ОШИБКА', ok ? 'Память и кассета одинаковы.' : 'Память отличается от кассеты: после SAVE ты что-то записал или менял.', 3200); }
    else { if (!j.tape) { tip('LOAD', 'кассета пуста', 'Сначала SAVE: он записывает память на кассету.'); return; } j.mem = JSON.parse(JSON.stringify(j.tape)); if (!j.manual) loadVals('juno', jPatch(jCur())); tip('LOAD', '', 'Память восстановлена с кассеты.', 3000); }
    save(); drawSynBlock();
  }

  const BTIP = {
    juno: {
      kt: ['KEY TRANSPOSE', 'Держи кнопку и нажми клавишу: она задаёт новую тонику (C зазвучит как эта нота). Быстрый тап: кнопка «залипает» до следующей клавиши. Сброс: кнопка, потом C.'],
      poly1: ['POLY 1 · обычная игра', 'До 6 нот сразу, каждая новая берёт следующий голос по кругу. Портаменто в этом режиме не слышно.'],
      poly2: ['POLY 2 · для скольжения', 'Новая нота берёт самый низкий свободный голос, и работает портаменто. Обе кнопки вместе (или быстро подряд) включают UNISON: все 6 голосов играют одну ноту.'],
      midi: ['MIDI CHANNEL', 'Дисплей показывает MIDI-канал. Кнопки патчей 1–8 задают каналы 1–8, кнопки банков 9–16. На звук это не влияет: у тренажёра нет MIDI-входа.'],
      grp: ['GROUP A / B', 'Две группы памяти: всего 2 группы × 8 банков × 8 патчей = 128 ячеек. Сначала группа и банк, потом номер патча.'],
      bank: ['BANK', 'Выбери банк 1–8, затем нажми номер патча. В каждой группе 64 готовых звука. Группа A: учебная классика (пэды, басы, эффекты, клавиши, арпеджио, аккорды, перкуссия, «школа»). Группа B: тёмное электро (пэды, EBM-басы, лиды, стабы, секвенции, техно, дроны, нью-вейв).'],
      pat: ['PATCH', 'Вызывает патч из выбранных группы и банка. В режиме WRITE записывает в эту ячейку текущий звук.'],
      manual: ['MANUAL', 'Звучит то, что выставлено движками панели, память не используется.'],
      write: ['WRITE', 'Нажми WRITE, затем номер патча: текущий звук запишется в эту ячейку (банк выбери заранее). При включённой защите памяти запись запрещена.'],
      save: ['SAVE', 'Записать всю память на «кассету» (резервная копия в приложении).'],
      verify: ['VERIFY', 'Сравнить память с кассетой: если совпадает, лампа мигнёт зелёным.'],
      load: ['LOAD', 'Загрузить память с кассеты обратно.']
    },
    sh: {
      power: ['POWER', 'Включает синтезатор. Выключенный молчит.'],
      load: ['SEQUENCER · LOAD', 'Нажми LOAD и играй ноты: каждая клавиша это один шаг (до 100). KEY TRANSPOSE при записи вставляет паузу, зажатый HOLD делает залигованную ноту. Ещё раз LOAD: запись закончена.'],
      play: ['SEQUENCER · PLAY', 'Играет записанную последовательность по кругу. Темп задаёт ползунок LFO/CLK RATE. Ещё раз PLAY: стоп. Пока играет, клавиши транспонируют.'],
      down: ['ARPEGGIO · DOWN', 'Держишь аккорд, синт играет его ноты по очереди сверху вниз. Скорость: LFO/CLK RATE.'],
      ud: ['ARPEGGIO · U&D', 'Ноты аккорда вверх и обратно вниз. Скорость: LFO/CLK RATE.'],
      up: ['ARPEGGIO · UP', 'Ноты аккорда по очереди снизу вверх. Скорость: LFO/CLK RATE.'],
      hold: ['HOLD', 'Запоминает нажатые клавиши, пока не нажмёшь новые: можно отпустить аккорд, арпеджио продолжится. При записи секвенсора (LOAD) зажатый HOLD делает легато.'],
      kt: ['KEY TRANSPOSE', 'Держи кнопку и нажми клавишу: арпеджио, секвенсор и клавиатура сдвинутся на этот интервал от C. Тап: кнопка «залипает» до следующей клавиши. В режиме LOAD это пауза (REST).']
    }
  };
  function tipB(id) {
    const kind = st.synth, v = SVALS(); let m, c;
    if ((m = /^rng(\d)$/.exec(id))) { c = RS.CTL.juno.rng; return tip(c.ru, c.f(+m[1]), c.tip); }
    if ((m = /^ch(\d)$/.exec(id))) { c = RS.CTL.juno.chorus; return tip(c.ru, c.f(+m[1]), c.tip); }
    if (id === 'pulse' || id === 'saw') { c = RS.CTL.juno[id]; return tip(c.ru, v[id] ? 'ВКЛ' : 'ВЫКЛ', c.tip); }
    if (kind === 'juno' && (m = /^bank(\d)$/.exec(id))) { const nm = RS.bankName(st.juno.grp, +m[1]); return tip('BANK ' + m[1] + ' · группа ' + 'AB'[st.juno.grp], nm, 'Теперь нажми номер патча 1–8, чтобы вызвать звук.', 3600); }
    const key = /^bank/.test(id) ? 'bank' : /^pat/.test(id) ? 'pat' : id, t = BTIP[kind][key]; if (t) tip(t[0], '', t[1], 3800);
  }
  function jButton(id, d) {
    const j = st.juno, v = j.vals;
    if (id === 'kt') { if (d) { ktHold = true; ktT = Date.now(); tipB(id); } else if (Date.now() - ktT < 350) ktLatch = true; else { ktHold = false; ktLatch = false; } paintLeds(); return; }
    if (id === 'poly1' || id === 'poly2') {
      const w = id === 'poly1' ? 1 : 2, o = w === 1 ? 2 : 1;
      if (d) { polyDown[w] = true; const both = polyDown[o] || (polyLast.w === o && Date.now() - polyLast.t < 400); polyLast = { t: Date.now(), w }; setX('assign', both ? 2 : w - 1); tip(both ? 'UNISON' : BTIP.juno[id][0], '', both ? 'Все 6 голосов играют одну ноту, звук толще. Портаменто работает. Чтобы выйти, нажми POLY 1 или POLY 2.' : BTIP.juno[id][1], 4200); drawSynBlock(); } else polyDown[w] = false;
      paintLeds(); return;
    }
    if (!d) return;
    let m;
    if (/^rng[012]$/.test(id)) setP('rng', +id[3]);
    else if (id === 'pulse' || id === 'saw') setP(id, v[id] ? 0 : 1);
    else if (/^ch[012]$/.test(id)) setP('chorus', +id[2]);
    else if (id === 'midi') { midiMode = !midiMode; }
    else if (id === 'grp') { j.grp = 1 - j.grp; j.pend = 1; midiMode = false; save(); }
    else if ((m = /^bank(\d)$/.exec(id))) { if (midiMode) { j.ch = 8 + +m[1]; } else { j.bank = +m[1]; j.pend = 1; } save(); }
    else if ((m = /^pat(\d)$/.exec(id))) {
      if (midiMode) { j.ch = +m[1]; midiMode = false; }
      else if (armed) jWrite(jKey(j.grp, j.bank, +m[1]));
      else jRecall(j.grp, j.bank, +m[1]);
      save();
    }
    else if (id === 'manual') { armed = false; jManual(); }
    else if (id === 'write') { armed = !armed; if (armed) tip('WRITE', 'ждёт номер патча', 'Выбери банк (если нужно) и нажми номер патча: текущий звук запишется в эту ячейку.', 4200); }
    else if (id === 'save' || id === 'verify' || id === 'load') { jTape(id); }
    if (/^(rng\d|ch\d|pulse|saw|midi|grp|bank\d)$/.test(id)) tipB(id);
    paintLeds(); drawSynBlock();
  }
  function shButton(id, d) {
    const v = st.sh.vals;
    if (!eng || engKind !== 'sh') return;
    if (id === 'power') { if (d) { setX('power', v.power ? 0 : 1); tip('POWER', v.power ? 'ВКЛ' : 'ВЫКЛ', BTIP.sh.power[1]); } paintLeds(); return; }
    if (id === 'kt') {
      const ld = eng.meters && eng.meters.load;
      if (d) { ktHold = true; ktT = Date.now(); eng.btn('kt', 1); tipB(id); }
      else if (!ld && Date.now() - ktT < 350) ktLatch = true; else { ktHold = false; ktLatch = false; eng.btn('kt', 0); }
      paintLeds(); return;
    }
    if (d) { tipB(id); if (id === 'load') shLeg = false; }
    eng.btn(id, d ? 1 : 0); setTimeout(drawSynBlock, 90);
  }
  function panelButton(id, d) { A.init(); if (st.synth === 'sh') shButton(id, d); else if (st.synth === 'juno') jButton(id, d); }

  const sig = () => { const M = eng && eng.meters || {}; return [st.synth, M.load, M.seqMode, M.arp, M.hold, M.kt, M.seqLen, shLeg, ktLatch, st.sh.vals.power, st.sh.sync].join(); };
  function jDisp() {
    const j = st.juno, t = Date.now(); let s;
    if (midiMode) s = 'C' + String(j.ch).padStart(2, '0');
    else if (flash.prt > t) s = 'Prt';
    else if (j.manual) s = '---';
    else if (j.pend) s = 'AB'[j.grp] + j.bank + '-';
    else s = jCur();
    if (armed && ((t / 280) | 0) % 2) s = '   ';
    if (s !== lastDisp) { lastDisp = s; rig.display('juno', s); }
  }
  function paintLeds() {
    if (!rig || !st || st.synth === 'k2') return;
    const kind = st.synth, v = st[kind].vals, L = (id, x) => rig.setLed(kind, id, x), t = Date.now();
    if (kind === 'juno') {
      const j = st.juno;
      for (let i = 0; i < 3; i++) { L('rng' + i, v.rng === i); L('ch' + i, v.chorus === i); }
      L('pulse', v.pulse); L('saw', v.saw); L('kt', ktHold || v.ktrans !== 0); L('poly1', v.assign === 0 || v.assign === 2); L('poly2', v.assign >= 1);
      L('grpA', j.grp === 0); L('grpB', j.grp === 1);
      for (let i = 1; i <= 8; i++) { L('bank' + i, j.bank === i && !j.manual); L('pat' + i, !j.manual && !j.pend && j.pat === i); }
      L('manual', j.manual); L('write', armed ? ((t / 280) | 0) % 2 : 0);
      ['save', 'verify', 'load'].forEach(op => L(op, flash[op] > t && (op !== 'verify' || flash.vok || ((t / 90) | 0) % 2)));
      jDisp();
    } else {
      const M = (eng && engKind === 'sh' && eng.meters) || {};
      L('power', v.power); L('load', M.load); L('play', M.seqMode === 2); L('down', M.arp === 3); L('ud', M.arp === 2); L('up', M.arp === 1); L('hold', M.hold); L('kt', M.kt || ktLatch); L('rate', M.ck);
      const g = sig(); if (g !== lastSig) { lastSig = g; drawSynBlock(); }
    }
  }

  /* ---------- драм-машина ---------- */
  const DK = {
    vol: { get: () => st.tracks[st.sel].vol, set: v => { st.tracks[st.sel].vol = v; }, show: () => ['Громкость · ' + R.TRACKS[st.sel].name, Math.round(st.tracks[st.sel].vol * 100) + '%'] },
    tune: { get: () => (st.tracks[st.sel].tune + 12) / 24, set: v => { st.tracks[st.sel].tune = Math.round(v * 24 - 12); }, show: () => ['Высота · ' + R.TRACKS[st.sel].name, (st.tracks[st.sel].tune > 0 ? '+' : '') + st.tracks[st.sel].tune + ' пт'] },
    decay: { get: () => (st.tracks[st.sel].decay - 0.1) / 0.9, set: v => { st.tracks[st.sel].decay = 0.1 + v * 0.9; }, show: () => ['Длина · ' + R.TRACKS[st.sel].name, Math.round(st.tracks[st.sel].decay * 100) + '%'] },
    drive: { get: () => st.drive, set: v => { st.drive = v; }, show: () => ['Драйв барабанов', Math.round(st.drive * 100) + '%'] },
    swing: { get: () => st.swing / 0.5, set: v => { st.swing = v * 0.5; }, show: () => ['Свинг', Math.round(st.swing * 100) + '%'] },
    master: { get: () => st.master, set: v => { st.master = v; }, show: () => ['Общая громкость', Math.round(st.master * 100) + '%'] }
  };
  function drumKnobs() { if (rig) Object.keys(DK).forEach(k => rig.setDrumKnob(k, DK[k].get())); }
  function setDK(id, v) { DK[id].set(Math.max(0, Math.min(1, v))); mix(); rig.setDrumKnob(id, DK[id].get()); save(); lcdPaint(); syncSliders(); }
  function selTrack(i, preview) {
    st.sel = i; if (preview && ctx) { hit(i, ctx.currentTime + 0.005, 1); rig && rig.flashPad(i); }
    paintPads(); drumKnobs(); lcdPaint(); stepPaint(); drawEditor(); save();
  }
  function paintPads() { if (rig) rig.selPad(st.sel, st.tracks.map((t, i) => !audible(i))); }
  function cycleStep(i, k) {
    const row = pat().drums[i]; row[k] = (row[k] + 1) % 3;
    if (row[k] && !playing && ctx) { hit(i, ctx.currentTime + 0.005, row[k]); rig && rig.flashPad(i); }
    save();
  }
  function lcdPaint() {
    if (!rig) return; const t = st.tracks[st.sel], row = pat().drums[st.sel], base = st.page * 16;
    rig.lcd([R.TRACKS[st.sel].name + ' · ' + R.S[t.snd].name, st.bpm + ' BPM  ПАТТЕРН ' + SLOTS[st.cur] + (queued >= 0 ? '›' + SLOTS[queued] : ''), 'VOL ' + Math.round(t.vol * 100) + '  TUNE ' + t.tune + '  LEN ' + Math.round(t.decay * 100), 'ШАГИ ' + (base + 1) + '–' + (base + 16) + (t.mute ? '  MUTE' : '') + (t.solo ? '  SOLO' : '')],
      row.slice(base, base + 16), curPos >= base && curPos < base + 16 ? curPos - base : -1);
  }
  function stepPaint() {
    if (!rig) return; const base = st.page * 16;
    rig.steps(pat().drums[st.sel].slice(base, base + 16), curPos >= base && curPos < base + 16 ? curPos - base : -1);
  }
  function playhead(step) {
    curPos = step; if (!root) return;
    if (step >= 0 && pat().len > 16 && st.follow !== false && (step >> 4) !== st.page) { st.page = step >> 4; drawEditor(); }
    root.querySelectorAll('.ph').forEach(e => e.classList.remove('ph'));
    if (step >= 0 && playPat === st.cur) root.querySelectorAll('[data-k="' + step + '"]').forEach(e => e.classList.add('ph'));
    stepPaint(); lcdPaint();
  }

  /* ---------- нижняя панель ---------- */
  const btn = (r, label, on, v, cls) => '<button class="rb' + (cls ? ' ' + cls : '') + (on ? ' on' : '') + '" data-r="' + r + '"' + (v !== undefined ? ' data-v="' + v + '"' : '') + '>' + label + '</button>';
  const slider = (id, label, val, min, max, step) => '<label class="rsl"><span>' + label + '</span><input type="range" data-s="' + id + '" min="' + (min || 0) + '" max="' + (max === undefined ? 1 : max) + '" step="' + (step || 0.01) + '" value="' + val + '"></label>';
  function pageBar() {
    const p = pat();
    return '<div class="rrow">' + btn('len', p.len + ' шагов') + (p.len > 16 ? btn('page', 'Шаги 1–16', st.page === 0, 0) + btn('page', '17–32', st.page === 1, 1) : '') + '<span class="rgrow"></span>' + btn('clear', 'Очистить') + '</div>';
  }
  function drumEditor() {
    const p = pat(), base = st.page * 16, t = st.tracks[st.sel], tr = R.TRACKS[st.sel];
    return pageBar() +
      '<div class="rgrid">' + R.TRACKS.map((x, i) => '<div class="rline' + (i === st.sel ? ' sel' : '') + (audible(i) ? '' : ' mut') + '"><button class="rname" data-r="track" data-v="' + i + '">' + x.name + '</button>' +
        p.drums[i].slice(base, base + 16).map((v, k) => '<i class="rc v' + v + (k % 4 === 0 ? ' b' : '') + (curPos === base + k ? ' ph' : '') + '" data-t="' + i + '" data-k="' + (base + k) + '"></i>').join('') + '</div>').join('') + '</div>' +
      '<div class="rhint">Тап по клетке: удар → акцент → пусто. Веди пальцем вбок, чтобы нарисовать ряд.</div>' +
      '<div class="rlbl">Звук дорожки «' + tr.name + '»</div><div class="rchips">' + R.list(tr.cat).map(s => btn('snd', s.name, t.snd === s.id, s.id)).join('') + '</div>' +
      slider('vol', 'Громкость', DK.vol.get()) + slider('tune', 'Высота', DK.tune.get(), 0, 1, 1 / 24) + slider('decay', 'Длина', DK.decay.get()) +
      '<div class="rrow">' + btn('mute', 'Mute', t.mute) + btn('solo', 'Solo', t.solo) + btn('row', 'Каждый шаг', false, 1) + btn('row', 'Каждый 2-й', false, 2) + btn('row', 'Каждый 4-й', false, 4) + btn('row', 'Стереть ряд', false, 0) + '</div>' +
      '<div class="rlbl">Киты (меняют все звуки)</div><div class="rchips">' + Object.keys(R.KITS).map(k => btn('kit', k, R.KITS[k].every((s, i) => st.tracks[i].snd === s), k)).join('') + '</div>';
  }
  function roll() {
    const p = pat(), base = st.page * 16, cover = {};
    p.mel.forEach((n, s) => { if (n) for (let k = 0; k < n.len && s + k < p.len; k++) cover[s + k] = { n, head: k === 0, tail: k === n.len - 1 }; });
    let h = '<div class="roll">';
    for (let m = st.low + 24; m >= st.low; m--) {
      const sharp = [1, 3, 6, 8, 10].includes(m % 12);
      h += '<div class="rr' + (sharp ? ' sh' : '') + (m % 12 === 9 ? ' root' : '') + '" data-m="' + m + '"><span>' + A.mname(m) + '</span>';
      for (let k = base; k < base + 16; k++) { const c = cover[k], on = c && c.n.m === m; h += '<i class="nc' + (k % 4 === 0 ? ' b' : '') + (on ? ' on' + (c.head ? ' hd' : '') + (c.tail ? ' tl' : '') : '') + (curPos === k ? ' ph' : '') + '" data-k="' + k + '" data-m="' + m + '"></i>'; }
      h += '</div>';
    }
    return h + '</div>';
  }
  const sgn = n => (n > 0 ? '+' : '') + n;
  const LEARN = {
    juno: [
      ['Путь звука', 'Слева направо: DCO (генератор: импульс, пила, суб, шум) → HPF (срез низов) → VCF (фильтр 24 дБ) → VCA (громкость) → хорус. Огибающая ENV (A-D-S-R) ведёт и фильтр, и громкость. LFO качает высоту, срез фильтра и ширину импульса.'],
      ['Что слушать первым', 'Выбери одну пилу (SAW), открой фильтр и ничего не трогай. Потом двигай по одному движку: FREQ (ярче/глуше), RES (звон на срезе), ENV в секции VCF (срез раскрывается на атаке).'],
      ['Poly 1, Poly 2, Unison', 'POLY 1: 6 голосов, нота берёт следующий по кругу. POLY 2: нота берёт самый низкий свободный голос, поэтому слышно портаменто. Обе кнопки вместе: UNISON, все голоса играют одну ноту.'],
      ['Хорус I и II', 'У Juno-106 хорус это часть звука. Режим I мягче, II быстрее и шире по стерео. Басу хорус обычно выключают.'],
      ['Как сохранить патч', 'Настрой звук, нажми WRITE (лампа мигает), при необходимости выбери банк, потом нажми номер патча. Запись работает, если защита памяти выключена. Дальше патч вызывается кнопками банка и патча.'],
      ['MANUAL и память', 'В режиме MANUAL звук берётся с панели. Вызов патча кнопками заменяет звук на сохранённый. Здесь движки при вызове переезжают на значения патча, чтобы ты видел настройки. На железе они остаются на месте.'],
      ['KEY TRANSPOSE', 'Зажми кнопку и нажми клавишу: она задаёт новую тонику (клавиша C зазвучит как эта нота). Это удобно, чтобы играть тот же рисунок в другой тональности. Сброс: кнопка и клавиша C.'],
      ['Рычаг', 'Влево-вправо: высота (глубина задаётся ползунком DCO) и срез (ползунок VCF). От себя: вибрато от LFO (ползунок LFO). Рычаг сам возвращается в центр.']
    ],
    sh: [
      ['Путь звука', 'VCO (высота и форма) → микшер (SQR, SAW, SUB, NOISE) → VCF (фильтр 24 дБ) → VCA → выход. Огибающая ENV ведёт фильтр и громкость, LFO качает высоту, срез и ширину импульса.'],
      ['GATE и GATE+TRIG', 'GATE+TRIG: огибающая стартует на каждую нажатую клавишу, даже если играешь легато. GATE: при легато огибающая не перезапускается (мягче). LFO: огибающую запускает LFO, пока держишь клавишу (самоиграющая трель).'],
      ['Секвенсор', 'LOAD → играй ноты (каждая это шаг, до 100) → LOAD → PLAY. KEY TRANSPOSE при записи вставляет паузу, зажатый HOLD делает легато. Темп задаёт ползунок LFO/CLK RATE. Остановка: ещё раз PLAY.'],
      ['Арпеджио', 'Держи аккорд и нажми UP, U&D или DOWN: синт сам играет ноты по очереди в такт LFO/CLK RATE. HOLD запоминает аккорд, и пальцы можно убрать.'],
      ['Портаменто', 'AUTO скользит, только если играешь легато. ON всегда скользит. OFF выключено. Время задаёт ручка PORTAMENTO. Во время арпеджио скольжения нет.'],
      ['Фильтр звенит сам', 'Резонанс на максимум, срез низкий, короткая огибающая: фильтр поёт синусом. Так получаются «зап» и бас-бочка. Попробуй рецепты ниже.'],
      ['Рычаг и LFO MOD', 'Влево-вправо: высота (VCO) и срез (VCF). От себя: вибрато и рычание от LFO, глубина задаётся ползунком LFO MOD.'],
      ['TRANSPOSE L/M/H', 'Переключатель сдвигает всё на октаву вниз или вверх. Во время секвенсора он не действует: для этого есть KEY TRANSPOSE.']
    ]
  };
  function synBlock() {
    const kind = st.synth; let h = '';
    if (kind === 'juno') {
      const j = st.juno, v = j.vals, cur = jCur();
      h += '<div class="rlbl">Режим голосов (ASSIGN)</div><div class="rchips">' + btn('asg', 'POLY 1', v.assign === 0, 0) + btn('asg', 'POLY 2', v.assign === 1, 1) + btn('asg', 'UNISON', v.assign === 2, 2) + btn('jporta', 'Portamento', v.portaSw) + btn('hold', 'Педаль hold', hold) + btn('jkt0', 'Транспонир. ' + sgn(v.ktrans), false) + '</div>';
      h += '<div class="rlbl">Память · ' + (j.manual ? 'MANUAL (звук с панели)' : cur + ' · ' + esc(jName(cur))) + '</div>';
      h += '<div class="rchips">' + btn('jgrp', 'Группа A', j.grp === 0, 0) + btn('jgrp', 'Группа B', j.grp === 1, 1) + '</div>';
      h += '<div class="rhint">Банк ' + j.bank + (RS.bankName(j.grp, j.bank) ? ': ' + RS.bankName(j.grp, j.bank) : '') + '</div><div class="rchips">' + [1, 2, 3, 4, 5, 6, 7, 8].map(i => btn('jbank', i, j.bank === i && !j.manual, i, 'n')).join('') + '</div>';
      h += '<div class="rhint">Номер патча (' + (armed ? 'WRITE ждёт: нажми номер' : 'вызвать') + ')</div><div class="rchips">' + [1, 2, 3, 4, 5, 6, 7, 8].map(i => btn('jpat', i, !j.manual && !j.pend && j.pat === i, i, 'n' + (armed ? ' next' : ''))).join('') + '</div>';
      h += '<div class="rchips">' + btn('jmanual', 'MANUAL', j.manual) + btn('jwrite', 'WRITE', armed, undefined, 'red') + btn('jprot', 'Защита записи: ' + (j.prot ? 'ВКЛ' : 'ВЫКЛ'), j.prot) + btn('jtape', 'SAVE', false, 'save') + btn('jtape', 'VERIFY', false, 'verify') + btn('jtape', 'LOAD', false, 'load') + '</div>';
      if (!j.manual && j.mem[cur] && RS.JUNO_PATCHES[cur]) h += '<div class="rchips">' + btn('jfactory', 'Вернуть заводской патч ' + cur, false) + '</div>';
    } else {
      const M = (eng && engKind === 'sh' && eng.meters) || {}, v = st.sh.vals;
      h += '<div class="rlbl">Арпеджио</div><div class="rchips">' + btn('shb', 'UP', M.arp === 1, 'up') + btn('shb', 'U&D', M.arp === 2, 'ud') + btn('shb', 'DOWN', M.arp === 3, 'down') + btn('shb', 'HOLD', M.hold, 'hold') + btn('shb', 'KEY TRANSP.', M.kt || ktLatch, 'kt') + '</div>';
      h += '<div class="rlbl">Секвенсор SH-101 · шагов ' + (M.seqLen || 0) + '/100' + (M.load ? ' · ЗАПИСЬ' : M.seqMode === 2 ? ' · ИГРАЕТ' : '') + '</div><div class="rchips">' + btn('shb', 'LOAD', M.load, 'load') + btn('shb', 'PLAY', M.seqMode === 2, 'play') + btn('shrest', 'REST (пауза)', false) + btn('shleg', 'LEGATO', shLeg) + '</div>';
      h += '<div class="rhint">Запись: LOAD, играй ноты, снова LOAD, затем PLAY. Пауза и легато в записи: REST и LEGATO (или KEY TRANSPOSE и HOLD на панели).</div>';
      h += '<div class="rchips">' + btn('shsync', 'Темп арпы и секвенсора от драм-машины', st.sh.sync) + btn('shb', 'POWER', v.power, 'power') + '</div>';
    }
    h += '<div class="rlbl">Рецепты звука</div><div class="rchips">' + RS.RECIPES[kind].map(r => btn('synrec', esc(r.t), false, r.id)).join('') + '</div>';
    h += '<div class="rrow">' + btn('learn', st.learn ? 'Скрыть шпаргалку' : 'Шпаргалка: как это работает на железе', st.learn) + '</div>';
    if (st.learn) h += LEARN[kind].map(x => '<div class="learn"><b>' + esc(x[0]) + '</b><span>' + esc(x[1]) + '</span></div>').join('');
    return h;
  }
  function drawSynBlock() { const e = root && root.querySelector('.synblk'); if (e && st.tab === 'synth' && st.synth !== 'k2') e.innerHTML = synBlock(); }
  function synthEditor() {
    const p = pat(), base = st.page * 16, k2m = st.synth === 'k2';
    return '<div class="seg synsel">' + SYNS.map(x => btn('synth', x[1], st.synth === x[0], x[0])).join('') + '</div>' + lsnBar() +
      '<div class="rrow">' + btn('rec', '● Запись', rec, undefined, 'red') + (st.synth === 'sh' ? '' : btn('hold', k2m ? 'Держать' : 'Педаль', hold)) + btn('oct', 'Окт −', false, -12) + btn('oct', 'Окт +', false, 12) + btn('panic', '■ Тишина') + '</div>' + pageBar() +
      '<div class="rollwrap">' + roll() + '</div>' +
      '<div class="slides"><span>СЛАЙД</span>' + p.slide.slice(base, base + 16).map((v, k) => '<i class="' + (v ? 'on' : '') + '" data-sl="' + (base + k) + '"></i>').join('') + '</div>' +
      '<div class="rhint">Тап — нота, тап по ноте — убрать, веди вправо — длиннее. Запись: играй на 3D-клавишах.</div>' +
      slider('synthVol', 'Громкость синта', st.synthVol) + slider('gate', 'Длина нот', st.gate, 0.15, 1) + slider('delay', 'Дилей', st.delay, 0, 0.7) +
      (k2m ?
        '<div class="rlbl">Звук синта (патч)</div><div class="rchips">' + [['bass', 'Тёмный бас'], ['acid', 'Ацид'], ['pulse', 'Импульс'], ['lead', 'Лид']].map(x => btn('patch', x[1], false, x[0])).join('') +
        D.RECIPES.filter(r => ['vib', 'wow', 'pwm', 'tremolo', 'random', 'ring', 'sync', 'laser', 'drone', 'init'].includes(r.id)).map(r => btn('recipe', esc(r.t.replace(/ \(.*\)/, '')), false, r.id)).join('') + '</div>' +
        '<div class="rlbl">Кабели (' + k2.cables.length + ')</div><div class="rchips">' + (k2.cables.length ? k2.cables.map((c, i) => btn('uncable', esc(D.jack(c.from).ru.replace(/ \(.*\)/, '')) + ' → ' + esc(D.jack(c.to).ru.replace(/ \(.*\)/, '')) + ' ✕', false, i)).join('') : '<span class="rhint">В 3D коснись гнезда-выхода, потом входа.</span>') + '</div>'
        : '<div class="synblk">' + synBlock() + '</div>');
  }
  function allEditor() {
    return '<div class="rlbl">Стиль: ритм + мелодия + звук в паттерн ' + SLOTS[st.cur] + '</div><div class="rchips">' + R.PRESETS.map((p, i) => btn('preset', p.name + ' · ' + p.bpm, false, i)).join('') + '</div>' +
      slider('drumVol', 'Барабаны', st.drumVol) + slider('synthVol', 'Синт', st.synthVol) + slider('master', 'Общая', st.master) + slider('swing', 'Свинг', st.swing, 0, 0.5) + slider('delay', 'Дилей синта', st.delay, 0, 0.7) + slider('drive', 'Драйв ударных', st.drive) +
      '<div class="rrow">' + btn('copy', 'Копировать ' + SLOTS[st.cur] + ' в следующий') + btn('clearall', 'Очистить ' + SLOTS[st.cur]) + '</div>' +
      '<div class="rlbl">Вид</div><div class="rrow">' + btn('bg', 'Фон') + btn('knobs', 'Ручки') + '</div>' +
      '<div class="rhint">Один палец по пустому месту крутит сцену, два пальца — приблизить и сдвинуть. Ручки тяни вверх-вниз, двойной тап — сброс.</div>';
  }
  let rollTop = null;
  function drawEditor() {
    const e = root && root.querySelector('.rig-ed'); if (!e) return;
    const w = e.querySelector('.rollwrap'); if (w) rollTop = w.scrollTop;
    const top = e.scrollTop;
    e.innerHTML = st.tab === 'drum' ? drumEditor() : st.tab === 'synth' ? synthEditor() : allEditor();
    e.scrollTop = top;
    const nw = e.querySelector('.rollwrap'); if (nw) { if (rollTop === null) { const first = pat().mel.find(n => n); rollTop = Math.max(0, (st.low + 24 - (first ? first.m : st.low + 9)) * 24 - 80); } nw.scrollTop = rollTop; }
  }
  function syncSliders() { if (!root) return; root.querySelectorAll('input[data-s]').forEach(i => { const k = i.dataset.s; if (DK[k]) i.value = DK[k].get(); else if (k in st) i.value = st[k]; }); }

  function paintTransport() {
    if (!root) return;
    const b = root.querySelector('[data-r="play"]'); if (b) { b.textContent = playing ? '■' : '▶'; b.classList.toggle('on', playing); }
    root.querySelector('.rbpm b').textContent = st.bpm;
    root.querySelectorAll('[data-r="slot"]').forEach(x => { const v = +x.dataset.v; x.classList.toggle('on', v === st.cur); x.classList.toggle('next', v === queued); });
    if (rig) rig.playing(playing);
  }
  function drawChips() {
    const e = root.querySelector('.rig-views'), L = st.tab === 'synth' && st.synth !== 'k2' ? VIEWCHIPS[st.synth] : VIEWCHIPS[st.tab];
    e.innerHTML = L.map(v => btn('view', v[1], v[0] === curView, v[0])).join('') + (st.tab !== 'all' ? btn('orbit', '⟲ 3D', orbit) : '');
  }
  let curView = 'all', orbit = false;
  function goView(v) { curView = v; if (rig) rig.view(v); drawChips(); }
  const defView = portrait => st.synth === 'juno' ? (portrait ? 'jdco' : 'jall') : st.synth === 'sh' ? (portrait ? 'svco' : 'sall') : (portrait ? 'vco' : 'synth');
  function paintSynth() { const b = root && root.querySelector('[data-r="synthcycle"]'); if (b) b.textContent = SYNS.find(x => x[0] === st.synth)[1]; }
  async function switchSynth(kind) {
    if(exercise!==null && kind!=='k2'){UI.toast('Сначала выйди из задания');return}
    if (!SYNS.some(x => x[0] === kind) || (kind === st.synth && eng && engKind === kind)) return;
    if (lsn) lsnExit(false, true);
    panic(); finishRec(); armed = false; midiMode = false; lastDisp = ''; lastSig = '';
    st.synth = kind; if (rig) { rig.setKind(kind); if (kind === 'k2') allSynth(); else allPanel(); }
    paintSynth(); if (st.tab === 'synth') goView(defView(window.innerHeight > window.innerWidth)); else drawChips();
    drawEditor(); save();
    const nm = SYNS.find(x => x[0] === kind)[1];
    tip(nm, '', kind === 'k2' ? 'Полумодульный синт: звук собирается кабелями.' : kind === 'juno' ? 'Полифонический синт на 6 голосов с памятью патчей и хорусом.' : 'Монофонический синт с секвенсором, арпеджио и hold.', 3000);
    await startSynth(kind); if (kind !== 'k2') allPanel();
  }
  function setTab(t) {
    if (lsn) { if (t === 'synth') { lsnShow(true); return; } lsnExit(false, true); }
    st.tab = t; root.dataset.tab = t;
    root.querySelectorAll('[data-r="tab"]').forEach(x => x.classList.toggle('on', x.dataset.v === t));
    const portrait = window.innerHeight > window.innerWidth;
    goView(t === 'all' ? 'all' : t === 'drum' ? 'drum' : defView(portrait));
    drawEditor(); save();
  }
  function drawAll() { paintPads(); drumKnobs(); drawEditor(); paintTransport(); stepPaint(); lcdPaint(); }

  /* ---------- уроки: пошаговые задания на панелях JUNO-106 и SH-101 ---------- */
  const lsnList = kind => (window.RigLessons && window.RigLessons[kind]) || [];
  function lsnDef() { const L = lsn && lsnList(lsn.kind)[lsn.li]; return L ? { L, s: L.steps[lsn.si] } : null; }
  const lsnNote = () => { const d = lsnDef(); return (d && (d.s.note || d.L.note)) || 48; };
  function lsnSnapTake() {                       // что вернуть после урока: звук панели, выбор и записи памяти JUNO
    const kind = st.synth, o = { kind, vals: Object.assign({}, st[kind].vals) };
    if (kind === 'juno') { const j = st.juno; o.j = { grp: j.grp, bank: j.bank, pat: j.pat, manual: j.manual, pend: j.pend, from: j.from, prot: j.prot, panel: j.panel ? Object.assign({}, j.panel) : null, mem: JSON.parse(JSON.stringify(j.mem || {})) }; }
    return o;
  }
  function snapApply(d, o) {
    if (!o || !d[o.kind]) return;
    d[o.kind].vals = Object.assign({}, RS.DEF[o.kind], o.vals);
    if (o.kind === 'juno' && o.j) { const j = d.juno; ['grp', 'bank', 'pat', 'manual', 'pend', 'prot'].forEach(k => { j[k] = o.j[k]; }); j.from = o.j.from; j.panel = o.j.panel ? Object.assign({}, o.j.panel) : null; j.mem = JSON.parse(JSON.stringify(o.j.mem || {})); }
  }
  function lsnBar() {
    const kind = st.synth, L = lsnList(kind); if (kind === 'k2' || !L.length) return '';
    const first = L.findIndex((l, i) => !st.ldone[kind + i]);
    return '<div class="rlbl">Уроки: шаг за шагом на панели</div><div class="rchips lsn-bar">' + L.map((l, i) => btn('lsnopen', (st.ldone[kind + i] ? '✓ ' : '') + (i + 1) + '. ' + esc(l.t), false, i, i === first ? 'next' : '')).join('') + '</div>';
  }
  function lsnCtx() {
    const j = st.juno, M = (eng && engKind === 'sh' && eng.meters) || {};
    return { played: lsn.played, wrote: lsn.wrote, fact: lsn.fact, armed, M, j, cur: lsn.kind === 'juno' && !j.manual && !j.pend ? jCur() : '', manual: j.manual };
  }
  function lsnEval() { const d = lsnDef(); if (!d) return false; if (!d.s.ok) return true; try { return !!d.s.ok(st[lsn.kind].vals, lsnCtx()); } catch (e) { return false; } }
  function lsnPhase() {                          // фаза шага: камера и подсветка переезжают следом за тем, что уже сделано
    const d = lsnDef(); if (!d || !d.s.ph) return 0; const v = st[lsn.kind].vals, c = lsnCtx(); let k = 0;
    for (let i = 1; i < d.s.ph.length; i++) { try { if (d.s.ph[i].when(v, c)) k = i; } catch (e) { } }
    return k;
  }
  function lsnShow(withView) {
    const d = lsnDef(); if (!d || !rig) return; const s = d.s, p = s.ph && s.ph[lsn.phase] ? s.ph[lsn.phase] : s;
    if (withView !== false) goView(p.view || s.view);
    const f = p.focus || s.focus || [];
    if (lsn.ok || !f.length) rig.focus(null); else rig.focus(lsn.kind, f, 90000);
  }
  function shIdle() {                            // SH-101: выключить арпеджио, HOLD и секвенсор, стереть запись, сбросить KEY TRANSPOSE
    if (!eng || engKind !== 'sh') return;
    const M = eng.meters || {}, press = b => { eng.btn(b, 1); eng.btn(b, 0); };
    if (M.load) press('load');
    if (M.seqMode === 2) press('play');
    if (M.arp) press(['', 'up', 'ud', 'down'][M.arp]);
    if (M.hold) press('hold');
    if ((M.seqLen || 0) > 0) { press('load'); press('load'); }
    if (M.ktrans) { eng.btn('kt', 1); eng.on(60); eng.off(60); eng.btn('kt', 0); }
  }
  function lsnDrone(on) {                        // «♪ Держать»: нота тянется, пока крутишь движки
    if (!eng || !lsn) return;
    if (lsn.drone != null) { eng.off(lsn.drone); lsn.drone = null; }
    if (on) { const m = lsnNote(); eng.on(m); lsn.drone = m; lsn.played = true; }
  }
  function lsnTone() {                           // «♪ Нота»: короткая нота
    if (!eng || !lsn) return; lsn.played = true;
    if (lsn.drone != null) { const m = lsn.drone; eng.off(m); setTimeout(() => { if (eng && lsn && lsn.drone === m) eng.on(m); }, 45); return; }
    const m = lsnNote(); clearTimeout(audT); eng.off(m);
    audT = setTimeout(() => { if (!eng) return; eng.on(m); audT = setTimeout(() => { if (eng) eng.off(m); }, 900); }, 40);
  }
  function lsnSeq(play) {                        // SH-101: записать четыре ноты в секвенсор (и запустить)
    if (!eng || engKind !== 'sh' || !lsn || lsn.busy) return;
    const M = eng.meters || {}, notes = [48, 52, 55, 60], press = b => { eng.btn(b, 1); eng.btn(b, 0); };
    if (play && (M.seqLen || 0) >= 3 && !M.load) { press('play'); setTimeout(drawSynBlock, 90); return; }
    lsn.busy = true;
    if (M.arp) press(['', 'up', 'ud', 'down'][M.arp]);
    if (M.load) press('load');
    press('load');
    notes.forEach((m, i) => setTimeout(() => { if (!eng) return; eng.on(m); setTimeout(() => { if (eng) eng.off(m); }, 130); }, 150 + i * 260));
    setTimeout(() => {
      if (!eng) { if (lsn) lsn.busy = false; return; }
      press('load');
      if (play) setTimeout(() => { if (eng) press('play'); if (lsn) lsn.busy = false; }, 160); else if (lsn) lsn.busy = false;
    }, 150 + notes.length * 260 + 80);
  }
  const LCMD = {
    play: () => lsnTone(),
    patch: a => { const g = 'AB'.indexOf(a[0]), b = +a[1], n = +a[2]; if (g < 0 || !b || !n) return; midiMode = false; armed = false; jRecall(g, b, n); save(); paintLeds(); },
    btn: a => { panelButton(a, 1); panelButton(a, 0); },
    seq: () => lsnSeq(false),
    seqplay: () => lsnSeq(true),
    write: a => { if (!armed) jButton('write', 1); jButton('pat' + (a || 8), 1); },
    factory: () => H.jfactory()
  };
  function lsnApply(sv) {                        // «Сделать за меня»: значения панели, команда «$…» или список
    if (sv === undefined || sv === null) return;
    if (Array.isArray(sv)) { sv.forEach(lsnApply); return; }
    if (typeof sv === 'string') { if (sv[0] !== '$') return; const i = sv.indexOf(':'), cmd = i < 0 ? sv.slice(1) : sv.slice(1, i), a = i < 0 ? '' : sv.slice(i + 1); if (LCMD[cmd]) LCMD[cmd](a); return; }
    let first = null;
    Object.keys(sv).forEach(id => { if (id === 'assign') { setX('assign', sv[id]); paintLeds(); } else setP(id, sv[id]); if (!first && RS.CTL[lsn.kind][id]) first = id; });
    if (first) tip(RS.CTL[lsn.kind][first].ru, fmtP(first), 'Сделал за тебя. Подвигай движок сам и послушай разницу.', 2600);
  }
  function lsnDraw() {
    const e = root && root.querySelector('.rig-lsn'); if (!e) return;
    if (!lsn) { e.innerHTML = ''; return; }
    const d = lsnDef(); if (!d) return; const L = d.L, s = d.s, n = L.steps.length, top = e.scrollTop;
    if (lsn.done) {
      const nx = lsnList(lsn.kind)[lsn.li + 1];
      e.innerHTML = '<div class="lsn done"><div class="lsn-h"><b>Урок ' + (lsn.li + 1) + ' пройден ✓</b><button class="rb sq" data-r="lsnexit" aria-label="Закрыть урок">✕</button></div>' +
        '<div class="lsn-t">' + esc(L.t) + '</div><div class="lsn-x">' + esc(L.end) + '</div>' +
        '<div class="lsn-a">' + (nx ? btn('lsnopen', 'Дальше: ' + esc(nx.t) + ' ▶', false, lsn.li + 1, 'lgo ready') : '') + btn('lsnexit', 'Вернуть мой звук') + btn('lsnexit', 'Оставить этот звук', false, 'keep') + '</div></div>';
      e.scrollTop = 0; return;
    }
    const can = lsn.ok || lsn.passed[lsn.si];
    e.innerHTML = '<div class="lsn">' +
      '<div class="lsn-h"><b>' + (lsn.li + 1) + '. ' + esc(L.t) + '</b><span>шаг ' + (lsn.si + 1) + '/' + n + '</span><button class="rb sq" data-r="lsnexit" aria-label="Выйти из урока">✕</button></div>' +
      '<div class="lsn-t">' + esc(s.t) + '</div><div class="lsn-x">' + esc(s.x) + '</div>' +
      (s.ok ? '<div class="lsn-g' + (lsn.ok ? ' ok' : '') + '"><i>' + (lsn.ok ? '✓' : '○') + '</i><span>' + esc(s.g) + (lsn.ok ? ' — готово!' : '') + '</span></div>' : '') +
      '<div class="lsn-n">' +
      '<button class="rb sq" data-r="lsnprev"' + (lsn.si ? '' : ' disabled') + ' aria-label="Назад">‹</button>' +
      '<button class="rb lgo' + (can ? ' ready' : '') + '" data-r="lsnnext"' + (can ? '' : ' disabled') + '>' + (lsn.si === n - 1 ? 'Завершить' : 'Дальше') + ' ▶</button></div>' +
      '<div class="lsn-a">' + btn('lsnshow', 'Где это?') + btn('lsnplay', '♪ Нота') + btn('lsndrone', '♪ Держать', lsn.drone != null) +
      (s.ok && !lsn.ok ? btn('lsnhelp', 'Сделать за меня') : '') +
      (s.acts || []).map(a => btn(a[0], esc(a[1]))).join('') + '</div></div>';
    e.scrollTop = top;
  }
  function lsnEnter() {
    const d = lsnDef(), s = d.s, kind = lsn.kind;
    lsn.played = false; lsn.wrote = false; lsn.fact = false; lsn.phase = 0; lsn.busy = false;
    if (s.idle && kind === 'sh') shIdle();
    if (s.reset) loadVals(kind, Object.assign({}, RS.DEF[kind], s.reset === true ? {} : s.reset)); else if (s.set) loadVals(kind, s.set);
    if (kind === 'juno' && s.j) { Object.assign(st.juno, s.j); lastDisp = ''; paintLeds(); }
    lsn.gain = s.gain || d.L.gain || 1; mix();
    if (lsn.drone != null && lsn.drone !== lsnNote()) lsnDrone(true);
    lsn.ok = lsnEval(); lsn.phase = lsnPhase();
    lsnShow(true); lsnDraw(); save();
  }
  function lsnOpen(li) {
    const kind = st.synth; li = +li; if (kind === 'k2' || !lsnList(kind)[li] || !root) return;
    if (lsn && lsn.kind !== kind) lsnExit(false, true);
    const first = !lsn, snap = lsn ? lsn.snap : lsnSnapTake();
    if (playing) stopSeq();
    if (lsn) lsnDrone(false);
    if (first) {
      panic(); finishRec(); armed = false; midiMode = false; ktHold = false; ktLatch = false;
      if (kind === 'juno') { const j = st.juno; j.manual = 1; j.pend = 0; j.grp = 0; j.bank = 1; j.pat = 1; j.vals.ktrans = 0; }
      if (kind === 'sh') shIdle();
    }
    st.lsnSnap = snap;
    lsn = { kind, li, si: 0, ok: false, played: false, wrote: false, fact: false, passed: {}, snap, drone: null, done: false, phase: 0, gain: 1, busy: false };
    st.collapsed = false; root.classList.remove('wide'); root.classList.add('lsn-on');
    lsnEnter();
  }
  function lsnFinish() {
    lsn.done = true; st.ldone[lsn.kind + lsn.li] = 1; if (rig) rig.focus(null); lsnDrone(false);
    if (lsn.kind === 'sh') shIdle();
    lsnDraw(); tip('Урок пройден ✓', '', lsnList(lsn.kind)[lsn.li].t, 2400); save();
  }
  function lsnExit(keep, quiet) {
    if (!lsn) return; const l = lsn, kind = l.kind;
    if (rig) rig.focus(null);
    lsnDrone(false); if (kind === 'sh') shIdle();
    lsn = null; delete st.lsnSnap;
    if (!keep) snapApply(st, l.snap);
    mix();
    if (root) { root.classList.remove('lsn-on'); const e = root.querySelector('.rig-lsn'); if (e) e.innerHTML = ''; }
    if (!keep) { if (eng && engKind === kind) eng.params(Object.assign({}, st[kind].vals)); allPanel(); }
    if (!quiet) { drawEditor(); goView(defView(window.innerHeight > window.innerWidth)); tip(keep ? 'Звук урока оставлен' : 'Урок закрыт', '', keep ? 'На панели осталось то, что получилось в уроке.' : 'Твой прежний звук и память патчей вернулись на место.', 3200); }
    save();
  }
  function lsnPoll() {
    if (!lsn || lsn.done) return;
    const ok = lsnEval(), k = lsnPhase(), phaseCh = k !== lsn.phase, okCh = ok !== lsn.ok;
    if (!phaseCh && !okCh) return;
    lsn.phase = k; lsn.ok = ok; if (ok) lsn.passed[lsn.si] = true;
    if (okCh) lsnDraw();
    lsnShow(phaseCh);
  }

  /* ---------- нажатия в HTML ---------- */
  const H = {
    play: () => playing ? stopSeq() : start(),
    tab: v => setTab(v),
    synth: v => switchSynth(v),
    synthcycle: () => { const i = SYNS.findIndex(x => x[0] === st.synth); switchSynth(SYNS[(i + 1) % SYNS.length][0]); },
    asg: v => { setX('assign', +v); const t = ['POLY 1 · обычная игра', 'POLY 2 · для скольжения', 'UNISON'][+v]; tip(t, '', +v === 2 ? 'Все 6 голосов играют одну ноту: звук толще.' : BTIP.juno[+v ? 'poly2' : 'poly1'][1], 3500); paintLeds(); drawSynBlock(); },
    jporta: () => { setP('portaSw', st.juno.vals.portaSw ? 0 : 1); tip('PORTAMENTO', st.juno.vals.portaSw ? 'ВКЛ' : 'ВЫКЛ', RS.CTL.juno.portaSw.tip); drawSynBlock(); },
    jkt0: () => { setX('ktrans', 0); paintLeds(); drawSynBlock(); tip('KEY TRANSPOSE', '0', 'Транспонирование сброшено.'); },
    jgrp: v => { st.juno.grp = +v; st.juno.pend = 1; midiMode = false; save(); paintLeds(); drawSynBlock(); },
    jbank: v => { st.juno.bank = +v; st.juno.pend = 1; save(); paintLeds(); drawSynBlock(); },
    jpat: v => { jButton('pat' + v, 1); },
    jmanual: () => { armed = false; jManual(); paintLeds(); drawSynBlock(); },
    jwrite: () => { jButton('write', 1); },
    jprot: () => { st.juno.prot = st.juno.prot ? 0 : 1; tip('Защита записи', st.juno.prot ? 'ВКЛ' : 'ВЫКЛ', st.juno.prot ? 'Запись патчей заблокирована (Memory Protect включён).' : 'Запись патчей разрешена.'); drawSynBlock(); },
    jtape: v => jTape(v),
    jfactory: () => { const j = st.juno, k = jCur(); if (j.prot) { flash.prt = Date.now() + 1100; tip('Защита записи', 'ВКЛ', 'Сначала выключи защиту записи, потом можно вернуть заводской патч.', 3200); return; } if (!j.mem[k] || !RS.JUNO_PATCHES[k]) return; delete j.mem[k]; if (lsn) lsn.fact = true; if (!j.manual) loadVals('juno', jPatch(k)); tip(k + ' · ' + jName(k), 'заводской', 'Твоя запись стёрта, в ячейке снова заводской патч.', 3200); save(); paintLeds(); drawSynBlock(); },
    shb: v => { panelButton(v, 1); panelButton(v, 0); },
    shrest: () => { const M = eng && eng.meters || {}; if (!M.load) { tip('REST', '', 'Пауза вставляется только в режиме LOAD (запись секвенсора).'); return; } eng.btn('kt', 1); eng.btn('kt', 0); setTimeout(drawSynBlock, 90); },
    shleg: () => { const M = eng && eng.meters || {}; if (!M.load) { tip('LEGATO', '', 'Легато задаётся только при записи секвенсора (LOAD).'); return; } shLeg = !shLeg; eng.btn('hold', shLeg ? 1 : 0); drawSynBlock(); },
    shsync: () => { st.sh.sync = st.sh.sync ? 0 : 1; if (eng && engKind === 'sh') eng.param('extClk', st.sh.sync && playing ? 1 : 0); tip('Темп от драм-машины', st.sh.sync ? 'ВКЛ' : 'ВЫКЛ', st.sh.sync ? 'Арпеджио и секвенсор SH-101 шагают в такт общему секвенсору (16-е доли), когда он играет.' : 'Темп арпеджио и секвенсора задаёт ползунок LFO/CLK RATE.', 3800); drawSynBlock(); },
    synrec: v => { const r = RS.RECIPES[st.synth].find(x => x.id === v); if (!r) return; loadVals(st.synth, Object.assign({}, RS.DEF[st.synth], r.set)); tip(r.t, '', r.why, 5200); audition(r.note); paintLeds(); drawSynBlock(); },
    learn: () => { st.learn = !st.learn; drawSynBlock(); },
    lsnopen: v => lsnOpen(v),
    lsnexit: v => lsnExit(v === 'keep'),
    lsnprev: () => { if (!lsn || lsn.done || lsn.si === 0) return; lsn.si--; lsnEnter(); },
    lsnnext: () => {
      const d = lsnDef(); if (!d || lsn.done) return;
      if (!(lsn.ok || lsn.passed[lsn.si])) { tip('Сначала задача', '', 'Выполни задание шага или нажми «Сделать за меня», потом можно дальше.', 2600); return; }
      lsn.passed[lsn.si] = true; if (lsn.si >= d.L.steps.length - 1) lsnFinish(); else { lsn.si++; lsnEnter(); }
    },
    lsnshow: () => { if (lsn && !lsn.done) lsnShow(true); },
    lsnplay: () => { if (lsn && !lsn.done) lsnTone(); },
    lsndrone: () => { if (lsn && !lsn.done) { lsnDrone(lsn.drone == null); lsnDraw(); } },
    lsnhelp: () => { const d = lsnDef(); if (!d || lsn.done || lsn.ok || lsn.busy) return; lsnApply(d.s.solve); setTimeout(lsnPoll, 120); },
    bpm: v => { st.bpm = Math.max(60, Math.min(190, st.bpm + (+v))); mix(); paintTransport(); lcdPaint(); },
    slot: v => { v = +v; if (playing && v !== playPat) { queued = v; st.follow = true; tip('Паттерн ' + SLOTS[v], '', 'Включится с начала следующего круга'); paintTransport(); lcdPaint(); } else { queued = -1; st.cur = v; st.page = 0; drawAll(); } },
    wide: () => { if (lsn) return; st.collapsed = !st.collapsed; root.classList.toggle('wide', st.collapsed); },
    view: v => goView(v),
    orbit: () => { orbit = !orbit; rig && rig.setOrbit(orbit); drawChips(); tip(orbit ? 'Палец крутит сцену' : 'Палец двигает по панели'); },
    len: () => { const p = pat(); if (p.len === 16) { p.len = 32; if (!p.mel.slice(16).some(n => n) && !p.drums.some(r => r.slice(16).some(v => v))) { p.drums.forEach(r => { for (let i = 0; i < 16; i++) r[16 + i] = r[i]; }); for (let i = 0; i < 16; i++) { p.mel[16 + i] = p.mel[i] ? Object.assign({}, p.mel[i]) : null; p.slide[16 + i] = p.slide[i]; } } } else { p.len = 16; st.page = 0; } st.cursor = 0; drawAll(); },
    page: v => { st.page = +v; st.follow = !playing; cursor = st.page * 16; drawAll(); },
    clear: () => { const p = pat(); if (st.tab === 'synth') { p.mel.fill(null); p.slide.fill(0); if (eng && playing) eng.clear(), eng.off(); } else p.drums.forEach(r => r.fill(0)); drawAll(); },
    clearall: () => { st.pats[st.cur] = emptyPat(); st.page = 0; if (eng) { eng.clear(); eng.off(); } drawAll(); },
    copy: () => { const n = (st.cur + 1) % 4; st.pats[n] = JSON.parse(JSON.stringify(pat())); st.cur = n; drawAll(); tip('Копия в паттерне ' + SLOTS[n]); },
    track: v => selTrack(+v, true),
    snd: v => { st.tracks[st.sel].snd = v; if (ctx) { hit(st.sel, ctx.currentTime + 0.005, 1); rig && rig.flashPad(st.sel); } lcdPaint(); drawEditor(); },
    mute: () => { const t = st.tracks[st.sel]; t.mute = t.mute ? 0 : 1; paintPads(); lcdPaint(); drawEditor(); },
    solo: () => { const t = st.tracks[st.sel]; t.solo = t.solo ? 0 : 1; paintPads(); lcdPaint(); drawEditor(); },
    row: v => { const n = +v, r = pat().drums[st.sel]; for (let i = 0; i < 32; i++) r[i] = n && i % n === 0 ? 1 : 0; drawAll(); },
    kit: v => { R.KITS[v].forEach((s, i) => { st.tracks[i].snd = s; }); if (!playing && ctx) { const t = ctx.currentTime; [0, 1, 3].forEach((i, k) => hit(i, t + 0.02 + k * 0.14, 1)); } lcdPaint(); drawEditor(); },
    rec: () => { rec = !rec; cursor = st.page * 16; if (!rec) finishRec(); drawEditor(); if (rec) tip('Запись мелодии', '', playing ? 'Играй на клавишах — ноты лягут под курсор' : 'Каждое нажатие пишет ноту в следующий шаг', 3500); if (rec && !window.matchMedia('(orientation: landscape)').matches) goView('keys'); },
    hold: () => { hold = !hold; if (engKind === 'juno') { if (eng) eng.pedal(hold); drawSynBlock(); drawEditor(); return; } if (eng) { if (hold) { eng.clear(); eng.on(holdNote); showKey(holdNote, true); } else { showKey(holdNote, false); if (!held.size) eng.off(); } } drawEditor(); },
    oct: v => { const low = Math.max(24, Math.min(60, st.low + (+v))); if (low === st.low) return; panic(); for (let m = 0; m < 128; m++) showKey(m, false); st.low = low; rollTop = null; drawEditor(); tip('Клавиши', A.mname(st.low) + ' – ' + A.mname(st.low + 24)); },
    panic: () => { if (playing) stopSeq(); panic(); for (let m = 0; m < 128; m++) showKey(m, false); drawEditor(); },
    xlisten: () => audition(48),
    patch: v => { applyPatch(R.PATCH[v]); audition(); },
    recipe: v => { const r = D.RECIPES.find(x => x.id === v); applyPatch(r.set, r.cables); tip(r.t, '', r.why, 4500); audition(r.note); },
    uncable: v => removeCable(+v),
    preset: v => {
      const p = R.PRESETS[+v]; st.pats[st.cur] = fromPreset(p); st.bpm = p.bpm; st.page = 0; rollTop = null;
      R.KITS[p.kit].forEach((s, i) => { st.tracks[i].snd = s; });
      if (eng) { eng.clear(); engKind === 'k2' ? eng.off() : eng.allOff(); } if (engKind === 'k2') applyPatch(R.PATCH[p.patch]); mix(); drawAll(); if (!playing) start(); tip(p.name, p.bpm + ' BPM');
    },
    bg: () => { st.bg = (st.bg + 1) % BG.length; root.dataset.bg = BG[st.bg]; },
    knobs: () => { st.knob = (st.knob + 1) % 3; rig && rig.setKnobStyle(st.knob); }
  };
  let audT = 0;
  function audition(note) {
    if (!eng || playing || held.size || hold) return; const m = note || holdNote;
    if (engKind !== 'k2') {
      const M = eng.meters || {}; if (M.arp || M.seqMode) return;
      clearTimeout(audT); eng.off(m); audT = setTimeout(() => { if (!eng) return; eng.on(m); audT = setTimeout(() => { if (eng) eng.off(m); }, 900); }, 40); return;
    }
    clearTimeout(audT); eng.clear(); eng.off(); audT = setTimeout(() => { if (!eng) return; eng.on(m); audT = setTimeout(() => { if (eng && !held.size && !hold) eng.off(); }, 900); }, 30);
  }

  /* рисование клеток пальцем */
  let paint = null;
  function edDown(e) {
    const c = e.target.closest('.rc');
    if (c) {
      e.preventDefault(); const t = +c.dataset.t, k = +c.dataset.k;
      cycleStep(t, k); const v = pat().drums[t][k]; c.className = c.className.replace(/v\d/, 'v' + v); paint = { kind: 'drum', t, v, pid: e.pointerId };
      if (st.sel !== t) { st.sel = t; paintPads(); drumKnobs(); setTimeout(drawEditor, 0); }
      stepPaint(); lcdPaint(); return;
    }
    const n = e.target.closest('.nc');
    if (n) { paint = { kind: 'note', k: +n.dataset.k, m: +n.dataset.m, x: e.clientX, y: e.clientY, pid: e.pointerId, long: false, w: n.getBoundingClientRect().width + 1 }; return; }
    const sl = e.target.closest('[data-sl]');
    if (sl) { const k = +sl.dataset.sl, p = pat(); p.slide[k] = p.slide[k] ? 0 : 1; sl.classList.toggle('on', !!p.slide[k]); save(); }
  }
  function noteAt(k) { const p = pat(); for (let s = k; s >= 0; s--) { const n = p.mel[s]; if (n) return s + n.len > k ? s : -1; } return -1; }
  function putNote(k, m, len) {
    const p = pat(), h = noteAt(k); if (h >= 0 && h < k) p.mel[h].len = k - h;
    len = Math.max(1, Math.min(p.len - k, len)); p.mel[k] = { m, len }; for (let i = 1; i < len; i++) p.mel[k + i] = null;
  }
  function paintRoll() { const w = root.querySelector('.rollwrap'); if (!w) return; const top = w.scrollTop; w.innerHTML = roll(); w.scrollTop = top; }
  function edMove(e) {
    if (!paint || e.pointerId !== paint.pid) return;
    if (paint.kind === 'drum') {
      const el = document.elementFromPoint(e.clientX, e.clientY), c = el && el.closest && el.closest('.rc');
      if (c && +c.dataset.t === paint.t) { pat().drums[paint.t][+c.dataset.k] = paint.v; c.className = c.className.replace(/v\d/, 'v' + paint.v); stepPaint(); lcdPaint(); save(); }
    } else {
      const dx = e.clientX - paint.x;
      if (paint.long || (dx > 10 && Math.abs(e.clientY - paint.y) < 24)) { paint.long = true; putNote(paint.k, paint.m, 1 + Math.round(dx / paint.w)); paintRoll(); save(); }
    }
  }
  function edUp(e) {
    if (!paint || e.pointerId !== paint.pid) return; const d = paint; paint = null;
    if (d.kind === 'note' && !d.long && e.type === 'pointerup' && Math.hypot(e.clientX - d.x, e.clientY - d.y) < 10) {
      const p = pat(), h = noteAt(d.k);
      if (h >= 0 && p.mel[h].m === d.m) p.mel[h] = null;
      else { putNote(d.k, d.m, 1); if (!playing && eng && !hold) { eng.on(d.m); setTimeout(() => { if (eng && !held.size && !hold && !playing) eng.off(); }, 220); } }
      cursor = d.k; paintRoll(); save();
    }
  }
  function onClick(e) { const b = e.target.closest('[data-r]'); if (!b || b.classList.contains('rc')) return; const f = H[b.dataset.r]; if (f) { A.init(); f(b.dataset.v); save(); } }
  function onInput(e) {
    const k = e.target.dataset && e.target.dataset.s; if (!k) return; const v = +e.target.value;
    if (k === 'vol' || k === 'tune' || k === 'decay') { DK[k].set(v); } else st[k] = v;
    mix(); drumKnobs(); lcdPaint(); save();
    if (k === 'vol' || k === 'tune' || k === 'decay') { const s = DK[k].show(); tip(s[0], s[1]); }
  }
  const onHide = () => { if (document.hidden && st) { stopSeq(); panic(); saveNow(); } };

  /* ---------- экран ---------- */
  function page() {
    return '<div id="rig" data-bg="' + BG[st.bg] + '" data-tab="' + st.tab + '"' + (st.collapsed ? ' class="wide"' : '') + '>' +
      '<header class="rig-top"><div class="rrow"><button class="rb back2" data-a="back">‹</button><div class="seg">' + [['synth', 'Синт'], ['drum', 'Драм'], ['all', 'Всё']].map(t => btn('tab', t[1], false, t[0])).join('') + '</div>' + btn('synthcycle', SYNS.find(x => x[0] === st.synth)[1], false, undefined, 'syn') + btn('wide', '⤢', false, undefined, 'sq') + '</div>' +
      '<div class="rrow">' + btn('play', '▶', false, undefined, 'play') + '<div class="rbpm">' + btn('bpm', '−', false, -2, 'sq') + '<b></b>' + btn('bpm', '+', false, 2, 'sq') + '</div><span class="rgrow"></span><div class="seg slots">' + SLOTS.map((s, i) => btn('slot', s, false, i)).join('') + '</div></div></header>' +
      '<div class="rig-stage"><details hidden class="xguide"><summary></summary><article></article></details><div class="rig-3d"></div><div class="rig-tip"></div><div class="rig-views"></div><div class="rig-load">Собираю студию…</div></div>' +
      '<section class="rig-lsn"></section><section class="rig-ed"></section></div>';
  }
  let libP = null;
  const loadLib = () => window.THREE ? Promise.resolve() : libP || (libP = new Promise((ok, no) => { const s = document.createElement('script'); s.src = 'js/vendor/three.rig.min.js'; s.onload = ok; s.onerror = () => { libP = null; no(new Error('не загрузилась 3D-библиотека')); }; document.head.appendChild(s); }));

  const api = {
    get: id => k2.vals[id],
    knobStart: id => { const c = D.ctl(id); MichelExplain('k2',c); tip(c.ru, fmt(c), c.short, 0); },
    knob: (id, v) => { setSynth(id, v); const c = D.ctl(id); tip(c.ru, fmt(c), c.short, 0); },
    knobReset: id => { const c = D.ctl(id); setSynth(id, c.def); tip(c.ru, fmt(c), 'Вернул по умолчанию'); },
    knobEnd: () => { const e = root && root.querySelector('.rig-tip'); clearTimeout(tipT); tipT = setTimeout(() => { e && e.classList.remove('on'); rig && rig.clearSel(); }, 1500); },
    sw: id => { MichelExplain('k2',D.ctl(id)); setSynth(id, k2.vals[id] ? 0 : 1); const c = D.ctl(id); tip(c.ru, fmt(c), c.short); },
    jack: id => { if(exercise===null)MichelExplain('k2',D.jack(id));else patchProgress(); jackTap(id) },
    cable: i => removeCable(i),
    trigSw: v => { if (eng && engKind === 'k2') eng.sw(v ? 1 : 0); },
    key: (off, down) => { A.init(); const m = st.low + off; down ? liveOn(m) : liveOff(m); },
    pad: i => { A.init(); selTrack(i, true); if (rec && playing && curPos >= 0 && st.tab !== 'synth') { pat().drums[i][curPos] = 1; drawEditor(); stepPaint(); lcdPaint(); } },
    step: i => { const k = st.page * 16 + i; cycleStep(st.sel, k); stepPaint(); lcdPaint(); drawEditor(); },
    /* ползунки, кнопки и рычаг JUNO-106 / SH-101 */
    pGet: id => SVALS()[id],
    pStart: id => { const c = RS.CTL[st.synth][id]; MichelExplain(st.synth,c); if (c) tip(c.ru, fmtP(id), c.tip, 0); },
    pSet: (id, v) => { A.init(); setP(id, v); const c = RS.CTL[st.synth][id]; if (c) tip(c.ru, fmtP(id), c.tip, 0); },
    pEnd: () => { const e = root && root.querySelector('.rig-tip'); clearTimeout(tipT); tipT = setTimeout(() => { e && e.classList.remove('on'); }, 1600); },
    pReset: id => { const c = RS.CTL[st.synth][id]; if (!c) return; setP(id, c.def); tip(c.ru, fmtP(id), 'Вернул по умолчанию'); },
    pBtn: (id, d) => panelButton(id, d),
    lever: (x, y) => { if (eng && engKind !== 'k2' && eng.bend) eng.bend(x, y); },
    dget: id => DK[id].get(),
    dknobStart: id => { const s = DK[id].show(); tip(s[0], s[1], '', 0); },
    dknob: (id, v) => { setDK(id, v); const s = DK[id].show(); tip(s[0], s[1], '', 0); },
    btn: id => {
      if (id === 'play') H.play();
      else if (id === 'mute') H.mute();
      else { const L = R.list(R.TRACKS[st.sel].cat), i = L.findIndex(s => s.id === st.tracks[st.sel].snd); H.snd(L[(i + 1) % L.length].id); tip(R.TRACKS[st.sel].name, L[(i + 1) % L.length].name); }
      save();
    }
  };

  async function init() {
    root = document.getElementById('rig'); if (!root || !st) return;
    const g = gen;
    root.addEventListener('click', onClick); root.addEventListener('input', onInput);
    const ed = root.querySelector('.rig-ed'); ed.addEventListener('pointerdown', edDown); ed.addEventListener('pointermove', edMove); ed.addEventListener('pointerup', edUp); ed.addEventListener('pointercancel', edUp);
    document.addEventListener('visibilitychange', onHide);
    paintTransport(); drawEditor();
    try {
      await loadLib(); if (document.fonts) { await Promise.all([document.fonts.load('800 20px RobotoV'), document.fonts.load('700 20px Mono')]).catch(() => { }); }
      if (g !== gen) return;
      rig = window.Rig3D(root.querySelector('.rig-3d'), api);
      allSynth(); rig.setKnobStyle(st.knob); if (st.synth !== 'k2') { rig.setKind(st.synth); allPanel(); } setTab(st.tab); paintPads(); drumKnobs(); stepPaint(); lcdPaint();
      root.querySelector('.rig-load').remove();
      if(exercise!==null){goView('patch');patchProgress()}
    } catch (e) { const l = root.querySelector('.rig-load'); if (l) l.textContent = '3D не запустилось: ' + e.message + '. Секвенсор ниже работает.'; setTab(st.tab); }
    try { await initAudio(); } catch (e) { UI.toast('Звук не запустился: ' + e.message); }
    if (g !== gen) return;
    R.TRACKS.forEach((t, i) => buffer(st.tracks[i].snd));
    meterT = setInterval(() => { if (rig && eng) { if (engKind === 'k2') rig.leds(eng.meters || {}); else paintLeds(); } if (lsn) lsnPoll(); }, 50);
  }

  ACT.rig = el => {
    A.init(); gen++; st = load(); if (SYNS.some(s => s[0] === el?.dataset?.v)) { st.synth = el.dataset.v; st.tab = 'synth'; } st.follow = true; engKind = 'k2'; ktHold = ktLatch = shLeg = midiMode = armed = false; seqNotes = []; flash = {}; lastDisp = ''; lastSig = ''; playing = false; rec = false; hold = false; held = new Map(); recNotes = new Map(); curPos = -1; rollTop = null; orbit = false; pend = null; openHat = null; bufs = {}; lsn = null;
    exercise=el?.dataset?.exercise==null?null:Number(el.dataset.exercise)
    originalPatch=null
    if(exercise!==null){
      originalPatch=JSON.parse(JSON.stringify(k2))
      k2={vals:Object.assign(Object.fromEntries(D.C.map(c=>[c.id,c.def])),{vco1wave:3.33,mix1:7,mix2:0,hpc:0,lpc:7,eg2s:8,vol:5},XPatch[exercise][4]),cables:[]}
    }
    UI.push(page); $('#page').classList.add('rigpage', 'noscroll'); $('#page').scrollTop = 0;
    setTimeout(init, 30);
    labT = setInterval(() => Store.labMinute(), 60000);
    UI.cleanup = () => {
      gen++; swTok++; clearInterval(labT); clearInterval(meterT); clearTimeout(saveT); clearTimeout(audT); clearTimeout(tipT);
      if (lsn) { const l = lsn; lsn = null; if (eng && engKind === 'sh') shIdle(); snapApply(st, l.snap); delete st.lsnSnap; }
      stopSeq(); panic(); saveNow(); exercise=null;originalPatch=null;
      document.removeEventListener('visibilitychange', onHide);
      if (rig) { rig.dispose(); rig = null; }
      if (eng) { eng.stop(); eng = null; }
      [outBus, outClip, drumBus, drumDrive, synthGain, dlySend, dlyNode, dlyFb].forEach(n => { try { n && n.disconnect(); } catch (e) { } });
      drumBus = null; ctx = null; bufs = {}; root = null; st = null;
      A.setVolume(Store.S.settings.volume);
      $('#page').classList.remove('rigpage', 'noscroll');
    };
  };
  /* для автопроверок */
  window.RigDebug = () => ({ st, k2, rig, eng, playing, curPos, lsn });
})();
