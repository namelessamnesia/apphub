/* Michel — Студия: шпаргалка «ручки по источникам», «Что НЕ делать» + новые игры «Услышь и исправь», «Можно или нельзя?», «Значения». */
(function () {
  'use strict';
  const { esc, ACT, shuffle, pick } = UI;

  /* ---------- пункты в меню Студии ---------- */
  const baseStudio = UI.screens.studio;
  UI.screens.studio = function () {
    const extra = [
      ['sheet', '🎚', 'Ручки по источникам', 'Кик, бас, вокал, шины, мастер: что крутить и какие значения'],
      ['donts', '⛔', 'Чего НЕ делать', '12 главных ошибок в синтезе и сведении'],
      ['gear', '🎛', 'Железо → FL 26', 'The Hacker и Rebotini: что у них стоит и как это сделать у себя']
    ];
    return baseStudio().replace(/$/, '') + '<div class="lbl">Сведение и мастеринг</div>' +
      extra.map(x => '<div class="card tap row" data-a="' + x[0] + '"><span style="font-size:30px;width:40px;text-align:center;color:var(--acc)">' + x[1] + '</span><div class="grow"><h3>' + x[2] + '</h3><div class="sub small">' + x[3] + '</div></div><span class="dim">›</span></div>').join('');
  };

  /* ---------- шпаргалка ---------- */
  ACT.sheet = () => { UI.sheetId = UI.sheetId || window.SHEET[0].id; UI.push(sheetPage); };
  ACT.sheetpick = el => { UI.sheetId = el.dataset.v; UI.renderPage(); };
  function sheetPage() {
    const sel = window.SHEET.find(x => x.id === UI.sheetId) || window.SHEET[0];
    return '<h1>Ручки по источникам</h1><div class="sub" style="margin-bottom:10px">Стартовые значения — это точка отсчёта, а не закон. Крути на слух и сравнивай «до/после» на одинаковой громкости.</div>' +
      '<div class="pills" style="flex-wrap:wrap">' + window.SHEET.map(x => '<button class="pill ' + (x.id === sel.id ? 'on' : '') + '" data-a="sheetpick" data-v="' + x.id + '">' + x.ico + ' ' + esc(x.t) + '</button>').join('') + '</div>' +
      '<div class="card mt"><h2 style="margin:0 0 6px">' + esc(sel.t) + '</h2><p class="sub" style="margin:0">' + esc(sel.why) + '</p></div>' +
      '<div class="card">' + sel.rows.map(r => '<div style="margin-bottom:12px"><div class="acc" style="font-size:12px;letter-spacing:.08em;text-transform:uppercase">' + esc(r[0]) + '</div><div style="font-size:15.5px">' + esc(r[1]) + '</div></div>').join('') + '</div>' +
      '<div class="lbl">Чего не делать</div><div class="card">' + sel.dont.map(d => '<div style="margin-bottom:8px">⛔ ' + esc(d) + '</div>').join('') + '</div>' +
      '<div class="lbl">Чем это делать у тебя</div><div class="card"><p class="sub" style="margin:0">' + esc(sel.tools) + '</p><p class="sub small" style="margin:8px 0 0">Названия плагинов Arturia зависят от того, какой у тебя пакет.</p></div>';
  }

  /* ---------- Железо ---------- */
  ACT.gear = () => { UI.gearTab = UI.gearTab || 'hacker'; UI.push(gearPage); };
  ACT.gearpick = el => { UI.gearTab = el.dataset.v; UI.renderPage(); };
  function gearPage() {
    const t = UI.gearTab, tabs = [['hacker', 'The Hacker'], ['rebotini', 'Rebotini'], ['mine', 'Что у тебя']];
    let body;
    if (t === 'mine') {
      body = '<div class="card"><h3>У тебя уже закрыто</h3><p class="sub" style="margin:6px 0 0">K-2 = MS-20 · Mini V = Minimoog/моно-синты · Jun-6 V = Juno · Jup-8 V = Jupiter-характер · Solina V = струнные · Matrix-12 V / OB-Xa V = Oberheim · Delay TAPE-201 = Space Echo · FL 26 = секвенсор, драм-машина и арпеджиатор.</p></div>' +
        '<div class="card"><h3>Чего не хватает</h3><p class="sub" style="margin:6px 0 0">Родных 808/909/707 (нужны сэмплы или свои кики/снейры на K-2) и точной 303 (делается на Mini V или K-2 + slide и accent в Piano Roll).</p></div>' +
        '<div class="card"><h3>Секвенсор — только FL 26</h3><p class="sub" style="margin:6px 0 0">Channel Rack — драм-машина (16 шагов, velocity, swing). Piano Roll — 303 (slide, accent). Вкладка Arp в настройках канала — арпеджиатор SH-101. Performance Mode — клипы вживую.</p></div>';
    } else {
      body = window.GEAR[t].map(g => '<div class="card"><div class="row sb"><h3 style="margin:0">' + esc(g[0]) + '</h3><span class="chip">' + esc(g[1]) + '</span></div><p class="sub small" style="margin:6px 0">' + esc(g[2]) + '</p><div class="acc" style="font-size:12px;letter-spacing:.08em;text-transform:uppercase">У тебя</div><div>' + esc(g[3]) + '</div></div>').join('');
    }
    return '<h1>Железо → FL 26</h1><div class="sub" style="margin-bottom:10px">Списки с Equipboard (их ведут пользователи): «замечено на видео» — не доказательство, что прибор слышен на конкретном треке.</div>' +
      '<div class="pills" style="flex-wrap:wrap">' + tabs.map(x => '<button class="pill ' + (x[0] === t ? 'on' : '') + '" data-a="gearpick" data-v="' + x[0] + '">' + x[1] + '</button>').join('') + '</div><div class="mt">' + body + '</div>';
  }

  /* ---------- «Чего НЕ делать» ---------- */
  ACT.donts = () => UI.push(() => '<h1>Чего НЕ делать</h1><div class="sub" style="margin-bottom:12px">Новичку «не» полезнее «да»: эти ошибки встречаются чаще всего.</div>' +
    window.DONTS.map((d, i) => '<div class="card"><h3>' + (i + 1) + '. ' + esc(d[0]) + '</h3><p class="sub" style="margin:6px 0 0">' + esc(d[1]) + '</p></div>').join(''));

  /* ---------- новые игры ---------- */
  /* [демо, что слышно, что делать, почему, демо-эталон (необязательно)] */
  const PROB = [
    ['eq:100', 'Гудит и бубнит внизу', 'Режь ≈ 100 Гц', 'Лишний низ даёт гул и забивает кик и бас.'],
    ['eq:400', 'Мутно, «ватно»', 'Режь ≈ 400 Гц', 'Зона 250–500 Гц — главная «муть» микса.'],
    ['eq:1000', 'Звук «в нос», как из коробки', 'Режь ≈ 1 кГц', 'Лишние середины звучат «носово», «в коробке».'],
    ['eq:4000', 'Резкий, колет уши', 'Режь ≈ 4 кГц', 'Ухо чувствительнее всего к 2–5 кГц — лишнее режет.'],
    ['eq:10000', 'Шипит, слишком много «воздуха»', 'Режь ≈ 10 кГц', 'Перебор верха даёт шипение и усталость слуха.'],
    ['sat:hard', 'Хрип, звук плоский и «квадратный»', 'Убавь drive, насыщай параллельно', 'Жёсткий клиппинг срезает пики: динамика пропадает. Лучше мягко и по чуть-чуть.', 'sat:clean'],
    ['sat:fold', 'Металлический «звон» гармоник', 'Убавь fold/drive и срежь верх после', 'Wavefolding добавляет много верхних гармоник — звук становится колючим.', 'sat:clean'],
    ['sat:crush', 'Цифровая «каша» и шорох', 'Подними битность или смешай crush параллельно', 'Сильное снижение битности превращает сигнал в шум квантования.', 'sat:clean'],
    ['dly:rev', 'Размазано, будто в тоннеле', 'Короче decay, ФВЧ на возврате, меньше send', 'Длинный хвост реверба затапливает ритм и низ.', 'dly:dry'],
    ['dly:dly', 'Повторы мешают и «дребезжат»', 'ФНЧ на возврате, меньше feedback', 'Яркие повторы конкурируют с оригиналом; тёмный возврат убирает их из переднего плана.', 'dly:dry']
  ];
  const gHearFix = () => {
    const k = pick(PROB), opts = shuffle([k].concat(shuffle(PROB.filter(x => x !== k)).slice(0, 4)));
    const plays = [{ label: 'Слушать', demo: k[0] }];
    if (k[4]) plays.push({ label: 'Эталон (чисто)', demo: k[4] });
    return { prompt: 'Услышь и исправь', sub: 'С этим звуком что-то не так. Что слышно и что с этим делать?', plays, options: opts.map(o => o[1] + ' → ' + o[2]), correct: opts.indexOf(k), why: k[3], auto: true };
  };

  const DOS = [
    ['Низ баса и кика держать в моно.', true, 'Низ в центре — стабильнее на клубных системах.'],
    ['Ставить длинный реверб на кик.', false, 'Хвост в низу превращается в кашу.'],
    ['Сначала вырезать мешающее EQ-ем, потом добавлять.', true, 'Так ты освобождаешь место, а не просто делаешь громче.'],
    ['Исправлять сведение лимитером на мастере.', false, 'Лимитер не лечит микс — он повышает громкость.'],
    ['Использовать ФВЧ на возврате реверба.', true, 'ФВЧ ≈ 150–200 Гц не даёт хвосту мутить низ.'],
    ['Поднимать резонанс фильтра на басе до упора.', false, 'Он «звенит» и крадёт низ.'],
    ['Сравнивать «до/после» на одинаковой громкости.', true, 'Иначе сравниваешь громкость, а не звук.'],
    ['Делать самую быструю атаку компрессора на кике.', false, 'Теряется щелчок и удар.'],
    ['Проверять микс в моно.', true, 'Так видно, что пропадает при сложении каналов.'],
    ['Насыщать весь саб-бас целиком.', false, 'Лучше разделить на саб и верх и насытить верх.'],
    ['Ставить дилэй на send с фильтрами на возврате.', true, 'Фильтры делают повторы чище и темнее.'],
    ['Сводить до утра без перерывов.', false, 'Слух устаёт через 45–60 минут.'],
    ['Использовать параллельную компрессию на барабанах.', true, 'Добавляет плотность, не убивая динамику.'],
    ['Поднимать EQ на мастере на 6 дБ.', false, 'Большие правки — признак проблемы в миксе; на мастере ±1–2 дБ.'],
    ['Держать запас (headroom) на мастере до мастеринга.', true, 'Пики около −6 дБ оставляют место лимитеру.'],
    ['Добавлять реверб на всё «для глубины».', false, 'Всё «уезжает» назад и теряется чёткость.']
  ];
  const gDo = () => { const t = pick(DOS); return { prompt: 'Можно или нельзя?', sub: t[0], plays: [], options: ['Можно', 'Нельзя'], correct: t[1] ? 0 : 1, why: t[2], auto: false }; };

  const gSheet = () => {
    const labs = ['ФВЧ', 'Компрессор'];
    for (let n = 0; n < 20; n++) {
      const lab = pick(labs), pool = window.SHEET.map(s => { const r = s.rows.find(x => x[0] === lab); return r ? { s, v: r[1].split(/(?<=[а-я)])\.\s/)[0].replace(/\.$/, '') } : null; }).filter(Boolean);
      if (pool.length < 4) continue;
      const c = pick(pool), seen = {}, others = shuffle(pool.filter(x => x.v !== c.v)).filter(x => !seen[x.v] && (seen[x.v] = 1)).slice(0, 3);
      if (others.length < 3) continue;
      const o = shuffle([c.v].concat(others.map(x => x.v)));
      return { prompt: 'Какие стартовые значения?', sub: lab + ' для: ' + c.s.t, plays: [], options: o, correct: o.indexOf(c.v), why: 'Это стартовая точка из шпаргалки «Ручки по источникам»; дальше — на слух.', auto: false };
    }
    return gDo();
  };

  const gGear = () => {
    const Q = window.GEARQ, c = pick(Q), o = shuffle([c[1]].concat(shuffle(Q.filter(x => x !== c)).slice(0, 3).map(x => x[1])));
    return { prompt: 'Железо → FL 26', sub: 'Чем это воспроизвести у себя: ' + c[0] + '?', plays: [], options: o, correct: o.indexOf(c[1]), why: 'Карта соответствий из страницы «Железо → FL 26».', auto: false };
  };

  UI.GAMES.push(
    { id: 'gear', name: 'Железо → FL 26', sub: 'Чем заменить 303, 909, Space Echo…', ico: '🎛', grp: 'know', gen: gGear },
    { id: 'hearfix', name: 'Услышь и исправь', sub: 'Муть, хрип, тоннель — что делать', ico: '🎧', grp: 'ear', gen: gHearFix },
    { id: 'dos', name: 'Можно или нельзя?', sub: 'Главные ошибки сведения', ico: '⛔', grp: 'know', gen: gDo },
    { id: 'sheet', name: 'Значения', sub: 'ФВЧ и компрессор по источникам', ico: '🎚', grp: 'know', gen: gSheet }
  );
})();
