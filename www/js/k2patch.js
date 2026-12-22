/* Michel — K-2: движок совместимости кабелей, «Патч-справочник», новые игры и рецепты. */
(function () {
  'use strict';
  const { $, esc, ACT, shuffle, pick } = UI;
  const D = window.K2D;
  const jn = id => { const j = D.jack(id); return '[' + j.n + '] ' + j.ru; };

  /* ---------- классы сигналов ---------- */
  const OUTC = { pink: 'aud', white: 'aud', vcaOut: 'aud', espPre: 'aud', espPost: 'aud', sigout: 'aud', phones: 'phones', mg_a: 'lfo', mg_p: 'pulse', eg1: 'env', eg1r: 'env', eg2: 'env', eg2r: 'env', espEnv: 'env', kbd: 'kbd', trig: 'gate', trigsw: 'gate', espTrig: 'gate', sh: 'step', espFV: 'fv' };
  const INC = { ext: 'audin', vcaIn: 'audin', espIn: 'audin', total: 'mod', freq: 'mod', cutHP: 'mod', cutLP: 'mod', pwm: 'mod', voct: 'pitch', hzv: 'pitch', igain: 'amp', vcaCtl: 'amp', eg1trig: 'gate', strig: 'gate', vtrig: 'gate', shClk: 'clk', shIn: 'samp' };
  const LV = {
    sound: ['✅', 'Штатно: так задумано', 'v-sound'],
    cool: ['🎛', 'Работает: интересный эффект', 'v-cool'],
    odd: ['⚠', 'Работает, но странно', 'v-odd'],
    none: ['⭕', 'Ничего слышимого', 'v-odd'],
    bad: ['⛔', 'Так делать нельзя', 'v-bad']
  };
  const ORD = { sound: 0, cool: 1, odd: 2, none: 3, bad: 4 };
  const RULE = {
    aud: {
      audin: ['sound', 'Звук идёт дальше по цепочке и обрабатывается этим блоком. Главный «звуковой» кабель.'],
      mod: ['cool', 'Звук работает как очень быстрая модуляция: получается FM-подобный металлический или шумный тембр.'],
      pitch: ['odd', 'Высота «скачет» вслед за звуком — каша. Клавиши перестают задавать ноты.'],
      amp: ['cool', 'Громкость качается в такт звуку — амплитудная модуляция, «рычащее» тремоло (отрицательные полуволны отрезаются).'],
      gate: ['cool', 'Громкие пики звука запускают огибающую. Из ударных/шума — рваный ритм; из ровного тона — всегда или никогда.'],
      clk: ['cool', 'Звук щёлкает S&H часто и неровно: из шума выходит случайный «ритм» замеров.'],
      samp: ['cool', 'S&H замеряет звук: из шума — случайные ступени, основа «случайной мелодии».']
    },
    lfo: {
      audin: ['odd', 'LFO медленнее слуха: слышны лишь лёгкие щелчки или гул. Не по назначению.'],
      mod: ['sound', 'Штатно: LFO качает параметр — вибрато, «вау», «дыхание» ширины импульса.'],
      pitch: ['odd', 'Высота качается целиком: получается сирена. Клавиши перестают менять ноту.'],
      amp: ['cool', 'Тремоло: громкость качается. Отрицательная часть волны не открывает VCA, поэтому качает «вполсилы».'],
      gate: ['cool', 'Пики LFO запускают огибающую: синт играет сам с частотой LFO.'],
      clk: ['cool', 'S&H замеряет с частотой LFO: ритмичные ступени.'],
      samp: ['cool', 'S&H замеряет LFO: плавная волна превращается в «лесенку».']
    },
    pulse: {
      audin: ['odd', 'Медленные щелчки или жужжание — не звук, а «треск».'],
      mod: ['cool', 'Скачки между двумя значениями: трель высоты, рубленое открытие фильтра.'],
      pitch: ['odd', 'Высота прыгает между двумя нотами с большим интервалом: сирена-трель. Клавиши теряют власть.'],
      amp: ['sound', 'Штатно: громкость включается и выключается в такт — «рубка» (гейтинг).'],
      gate: ['sound', 'Штатно: импульсы MG — «часы»: синт сам играет в темпе MG.'],
      clk: ['sound', 'Штатно: MG — «часы» для S&H: новая ступенька в каждом такте.'],
      samp: ['cool', 'S&H замеряет импульсы: получается всего два значения.']
    },
    env: {
      audin: ['odd', 'Огибающая — медленное напряжение: слышен лишь щелчок в момент старта.'],
      mod: ['sound', 'Штатно: огибающая двигает параметр на каждой ноте (срез «плюк», высота «лазер», PWM). REV-выходы работают наоборот.'],
      pitch: ['odd', 'Высота скользит по огибающей: «лазер/падение», клавиши перестают вести высоту.'],
      amp: ['sound', 'Штатно: огибающая управляет громкостью — как это по умолчанию делает EG 2.'],
      gate: ['cool', 'Огибающая выше порога запускает другую — каскад огибающих.'],
      clk: ['odd', 'Один замер на каждый подъём огибающей: работает, но редко.'],
      samp: ['odd', 'S&H замеряет огибающую в момент щелчка — значение от 0 до пика. Эффект тонкий.']
    },
    kbd: {
      audin: ['none', 'Напряжение высоты — не звук: слышимого результата нет.'],
      mod: ['odd', 'Параметр следует за нотой: выше нота — выше значение. Для срезов это полезно, для остальных странно.'],
      pitch: ['sound', 'Напряжение высоты → вход высоты. Для Hz/V IN — штатная пара.'],
      amp: ['odd', 'Громкость зависит от высоты: выше нота — громче.'],
      gate: ['none', 'Напряжение высоты — не «щелчок»: огибающая либо всегда включена, либо не замечает перемен.'],
      clk: ['none', 'Это не часы: замеры идут нерегулярно или не идут вовсе.'],
      samp: ['cool', 'S&H запоминает высоту ноты в момент щелчка.']
    },
    gate: {
      audin: ['odd', 'Щелчок при каждой ноте — лёгкий «клик», не звук.'],
      mod: ['cool', 'Фиксированный скачок параметра на время ноты (например, срез открыт, пока нажата клавиша).'],
      pitch: ['odd', 'Высота подпрыгивает на время нажатия: странный подскок.'],
      amp: ['cool', 'Громкость включена, пока нажата клавиша, — без плавной формы, как орган.'],
      gate: ['sound', 'Штатно: «щелчок» запускает огибающую.'],
      clk: ['sound', 'Каждая нота — новый замер S&H: случайная нота на нажатие.'],
      samp: ['odd', 'S&H замеряет «0 или +5 В»: всего два значения.']
    },
    step: {
      audin: ['odd', 'Ступени, а не звук: слышны щелчки в моменты смены.'],
      mod: ['sound', 'Штатно: ступенчатая модуляция — случайное «блуждание» среза, PWM, высоты.'],
      pitch: ['sound', 'Штатно: случайная мелодия — каждая ступенька это новая нота.'],
      amp: ['cool', 'Случайная громкость каждой ноты.'],
      gate: ['cool', 'Случайные запуски огибающей.'],
      clk: ['odd', 'Работает, но бессмысленно: замер замера.'],
      samp: ['odd', 'S&H из S&H: ступени получаются ещё грубее.']
    },
    fv: {
      audin: ['none', 'Напряжение высоты — не звук.'],
      mod: ['cool', 'Высота внешнего звука двигает параметр: пой выше — срез открывается.'],
      pitch: ['sound', 'Синт повторяет высоту внешнего звука (голос, гитара).'],
      amp: ['cool', 'Высота внешнего звука управляет громкостью.'],
      gate: ['odd', 'Напряжение высоты не «щелчок» — результат неустойчив.'],
      clk: ['odd', 'Замеры по высоте входа: нерегулярно.'],
      samp: ['cool', 'S&H замеряет высоту внешнего звука.']
    }
  };
  const OVER = {
    'vcaOut>vcaIn': ['bad', 'Петля: выход усилителя подан на его же вход. Тишина или свист.'],
    'espPre>espIn': ['bad', 'Петля ESP на самого себя. Не делай так.'],
    'espPost>espIn': ['bad', 'Петля ESP на самого себя. Не делай так.'],
    'sigout>ext': ['odd', 'Обратная связь: главный выход возвращается в EXT SIGNAL IN. Может свистеть и быстро вырасти по громкости — убавь VOLUME.'],
    'pink>ext': ['sound', 'Классика: шум идёт в фильтры и VCA. Ветер, дыхание, хэты. Уровень шума 5 Vpp выше паспортных 3 Vpp входа — звук насыщается, начни с тихой громкости.'],
    'white>ext': ['sound', 'Шум идёт в фильтры и VCA — основа хэта и снейра. Уровень шума 5 Vpp выше паспортных 3 Vpp входа — звук насыщается, начни с тихой громкости.'],
    'kbd>hzv': ['sound', 'Штатная пара: Hz/V → Hz/V. Клавиши ведут высоту правильно.'],
    'kbd>voct': ['odd', 'Работает, но строй кривой: выход Hz/V подан на вход V/Oct, интервалы получаются неправильными. Для KBD CV OUT есть Hz/V IN [56].'],
    'kbd>cutHP': ['cool', 'Клавиатурное слежение: высокие ноты светлее/тоньше.'],
    'kbd>cutLP': ['cool', 'Клавиатурное слежение: срез ФНЧ идёт за нотой — высокие ноты ярче.'],
    'espFV>hzv': ['sound', 'Синт повторяет высоту внешнего звука (голос, гитара). Для Hz/V IN — штатная пара.'],
    'espFV>voct': ['odd', 'Работает, но интервалы сжаты: F–V даёт напряжение под Hz/V, а не V/Oct.'],
    'mg_p>igain': ['sound', 'Тремоло «рубкой»: громкость включается и выключается в такт MG. EG 2 больше не управляет громкостью.'],
    'sh>voct': ['sound', 'Случайная мелодия: каждая ступенька — новая нота.'],
    'mg_a>voct': ['odd', 'Сирена: высота качается вверх-вниз. Клавиши перестают менять ноту.']
  };
  const NOTE_IN = {
    igain: 'Этот кабель отключает EG 2 от громкости: если источник не даёт напряжения — будет тишина.',
    eg1trig: 'Клавишный триггер может перестать запускать EG 1, если источник молчит.',
    strig: 'Клавишный триггер может перестать запускать огибающие, если источник молчит.',
    vtrig: 'Клавишный триггер может перестать запускать огибающие, если источник молчит.',
    voct: 'Кабель заменяет клавиатурное напряжение высоты: клавиши перестанут задавать ноту.',
    hzv: 'Кабель заменяет клавиатурное напряжение высоты: клавиши перестанут задавать ноту.',
    total: 'TOTAL идёт сразу на высоту VCO и оба фильтра; глубину задают ручки MG/T.EXT.',
    ext: 'Внешний звук подмешивается к генераторам перед фильтрами.',
    vcaCtl: 'Без напряжения здесь VCA остаётся закрыт.'
  };
  function verdict(from, to) {
    const key = from + '>' + to;
    let r;
    if (OVER[key]) r = OVER[key];
    else if (OUTC[from] === 'phones') r = ['bad', 'PHONES — выход для наушников, не патч-точка (другой уровень и сопротивление). Бери SIGNAL OUT.'];
    else r = (RULE[OUTC[from]] || {})[INC[to]] || ['odd', 'Необычная комбинация.'];
    const extra = (D.PATCHTXT && D.PATCHTXT[key]) || '';
    return { lvl: r[0], ico: LV[r[0]][0], label: LV[r[0]][1], cls: LV[r[0]][2], text: r[1], note: NOTE_IN[to] || '', extra };
  }
  const OUTS = Object.keys(OUTC), INS = Object.keys(INC);
  window.K2PATCH = { verdict, OUTS, INS, OUTC, INC, LV };

  /* уточняем диапазоны по руководству */
  try {
    const set = (id, v) => { const j = D.jack(id); if (j) j.v = v; };
    set('eg1r', '+5…0 В'); set('eg2', '−2,5…+2,5 В'); set('eg2r', '−2,5…+2,5 В');
  } catch (e) { }

  /* ---------- страница «Патч-справочник» ---------- */
  const OGRP = [['Звук', ['pink', 'white', 'vcaOut', 'espPre', 'espPost', 'sigout', 'phones']], ['Качалка', ['mg_a', 'mg_p']], ['Огибающие', ['eg1', 'eg1r', 'eg2', 'eg2r']], ['Клавиатура и щелчки', ['kbd', 'trig', 'trigsw']], ['S&H и ESP', ['sh', 'espFV', 'espEnv', 'espTrig']]];
  const ST = { tab: 'out', sel: 'white', selIn: 'igain' };
  function row(from, to) {
    const v = verdict(from, to);
    return '<div class="pv"><b class="ic ' + v.cls + '">' + v.ico + '</b><div><b>' + esc(jn(from)) + ' → ' + esc(jn(to)) + '</b><br><span class="' + v.cls + '" style="font-size:12px">' + v.label + '</span><small>' + esc(v.text) + (v.note ? ' <i>' + esc(v.note) + '</i>' : '') + (v.extra ? '<br>' + esc(v.extra) : '') + '</small></div></div>';
  }
  const SILENT = [
    ['POWER LED не горит', 'Проверь адаптер 12 В [88] и кнопку POWER [87].'],
    ['Всё включено, но тишина', 'Громкость [37] выше нуля? Усилитель/интерфейс включены? Кабель в OUTPUT, а не в MIDI?'],
    ['Играет только после «вытащил все кабели»', 'Один из кабелей отнял управление: INITIAL GAIN, TRIG IN, Hz/V или V/Oct. Верни кабели по одному.'],
    ['Микшер пуст', 'Подними VCO 1 LEVEL [11] или VCO 2 LEVEL [12].'],
    ['Фильтры закрыты', 'Срез ФНЧ [17] не в нуле, срез ФВЧ [15] не в максимуме.'],
    ['Клавиши не играют', 'Канал MIDI [84], порт в FL, кабель в MIDI IN, а не в THRU. Для USB — устройство должно быть видно в системе.'],
    ['Нота слышна долю секунды', 'Sustain [34] = 0 и короткий Decay — это щипок. Подними Sustain.'],
    ['Звук тихий и «булькает»', 'Слишком высокий Peak при низком срезе. Убавь Peak или открой срез.'],
    ['После кабеля в INITIAL GAIN тишина', 'Источник отдаёт 0 В — VCA закрыт. Вытащи кабель или выбери другой источник.'],
    ['Свист или рёв после кабеля из SIGNAL OUT', 'Обратная связь. Вытащи кабель, убавь VOLUME.'],
    ['Ноты «не в строю»', 'KBD CV OUT подан в V/Oct — нужен Hz/V IN [56].'],
    ['Горит красный ON LED', 'Режим Poly Chain. Выход: быстро нажми TRIG SW ×4 при включении.']
  ];
  function page() {
    const tabs = [['out', 'По выходу'], ['in', 'По входу'], ['map', 'Схема'], ['quiet', 'Нет звука?'], ['cheat', 'Шпаргалка']];
    let h = '<h1>Патч-справочник</h1><div class="sub">Выбери гнездо — увидишь, будет ли звук, модуляция или тишина. Правило: <b>звук слышен, только если аудио идёт в аудио-вход</b>; остальное лишь двигает уже звучащее.</div>' +
      '<div class="pills mt">' + tabs.map(t => '<button class="pill ' + (ST.tab === t[0] ? 'on' : '') + '" data-a="k2ptab" data-v="' + t[0] + '">' + t[1] + '</button>').join('') + '</div>';
    if (ST.tab === 'out') {
      h += '<div class="lbl">Откуда выходит</div>' + OGRP.map(g => '<div class="sub small" style="margin-top:6px">' + g[0] + '</div><div class="pills">' + g[1].map(id => '<button class="pill ' + (ST.sel === id ? 'on' : '') + '" data-a="k2psel" data-v="' + id + '">' + esc(D.jack(id).ru) + '</button>').join('') + '</div>').join('');
      const rows = INS.map(i => [i, verdict(ST.sel, i)]).sort((a, b) => ORD[a[1].lvl] - ORD[b[1].lvl]);
      h += '<div class="card mt"><h3 style="margin:0 0 4px">' + esc(jn(ST.sel)) + '</h3><div class="sub small">' + esc(D.jack(ST.sel).what) + '</div></div><div class="card">' + rows.map(r => row(ST.sel, r[0])).join('') + '</div>';
    } else if (ST.tab === 'in') {
      h += '<div class="lbl">Куда приходит</div><div class="pills">' + INS.map(id => '<button class="pill ' + (ST.selIn === id ? 'on' : '') + '" data-a="k2pin" data-v="' + id + '">' + esc(D.jack(id).ru) + '</button>').join('') + '</div>';
      const rows = OUTS.map(o => [o, verdict(o, ST.selIn)]).sort((a, b) => ORD[a[1].lvl] - ORD[b[1].lvl]);
      h += '<div class="card mt"><h3 style="margin:0 0 4px">' + esc(jn(ST.selIn)) + '</h3><div class="sub small">' + esc(D.jack(ST.selIn).what) + '</div></div><div class="card">' + rows.map(r => row(r[0], ST.selIn)).join('') + '</div>';
    } else if (ST.tab === 'map') {
      h += '<div class="card mt">' + (window.K2DIAG ? window.K2DIAG() : '') + '</div><div class="sub small">Это внутренние связи по умолчанию. Кабель во входе заменяет связь.</div>';
    } else if (ST.tab === 'quiet') {
      h += '<div class="card mt">' + SILENT.map(s => '<div class="pv"><b class="ic">❓</b><div><b>' + esc(s[0]) + '</b><small>' + esc(s[1]) + '</small></div></div>').join('') + '</div>';
    } else {
      h += '<div class="card mt"><table class="tbl"><tr><th>Язык</th><th>Выходы</th><th>Входы</th></tr>' +
        '<tr><td>Аудио</td><td>шум, VCA OUT, ESP OUT, SIGNAL OUT</td><td>EXT IN, VCA IN, ESP IN</td></tr>' +
        '<tr><td>CV</td><td>MG, EG, S&amp;H, ENV OUT</td><td>TOTAL, FREQ, CUTOFF, PWM, INITIAL GAIN, VCA CONTROL</td></tr>' +
        '<tr><td>Щелчок</td><td>TRIG OUT, TRIG SW, ESP TRIG, MG импульс</td><td>TRIG IN, S-/V-TRIG, CLOCK</td></tr>' +
        '<tr><td>Высота</td><td>KBD CV (Hz/V), F–V</td><td>Hz/V IN, V/Oct IN</td></tr></table>' +
        '<div class="sub small">✅ штатно · 🎛 интересный эффект · ⚠ странно · ⭕ ничего слышимого · ⛔ нельзя</div></div>';
    }
    return h;
  }
  ACT.k2patch = () => { ST.tab = 'out'; UI.push(page); };
  ACT.k2ptab = el => { ST.tab = el.dataset.v; UI.refresh(); };
  ACT.k2psel = el => { ST.sel = el.dataset.v; UI.refresh(); };
  ACT.k2pin = el => { ST.selIn = el.dataset.v; UI.refresh(); };

  /* ---------- Студия: пункт меню ---------- */
  // добавляется в studio.js (ряд «Патч-справочник»)

  /* ---------- Новые рецепты в лаборатории ---------- */
  [
    { id: 'kick', t: 'Кик (EG 1 → высота)', why: 'Быстро падающая высота = «бум» барабана.', set: { vco1wave: 0, vco1scale: 0, mix1: 9, fmEG1: 8, eg1a: 0, eg1r: 2.4, eg2a: 0, eg2d: 3, eg2s: 0, eg2r: 1, lpc: 6 }, cables: [], note: 36, steps: ['Треугольник 32\'.', 'EG 1 → высота на 8 (ручка 14).', 'Короткие EG 1 и EG 2, Sustain 0.'] },
    { id: 'hat', t: 'Хэт из шума (WHITE → EXT)', why: 'Шум + ФВЧ + короткая огибающая.', set: { mix1: 0, mix2: 0, hpc: 7.5, lpc: 10, lpp: 0, eg2a: 0, eg2d: 1.5, eg2s: 0, eg2r: 1 }, cables: [['white', 'ext']], note: 60, steps: ['WHITE → EXT SIGNAL IN.', 'Генераторы выключены.', 'ФВЧ высоко, Decay короткий.'] },
    { id: 'snare', t: 'Снейр из шума и тона', why: 'Шум + немного низкого тона.', set: { vco1wave: 0, vco1scale: 1, mix1: 3, mix2: 0, hpc: 3.5, lpc: 9, lpp: 0, eg2a: 0, eg2d: 2.3, eg2s: 0, eg2r: 1 }, cables: [['white', 'ext']], note: 48, steps: ['WHITE → EXT SIGNAL IN.', 'Чуть VCO 1 для «тела».', 'ФВЧ ≈ 3,5, Decay ≈ 2.'] },
    { id: 'siren', t: 'Сирена (MG → V/Oct)', why: 'Качалка на вход высоты: клавиши больше не играют ноты.', set: { vco1wave: 3, mix1: 8, mgFreq: 3, mgWave: 5, lpc: 8 }, cables: [['mg_a', 'voct']], note: 52, steps: ['MG [47] → VCO 1+2 CV IN [58].', 'Скорость MG ≈ 3 Гц.'] },
    { id: 'kbdtrack', t: 'Срез следует за нотой (KBD CV → ФНЧ)', why: 'Высокие ноты ярче, низкие темнее.', set: { vco1wave: 3, mix1: 8, lpc: 2.5, lpp: 5, eg2a: 0, eg2d: 4, eg2s: 6 }, cables: [['kbd', 'cutLP']], note: 52, steps: ['KBD CV OUT [57] → CUTOFF FREQ ФНЧ [44].', 'Сыграй низкие и высокие ноты.'] },
    { id: 'shcut', t: 'Блуждающий фильтр (S&H → срез)', why: 'Срез прыгает случайно по шуму.', set: { vco1wave: 3, mix1: 8, lpc: 3, lpp: 5, mgFreq: 5, eg2a: 0, eg2s: 9 }, cables: [['white', 'shIn'], ['mg_p', 'shClk'], ['sh', 'cutLP']], note: 48, steps: ['WHITE → S&H IN, MG импульс → CLOCK.', 'S&H OUT → CUTOFF ФНЧ [44].'] }
  ].forEach(r => { if (!D.RECIPES.some(x => x.id === r.id)) D.RECIPES.push(r); });

  /* ---------- Игры ---------- */
  const SIGNAL4 = { aud: 'Аудио (звук)', lfo: 'Плавное управление (CV)', env: 'Плавное управление (CV)', step: 'Плавное управление (CV)', mod: 'Плавное управление (CV)', amp: 'Плавное управление (CV)', samp: 'Плавное управление (CV)', audin: 'Аудио (звук)', pulse: 'Щелчок (gate/trigger)', gate: 'Щелчок (gate/trigger)', clk: 'Щелчок (gate/trigger)', kbd: 'Напряжение высоты ноты', fv: 'Напряжение высоты ноты', pitch: 'Напряжение высоты ноты', phones: 'Аудио (звук)' };
  const SIG_OPTS = ['Аудио (звук)', 'Плавное управление (CV)', 'Щелчок (gate/trigger)', 'Напряжение высоты ноты'];
  const ALLJ = OUTS.map(o => [o, OUTC[o]]).concat(INS.map(i => [i, INC[i]]));
  function gSnd() {
    const f = pick(OUTS), t = pick(INS), v = verdict(f, t), lv = ['sound', 'cool', 'odd', 'none', 'bad'];
    const text = { sound: 'Так задумано: штатный патч', cool: 'Работает: интересная модуляция/эффект', odd: 'Работает, но странно, не по назначению', none: 'Ничего слышимого не произойдёт', bad: 'Так делать нельзя' };
    const opts = [v.lvl].concat(shuffle(lv.filter(x => x !== v.lvl)).slice(0, 3));
    const sh = shuffle(opts);
    return { prompt: 'Воткнули кабель: ' + jn(f) + ' → ' + jn(t) + '. Что получится?', sub: 'Подумай: что за сигнал выходит и что принимает вход.', plays: [], options: sh.map(x => text[x]), correct: sh.indexOf(v.lvl),
      hints: ['Источник: ' + D.jack(f).what, 'Приёмник: ' + D.jack(t).what], whyHtml: '<b>' + v.ico + ' ' + v.label + '.</b> ' + esc(v.text) + (v.note ? '<br><i>' + esc(v.note) + '</i>' : '') };
  }
  function gSig() {
    const j = pick(ALLJ), id = j[0], ans = SIGNAL4[j[1]], jk = D.jack(id);
    return { prompt: 'Какой «язык» у гнезда ' + jn(id) + '?', sub: jk.dir === 'out' ? 'Это выход.' : 'Это вход.', plays: [], options: SIG_OPTS, correct: SIG_OPTS.indexOf(ans),
      hints: ['«' + jk.what + '»'], whyHtml: '<b>' + esc(ans) + '.</b> ' + esc(jk.what) };
  }
  function gNum() {
    const pool = D.C.map(c => ({ n: c.n, t: c.ru })).concat(D.J.map(j => ({ n: j.n, t: j.ru }))).filter(x => x.n);
    const x = pick(pool), rev = Math.random() < 0.5;
    const others = shuffle(pool.filter(y => y.n !== x.n && y.t !== x.t)).slice(0, 3);
    const opts = shuffle([x].concat(others));
    return rev ? { prompt: 'Какой номер у «' + x.t + '»?', sub: 'Нумерация из руководства K-2 MK II.', plays: [], options: opts.map(o => '[' + o.n + ']'), correct: opts.indexOf(x), hints: ['Ручки идут 1–35, общая секция 36–39, патч-панель 40–69, ESP 70–82.'], whyHtml: '<b>[' + x.n + '] ' + esc(x.t) + '</b>' }
      : { prompt: 'Что на панели под номером [' + x.n + ']?', sub: 'Нумерация из руководства K-2 MK II.', plays: [], options: opts.map(o => o.t), correct: opts.indexOf(x), hints: ['Ручки идут 1–35, общая секция 36–39, патч-панель 40–69, ESP 70–82.'], whyHtml: '<b>[' + x.n + '] ' + esc(x.t) + '</b>' };
  }
  const WHY = [
    ['Включён кабель MG → INITIAL GAIN, но MG на нулевой скорости/не даёт напряжения. Звука нет.', 'VCA закрыт: вход INITIAL GAIN заменил EG 2', ['Сел адаптер', 'Выключен фильтр', 'Не тот MIDI-канал'], 'INITIAL GAIN заменяет EG 2 в роли управления громкостью.'],
    ['Все ручки на месте, но нажатие клавиш ничего не делает; в S-TRIG IN воткнут кабель из молчащего источника.', 'Клавишный триггер заменён молчащим источником', ['Сломан фильтр', 'Нет USB', 'Нужен PHONES'], 'Кабель в TRIG IN отключает внутренний запуск.'],
    ['Звук есть, но ноты не в строю после кабеля KBD CV OUT → V/Oct.', 'KBD CV — Hz/V, а вход V/Oct: неверный закон', ['Сломан MG', 'Ring включён', 'Разряжены батареи'], 'Правильная пара — Hz/V IN [56].'],
    ['Громкость ноль на обоих LEVEL микшера [11] [12], остальное в порядке.', 'Микшер пуст: источника звука нет', ['Закрыт VCA', 'Перегружен вход', 'Сменился MIDI-канал'], 'Подними VCO 1 LEVEL.'],
    ['Сыграл ноту: слышен только щелчок и сразу тишина; Sustain EG 2 = 0, Decay короткий.', 'Sustain 0: это щипок', ['Не хватает питания', 'Нет MIDI', 'Выход перегружен'], 'Подними Sustain [34] или Decay.'],
    ['Клавиши не играют; MIDI-кабель вставлен в MIDI THRU.', 'THRU — выход; нужно в MIDI IN', ['Мало питания', 'Нужен USB-хаб', 'Слишком много кабелей'], 'THRU — это копия, а не вход.'],
    ['Срез ФНЧ на нуле — звука не слышно.', 'ФНЧ закрыт: высокие и низкие срезаны полностью', ['Закрыт VCA', 'Нет питания', 'Включён ring'], 'Открой срез [17].'],
    ['K-2 играет только один голос, ON LED красный, а ты ждал обычную работу.', 'Включён режим Poly Chain', ['Нет питания', 'Включён Sync', 'Неверный MIDI-канал'], 'Выход: быстро нажми TRIG SW ×4 при включении.'],
    ['Подключил кабель PHONES → EXT SIGNAL IN, звук странный и искажённый.', 'PHONES — не патч-точка, а выход наушников', ['Слишком тихо', 'Нужен MIDI', 'Сломан фильтр'], 'Для обратной связи используй SIGNAL OUT [38] и убавь громкость.'],
    ['Звук есть, но «бултыхается» и тих: Peak 10, срез почти закрыт.', 'Слишком сильный резонанс при низком срезе', ['Кончилась батарея', 'Нет сигнала', 'Включён FM'], 'Убавь Peak или открой срез.']
  ];
  function gWhy() {
    const w = pick(WHY), opts = shuffle([w[1]].concat(w[2]));
    return { prompt: 'Почему молчит или звучит не так?', sub: w[0], plays: [], options: opts, correct: opts.indexOf(w[1]), hints: ['Какая внутренняя связь могла быть отключена кабелем?'], whyHtml: '<b>' + esc(w[1]) + '.</b> ' + esc(w[3]) };
  }
  function gTerm() {
    const T = window.K2TERMS, t = pick(T), others = shuffle(T.filter(x => x[0] !== t[0])).slice(0, 3), opts = shuffle([t].concat(others));
    return { prompt: 'Какой термин?', sub: t[1], plays: [], options: opts.map(o => o[0]), correct: opts.indexOf(t), hints: ['Зачем: ' + t[2]], whyHtml: '<b>' + esc(t[0]) + '.</b> ' + esc(t[1]) + ' <i>' + esc(t[2]) + '</i>' };
  }
  const cabTxt = c => jn(c[0]) + ' → ' + jn(c[1]);
  function gPatch() {
    const pool = D.RECIPES.filter(r => r.cables && r.cables.length), r = pick(pool);
    const good = r.cables.map(cabTxt).join('; ');
    const dist = new Set(); let guard = 0;
    while (dist.size < 3 && guard++ < 60) {
      const c = r.cables.map(x => x.slice()); const k = Math.floor(Math.random() * c.length);
      if (Math.random() < 0.5) { const ins = INS.filter(i => i !== c[k][1]); c[k][1] = pick(ins); } else { const o = OUTS.filter(x => x !== c[k][0] && x !== 'phones'); c[k][0] = pick(o); }
      const txt = c.map(cabTxt).join('; '); if (txt !== good) dist.add(txt);
    }
    const opts = shuffle([good].concat(Array.from(dist)));
    return { prompt: 'Нужно: «' + r.t + '». Какие кабели?', sub: r.why, plays: [], options: opts, correct: opts.indexOf(good), hints: ['Что должно быть источником и куда он должен прийти?'], whyHtml: '<b>' + esc(good) + '</b><br>' + esc((r.steps || []).join(' ')) };
  }
  UI.GAMES.push(
    { id: 'k2snd', name: 'K-2: звук или нет?', sub: 'Что даст кабель', ico: '⌁', grp: 'k2', gen: gSnd },
    { id: 'k2sig', name: 'K-2: какой сигнал?', sub: 'Аудио, CV, щелчок, высота', ico: '◍', grp: 'k2', gen: gSig },
    { id: 'k2num', name: 'K-2: по номеру', sub: 'Номера из руководства', ico: '№', grp: 'k2', gen: gNum },
    { id: 'k2why', name: 'K-2: почему молчит?', sub: 'Диагностика', ico: '❓', grp: 'k2', gen: gWhy },
    { id: 'k2term', name: 'K-2: термины', sub: 'Слова с нуля', ico: 'Aa', grp: 'k2', gen: gTerm },
    { id: 'k2build', name: 'K-2: собери патч', sub: 'Какие кабели нужны', ico: '⟷', grp: 'k2', gen: gPatch }
  );

  /* ---------- «Собери порядок» ---------- */
  if (window.ORDER) window.ORDER.push(
    { t: 'Случайная мелодия на K-2', hint: 'Что подключать по порядку', items: ['WHITE → S&H IN', 'MG импульс → CLOCK', 'S&H OUT → V/Oct', 'Нажать клавишу'] },
    { t: 'Жизнь ноты в EG 2', hint: 'По стадиям', items: ['Attack', 'Hold', 'Decay', 'Sustain', 'Release'] },
    { t: 'Подключение K-2 к студии', hint: 'От кабелей к звуку', items: ['Кабели', 'Громкость вниз', 'Питание K-2', 'Прогрев 15 минут', 'Громкость вверх'] },
    { t: 'Барабан из FL запускает синт', hint: 'Цепочка ESP', items: ['Кик → SIGNAL IN', 'Порог THRESHOLD', 'TRIG OUT [77]', 'EG1 TRIG IN [52]'] }
  );
})();
