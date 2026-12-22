/* Michel — Ноты и аккорды: уроки с нуля, пианино, игры (нота, мажор/минор, повтори пьесу Баха). */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const PC = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 }, NN = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
  const RU = { C: 'до', 'C#': 'до-диез', D: 'ре', 'D#': 'ре-диез', E: 'ми', F: 'фа', 'F#': 'фа-диез', G: 'соль', 'G#': 'соль-диез', A: 'ля', 'A#': 'ля-диез', B: 'си' };
  const nm = s => { const m = /^([A-G])(#?)(-?\d)$/.exec(s); return 12 * (+m[3] + 1) + PC[m[1]] + (m[2] ? 1 : 0); };
  const L = s => s.split(' ').map(nm);
  const LES = [
    ['Что такое нота', 'Звук — это колебания воздуха. Чем они чаще, тем звук выше. Нота — это просто имя для определённой высоты звука. Всего 7 основных имён: до, ре, ми, фа, соль, ля, си. В буквах: C, D, E, F, G, A, B (в приложении и в FL Studio используются буквы).', 'Все 7 нот подряд — это «лесенка» вверх.', 'C3 D3 E3 F3 G3 A3 B3 C4', 'sc'],
    ['Клавиатура и полутоны', 'Белые клавиши — основные ноты. Чёрные — «промежуточные»: диез (#) — чуть выше белой слева, бемоль (b) — чуть ниже белой справа. Расстояние между соседними клавишами (любого цвета) — один полутон. Две соседние ноты без чёрной между ними (E–F, B–C) тоже на полутон.', 'Полутон — самый маленький шаг. Всё остальное строится из полутонов. Слушай: идём вверх по каждой клавише.', 'C3 C#3 D3 D#3 E3 F3 F#3 G3 G#3 A3 A#3 B3 C4', 'sc'],
    ['Октава', 'После си снова идёт до, но звук ровно вдвое выше. Это октава: те же ноты, только выше или ниже. На клавиатуре она повторяется каждые 12 полутонов. Цифра рядом с буквой (A3, A4) — номер октавы.', 'Бас играет в низких октавах (A1, A2), лид — повыше (A3, A4). Нота та же — «этаж» разный.', 'A2 A3 A4', 'sc'],
    ['Интервалы', 'Интервал — расстояние между двумя нотами в полутонах. Каждый интервал имеет свой «характер». 3 полутона (малая терция) — грустно, мрачно. 4 (большая терция) — светло. 7 (квинта) — устойчиво и пусто, как «пустой» аккорд. 12 — октава.', 'Малая терция — основа минора. Поэтому тёмные жанры (dark techno, EBM) почти всегда в миноре.', 'A3 C4|A3 C#4|A3 E4|A3 A4', 'iv'],
    ['Лад: мажор и минор', 'Лад — набор нот, из которых строится музыка. Мажор звучит светло, минор — тёмно. Если все ноты берутся из одного лада, они не «фальшивят». Минор от ля (A minor) играется только на белых клавишах: A B C D E F G A.', 'Тональность — это «дом» музыки: нота (A), из которой лад начинается и к которой всё тянется. Почти все наши разборы в ля-миноре.', 'A3 B3 C4 D4 E4 F4 G4 A4|C4 D4 E4 F4 G4 A4 B4 C5', 'sc2'],
    ['Аккорд', 'Аккорд — когда звучат сразу несколько нот. Самый простой — трезвучие из трёх нот: берёшь ноту и добавляешь ноты «через одну» белую. A–C–E — это Am (ля минор, мрачно), C–E–G — это C (до мажор, светло).', 'Аккорд задаёт настроение. Меняя аккорды, меняешь эмоцию — это и есть гармония.', 'A3 C4 E4|C4 E4 G4', 'ch'],
    ['Аккордовая прогрессия', 'Прогрессия — цепочка аккордов, которая повторяется по кругу. Самая известная «тёмная» петля в ля-миноре: Am – F – C – G. В ней нет резких скачков, она будто кружится.', 'Бас играет нижнюю ноту каждого аккорда (A, F, C, G), а пэд и лид — остальные. Попробуй сыграть эти 4 аккорда на клавиатуре.', 'A3 C4 E4|F3 A3 C4|C4 E4 G4|G3 B3 D4', 'ch'],
    ['Бах и Шопен: как читать музыку', 'Бах, прелюдия до мажор: каждый такт — один аккорд, «рассыпанный» по нотам (арпеджио). Слушай, как одно и то же движение пальцев ведёт по разным аккордам. Шопен — наоборот: мелодия поёт поверх медленно меняющихся аккордов, как пэд в тёмной электронике.', 'Вывод для продакшна: сначала придумай аккордовую петлю, потом «рассыпь» её в арпеджио или положи под неё мелодию.', 'C4 E4 G4 C5 E5 G4 C5 E5|C4 D4 A4 D5 F5 A4 D5 F5', 'ar']
  ];
  const BACH = [['Бах: прелюдия до мажор (1-й такт)', 'C4 E4 G4 C5 E5 G4 C5 E5'], ['Бах: прелюдия до мажор (2-й такт)', 'C4 D4 A4 D5 F5 A4 D5 F5'], ['Бах: прелюдия до мажор (3-й такт)', 'B3 D4 G4 D5 F5 G4 D5 F5'], ['Менуэт соль мажор (начало; приписывают Баху)', 'D5 G4 A4 B4 C5 D5 G4 G4']];
  const KEY = 'michel.th.v1';
  let base = 48, G = null, lt;
  function keys() { const WH = [0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23]; let h = '<div class="tkeys" id="tkeys">'; WH.forEach(o => { h += '<div class="tk" data-o="' + o + '"><span>' + (o % 12 === 0 || o % 12 === 9 ? NN[o % 12] : '') + '</span></div>'; }); [1, 3, 6, 8, 10, 13, 15, 18, 20, 22].forEach(o => { h += '<div class="tk blk" data-o="' + o + '" style="left:' + ((WH.indexOf(o - 1) + 1) * 100 / 14 - 2.4) + '%"></div>'; }); return h + '</div>'; }
  const kel = m => { const o = m - base; return document.querySelector('#tkeys .tk[data-o="' + o + '"]'); };
  const vo = (m, t, d, v) => A.voice({ midi: m, dur: d || 0.5, wave: 'triangle', o2: 0.5, wave2: 'sawtooth', det: 4, cut: 3200, res: 1, fenv: 1, fd: 0.2, vol: v || 0.3, a: 0.004, d: 0.3, s: 0.35, r: 0.3 }, t, A.out());
  function shine(m, c, ms) { const e = kel(m) || kel(m - 12) || kel(m + 12); if (e) { e.classList.add(c); setTimeout(() => e.classList.remove(c), ms || 300); } }
  /* проигрывание: «|» — отдельные примеры, пробел — ноты по порядку (в 'ch' — вместе, в 'iv' — по очереди, потом вместе) */
  function seq(def, kind) {
    A.init(); let t = A.now() + 0.05, delay = 0;
    def.split('|').forEach(grp => {
      const ns = L(grp), chord = kind === 'ch', step = kind === 'ar' ? 0.18 : kind === 'sc' || kind === 'sc2' ? 0.3 : 0.45;
      if (chord) { ns.forEach((m, i) => { vo(m, t + delay, 1.4, 0.22); fx(m, delay); }); delay += 1.6; }
      else { ns.forEach((m, i) => { vo(m, t + delay + i * step, step * 1.6); fx(m, delay + i * step); }); if (kind === 'iv') { const d2 = delay + ns.length * step + 0.1; ns.forEach(m => { vo(m, t + d2, 1.1, 0.2); fx(m, d2); }); delay = d2 + 1.4; } else delay += ns.length * step + 0.5; }
    });
  }
  const fx = (m, d) => setTimeout(() => shine(m, 'good', 350), d * 1000);
  const pcOf = m => ((m % 12) + 12) % 12;
  /* ---------- экран ---------- */
  function page() {
    return '<h1>Ноты и аккорды</h1><div class="sub">Всё с нуля. Нажимай «▶ Послушать» в карточке, а пианино внизу экрана — играй сам: подсвечивается то, что звучит.</div>' +
      LES.map((l, i) => '<div class="card mt"><h3>' + (i + 1) + '. ' + esc(l[0]) + '</h3><p class="sub" style="margin:6px 0">' + esc(l[1]) + '</p><p class="sub small" style="margin:0 0 8px"><b>Как музыканту:</b> ' + esc(l[2]) + '</p><button class="chip on" data-a="thplay" data-v="' + i + '">▶ Послушать</button></div>').join('') +
      '<div class="card mt"><b>Шопен, в духе</b><p class="sub" style="margin:6px 0">Шопен часто пишет так: наверху тянется грустная мелодия, а снизу аккорды медленно «сползают» вниз по ступенькам. Услышь эту идею: нижняя нота падает, остальные чуть меняются.</p><button class="chip on" data-a="thchopin">▶ Послушать идею</button><div class="sub small" style="margin-top:6px">Это упражнение «по мотивам», не цитата. Точные пьесы Шопена добавлю, если пришлёшь ноты или MIDI.</div></div>' +
      '<h2 style="margin-top:20px">Игры</h2><div class="card mt" id="gbox"></div><div style="height:24px"></div>' +
      '<div class="thdock"><div class="row sb" style="margin-bottom:6px"><span class="sub small" id="oct">Октавы: C3–B4</span><span><button class="chip sq" data-a="thoct" data-v="-12">−</button> <button class="chip sq" data-a="thoct" data-v="12">+</button></span></div>' + keys() + '</div>';
  }
  const gbox = h => { const e = $('#gbox'); if (e) e.innerHTML = h; };
  const menu = () => gbox('<div class="chips" style="margin-top:0"><button class="chip on" data-a="thg" data-v="note">Найди ноту</button><button class="chip on" data-a="thg" data-v="mm">Мажор или минор?</button><button class="chip on" data-a="thg" data-v="bach">Повтори Баха</button></div><div class="sub small" style="margin-top:8px">За правильные ответы идёт прогресс и очки.</div>');
  function note() { const m = base + Math.floor(Math.random() * 24); G = { t: 'n', m, h: 0 }; const wht = ![1, 3, 6, 8, 10].includes(m % 12); gbox('<b>Найди на клавиатуре: <span style="font-size:22px">' + NN[m % 12] + '</span> (' + RU[NN[m % 12]] + ')</b><div class="sub small" style="margin:4px 0">Любая октава подходит. Белая клавиша или чёрная — подумай. Нота C — слева от двух чёрных клавиш, F — слева от трёх.</div><div class="chips" style="margin-top:0"><button class="chip" data-a="thhint">💡 Подсказка</button><button class="chip" data-a="thgend">Выйти</button></div><div id="gres" class="sub" style="margin-top:8px"></div>'); }
  function mm() { const root = base + 3 + Math.floor(Math.random() * 12), maj = Math.random() < 0.5; G = { t: 'm', maj, done: 0 }; A.init(); [0, maj ? 4 : 3, 7].forEach(i => { vo(root + i, A.now() + 0.05, 1.5, 0.22); }); gbox('<b>Какой это аккорд?</b><div class="sub small" style="margin:4px 0 8px">Светло или мрачно? Подсказка: у минора средняя нота на 1 полутон ниже.</div><div class="chips" style="margin-top:0"><button class="chip" data-a="thmmp">▶ Ещё раз</button></div><div class="chips"><button class="chip" data-a="thmma" data-v="1">Мажор (светлый)</button><button class="chip" data-a="thmma" data-v="0">Минор (тёмный)</button></div><div id="gres" class="sub" style="margin-top:8px"></div>'); G.root = root; }
  function bach(i, n) { i = i || 0; n = n || 3; const p = BACH[i]; G = { t: 'b', i, n, seq: L(p[1]).slice(0, n), pos: 0, ph: 'show' }; gbox('<b>' + esc(p[0]) + '</b><div class="sub small" style="margin:4px 0">Слушай ' + n + ' ноты(-у) и повтори (октава не важна).</div><div id="gres" class="sub"></div><div class="chips"><button class="chip" data-a="thgend">Выйти</button></div>'); let k = 0; const nx = () => { if (!G || G.ph !== 'show') return; if (k >= G.seq.length) { G.ph = 'in'; $('#gres').textContent = 'Теперь ты.'; return; } const m = G.seq[k++]; vo(m, A.now() + 0.01, 0.5, 0.3); shine(m, 'want', 420); setTimeout(nx, 560); }; A.init(); setTimeout(nx, 300); }
  function press(m) {
    if (!G) return;
    if (G.t === 'n') { const ok = pcOf(m) === pcOf(G.m), r = Store.answer(ok); Store.addXP(ok ? 1 : 0); Store.save(); G.done = 1; const e = $('#gres'); e.innerHTML = ok ? '<b style="color:#8be28b">✓ Верно!</b> <button class="chip on" data-a="thg" data-v="note">Дальше</button>' : '<b style="color:#ff6b5e">Это была ' + NN[m % 12] + ', а нужна ' + NN[G.m % 12] + '.</b> <button class="chip on" data-a="thg" data-v="note">Дальше</button>'; if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); G = null; }
    else if (G.t === 'b' && G.ph === 'in') {
      if (pcOf(m) === pcOf(G.seq[G.pos])) { G.pos++; if (G.pos === G.seq.length) { const n = G.n, i = G.i, r = Store.answer(true); Store.addXP(2); Store.save(); const more = n < L(BACH[i][1]).length; $('#gres').innerHTML = '<b style="color:#8be28b">✓ Верно!</b> ' + (more ? '<button class="chip on" data-a="thbn" data-v="' + i + ',' + (n + 1) + '">Дальше: ' + (n + 1) + '</button>' : '<button class="chip on" data-a="thbn" data-v="' + ((i + 1) % BACH.length) + ',3">Следующий фрагмент</button>'); G.ph = 'idle'; if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); } }
      else { Store.answer(false); const w = NN[G.seq[G.pos] % 12]; $('#gres').innerHTML = '<b style="color:#ff6b5e">Не та нота. Нужна ' + w + '.</b> <button class="chip on" data-a="thbn" data-v="' + G.i + ',' + G.n + '">Ещё раз</button>'; G.ph = 'idle'; }
    }
  }
  function down(e) { const k = e.target.closest && e.target.closest('#tkeys .tk'); if (!k) return; e.preventDefault(); A.init(); const m = base + (+k.dataset.o); vo(m, A.now() + 0.01, 0.5, 0.3); k.classList.add('dn'); setTimeout(() => k.classList.remove('dn'), 160); press(m); }
  ACT.th = () => { G = null; UI.push(page); setTimeout(() => { const p = $('#page'); if (!p) return; p.addEventListener('pointerdown', down); menu(); lt = setInterval(() => Store.labMinute(), 60000); UI.cleanup = () => { clearInterval(lt); p.removeEventListener('pointerdown', down); G = null; }; }, 0); };
  ACT.thplay = el => { const l = LES[+el.dataset.v]; seq(l[3], l[4]); };
  ACT.thchopin = () => { A.init(); const ch = [['E3 G3 B3 E4', 'B4'], ['D#3 F#3 B3 D#4', 'B4'], ['D3 F#3 B3 D4', 'A4'], ['C#3 E3 G3 B3', 'G4']]; ch.forEach((c, i) => { const t = A.now() + 0.05 + i * 1.6; L(c[0]).forEach((m, j) => { vo(m + 12 * (j === 0 ? 0 : 0), t, 1.6, 0.18); setTimeout(() => shine(m, 'good', 500), i * 1600); }); vo(nm(c[1]), t + 0.2, 1.3, 0.3); }); };
  ACT.thoct = el => { base = Math.max(24, Math.min(72, base + (+el.dataset.v))); $('#oct').textContent = 'Октавы: ' + NN[0] + (base / 12 - 1) + '–B' + (base / 12); };
  ACT.thg = el => { const t = el.dataset.v; if (t === 'note') note(); else if (t === 'mm') mm(); else bach(0, 3); };
  ACT.thhint = () => { if (G && G.t === 'n') { const els = [...document.querySelectorAll('#tkeys .tk')].filter(x => pcOf(base + (+x.dataset.o)) === pcOf(G.m)); els.forEach(x => x.classList.add('want')); setTimeout(() => els.forEach(x => x.classList.remove('want')), 1500); } };
  ACT.thmmp = () => { if (G && G.t === 'm') [0, G.maj ? 4 : 3, 7].forEach(i => vo(G.root + i, A.now() + 0.05, 1.5, 0.22)); };
  ACT.thmma = el => { if (!G || G.t !== 'm' || G.done) return; G.done = 1; const ok = (el.dataset.v === '1') === G.maj, r = Store.answer(ok); Store.addXP(ok ? 1 : 0); Store.save(); $('#gres').innerHTML = (ok ? '<b style="color:#8be28b">✓ Верно!</b>' : '<b style="color:#ff6b5e">Это был ' + (G.maj ? 'мажор' : 'минор') + '.</b>') + ' <button class="chip on" data-a="thg" data-v="mm">Дальше</button>'; if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); };
  ACT.thbn = el => { const a = el.dataset.v.split(',').map(Number); bach(a[0], a[1]); };
  ACT.thgend = () => { G = null; menu(); };
})();
