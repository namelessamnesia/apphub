/* Michel — Вокал и обработка: вокодер, питч, кольцевая модуляция, телефон, биткраш, дисторшн, рубка, эхо, реверб. Свой голос или учебный синтетический. */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  const FX = {
    voc: ['Вокодер', 'Голос «разбирается» на много узких частотных полос, и по их громкости «играет» другой звук (обычно аккорд пилы). В итоге аккорд будто говорит словами. Получается поющий робот.', 'Роботизированные голоса Kraftwerk, Daft Punk и многих электро-артистов (в том числе Anthony Rother) во многом строятся на вокодере или похожем «токбоксе». Нужен чёткий голос и яркий несущий звук (карьер).', 'Робот, поющий аккорд'],
    rate: ['Высота голоса (питч/скорость)', 'Ниже — голос становится большим, «монстрическим»; выше — мультяшным. Здесь меняется и скорость (как у пластинки, которую крутят медленнее).', 'Низкий голос — приём тёмных жанров: «демон» и «великан». В реальном продакшне высоту меняют отдельно от скорости (питч-шифтер), но принцип слуха тот же.', 'Демон / бурундук'],
    ring: ['Кольцевая модуляция', 'Голос перемножается с простым тоном (например, 30 Гц). Появляются «лишние» звенящие частоты, и голос звучит металлически — как робот Далек из «Доктора Кто».', 'Классический эффект для роботов, пришельцев и «чужих» голосов. Чем выше частота тона, тем «звонче» металл.', 'Металлический «Далек»'],
    tel: ['Телефон / радио', 'Срезаем низкие и высокие частоты, остаётся «узкая» середина — звук как из старого телефона или рации.', 'Фильтр можно вставить в куплет, чтобы «открыть» голос в припеве (автоматизация). Хорош для отстранённых, холодных образов.', 'Радио / рация'],
    crush: ['Биткраш (грубая оцифровка)', 'Звук «округляется» до малого числа ступенек громкости — появляется цифровая шершавость, как у старых игровых приставок.', 'Добавляет грязь и «цифровой дефект». В электро и лоу-фай делает вокал жёстче и злее.', '8-битная приставка'],
    dist: ['Дисторшн (перегруз)', 'Громкие места «срезаются» — звук становится агрессивным, с новыми обертонами.', 'Часто ставят на сильно сжатый вокал. Мало — тепло и плотность, много — крик и хрип.', 'Хриплый, злой'],
    stut: ['Рубка (статтер)', 'Звук быстро включается и выключается в ритм, как будто его «режут». Получается заикание — рубленый голос.', 'Делают на размер: на 1/8 или 1/16. Хорошо работает перед дропом.', 'Заикание в ритм'],
    echo: ['Эхо (дилей)', 'Повтор звука с затуханием. Расстояние между повторами подбирают под темп, чтобы эхо «попадало» в ритм.', 'Эхо на последнем слове фразы делает «хвост» и заполняет паузы. Не включай на весь вокал: он станет кашей.', 'Хвост-повторы'],
    rev: ['Реверберация (пространство)', 'Имитация комнаты, зала, пещеры: звук «тает» после того, как закончился.', 'Чем больше реверберации — тем дальше и «больше» голос. В тёмных жанрах часто используют большой холодный реверб.', 'Большой зал']
  };
  const PRE = [
    { id: 'robot', n: 'Робот-вокодер', s: { voc: 1, echo: 1 }, req: s => s.voc, hint1: 'Голос «поёт» аккордами и звучит как поющий робот.', hint2: 'Слышен ровный аккорд, на котором будто говорят.', why: 'Это вокодер: голос управляет громкостью узких частотных полос аккорда.' },
    { id: 'dalek', n: 'Металлический «Далек»', s: { ring: 1, ringf: 30 }, req: s => s.ring, hint1: 'Голос звенит, «дрожит» и звучит металлически.', hint2: 'Как робот из старого научно-фантастического сериала.', why: 'Это кольцевая модуляция: голос умножается на низкий тон, появляются звенящие боковые частоты.' },
    { id: 'demon', n: 'Демон (низкий голос)', s: { rate: 0.65, dist: 1, rev: 1 }, req: s => s.rate < 0.85 && s.dist, hint1: 'Голос низкий, тяжёлый и хрипловатый.', hint2: 'Звучит большим и замедленным, с залом вокруг.', why: 'Голос замедлен/понижен, перегружен дисторшном и помещён в реверберацию.' },
    { id: 'radio', n: 'Радио / телефон', s: { tel: 1, dist: 1 }, req: s => s.tel, hint1: 'Голос узкий, без низа и без «воздуха».', hint2: 'Как из старой рации или телефонной трубки.', why: 'Это узкий полосовой фильтр (телефон) и лёгкий перегруз.' },
    { id: 'bit', n: '8-битный голос', s: { crush: 1 }, req: s => s.crush, hint1: 'Звук шершавый, ломаный, «цифровой».', hint2: 'Как голос из старой игровой приставки.', why: 'Это биткраш: громкость округляется до небольшого числа ступенек.' },
    { id: 'chop', n: 'Рубленый вокал', s: { stut: 1, echo: 1 }, req: s => s.stut, hint1: 'Голос «заикается» в одном ритме.', hint2: 'Звук будто нарезан на кусочки, плюс слышны повторы.', why: 'Это статтер (быстрое включение/выключение) плюс эхо.' }
  ];
  const D = () => ({ rate: 1, voc: 0, ring: 0, ringf: 30, tel: 0, crush: 0, dist: 0, stut: 0, echo: 0, rev: 0 });
  let ctx, st = D(), buf = null, srcKind = 'synth', on = false, cur = null, G = null, rec = null, lt;
  const ONOFF = ['voc', 'ring', 'tel', 'crush', 'dist', 'stut', 'echo', 'rev'];

  /* ---------- голос: формантный синтез ---------- */
  async function synth(sr) {
    const dur = 2.6, oc = new OfflineAudioContext(1, Math.ceil(sr * dur), sr), o = oc.createOscillator(); o.type = 'sawtooth';
    const F = { a: [800, 1150, 2900], o: [450, 800, 2830], e: [400, 2000, 2800], i: [300, 2300, 3000] }, SY = [[0.05, 0.5, 110, 'a'], [0.65, 0.45, 130, 'o'], [1.2, 0.45, 98, 'e'], [1.75, 0.7, 110, 'i']];
    const fl = [0, 1, 2].map(k => { const f = oc.createBiquadFilter(); f.type = 'bandpass'; f.Q.value = 8; const g = oc.createGain(); g.gain.value = [1, 0.7, 0.4][k]; o.connect(f); f.connect(g); return { f, g }; });
    const vca = oc.createGain(); vca.gain.value = 0; fl.forEach(x => x.g.connect(vca)); const master = oc.createGain(); master.gain.value = 0.55; vca.connect(master); master.connect(oc.destination);
    SY.forEach(s => { const t = s[0]; o.frequency.setValueAtTime(s[2] * 0.95, t); o.frequency.linearRampToValueAtTime(s[2], t + 0.1); o.frequency.linearRampToValueAtTime(s[2] * 0.92, t + s[1]); fl.forEach((x, k) => { x.f.frequency.setValueAtTime(F[s[3]][k], t); }); vca.gain.setValueAtTime(0.0001, t); vca.gain.linearRampToValueAtTime(1, t + 0.04); vca.gain.setValueAtTime(1, t + s[1] - 0.08); vca.gain.linearRampToValueAtTime(0.0001, t + s[1]); });
    SY.forEach((s, i) => { if (i === 1) return; fl.forEach((x, k) => { const nf = F[s[3]][k]; }); });
    const nb = oc.createBuffer(1, Math.ceil(sr * dur), sr), d = nb.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    const ns = oc.createBufferSource(); ns.buffer = nb; const nh = oc.createBiquadFilter(); nh.type = 'highpass'; nh.frequency.value = 4500; const ng = oc.createGain(); ng.gain.value = 0; ns.connect(nh); nh.connect(ng); ng.connect(master);
    SY.forEach(s => { ng.gain.setValueAtTime(0.0001, s[0] - 0.05); ng.gain.linearRampToValueAtTime(0.35, s[0] - 0.02); ng.gain.linearRampToValueAtTime(0.0001, s[0] + 0.05); });
    o.start(0); ns.start(0); return oc.startRendering();
  }
  /* ---------- цепочка ---------- */
  function build() {
    const c = ctx, nodes = [], S = st, out = c.createGain(); out.gain.value = 1.5; const lim = c.createDynamicsCompressor(); lim.threshold.value = -10; lim.ratio.value = 8; out.connect(lim); lim.connect(A.out());
    const src = c.createBufferSource(); src.buffer = buf; src.loop = true; src.playbackRate.value = S.rate; nodes.push(src); let n = src;
    if (S.voc) {
      const vo = c.createGain(); vo.gain.value = 2.2; const cm = c.createGain(), cmix = cm; cm.gain.value = 0.5;
      [110, 164.81, 220, 277.18].forEach(f => { const o = c.createOscillator(); o.type = 'sawtooth'; o.frequency.value = f * (S.rate < 1 ? S.rate : 1); const g = c.createGain(); g.gain.value = 0.3; o.connect(g); g.connect(cmix); o.start(); nodes.push(o); });
      const nz = c.createBufferSource(), nbf = c.createBuffer(1, c.sampleRate, c.sampleRate), dd = nbf.getChannelData(0); for (let i = 0; i < dd.length; i++) dd[i] = Math.random() * 2 - 1; nz.buffer = nbf; nz.loop = true; const nzg = c.createGain(); nzg.gain.value = 0.25; nz.connect(nzg); nzg.connect(cmix); nz.start(); nodes.push(nz);
      for (let i = 0; i < 14; i++) { const f = 150 * Math.pow(6000 / 150, i / 13), mb = c.createBiquadFilter(); mb.type = 'bandpass'; mb.frequency.value = f; mb.Q.value = 6; n.connect(mb); const sh = c.createWaveShaper(); sh.curve = new Float32Array([1, 0, 1]); mb.connect(sh); const lp = c.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = 40; sh.connect(lp); const k = c.createGain(); k.gain.value = 14; lp.connect(k); const bg = c.createGain(); bg.gain.value = 0; k.connect(bg.gain); const cb = c.createBiquadFilter(); cb.type = 'bandpass'; cb.frequency.value = f; cb.Q.value = 6; cmix.connect(cb); cb.connect(bg); bg.connect(vo); }
      n = vo;
    }
    if (S.ring) { const g = c.createGain(); g.gain.value = 0; const o = c.createOscillator(); o.frequency.value = S.ringf; o.connect(g.gain); o.start(); nodes.push(o); n.connect(g); n = g; }
    if (S.tel) { const h = c.createBiquadFilter(); h.type = 'highpass'; h.frequency.value = 400; const l = c.createBiquadFilter(); l.type = 'lowpass'; l.frequency.value = 3000; n.connect(h); h.connect(l); n = l; }
    if (S.crush) { const w = c.createWaveShaper(), st4 = 8, cv = new Float32Array(1025); for (let i = 0; i < 1025; i++) { const x = i / 512 - 1; cv[i] = Math.round(x * st4) / st4; } w.curve = cv; const g = c.createGain(); g.gain.value = 0.9; n.connect(w); w.connect(g); n = g; }
    if (S.dist) { const pre = c.createGain(); pre.gain.value = 4; const sh = A.shaper('hard', 0.6), post = c.createGain(); post.gain.value = 0.06; n.connect(pre); pre.connect(sh); sh.connect(post); n = post; }
    if (S.stut) { const g = c.createGain(); g.gain.value = 0.5; const o = c.createOscillator(); o.type = 'square'; o.frequency.value = 9; const k = c.createGain(); k.gain.value = 0.5; o.connect(k); k.connect(g.gain); o.start(); nodes.push(o); n.connect(g); n = g; }
    const dry = c.createGain(); n.connect(dry); dry.connect(out);
    if (S.echo) { const d = c.createDelay(1); d.delayTime.value = 0.32; const fb = c.createGain(); fb.gain.value = 0.42; const w = c.createGain(); w.gain.value = 0.5; n.connect(d); d.connect(fb); fb.connect(d); d.connect(w); w.connect(out); }
    if (S.rev) { const rv = A.reverb(2.2), w = c.createGain(); w.gain.value = 0.6; n.connect(rv); rv.connect(w); w.connect(out); }
    src.start(); return nodes;
  }
  function play() { A.init(); ctx = A.ctx(); if (ctx.state === 'suspended') ctx.resume(); if (!buf) return; stop(); cur = build(); on = true; pp(); }
  function stop() { if (cur) cur.forEach(x => { try { x.stop(); } catch (e) { } }); cur = null; on = false; pp(); }
  const pp = () => { const b = $('#vplay'); if (b) b.textContent = on ? '■ Стоп' : '▶ Слушать'; };
  const rebuild = () => { if (on) play(); };
  async function ensure() { A.init(); ctx = A.ctx(); if (!buf) buf = await synth(ctx.sampleRate); }

  /* ---------- экран ---------- */
  const tg = (k, l) => '<button class="chip" id="vt_' + k + '" data-a="voxt" data-v="' + k + '">' + l + '</button>';
  const sl = (id, lab, min, max, step, v) => '<label class="dsl"><span>' + lab + '</span><input type="range" id="' + id + '" min="' + min + '" max="' + max + '" step="' + step + '" value="' + v + '"></label>';
  function page() {
    return '<h1>Вокал и обработка</h1><div class="sub">Как из голоса делают робота, демона или радио-звук — тем, чем пользуются Kraftwerk, Daft Punk, Anthony Rother, Dopplereffekt и другие. Включай эффекты и слушай разницу.</div>' +
      '<div class="card mt"><b>Голос</b><div class="sub small" style="margin:6px 0">Встроенный синтетический голос (учебный, произносит слоги «а-о-э-и») или твой, записанный с микрофона на 4 секунды. Если запись не заработает (нужно разрешение микрофона) — оставайся на встроенном.</div><div class="chips" style="margin-top:0"><button class="chip on" data-a="voxsrc" data-v="synth" id="vs_synth">Встроенный</button><button class="chip" data-a="voxrec" id="vs_rec">🎙 Записать себя</button></div><div id="vmsg" class="sub small" style="margin-top:6px"></div>' +
      '<button class="chip on" id="vplay" data-a="voxplay" style="width:100%;margin-top:10px;padding:14px;font-size:16px;font-weight:600">▶ Слушать</button></div>' +
      '<div class="card mt"><b>Готовые образы</b><div class="chips" id="vpre">' + PRE.map(p => '<button class="chip" data-a="voxpre" data-v="' + p.id + '">' + esc(p.n) + '</button>').join('') + '<button class="chip" data-a="voxpre" data-v="clean">Без эффектов</button></div>' +
      '<div class="chips">' + ONOFF.map(k => tg(k, FX[k][0].split(' (')[0])).join('') + '</div>' + sl('v_rate', 'Высота / скорость голоса', 0.5, 1.6, 0.05, st.rate) + sl('v_ringf', 'Частота кольцевого модулятора (Гц)', 10, 120, 1, st.ringf) + '</div>' +
      '<h2 style="margin-top:20px">Что делает каждый эффект</h2>' + Object.keys(FX).map(k => '<div class="card mt"><b>' + esc(FX[k][0]) + '</b><p class="sub" style="margin:6px 0 4px"><b>Просто:</b> ' + esc(FX[k][1]) + '</p><p class="sub small" style="margin:0 0 4px"><b>Как музыканту:</b> ' + esc(FX[k][2]) + '</p><p class="sub small" style="margin:0"><b>Звучит как:</b> ' + esc(FX[k][3]) + '</p></div>').join('') +
      '<div class="card mt"><b>Обычная цепочка вокала</b><p class="sub small" style="margin:6px 0 0">1) <b>Компрессор</b> выравнивает громкость: тихие слова поднимает, громкие прижимает.<br>2) <b>Эквалайзер</b> убирает гул снизу и добавляет «воздух» сверху.<br>3) <b>Сатурация</b> добавляет плотность и тепло.<br>4) <b>Де-эссер</b> смягчает резкие «с» и «ш».<br>5) <b>Эхо и реверб</b> дают пространство. Робота и эффекты ставят обычно после основной обработки.</p></div>' +
      '<h2 style="margin-top:20px">Игры</h2><div class="card mt" id="gbox"></div>';
  }
  const gbox = h => { const e = $('#gbox'); if (e) e.innerHTML = h; };
  const gmenu = () => gbox('<div class="chips" style="margin-top:0"><button class="chip on" data-a="voxg" data-v="guess">Угадай обработку</button><button class="chip on" data-a="voxg" data-v="make">Собери звук</button></div><div class="sub small" style="margin-top:8px">«Угадай»: слушаешь и выбираешь, что с голосом сделали. «Собери»: по названию образа сам включаешь нужные эффекты.</div>');
  function paintTog() { ONOFF.forEach(k => { const e = $('#vt_' + k); if (e) e.classList.toggle('on', !!st[k]); }); const r = $('#v_rate'); if (r) r.value = st.rate; const f = $('#v_ringf'); if (f) f.value = st.ringf; }
  function guess() {
    const p = PRE[Math.floor(Math.random() * PRE.length)], others = PRE.filter(x => x !== p).sort(() => Math.random() - 0.5).slice(0, 3), opts = others.concat(p).sort(() => Math.random() - 0.5);
    G = { t: 'g', p, h: 0, done: 0, opts }; st = Object.assign(D(), p.s); paintTog(); play();
    gbox('<b>Что сделали с голосом?</b><div class="sub small" style="margin:4px 0 8px">Слушай (играет по кругу) и выбери образ.</div><div class="chips" style="margin-top:0"><button class="chip" data-a="voxhint">💡 Подсказка 0/2</button></div><div class="chips" id="vopts">' + opts.map(o => '<button class="chip" data-a="voxans" data-v="' + o.id + '">' + esc(o.n) + '</button>').join('') + '</div><div id="gres" class="sub" style="margin-top:8px"></div>');
  }
  function make() { const p = PRE[Math.floor(Math.random() * PRE.length)]; G = { t: 'm', p }; st = D(); paintTog(); gbox('<b>Задача: сделай «' + esc(p.n) + '»</b><div class="sub small" style="margin:4px 0 8px">Включи нужные эффекты выше (можно слушать кнопкой «Слушать») и нажми «Проверить».</div><div class="chips" style="margin-top:0"><button class="chip on" data-a="voxcheck">Проверить</button><button class="chip" data-a="voxmhint">💡 Подсказка</button><button class="chip" data-a="voxgend">Выйти</button></div><div id="gres" class="sub" style="margin-top:8px"></div>'); }
  function inp(e) { const id = e.target.id; if (id === 'v_rate') { st.rate = +e.target.value; rebuild(); } else if (id === 'v_ringf') { st.ringf = +e.target.value; rebuild(); } }
  ACT.vox = () => { st = D(); G = null; UI.push(page); setTimeout(async () => { const p = $('#page'); if (!p) return; p.addEventListener('input', inp); paintTog(); gmenu(); lt = setInterval(() => Store.labMinute(), 60000); UI.cleanup = () => { clearInterval(lt); stop(); p.removeEventListener('input', inp); G = null; if (rec) { try { rec.stop(); } catch (e) { } } }; try { await ensure(); } catch (e) { const m = $('#vmsg'); if (m) m.textContent = 'Не удалось подготовить голос: ' + e.message; } }, 0); };
  ACT.voxplay = async () => { if (on) stop(); else { await ensure(); play(); } };
  ACT.voxt = el => { st[el.dataset.v] = st[el.dataset.v] ? 0 : 1; paintTog(); rebuild(); };
  ACT.voxpre = el => { st = Object.assign(D(), (PRE.find(p => p.id === el.dataset.v) || { s: {} }).s); paintTog(); ensure().then(play); };
  ACT.voxsrc = async () => { buf = null; await ensure(); $('#vmsg').textContent = 'Встроенный голос.'; rebuild(); };
  ACT.voxrec = async () => {
    const m = $('#vmsg'); try {
      A.init(); ctx = A.ctx(); const stm = await navigator.mediaDevices.getUserMedia({ audio: true }), mr = new MediaRecorder(stm), ch = []; rec = mr; mr.ondataavailable = e => ch.push(e.data);
      mr.onstop = async () => { stm.getTracks().forEach(t => t.stop()); try { const ab = await new Blob(ch).arrayBuffer(); buf = await ctx.decodeAudioData(ab); m.textContent = 'Записано! Нажми «Слушать» и включай эффекты.'; stop(); } catch (e) { m.textContent = 'Не удалось обработать запись.'; } rec = null; };
      mr.start(); m.textContent = '🎙 Идёт запись… говори или пой 4 секунды.'; setTimeout(() => { try { mr.stop(); } catch (e) { } }, 4000);
    } catch (e) { m.textContent = 'Микрофон недоступен (' + (e.name || 'ошибка') + '). Используй встроенный голос.'; }
  };
  ACT.voxg = el => { el.dataset.v === 'guess' ? ensure().then(guess) : make(); };
  ACT.voxhint = () => { if (!G || G.t !== 'g' || G.done || G.h >= 2) return; G.h++; const r = $('#gres'); if (G.h === 1) r.textContent = G.p.hint1; else { r.textContent = G.p.hint2; const wr = G.opts.filter(o => o !== G.p).slice(0, 2); document.querySelectorAll('#vopts .chip').forEach(b => { if (wr.some(w => w.id === b.dataset.v)) { b.disabled = true; b.style.opacity = 0.3; } }); } document.querySelector('[data-a="voxhint"]').textContent = '💡 Подсказка ' + G.h + '/2'; };
  ACT.voxans = el => { if (!G || G.t !== 'g' || G.done) return; G.done = 1; const ok = el.dataset.v === G.p.id, r = Store.answer(ok); Store.addXP(ok ? Math.max(1, 3 - G.h) : 0); Store.save(); $('#gres').innerHTML = (ok ? '<b style="color:#8be28b">✓ Верно!</b> ' : '<b style="color:#ff6b5e">Это был «' + esc(G.p.n) + '».</b> ') + esc(G.p.why) + ' <button class="chip on" data-a="voxg" data-v="guess">Дальше</button>'; if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); };
  ACT.voxmhint = () => { if (G && G.t === 'm') $('#gres').textContent = G.p.hint1 + ' ' + G.p.hint2; };
  ACT.voxcheck = () => { if (!G || G.t !== 'm') return; const on = ONOFF.filter(k => st[k]).length + (st.rate !== 1 ? 1 : 0), need = Object.keys(G.p.s).filter(k => ONOFF.includes(k) || k === 'rate').length, ok = G.p.req(st) && on <= need + 1, r = Store.answer(ok); Store.addXP(ok ? 3 : 0); Store.save(); $('#gres').innerHTML = (ok ? '<b style="color:#8be28b">✓ Получилось!</b> ' : '<b style="color:#ff6b5e">Пока не то.</b> ') + esc(G.p.why) + (ok ? ' <button class="chip on" data-a="voxg" data-v="make">Дальше</button>' : ''); if (r && r.goalNow) UI.toast('🎯 Цель дня выполнена!'); };
  ACT.voxgend = () => { G = null; gmenu(); };
})();
