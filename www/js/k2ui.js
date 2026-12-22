/* Michel — Лаборатория K-2 MkII: панель с ручками, гнёздами и патч-кабелями, клавиатура, рецепты. */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const D = window.K2D, K2 = window.K2;
  const KEY = 'michel.k2.v1';
  const COLORS = ['#ff4d3d', '#5cc4ff', '#f5c451', '#7bd88f', '#c18bff', '#ff8fd0', '#ffffff'];
  const SECJ = { main: 'Главный путь сигнала', mod: 'Модуляция и огибающие', key: 'Клавиатура и запуск', sh: 'Sample & Hold', vca: 'Отдельный VCA', noise: 'Шум и кнопка', esp: 'Внешний сигнал (ESP)', out: 'Выход' };

  const GROUPS = [
    { id: 'g_osc', t: 'Осцилляторы', d: 'Осциллятор (VCO) — «струна» синтезатора: электронный генератор, который сам звучит с постоянной высотой. У K-2 их два. Здесь ты выбираешь форму волны (тембр), октаву и подстройку.',
      b: [['VCO 1', ['vco1wave', 'pw', 'vco1scale', 'sync']], ['VCO 2', ['vco2wave', 'vco2pitch', 'vco2scale', 'fm']], ['Управление нотой', ['porta', 'tune']]] },
    { id: 'g_mix', t: 'Микшер', d: 'Два бегунка громкости: сколько звука от каждого генератора пойдёт дальше. Если оба на нуле — синт молчит.', b: [['', ['mix1', 'mix2']]] },
    { id: 'g_filt', t: 'Фильтры', d: 'Фильтр «стрижёт» часть звука. ФВЧ убирает низ, ФНЧ убирает верх. Звук сначала идёт через ФВЧ, потом через ФНЧ. «Резонанс» подчёркивает край среза — отсюда вой и «квак».',
      b: [['ФВЧ · режет низ', ['hpc', 'hpp']], ['ФНЧ · режет верх', ['lpc', 'lpp', 'ftype']]] },
    { id: 'g_mod', t: 'Модуляция', d: 'Модуляция — когда одна часть синта сама крутит ручку другой. Здесь решаешь, насколько сильно MG (качалка) и огибающие шевелят высоту и срезы фильтров. Пока ручки на нуле — ничего не шевелится.',
      b: [['Высота звука', ['fmMG', 'fmEG1']], ['Срез ФВЧ', ['hpMG', 'hpEG2']], ['Срез ФНЧ', ['lpMG', 'lpEG2']]] },
    { id: 'g_mg', t: 'MG — качалка', d: 'MG — Modulation Generator, он же LFO: медленно колеблется туда-сюда. Сам не звучит, только двигает другие ручки: даёт вибрато, вау-вау, сирены. Лампочка мигает в такт.', b: [['', ['mgWave', 'mgFreq']]], led: 'mg' },
    { id: 'g_eg', t: 'Огибающие', d: 'Огибающая — «сценарий одной ноты»: как значение меняется от нажатия клавиши до отпускания. EG 1 тянет высоту. EG 2 управляет громкостью (через усилитель VCA) и срезами.',
      b: [['EG 1 · высота', ['eg1d', 'eg1a', 'eg1r']], ['EG 2 · громкость и срезы', ['eg2h', 'eg2a', 'eg2d', 'eg2s', 'eg2r']]] },
    { id: 'g_out', t: 'Громкость', d: 'Общая громкость. Перед ней стоит усилитель VCA, которым управляет EG 2: без него ты бы слышал бесконечный гул.', b: [['', ['vol']]] }
  ];
  const ESPG = { id: 'g_esp', t: 'Внешний сигнал (ESP)', d: '«Ухо» синтезатора: слушает звук, пришедший по кабелю в ESP SIGNAL IN, и делает из него фильтрованный звук, огибающую громкости, напряжение высоты и сигнал «старт». Без кабеля в ESP SIGNAL IN ничего не происходит.', b: [['', ['sigLevel', 'lowCut', 'highCut', 'cvAdj', 'thresh']]] };

  const LBL = { cutHP: 'CUTOFF ФВЧ', cutLP: 'CUTOFF ФНЧ', mg_a: 'MG пила/треуг.', mg_p: 'MG импульс', espPre: 'ESP до фильтра', espPost: 'ESP после фильтра', voct: 'V/OCT IN', eg1trig: 'EG 1 TRIG IN', espIn: 'ESP IN' };
  const jl = id => { const j = D.jack(id); return LBL[id] || j.ru.replace(/ \(.*\)/, ''); };
  K2.jl = jl;
  let S = null;        // состояние страницы
  let eng = null;

  /* ---------- состояние ---------- */
  function defaults() { const v = {}; D.C.forEach(c => v[c.id] = c.def); return v; }
  function loadState() {
    let o = null; try { o = JSON.parse(localStorage.getItem(KEY)); } catch (e) { }
    const vals = Object.assign(defaults(), o && o.vals || {});
    const cables = (o && o.cables || []).filter(c => D.jack(c.from) && D.jack(c.to));
    return { vals, cables, sel: null, pend: null, hold: false, base: 48, drums: true, bpm: 118, riff: false, mode: 'wave', note: null, nextCol: cables.length };
  }
  let saveT = null;
  function save() { clearTimeout(saveT); saveT = setTimeout(() => { try { localStorage.setItem(KEY, JSON.stringify({ vals: S.vals, cables: S.cables })); } catch (e) { } }, 300); }
  const routes = () => { const r = {}; S.cables.forEach(c => { r[c.to] = c.from; }); return r; };
  function pushAll() { if (!eng) return; eng.params(S.vals); eng.routes(routes()); }
  function setVal(id, v, quiet) {
    const c = D.ctl(id); v = Math.max(c.min, Math.min(c.max, v)); if (c.kind !== 'knob') v = Math.round(v);
    S.vals[id] = v; if (eng) eng.param(id, v); paintCtl(id); if (!quiet) save();
  }

  /* ---------- форматирование ---------- */
  function fmtVal(c) {
    const v = S.vals[c.id];
    if (c.steps) return c.steps[Math.round(v)];
    if (c.kind === 'sw') return v ? 'ВКЛ' : 'ВЫКЛ';
    return (D.F[c.f] || D.F.num)(v);
  }

  /* ---------- HTML ---------- */
  function knobHtml(c) {
    if (c.kind === 'sw') {
      return '<div class="kc"><div class="sw' + (S.vals[c.id] ? ' on' : '') + '" data-a="k2sw" data-v="' + c.id + '" id="sw_' + c.id + '"><i></i></div><div class="kl">' + esc(c.ru) + '</div><div class="kv" id="kv_' + c.id + '"></div></div>';
    }
    return '<div class="kc"><div class="kn' + (c.kind === 'step' ? ' st' : '') + '" data-c="' + c.id + '" id="kn_' + c.id + '"><svg viewBox="0 0 64 64" width="64" height="64"><circle class="kt" cx="32" cy="32" r="26" transform="rotate(135 32 32)"/><circle class="kvv" cx="32" cy="32" r="26" transform="rotate(135 32 32)"/><circle class="kcap" cx="32" cy="32" r="18"/><g class="kp"><line x1="32" y1="32" x2="32" y2="17"/></g></svg></div><div class="kl">' + esc(c.ru) + '</div><div class="kv" id="kv_' + c.id + '"></div></div>';
  }
  function groupHtml(g) {
    return '<div class="card k2g" id="' + g.id + '"><div class="row sb"><h2 style="margin:0">' + esc(g.t) + '</h2>' + (g.led ? '<span class="led" id="led_mg"></span>' : '') + '</div><p class="sub small" style="margin:6px 0 4px">' + esc(g.d) + '</p>' +
      g.b.map(b => (b[0] ? '<div class="k2sub">' + esc(b[0]) + '</div>' : '') + '<div class="kgrid">' + b[1].map(id => knobHtml(D.ctl(id))).join('') + '</div>').join('') + '</div>';
  }
  function jackHtml(j) {
    return '<div class="jc" data-j="' + j.id + '"><div class="jk ' + j.dir + '" id="jk_' + j.id + '"><i></i></div><span>' + esc(jl(j.id)) + '</span></div>';
  }
  function jackGroup(dir) {
    const J = D.J.filter(j => j.dir === dir); let out = '', last = null;
    const order = ['main', 'mod', 'key', 'sh', 'vca', 'noise', 'esp', 'out'];
    order.forEach(s => {
      const L = J.filter(j => j.sec === s); if (!L.length) return;
      out += '<div class="jcap">' + SECJ[s] + '</div>' + L.map(jackHtml).join('');
    });
    return out;
  }
  function keysHtml() {
    const wh = [0, 2, 4, 5, 7, 9, 11, 12, 14, 16], bk = { 1: 0, 3: 1, 6: 3, 8: 4, 10: 5, 13: 7, 15: 8 };
    let h = '<div class="pkeys" id="pkeys">' + wh.map((o, i) => '<div class="pk" data-o="' + o + '"></div>').join('');
    Object.keys(bk).forEach(o => { h += '<div class="pk blk" data-o="' + o + '" style="left:' + ((bk[o] + 1) * 10 - 3.1) + '%"></div>'; });
    return h + '</div>';
  }
  function page() {
    const flow = [['g_osc', 'Генераторы'], ['g_mix', 'Микшер'], ['g_filt', 'Фильтры'], ['g_out', 'VCA · выход']];
    const side = [['g_mod', 'Модуляция'], ['g_mg', 'MG'], ['g_eg', 'Огибающие'], ['g_patch', 'Кабели'], ['g_esp', 'ESP'], ['g_rec', 'Рецепты']];
    return '<h1>K-2 MkII</h1><div class="sub">Полуинструментальный аналоговый синт Behringer (дань Korg MS-20). Здесь всё по панели: крути ручки, переключай, соединяй кабелями и слушай. Названия и номера — из руководства.</div>' +
      '<div class="card k2top"><canvas id="k2scope" class="scope"></canvas><div class="row" style="margin-top:8px;gap:14px;flex-wrap:wrap"><span class="led-l"><span class="led" id="led_eg1"></span>EG 1</span><span class="led-l"><span class="led" id="led_eg2"></span>EG 2</span><span class="led-l"><span class="led" id="led_trig"></span>GATE</span><span class="led-l"><span class="led red" id="led_peak"></span>PEAK</span><span class="grow"></span><button class="pill sm" data-a="k2mode" id="k2modeb">Спектр</button></div></div>' +
      '<div class="lbl">Путь звука (нажми — перейду)</div><div class="flow">' + flow.map((f, i) => (i ? '<i>→</i>' : '') + '<button data-a="k2go" data-v="' + f[0] + '">' + f[1] + '</button>').join('') + '</div>' +
      '<div class="flow">' + side.map(f => '<button data-a="k2go" data-v="' + f[0] + '">' + f[1] + '</button>').join('') + '</div>' +
      '<div class="card"><div class="sub small">Как пользоваться: <b>коснись</b> ручки или гнезда — внизу появится объяснение (нажми на него — подробнее). <b>Тяни вверх-вниз</b>, чтобы крутить. Двойное касание — вернуть значение. Нажми клавишу внизу, а «Держать» оставит ноту звучать, пока крутишь.</div></div>' +
      GROUPS.map(groupHtml).join('') +
      '<div class="card k2g" id="g_patch"><h2 style="margin:0">Патч-панель</h2><p class="sub small" style="margin:6px 0 4px">Печатные линии на корпусе — это внутренние связи (например MG → высота). Кабель их <b>перекрывает</b>: ручка начинает слушать то, что пришло по кабелю. Соединяй <span class="acc">выход (оранжевый)</span> → <span style="color:var(--acc2)">вход (синий)</span>: протяни от гнезда к гнезду или коснись одного, потом другого. Касание кабеля — объяснение и удаление.</p>' +
      '<div class="pbay" id="pbay"><svg class="cab" id="cab"></svg><div class="pcols"><div><div class="jhead out">ОТКУДА · выходы</div><div class="jgrid">' + jackGroup('out') + '</div></div><div><div class="jhead in">КУДА · входы</div><div class="jgrid">' + jackGroup('in') + '</div></div></div></div>' +
      '<div class="row mt" style="gap:10px"><button class="btn" id="trigbtn" style="flex:1">● TRIG SW — ручной запуск</button><button class="btn danger" data-a="k2uncable" style="flex:none;width:auto;padding:0 16px">Вынуть все</button></div><div id="cablelist" class="pills mt" style="gap:8px"></div></div>' +
      groupHtml(ESPG) +
      '<div class="card k2g" id="g_rec"><h2 style="margin:0">Рецепты</h2><p class="sub small" style="margin:6px 0 8px">Нажми «Собрать» — выставлю ручки и воткну кабели, нота зазвучит сама. Потом крути и слушай, что меняется.</p>' +
      D.RECIPES.map(r => '<div class="rec"><div class="grow"><b>' + esc(r.t) + '</b><div class="sub small">' + esc(r.why) + '</div></div><button class="btn sm" data-a="k2rec" data-v="' + r.id + '">Собрать</button></div>').join('') + '<button class="btn danger mt" data-a="k2reset">Сбросить всё</button></div>' +
      '<div style="height:24px"></div>' +
      '<div class="k2dock" id="k2dock"><div class="k2info" id="k2info" data-a="k2more"></div><div class="row k2bar"><button class="pill sm" data-a="k2oct" data-v="-12">Окт −</button><button class="pill sm" data-a="k2oct" data-v="12">Окт +</button><button class="pill sm red" id="holdb" data-a="k2hold">Держать</button><button class="pill sm" id="riffb" data-a="k2riff">▶ Рифф</button><button class="pill sm" data-a="k2stop">■</button></div>' + keysHtml() + '</div>' +
      '<div class="k2sheet" id="k2sheet"><div class="sh-bg" data-a="k2close"></div><div class="sh-body" id="k2shb"></div></div>';
  }

  /* ---------- рисуем ручки ---------- */
  function paintCtl(id) {
    const c = D.ctl(id), v = S.vals[id], f = (v - c.min) / (c.max - c.min);
    const kn = $('#kn_' + id);
    if (kn) { const arc = kn.querySelector('.kvv'), p = kn.querySelector('.kp'); const C = 2 * Math.PI * 26; arc.style.strokeDasharray = (f * 0.75 * C) + ' ' + C; p.setAttribute('transform', 'rotate(' + (-135 + 270 * f) + ' 32 32)'); }
    const sw = $('#sw_' + id); if (sw) sw.classList.toggle('on', !!v);
    const kv = $('#kv_' + id); if (kv) kv.textContent = fmtVal(c);
    if (S.sel && S.sel.t === 'c' && S.sel.id === id) paintInfo();
  }
  function paintAll() { D.C.forEach(c => paintCtl(c.id)); }

  /* ---------- информационная полоса и лист ---------- */
  function paintInfo() {
    const el = $('#k2info'); if (!el) return;
    const s = S.sel;
    if (!s) { el.innerHTML = '<div class="sub small">Коснись любой ручки или гнезда — расскажу, что это. Тяни ручку вверх-вниз, чтобы крутить.</div>'; return; }
    if (s.t === 'c') { const c = D.ctl(s.id); el.innerHTML = '<div class="row sb"><b>' + esc(c.ru) + '</b><span class="mono warn">' + esc(fmtVal(c)) + '</span></div><div class="sub small">' + esc(c.short) + '</div><div class="more">подробнее ›</div>'; }
    else if (s.t === 'j') { const j = D.jack(s.id); el.innerHTML = '<div class="row sb"><b>' + esc(j.ru) + '</b><span class="chip" style="margin:0">' + (j.dir === 'out' ? 'выход' : 'вход') + '</span></div><div class="sub small">' + esc(j.what) + '</div><div class="more">подробнее ›</div>'; }
    else if (s.t === 'cab') { const c = S.cables[s.i]; if (!c) return; el.innerHTML = '<b>' + esc(D.jack(c.from).ru) + ' → ' + esc(D.jack(c.to).ru) + '</b><div class="sub small">' + esc(cableText(c)) + '</div><div class="more">подробнее ›</div>'; }
  }
  function cableText(c) { return D.PATCHTXT[c.from + '>' + c.to] || ''; }
  function cableFull(c) {
    const a = D.jack(c.from), b = D.jack(c.to), t = cableText(c);
    return '<h3>' + esc(a.ru) + ' → ' + esc(b.ru) + '</h3>' + (t ? '<div class="sh-blk"><b>Что произойдёт</b><p>' + esc(t) + '</p></div>' : '') +
      '<div class="sh-blk"><b>Откуда: ' + esc(a.ru) + '</b><p>' + esc(a.what) + '</p></div><div class="sh-blk"><b>Куда: ' + esc(b.ru) + '</b><p>' + esc(b.what) + '</p><p class="sub small">' + esc(b.simple) + '</p></div>';
  }
  function openSheet() {
    const s = S.sel; if (!s) return; const b = $('#k2shb'); let h = '';
    if (s.t === 'c') {
      const c = D.ctl(s.id);
      h = '<div class="chip">[' + c.n + '] · ' + esc(D.SEC[c.sec]) + '</div><h2 style="margin:6px 0 2px">' + esc(c.ru) + '</h2><div class="mono sub small">' + esc(c.en) + '</div>' +
        '<div class="sh-blk"><b>Сейчас</b><p class="mono warn">' + esc(fmtVal(c)) + '</p></div>' +
        '<div class="sh-blk"><b>Простыми словами</b><p>' + esc(c.simple) + '</p></div><div class="sh-blk"><b>Как музыканту</b><p>' + esc(c.music) + '</p></div><div class="sh-blk"><b>Попробуй</b><p>' + esc(c.tryit) + '</p></div>' +
        '<button class="btn sm" data-a="k2defval" data-v="' + c.id + '">Вернуть значение по умолчанию</button>';
    } else if (s.t === 'j') {
      const j = D.jack(s.id), cs = S.cables.map((c, i) => [c, i]).filter(x => x[0].from === j.id || x[0].to === j.id);
      h = '<div class="chip">[' + j.n + '] · ' + (j.dir === 'out' ? 'ВЫХОД' : 'ВХОД') + ' · ' + esc(j.v) + '</div><h2 style="margin:6px 0 2px">' + esc(j.ru) + '</h2><div class="sub small">' + esc(j.sub) + '</div>' +
        '<div class="sh-blk"><b>Что это</b><p>' + esc(j.what) + '</p></div><div class="sh-blk"><b>Простыми словами</b><p>' + esc(j.simple) + '</p></div><div class="sh-blk"><b>Как музыканту</b><p>' + esc(j.music) + '</p></div>' +
        (cs.length ? '<div class="sh-blk"><b>Подключено</b>' + cs.map(x => '<div class="row sb" style="padding:6px 0"><span>' + esc(D.jack(x[0].from).ru) + ' → ' + esc(D.jack(x[0].to).ru) + '</span><button class="pill sm" data-a="k2rm" data-v="' + x[1] + '">Вынуть</button></div>').join('') + '</div>' : '');
    } else if (s.t === 'cab') {
      const c = S.cables[s.i]; if (!c) return; h = cableFull(c) + '<button class="btn danger sm mt" data-a="k2rm" data-v="' + s.i + '">Вынуть кабель</button>';
    } else if (s.t === 'rec') {
      const r = D.RECIPES.find(x => x.id === s.id); h = '<h2 style="margin:0 0 4px">' + esc(r.t) + '</h2><p class="sub">' + esc(r.why) + '</p><div class="sh-blk"><b>Что собрано</b>' + r.steps.map(x => '<p>• ' + esc(x) + '</p>').join('') + '</div><p class="sub small">Теперь крути ручки сам и слушай. Нота держится, пока не нажмёшь ■.</p>';
    }
    b.innerHTML = h + '<button class="btn mt" data-a="k2close">Закрыть</button>'; $('#k2sheet').classList.add('on');
  }
  ACT.k2more = () => openSheet();
  ACT.k2close = () => $('#k2sheet') && $('#k2sheet').classList.remove('on');
  function select(t, id, i) { S.sel = { t, id, i }; paintInfo(); document.querySelectorAll('.kc.sel,.jc.sel').forEach(x => x.classList.remove('sel')); if (t === 'c') { const e = $('#kn_' + id) || $('#sw_' + id); if (e) e.closest('.kc').classList.add('sel'); } if (t === 'j') { const e = $('#jk_' + id); if (e) e.closest('.jc').classList.add('sel'); } }

  /* ---------- ручки: жесты ---------- */
  let drag = null, lastTap = { id: null, t: 0 };
  function onDown(e) {
    const kn = e.target.closest('.kn'); const jc = e.target.closest('.jk');
    if (kn) {
      const id = kn.dataset.c, c = D.ctl(id); drag = { k: 'knob', id, y0: e.clientY, v0: S.vals[id], moved: false, t0: Date.now(), pid: e.pointerId };
      kn.setPointerCapture(e.pointerId); select('c', id); e.preventDefault(); kn.classList.add('act');
    } else if (jc) {
      const id = jc.parentElement.dataset.j; drag = { k: 'cable', from: id, x0: e.clientX, y0: e.clientY, moved: false, pid: e.pointerId };
      jc.setPointerCapture(e.pointerId); e.preventDefault();
    }
  }
  function onMove(e) {
    if (!drag || e.pointerId !== drag.pid) return;
    if (drag.k === 'knob') {
      const c = D.ctl(drag.id), dy = drag.y0 - e.clientY; if (Math.abs(dy) > 4) drag.moved = true;
      if (!drag.moved) return;
      if (c.kind === 'step') setVal(drag.id, drag.v0 + Math.round(dy / 34));
      else setVal(drag.id, drag.v0 + dy / 150 * (c.max - c.min));
    } else {
      if (!drag.moved && Math.hypot(e.clientX - drag.x0, e.clientY - drag.y0) > 9) { drag.moved = true; setPend(drag.from, true); }
      if (drag.moved) { drag.x = e.clientX; drag.y = e.clientY; drawCables(); autoScroll(e.clientY); }
    }
  }
  let asRaf = 0;
  function autoScroll(y) {
    const p = $('#page'), r = p.getBoundingClientRect(); let d = 0;
    if (y < r.top + 70) d = -10; else if (y > r.bottom - 200) d = 10;
    cancelAnimationFrame(asRaf); if (d && drag && drag.k === 'cable') { const loop = () => { if (!drag || !drag.moved) return; p.scrollTop += d; drawCables(); asRaf = requestAnimationFrame(loop); }; asRaf = requestAnimationFrame(loop); }
  }
  function onUp(e) {
    if (!drag || e.pointerId !== drag.pid) return; const d = drag; drag = null; cancelAnimationFrame(asRaf);
    if (d.k === 'knob') {
      const kn = $('#kn_' + d.id); if (kn) kn.classList.remove('act');
      const c = D.ctl(d.id);
      if (!d.moved) {
        const now = Date.now();
        if (lastTap.id === d.id && now - lastTap.t < 380) { setVal(d.id, c.def); lastTap = { id: null, t: 0 }; UI.toast('Вернул: ' + fmtVal(c)); }
        else { lastTap = { id: d.id, t: now }; if (c.kind === 'step') setVal(d.id, (S.vals[d.id] + 1) % (c.max + 1)); }
      }
    } else {
      if (!d.moved) { jackTap(d.from); }
      else {
        const t = document.elementFromPoint(e.clientX, e.clientY), jc = t && t.closest && t.closest('.jc');
        if (jc && jc.dataset.j !== d.from) connect(d.from, jc.dataset.j); else { setPend(null); }
        drawCables();
      }
    }
  }
  ACT.k2sw = el => { const id = el.dataset.v; setVal(id, S.vals[id] ? 0 : 1); select('c', id); };
  ACT.k2defval = el => { const c = D.ctl(el.dataset.v); setVal(c.id, c.def); openSheet(); };

  /* ---------- кабели ---------- */
  function setPend(id, keep) { S.pend = id; document.querySelectorAll('.jc.pend').forEach(x => x.classList.remove('pend')); if (id) { const e = $('#jk_' + id); if (e) e.closest('.jc').classList.add('pend'); } if (!id) drawCables(); }
  function jackTap(id) {
    select('j', id);
    if (S.pend && S.pend !== id) { const p = S.pend; setPend(null); connect(p, id); return; }
    if (S.pend === id) { setPend(null); return; }
    setPend(id);
    const j = D.jack(id); UI.toast(j.dir === 'out' ? 'Теперь коснись входа (синий), куда вести кабель' : 'Теперь коснись выхода (оранжевый), откуда вести кабель');
  }
  function connect(a, b) {
    const A_ = D.jack(a), B_ = D.jack(b); setPend(null);
    if (A_.dir === B_.dir) { UI.toast(A_.dir === 'out' ? 'Это два выхода. Кабель идёт от выхода к входу' : 'Это два входа. Кабель идёт от выхода к входу'); return; }
    let from = a, to = b; if (A_.dir === 'in') { from = b; to = a; }
    const old = S.cables.findIndex(c => c.to === to); let note = '';
    if (old >= 0) { if (S.cables[old].from === from) { UI.toast('Этот кабель уже воткнут'); return; } S.cables.splice(old, 1); note = ' (прошлый кабель вынут: вход принимает один)'; }
    S.cables.push({ from, to, col: (S.nextCol++) % COLORS.length });
    if (eng) eng.routes(routes()); save(); drawCables(); renderCableList();
    S.sel = { t: 'cab', i: S.cables.length - 1 }; paintInfo();
    UI.toast(jl(from) + ' → ' + jl(to) + note);
    if (!S.hold && !S.riff) setTimeout(() => UI.toast('Нажми клавишу или «Держать», чтобы услышать'), 1900);
  }
  function removeCable(i) { S.cables.splice(i, 1); S.sel = null; if (eng) eng.routes(routes()); save(); drawCables(); renderCableList(); paintInfo(); }
  ACT.k2rm = el => { removeCable(+el.dataset.v); ACT.k2close(); };
  ACT.k2uncable = () => { S.cables = []; if (eng) eng.routes({}); save(); drawCables(); renderCableList(); UI.toast('Все кабели вынуты'); };
  function renderCableList() {
    const el = $('#cablelist'); if (!el) return;
    el.innerHTML = S.cables.length ? S.cables.map((c, i) => '<button class="pill sm" data-a="k2cab" data-v="' + i + '" style="border-color:' + COLORS[c.col % COLORS.length] + '">' + esc(jl(c.from)) + ' → ' + esc(jl(c.to)) + '</button>').join('') : '<span class="sub small">Кабелей нет: работают только внутренние связи.</span>';
  }
  ACT.k2cab = el => { select('cab', null, +el.dataset.v); openSheet(); };
  function center(id) { const e = $('#jk_' + id), bay = $('#pbay'); if (!e || !bay) return null; const r = e.getBoundingClientRect(), b = bay.getBoundingClientRect(); return [r.left - b.left + r.width / 2, r.top - b.top + r.height / 2]; }
  function path(p, q) { const dx = Math.abs(q[0] - p[0]), dy = Math.abs(q[1] - p[1]), sag = 30 + Math.min(120, (dx + dy) * 0.22); return 'M' + p[0] + ',' + p[1] + ' C' + p[0] + ',' + (p[1] + sag) + ' ' + q[0] + ',' + (q[1] + sag) + ' ' + q[0] + ',' + q[1]; }
  function drawCables() {
    const svg = $('#cab'), bay = $('#pbay'); if (!svg || !bay) return;
    const w = bay.clientWidth, h = bay.clientHeight; svg.setAttribute('width', w); svg.setAttribute('height', h); svg.setAttribute('viewBox', '0 0 ' + w + ' ' + h);
    let s = '';
    S.cables.forEach((c, i) => {
      const p = center(c.from), q = center(c.to); if (!p || !q) return; const d = path(p, q), col = COLORS[c.col % COLORS.length];
      s += '<g class="cb" data-i="' + i + '"><path d="' + d + '" class="o"/><path d="' + d + '" class="c" stroke="' + col + '"/><path d="' + d + '" class="h"/><path d="' + d + '" class="hit" data-i="' + i + '"/>' +
        [p, q].map(z => '<circle cx="' + z[0] + '" cy="' + z[1] + '" r="15" fill="' + col + '" stroke="#000" stroke-opacity=".5"/><circle cx="' + z[0] + '" cy="' + z[1] + '" r="7" fill="#0b0f16"/>').join('') + '</g>';
    });
    if (drag && drag.k === 'cable' && drag.moved && drag.x !== undefined) {
      const p = center(drag.from), b = bay.getBoundingClientRect(); if (p) { const q = [drag.x - b.left, drag.y - b.top]; s += '<path d="' + path(p, q) + '" class="c tmp"/><circle cx="' + q[0] + '" cy="' + q[1] + '" r="13" fill="#fff" fill-opacity=".85"/>'; }
    }
    svg.innerHTML = s;
    document.querySelectorAll('.jk.used').forEach(x => x.classList.remove('used')); S.cables.forEach(c => { [c.from, c.to].forEach(id => { const e = $('#jk_' + id); if (e) e.classList.add('used'); }); });
  }
  function onCabTap(e) { const h = e.target.closest && e.target.closest('.hit'); if (!h) return; const i = +h.dataset.i; select('cab', null, i); openSheet(); }

  /* ---------- клавиатура ---------- */
  let keyDown = null;
  function keyNote(el) { return S.base + (+el.dataset.o); }
  function noteOn(m) { S.note = m; if (eng) eng.on(m); const e = $('#led_trig'); }
  function noteOff() { if (S.hold) return; if (eng) eng.off(); }
  function kDown(e) {
    const k = e.target.closest('.pk'); if (!k) return; e.preventDefault(); k.setPointerCapture && 0;
    keyDown = { pid: e.pointerId, el: k }; k.classList.add('dn'); noteOn(keyNote(k));
  }
  function kMove(e) {
    if (!keyDown || e.pointerId !== keyDown.pid) return;
    const t = document.elementFromPoint(e.clientX, e.clientY), k = t && t.closest && t.closest('.pk');
    if (k && k !== keyDown.el) { keyDown.el.classList.remove('dn'); keyDown.el = k; k.classList.add('dn'); noteOn(keyNote(k)); }
  }
  function kUp(e) { if (!keyDown || e.pointerId !== keyDown.pid) return; keyDown.el.classList.remove('dn'); keyDown = null; noteOff(); }
  ACT.k2oct = el => { S.base = Math.max(24, Math.min(72, S.base + (+el.dataset.v))); UI.toast('Нижняя клавиша: ' + A.mname(S.base)); };
  ACT.k2hold = () => { S.hold = !S.hold; $('#holdb').classList.toggle('on', S.hold); if (!S.hold && !keyDown && eng) eng.off(); if (S.hold && !keyDown && eng) { eng.on(S.note || S.base + 7); } };
  ACT.k2stop = () => { S.hold = false; $('#holdb').classList.remove('on'); stopRiff(); if (eng) { eng.off(); eng.sw(0); } };

  /* ---------- рифф ---------- */
  let riffT = null, riffStep = 0;
  const RIFF = [0, null, 0, 12, null, 3, null, 7, 0, null, 0, null, 10, null, 7, null];
  function startRiff() {
    S.riff = true; $('#riffb').classList.add('on'); $('#riffb').textContent = '■ Рифф'; riffStep = 0;
    const step = () => {
      if (!S.riff) return; const sp = 60 / S.bpm / 4 * 1000, i = riffStep % 16, n = RIFF[i];
      if (S.drums) { const c = A.ctx(), t = c.currentTime + 0.02; if (i % 4 === 0) A.kick(t, A.out()); if (i % 4 === 2) A.hat(t, A.out(), false, 0.5); }
      if (n !== null && eng) { eng.on(S.base - 12 + n); setTimeout(() => { if (S.riff && !S.hold && eng) eng.off(); }, sp * 0.55); }
      riffStep++; riffT = setTimeout(step, sp);
    };
    step();
  }
  function stopRiff() { S.riff = false; clearTimeout(riffT); const b = $('#riffb'); if (b) { b.classList.remove('on'); b.textContent = '▶ Рифф'; } }
  ACT.k2riff = () => { if (S.riff) { stopRiff(); if (eng && !S.hold) eng.off(); } else startRiff(); };

  /* ---------- рецепты ---------- */
  function resetAll() { S.vals = defaults(); S.cables = []; S.nextCol = 0; }
  ACT.k2reset = () => { stopRiff(); resetAll(); pushAll(); paintAll(); drawCables(); renderCableList(); save(); if (eng) eng.off(); S.hold = false; $('#holdb').classList.remove('on'); UI.toast('Всё сброшено'); };
  ACT.k2rec = el => {
    const r = D.RECIPES.find(x => x.id === el.dataset.v); stopRiff(); resetAll();
    Object.keys(r.set).forEach(k => { S.vals[k] = r.set[k]; });
    r.cables.forEach((c, i) => S.cables.push({ from: c[0], to: c[1], col: i % COLORS.length })); S.nextCol = r.cables.length;
    pushAll(); paintAll(); drawCables(); renderCableList(); save();
    S.hold = true; $('#holdb').classList.add('on'); if (eng) { eng.off(); setTimeout(() => eng && eng.on(r.note || 48), 30); } S.note = r.note || 48;
    S.sel = { t: 'rec', id: r.id }; openSheet();
    if (r.cables.length) setTimeout(() => $('#g_patch') && document.querySelector('#page').scrollTo({ top: $('#g_patch').offsetTop - 10, behavior: 'smooth' }), 400);
  };
  ACT.k2go = el => { const t = $('#' + el.dataset.v); if (t) $('#page').scrollTo({ top: t.offsetTop - 8, behavior: 'smooth' }); };
  ACT.k2mode = () => { S.mode = S.mode === 'wave' ? 'spec' : 'wave'; $('#k2modeb').textContent = S.mode === 'wave' ? 'Спектр' : 'Осциллограф'; };

  /* ---------- анимация: осциллограф, лампочки ---------- */
  let raf = 0;
  function frame() {
    raf = requestAnimationFrame(frame);
    const c = $('#k2scope'); if (!c) return; const an = A.analyser(), m = (eng && eng.meters) || {};
    const w = c.width = c.clientWidth * 2, h = c.height = c.clientHeight * 2, g = c.getContext('2d'); g.clearRect(0, 0, w, h);
    if (an) {
      if (S.mode === 'spec') { const d = new Uint8Array(an.frequencyBinCount); an.getByteFrequencyData(d); g.fillStyle = 'rgba(255,77,61,.8)'; const n = 120; for (let i = 0; i < n; i++) { const k = Math.floor(Math.pow(i / n, 2.1) * 520) + 1, v = d[k] / 255; g.fillRect(i * w / n, h - v * h, w / n - 1, v * h); } }
      else { const d = new Uint8Array(an.fftSize); an.getByteTimeDomainData(d); g.strokeStyle = '#ff4d3d'; g.lineWidth = 3; g.beginPath(); let st = 0; for (let i = 1; i < 1000; i++) if (d[i - 1] < 128 && d[i] >= 128) { st = i; break; } for (let i = 0; i < 900; i++) { const x = i * w / 900, y = (1 - (d[st + i] / 255)) * h; i ? g.lineTo(x, y) : g.moveTo(x, y); } g.stroke(); }
    }
    const L = (id, v) => { const e = $('#' + id); if (e) e.style.opacity = Math.max(0.12, Math.min(1, v)); };
    L('led_mg', 0.15 + Math.abs(m.mg || 0)); L('led_eg1', m.eg1 || 0); L('led_eg2', m.eg2 || 0); L('led_trig', m.trig || 0); L('led_peak', m.peak ? 1 : 0);
  }

  /* ---------- запуск ---------- */
  ACT.k2lab = () => {
    A.init(); S = loadState();
    UI.push(page);
    setTimeout(init, 0);
    const lt = setInterval(() => Store.labMinute(), 60000);
    UI.cleanup = () => {
      clearInterval(lt); cancelAnimationFrame(raf); cancelAnimationFrame(asRaf); stopRiff(); clearTimeout(saveT);
      try { localStorage.setItem(KEY, JSON.stringify({ vals: S.vals, cables: S.cables })); } catch (e) { }
      if (eng) { eng.off(); eng.stop(); eng = null; }
      const p = $('#page'); p.removeEventListener('pointerdown', onDown); p.removeEventListener('pointermove', onMove); p.removeEventListener('pointerup', onUp); p.removeEventListener('pointercancel', onUp); p.removeEventListener('pointerdown', kDown); p.removeEventListener('pointermove', kMove); p.removeEventListener('pointerup', kUp); p.removeEventListener('pointercancel', kUp); p.removeEventListener('click', onCabTap);
      window.removeEventListener('resize', drawCables); S = null;
    };
  };
  async function init() {
    const p = $('#page'); if (!p || !S) return;
    p.addEventListener('pointerdown', onDown); p.addEventListener('pointermove', onMove); p.addEventListener('pointerup', onUp); p.addEventListener('pointercancel', onUp);
    p.addEventListener('pointerdown', kDown); p.addEventListener('pointermove', kMove); p.addEventListener('pointerup', kUp); p.addEventListener('pointercancel', kUp); p.addEventListener('click', onCabTap);
    window.addEventListener('resize', drawCables);
    paintAll(); paintInfo(); renderCableList(); requestAnimationFrame(() => { drawCables(); setTimeout(drawCables, 400); });
    p.querySelectorAll('.kc').forEach(x => { /* выбор переключателей */ });
    try { eng = await K2.start(A.ctx(), A.out()); pushAll(); } catch (e) { UI.toast('Не удалось запустить звук: ' + e.message); }
    if (!S) { if (eng) eng.stop(); return; }
    raf = requestAnimationFrame(frame);
    const tb = $('#trigbtn'); const tOn = e => { e.preventDefault(); if (eng) eng.sw(1); tb.classList.add('dn'); }, tOff = () => { if (eng) eng.sw(0); tb.classList.remove('dn'); };
    tb.addEventListener('pointerdown', tOn); tb.addEventListener('pointerup', tOff); tb.addEventListener('pointerleave', tOff); tb.addEventListener('pointercancel', tOff);
    document.fonts && document.fonts.ready.then(drawCables);
  }
})();
