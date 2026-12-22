/* Michel — нотный движок: рисует нотный стан настоящими нотными символами (SVG, глифы Bravura),
   рисует пианино и проигрывает написанное. Нужен курсу «Нотная грамота» (notes.js) и играм (notes2.js).
   Запись нот:
     ключ: {k:'C4'} или {k:['C4','E4','G4']} (аккорд); знак внутри строки: 'F#4', 'Bb3', 'En4' (бекар)
     длительность d: w h q e s (целая, половинная, четвертная, восьмая, шестнадцатая), dot:1 — точка
     пауза: {r:1, d:'q'};  такт: {bar:1};  финал: {bar:'end'};  репризы: {bar:'rs'} {bar:'re'}
     подписи: lab:'до' или ['до','C'] (под станом), top:'Am' (над станом), dyn:'f' (динамика), col:'hl' (подсветка)
     tie:1 — лига к следующей ноте; slur:1 — дуга-легато; art:'stacc'|'acc'
     ударные: {dr:'k'|'s'|'h', d:'e'} (кик, снейр, хэт) — на перкуссионном стане */
(function () {
  'use strict';
  const G = window.SMUFL, SP = 10, K = SP / 250;
  const LET = 'CDEFGAB', PCV = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 };
  const RUN = { C: 'до', D: 'ре', E: 'ми', F: 'фа', G: 'соль', A: 'ля', B: 'си' };
  const DUR = { w: 4, h: 2, q: 1, e: 0.5, s: 0.25 };
  const SHARPS = 'FCGDAEB', FLATS = 'BEADGCF';
  const dnum = (L, o) => o * 7 + LET.indexOf(L);
  const BOT = { alto:dnum('F',3), tenor:dnum('D',3), g: dnum('E', 4), f: dnum('G', 2), perc: dnum('E', 4) };
  const KSPOS = {
    alto:{s:['F4','C4','G4','D4','A3','E4','B3'],f:['B3','E4','A3','D4','G3','C4','F3']},
    tenor:{s:['F3','C4','G3','D4','A3','E4','B3'],f:['B3','E4','A3','D4','G3','C4','F3']},
    g: { s: ['F5', 'C5', 'G5', 'D5', 'A4', 'E5', 'B4'], f: ['B4', 'E5', 'A4', 'D5', 'G4', 'C5', 'F4'] },
    f: { s: ['F3', 'C3', 'G3', 'D3', 'A2', 'E3', 'B2'], f: ['B2', 'E3', 'A2', 'D3', 'G2', 'C3', 'F2'] }
  };
  const DRP = { k: 1, s: 5, h: 9 };
  let UID = 0;
  const REG = {};
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  const f1 = n => Math.round(n * 100) / 100;

  function parse(k) {
    const m = /^([A-G])(#|b|n|x)?(-?\d)$/.exec(k);
    if (!m) throw new Error('bad note ' + k);
    return { L: m[1], a: m[2] || '', o: +m[3] };
  }
  const altOf = a => (a === '#' ? 1 : a === 'b' ? -1 : a === 'x' ? 2 : 0);
  function ruName(L, alt) { return RUN[L] + (alt === 1 ? '-диез' : alt === -1 ? '-бемоль' : alt === 2 ? '-дубль-диез' : ''); }
  function keyAlt(ks) { const m = {}; if (ks > 0) for (let i = 0; i < ks; i++) m[SHARPS[i]] = 1; if (ks < 0) for (let i = 0; i < -ks; i++) m[FLATS[i]] = -1; return m; }
  const midiOf = (L, o, alt) => 12 * (o + 1) + PCV[L] + alt;

  /* ---------- разбор стана: высоты, знаки, лиги, группы-балки ---------- */
  function resolveStave(s, ks, ts) {
    const kmap = keyAlt(ks), clef = s.clef || 'g', bot = BOT[clef] || BOT.g;
    let mem = {}, pos = 0, prevTie = null;
    const beatUnit = ts && ts[1] === 8 && ts[0] % 3 === 0 ? 1.5 : 1;
    let grp = null; const groups = [];
    s.items.forEach((it, i) => {
      if (!it) return;
      it._i = i;
      if (it.bar) { mem = {}; pos = 0; grp = null; return; }
      if (it.sp) { grp = null; return; }
      const d = DUR[it.d || 'q'] * (it.dot ? 1.5 : 1);
      it._dur = d;
      if (it.r) { it._n = []; pos += d; grp = null; return; }
      if (it.dr) { it._n = it.dr.split('').map(ch => ({ p: DRP[ch], midi: 0, head: ch === 'h' ? 'x' : '', acc: '' })).sort((a, b) => a.p - b.p); }
      else {
        const arr = Array.isArray(it.k) ? it.k : [it.k];
        it._n = arr.map(str => {
          const n = parse(str), key = n.L + n.o; let alt;
          if (n.a) { alt = n.a === 'n' ? 0 : altOf(n.a); mem[key] = alt; } else alt = mem[key] !== undefined ? mem[key] : (kmap[n.L] || 0);
          return { L: n.L, o: n.o, alt, p: dnum(n.L, n.o) - bot, midi: midiOf(n.L, n.o, alt), acc: n.a, head: '' };
        }).sort((a, b) => a.p - b.p);
      }
      // балки: подряд идущие восьмые/шестнадцатые внутри одной доли
      const beamable = (it.d === 'e' || it.d === 's') && !it.nobeam;
      if (beamable) {
        const key = Math.floor(pos / beatUnit + 1e-6);
        if (grp && grp.key === key) grp.m.push(it); else { grp = { key, m: [it] }; groups.push(grp); }
        it._g = grp;
      } else grp = null;
      pos += d;
    });
    groups.forEach(g => {
      if (g.m.length < 2) { g.m[0]._g = null; return; }
      let sum = 0; g.m.forEach(it => { const ns = it._n; sum += (ns[0].p + ns[ns.length - 1].p) / 2 - 4; });
      g.down = sum >= 0; g.m.forEach(it => { it._down = g.down; });
    });
    s.items.forEach(it => {
      if (!it || !it._n || it._n.length === 0 || it._down !== undefined) return;
      const ns = it._n, far = Math.abs(ns[0].p - 4) > Math.abs(ns[ns.length - 1].p - 4) ? ns[0].p : ns[ns.length - 1].p;
      it._down = far >= 4;
    });
    if (s.stem) s.items.forEach(it => { if (it && it._n) { it._down = s.stem === 'down'; if (it._g) it._g.down = it._down; } });
    s.items.forEach(it => {
      if (!it || !it._n || it._n.length < 2) return;
      const ns = it._n; ns.forEach(n => { n._dx = 0; });
      if (it._down) { for (let i = ns.length - 1; i > 0; i--) if (ns[i].p - ns[i - 1].p === 1 && !ns[i]._dx) { ns[i - 1]._dx = -1; it._secL = 1; i--; } }
      else { for (let i = 0; i < ns.length - 1; i++) if (ns[i + 1].p - ns[i].p === 1 && !ns[i]._dx) { ns[i + 1]._dx = 1; i++; } }
      if (ns.some(n => n._dx)) it._sec = 1;
    });
  }

  /* ---------- ширины ---------- */
  const BASEW = { w: 6.6, h: 4.9, q: 3.9, e: 3.1, s: 2.8 };
  function itemW(it, spread) {
    if (!it) return { w: 1, a: 0 };
    if (it.bar) return { w: it.bar === 'end' ? 2.6 : (it.bar === 'rs' || it.bar === 're') ? 3.4 : 2.1, a: 0 };
    if (it.sp) return { w: it.sp, a: 0 };
    let w = (BASEW[it.d || 'q'] || 3.9) * (spread || 1) + (it.dot ? 0.9 : 0);
    let a = 0;
    if (it._n) it._n.forEach(n => { if (n.acc) a = Math.max(a, n.acc === 'x' ? 1.7 : 1.5); });
    const labs = [].concat(it.lab || []).concat(it.top || []).concat(it.dyn ? [it.dyn.length > 1 ? 'mmm' : 'm'] : []);
    let lw = 0; labs.forEach(t => { lw = Math.max(lw, String(t).length * 0.8 + 0.6); });
    return { w: Math.max(w + a + (it._sec ? 1.3 : 0), lw), a };
  }

  /* ---------- глифы ---------- */
  function glyph(name, x, y, sx, sy, extra) {
    const g = G[name]; if (!g) return '';
    return '<path d="' + g.d + '" fill="currentColor"' + (extra || '') + ' transform="translate(' + f1(x) + ' ' + f1(y) + ') scale(' + f1000(sx || K) + ' ' + f1000(-(sy || sx || K)) + ')"/>';
  }
  const f1000 = n => Math.round(n * 100000) / 100000;
  const gw = name => (G[name] ? G[name].w * K : 0);
  const line = (x1, y1, x2, y2, w, extra) => '<line x1="' + f1(x1) + '" y1="' + f1(y1) + '" x2="' + f1(x2) + '" y2="' + f1(y2) + '" stroke="currentColor" stroke-width="' + w + '"' + (extra || '') + '/>';
  const rect = (x, y, w, h) => '<rect x="' + f1(x) + '" y="' + f1(y) + '" width="' + f1(w) + '" height="' + f1(h) + '" fill="currentColor"/>';
  const text = (x, y, t, size, cls, anchor) => '<text x="' + f1(x) + '" y="' + f1(y) + '" font-size="' + size + '" text-anchor="' + (anchor || 'middle') + '" fill="currentColor"' + (cls ? ' class="' + cls + '"' : '') + ' style="font-family:inherit">' + esc(t) + '</text>';

  const REST = { w: 'restWhole', h: 'restHalf', q: 'restQuarter', e: 'rest8th', s: 'rest16th' };

  /* ---------- основной рендер ---------- */
  function render(spec) {
    const uid = ++UID, ks = spec.key || 0, ts = spec.time || null, st = spec.staves, maxW = Math.max(spec.maxW || 0, 440) / SP;
    st.forEach(s => resolveStave(s, ks, ts));
    const ncol = Math.max.apply(null, st.map(s => s.items.length));
    const cw = [], acw = [];
    for (let c = 0; c < ncol; c++) {
      let w = 1, a = 0;
      st.forEach(s => { const iw = itemW(s.items[c], spec.spread); w = Math.max(w, iw.w); a = Math.max(a, iw.a); });
      cw[c] = w; acw[c] = a;
    }
    const clefW = c => (c === 'perc' ? 2.5 : 3.2);
    const ksN = Math.abs(ks), ksW = ksN ? ksN * 1.15 + 0.6 : 0;
    const tsStr = ts ? String(ts[0]).length + String(ts[1]).length : 0;
    const tsW = ts ? (Math.max(String(ts[0]).length, String(ts[1]).length) * 1.95 + 0.8) : 0;
    const brace = !!spec.brace, lead = (brace ? 2.2 : 0.6) + (spec.nameW || 0);
    const hdr = first => lead + Math.max.apply(null, st.map(s => clefW(s.clef || 'g'))) + ksW + (first ? tsW : 0) + 0.8;
    // вертикальные запасы по каждому стану
    const ta = [], ba = [];
    st.forEach((s, si) => {
      let pmin = 0, pmax = 8, topLab = false, labs = 0, dyn = false;
      s.items.forEach(it => {
        if (!it) return;
        if (it._n) it._n.forEach(n => { pmin = Math.min(pmin, n.p); pmax = Math.max(pmax, n.p); });
        if (it.top) topLab = true; if (it.dyn) dyn = true; if (it.lab) labs = Math.max(labs, [].concat(it.lab).length);
        if (it._n && it._n.length && !it._down && it.d !== 'w') { /* штиль вверх */ const top = it._n[it._n.length - 1].p + 7; pmax = Math.max(pmax, Math.min(top, 14) > 9 ? top : pmax); }
        if (it._n && it._n.length && it._down && it.d !== 'w') { const bt = it._n[0].p - 7; pmin = Math.min(pmin, bt < -1 ? bt : pmin); }
      });
      const ta1 = Math.max(2.4, (pmax - 8) / 2 + 1.4) + (topLab ? 1.7 : 0), ba1 = Math.max(2.4, (0 - pmin) / 2 + 1.4) + (dyn ? 2.2 : 0) + labs * 1.55 + (labs ? 0.3 : 0);
      if (s.share && si > 0) { ta[si - 1] = Math.max(ta[si - 1], ta1); ba[si - 1] = Math.max(ba[si - 1], ba1); ta.push(0); ba.push(0); } else { ta.push(ta1); ba.push(ba1); }
      s._dynRow = dyn; s._labH = labs ? labs * 1.55 + 0.3 : 0;
    });
    // разбивка на строки по тактам
    const lines = []; let idx = 0;
    while (idx < ncol) {
      const first = lines.length === 0; let width = hdr(first), j = idx, lastBar = -1;
      while (j < ncol && (j === idx || width + cw[j] <= maxW)) { width += cw[j]; const b = st[0].items[j]; if (b && b.bar) lastBar = j; j++; }
      if (j < ncol && lastBar >= idx && lastBar + 1 > idx && j - 1 !== lastBar) j = lastBar + 1;
      lines.push([idx, j]); idx = j;
    }
    // размеры
    let W = 0;
    lines.forEach((ln, li) => { let w = hdr(li === 0); for (let c = ln[0]; c < ln[1]; c++) w += cw[c]; W = Math.max(W, w + (spec.nums ? 2.6 : 0.8)); });
    if (lines.length === 1 && !spec.wide) W = Math.max(W, spec.minW || 12);
    W = Math.max(W, spec.minW || 0);
    let cursor = 0, out = '', rowsH = [];
    const hlIds = [];
    lines.forEach((ln, li) => {
      const first = li === 0, h0 = hdr(first);
      const tops = [], bots = []; let y = cursor;
      st.forEach((s, si) => {
        if (s.share && si > 0) { tops.push(tops[si - 1]); bots.push(bots[si - 1]); return; }
        y += ta[si] * SP; tops.push(y); bots.push(y + 4 * SP); y += 4 * SP + ba[si] * SP;
      });
      const lineH = y - cursor;
      // колонки: x-координаты
      const xs = []; let xx = h0 * SP;
      for (let c = ln[0]; c < ln[1]; c++) { xs[c] = xx; xx += cw[c] * SP; }
      const xEnd = Math.max(xx, (W - (spec.nums ? 2.2 : 0.4)) * SP);
      const lastBarX = xx;
      // соединение станов слева и брейс
      if (st.length > 1) { out += line(lead * SP - 0.2, tops[0], lead * SP - 0.2, bots[st.length - 1], 1.4); }
      if (brace && st.length > 1) { const H = bots[st.length - 1] - tops[0]; out += glyph('brace', (lead - 1.7) * SP, bots[st.length - 1], 1.5 * SP / 84, H / 997); }
      st.forEach((s, si) => {
        const clef = s.clef || 'g', top = tops[si], bot = bots[si], yOf = p => bot - p * SP / 2;
        if (!s.share) {
        // линии стана
        for (let i = 0; i < 5; i++) out += line(lead * SP - 0.2, top + i * SP, xEnd, top + i * SP, 1.1, ' opacity=".9"');
        // ключ
        let hx = lead * SP + 0.4 * SP;
        if (clef === 'g') out += glyph('gClef', hx, yOf(2));
        else if (clef === 'f') out += glyph('fClef', hx, yOf(6));
        else if(clef==='alto'||clef==='tenor')out+=glyph('cClef',hx,yOf(clef==='alto'?4:6));
        else out += glyph('percClef', hx + 0.2 * SP, yOf(4));
        hx += clefW(clef) * SP;
        // знаки при ключе
        if (ksN && clef !== 'perc') {
          const arr = KSPOS[clef][ks > 0 ? 's' : 'f'];
          for (let i = 0; i < ksN; i++) {
            const q = parse(arr[i]), p = dnum(q.L, q.o) - BOT[clef];
            out += glyph(ks > 0 ? 'accidentalSharp' : 'accidentalFlat', hx, yOf(p));
            hx += 1.15 * SP;
          }
          hx += 0.5 * SP;
        }
        if (first && ts) {
          const ns = String(ts[0]).split(''), ds = String(ts[1]).split('');
          let nx = hx; ns.forEach(c => { out += glyph('timeSig' + c, nx, yOf(6)); nx += gw('timeSig' + c); });
          let dx = hx; ds.forEach(c => { out += glyph('timeSig' + c, dx, yOf(2)); dx += gw('timeSig' + c); });
        }
        }
        // элементы
        for (let c = ln[0]; c < ln[1]; c++) {
          const it = s.items[c]; if (!it) continue;
          const x0 = xs[c], cwid = cw[c] * SP;
          if (it.bar) {
            if (s.share) continue;
            const bx = x0 + cwid / 2, yt = top, yb = bot;
            const yt2 = spec.connect ? tops[0] : yt, yb2 = spec.connect ? bots[st.length - 1] : yb;
            if (it.bar === 'end') { if (!spec.connect || si === 0) { out += line(bx - 2.2, yt2, bx - 2.2, yb2, 1.4) + rect(bx + 0.4, yt2 - 0.5, 3.2, yb2 - yt2 + 1); } }
            else if (it.bar === 'rs') { out += rect(x0 + 0.2 * SP, yt - 0.5, 3.2, 4 * SP + 1) + line(x0 + 0.2 * SP + 6, yt, x0 + 0.2 * SP + 6, yb, 1.2) + glyph('repeatDot', x0 + 0.2 * SP + 10, yOf(5)) + glyph('repeatDot', x0 + 0.2 * SP + 10, yOf(3)); }
            else if (it.bar === 're') { out += glyph('repeatDot', x0 + 0.1 * SP, yOf(5)) + glyph('repeatDot', x0 + 0.1 * SP, yOf(3)) + line(x0 + 2.3 * SP, yt, x0 + 2.3 * SP, yb, 1.2) + rect(x0 + 2.5 * SP, yt - 0.5, 3.2, 4 * SP + 1); }
            else if (!spec.connect || si === 0) out += line(bx, yt2, bx, yb2, 1.3);
            continue;
          }
          if (it.sp) continue;
          const hx0 = x0 + acw[c] * SP + 0.2 * SP, d = it.d || 'q';
          const id = 'nt' + uid + '_' + si + '_' + c; hlIds.push(id);
          let g = '<g id="' + id + '" class="nn' + (it.col ? ' ' + it.col : '') + '">';
          if (it.r) {
            const rn = REST[d];
            const yy = (d === 'w' ? yOf(6) : yOf(4)) + (s.stem === 'up' ? -1.4 * SP : s.stem === 'down' ? 1.4 * SP : 0);
            g += glyph(rn, hx0 + 0.3 * SP, yy);
            if (it.dot) g += glyph('augmentationDot', hx0 + 2.0 * SP, yOf(5));
          } else {
            const ns = it._n, hn = d === 'w' ? 'noteheadWhole' : d === 'h' ? 'noteheadHalf' : 'noteheadBlack';
            const headW = gw(hn), down = !!it._down, lead = it._secL ? headW : 0;
            ns.forEach(n => {
              const ny = yOf(n.p), xh = hx0 + lead + (n._dx || 0) * headW + (n._dx === -1 ? 0 : 0);
              if (n.p <= -2) for (let lp = -2; lp >= n.p; lp -= 2) g += line(xh - 0.45 * SP, yOf(lp), xh + headW + 0.45 * SP, yOf(lp), 1.4);
              if (n.p >= 10) for (let lp = 10; lp <= n.p; lp += 2) g += line(xh - 0.45 * SP, yOf(lp), xh + headW + 0.45 * SP, yOf(lp), 1.4);
              g += glyph(n.head === 'x' ? 'noteheadXBlack' : hn, xh, ny);
              if (n.acc) { const an = n.acc === '#' ? 'accidentalSharp' : n.acc === 'b' ? 'accidentalFlat' : n.acc === 'x' ? 'accidentalDoubleSharp' : 'accidentalNatural'; g += glyph(an, xh - gw(an) - 0.3 * SP, ny); }
              if (it.dot) g += glyph('augmentationDot', xh + headW + 0.55 * SP, n.p % 2 === 0 ? yOf(n.p + 1) : ny);
            });
            // штиль
            if (d !== 'w') {
              const lo = ns[0], hi = ns[ns.length - 1], sx = down ? hx0 + lead + 0.6 : hx0 + headW - 0.6;
              const yLo = yOf(lo.p), yHi = yOf(hi.p);
              let yEnd;
              if (it._g) {
                const gm = it._g.m; let ye;
                if (down) { ye = Math.max.apply(null, gm.map(m => yOf(m._n[0].p))) + 3.5 * SP; ye = Math.max(ye, yOf(4)); }
                else { ye = Math.min.apply(null, gm.map(m => yOf(m._n[m._n.length - 1].p))) - 3.5 * SP; ye = Math.min(ye, yOf(4)); }
                it._g._ye = ye; yEnd = ye;
              } else if (down) { yEnd = Math.min(yLo + 3.5 * SP, yLo + 3.5 * SP); yEnd = Math.max(yEnd, yOf(4)); }
              else { yEnd = yHi - 3.5 * SP; yEnd = Math.min(yEnd, yOf(4)); }
              g += line(sx, down ? yHi : yLo, sx, yEnd, 1.2);
              if (!it._g && (d === 'e' || d === 's')) {
                const fn = (d === 'e' ? 'flag8th' : 'flag16th') + (down ? 'Down' : 'Up');
                g += glyph(fn, sx - 0.6, yEnd);
              }
              it._sx = sx; it._ye = yEnd;
            }
            // артикуляция
            if (it.art) { const an2 = it.art === 'acc' ? 'articAccentAbove' : it.art === 'ferm' ? 'fermataAbove' : 'articStaccatoAbove', nA = down ? ns[ns.length - 1] : ns[0], ay = down ? yOf(nA.p) - 1.5 * SP : yOf(nA.p) + 1.5 * SP; g += glyph(an2, hx0 + headW / 2 - gw(an2) / 2, it.art === 'ferm' ? yOf(ns[ns.length - 1].p) - 2.2 * SP : ay); }
          }
          g += '</g>';
          out += g;
          // подписи
          const cx = hx0 + (it.r ? 0.9 * SP : gw(d === 'w' ? 'noteheadWhole' : 'noteheadBlack') / 2);
          if (it.top) out += text(cx, top - (ta[si] - 0) * SP + 1.35 * SP, it.top, SP * 1.25, 'tl');
          if (it.dyn) {
            const dd = it.dyn.split(''), nmz = ch => (ch === 'p' ? 'dynamicPiano' : ch === 'f' ? 'dynamicForte' : 'dynamicMezzo');
            const totW = dd.reduce((a2, ch) => a2 + gw(nmz(ch)) * 0.62, 0); let dxx = cx - totW / 2 + 0.3 * SP;
            const rowY = bot + (ba[si] - s._labH - 0.9) * SP;
            dd.forEach(ch => { out += glyph(nmz(ch), dxx, rowY); dxx += gw(nmz(ch)) * 0.62; });
          }
          if (it.lab) {
            const l0 = bot + (ba[si] - s._labH + 1.0) * SP;
            [].concat(it.lab).forEach((t, k) => { out += text(cx, l0 + k * 1.55 * SP, t, k === 0 ? SP * 1.15 : SP * 1.05, 'lb' + (it.col ? ' ' + it.col : '') + (k ? ' l2' : '')); });
          }
        }
        // балки и лиги — после элементов
        const done = new Set();
        for (let c = ln[0]; c < ln[1]; c++) {
          const it = s.items[c]; if (!it || !it._g || done.has(it._g) || it.bar) continue;
          const gm = it._g.m; done.add(it._g);
          const inLine = gm.filter(m => m._i >= ln[0] && m._i < ln[1]); if (inLine.length < 2) continue;
          const ye = it._g._ye, down = it._g.down, x1 = inLine[0]._sx, x2 = inLine[inLine.length - 1]._sx;
          const t = 0.5 * SP, dir = down ? -1 : 1;
          out += '<polygon fill="currentColor" points="' + f1(x1 - 0.6) + ',' + f1(ye) + ' ' + f1(x2 + 0.6) + ',' + f1(ye) + ' ' + f1(x2 + 0.6) + ',' + f1(ye + dir * t) + ' ' + f1(x1 - 0.6) + ',' + f1(ye + dir * t) + '"/>';
          // вторая балка для шестнадцатых
          let k = 0;
          while (k < inLine.length) {
            if (inLine[k].d !== 's') { k++; continue; }
            let m = k; while (m + 1 < inLine.length && inLine[m + 1].d === 's') m++;
            let xa = inLine[k]._sx, xb = inLine[m]._sx; if (m === k) { if (k > 0) xa = xb - 2.2 * SP; else xb = xa + 2.2 * SP; }
            const y2 = ye + dir * (t + 0.25 * SP);
            out += '<polygon fill="currentColor" points="' + f1(xa - 0.6) + ',' + f1(y2) + ' ' + f1(xb + 0.6) + ',' + f1(y2) + ' ' + f1(xb + 0.6) + ',' + f1(y2 + dir * t) + ' ' + f1(xa - 0.6) + ',' + f1(y2 + dir * t) + '"/>';
            k = m + 1;
          }
        }
        // лиги и дуги
        for (let c = ln[0]; c < ln[1] - 1; c++) {
          const it = s.items[c]; if (!it || !(it.tie || it.slur) || !it._n || !it._n.length) continue;
          let nx = c + 1; while (nx < ln[1] && (!s.items[nx] || s.items[nx].bar || s.items[nx].sp)) nx++;
          if (nx >= ln[1]) continue;
          const it2 = s.items[nx]; if (!it2 || !it2._n || !it2._n.length) continue;
          const xa = xs[c] + acw[c] * SP + 0.2 * SP + gw('noteheadBlack') * 0.6, xb = xs[nx] + acw[nx] * SP + 0.2 * SP + gw('noteheadBlack') * 0.4;
          const up = it._down, n1 = up ? it._n[it._n.length - 1] : it._n[0], n2 = up ? it2._n[it2._n.length - 1] : it2._n[0];
          const ya = yOf(n1.p) + (up ? -0.9 : 0.9) * SP, yb2 = yOf(n2.p) + (up ? -0.9 : 0.9) * SP, h = (up ? -1 : 1) * (it.slur ? 1.6 : 1.0) * SP;
          out += '<path d="M' + f1(xa) + ' ' + f1(ya) + ' C' + f1(xa + (xb - xa) * 0.25) + ' ' + f1(ya + h) + ' ' + f1(xa + (xb - xa) * 0.75) + ' ' + f1(yb2 + h) + ' ' + f1(xb) + ' ' + f1(yb2) + '" fill="none" stroke="currentColor" stroke-width="1.4"/>';
        }
        // номера линий справа
        if (spec.nums && si === 0 && li === 0) for (let i = 0; i < 5; i++) out += text(xEnd + 0.8 * SP, top + (4 - i) * SP + 3, String(i + 1), SP * 0.95, 'ln dim', 'start');
      });
      cursor += lineH + (li < lines.length - 1 ? 0.8 * SP : 0);
    });
    const H = Math.ceil(cursor + 0.6 * SP), Wp = Math.ceil(W * SP);
    const ar = ' role="img" aria-label="' + esc((spec.aria ? spec.aria + '. ' : '') + describe(spec)) + '"';
    return { svg: '<svg class="nt" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ' + Wp + ' ' + H + '"' + ar + ' style="max-width:' + Math.max(190, Math.round(Wp * (spec.zoom || 1.28))) + 'px">' + out + '</svg>', uid, W: Wp, H };
  }

  /* ---------- текстовое описание для скринридеров ---------- */
  const DN = { w: 'целая', h: 'половинная', q: 'четвертная', e: 'восьмая', s: 'шестнадцатая' };
  const DRN = { k: 'кик', s: 'снейр', h: 'хэт' };
  function describe(spec) {
    const ks = spec.key || 0, ts = spec.time, out = [];
    spec.staves.forEach((s, si) => {
      const cl = { alto:'альтовый ключ',tenor:'теноровый ключ',g: 'скрипичный ключ', f: 'басовый ключ', perc: 'ударный стан' }[s.clef || 'g'];
      let h = (spec.staves.length > 1 ? (s.share ? 'Второй голос' : 'Стан ' + (si + 1)) + ': ' : 'Нотный стан: ') + cl;
      if (!s.share) { if (ts) h += ', размер ' + ts[0] + ' на ' + ts[1]; if (ks) h += ', ' + Math.abs(ks) + (ks > 0 ? ' диез' : ' бемол') + (Math.abs(ks) > 1 && Math.abs(ks) < 5 ? 'а' : Math.abs(ks) >= 5 ? 'ов' : '') + ' при ключе'; }
      const w = [];
      s.items.forEach(it => {
        if (!it) return;
        if (it.bar) { w.push(it.bar === 'end' ? 'конец' : 'тактовая черта'); return; }
        if (it.sp) return;
        const dn = (DN[it.d || 'q'] || '') + (it.dot ? ' с точкой' : '');
        if (it.r) { w.push('пауза ' + dn); return; }
        if (!it._n) return;
        const nm = it.dr ? it.dr.split('').map(c => DRN[c]).join(' и ') : it._n.map(n => ruName(n.L, n.alt) + ' октавы ' + n.o).join(', ');
        w.push((it._n.length > 1 && !it.dr ? 'аккорд ' : '') + nm + ', ' + dn + (it.top ? ' (' + it.top + ')' : ''));
      });
      out.push(h + '. ' + w.join('; ') + '.');
    });
    const t = out.join(' ');
    return t.length > 700 ? t.slice(0, 697) + '…' : t;
  }

  /* ---------- события для проигрывания ---------- */
  function events(spec) {
    const ks = spec.key || 0, ts = spec.time || null, ev = [];
    spec.staves.forEach((s, si) => {
      resolveStave(s, ks, ts);
      let t = 0, prev = null;
      s.items.forEach((it, c) => {
        if (!it || it.bar || it.sp) return;
        if (it.r) { t += it._dur; prev = null; return; }
        if (prev && prev.tieNext && it._n.length && prev.n.length === it._n.length && it._n.every((n, i) => n.midi === prev.n[i].midi)) {
          prev.e.dur += it._dur; prev.tieNext = !!it.tie; ev.push({ t, hl: [si, c], nosound: true }); t += it._dur; return;
        }
        const e = { t, dur: it._dur, midi: it._n.map(n => n.midi).filter(Boolean), dr: it.dr, si, c, bass: (s.clef === 'f') };
        ev.push(e); prev = { e, n: it._n, tieNext: !!it.tie }; t += it._dur;
      });
    });
    return ev;
  }
  let timers = [];
  function voice(m, t, d, v) {
    A.voice({ midi: m, dur: d, wave: 'triangle', o2: 0.5, wave2: 'sawtooth', det: 4, cut: 3200, res: 1, fenv: 1, fd: 0.2, vol: v, a: 0.004, d: 0.3, s: 0.35, r: 0.25 }, t, A.out());
  }
  function stop() { timers.forEach(clearTimeout); timers = []; document.querySelectorAll('.nt .nn.play').forEach(e => e.classList.remove('play')); }
  function play(id) {
    const r = REG[id]; if (!r) return;
    stop(); A.init();
    const bpm = r.spec.bpm || 90, spb = 60 / bpm, t0 = A.now() + 0.08, ev = events(r.spec);
    let end = 0;
    ev.forEach(e => {
      const tt = t0 + e.t * spb;
      if (!e.nosound) {
        const nm = e.midi.length;
        if (e.dr) { if (e.dr.indexOf('k') >= 0) A.kick(tt, A.out(), 'tight', 1); if (e.dr.indexOf('s') >= 0) A.snare(tt, A.out(), 0.9); if (e.dr.indexOf('h') >= 0) A.hat(tt, A.out(), false, 0.7); }
        else e.midi.forEach(m => voice(m, tt, Math.max(0.12, e.dur * spb * 0.95), (e.bass ? 0.3 : 0.24) / Math.sqrt(nm)));
        const elId = 'nt' + r.uid + '_' + e.si + '_' + e.c;
        timers.push(setTimeout(() => { const el = document.getElementById(elId); if (el) { el.classList.add('play'); setTimeout(() => el.classList.remove('play'), Math.max(120, e.dur * spb * 900)); } }, (tt - A.now()) * 1000));
      }
      end = Math.max(end, e.t + (e.dur || 0));
    });
    if (r.spec.click) { const n = Math.ceil(end); for (let i = 0; i < n; i++) A.hat(t0 + i * spb, A.out(), false, i % (r.spec.click) === 0 ? 0.9 : 0.45); }
  }

  /* ---------- фигура для урока ---------- */
  function fig(spec, o) {
    o = o || {};
    const r = render(spec), id = 'f' + r.uid; REG[id] = { spec, uid: r.uid };
    return '<div class="ntfig">' + r.svg + (o.cap ? '<div class="cap">' + o.cap + '</div>' : '') + (o.play ? '<button class="chip on" data-a="ntplay" data-v="' + id + '">▶ ' + (o.play === true ? 'Послушать' : o.play) + '</button>' : '') + '</div>';
  }
  /* быстрый одноголосный стан: строка 'C4 D4 E4' */
  function mel(str, o) {
    o = o || {};
    const items = str.split(/\s+/).filter(Boolean).map(tok => {
      if (tok === '|') return { bar: 1 }; if (tok === '||') return { bar: 'end' };
      const m = /^([A-G][#bnx]?-?\d(?:\+[A-G][#bnx]?-?\d)*|R)(?::([whqes])(\.)?)?$/.exec(tok); if (!m) throw new Error('bad token ' + tok);
      const d = m[2] || o.d || 'q';
      if (m[1] === 'R') return { r: 1, d, dot: m[3] ? 1 : 0 };
      const k = m[1].split('+'); return { k: k.length > 1 ? k : k[0], d, dot: m[3] ? 1 : 0 };
    });
    return items;
  }

  /* ---------- клавиатура ---------- */
  function piano(o) {
    const lo = A.n2m(o.lo || 'C4'), hi = A.n2m(o.hi || 'B5'), hl = o.hl || {}, lab = o.lab || {}, WK = o.wk || 17, H = 66;
    const isBlk = m => [1, 3, 6, 8, 10].includes(((m % 12) + 12) % 12);
    let nw = 0, whites = [], blacks = [];
    for (let m = lo; m <= hi; m++) { if (!isBlk(m)) { whites.push({ m, x: nw * WK }); nw++; } }
    for (let m = lo; m <= hi; m++) if (isBlk(m)) { const prev = whites.find(w => w.m === m - 1); if (prev) blacks.push({ m, x: prev.x + WK - 5.5 }); }
    const nm = m => ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'][m % 12] + (Math.floor(m / 12) - 1);
    let s = '<svg class="nt pn" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ' + (nw * WK + 2) + ' ' + (H + 2) + '" style="max-width:' + Math.max(220, Math.round(nw * WK * 1.9)) + 'px" role="img" aria-label="' + esc('Клавиатура от ' + (o.lo || 'C4') + ' до ' + (o.hi || 'B5') + (Object.keys(hl).length ? '. Выделены: ' + Object.keys(hl).join(', ') : '')) + '">';
    whites.forEach(w => {
      const k = nm(w.m), c = hl[k]; const txt = lab[k] !== undefined ? lab[k] : (o.labels === 'all' ? k : (w.m % 12 === 0 && o.labels !== 'none' ? k : ''));
      s += '<rect x="' + (w.x + 1) + '" y="1" width="' + (WK - 0.6) + '" height="' + H + '" rx="2" fill="' + (c ? (c === 'ok' ? '#7bd88f' : '#ff4d3d') : '#e9edf3') + '" stroke="#0b0f16" stroke-width="1"/>';
      if (txt) s += '<text x="' + (w.x + WK / 2 + 0.5) + '" y="' + (H - 5) + '" font-size="7.2" text-anchor="middle" fill="' + (c ? '#fff' : '#445') + '" style="font-family:inherit;font-weight:600">' + esc(txt) + '</text>';
    });
    blacks.forEach(b => {
      const k = nm(b.m), c = hl[k], txt = lab[k];
      s += '<rect x="' + (b.x + 1) + '" y="1" width="11" height="' + Math.round(H * 0.6) + '" rx="1.5" fill="' + (c ? (c === 'ok' ? '#3fa86a' : '#ff4d3d') : '#10141c') + '" stroke="#000" stroke-width=".6"/>';
      if (txt) s += '<text x="' + (b.x + 6.5) + '" y="' + (Math.round(H * 0.6) - 4) + '" font-size="6" text-anchor="middle" fill="#fff" style="font-family:inherit">' + esc(txt) + '</text>';
    });
    return s + '</svg>';
  }
  function pfig(o, cap) { return '<div class="ntfig">' + piano(o) + (cap ? '<div class="cap">' + cap + '</div>' : '') + '</div>'; }

  window.NT = { describe, render, fig, pfig, piano, mel, play, stop, events, parse, ruName, RUN, REG, DUR, midiOf, dnum, BOT, keyAlt, SHARPS, FLATS };
})();
