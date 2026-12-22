/* Michel — MIDI-тренажёр в стиле Synthesia: загрузи .mid, смотри падающие ноты и играй на экранной (или MIDI-) клавиатуре. */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const NN = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'], BLK = [1, 3, 6, 8, 10];
  const isB = m => BLK.indexOf(m % 12) >= 0;
  const nm = s => { const m = /^([A-G])(#?)(\d)$/.exec(s); return 12 * (+m[3] + 1) + { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 }[m[1]] + (m[2] ? 1 : 0); };
  /* ---------- разбор .mid ---------- */
  function parseMidi(ab) {
    const d = new DataView(ab); let p = 0;
    const u8 = () => d.getUint8(p++), u16 = () => { const v = d.getUint16(p); p += 2; return v; }, u32 = () => { const v = d.getUint32(p); p += 4; return v; };
    const tag = () => String.fromCharCode(u8(), u8(), u8(), u8()), vlq = () => { let v = 0, b; do { b = u8(); v = (v << 7) | (b & 127); } while (b & 128); return v; };
    if (tag() !== 'MThd') throw new Error('это не MIDI-файл'); const hl = u32(); u16(); const nt = u16(), div = u16(); p = 8 + hl;
    if (div & 0x8000) throw new Error('формат времени SMPTE не поддерживается');
    const tempos = [[0, 500000]], tracks = [];
    for (let t = 0; t < nt && p < d.byteLength; t++) {
      if (tag() !== 'MTrk') break; const len = u32(), end = p + len; let tick = 0, run = 0, name = '', ev = [];
      while (p < end) {
        tick += vlq(); let s = d.getUint8(p); if (s & 128) { p++; run = s; } else s = run;
        if (s === 0xFF) { const ty = u8(), l = vlq(); if (ty === 0x51 && l === 3) tempos.push([tick, (u8() << 16) | (u8() << 8) | u8()]); else { if (ty === 0x03) { let nn = ''; for (let i = 0; i < l; i++) nn += String.fromCharCode(d.getUint8(p + i)); name = nn.trim(); } p += l; if (ty === 0x51 && l !== 3) { } } }
        else if (s === 0xF0 || s === 0xF7) { p += vlq(); }
        else { const hi = s & 0xF0, ch = s & 15; if (hi === 0xC0 || hi === 0xD0) { p++; } else { const a = u8(), b = u8(); if (hi === 0x90 && b > 0) ev.push([tick, 1, ch, a, b]); else if (hi === 0x80 || hi === 0x90) ev.push([tick, 0, ch, a, 0]); } }
      }
      p = end; tracks.push({ name, ev });
    }
    tempos.sort((a, b) => a[0] - b[0]); let acc = 0, lt = 0, lm = tempos[0][1]; const tm = tempos.map(x => { acc += (x[0] - lt) / div * lm / 1e6; lt = x[0]; lm = x[1]; return [x[0], acc, x[1]]; });
    const sec = tk => { let i = tm.length - 1; while (i > 0 && tm[i][0] > tk) i--; return tm[i][1] + (tk - tm[i][0]) / div * tm[i][2] / 1e6; };
    const notes = [], info = [];
    tracks.forEach((tr, ti) => { const open = {}; let cnt = 0, sum = 0, mn = 127, mx = 0, drums = 0; tr.ev.forEach(e => { const k = e[2] * 128 + e[3]; if (e[1]) { (open[k] = open[k] || []).push(e); } else if (open[k] && open[k].length) { const o = open[k].shift(); if (o[2] === 9) { drums++; return; } const t = sec(o[0]), dd = Math.max(0.05, sec(e[0]) - t); if (notes.length < 30000) { notes.push({ t, d: dd, m: o[3], tr: ti }); cnt++; sum += o[3]; mn = Math.min(mn, o[3]); mx = Math.max(mx, o[3]); } } }); info.push({ name: tr.name || 'Дорожка ' + (ti + 1), cnt, avg: cnt ? sum / cnt : 0, mn, mx, drums }); });
    notes.sort((a, b) => a.t - b.t || a.m - b.m); return { notes, info: info.filter(i => i.cnt) , raw: info };
  }
  /* ---------- встроенные пьесы ---------- */
  function mk(parts, beat) { const notes = []; parts.forEach((pt, ti) => { let t = 0; pt.forEach(x => { const d = x[1] * beat; if (x[0]) x[0].split('+').forEach(n => notes.push({ t, d: d * 0.95, m: nm(n), tr: ti })); t += d; }); }); notes.sort((a, b) => a.t - b.t); return notes; }
  const BACH = []; ['C4 E4 G4 C5 E5', 'C4 D4 A4 D5 F5', 'B3 D4 G4 D5 F5', 'C4 E4 G4 C5 E5'].forEach(b => { const n = b.split(' '); for (let r = 0; r < 2; r++) [n[0], n[1], n[2], n[3], n[4], n[2], n[3], n[4]].forEach(x => BACH.push([x, 0.25])); });
  const DEMO = [
    { id: 'bach', n: 'Бах: прелюдия до мажор (4 такта, упрощённо)', bpm: 80, notes: () => mk([BACH], 0.75), info: [{ name: 'Мелодия (арпеджио)' }] },
    { id: 'min', n: 'Менуэт соль мажор (начало; приписывают Баху)', bpm: 110, notes: () => mk([[['D5', 1], ['G4', .5], ['A4', .5], ['B4', .5], ['C5', .5], ['D5', 1], ['G4', 1], ['G4', 1], ['E5', 1], ['C5', .5], ['D5', .5], ['E5', .5], ['F#5', .5], ['G5', 1], ['G4', 1], ['G4', 1]], [['G3+B3', 3], ['G3+B3', 3], ['C4+E4', 3], ['B3+D4', 3]]], 0.55), info: [{ name: 'Правая рука' }, { name: 'Левая рука' }] },
    { id: 'am', n: 'Петля Am–F–C–G (арпеджио + бас)', bpm: 100, notes: () => { const ch = [['A3', 'C4', 'E4', 'A1'], ['F3', 'A3', 'C4', 'F1'], ['C4', 'E4', 'G4', 'C2'], ['G3', 'B3', 'D4', 'G1']], a = [], b = []; for (let r = 0; r < 2; r++) ch.forEach(c => { for (let i = 0; i < 8; i++) a.push([c[[0, 1, 2, 1][i % 4]], 0.5]); b.push([c[3], 4]); }); return mk([a, b], 0.3); }, info: [{ name: 'Арпеджио' }, { name: 'Бас' }] }
  ];
  /* ---------- состояние ---------- */
  let S = null, cv, g, W = 0, H = 0, K = 90, raf = 0, last = 0, wp = 0, statT = 0, pressed = {}, ptr = {}, hw = null, lt;
  const LOOK = 2.6;
  const vo = (m, d) => A.voice({ midi: m, dur: Math.max(0.12, Math.min(d, 2.5)), wave: 'triangle', o2: 0.5, wave2: 'sawtooth', det: 4, cut: 3200, res: 1, fenv: 1, fd: 0.2, vol: 0.28, a: 0.004, d: 0.3, s: 0.35, r: 0.3 }, A.now() + 0.01, A.out());
  function setSong(name, notes, names) {
    notes.sort((a, b) => a.t - b.t); const cnt = {}; notes.forEach(n => { cnt[n.tr] = (cnt[n.tr] || 0) + 1; }); const trs = Object.keys(cnt).map(Number);
    const mx = Math.max.apply(null, trs.map(t => cnt[t])), avg = t => notes.filter(n => n.tr === t).reduce((s, n) => s + n.m, 0) / cnt[t], big = trs.filter(t => cnt[t] >= mx * 0.25);
    const best = big.sort((a, b) => avg(b) - avg(a))[0];
    S = Object.assign(S || {}, { name, notes, names: names || {}, trs, mine: new Set(trs.length > 1 ? [best] : trs), mode: 'wait', spd: 1, labels: 1, hear: 0, now: -1.2, playing: false, hits: 0, err: 0, miss: 0, done: 0, waiting: 0, endT: notes.length ? notes[notes.length - 1].t + notes[notes.length - 1].d : 0, fold: 0 });
    const mn = Math.min.apply(null, notes.map(n => n.m)), mxn = Math.max.apply(null, notes.map(n => n.m)); S.mn = mn; S.mx = mxn; S.span = mxn - mn;
    S.lo = Math.floor(mn / 12) * 12; if (S.span > 36 || mxn > S.lo + 36) { S.lo = Math.max(24, Math.floor(((mn + mxn) / 2 - 18) / 12) * 12); S.fold = 1; } S.hi = S.lo + 36; resetRun(); paintCtl();
  }
  const dm = m => { if (!S.fold) return m; while (m < S.lo) m += 12; while (m > S.hi) m -= 12; return m; };
  function resetRun() { if (!S) return; S.notes.forEach(n => { n.done = 0; n.miss = 0; n.snd = 0; }); S.hits = S.err = S.miss = 0; wp = 0; S.waiting = 0; S.now = (S.notes.length ? S.notes[0].t : 0) - 1.2; }
  const mineN = n => S.mine.has(n.tr), total = () => S.notes.filter(mineN).length;
  /* ---------- ход времени ---------- */
  function advance(dt) {
    let nt = S.now + dt;
    if (S.mode === 'wait') { const b = S.notes.find(n => mineN(n) && !n.done && n.t <= nt + 0.0001); if (b) { nt = Math.min(nt, Math.max(S.now, b.t)); S.waiting = 1; } else S.waiting = 0; } else S.waiting = 0;
    while (wp < S.notes.length && S.notes[wp].t <= nt) { const n = S.notes[wp++]; if (!mineN(n) || S.mode === 'watch' || S.hear) { if (!n.snd) { n.snd = 1; vo(n.m, n.d / S.spd); } } }
    S.now = nt;
    if (S.mode === 'play') S.notes.forEach(n => { if (mineN(n) && !n.done && !n.miss && n.t < S.now - 0.28) { n.miss = 1; S.miss++; } });
    if (S.now > S.endT + 1.0) finish();
  }
  function finish() { S.playing = false; paintPlay(); const tot = total(); if (S.mode === 'watch' || !tot) return; const acc = S.hits / tot, ok = acc >= 0.8, r = Store.answer(ok); Store.addXP(ok ? 3 : 1); Store.save(); const m = $('#midst'); if (m) m.innerHTML = (ok ? '<b style="color:#8be28b">✓ Пьеса сыграна!</b> ' : '<b>Закончили.</b> ') + 'Попал ' + S.hits + ' из ' + tot + ' нот (' + Math.round(acc * 100) + '%), ошибок: ' + S.err + '.'; if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); S.done = 1; }
  function press(m, fromHw) {
    A.init(); vo(m, 0.5); pressed[m] = performance.now() + 220; if (!S || !S.playing) return;
    const match = n => fromHw ? (dm(n.m) % 12 === m % 12 || n.m === m) : dm(n.m) === m;
    let c = null; const win = S.mode === 'wait' ? [-0.5, 0.35] : [-0.25, 0.25];
    for (let i = 0; i < S.notes.length; i++) { const n = S.notes[i]; if (n.t > S.now + win[1] + 0.01) break; if (mineN(n) && !n.done && !n.miss && match(n) && n.t - S.now >= win[0] && n.t - S.now <= win[1]) { c = n; break; } }
    if (c) { c.done = 1; c.snd = 1; S.hits++; } else S.err++;
  }
  /* ---------- рисование ---------- */
  function geom() { const whites = []; for (let m = S.lo; m <= S.hi; m++) if (!isB(m)) whites.push(m); const ww = W / whites.length, pos = {}; whites.forEach((m, i) => { pos[m] = [i * ww, ww]; }); for (let m = S.lo; m <= S.hi; m++) if (isB(m)) { const w = pos[m - 1]; const bw = ww * 0.62; pos[m] = [w[0] + ww - bw / 2, bw]; } return { ww, pos }; }
  function size() { const c = cv.parentNode, dpr = window.devicePixelRatio || 1; W = Math.floor(c.clientWidth); H = 340; cv.width = W * dpr; cv.height = (H + K) * dpr; cv.style.height = (H + K) + 'px'; g.setTransform(dpr, 0, 0, dpr, 0, 0); }
  function draw() {
    if (!S || !g) return; const { ww, pos } = geom(), pxs = H / LOOK; g.clearRect(0, 0, W, H + K); g.fillStyle = '#080b11'; g.fillRect(0, 0, W, H);
    for (let m = S.lo; m <= S.hi; m++) if (!isB(m) && m % 12 === 0) { g.fillStyle = 'rgba(255,255,255,.06)'; g.fillRect(pos[m][0], 0, 1, H); }
    const act = {}; let off = 0;
    for (const n of S.notes) {
      if (n.t > S.now + LOOK) break; const m = dm(n.m); if (n.t + n.d < S.now - 0.2) continue; if (m < S.lo || m > S.hi) { off++; continue; }
      const yb = H - (n.t - S.now) * pxs, h = Math.max(8, n.d * pxs), y = yb - h, p = pos[m], b = isB(m), x = p[0] + 1, w = p[1] - 2;
      if (n.t <= S.now && S.now < n.t + n.d) act[m] = mineN(n) ? 2 : 1;
      let col = mineN(n) ? (n.done ? '#4cd964' : n.miss ? '#7a2a2a' : '#ff4d3d') : '#5b7fa8'; if (b && !n.done && !n.miss) col = mineN(n) ? '#d9301f' : '#46688f';
      g.fillStyle = col; g.beginPath(); g.roundRect ? g.roundRect(x, Math.max(-2, y), w, Math.min(h, yb + 2), 4) : g.rect(x, y, w, h); g.fill();
      if (S.labels && ww >= 12 && h >= 14 && yb > 12) { g.fillStyle = '#fff'; g.font = '600 ' + Math.min(11, ww - 4) + 'px sans-serif'; g.textAlign = 'center'; g.fillText(NN[m % 12], x + w / 2, Math.min(yb - 3, H - 2)); }
    }
    g.fillStyle = 'rgba(255,255,255,.35)'; g.fillRect(0, H - 1, W, 2);
    const now = performance.now(); for (const k in pressed) if (pressed[k] < now) delete pressed[k];
    for (let m = S.lo; m <= S.hi; m++) if (!isB(m)) { const p = pos[m], lit = pressed[m] || act[m]; g.fillStyle = lit ? (pressed[m] ? '#4cd964' : act[m] === 2 ? '#ff7a6a' : '#8fb3e0') : '#e9edf3'; g.fillRect(p[0] + 0.5, H, p[1] - 1, K); if (m % 12 === 0 || m % 12 === 9) { g.fillStyle = '#556'; g.font = '10px sans-serif'; g.textAlign = 'center'; g.fillText(NN[m % 12] + (Math.floor(m / 12) - 1), p[0] + p[1] / 2, H + K - 5); } }
    for (let m = S.lo; m <= S.hi; m++) if (isB(m)) { const p = pos[m], lit = pressed[m] || act[m]; g.fillStyle = lit ? (pressed[m] ? '#2fa24a' : act[m] === 2 ? '#d9301f' : '#46688f') : '#10141c'; g.fillRect(p[0], H, p[1], K * 0.6); }
    if (S.waiting) { g.fillStyle = 'rgba(255,176,46,.9)'; g.font = '600 13px sans-serif'; g.textAlign = 'center'; g.fillText('Жду тебя: сыграй подсвеченную ноту', W / 2, 20); }
    S.off = off;
  }
  function frame(ts) { raf = requestAnimationFrame(frame); const dt = Math.min(0.05, (ts - last) / 1000); last = ts; if (!S) return; if (S.playing) advance(dt * S.spd); draw(); if (ts - statT > 250) { statT = ts; stat(); } }
  function stat() { if (!S) return; const sl = $('#midsk'); if (sl && document.activeElement !== sl) sl.value = Math.max(0, S.now) / Math.max(1, S.endT) * 1000; if (S.done) return; const m = $('#midst'); if (m) { const t = total(); m.innerHTML = S.mode === 'watch' ? 'Режим просмотра: ' + esc(S.name) : 'Попаданий: <b>' + S.hits + '</b> / ' + t + ' · ошибок: <b>' + S.err + '</b>' + (S.mode === 'play' ? ' · пропущено: ' + S.miss : '') + (S.off ? ' · вне окна: ' + S.off : ''); } }
  /* ---------- экран ---------- */
  function page() {
    return '<h1>MIDI-тренажёр</h1><div class="sub">Как Synthesia: ноты падают на клавиатуру, ты играешь. Загрузи любой .mid-файл (из FL Studio, из интернета) или выбери встроенную пьесу.</div>' +
      '<div class="card mt"><div class="chips" style="margin-top:0"><label class="chip on" style="cursor:pointer">📂 Загрузить MIDI<input type="file" id="midfile" accept=".mid,.midi,audio/midi,audio/x-midi" hidden></label></div><div class="chips">' + DEMO.map(d => '<button class="chip" data-a="middemo" data-v="' + d.id + '">' + esc(d.n) + '</button>').join('') + '</div><div id="midmsg" class="sub small" style="margin-top:8px"></div><div class="sub small" id="hwmsg"></div></div>' +
      '<div class="card mt" id="midbox" style="padding:10px"><div class="chips" id="midmodes" style="margin-top:0"><button class="chip" data-a="midmode" data-v="watch">Смотреть</button><button class="chip" data-a="midmode" data-v="wait">Жду тебя</button><button class="chip" data-a="midmode" data-v="play">В темп</button></div><div class="sub small" id="midhelp" style="margin:6px 0"></div><div class="chips" id="midtr" style="margin:0 0 8px"></div>' +
      '<canvas id="midcv" style="width:100%;display:block;border-radius:10px;touch-action:none"></canvas><input type="range" id="midsk" min="0" max="1000" value="0" style="width:100%;margin-top:8px;accent-color:var(--acc)">' +
      '<div class="chips"><button class="chip sq" data-a="midrestart" title="Сначала">⏮</button><button class="chip on" id="midplay" data-a="midplay" style="min-width:110px">▶ Играть</button><span class="sub small" style="align-self:center">Скорость <button class="chip sq" data-a="midspd" data-v="-0.1">−</button> <b id="midspd">100</b>% <button class="chip sq" data-a="midspd" data-v="0.1">+</button></span></div>' +
      '<div class="chips"><button class="chip" id="midlab" data-a="midopt" data-v="labels">Названия нот</button><button class="chip" id="midhear" data-a="midopt" data-v="hear">Слышать мою партию</button><button class="chip" id="midfold" data-a="midopt" data-v="fold">Сложить в окно</button><span class="sub small" style="align-self:center">Окно <button class="chip sq" data-a="midwin" data-v="-12">◀</button><button class="chip sq" data-a="midwin" data-v="12">▶</button></span></div><div id="midst" class="sub" style="margin-top:8px"></div></div>' +
      '<div class="card mt"><b>Как пользоваться</b><p class="sub small" style="margin:6px 0 0">• <b>Жду тебя</b>: время стоит, пока ты не сыграешь нужную ноту — идеально для разучивания.<br>• <b>В темп</b>: ноты идут сами, у тебя окно попадания в долю секунды.<br>• <b>Смотреть</b>: пьеса играет сама, клавиши подсвечиваются.<br>• <b>Дорожки</b> (красные ноты — твои, синие играют сами): выбери, какую партию учишь — например, правую руку.<br>• Скорость 50% — для медленной тренировки.<br>• Если играешь на MIDI-клавиатуре, подключи её по USB, и приложение её увидит (если телефон это поддерживает).</p></div>';
  }
  function paintCtl() {
    if (!S || !$('#midmodes')) return;
    document.querySelectorAll('#midmodes .chip').forEach(e => e.classList.toggle('on', e.dataset.v === S.mode));
    const H2 = { watch: 'Пьеса играет сама.', wait: 'Время ждёт, пока ты не сыграешь красную ноту.', play: 'Ноты идут сами — попадай в момент касания линии.' }; $('#midhelp').textContent = H2[S.mode];
    $('#midtr').innerHTML = S.trs.map(t => '<button class="chip' + (S.mine.has(t) ? ' on' : '') + '" data-a="midtrk" data-v="' + t + '">' + esc(S.names[t] || 'Дорожка ' + (t + 1)).slice(0, 28) + '</button>').join('');
    $('#midlab').classList.toggle('on', !!S.labels); $('#midhear').classList.toggle('on', !!S.hear); $('#midfold').classList.toggle('on', !!S.fold); $('#midspd').textContent = Math.round(S.spd * 100); paintPlay();
  }
  const paintPlay = () => { const b = $('#midplay'); if (b && S) b.textContent = S.playing ? '⏸ Пауза' : '▶ Играть'; };
  function canvasDown(e) { if (!S) return; const r = cv.getBoundingClientRect(), x = e.clientX - r.left, y = e.clientY - r.top; if (y < H) { return; } e.preventDefault(); const { pos } = geom(); let hit = null; for (let m = S.lo; m <= S.hi; m++) if (isB(m) && x >= pos[m][0] && x <= pos[m][0] + pos[m][1] && y < H + K * 0.6) hit = m; if (hit === null) for (let m = S.lo; m <= S.hi; m++) if (!isB(m) && x >= pos[m][0] && x < pos[m][0] + pos[m][1]) hit = m; if (hit !== null) { ptr[e.pointerId] = hit; press(hit, false); } }
  function onSeek(e) { if (e.target.id !== 'midsk' || !S) return; S.now = +e.target.value / 1000 * S.endT; wp = 0; S.notes.forEach(n => { const past = n.t < S.now; n.done = past ? 1 : 0; n.miss = 0; n.snd = past ? 1 : 0; if (past) { } }); while (wp < S.notes.length && S.notes[wp].t <= S.now) wp++; S.hits = S.err = S.miss = 0; S.done = 0; S.notes.forEach(n => { if (n.t >= S.now) { n.done = 0; n.snd = 0; } }); }
  function onFile(e) {
    if (e.target.id !== 'midfile') return; const f = e.target.files && e.target.files[0]; if (!f) return; const m = $('#midmsg'); m.textContent = 'Читаю «' + f.name + '»…';
    const rd = new FileReader(); rd.onload = () => { try { const r = parseMidi(rd.result); if (!r.notes.length) throw new Error('в файле нет нот (возможно, только барабаны)'); const names = {}; r.raw.forEach((x, i) => { names[i] = x.name + ' (' + x.cnt + ')'; }); setSong(f.name, r.notes, names); paintCtl(); m.textContent = 'Загружено: ' + r.notes.length + ' нот, ' + S.trs.length + ' дорож(ек/ка). Красные ноты — твоя партия, выбери другую в списке дорожек. ' + (S.fold ? 'Диапазон широкий, ноты сложены в окно из 3 октав.' : ''); } catch (er) { m.textContent = 'Не получилось открыть файл: ' + er.message; } };
    rd.onerror = () => { m.textContent = 'Не удалось прочитать файл.'; }; rd.readAsArrayBuffer(f);
  }
  function initHw() { const m = $('#hwmsg'); if (!navigator.requestMIDIAccess) { if (m) m.textContent = 'MIDI-клавиатура: этот телефон/браузер не поддерживает Web MIDI — играй на экране.'; return; } navigator.requestMIDIAccess().then(a => { const names = []; const bind = () => { names.length = 0; a.inputs.forEach(i => { names.push(i.name); i.onmidimessage = ev => { const d = ev.data; if ((d[0] & 0xF0) === 0x90 && d[2] > 0) press(d[1], true); }; }); if (m) m.textContent = names.length ? '🎹 MIDI-клавиатура подключена: ' + names.join(', ') + '. Играй на ней!' : 'MIDI-клавиатура не найдена (подключи по USB и вернись на экран).'; }; a.onstatechange = bind; bind(); hw = a; }).catch(() => { if (m) m.textContent = 'MIDI-клавиатура: доступ не получен — играй на экране.'; }); }
  window.MIDI_DBG = () => S;
  ACT.mid = () => {
    S = null; UI.push(page);
    setTimeout(() => {
      const p = $('#page'); if (!p) return; cv = $('#midcv'); g = cv.getContext('2d'); size(); setSong(DEMO[0].n, DEMO[0].notes(), { 0: DEMO[0].info[0].name });
      p.addEventListener('pointerdown', canvasDown); p.addEventListener('input', onSeek); p.addEventListener('change', onFile); window.addEventListener('resize', size);
      const up = e => { delete ptr[e.pointerId]; }; p.addEventListener('pointerup', up);
      last = performance.now(); raf = requestAnimationFrame(frame); initHw(); lt = setInterval(() => Store.labMinute(), 60000);
      UI.cleanup = () => { cancelAnimationFrame(raf); clearInterval(lt); window.removeEventListener('resize', size); p.removeEventListener('pointerdown', canvasDown); p.removeEventListener('input', onSeek); p.removeEventListener('change', onFile); p.removeEventListener('pointerup', up); if (hw) { hw.inputs.forEach(i => { i.onmidimessage = null; }); hw.onstatechange = null; } S = null; };
    }, 0);
  };
  ACT.middemo = el => { const d = DEMO.find(x => x.id === el.dataset.v); setSong(d.n, d.notes(), d.info.reduce((o, x, i) => { o[i] = x.name; return o; }, {})); $('#midmsg').textContent = 'Выбрано: ' + d.n; paintCtl(); };
  ACT.midmode = el => { S.mode = el.dataset.v; S.playing = false; resetRun(); S.done = 0; paintCtl(); };
  ACT.midplay = () => { A.init(); if (A.ctx().state === 'suspended') A.ctx().resume(); if (S.done || S.now > S.endT) { resetRun(); S.done = 0; } S.playing = !S.playing; paintPlay(); };
  ACT.midrestart = () => { S.playing = false; resetRun(); S.done = 0; paintPlay(); };
  ACT.midspd = el => { S.spd = Math.max(0.25, Math.min(1.5, Math.round((S.spd + (+el.dataset.v)) * 10) / 10)); $('#midspd').textContent = Math.round(S.spd * 100); };
  ACT.midopt = el => { S[el.dataset.v] = S[el.dataset.v] ? 0 : 1; paintCtl(); };
  ACT.midwin = el => { S.lo = Math.max(12, Math.min(84, S.lo + (+el.dataset.v))); S.hi = S.lo + 36; };
  ACT.midtrk = el => { const t = +el.dataset.v; if (S.mine.has(t)) { if (S.mine.size > 1) S.mine.delete(t); } else S.mine.add(t); S.playing = false; resetRun(); S.done = 0; paintCtl(); };
})();
