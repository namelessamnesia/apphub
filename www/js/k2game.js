/* Michel — игры по Behringer K-2 MkII: «Что это?», «Кабели», «На слух». Подсказки + подробное объяснение после ответа. */
(function () {
  'use strict';
  const { esc, shuffle, pick } = UI;
  const D = window.K2D, K2 = window.K2;
  const jl = id => K2.jl ? K2.jl(id) : D.jack(id).ru;

  /* ---------- общие помощники ---------- */
  const uniq = a => a.filter((x, i) => a.indexOf(x) === i);
  function pickOpts(correctKey, items, keyOf, textOf, prefer) {   // → { options, correct }
    const c = items.find(x => keyOf(x) === correctKey), others = items.filter(x => keyOf(x) !== correctKey && textOf(x) !== textOf(c));
    const near = shuffle(others.filter(x => prefer && prefer(x))), far = shuffle(others.filter(x => !(prefer && prefer(x))));
    const chosen = [];
    near.concat(far).forEach(x => { if (chosen.length < 3 && !chosen.some(y => textOf(y) === textOf(x))) chosen.push(x); });
    const all = shuffle([c].concat(chosen));
    return { options: all.map(textOf), correct: all.indexOf(c) };
  }
  const ctlExplain = c => '<div class="sh-blk"><b>[' + c.n + '] ' + esc(c.ru) + ' · ' + esc(c.en) + '</b><p>' + esc(c.simple) + '</p></div><div class="sh-blk"><b>Как музыканту</b><p>' + esc(c.music) + '</p></div><div class="sh-blk"><b>Попробуй в лаборатории</b><p>' + esc(c.tryit) + '</p></div>';
  const jackExplain = j => '<div class="sh-blk"><b>[' + j.n + '] ' + esc(j.ru) + ' · ' + (j.dir === 'out' ? 'выход' : 'вход') + ' · ' + esc(j.v) + '</b><p>' + esc(j.simple) + '</p></div><div class="sh-blk"><b>Как музыканту</b><p>' + esc(j.music) + '</p></div>';

  /* ---------- мини-панель ---------- */
  const BOX = { osc: [4, 4, 136, 94], ctl: [144, 4, 32, 94], mix: [180, 4, 52, 94], hp: [236, 4, 120, 46], lp: [236, 52, 120, 46], fmod: [4, 102, 70, 66], cmod: [78, 102, 72, 66], mg: [154, 102, 72, 66], eg1: [230, 102, 126, 30], eg2: [230, 136, 126, 32], out: [4, 172, 66, 60], esp: [74, 172, 282, 60] };
  const BOXSEC = { fmod: 'Модуляция высоты', cmod: 'Модуляция среза', hp: 'ФВЧ', lp: 'ФНЧ', osc: 'Осцилляторы', ctl: 'Нота', mix: 'Микшер', mg: 'MG', eg1: 'EG 1', eg2: 'EG 2', out: 'Громкость', esp: 'Внешний сигнал (ESP)' };
  const POS = {
    vco1wave: [22, 32], pw: [54, 32], vco1scale: [86, 32], sync: [118, 32], vco2wave: [22, 72], vco2pitch: [54, 72], vco2scale: [86, 72], fm: [118, 72], porta: [160, 32], tune: [160, 72],
    mix1: [206, 32], mix2: [206, 72], hpc: [258, 27], hpp: [290, 27], lpc: [258, 75], lpp: [290, 75], ftype: [330, 75],
    fmMG: [22, 134], fmEG1: [54, 134], hpMG: [96, 126], hpEG2: [128, 126], lpMG: [96, 152], lpEG2: [128, 152], mgWave: [172, 134], mgFreq: [206, 134],
    eg1d: [250, 117], eg1a: [282, 117], eg1r: [314, 117], eg2h: [246, 152], eg2a: [270, 152], eg2d: [294, 152], eg2s: [318, 152], eg2r: [342, 152],
    vol: [37, 204], sigLevel: [106, 204], lowCut: [166, 204], highCut: [226, 204], cvAdj: [286, 204], thresh: [334, 204]
  };
  const SECOF = {}; D.C.forEach(c => { SECOF[c.id] = c.sec === 'fmod' ? 'fmod' : c.sec; });
  let panelN = 0;
  function panelSvg(hl) {
    const id = 'mp' + (++panelN); let s = '<svg class="mini" id="' + id + '" viewBox="0 0 360 236" role="img" aria-label="Панель K-2">';
    Object.keys(BOX).forEach(k => { const b = BOX[k]; s += '<rect class="bx' + (k === SECOF[hl] ? ' hx' : '') + '" x="' + b[0] + '" y="' + b[1] + '" width="' + b[2] + '" height="' + b[3] + '" rx="8"/>'; });
    s += '<g class="slab" style="display:none">'; Object.keys(BOX).forEach(k => { const b = BOX[k]; s += '<text x="' + (b[0] + 5) + '" y="' + (b[1] + 10) + '" class="bt">' + esc(BOXSEC[k]) + '</text>'; }); s += '</g>';
    Object.keys(POS).forEach(k => {
      const c = D.ctl(k), p = POS[k], on = k === hl;
      if (c.kind === 'sw') s += '<rect class="mk' + (on ? ' on' : '') + '" x="' + (p[0] - 5) + '" y="' + (p[1] - 8) + '" width="10" height="16" rx="3"/>';
      else s += '<circle class="mk' + (on ? ' on' : '') + '" cx="' + p[0] + '" cy="' + p[1] + '" r="' + (on ? 9 : 8) + '"/><line class="mt" x1="' + p[0] + '" y1="' + p[1] + '" x2="' + p[0] + '" y2="' + (p[1] - 6) + '" transform="rotate(' + ((k.length * 47) % 200 - 100) + ' ' + p[0] + ' ' + p[1] + ')"/>';
    });
    const hp = POS[hl]; s += '<circle class="pulse" cx="' + hp[0] + '" cy="' + hp[1] + '" r="13"/>';
    return { html: s + '</svg>', id };
  }

  /* ---------- Игра 1: «Что это?» ---------- */
  const SHORTS = D.C;
  function gWho() {
    const pool = D.C.filter(c => c.sec !== 'esp' || Math.random() < 0.3), c = pick(pool);
    const sameSec = x => x.sec === c.sec;
    const secName = D.SEC[c.sec];
    if (Math.random() < 0.55) {
      const pn = panelSvg(c.id), o = pickOpts(c.id, D.C, x => x.id, x => x.short, sameSec);
      return {
        prompt: 'Что делает подсвеченная ручка?', sub: 'Коснись подсказки, если не уверен: сначала скажу блок на панели.', html: pn.html, plays: [], options: o.options, correct: o.correct,
        hints: ['Эта ручка — в блоке «' + secName + '».', c.hint], onHint: n => { if (n === 1) { const e = document.getElementById(pn.id); if (e) e.querySelector('.slab').style.display = ''; } },
        whyHtml: '<b>Это «' + esc(c.ru) + '».</b> ' + ctlExplain(c)
      };
    }
    const o = pickOpts(c.id, D.C, x => x.id, x => x.ru, sameSec);
    return {
      prompt: 'Какая это ручка?', sub: '«' + c.short + '»', plays: [], options: o.options, correct: o.correct,
      hints: ['Блок на панели: «' + secName + '».', c.hint], whyHtml: ctlExplain(c)
    };
  }

  /* ---------- Игра 2: «Кабели» ---------- */
  const GOALS = [
    ['mg_a', 'pwm', 'Хочу, чтобы ширина импульса «дышала» сама'],
    ['mg_p', 'igain', 'Хочу тремоло: громкость «рубится» в такт качалке'],
    ['sh', 'voct', 'Хочу случайную мелодию: высота из ступенек Sample & Hold'],
    ['mg_p', 'shClk', 'Хочу, чтобы Sample & Hold «фотографировал» в темпе качалки'],
    ['white', 'shIn', 'Хочу дать Sample & Hold случайный сигнал для «фотографий»'],
    ['pink', 'ext', 'Хочу пустить шум прямо в фильтры (ветер, шипение)'],
    ['trigsw', 'strig', 'Хочу играть без клавиш: нота по нажатию кнопки TRIG SW'],
    ['eg2r', 'cutLP', 'Хочу, чтобы срез ФНЧ закрывался на ноте (перевёрнутая огибающая)'],
    ['kbd', 'cutLP', 'Хочу, чтобы чем выше нота, тем ярче звук (клавиатурное слежение)'],
    ['mg_p', 'eg1trig', 'Хочу, чтобы огибающая 1 запускалась ритмом качалки, а не клавишей'],
    ['mg_p', 'vtrig', 'Хочу, чтобы синт играл сам: ноты запускает качалка'],
    ['espEnv', 'cutLP', 'Хочу, чтобы срез «дышал» в такт громкости внешнего звука'],
    ['espTrig', 'eg1trig', 'Хочу запускать огибающую в такт барабанам с компьютера'],
    ['espFV', 'voct', 'Хочу играть синтом голосом: высота голоса → высота синта'],
    ['trig', 'shClk', 'Хочу новую ступеньку Sample & Hold на каждую нажатую ноту'],
    ['eg1', 'cutLP', 'Хочу, чтобы срез вёл EG 1, а не EG 2']
  ].map(g => ({ from: g[0], to: g[1], goal: g[2], key: g[0] + '>' + g[1], txt: jl(g[0]) + ' → ' + jl(g[1]) }));
  const cabWhy = g => '<div class="sh-blk"><b>' + esc(g.txt) + '</b><p>' + esc(D.PATCHTXT[g.key] || g.goal) + '</p></div><div class="sh-blk"><b>Откуда: ' + esc(D.jack(g.from).ru) + '</b><p>' + esc(D.jack(g.from).simple) + '</p></div><div class="sh-blk"><b>Куда: ' + esc(D.jack(g.to).ru) + '</b><p>' + esc(D.jack(g.to).simple) + '</p></div>';
  function gCab() {
    const r = Math.random(), g = pick(GOALS), SECJ = { main: 'Главный путь', mod: 'Модуляция и огибающие', key: 'Клавиатура и запуск', sh: 'Sample & Hold', vca: 'Отдельный VCA', noise: 'Шум и кнопка', esp: 'Внешний сигнал (ESP)', out: 'Выход' };
    if (r < 0.4) {   // цель → кабель
      const o = pickOpts(g.key, GOALS, x => x.key, x => x.txt, x => x.from === g.from || x.to === g.to);
      return { prompt: g.goal + '. Какой кабель воткнуть?', sub: 'Кабель идёт от выхода к входу: «откуда → куда».', plays: [], options: o.options, correct: o.correct,
        hints: ['Источник сигнала — из группы «' + SECJ[D.jack(g.from).sec] + '».', 'Куда: ' + D.jack(g.to).what], whyHtml: cabWhy(g) };
    }
    if (r < 0.75) {  // кабель → эффект
      const o = pickOpts(g.key, GOALS, x => x.key, x => x.goal.replace(/^Хочу,? (чтобы )?/, '').replace(/^./, m => m.toUpperCase()), x => x.from === g.from || x.to === g.to);
      return { prompt: 'Воткнули кабель «' + g.txt + '». Что получится?', sub: 'Подумай, что умеет источник и что принимает вход.', plays: [], options: o.options, correct: o.correct,
        hints: ['Источник: ' + D.jack(g.from).what, 'Приёмник: ' + D.jack(g.to).what], whyHtml: cabWhy(g) };
    }
    const j = pick(D.J), o = pickOpts(j.id, D.J, x => x.id, x => jl(x.id) + (x.dir === 'out' ? ' (выход)' : ' (вход)'), x => x.sec === j.sec);
    return { prompt: 'Что это за гнездо?', sub: '«' + j.what + '»', plays: [], options: o.options, correct: o.correct,
      hints: [(j.dir === 'out' ? 'Это ВЫХОД: сигнал из него выходит.' : 'Это ВХОД: сигнал в него приходит.') + ' Группа: «' + SECJ[j.sec] + '».', 'Диапазон напряжения: ' + j.v + '.'], whyHtml: jackExplain(j) };
  }

  /* ---------- Игра 3: «На слух» — настоящий движок K-2 ---------- */
  const BASE = { vco1wave: 1, mix1: 8, mix2: 0, lpc: 6, lpp: 2, eg2a: 0, eg2s: 9, eg2r: 1, vol: 6 };
  const EAR = [
    { id: 'lpc', set: { lpp: 5, lpc: 1 }, sweep: ['lpc', 1, 9, 3.2] },
    { id: 'lpp', set: { lpc: 3.5, lpp: 0 }, sweep: ['lpp', 0, 9.5, 3.2] },
    { id: 'hpc', set: { lpc: 9, hpp: 3, hpc: 0 }, sweep: ['hpc', 0, 7.5, 3.2] },
    { id: 'pw', set: { vco1wave: 6.7, pw: 0 }, sweep: ['pw', 0, 10, 3.2] },
    { id: 'vco1wave', set: { lpc: 8, vco1wave: 0 }, sweep: ['vco1wave', 0, 10, 3.4] },
    { id: 'vco2pitch', set: { sync: 1, mix1: 0, mix2: 8, vco2wave: 0, lpc: 8 }, sweep: ['vco2pitch', -1, 5, 3.4], why: 'При включённой синхронизации (OSC SYNC) высота определяется первым генератором, а ручка PITCH у второго меняет «поющий» тембр.' },
    { id: 'sync', set: { mix1: 0, mix2: 8, vco2wave: 0, vco2pitch: 4, lpc: 8 }, toggle: ['sync', 1.3], why: 'Слышно, как в середине фрагмента включился OSC SYNC: звук стал «рычащим».' },
    { id: 'fm', set: { mix1: 8, mix2: 0, vco2wave: 0, vco2scale: 2, fmMG: 2.5, lpc: 8, vco1wave: 0.6 }, toggle: ['fm', 1.3], why: 'Слышно, как в середине фрагмента включился FM: появился колокольный, «ржавый» оттенок.' },
    { id: 'vco2wave', set: { mix1: 6, mix2: 7, vco2pitch: 3.1, lpc: 8, vco2wave: 0 }, steps: ['vco2wave', [0, 1, 2, 3], 0.9], why: 'Ручка VCO 2 «Форма волны» перескакивает по положениям: обратная пила, квадрат, узкий импульс, RING.' },
    { id: 'porta', set: { porta: 5.5 }, notes: [[48, 0, 0.9], [60, 1, 0.9], [43, 2, 0.9], [55, 3, 0.9]] },
    { id: 'fmMG', set: { fmMG: 1.5, mgFreq: 5.4, mgWave: 5 }, hold: 3.6 },
    { id: 'lpMG', set: { lpc: 3.2, lpp: 6.5, lpMG: 5, mgFreq: 3.1, mgWave: 5 }, hold: 3.6 },
    { id: 'eg2a', set: { eg2a: 5.5, lpc: 8 }, notes: [[48, 0, 1.3], [55, 2, 1.3]], why: 'Звук нарастает не мгновенно, а постепенно: это Атака EG 2.' },
    { id: 'eg2r', set: { eg2r: 6.2, lpc: 8, eg2s: 9 }, notes: [[48, 0, 0.5], [55, 2, 0.5]], why: 'После отпускания клавиши звук ещё долго «тает»: это Спад (RELEASE) EG 2.' },
    { id: 'lpEG2', set: { lpc: 1.8, lpp: 6.5, lpEG2: 6.5, eg2a: 0, eg2d: 2.4, eg2s: 1.2 }, notes: [[43, 0, 0.6], [43, 0.9, 0.6], [43, 1.8, 0.6], [43, 2.7, 0.6]], why: 'На каждой ноте фильтр сначала открывается, а потом закрывается: «квак». Это огибающая EG 2, подведённая к срезу ФНЧ.' },
    { id: 'fmEG1', set: { fmEG1: 7, eg1a: 0, eg1r: 4, lpc: 8, eg2d: 3, eg2s: 6 }, notes: [[48, 0, 0.5], [48, 1, 0.5], [48, 2, 0.5], [48, 3, 0.5]] }
  ];
  let ear = { eng: null, tm: [], run: 0 };
  function earStop() { ear.run++; ear.tm.forEach(clearTimeout); ear.tm = []; clearInterval(ear.iv); if (ear.eng) { try { ear.eng.off(); } catch (e) { } const e = ear.eng; ear.eng = null; try { e.stop(); } catch (er) { } } }
  async function earPlay(c) {
    earStop(); const my = ++ear.run, ctx = A.ctx(); A.init();
    let eng; try { eng = await K2.start(ctx, A.out()); } catch (e) { return; }
    if (my !== ear.run) { eng.stop(); return; } ear.eng = eng;
    const base = Object.assign({}, BASE); D.C.forEach(x => { if (!(x.id in base)) base[x.id] = x.def; }); Object.assign(base, { mix1: 8, mix2: 0, lpc: 6, lpp: 2, eg2a: 0, eg2d: 3, eg2s: 9, eg2r: 1, vol: 6, vco1wave: 1, porta: 0, eg1a: 2, eg1d: 0 });
    eng.params(Object.assign(base, c.set)); eng.routes({});
    const at = (t, f) => ear.tm.push(setTimeout(() => { if (my === ear.run && ear.eng) f(); }, t * 1000));
    const T = c.sweep ? c.sweep[3] : c.hold || (c.notes ? c.notes[c.notes.length - 1][1] + c.notes[c.notes.length - 1][2] + 1 : c.steps ? 4 : 3.4);
    if (c.notes) { c.notes.forEach(n => { at(n[1], () => eng.on(n[0])); at(n[1] + n[2], () => eng.off()); }); }
    else { const n0 = c.id === 'sync' || c.id === 'vco2pitch' ? 45 : c.id === 'vco1wave' ? 48 : 48; at(0.02, () => eng.on(n0)); at(T, () => eng.off()); }
    if (c.sweep) { const [k, a, b, d] = c.sweep, t0 = Date.now(); ear.iv = setInterval(() => { const f = Math.min(1, (Date.now() - t0) / 1000 / d); eng.param(k, a + (b - a) * f); if (f >= 1) clearInterval(ear.iv); }, 40); }
    if (c.toggle) { at(c.toggle[1], () => eng.param(c.toggle[0], 1)); }
    if (c.steps) { c.steps[1].forEach((v, i) => at(i * c.steps[2], () => eng.param(c.steps[0], v))); }
    at(T + 1.6, earStop);
  }
  const _stop = A.stop; A.stop = function () { earStop(); return _stop.apply(this, arguments); };
  function gEar() {
    const c = pick(EAR), ctl = D.ctl(c.id), sameSec = x => x.sec === ctl.sec;
    const pool = EAR.map(e => D.ctl(e.id));
    const isToggle = !!c.toggle || c.id === 'vco2wave';
    const o = pickOpts(c.id, pool, x => x.id, x => x.ru, sameSec);
    return {
      prompt: c.toggle ? 'Что включили посреди фрагмента?' : c.steps ? 'Что щёлкает по положениям?' : c.notes || c.hold ? 'Какая настройка делает этот эффект?' : 'Какую ручку крутят?', sub: 'Нажми «Слушать» — можно несколько раз.',
      plays: [{ label: 'Слушать', fn: () => earPlay(c) }], options: o.options, correct: o.correct, auto: true,
      hints: ['Эта ручка — в блоке «' + D.SEC[ctl.sec] + '».', ctl.hint], whyHtml: (c.why ? '<div class="sh-blk"><b>Что было слышно</b><p>' + esc(c.why) + '</p></div>' : '') + ctlExplain(ctl)
    };
  }

  /* ---------- регистрация ---------- */
  UI.GAMES.push(
    { id: 'k2who', name: 'K-2: что это?', sub: 'Ручки и переключатели', ico: '◍', grp: 'k2', gen: gWho },
    { id: 'k2cab', name: 'K-2: кабели', sub: 'Откуда → куда воткнуть', ico: '⌁', grp: 'k2', gen: gCab },
    { id: 'k2ear', name: 'K-2: на слух', sub: 'Какая ручка крутится', ico: '♫', grp: 'k2', gen: gEar }
  );
})();
