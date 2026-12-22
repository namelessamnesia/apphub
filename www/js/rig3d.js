/* Michel — 3D-студия: модели K-2 MkII (раскладка панели по руководству), клавиатуры и драм-машины + управление пальцами.
   Rig3D(host, api) -> объект с методами обновления. Звук и состояние живут в rig.js. */
(function () {
  'use strict';
  window.Rig3D = function (host, api) {
    const T = window.THREE, D = window.K2D;
    const PI = Math.PI, rad = d => d * PI / 180;
    const renderer = new T.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.outputColorSpace = T.SRGBColorSpace; renderer.toneMapping = T.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.05;
    renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap; renderer.shadowMap.autoUpdate = false;
    const cv = renderer.domElement; cv.className = 'rig-cv'; host.appendChild(cv);

    const scene = new T.Scene();
    const cam = new T.PerspectiveCamera(32, 1, 1, 900);
    const pm = new T.PMREMGenerator(renderer); const envRT = pm.fromScene(new T.RoomEnvironment(), 0.04); scene.environment = envRT.texture; scene.environmentIntensity = 0.45; pm.dispose();
    scene.add(new T.HemisphereLight(0xfff4e6, 0x20242c, 0.75));
    const sun = new T.DirectionalLight(0xfff0dd, 2.1); sun.position.set(-28, 52, 30); sun.castShadow = true;
    sun.shadow.mapSize.set(2048, 2048); Object.assign(sun.shadow.camera, { left: -45, right: 45, top: 45, bottom: -45, near: 10, far: 140 }); sun.shadow.bias = -0.0006; sun.shadow.normalBias = 0.04;
    scene.add(sun);

    let dirty = true, shadowDirty = true, dead = false;
    const touch = sh => { dirty = true; if (sh) shadowDirty = true; };

    /* ---------- материалы и помощники ---------- */
    const mats = {};
    const M = (name, o) => mats[name] || (mats[name] = new T.MeshStandardMaterial(o));
    const black = M('black', { color: 0x151619, roughness: 0.55, metalness: 0.35 });
    const knobBody = M('knobBody', { color: 0x1b1c20, roughness: 0.34, metalness: 0.2 });
    const knobCap = new T.MeshStandardMaterial({ color: 0x1b1c20, roughness: 0.55, metalness: 0.2 });
    const knobMark = new T.MeshStandardMaterial({ color: 0xf4f4f0, roughness: 0.4 });
    const chrome = M('chrome', { color: 0xc9ccd2, roughness: 0.22, metalness: 1 });
    const hole = M('hole', { color: 0x050506, roughness: 0.9 });

    function mesh(geo, mat, parent, x, y, z, cast) {
      const m = new T.Mesh(geo, mat); m.position.set(x || 0, y || 0, z || 0); if (cast !== false) m.castShadow = true; m.receiveShadow = true; if (parent) parent.add(m); return m;
    }
    const rbox = (w, h, d, r) => new T.RoundedBoxGeometry(w, h, d, 3, r);
    const geoCache = {};
    const cyl = (rt, rb, h, seg) => { const k = [rt, rb, h, seg].join(); return geoCache[k] || (geoCache[k] = new T.CylinderGeometry(rt, rb, h, seg || 28)); };

    function canvasTex(w, h, draw) {
      const c = document.createElement('canvas'); c.width = w; c.height = h; draw(c.getContext('2d'), w, h);
      const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; t.anisotropy = Math.min(8, renderer.capabilities.getMaxAnisotropy()); return t;
    }
    function decal(w, h, tex, parent, x, y, z, rough) {
      const m = mesh(new T.PlaneGeometry(w, h), new T.MeshStandardMaterial({ map: tex, transparent: true, roughness: rough === undefined ? 0.6 : rough, metalness: 0.05 }), parent, x, y, z, false);
      m.rotation.x = -PI / 2; return m;
    }
    const wood = canvasTex(256, 256, (g, w, h) => {
      g.fillStyle = '#8a4d22'; g.fillRect(0, 0, w, h);
      let s = 7; const r = () => (s = (s * 16807) % 2147483647) / 2147483647;
      for (let i = 0; i < 240; i++) { g.strokeStyle = 'rgba(' + (r() < 0.5 ? '50,22,6,' : '190,125,70,') + (0.08 + r() * 0.3) + ')'; g.lineWidth = 0.5 + r() * 2.5; const y = r() * h; g.beginPath(); g.moveTo(0, y); g.bezierCurveTo(w * 0.3, y + r() * 14 - 7, w * 0.6, y + r() * 14 - 7, w, y + r() * 10 - 5); g.stroke(); }
    });
    const woodMat = new T.MeshStandardMaterial({ map: wood, roughness: 0.55 });

    const hits = [];                       // то, до чего можно дотронуться
    let curG = 'k2', kind = 'k2';          // к какому синту относятся новые зоны касания; какой синт сейчас на сцене
    function hitbox(geo, parent, x, y, z, data) {
      data.g = data.g || curG;
      const m = new T.Mesh(geo, M('invisible', { visible: false })); m.position.set(x, y, z); m.userData = data; parent.add(m); hits.push(m); return m;
    }

    /* =================== K-2 =================== */
    const S = 0.024, PX = 972, PY = 380;
    const lx = px => (px - PX) * S, lz = py => (py - PY) * S;
    const synth = new T.Group(); synth.position.set(0, 5.6, -17); synth.rotation.x = rad(35); scene.add(synth);

    // корпус и боковины
    mesh(rbox(43, 2.6, 14.2, 0.25), black, synth, 0, -1.34, 0);
    [-1, 1].forEach(sd => {
      mesh(rbox(1.1, 3.6, 15, 0.3), M('cheek', { color: 0x0d0e10, roughness: 0.7, metalness: 0.4 }), synth, sd * 21.9, -1, 0);
      [-4.5, -1.5, 1.5, 4.5].forEach(z => mesh(cyl(0.28, 0.28, 0.35, 16), chrome, synth, sd * 22.5, -1, z).rotation.z = PI / 2);
    });
    // подставка из дерева
    const stand = new T.Group(); stand.position.set(0, 0, -17); scene.add(stand);
    [-1, 1].forEach(sd => {
      const sh = new T.Shape(); sh.moveTo(-5.4, 0); sh.lineTo(6.4, 0); sh.lineTo(6.4, 1.0); sh.lineTo(-5.4, 8.6); sh.closePath();
      const g = new T.ExtrudeGeometry(sh, { depth: 1, bevelEnabled: true, bevelSize: 0.12, bevelThickness: 0.12, bevelSegments: 2 });
      const uv = g.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) / 12, uv.getY(i) / 12);
      const m = mesh(g, woodMat, stand, sd * 19 + 0.5, 0, 0); m.rotation.y = -PI / 2;
    });
    mesh(rbox(39, 0.7, 1, 0.2), woodMat, stand, 0, 0.9, 5.4);

    function drawPanel(g) {
      const K = 2; g.scale(K, K); g.translate(-91, -96);
      g.fillStyle = '#0e0f11'; g.fillRect(91, 96, 1762, 568);
      g.strokeStyle = '#ecece6'; g.fillStyle = '#ecece6'; g.lineCap = 'butt';
      const line = (x1, y1, x2, y2, w) => { g.lineWidth = w || 2; g.beginPath(); g.moveTo(x1, y1); g.lineTo(x2, y2); g.stroke(); };
      const text = (t, x, y, sz, al, wt) => { g.font = (wt || 700) + ' ' + (sz || 13) + "px RobotoV, Roboto, sans-serif"; g.textAlign = al || 'center'; g.textBaseline = 'middle'; g.fillText(t, x, y); };
      g.lineWidth = 2; g.strokeRect(96, 101, 1752, 558);
      // разделители секций
      [[282, 110, 282, 160], [282, 262, 282, 392], [282, 482, 282, 505], [282, 520, 282, 650], [446, 110, 446, 391], [566, 110, 566, 391], [566, 399, 566, 649], [687, 110, 687, 290], [687, 399, 687, 649], [807, 110, 807, 290]].forEach(l => line(l[0], l[1], l[2], l[3]));
      line(115, 511, 438, 511); line(446, 397, 809, 397, 5); line(446, 397, 446, 649, 5); line(807, 299, 1049, 299, 5); line(807, 299, 807, 649, 2); line(1048, 110, 1048, 299, 5); line(815, 224, 1040, 224);
      line(927, 306, 927, 649); line(1048, 345, 1048, 649); line(1169, 128, 1169, 631); line(1176, 436, 1828, 436, 3);
      [['VOLTAGE CONTROLLED', 'OSCILLATOR 1', 146], ['VOLTAGE CONTROLLED', 'OSCILLATOR 2', 301], ['VOLTAGE', 'CONTROLLED', 583, 'HIGHPASS FILTER'], ['VOLTAGE', 'CONTROLLED', 704, 'LOWPASS FILTER'], ['FREQUENCY', 'MODULATION', 471], ['CUTOFF FREQUENCY', 'MODULATION', 574], ['CUTOFF FREQUENCY', 'MODULATION', 695], ['MODULATION', 'GENERATOR', 833], ['ENVELOPE', 'GENERATOR 1', 954], ['ENVELOPE', 'GENERATOR 2', 1073]].forEach(h => {
        const y = h[2] === 471 || h[2] === 574 || h[2] === 695 ? 411 : h[2] === 833 || h[2] === 954 ? 312 : 115; text(h[0], h[2], y, 12.5, 'left', 800); text(h[1], h[2], y + 12.5, 12.5, 'left', 800); if (h[3]) text(h[3], h[2], y + 25, 12.5, 'left', 800);
      });
      text('VCO MIXER', 506, 115, 13, 'center', 800); text('MIDI IN', 867, 128, 12, 'center', 800); text('K-2 MK II', 985, 178, 25, 'center', 900); text('SEMI-MODULAR', 985, 201, 10);
      text('VOLTAGE CONTROLLED AMPLIFIER', 927, 238, 12, 'center', 800); line(855, 262, 903, 262, 1.5); line(951, 262, 1000, 262, 1.5); g.lineWidth = 2; g.beginPath(); g.moveTo(903, 250); g.lineTo(951, 262); g.lineTo(903, 274); g.closePath(); g.stroke(); text('EG 2 & EXT', 927, 289, 10);

      // шкалы вокруг ручек: угол от «12 часов»
      const scaleRing = (cx, cy, r, labs, angs) => {
        angs.forEach((a, i) => { const s = Math.sin(rad(a)), c = -Math.cos(rad(a)); line(cx + s * (r + 3), cy + c * (r + 3), cx + s * (r + 9), cy + c * (r + 9), 1.6); if (labs[i] !== '') text(labs[i], cx + s * (r + 17), cy + c * (r + 17), 11.5); });
      };
      const zt = (cx, cy, r) => scaleRing(cx, cy, r, ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '10'], [...Array(11)].map((_, i) => -150 + 30 * i));
      const pm5 = (cx, cy, r) => scaleRing(cx, cy, r, ['-5', '-4', '-3', '-2', '-1', '0', '+1', '+2', '+3', '+4', '+5'], [...Array(11)].map((_, i) => -150 + 30 * i));
      KN.forEach(k => {
        const c = D.ctl(k[0]), [x, y, r, label] = [k[1], k[2], k[3], k[4]];
        if (k[0] === 'vco1wave') scaleRing(x, y, r, ['╱╲', '╲|', '⊓⊔', '≋'], [-48, -16, 16, 48]);
        else if (k[0] === 'vco2wave') scaleRing(x, y, r, ['╲|', '⊓⊔', '⊓_', 'RING'], stepAng(c));
        else if (k[0] === 'vco1scale') scaleRing(x, y, r, ["32'", "16'", "8'", "4'"], stepAng(c));
        else if (k[0] === 'vco2scale') scaleRing(x, y, r, ["16'", "8'", "4'", "2'"], stepAng(c));
        else if (k[0] === 'vco2pitch' || k[0] === 'tune') pm5(x, y, r);
        else if (k[0] === 'mgWave') scaleRing(x, y, r, ['╲', '╱╲', '╱'], [-120, 0, 120]);
        else zt(x, y, r);
        text(label, x, y + r + (r > 30 ? 26 : 23), 10.5, 'center', 800);
      });
      text('SYNC', 281, 250, 10); text('VCO 1▸2', 281, 261, 9); text('ON', 281, 168, 9); text('OFF', 281, 240, 9);
      text('FM', 281, 480, 10); text('VCO 1▸2', 281, 491, 9); text('ON', 281, 403, 9); text('OFF', 281, 469, 9);
      text('REV 2', 686, 295, 9); text('REV 1', 686, 359, 9); text('FILTER TYPE', 686, 370, 9);
      // блок-схема и гнёзда
      [['VOLTAGE|CONTROLLED|OSCILLATOR 1', 1190, 60], ['VOLTAGE|CONTROLLED|OSCILLATOR 2', 1267, 60], ['VCO|MIXER', 1345, 30], ['VOLTAGE|CONTROLLED|HP FILTER', 1393, 60], ['VOLTAGE|CONTROLLED|LP FILTER', 1470, 60], ['VOLTAGE|CONTROLLED|AMPLIFIER', 1547, 60]].forEach(b => {
        g.lineWidth = 1.5; g.strokeRect(b[1], 123, b[2], 32); const L = b[0].split('|'); L.forEach((t, i) => text(t, b[1] + b[2] / 2, 139 + (i - (L.length - 1) / 2) * 9, 8, 'center', 800));
        if (b[1] < 1547) line(b[1] + b[2], 139, b[1] + b[2] + (b[1] === 1190 || b[1] === 1267 || b[1] === 1393 || b[1] === 1470 ? 17 : 18), 139, 1.5);
      });
      line(1607, 139, 1625, 139, 1.5);
      JK.forEach(j => { if (j[3]) text(j[3], j[1], j[2] - 25, 10, 'center', 800); if (j[4]) text(j[4], j[1], j[2] + 25, 8.5); });
      [['MODULATION|GENERATOR', 1225, 278], ['ENVELOPE|GENERATOR 1', 1413, 278], ['ENVELOPE|GENERATOR 2', 1520, 278], ['SAMPLE|& HOLD', 1231, 396], ['NOISE|GENERATOR', 1563, 396], ['BAND PASS|FILTER', 1386, 475], ['F–V|CONVERTER', 1507, 475], ['ENVELOPE|FOLLOWER', 1628, 475]].forEach(b => {
        g.lineWidth = 1.5; g.strokeRect(b[1], b[2], 58, 32); b[0].split('|').forEach((t, i) => text(t, b[1] + 29, b[2] + 11 + i * 11, 8.5, 'center', 800));
      });
      line(1219, 492, 1262, 492, 1.3); g.beginPath(); g.moveTo(1264, 479); g.lineTo(1298, 492); g.lineTo(1264, 505); g.closePath(); g.stroke(); text('AMP', 1275, 492, 8); line(1298, 492, 1338, 492, 1.3); line(1374, 492, 1386, 492, 1.3); line(1444, 492, 1460, 492, 1.3); line(1494, 492, 1507, 492, 1.3); line(1565, 492, 1581, 492, 1.3); line(1616, 492, 1628, 492, 1.3); line(1686, 492, 1705, 492, 1.3);
      line(1415, 397, 1449, 412, 1.3); line(1449, 412, 1415, 427, 1.3); line(1415, 397, 1415, 427, 1.3); text('VCA', 1428, 412, 8);
      text('EXTERNAL SIGNAL PROCESSOR', 1356, 447, 12.5, 'center', 800); text('VOLUME', 1683, 128, 12, 'center', 800); text('ON', 1619, 251, 9);
      // винты
      [[127, 116], [127, 643], [785, 116], [785, 643], [1157, 116], [1157, 643], [1815, 116], [1815, 643]].forEach(p => { g.fillStyle = '#b9bcc2'; g.beginPath(); g.arc(p[0], p[1], 10, 0, 7); g.fill(); g.strokeStyle = '#333'; line(p[0] - 5, p[1] - 5, p[0] + 5, p[1] + 5, 2); line(p[0] + 5, p[1] - 5, p[0] - 5, p[1] + 5, 2); g.strokeStyle = g.fillStyle = '#ecece6'; });
    }

    const stepAng = c => c.id === 'vco1scale' ? [-48, -16, 16, 48] : c.id === 'vco2scale' ? [-45, -15, 15, 45] : [-50, -18, 18, 50];
    const angOf = (c, v) => c.kind === 'step' ? stepAng(c)[Math.round(v)] : c.id === 'vco1wave' ? -48 + 96 * v / 10 : -150 + 300 * (v - c.min) / (c.max - c.min);
    /* ручки: id, x, y (в координатах чертежа), радиус, подпись */
    const KN = [
      ['vco1wave', 199, 202, 34, 'WAVEFORM'], ['pw', 199, 317, 26, 'PW'], ['vco1scale', 199, 437, 34, 'SCALE'], ['porta', 199, 574, 25, 'PORTAMENTO'],
      ['vco2wave', 363, 202, 34, 'WAVEFORM'], ['vco2pitch', 363, 317, 26, 'PITCH'], ['vco2scale', 363, 437, 34, 'SCALE'], ['tune', 363, 574, 25, 'MASTER TUNE'],
      ['mix1', 506, 202, 25, 'VCO 1 LEVEL'], ['mix2', 506, 327, 25, 'VCO 2 LEVEL'],
      ['hpc', 626, 202, 34, 'CUTOFF FREQUENCY'], ['hpp', 626, 327, 25, 'PEAK'], ['lpc', 747, 202, 34, 'CUTOFF FREQUENCY'], ['lpp', 747, 327, 25, 'PEAK'],
      ['fmMG', 506, 475, 25, 'MG/T.EXT'], ['fmEG1', 506, 574, 25, 'EG1/EXT'], ['hpMG', 626, 475, 25, 'MG/T.EXT'], ['hpEG2', 626, 574, 25, 'EG2/EXT'], ['lpMG', 747, 475, 25, 'MG/T.EXT'], ['lpEG2', 747, 574, 25, 'EG2/EXT'],
      ['mgWave', 867, 475, 25, 'WAVE FORM'], ['mgFreq', 867, 574, 25, 'FREQUENCY'],
      ['eg1d', 987, 377, 25, 'DELAY TIME'], ['eg1a', 987, 475, 25, 'ATTACK TIME'], ['eg1r', 987, 574, 25, 'RELEASE TIME'],
      ['eg2h', 1108, 180, 25, 'HOLD TIME'], ['eg2a', 1108, 278, 25, 'ATTACK TIME'], ['eg2d', 1108, 377, 25, 'DECAY TIME'], ['eg2s', 1108, 475, 25, 'SUSTAIN LEVEL'], ['eg2r', 1108, 574, 25, 'RELEASE TIME'],
      ['vol', 1683, 196, 36, ''],
      ['sigLevel', 1232, 574, 25, 'SIGNAL LEVEL'], ['lowCut', 1361, 574, 25, 'LOW CUT FREQ'], ['highCut', 1490, 574, 25, 'HIGH CUT FREQ'], ['cvAdj', 1618, 574, 25, 'CV ADJUST'], ['thresh', 1747, 574, 25, 'THRESHOLD LEVEL']
    ];
    /* гнёзда: id, x, y, подпись сверху, подпись снизу */
    const JK = [
      ['total', 1201, 207, 'TOTAL', '-5~+5 V'], ['freq', 1287, 207, 'FREQ', '-5~+5 V'], ['ext', 1352, 207, 'EXT SIGNAL IN', '3 Vpp MAX'], ['cutHP', 1419, 207, 'CUTOFF FREQ', '-5~+5 V'], ['cutLP', 1489, 207, 'CUTOFF FREQ', '-5~+5 V'], ['igain', 1572, 207, 'INITIAL GAIN', '0~+5 V'],
      ['sigout', 1786, 174, 'SIGNAL OUT'], ['phones', 1786, 232, 'PHONES'],
      ['pwm', 1201, 295, 'PWM IN'], ['mg_a', 1321, 295, 'OUT', '╲ ╱╲ ╱'], ['eg1', 1382, 295, 'OUT'], ['eg2', 1490, 295, 'OUT'], ['eg2r', 1599, 295, 'REV OUT'], ['vtrig', 1660, 295, 'TRIG IN'], ['hzv', 1723, 295, 'CV IN Hz/V'], ['kbd', 1786, 295, 'CV OUT'],
      ['shClk', 1262, 353, 'CLOCK'], ['mg_p', 1321, 353, '', '⊓⊔⊓'], ['eg1r', 1382, 353, 'REV OUT'], ['vcaCtl', 1442, 353, 'CONTROL'], ['eg1trig', 1536, 353, 'EG1 TRIG IN'], ['strig', 1641, 353, 'TRIG IN', 'GND'], ['voct', 1723, 353, 'CV IN V/Oct'], ['trig', 1786, 353, 'TRIG OUT'],
      ['shIn', 1201, 412, 'IN'], ['sh', 1321, 412, 'OUT'], ['vcaIn', 1382, 412, 'IN'], ['vcaOut', 1476, 412, 'OUT'], ['pink', 1536, 412, 'PINK'], ['white', 1649, 412, 'WHITE'], ['trigsw', 1723, 412, 'TRIG SW OUT'],
      ['espIn', 1201, 492, 'SIGNAL IN'], ['espPre', 1357, 492, 'OUT'], ['espPost', 1477, 492, 'OUT'], ['espFV', 1598, 492, 'CV OUT'], ['espEnv', 1723, 492, 'ENV OUT'], ['espTrig', 1786, 492, 'TRIG OUT']
    ];

    const panelTex = canvasTex(3524, 1136, drawPanel);
    const face = decal(1762 * S, 568 * S, panelTex, synth, lx(972), 0.02, lz(380), 0.8);
    face.material.color.setHex(0x6a6a6a); face.material.emissive.setHex(0xffffff); face.material.emissiveMap = panelTex; face.material.emissiveIntensity = 0.42;

    // ручки
    const knobs = {};
    const ribGeo = {};
    function makeKnob(parent, r, x, z, big) {
      const g = new T.Group(); g.position.set(x, 0, z); parent.add(g);
      const h = big ? 1.0 : 0.82;
      mesh(cyl(r * 1.04, r * 1.12, 0.22, 36), knobBody, g, 0, 0.11, 0);
      // рифлёное тело
      const key = r.toFixed(3) + h;
      if (!ribGeo[key]) {
        const sh = new T.Shape(), n = 22;
        for (let i = 0; i <= n * 2; i++) { const a = i / (n * 2) * PI * 2, rr = r * (i % 2 ? 0.9 : 0.97); i ? sh.lineTo(Math.cos(a) * rr, Math.sin(a) * rr) : sh.moveTo(rr, 0); }
        ribGeo[key] = new T.ExtrudeGeometry(sh, { depth: h, bevelEnabled: true, bevelSize: 0.05, bevelThickness: 0.06, bevelSegments: 1 }); ribGeo[key].rotateX(-PI / 2);
      }
      mesh(ribGeo[key], knobBody, g, 0, 0.2, 0);
      mesh(cyl(r * 0.72, r * 0.76, 0.16, 32), knobCap, g, 0, h + 0.3, 0, false);
      mesh(new T.BoxGeometry(r * 0.17, 0.08, r * 0.9), knobMark, g, 0, h + 0.4, -r * 0.48, false);
      return g;
    }
    KN.forEach(k => {
      const c = D.ctl(k[0]), r = k[3] * S * 0.9, g = makeKnob(synth, r, lx(k[1]), lz(k[2]), k[3] > 30);
      knobs[k[0]] = g;
      hitbox(cyl(Math.max(1.0, r * 1.35), Math.max(1.0, r * 1.35), 2, 12), synth, lx(k[1]), 0.8, lz(k[2]), { t: 'knob', id: c.id });
    });
    // переключатели
    const sws = {};
    [['sync', 281, 204], ['fm', 281, 437], ['ftype', 686, 327]].forEach(s => {
      mesh(rbox(19 * S, 0.3, 47 * S, 0.08), hole, synth, lx(s[1]), 0.1, lz(s[2]));
      sws[s[0]] = mesh(rbox(15 * S, 0.8, 20 * S, 0.08), chrome, synth, lx(s[1]), 0.45, lz(s[2]));
      sws[s[0]].userData.z0 = lz(s[2]);
      hitbox(new T.BoxGeometry(1.4, 1.6, 1.8), synth, lx(s[1]), 0.6, lz(s[2]), { t: 'sw', id: s[0] });
    });
    // гнёзда
    const jacks = {};
    const nut = new T.TorusGeometry(15 * S, 0.09, 8, 28), rim = new T.TorusGeometry(10 * S, 0.07, 8, 24);
    JK.forEach(j => {
      const x = lx(j[1]), z = lz(j[2]), out = D.jack(j[0]).dir === 'out';
      mesh(nut, chrome, synth, x, 0.1, z, false).rotation.x = -PI / 2;
      mesh(cyl(13 * S, 13 * S, 0.1, 6), chrome, synth, x, 0.06, z, false);
      mesh(cyl(8 * S, 8 * S, 0.12, 20), hole, synth, x, 0.12, z, false);
      mesh(rim, M(out ? 'jOut' : 'jIn', { color: out ? 0xff8a3d : 0x4fb8ff, emissive: out ? 0x5a2400 : 0x003a5a, roughness: 0.4 }), synth, x, 0.17, z, false).rotation.x = -PI / 2;
      jacks[j[0]] = new T.Vector3(x, 0.2, z);
      hitbox(cyl(0.72, 0.72, 1.4, 10), synth, x, 0.5, z, { t: 'jack', id: j[0] });
    });
    // TRIG SW, MIDI, лампочки
    const trigBtn = mesh(rbox(24 * S, 0.6, 24 * S, 0.1), M('trig', { color: 0xc22418, roughness: 0.4 }), synth, lx(1786), 0.3, lz(412));
    hitbox(new T.BoxGeometry(1.3, 1.6, 1.3), synth, lx(1786), 0.6, lz(412), { t: 'trig' });
    mesh(cyl(33 * S, 33 * S, 0.3, 32), chrome, synth, lx(867), 0.14, lz(178)); mesh(cyl(27 * S, 27 * S, 0.32, 32), hole, synth, lx(867), 0.15, lz(178), false);
    [-2, -1, 0, 1, 2].forEach(i => mesh(cyl(0.09, 0.09, 0.34, 10), chrome, synth, lx(867) + Math.sin(i * PI / 4) * 0.42, 0.16, lz(178) + Math.cos(i * PI / 4) * 0.42, false));
    const leds = {};
    [['mg', 867, 377, 0xffb02e], ['eg1', 1048, 334, 0xffb02e], ['on', 1619, 232, 0xffa200], ['peak', 1657, 448, 0xff3020], ['trig', 1786, 448, 0x52ff7a]].forEach(l => {
      const m = new T.MeshStandardMaterial({ color: 0x2a1c10, emissive: l[3], emissiveIntensity: l[0] === 'on' ? 1.6 : 0.05, roughness: 0.3 });
      mesh(new T.SphereGeometry(8 * S, 14, 10), m, synth, lx(l[1]), 0.1, lz(l[2]), false); leds[l[0]] = m;
    });
    // пометки выбранной ручки и гнезда
    const ring = (col, r) => { const m = new T.Mesh(new T.TorusGeometry(r, 0.09, 8, 40), new T.MeshBasicMaterial({ color: col })); m.rotation.x = -PI / 2; m.visible = false; synth.add(m); return m; };
    const selRing = ring(0xff4d3d, 1), pendRing = ring(0xffffff, 0.55);
    /* кольца-подсказки для уроков: до трёх штук, пульсируют вокруг нужных органов панели */
    const focusRings = [0, 1, 2].map(() => { const m = new T.Mesh(new T.TorusGeometry(1, 0.1, 8, 48), new T.MeshBasicMaterial({ color: 0xffc23d, transparent: true, depthTest: false })); m.renderOrder = 60; m.visible = false; scene.add(m); return m; });
    const qFlat = (() => { const o = new T.Group(); o.rotation.x = -PI / 2; return o.quaternion.clone(); })();   // T.Quaternion нет в урезанной сборке three
    let focusSet = null;
    const clearFocus = () => { focusSet = null; focusRings.forEach(m => { m.visible = false; }); touch(); };

    /* ---------- кабели ---------- */
    const cableGroup = new T.Group(); synth.add(cableGroup);
    const CAB = [0xd62c20, 0xf2c019, 0x1f9d57, 0xe9e9e4, 0x2d7fe0, 0xb356d6, 0xff7f27];
    function setCables(list) {
      cableGroup.children.slice().forEach(o => { cableGroup.remove(o); o.traverse(m => { if (m.userData.own) { m.geometry.dispose(); } }); });
      for (let i = hits.length - 1; i >= 0; i--) if (hits[i].userData.t === 'cable') { synth.remove(hits[i]); hits.splice(i, 1); }
      list.forEach((c, i) => {
        const a = jacks[c.from], b = jacks[c.to]; if (!a || !b) return;
        const col = CAB[c.col % CAB.length], mat = M('cab' + col, { color: col, roughness: 0.38 }), g = new T.Group(); cableGroup.add(g);
        const d = a.distanceTo(b), h = 1.8 + Math.min(3.4, d * 0.28) + (i % 3) * 0.35, sag = 0.6 + d * 0.16;
        const p0 = a.clone().setY(1.5), p3 = b.clone().setY(1.5);
        const curve = new T.CubicBezierCurve3(p0, p0.clone().add(new T.Vector3(0, h, sag)), p3.clone().add(new T.Vector3(0, h, sag)), p3);
        const m = mesh(new T.TubeGeometry(curve, 36, 0.16, 8), mat, g); m.userData.own = true;
        [a, b].forEach(p => { mesh(cyl(0.3, 0.3, 1.0, 16), mat, g, p.x, 0.95, p.z); mesh(cyl(0.2, 0.2, 0.45, 12), chrome, g, p.x, 0.3, p.z); });
        const mid = curve.getPoint(0.5); hitbox(new T.SphereGeometry(0.8, 8, 6), synth, mid.x, mid.y, mid.z, { t: 'cable', i, g: 'k2' });
      });
      touch(true);
    }

    /* =================== клавиатура =================== */
    curG = 'all';
    const kb = new T.Group(); kb.position.set(0, 0, -3); scene.add(kb);
    mesh(rbox(35.4, 1.4, 9.6, 0.3), M('alu', { color: 0xb9bbbd, roughness: 0.38, metalness: 0.8 }), kb, 0, 0.7, 0);
    [-1, 1].forEach(sd => mesh(rbox(1.4, 2.5, 10, 0.35), woodMat, kb, sd * 18.3, 1.25, 0));
    const keys = [], keyByNote = {};
    const WH = [0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24], BK = [[1, 0], [3, 1], [6, 3], [8, 4], [10, 5], [13, 7], [15, 8], [18, 10], [20, 11], [22, 12]];
    const whiteMat = () => new T.MeshStandardMaterial({ color: 0xf1eee6, roughness: 0.32 }), blackKeyMat = () => new T.MeshStandardMaterial({ color: 0x121316, roughness: 0.28 });
    function addKey(off, x, w, h, d, z, mat) {
      const m = mesh(rbox(w, h, d, 0.12), mat, kb, x, 1.4 + h / 2, z); const k = { off, m, y: m.position.y, base: mat.color.getHex() }; keys.push(k); keyByNote[off] = k;
      hitbox(new T.BoxGeometry(w, h + 0.4, d), kb, x, 1.4 + h / 2 + 0.2, z, { t: 'key', off });
    }
    WH.forEach((off, i) => addKey(off, -16.1 + i * 2.3, 2.14, 0.9, 8.4, 0.2, whiteMat()));
    BK.forEach(b => addKey(b[0], -16.1 + b[1] * 2.3 + 1.15, 1.25, 1.7, 5.2, -1.4, blackKeyMat()));
    function key(off, down, color) {
      const k = keyByNote[off]; if (!k) return; k.m.position.y = k.y - (down ? 0.35 : 0);
      k.m.material.color.setHex(down ? (color || 0xff7a4d) : k.base); touch(true);
    }

    /* =================== драм-машина =================== */
    curG = 'all';
    const drum = new T.Group(); drum.position.set(0, 0, 14); scene.add(drum);
    mesh(rbox(27, 2.4, 19, 0.7), M('drumBody', { color: 0xb6b3aa, roughness: 0.48, metalness: 0.3 }), drum, 0, 1.2, 0);
    [-1, 1].forEach(sd => mesh(rbox(1.2, 2.9, 19.4, 0.4), woodMat, drum, sd * 13.9, 1.45, 0));
    const top = 2.4;
    const faceTex = canvasTex(1350, 950, (g, w, h) => {
      g.scale(50, 50); g.translate(13.5, 9.5);
      g.fillStyle = '#c4c1b8'; g.fillRect(-13.5, -9.5, 27, 19);
      g.fillStyle = '#8f8c85'; g.fillRect(-13, -1.9, 26, 10.9);
      g.fillStyle = '#1c1d20'; g.textBaseline = 'middle';
      const t = (s, x, y, sz, wt, al, col) => { g.fillStyle = col || '#1c1d20'; g.font = (wt || 700) + ' ' + sz + 'px RobotoV, Roboto, sans-serif'; g.textAlign = al || 'center'; g.fillText(s, x, y); };
      t('MICHEL', -12.6, -8.75, 0.95, 900, 'left'); t('M-16 · RHYTHM COMPOSER', -8.6, -8.72, 0.5, 700, 'left', '#c2410c');
      g.fillStyle = '#d2541b'; g.fillRect(-12.6, -3.1, 11.4, 0.14);
      [['VOLUME', 1.6, -7.3], ['TUNE', 5.6, -7.3], ['DECAY', 9.6, -7.3], ['DRIVE', 1.6, -4.5], ['SWING', 5.6, -4.5], ['MASTER', 9.6, -4.5]].forEach(a => t(a[0], a[1], a[2] + 1.36, 0.42, 800));
      for (let i = 0; i < 16; i++) t(String(i + 1), -11.7 + i * 1.56, 1.02, 0.46, 800, 'center', i % 4 ? '#2d2c2a' : '#fff');
    });
    decal(27 - 0.8, 19 - 0.8, faceTex, drum, 0, top + 0.02, 0, 0.55);
    // экран
    mesh(rbox(12, 0.45, 4.8, 0.2), black, drum, -6.6, top + 0.12, -5.6);
    const lcdCv = document.createElement('canvas'); lcdCv.width = 520; lcdCv.height = 196;
    const lcdTex = new T.CanvasTexture(lcdCv); lcdTex.colorSpace = T.SRGBColorSpace; lcdTex.anisotropy = 8;
    const lcdM = new T.Mesh(new T.PlaneGeometry(11, 4.15), new T.MeshBasicMaterial({ map: lcdTex, toneMapped: false })); lcdM.rotation.x = -PI / 2; lcdM.position.set(-6.6, top + 0.37, -5.6); drum.add(lcdM);
    function lcd(lines, steps, ph) {
      const g = lcdCv.getContext('2d'); g.fillStyle = '#7c6fd6'; g.fillRect(0, 0, 520, 196);
      g.fillStyle = '#17103f'; g.textAlign = 'left'; g.textBaseline = 'top';
      lines.forEach((l, i) => { g.font = (i ? 500 : 700) + ' ' + (i ? 27 : 34) + 'px Mono, monospace'; g.fillText(l, 16, 12 + i * 37 + (i ? 4 : 0)); });
      if (steps) for (let i = 0; i < 16; i++) { const x = 16 + i * 30.6; g.fillStyle = i === ph ? '#fff' : steps[i] ? '#17103f' : 'rgba(23,16,63,.22)'; g.fillRect(x, 156, 25, steps[i] === 2 ? 30 : 24); }
      lcdTex.needsUpdate = true; dirty = true;
    }
    // ручки драм-машины
    const dknobs = {};
    [['vol', 1.6, -7.3], ['tune', 5.6, -7.3], ['decay', 9.6, -7.3], ['drive', 1.6, -4.5], ['swing', 5.6, -4.5], ['master', 9.6, -4.5]].forEach(k => {
      const g = makeKnob(drum, 0.8, k[1], k[2], true); g.position.y = top; dknobs[k[0]] = g;
      hitbox(cyl(1.35, 1.35, 2.4, 10), drum, k[1], top + 1, k[2], { t: 'dknob', id: k[0] });
    });
    // 16 шаговых кнопок
    const stepBtns = [];
    for (let i = 0; i < 16; i++) {
      const x = -11.7 + i * 1.56, mat = new T.MeshStandardMaterial({ color: i % 4 ? 0xd9d6cd : 0xf0611f, roughness: 0.45 });
      const b = mesh(rbox(1.28, 0.7, 2.0, 0.18), mat, drum, x, top + 0.35, -0.45);
      const lm = new T.MeshStandardMaterial({ color: 0x3a1410, emissive: 0xff2a14, emissiveIntensity: 0, roughness: 0.35 });
      mesh(cyl(0.22, 0.22, 0.2, 14), lm, drum, x, top + 0.14, -1.95, false);
      stepBtns.push({ b, lm });
      hitbox(new T.BoxGeometry(1.5, 1.4, 2.9), drum, x, top + 0.6, -0.8, { t: 'step', i });
    }
    // пэды
    const pads = [];
    const TR = window.RigSnd.TRACKS;
    TR.forEach((tr, i) => {
      const x = -9.9 + (i % 4) * 5.2, z = 3.6 + Math.floor(i / 4) * 4.1;
      const mat = new T.MeshStandardMaterial({ color: 0x3a3b40, roughness: 0.75, emissive: 0xff5a1f, emissiveIntensity: 0 });
      const m = mesh(rbox(4.6, 0.95, 3.6, 0.45), mat, drum, x, top + 0.45, z);
      const tex = canvasTex(256, 200, g => { g.fillStyle = '#ecebe4'; g.font = '800 46px RobotoV, Roboto, sans-serif'; g.textAlign = 'left'; g.fillText(tr.name, 20, 58); g.font = '700 30px Mono, monospace'; g.fillStyle = '#ff8a4d'; g.fillText(String(i + 1), 20, 176); });
      const d = decal(4.4, 3.44, tex, m, 0, 0.49, 0, 0.7);
      const under = mesh(rbox(5, 0.3, 4, 0.14), hole, drum, x, top + 0.08, z, false);
      const sel = mesh(rbox(5.02, 0.36, 4.02, 0.16), new T.MeshBasicMaterial({ color: 0xff6a1f }), drum, x, top + 0.06, z, false); sel.visible = false;
      pads.push({ m, mat, sel, under, d, y: m.position.y, t: 0 });
      hitbox(new T.BoxGeometry(4.9, 1.8, 3.9), drum, x, top + 0.8, z, { t: 'pad', i });
    });
    // кнопки справа
    const dbtn = {};
    [['play', 3.0, 0xe8481c, '▶ ■'], ['sound', 5.7, 0x2b2c30, 'ЗВУК ›'], ['mute', 8.0, 0x6b6963, 'MUTE']].forEach(b => {
      const m = mesh(rbox(3.4, 0.8, b[0] === 'play' ? 2.4 : 1.8, 0.25), new T.MeshStandardMaterial({ color: b[2], roughness: 0.45, emissive: 0xff3010, emissiveIntensity: 0 }), drum, 10.6, top + 0.4, b[1]);
      decal(3.2, 1.2, canvasTex(256, 96, g => { g.fillStyle = '#fff'; g.font = '800 44px RobotoV, Roboto, sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(b[3], 128, 50); }), m, 0, 0.42, 0);
      dbtn[b[0]] = m;
      hitbox(new T.BoxGeometry(3.8, 1.8, 2.4), drum, 10.6, top + 0.8, b[1], { t: 'btn', id: b[0] });
    });

    // пол: только тени
    const floor = new T.Mesh(new T.PlaneGeometry(400, 400), new T.ShadowMaterial({ opacity: 0.34 })); floor.rotation.x = -PI / 2; floor.receiveShadow = true; scene.add(floor);

    /* =================== камера =================== */
    /* вид = набор точек, которые обязаны целиком попасть в кадр */
    const box = (obj, x1, x2, y1, y2, z1, z2) => [x1, x2].flatMap(x => [y1, y2].flatMap(y => [z1, z2].map(z => ({ obj, p: new T.Vector3(x, y, z) }))));
    const pxBox = (x1, x2, y1, y2) => ({ pts: box(synth, lx(x1), lx(x2), 0, 1.1, lz(y1), lz(y2)), pitch: 55 });
    const VIEWS = {
      all: { get pts() { const w = kind === 'k2' ? 22.6 : 24; return box(synth, -w, w, -1, 1, -7.4, 7.4).concat(box(kb, -19, 19, 0, 2.5, -5, 5), box(drum, -14.5, 14.5, 0, 3.4, -9.7, 9.7), kind === 'k2' ? [] : box(scene, -25.5, -13.3, 0, 3, -10, 3.4)); }, pitch: 50, orbit: true },
      synth: pxBox(75, 1868, 98, 662), vco: pxBox(100, 440, 104, 646), filt: pxBox(450, 806, 104, 646), env: pxBox(812, 1168, 104, 646), patch: pxBox(1174, 1846, 104, 432), esp: pxBox(1174, 1846, 436, 652),
      keys: { pts: box(kb, -19, 19, 0, 3.2, -5, 5), pitch: 60 },
      drum: { pts: box(drum, -14.6, 14.6, 1, 3.4, -9.7, 9.7), pitch: 66 },
      pads: { pts: box(drum, -12.8, 13, 2.4, 3.4, -1.8, 9), pitch: 68 }
    };
    const PP = window.RigPan({ T, scene, mesh, hole, black, chrome, canvasTex, decal, touch, api, cam, cv, box, cyl, hitbox, makeKnob });
    let view = 'all', orbit = false;
    const cur = { t: new T.Vector3(), d: 80, yaw: 0, pitch: 50 }, goal = { t: new T.Vector3(), d: 80, yaw: 0, pitch: 50 };
    function fit(v) {
      scene.updateMatrixWorld();
      const W = v.pts.map(q => q.obj.localToWorld(q.p.clone()));
      const t = new T.Vector3(); W.forEach(w => t.add(w)); t.divideScalar(W.length);
      const probe = cam.clone(), q = new T.Vector3(), h = host.clientHeight || 1, bottom = view === 'all' ? 0.02 : 80 / h;   // снизу место под кнопки видов
      const project = d => {
        const p = rad(v.pitch); probe.position.set(t.x, t.y + d * Math.sin(p), t.z + d * Math.cos(p)); probe.lookAt(t); probe.updateMatrixWorld();
        let x = 0, lo = 9, hi = -9; W.forEach(w => { q.copy(w).project(probe); x = Math.max(x, Math.abs(q.x)); lo = Math.min(lo, q.y); hi = Math.max(hi, q.y); }); return { x, lo, hi };
      };
      let d = 80;
      for (let pass = 0; pass < 3; pass++) {
        let a = 6, b = 400;
        for (let i = 0; i < 26; i++) { const m = (a + b) / 2, r = project(m); if (r.x > 0.985 || r.hi - r.lo > 1.97 - bottom) a = m; else b = m; }
        d = b;
        const r = project(d), shift = (r.hi + r.lo) / 2 - bottom / 2;                 // выравниваем по высоте
        const p = rad(v.pitch), up = new T.Vector3(0, Math.cos(p), -Math.sin(p));
        t.addScaledVector(up, shift * d * Math.tan(rad(cam.fov) / 2));
      }
      return { t, d };
    }
    function setView(name, instant) {
      const v = VIEWS[name]; if (!v) return; view = name;
      const f = fit(v); goal.t.copy(f.t); goal.d = f.d; goal.yaw = 0; goal.pitch = v.pitch;
      if (instant) { cur.t.copy(goal.t); cur.d = goal.d; cur.yaw = goal.yaw; cur.pitch = goal.pitch; }
      touch();
    }
    function placeCam() {
      const p = rad(cur.pitch), y = rad(cur.yaw);
      cam.position.set(cur.t.x + cur.d * Math.sin(y) * Math.cos(p), cur.t.y + cur.d * Math.sin(p), cur.t.z + cur.d * Math.cos(y) * Math.cos(p));
      cam.lookAt(cur.t); cam.updateMatrixWorld();
    }
    function resize() {
      const w = host.clientWidth, h = host.clientHeight; if (!w || !h) return;
      renderer.setSize(w, h, false); cam.aspect = w / h; cam.updateProjectionMatrix(); setView(view, true); touch(true);
    }
    const ro = new ResizeObserver(resize); ro.observe(host);

    /* =================== касания =================== */
    const ray = new T.Raycaster(), ndc = new T.Vector2();
    function pick(x, y) {
      const r = cv.getBoundingClientRect(); ndc.set((x - r.left) / r.width * 2 - 1, -(y - r.top) / r.height * 2 + 1);
      ray.setFromCamera(ndc, cam); const h = ray.intersectObjects(hits.filter(m => m.userData.g === 'all' || m.userData.g === kind), false); return h.length ? h[0].object.userData : null;
    }
    const ptr = new Map(); let lastTap = { id: '', t: 0 }, pinch = null;
    const camPtrs = () => [...ptr.values()].filter(p => p.k === 'cam');
    function down(e) {
      e.preventDefault(); try { cv.setPointerCapture(e.pointerId); } catch (er) { }
      const h = pick(e.clientX, e.clientY), p = { x: e.clientX, y: e.clientY, x0: e.clientX, y0: e.clientY, k: 'cam', h, t0: Date.now() };
      ptr.set(e.pointerId, p);
      if (h && h.pan) { p.k = h.t; PP.down(h, p); }
      else if (h) {
        p.k = h.t;
        if (h.t === 'knob') { const c = D.ctl(h.id); p.v0 = api.get(h.id); p.c = c; api.knobStart(h.id); selRing.position.set(knobs[h.id].position.x, 0.2, knobs[h.id].position.z); selRing.scale.setScalar(Math.max(0.8, KN.find(k => k[0] === h.id)[3] * S * 1.3)); selRing.visible = true; }
        else if (h.t === 'dknob') { p.v0 = api.dget(h.id); api.dknobStart(h.id); }
        else if (h.t === 'key') { p.off = h.off; api.key(h.off, true); }
        else if (h.t === 'pad') api.pad(h.i);
        else if (h.t === 'trig') { trigBtn.position.y = 0.12; api.trigSw(true); }
      }
      if (p.k === 'cam') pinch = null;
      touch();
    }
    function move(e) {
      const p = ptr.get(e.pointerId); if (!p) return;
      const dx = e.clientX - p.x, dy = e.clientY - p.y; p.x = e.clientX; p.y = e.clientY;
      if (!p.moved && Math.hypot(p.x - p.x0, p.y - p.y0) > 7) p.moved = true;
      if (p.h && p.h.pan) { PP.move(p, e); return; }
      if (p.k === 'knob') {
        if (!p.moved) return; const up = (p.y0 - p.y) + (p.x - p.x0) * 0.5, c = p.c;
        api.knob(p.h.id, c.kind === 'step' ? p.v0 + Math.round(up / 34) : p.v0 + up / 170 * (c.max - c.min));
      } else if (p.k === 'dknob') { if (p.moved) api.dknob(p.h.id, p.v0 + ((p.y0 - p.y) + (p.x - p.x0) * 0.5) / 170); }
      else if (p.k === 'key') {
        const h = pick(e.clientX, e.clientY);
        if (h && h.t === 'key' && h.off !== p.off) { const old = p.off; p.off = h.off; api.key(h.off, true); api.key(old, false); }
      } else if (p.k === 'cam' || (p.moved && (p.k === 'jack' || p.k === 'cable'))) {
        const cs = [...ptr.values()].filter(q => q.k === 'cam' || (q.moved && (q.k === 'jack' || q.k === 'cable')));
        const perPx = 2 * cur.d * Math.tan(rad(cam.fov) / 2) / cv.clientHeight;
        const pan = (ax, ay) => {
          const y = rad(cur.yaw), right = new T.Vector3(Math.cos(y), 0, -Math.sin(y)), up = new T.Vector3().setFromMatrixColumn(cam.matrixWorld, 1);
          goal.t.addScaledVector(right, -ax * perPx).addScaledVector(up, ay * perPx);
          goal.t.x = Math.max(-28, Math.min(28, goal.t.x)); goal.t.z = Math.max(-28, Math.min(28, goal.t.z)); goal.t.y = Math.max(-2, Math.min(16, goal.t.y)); cur.t.copy(goal.t);
        };
        if (cs.length >= 2) {
          const [a, b] = cs, d = Math.hypot(a.x - b.x, a.y - b.y);
          if (pinch) { goal.d = cur.d = Math.max(9, Math.min(230, cur.d * pinch / Math.max(20, d))); pan(dx / 2, dy / 2); }
          pinch = Math.max(20, d);
        } else if (orbit || VIEWS[view].orbit) {
          goal.yaw = cur.yaw = Math.max(-75, Math.min(75, cur.yaw - dx * 0.3)); goal.pitch = cur.pitch = Math.max(14, Math.min(88, cur.pitch + dy * 0.3));
        } else pan(dx, dy);
        touch();
      }
    }
    function up(e) {
      const p = ptr.get(e.pointerId); if (!p) return; ptr.delete(e.pointerId); pinch = null;
      const tap = !p.moved && e.type === 'pointerup', h = p.h, now = Date.now();
      if (h && h.pan) { PP.up(p, tap); touch(true); return; }
      if (p.k === 'knob') {
        if (tap) { if (lastTap.id === h.id && p.t0 - lastTap.t < 450) { api.knobReset(h.id); lastTap = { id: '', t: 0 }; } else { lastTap = { id: h.id, t: now }; if (p.c.kind === 'step') api.knob(h.id, (p.v0 + 1) % (p.c.max + 1)); } }
        api.knobEnd();
      } else if (p.k === 'dknob') api.knobEnd();
      else if (p.k === 'key') api.key(p.off, false);
      else if (p.k === 'trig') { trigBtn.position.y = 0.3; api.trigSw(false); }
      else if (tap && p.k === 'sw') api.sw(h.id);
      else if (tap && p.k === 'jack') api.jack(h.id);
      else if (tap && p.k === 'cable') api.cable(h.i);
      else if (tap && p.k === 'step') api.step(h.i);
      else if (tap && p.k === 'btn') api.btn(h.id);
      touch(true);
    }
    cv.addEventListener('pointerdown', down); cv.addEventListener('pointermove', move); cv.addEventListener('pointerup', up); cv.addEventListener('pointercancel', up);

    /* =================== цикл =================== */
    let raf = 0, lastF = performance.now();
    function frame() {
      if (dead) return; raf = requestAnimationFrame(frame);
      const tNow = performance.now(), dt = Math.min(0.12, Math.max(0.004, (tNow - lastF) / 1000)); lastF = tNow;
      const k = 1 - Math.pow(0.78, dt * 60);        // 0.22 за кадр при 60 fps; на медленном телефоне камера доезжает за то же время
      if (cur.t.distanceToSquared(goal.t) > 1e-4 || Math.abs(cur.d - goal.d) > 0.02 || Math.abs(cur.pitch - goal.pitch) > 0.05 || Math.abs(cur.yaw - goal.yaw) > 0.05) {
        cur.t.lerp(goal.t, k); cur.d += (goal.d - cur.d) * k; cur.pitch += (goal.pitch - cur.pitch) * k; cur.yaw += (goal.yaw - cur.yaw) * k; dirty = true;
      }
      PP.tick();
      const now = performance.now();
      if (focusSet) {
        if (now > focusSet.t1) clearFocus();
        else {
          const pulse = 0.5 + 0.5 * Math.sin((now - focusSet.t0) / 1000 * 2 * PI * 1.2);
          focusRings.forEach((m, i) => {
            const id = focusSet.ids[i], w = id && PP.worldOf(focusSet.kind, id);
            if (!w) { m.visible = false; return; }
            m.visible = true; m.position.set(w.x, w.y, w.z); m.quaternion.copy(w.q).multiply(qFlat);
            const sc = w.r * (0.9 + 0.2 * pulse); m.scale.set(sc, sc, sc); m.material.opacity = 0.5 + 0.5 * pulse;
          });
          dirty = true;
        }
      }
      pads.forEach(p => { if (p.t) { const a = Math.max(0, Math.min(1, 1 - (now - p.t) / 170)); p.mat.emissiveIntensity = a * 0.9; p.m.position.y = p.y - a * 0.3; if (!a) p.t = 0; dirty = true; } });
      if (!dirty) return; dirty = false;
      if (shadowDirty) { renderer.shadowMap.needsUpdate = true; shadowDirty = false; }
      placeCam(); renderer.render(scene, cam);
    }

    const out = {
      setVal(id, v) {
        const c = D.ctl(id);
        if (knobs[id]) knobs[id].rotation.y = -rad(angOf(c, v));
        if (sws[id]) sws[id].position.z = sws[id].userData.z0 + (v ? -0.3 : 0.3);
        touch(true);
      },
      setDrumKnob(id, f) { const g = dknobs[id]; if (g) { g.rotation.y = -rad(-150 + 300 * Math.max(0, Math.min(1, f))); touch(true); } },
      setCables, key,
      setPend(id) { pendRing.visible = !!id; if (id) pendRing.position.set(jacks[id].x, 0.3, jacks[id].z); touch(); },
      clearSel() { selRing.visible = false; touch(); },
      steps(arr, ph, len, page) {
        stepBtns.forEach((s, i) => { const v = arr[i] || 0, on = i === ph; s.lm.emissiveIntensity = on ? 2.6 : v === 2 ? 1.8 : v ? 0.8 : 0; s.b.position.y = top + 0.35 - (v ? 0.18 : 0); }); dirty = true; shadowDirty = shadowDirty || ph < 0;
      },
      flashPad(i, at) { pads[i].t = at || performance.now(); dirty = true; },
      selPad(i, mutes) { pads.forEach((p, k) => { p.sel.visible = k === i; p.mat.color.setHex(mutes[k] ? 0x1d1e21 : 0x3a3b40); }); dbtn.mute.material.emissiveIntensity = mutes[i] ? 0.9 : 0; touch(); },
      playing(on) { dbtn.play.material.emissiveIntensity = on ? 0.6 : 0; touch(); },
      lcd,
      leds(m) {
        let ch = false; const set = (n, v) => { const x = Math.round(Math.max(0.04, Math.min(1, v)) * 12) / 12 * 2.4; if (leds[n].emissiveIntensity !== x) { leds[n].emissiveIntensity = x; ch = true; } };
        set('mg', 0.05 + Math.abs(m.mg || 0)); set('eg1', m.eg1 || 0); set('trig', m.trig || 0); set('peak', m.peak ? 1 : 0); if (ch) dirty = true;
      },
      view: setView,
      focus(kind, ids, ms) { if (!kind || !ids || !ids.length) return clearFocus(); focusSet = { kind, ids: ids.slice(0, 3), t0: performance.now(), t1: performance.now() + (ms || 22000) }; dirty = true; },
      focusInfo() { return focusSet ? { kind: focusSet.kind, ids: focusSet.ids.slice(), visible: focusRings.filter(m => m.visible).length } : null; },
      setOrbit(v) { orbit = v; },
      /* синты Roland-типа: переключение, значения, лампы, рычаг, дисплей */
      setKind(k) {
        clearFocus(); kind = k; synth.visible = k === 'k2'; if (k !== 'k2') { PP.ensure(k); Object.assign(VIEWS, PP.views()); }
        PP.show(k); kb.position.x = k === 'k2' ? 0 : 5.9; selRing.visible = false; pendRing.visible = false; touch(true);
      },
      kind: () => kind,
      setP: (k, id, v) => PP.setP(k, id, v), setLed: (k, id, v) => PP.setLed(k, id, v), display: (k, s) => PP.display(k, s), setLever: (k, x, y) => PP.setLever(k, x, y), press: (k, id, d) => PP.press(k, id, d),
      setKnobStyle(n) {
        const st = [{ b: 0x1b1c20, c: 0x1b1c20, m: 0, mk: 0xf4f4f0 }, { b: 0x1b1c20, c: 0xd4d7dc, m: 1, mk: 0x111214 }, { b: 0xbf2417, c: 0xd9dbe0, m: 1, mk: 0x111214 }][n] || null; if (!st) return;
        knobBody.color.setHex(st.b); knobCap.color.setHex(st.c); knobCap.metalness = st.m ? 0.9 : 0.2; knobMark.color.setHex(st.mk); touch();
      },
      dispose() {
        dead = true; cancelAnimationFrame(raf); ro.disconnect();
        scene.traverse(o => { if (o.geometry) o.geometry.dispose(); if (o.material) { if (o.material.map) o.material.map.dispose(); o.material.dispose(); } });
        envRT.dispose(); renderer.dispose(); renderer.forceContextLoss(); cv.remove();
      },
      /* для проверок: экранные координаты элемента */
      stats() { const i = renderer.info; return { calls: i.render.calls, tris: i.render.triangles, geo: i.memory.geometries, tex: i.memory.textures, frame: i.render.frame }; },
      screenOfP(k, id) { cur.t.copy(goal.t); cur.d = goal.d; cur.pitch = goal.pitch; cur.yaw = goal.yaw; scene.updateMatrixWorld(); placeCam(); cam.updateMatrixWorld(); cam.matrixWorldInverse.copy(cam.matrixWorld).invert(); return PP.screenOf(k, id); },
      screenOf(t, id) {
        const m = hits.find(h => h.userData.t === t && (id === undefined || h.userData.id === id || h.userData.i === id || h.userData.off === id)); if (!m) return null;
        cur.t.copy(goal.t); cur.d = goal.d; cur.pitch = goal.pitch; cur.yaw = goal.yaw; scene.updateMatrixWorld(); placeCam();
        const v = new T.Vector3(); m.getWorldPosition(v); v.project(cam); const r = cv.getBoundingClientRect(); return { x: r.left + (v.x + 1) / 2 * r.width, y: r.top + (1 - v.y) / 2 * r.height };
      }
    };
    resize(); setView('all', true); frame();
    return out;
  };
})();
