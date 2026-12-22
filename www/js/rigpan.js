/* Michel — 3D-панели двух классических синтезаторов для студии: JUNO-106 и SH-101.
   Раскладка органов собрана по руководствам пользователя: ползунки, кнопки с лампами, переключатели, рычаг, дисплей патчей.
   Логотипов и фирменных надписей нет, только функциональные подписи. RigPan(H) -> { ensure, show, views, setP, setLed, press, display, ... } */
(function () {
  'use strict';
  window.RigPan = function (H) {
    const T = H.T, PI = Math.PI, rad = d => d * PI / 180;
    const { scene, mesh, hole, black, chrome, canvasTex, decal, touch, api, cam, cv, box, cyl } = H;
    const CT = window.RigSyn.CTL;

    const geoC = {}, rbc = (w, h, d, r) => { const k = [w, h, d, r].join(); return geoC[k] || (geoC[k] = new T.RoundedBoxGeometry(w, h, d, 3, r)); };
    const matC = {}, mat = (col, o) => { const k = col + JSON.stringify(o || {}); return matC[k] || (matC[k] = new T.MeshStandardMaterial(Object.assign({ color: col, roughness: 0.45, metalness: 0.1 }, o))); };
    const hex = s => parseInt(s.slice(1), 16);

    /* ---------- раскладка: координаты в «пикселях панели» (u вправо, v вниз), масштаб S единиц на пиксель ---------- */
    const LAY = {
      juno: { S: 0.0326, W: 1367, Hh: 385, face: '#1f2023', ink: '#ecece6', dim: '#a9abb2', body: 0x17181b, cheek: 0x0d0e10, cap: { lfo: '#6aa7d8', dco: '#e0a35e', hpf: '#c9c9c9', vcf: '#76c49a', vca: '#d98aa7', env: '#e3d06a', ch: '#a99be0', mem: '#9a9da6' } },
      sh: { S: 0.0265, W: 1640, Hh: 400, face: '#c9c8c1', ink: '#1d1e21', dim: '#55565b', body: 0x7d7e82, cheek: 0x3b3c40, cap: { mod: '#3d7fc4', vco: '#f4f1e8', mix: '#e0792f', vcf: '#35a67c', vca: '#c54a6c', env: '#2c2d31', mem: '#55575d' } }
    };
    const TOP = 72, BOT = 180;          // дорожки ползунков JUNO (v)
    const STOP = 70, SBOT = 225;        // дорожки ползунков SH-101
    // [id, u, подпись, секция]
    const JS = [['lfoRate', 34, 'RATE', 'lfo'], ['lfoDelay', 79, 'DELAY', 'lfo'], ['dcoLfo', 283, 'LFO', 'dco'], ['dcoPwm', 325, 'PWM', 'dco'], ['sub', 520, 'SUB', 'dco'], ['noise', 563, 'NOISE', 'dco'],
      ['vcfFreq', 685, 'FREQ', 'vcf'], ['vcfRes', 730, 'RES', 'vcf'], ['vcfEnv', 816, 'ENV', 'vcf'], ['vcfLfo', 859, 'LFO', 'vcf'], ['vcfKey', 902, 'KYBD', 'vcf'], ['vcaLevel', 1003, 'LEVEL', 'vca'],
      ['envA', 1055, 'A', 'env'], ['envD', 1099, 'D', 'env'], ['envS', 1142, 'S', 'env'], ['envR', 1185, 'R', 'env']];
    // [id, u, значения сверху вниз, подписи, секция, vt, vb]
    const JW = [['pwmMode', 370, [1, 0], ['LFO', 'MAN'], 'dco', 108, 158], ['hpf', 627, [3, 2, 1, 0], ['3', '2', '1', '0'], 'hpf', TOP + 6, BOT - 6], ['vcfPol', 772, [1, 0], ['INV', 'NORM'], 'vcf', 108, 158], ['vcaMode', 951, [1, 0], ['GATE', 'ENV'], 'vca', 108, 158]];
    // [id, u, v, подпись, секция, лампа]
    const JB = [['rng0', 142, 132, '16′', 'dco', 1], ['rng1', 184, 132, '8′', 'dco', 1], ['rng2', 225, 132, '4′', 'dco', 1], ['pulse', 419, 132, 'PULSE', 'dco', 1], ['saw', 462, 132, 'SAW', 'dco', 1],
      ['ch0', 1249, 132, 'OFF', 'ch', 1], ['ch1', 1289, 132, 'I', 'ch', 1], ['ch2', 1330, 132, 'II', 'ch', 1],
      ['kt', 29, 300, '', 'mem', 1], ['poly1', 75, 300, 'POLY 1', 'mem', 1], ['poly2', 116, 300, 'POLY 2', 'mem', 1], ['midi', 178, 300, 'MIDI CH', 'mem', 0], ['grp', 242, 300, '', 'mem', 0]];
    for (let i = 0; i < 8; i++) JB.push(['bank' + (i + 1), 297 + i * 41.6, 300, String(i + 1), 'mem', 1]);
    for (let i = 0; i < 8; i++) JB.push(['pat' + (i + 1), 779 + i * 41.1, 300, String(i + 1), 'mem', 1]);
    JB.push(['manual', 1128, 300, 'MANUAL', 'mem', 1], ['write', 1189, 300, 'WRITE', 'mem', 1], ['save', 1248, 300, 'SAVE', 'mem', 1], ['verify', 1289, 300, 'VERIFY', 'mem', 1], ['load', 1331, 300, 'LOAD', 'mem', 1]);
    const JHDR = [[14, 100, 'LFO', 'lfo'], [115, 585, 'DCO', 'dco'], [605, 650, 'HPF', 'hpf'], [663, 923, 'VCF', 'vcf'], [933, 1023, 'VCA', 'vca'], [1033, 1207, 'ENV', 'env'], [1222, 1357, 'CHORUS', 'ch']];
    const JHDR2 = [[29, 'KEY TRANSPOSE'], [95, 'ASSIGN MODE'], [178, 'MIDI'], [242, 'GROUP'], [442, 'BANK'], [683, 'PROGRAM NUMBER'], [923, 'PATCH'], [1128, 'MANUAL'], [1189, 'WRITE'], [1289, 'TAPE']];

    const SS = [['lfoRate', 218, 'RATE', 'mod'], ['vcoMod', 394, 'MOD', 'vco'], ['pw', 561, 'PW', 'vco'], ['sqLvl', 697, 'SQR', 'mix'], ['sawLvl', 743, 'SAW', 'mix'], ['subLvl', 788, 'SUB', 'mix'], ['noise', 922, 'NOISE', 'mix'],
      ['vcfFreq', 998, 'FREQ', 'vcf'], ['vcfRes', 1043, 'RES', 'vcf'], ['vcfEnv', 1107, 'ENV', 'vcf'], ['vcfMod', 1152, 'MOD', 'vcf'], ['vcfKey', 1197, 'KYBD', 'vcf'],
      ['envA', 1421, 'A', 'env'], ['envD', 1466, 'D', 'env'], ['envS', 1511, 'S', 'env'], ['envR', 1555, 'R', 'env']];
    const SW = [['pwMode', 617, [2, 1, 0], ['ENV', 'MAN', 'LFO'], 'vco', 90, 210], ['subWave', 845, [0, 1, 2], ['-1 SQ', '-2 SQ', '-2 PW'], 'mix', 90, 210], ['vcaMode', 1288, [1, 0], ['GATE', 'ENV'], 'vca', 120, 180], ['gateMode', 1364, [0, 1, 2], ['GATE+TRIG', 'GATE', 'LFO'], 'env', 90, 210]];
    const SB = [['power', 125, 335, 'POWER', 'mem', 1], ['load', 300, 335, 'LOAD', 'mem', 1], ['play', 348, 335, 'PLAY', 'mem', 1], ['down', 412, 335, 'DOWN', 'mem', 1], ['ud', 461, 335, 'U&D', 'mem', 1], ['up', 510, 335, 'UP', 'mem', 1], ['hold', 575, 335, 'HOLD', 'mem', 1], ['kt', 642, 335, 'KEY TRANSPOSE', 'mem', 1]];
    const SHDR = [[60, 340, 'MODULATOR  /  VCO', 'vco'], [672, 960, 'SOURCE MIXER', 'mix'], [975, 1220, 'VCF', 'vcf'], [1262, 1320, 'VCA', 'vca'], [1340, 1590, 'ENV', 'env']];
    const SHDR2 = [[324, 'SEQUENCER'], [461, 'ARPEGGIO'], [575, ''], [642, ''], [125, '']];

    /* вспомогательная графика текстур */
    const text = (g, s, x, y, sz, col, al, wt) => { g.fillStyle = col; g.font = (wt || 700) + ' ' + (sz || 10) + 'px RobotoV, Roboto, sans-serif'; g.textAlign = al || 'center'; g.textBaseline = 'middle'; g.fillText(s, x, y); };
    const wave = (g, k, cx, cy, s, col) => {
      g.strokeStyle = col; g.lineWidth = 1.6; g.beginPath();
      if (k === 0) { g.moveTo(cx - s, cy + s * 0.5); g.lineTo(cx - s / 2, cy - s * 0.5); g.lineTo(cx + s / 2, cy + s * 0.5); g.lineTo(cx + s, cy - s * 0.5); }
      else if (k === 1) { g.moveTo(cx - s, cy + s * 0.5); g.lineTo(cx - s, cy - s * 0.5); g.lineTo(cx, cy - s * 0.5); g.lineTo(cx, cy + s * 0.5); g.lineTo(cx + s, cy + s * 0.5); g.lineTo(cx + s, cy - s * 0.5); }
      else if (k === 2) { const y = [0.3, -0.5, 0.1, -0.2, 0.5]; y.forEach((v, i) => { const x0 = cx - s + i * s * 0.4; i ? g.lineTo(x0, cy + v * s) : g.moveTo(x0, cy + v * s); g.lineTo(x0 + s * 0.4, cy + v * s); }); }
      else { let sd = 5; for (let i = 0; i <= 10; i++) { sd = (sd * 16807) % 2147483647; const y = ((sd / 2147483647) - 0.5) * s; const x0 = cx - s + i * s * 0.2; i ? g.lineTo(x0, cy + y) : g.moveTo(x0, cy + y); } }
      g.stroke();
    };
    const ringTicks = (g, cx, cy, r, angs, col, labs, sz) => angs.forEach((a, i) => {
      const s = Math.sin(rad(a)), c = -Math.cos(rad(a)); g.strokeStyle = col; g.lineWidth = 1.4; g.beginPath(); g.moveTo(cx + s * (r + 3), cy + c * (r + 3)); g.lineTo(cx + s * (r + 8), cy + c * (r + 8)); g.stroke();
      if (labs && labs[i]) { if (typeof labs[i] === 'number') wave(g, labs[i] - 1, cx + s * (r + 19), cy + c * (r + 19), 6, col); else text(g, labs[i], cx + s * (r + 17), cy + c * (r + 17), sz || 9, col); }
    });
    const ticks = (g, u, v0, v1, col) => { for (let i = 0; i <= 10; i++) { const v = v1 + (v0 - v1) * i / 10; g.strokeStyle = col; g.lineWidth = i % 5 ? 0.9 : 1.5; g.beginPath(); g.moveTo(u - 16, v); g.lineTo(u - (i % 5 ? 12 : 9), v); g.stroke(); } };
    const swLabels = (g, c, u, vt, vb, labs, col, sz) => {
      const n = labs.length; const off = c.S < 0.03 ? 30 : 22; text(g, labs[0], u, vt - off, sz || 10, col); text(g, labs[n - 1], u, vb + off, sz || 10, col);
      for (let i = 1; i < n - 1; i++) text(g, labs[i], u + 14, vt + (vb - vt) * i / (n - 1), (sz || 10) - 1, col, 'left');
      g.strokeStyle = col; g.lineWidth = 1; for (let i = 0; i < n; i++) { const v = vt + (vb - vt) * i / (n - 1); g.beginPath(); g.moveTo(u - 14, v); g.lineTo(u - 10, v); g.stroke(); }
    };

    function drawJuno(g) {
      const c = LAY.juno, ink = c.ink, dim = c.dim;
      g.fillStyle = c.face; g.fillRect(0, 0, c.W, c.Hh); g.strokeStyle = ink; g.lineWidth = 1.5; g.strokeRect(5, 5, c.W - 10, c.Hh - 10);
      JHDR.forEach(h => { const col = c.cap[h[3]]; text(g, h[2], (h[0] + h[1]) / 2, 20, 12, ink, 'center', 800); g.fillStyle = col; g.fillRect(h[0], 30, h[1] - h[0], 3); });
      g.strokeStyle = dim; g.lineWidth = 1; g.beginPath(); g.moveTo(12, 205); g.lineTo(c.W - 12, 205); g.stroke();
      JS.forEach(s => { ticks(g, s[1], TOP, BOT, dim); text(g, s[2], s[1], 50, 9.5, ink); });
      JW.forEach(s => { swLabels(g, c, s[1], s[5], s[6], s[3], ink, 9.5); });
      text(g, 'RANGE', 183, 50, 9.5, ink); text(g, 'WAVEFORM', 440, 50, 9.5, ink); text(g, 'PWM MODE', 370, 50, 8.5, ink);
      text(g, 'POLARITY', 772, 50, 9, ink); text(g, 'ENV / GATE', 951, 50, 9, ink);
      JB.forEach(b => { if (b[3]) text(g, b[3], b[1], b[2] + (b[2] > 200 ? 36 : 33), b[3].length > 5 ? 8.5 : 9.5, ink); });
      text(g, '8′ = нормальная высота', 183, 178, 8, dim);
      JHDR2.forEach(h => { if (h[1] === 'KEY TRANSPOSE') { text(g, 'KEY', h[0] + 6, 216, 8.5, ink, 'center', 800); text(g, 'TRANSPOSE', h[0] + 6, 228, 8, ink, 'center', 800); } else text(g, h[1], h[0], 222, h[1].length > 9 ? 8.5 : 9.5, ink, 'center', 800); });
      text(g, 'A', 221, 262, 10, ink); text(g, 'B', 263, 262, 10, ink);
      text(g, 'JUNO-106  ·  6-VOICE PROGRAMMABLE POLYPHONIC', 20, 376, 8.5, dim, 'left');
      g.fillStyle = '#0a0a0b'; g.fillRect(643, 252, 80, 56); g.strokeStyle = dim; g.strokeRect(643, 252, 80, 56);
    }
    function drawSH(g) {
      const c = LAY.sh, ink = c.ink, dim = c.dim;
      g.fillStyle = c.face; g.fillRect(0, 0, c.W, c.Hh); g.strokeStyle = ink; g.lineWidth = 1.5; g.strokeRect(5, 5, c.W - 10, c.Hh - 10);
      SHDR.forEach(h => { text(g, h[2], (h[0] + h[1]) / 2, 20, 12, ink, 'center', 800); g.fillStyle = c.cap[h[3]]; g.fillRect(h[0], 30, h[1] - h[0], 3.5); });
      g.strokeStyle = dim; g.lineWidth = 1; g.beginPath(); g.moveTo(12, 262); g.lineTo(c.W - 12, 262); g.stroke();
      SS.forEach(s => { ticks(g, s[1], STOP, SBOT, dim); text(g, s[2], s[1], SBOT + 22, 9.5, ink); });
      SW.forEach(s => { swLabels(g, c, s[1], s[5], s[6], s[3], ink, s[3][0].length > 6 ? 8.5 : 9.5); });
      text(g, 'PWM MODE', 617, 44, 9, ink); text(g, 'SUB WAVE', 845, 44, 9, ink); text(g, 'ENV / GATE', 1288, 44, 9, ink); text(g, 'GATE / TRIG', 1364, 44, 9, ink);
      // ручка TUNE и два круговых переключателя
      ringTicks(g, 128, 118, 30, [...Array(11)].map((_, i) => -150 + 30 * i), dim, ['-', '', '', '', '', '0', '', '', '', '', '+'], 10); text(g, 'TUNE', 128, 172, 9.5, ink);
      ringTicks(g, 303, 118, 28, [-75, -25, 25, 75], ink, [1, 2, 3, 4]); text(g, 'WAVE FORM', 303, 172, 9.5, ink);
      ringTicks(g, 478, 118, 28, [-75, -25, 25, 75], ink, ["16′", "8′", "4′", "2′"], 9); text(g, 'RANGE', 478, 172, 9.5, ink);
      text(g, 'LFO / CLK', 218, 56, 8.5, ink);
      SB.forEach(b => text(g, b[3], b[1], b[2] + 34, b[3].length > 6 ? 8.5 : 9.5, ink));
      SHDR2.forEach(h => { if (h[1]) text(g, h[1], h[0], 270, 9.5, ink, 'center', 800); });
      text(g, 'SH-101  ·  MONOPHONIC', 20, 385, 8.5, dim, 'left');
    }

    /* ---------- элементы ---------- */
    const EL = { juno: {}, sh: {} }, GR = {}, AUX = {}, built = {}, VW = {};
    const hb = (geo, parent, x, y, z, data) => H.hitbox(geo, parent, x, y, z, Object.assign({ pan: 1 }, data));

    function addSlider(g, kind, id, x, ztop, len, col) {
      const ctl = CT[kind][id];
      mesh(rbc(0.34, 0.3, len + 1.1, 0.14), hole, g, x, 0.1, ztop + len / 2, false);
      const cap = new T.Group(); g.add(cap);
      mesh(rbc(1.0, 0.8, 1.5, 0.16), mat(hex(col)), cap, 0, 0.45, 0); mesh(new T.BoxGeometry(0.86, 0.05, 0.1), mat(0xffffff, { roughness: 0.3 }), cap, 0, 0.87, 0, false);
      const set = v => { const t = (v - ctl.min) / (ctl.max - ctl.min); cap.position.set(x, 0, ztop + (1 - t) * len); touch(true); };
      hb(new T.BoxGeometry(1.35, 1.4, len + 1.8), g, x, 0.7, ztop + len / 2, { t: 'psl', id, g: kind });
      EL[kind][id] = { type: 'sl', set, a: new T.Vector3(x, 0.5, ztop + len), b: new T.Vector3(x, 0.5, ztop), grp: g, ctl, hit: new T.Vector3(x, 0.7, ztop + len / 2), pos: () => new T.Vector3(x, 1.0, cap.position.z), rr: 1.35 }; set(ctl.def);
    }
    function addSwitch(g, kind, id, x, ztop, len, vals, col) {
      const n = vals.length, ctl = CT[kind][id];
      mesh(rbc(0.42, 0.3, len + 1.0, 0.16), hole, g, x, 0.1, ztop + len / 2, false);
      const cap = new T.Group(); g.add(cap); mesh(rbc(0.95, 0.85, 1.0, 0.2), mat(hex(col)), cap, 0, 0.45, 0); mesh(new T.BoxGeometry(0.8, 0.05, 0.1), mat(0xffffff, { roughness: 0.3 }), cap, 0, 0.9, 0, false);
      const set = v => { const i = Math.max(0, vals.indexOf(Math.round(v))); cap.position.set(x, 0, ztop + len * i / (n - 1)); touch(true); };
      hb(new T.BoxGeometry(1.45, 1.5, len + 1.8), g, x, 0.7, ztop + len / 2, { t: 'psw', id, g: kind });
      EL[kind][id] = { type: 'sw', set, vals, a: new T.Vector3(x, 0.5, ztop), b: new T.Vector3(x, 0.5, ztop + len), grp: g, ctl, hit: new T.Vector3(x, 0.7, ztop + len / 2), pos: () => new T.Vector3(x, 1.0, cap.position.z), rr: 1.25 }; set(ctl.def);
    }
    function addButton(g, kind, id, x, z, w, d, col, led) {
      const cap = mesh(rbc(w, 0.7, d, 0.16), mat(hex(col), { roughness: 0.5 }), g, x, 0.35, z);
      let lm = null;
      if (led) { lm = new T.MeshStandardMaterial({ color: 0x2a1410, emissive: led === 2 ? 0x58ff7a : 0xff3a1a, emissiveIntensity: 0, roughness: 0.3 }); mesh(rbc(0.6, 0.14, 0.22, 0.05), lm, g, x, 0.08, z - d / 2 - 0.62, false); }
      hb(new T.BoxGeometry(Math.max(w + 0.2, 1.3), 1.4, d + (led ? 1.3 : 0.5)), g, x, 0.7, z - (led ? 0.3 : 0), { t: 'pbt', id, g: kind });
      EL[kind][id] = { type: 'bt', grp: g, cap, led: lm, press: dn => { cap.position.y = 0.35 - (dn ? 0.2 : 0); touch(true); }, hit: new T.Vector3(x, 0.7, z), pos: () => new T.Vector3(x, 1.0, z - (led ? 0.3 : 0)), rr: Math.max(w, d) / 2 + 0.7 };
    }
    function addLed(g, kind, id, x, z, green) {
      const lm = new T.MeshStandardMaterial({ color: 0x2a1410, emissive: green ? 0x58ff7a : 0xff3a1a, emissiveIntensity: 0, roughness: 0.3 });
      mesh(rbc(0.6, 0.14, 0.22, 0.05), lm, g, x, 0.08, z, false); EL[kind][id] = { type: 'led', grp: g, led: lm };
    }
    function addKnob(g, kind, id, x, z, r, angs) {
      const kg = H.makeKnob(g, r, x, z, true), ctl = CT[kind][id];
      const set = v => { const a = angs ? angs[Math.max(0, Math.min(angs.length - 1, Math.round(v)))] : -150 + 300 * (v - ctl.min) / (ctl.max - ctl.min); kg.rotation.y = -rad(a); touch(true); };
      hb(cyl(Math.max(1.0, r * 1.35), Math.max(1.0, r * 1.35), 2, 12), g, x, 0.8, z, { t: angs ? 'prot' : 'pkn', id, g: kind });
      EL[kind][id] = { type: angs ? 'rot' : 'kn', grp: g, set, ctl, hit: new T.Vector3(x, 0.8, z), pos: () => new T.Vector3(x, 1.2, z), rr: r * 1.25 + 0.5 }; set(ctl.def);
    }
    function addLever(g, kind, x, z) {
      mesh(rbc(7.8, 0.25, 2.5, 0.55), hole, g, x, 0.08, z, false);
      const lg = new T.Group(); lg.position.set(x, 0, z); g.add(lg);
      mesh(cyl(0.6, 0.7, 0.5, 24), black, lg, 0, 0.3, 0); mesh(cyl(0.2, 0.24, 1.5, 12), chrome, lg, 0, 1.1, 0);
      mesh(new T.SphereGeometry(0.66, 20, 14), mat(0x1c1d21, { roughness: 0.35 }), lg, 0, 2.0, 0); mesh(new T.BoxGeometry(0.1, 0.05, 0.9), mat(0xf4f4f0), lg, 0, 2.66, 0, false);
      hb(cyl(1.1, 1.1, 2.8, 10), lg, 0, 1.3, 0, { t: 'plev', id: 'lever', g: kind });
      EL[kind].lever = { type: 'lev', x, z, grp: g, move: (bx, my) => { lg.position.set(x + bx * 3.0, 0, z - my * 0.9); touch(true); }, hit: new T.Vector3(x, 1.3, z) };
    }
    /* дисплей с семисегментными знаками */
    const SEG = { 0: 'abcdef', 1: 'bc', 2: 'abdeg', 3: 'abcdg', 4: 'bcfg', 5: 'acdfg', 6: 'acdefg', 7: 'abc', 8: 'abcdefg', 9: 'abcdfg', A: 'abcefg', B: 'cdefg', C: 'adef', P: 'abefg', r: 'eg', '-': 'g', ' ': '', H: 'bcefg', t: 'defg', E: 'adefg', L: 'def', o: 'cdeg', F: 'aefg', d: 'bcdeg', n: 'ceg' };
    function addDisplay(g, kind, x, z) {
      const c = document.createElement('canvas'); c.width = 240; c.height = 120; const tex = new T.CanvasTexture(c); tex.colorSpace = T.SRGBColorSpace; tex.anisotropy = 4;
      const m = new T.Mesh(new T.PlaneGeometry(2.55, 1.27), new T.MeshBasicMaterial({ map: tex, toneMapped: false })); m.rotation.x = -PI / 2; m.position.set(x, 0.1, z); g.add(m);
      const show = s => {
        const k = c.getContext('2d'); k.fillStyle = '#0a0a0b'; k.fillRect(0, 0, 240, 120); s = String(s).padEnd(3).slice(0, 3);
        for (let i = 0; i < 3; i++) {
          const ch = SEG[s[i]] !== undefined ? SEG[s[i]] : '', X = 20 + i * 72, Y = 18, w = 52, h = 84, t = 9;
          const R = { a: [X + t, Y, w - 2 * t, t], b: [X + w - t, Y + t, t, h / 2 - t - 2], c: [X + w - t, Y + h / 2 + 2, t, h / 2 - t - 2], d: [X + t, Y + h - t, w - 2 * t, t], e: [X, Y + h / 2 + 2, t, h / 2 - t - 2], f: [X, Y + t, t, h / 2 - t - 2], g: [X + t, Y + h / 2 - t / 2, w - 2 * t, t] };
          Object.keys(R).forEach(k2 => { k.fillStyle = ch.indexOf(k2) >= 0 ? '#ff5a2c' : '#2b100b'; k.fillRect.apply(k, R[k2]); });
        }
        tex.needsUpdate = true; touch();
      };
      EL[kind].display = { type: 'disp', show }; show('   ');
    }

    /* ---------- сборка ---------- */
    function frameGroup(kind) {
      const c = LAY[kind], g = new T.Group(); g.position.set(0, 5.6, -17); g.rotation.x = rad(35); g.visible = false; scene.add(g);
      mesh(rbc(45.8, 2.6, 14.2, 0.25), mat(c.body, { roughness: 0.6, metalness: 0.3 }), g, 0, -1.34, 0);
      [-1, 1].forEach(sd => mesh(rbc(1.1, 3.6, 15, 0.3), mat(c.cheek, { roughness: 0.7, metalness: 0.3 }), g, sd * 23.4, -1, 0));
      const tex = canvasTex(c.W * 2, c.Hh * 2, (k) => { k.scale(2, 2); (kind === 'juno' ? drawJuno : drawSH)(k); });
      const face = decal(c.W * c.S, c.Hh * c.S, tex, g, 0, 0.02, 0, 0.8);
      face.material.color.setHex(kind === 'juno' ? 0x6a6a6a : 0x7a7a7a); face.material.emissive.setHex(0xffffff); face.material.emissiveMap = tex; face.material.emissiveIntensity = kind === 'juno' ? 0.42 : 0.3;
      return g;
    }
    const AUXL = {
      juno: { sl: [['bendDco', -4.0, 'DCO'], ['bendVcf', -1.5, 'VCF'], ['bendLfo', 1.0, 'LFO']], sw: [['portaSw', 3.9, [1, 0], ['ON', 'OFF'], -0.3, 1.4]], cap: 'lfo' },
      sh: { sl: [['bendVco', -4.0, 'VCO'], ['bendVcf', -1.5, 'VCF'], ['lfoMod', 1.0, 'LFO MOD']], sw: [['portaMode', 3.6, [0, 1, 2], ['AUTO', 'OFF', 'ON'], -1.0, 2.2, 1], ['transpose', 5.0, [2, 1, 0], ['H', 'M', 'L'], -1.0, 2.2, 1]], cap: 'mod' }
    };
    function drawAux(kind) {
      const c = LAY[kind], K = 80, W = 11.4, D = 13.0, A = AUXL[kind];
      return canvasTex(W * K, D * K, g => {
        g.scale(K, K); g.translate(W / 2, D / 2);
        g.fillStyle = c.face; g.fillRect(-W / 2, -D / 2, W, D); g.strokeStyle = c.ink; g.lineWidth = 0.04; g.strokeRect(-W / 2 + 0.12, -D / 2 + 0.12, W - 0.24, D - 0.24);
        const t = (s, x, y, sz, col, al) => text(g, s, x, y, sz || 0.42, col || c.ink, al);
        [['volume', -2.8], ['porta', 2.8]].forEach(k => {
          for (let i = 0; i <= 10; i++) { const a = rad(-150 + 30 * i), s = Math.sin(a), co = -Math.cos(a), r = 1.2; g.strokeStyle = c.dim; g.lineWidth = i % 5 ? 0.03 : 0.05; g.beginPath(); g.moveTo(k[1] + s * r, -4.8 + co * r); g.lineTo(k[1] + s * (r + 0.28), -4.8 + co * (r + 0.28)); g.stroke(); }
          t(k[0] === 'volume' ? 'VOLUME' : 'PORTAMENTO', k[1], -3.05, 0.4);
        });
        t('0', -3.8, -3.9, 0.3, c.dim); t('10', -1.8, -3.9, 0.3, c.dim);
        t('BENDER SENS', -1.5, -2.45, 0.38, c.ink, 'center'); g.fillStyle = c.cap[A.cap]; g.fillRect(-4.9, -2.2, 6.9, 0.08);
        A.sl.forEach(s => { for (let i = 0; i <= 10; i++) { const z = 1.9 - 3.4 * i / 10; g.strokeStyle = c.dim; g.lineWidth = i % 5 ? 0.025 : 0.045; g.beginPath(); g.moveTo(s[1] - 0.95, z); g.lineTo(s[1] - (i % 5 ? 0.7 : 0.55), z); g.stroke(); } t(s[2], s[1], 3.2, s[2].length > 4 ? 0.34 : 0.4); });
        A.sw.forEach(s => {
          const n = s[2].length; t(s[3][0], s[1], s[4] - 0.7, 0.36); t(s[3][n - 1], s[1], s[4] + s[5] + 0.75, 0.36); for (let i = 1; i < n - 1; i++) t(s[3][i], s[6] ? s[1] - 0.7 : s[1] + 0.8, s[4] + s[5] * i / (n - 1), 0.32, c.ink, s[6] ? 'right' : 'left');
          t(s[0] === 'portaSw' ? 'PORTA' : s[0] === 'portaMode' ? 'PORTA' : 'TRANSP', s[1], 3.2, s[0] === 'transpose' ? 0.26 : 0.3);
        });
        g.strokeStyle = c.dim; g.lineWidth = 0.03; g.beginPath(); g.moveTo(-3.4, 3.7); g.lineTo(5.2, 3.7); g.stroke(); t('BENDER', -4.3, 3.7, 0.36, c.ink);
      });
    }
    function buildAux(kind) {
      const c = LAY[kind], A = AUXL[kind], g = new T.Group(); g.position.set(-19.4, 0, -3.3); g.visible = false; scene.add(g);
      mesh(rbc(11.8, 1.4, 13.4, 0.3), mat(c.body, { roughness: 0.6, metalness: 0.3 }), g, 0, 0.7, 0);
      const pg = new T.Group(); pg.position.y = 1.4; g.add(pg);
      const face = decal(11.4, 13.0, drawAux(kind), pg, 0, 0.02, 0, 0.8); face.material.color.setHex(0x6a6a6a); face.material.emissive.setHex(0xffffff); face.material.emissiveMap = face.material.map; face.material.emissiveIntensity = 0.4;
      addKnob(pg, kind, 'volume', -2.8, -4.8, 1.0); addKnob(pg, kind, 'porta', 2.8, -4.8, 1.0);
      A.sl.forEach(s => addSlider(pg, kind, s[0], s[1], -1.5, 3.4, c.cap[A.cap]));
      A.sw.forEach(s => addSwitch(pg, kind, s[0], s[1], s[4], s[5], s[2], c.cap[A.cap]));
      addLever(pg, kind, 0, 5.1);
      AUX[kind] = g; return pg;
    }
    function build(kind) {
      if (built[kind]) return; built[kind] = 1;
      const c = LAY[kind], g = frameGroup(kind); GR[kind] = g;
      const X = u => (u - c.W / 2) * c.S, Z = v => (v - c.Hh / 2) * c.S;
      if (kind === 'juno') {
        JS.forEach(s => addSlider(g, kind, s[0], X(s[1]), Z(TOP), (BOT - TOP) * c.S, c.cap[s[3]]));
        JW.forEach(s => addSwitch(g, kind, s[0], X(s[1]), Z(s[5]), (s[6] - s[5]) * c.S, s[2], c.cap[s[4]]));
        JB.forEach(b => { const cl = b[0] === 'write' ? '#b94a3c' : b[4] === 'mem' ? '#8d9098' : c.cap[b[4]]; addButton(g, kind, b[0], X(b[1]), Z(b[2]), 1.05, 1.05, cl, b[5] ? (/save|verify|load/.test(b[0]) ? 2 : 1) : 0); });
        addLed(g, kind, 'grpA', X(221), Z(280)); addLed(g, kind, 'grpB', X(263), Z(280));
        addDisplay(g, kind, X(683), Z(280));
      } else {
        SS.forEach(s => addSlider(g, kind, s[0], X(s[1]), Z(STOP), (SBOT - STOP) * c.S, c.cap[s[3]]));
        SW.forEach(s => addSwitch(g, kind, s[0], X(s[1]), Z(s[5]), (s[6] - s[5]) * c.S, s[2], s[4] === 'env' ? '#2c2d31' : '#3a3b40'));
        addKnob(g, kind, 'tune', X(128), Z(118), 0.82); addKnob(g, kind, 'lfoWave', X(303), Z(118), 0.72, [-75, -25, 25, 75]); addKnob(g, kind, 'range', X(478), Z(118), 0.72, [-75, -25, 25, 75]);
        SB.forEach(b => addButton(g, kind, b[0], X(b[1]), Z(b[2]), 1.1, 1.0, b[0] === 'power' ? '#b2392c' : '#4a4c52', b[5] ? 1 : 0));
        addLed(g, kind, 'rate', X(218), Z(38));
      }
      const pg = buildAux(kind);
      // виды камеры
      const Hh = c.Hh, W = c.W, pb = (u1, u2, v1, v2) => ({ pts: box(g, X(u1), X(u2), 0, 1.4, Z(v1), Z(v2)), pitch: 56 });
      const ab = () => ({ pts: box(AUX[kind], -6.2, 6.2, 0, 3, -6.8, 6.8), pitch: 62 });
      if (kind === 'juno') Object.assign(VW, { jall: pb(0, W, 0, Hh), jdco: pb(5, 600, 0, 205), jvcf: pb(600, 1035, 0, 205), jenv: pb(1030, W, 0, 205), jmem: pb(0, 625, 205, Hh), jmem2: pb(600, W, 205, Hh), jctl: ab() });
      else Object.assign(VW, { sall: pb(0, W, 0, Hh), svco: pb(55, 700, 0, 262), smix: pb(655, 1240, 0, 262), senv: pb(1240, W, 0, 262), sbtn: pb(80, 700, 255, Hh), sctl: ab() });
    }

    /* ---------- жесты ---------- */
    const v3 = new T.Vector3();
    function scr(grp, local) {
      grp.updateWorldMatrix(true, false); v3.copy(local); grp.localToWorld(v3); v3.project(cam); const r = cv.getBoundingClientRect();
      return { x: r.left + (v3.x + 1) / 2 * r.width, y: r.top + (1 - v3.y) / 2 * r.height };
    }
    let lastTap = { id: '', t: 0 }, lev = { kind: null, x: 0, y: 0, hold: false };
    function down(h, p) {
      const kind = h.g, el = EL[kind][h.id]; p.el = el; p.kind = kind; p.id = h.id;
      if (h.t === 'psl' || h.t === 'psw') {
        const A = scr(el.grp, el.a), B = scr(el.grp, el.b), len = Math.hypot(B.x - A.x, B.y - A.y) || 1;
        p.L = Math.max(len, h.t === 'psw' ? 70 : 110); p.dx = (B.x - A.x) / len; p.dy = (B.y - A.y) / len; p.v0 = api.pGet(h.id);
        if (h.t === 'psw') p.i0 = Math.max(0, el.vals.indexOf(Math.round(p.v0)));
        api.pStart(h.id);
      } else if (h.t === 'pkn' || h.t === 'prot') { p.v0 = api.pGet(h.id); api.pStart(h.id); }
      else if (h.t === 'pbt') { el.press(true); api.pBtn(h.id, true); }
      else if (h.t === 'plev') {
        const O = scr(el.grp, el.hit), X = scr(el.grp, el.hit.clone().add(new T.Vector3(3.0, 0, 0))), F = scr(el.grp, el.hit.clone().add(new T.Vector3(0, 0, -0.9)));
        p.ax = X.x - O.x; p.ay = X.y - O.y; p.bx = F.x - O.x; p.by = F.y - O.y; lev = { kind, x: 0, y: 0, hold: true };
        const la = Math.hypot(p.ax, p.ay), lb = Math.hypot(p.bx, p.by); p.sx = Math.max(1, 80 / (la || 1)); p.sf = Math.max(1, 50 / (lb || 1));
      }
    }
    function move(p, e) {
      const t = p.k, el = p.el;
      if (t === 'psl') {
        if (!p.moved) return; const d = (e.clientX - p.x0) * p.dx + (e.clientY - p.y0) * p.dy;
        api.pSet(p.id, p.v0 + d / p.L * (el.ctl.max - el.ctl.min));
      } else if (t === 'psw') {
        if (!p.moved) return; const d = (e.clientX - p.x0) * p.dx + (e.clientY - p.y0) * p.dy, n = el.vals.length, i = Math.max(0, Math.min(n - 1, Math.round(p.i0 + d / (p.L / (n - 1)))));
        api.pSet(p.id, el.vals[i]);
      } else if (t === 'pkn') {
        if (!p.moved) return; const up = (p.y0 - e.clientY) + (e.clientX - p.x0) * 0.5; api.pSet(p.id, p.v0 + up / 170 * (el.ctl.max - el.ctl.min));
      } else if (t === 'prot') {
        if (!p.moved) return; const up = (p.y0 - e.clientY) + (e.clientX - p.x0) * 0.5; api.pSet(p.id, p.v0 + Math.round(up / 34));
      } else if (t === 'plev') {
        const dx = e.clientX - p.x0, dy = e.clientY - p.y0, det = p.ax * p.by - p.ay * p.bx;
        let nx = 0, nf = 0; if (Math.abs(det) > 1) { nx = (dx * p.by - dy * p.bx) / det; nf = (p.ax * dy - p.ay * dx) / det; } else nx = dx / (Math.hypot(p.ax, p.ay) || 1);
        lev.x = Math.max(-1, Math.min(1, nx / p.sx)); lev.y = Math.max(0, Math.min(1, nf / p.sf)); el.move(lev.x, lev.y); api.lever(lev.x, lev.y);
      }
    }
    function up(p, tap) {
      const t = p.k, el = p.el, now = Date.now();
      if (t === 'psl' || t === 'pkn') {
        if (tap) { if (lastTap.id === p.id && (p.t0 || now) - lastTap.t < 450) { api.pReset(p.id); lastTap = { id: '', t: 0 }; } else lastTap = { id: p.id, t: now }; }
        api.pEnd(p.id);
      } else if (t === 'psw') {
        if (tap) { const n = el.vals.length, i = el.vals.indexOf(Math.round(api.pGet(p.id))); api.pSet(p.id, el.vals[(i + 1) % n]); }
        api.pEnd(p.id);
      } else if (t === 'prot') { if (tap) api.pSet(p.id, (Math.round(p.v0) + 1) % (el.ctl.max + 1)); api.pEnd(p.id); }
      else if (t === 'pbt') { el.press(false); api.pBtn(p.id, false); }
      else if (t === 'plev') { lev.hold = false; }
    }
    function tick() {
      if (!lev.kind || lev.hold || (!lev.x && !lev.y)) return;
      lev.x = Math.abs(lev.x) < 0.02 ? 0 : lev.x * 0.55; lev.y = Math.abs(lev.y) < 0.02 ? 0 : lev.y * 0.55;
      EL[lev.kind].lever.move(lev.x, lev.y); api.lever(lev.x, lev.y);
    }

    let curKind = null;
    return {
      ensure: build, views: () => VW,
      show(kind) { curKind = kind; Object.keys(GR).forEach(k => { GR[k].visible = k === kind; AUX[k].visible = k === kind; }); touch(true); },
      setP(kind, id, v) { const e = EL[kind] && EL[kind][id]; if (e && e.set) e.set(v); },
      setLed(kind, id, v) { const e = EL[kind] && EL[kind][id]; if (e && e.led) { const x = v ? 0.25 + Math.min(1, v) * 2.2 : 0; if (e.led.emissiveIntensity !== x) { e.led.emissiveIntensity = x; touch(); } } },
      press(kind, id, d) { const e = EL[kind] && EL[kind][id]; if (e && e.press) e.press(d); },
      display(kind, s) { const e = EL[kind] && EL[kind].display; if (e) e.show(s); },
      setLever(kind, x, y) { const e = EL[kind] && EL[kind].lever; if (e) e.move(x, y); },
      down, move, up, tick,
      screenOf(kind, id) { const e = EL[kind] && EL[kind][id]; return e && e.hit && e.grp ? scr(e.grp, e.hit) : null; },
      group: kind => GR[kind], elGrp: (kind, id) => EL[kind][id],
      worldOf(kind, id) { const e = EL[kind] && EL[kind][id]; if (!e || !e.pos || !e.grp) return null; e.grp.updateWorldMatrix(true, false); const p = e.pos(); e.grp.localToWorld(p); const q = e.grp.quaternion.clone(); e.grp.getWorldQuaternion(q); return { x: p.x, y: p.y, z: p.z, r: e.rr || 1.2, q }; },
      has: (kind, id) => !!(EL[kind] && EL[kind][id])
    };
  };
})();
