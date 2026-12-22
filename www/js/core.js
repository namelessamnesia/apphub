/* Michel — ядро: FSRS-5 (интервальные повторения) + хранилище, XP, серия, задание дня.
   День начинается в 04:00 (музыканты сидят ночью). */
(function () {
  'use strict';

  /* ================= FSRS-5 ================= */
  const W = [0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621];
  const DECAY = -0.5, FACTOR = 19 / 81, DAY = 86400000;
  const clamp = (x, a, b) => Math.min(b, Math.max(a, x));
  const retr = (t, s) => Math.pow(1 + FACTOR * t / s, DECAY);
  const interval = (s, r) => s / FACTOR * (Math.pow(r, 1 / DECAY) - 1);
  const d0 = g => clamp(W[4] - Math.exp(W[5] * (g - 1)) + 1, 1, 10);
  const s0 = g => Math.max(0.1, W[g - 1]);
  function nextD(d, g) {
    const nd = d + (-W[6] * (g - 3)) * (10 - d) / 9;
    return clamp(W[7] * d0(4) + (1 - W[7]) * nd, 1, 10);
  }
  function nextS(s, d, r, g, elapsed) {
    if (elapsed < 1) return s * Math.exp(W[17] * (g - 3 + W[18]));
    if (g === 1) {
      const f = W[11] * Math.pow(d, -W[12]) * (Math.pow(s + 1, W[13]) - 1) * Math.exp((1 - r) * W[14]);
      return Math.max(0.1, Math.min(s, f));
    }
    const hard = g === 2 ? W[15] : 1, easy = g === 4 ? W[16] : 1;
    return s * (1 + Math.exp(W[8]) * (11 - d) * Math.pow(s, -W[9]) * (Math.exp((1 - r) * W[10]) - 1) * hard * easy);
  }
  /* grade: 1 забыл, 2 трудно, 3 вспомнил, 4 легко */
  function review(card, grade, now, retention) {
    now = now || Date.now(); retention = retention || 0.9;
    let c;
    if (!card || !card.reps) {
      c = { d: d0(grade), s: s0(grade), reps: 1, lapses: grade === 1 ? 1 : 0, last: now };
    } else {
      const elapsed = Math.max(0, (now - card.last) / DAY);
      const r = retr(elapsed, card.s);
      c = { d: nextD(card.d, grade), s: nextS(card.s, card.d, r, grade, elapsed), reps: card.reps + 1, lapses: card.lapses + (grade === 1 ? 1 : 0), last: now };
    }
    if (grade === 1) c.due = now + 10 * 60000;
    else {
      let iv = clamp(Math.round(interval(c.s, retention)), 1, 365);
      if (grade === 2 && iv > 1) iv = Math.max(1, Math.round(iv * 0.8));
      c.due = now + iv * DAY;
    }
    return c;
  }
  const R = (card, now) => (!card || !card.reps) ? 0 : retr(Math.max(0, ((now || Date.now()) - card.last) / DAY), card.s);
  window.FSRS = { review, retrievability: R, interval, W };

  /* ================= Хранилище ================= */
  const KEY = 'michel.v1';
  let mem = null, S = null;
  const listeners = [];
  const DEF = () => ({
    v: 1, created: Date.now(), name: '', onboarded: false,
    settings: { newPerDay: 8, goal: 30, retention: 0.9, reminder: false, remindTime: '20:00', cue: '', volume: 0.8, unlockAll: false, bpm: 128 },
    cards: {}, units: {}, xp: 0,
    streak: { count: 0, last: '', freezes: 1, best: 0, freezeWeek: '' },
    days: {}, rec: {}, quest: { date: '', picks: [], done: [] }, week: { key: '', days: 0, paid: false },
    ideas: [], recipes: {}, secretsSeen: {}
  });
  const pad = n => String(n).padStart(2, '0');
  function dayKey(ms) { const d = new Date((ms || Date.now()) - 4 * 3600000); return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); }
  function weekKey(ms) {
    const d = new Date((ms || Date.now()) - 4 * 3600000), day = (d.getDay() + 6) % 7;
    return dayKey(new Date(d.getFullYear(), d.getMonth(), d.getDate() - day).getTime() + 4 * 3600000);
  }
  function diffDays(a, b) {
    const pa = a.split('-'), pb = b.split('-');
    return Math.round((Date.UTC(+pb[0], +pb[1] - 1, +pb[2]) - Date.UTC(+pa[0], +pa[1] - 1, +pa[2])) / DAY);
  }
  function seedRand(str) { let h = 2166136261; for (let i = 0; i < str.length; i++) { h ^= str.charCodeAt(i); h = Math.imul(h, 16777619); } return () => { h ^= h << 13; h ^= h >>> 17; h ^= h << 5; return ((h >>> 0) % 100000) / 100000; }; }

  function load() {
    let raw = null;
    try { raw = localStorage.getItem(KEY); } catch (e) { raw = mem; }
    try { S = raw ? JSON.parse(raw) : DEF(); } catch (e) { S = DEF(); }
    const d = DEF();
    for (const k in d) if (S[k] === undefined) S[k] = d[k];
    for (const k in d.settings) if (S.settings[k] === undefined) S.settings[k] = d.settings[k];
    rollover();
    setTimeout(pushTracker, 0);
  }
  /* числа по дням для трекера привычек (Android: мост TrackerBridge; в браузере ничего не делает) */
  let trackerPlugin, trackerTimer = 0;
  function pushTracker() {
    try {
      const C = window.Capacitor;
      if (!C || !C.isNativePlatform || !C.isNativePlatform()) return;
      if (!trackerPlugin) trackerPlugin = C.registerPlugin('TrackerBridge');
      clearTimeout(trackerTimer);
      trackerTimer = setTimeout(() => {
        try {
          const out = {};
          Object.keys(S.days).sort().slice(-200).forEach(k => { const d = S.days[k]; out[k] = { a: d.a | 0, lab: d.lab | 0, lesson: d.lesson | 0, mission: d.mission | 0 }; });
          trackerPlugin.push({ days: JSON.stringify(out) }).catch(() => { });
        } catch (e) { }
      }, 1500);
    } catch (e) { }
  }
  function save() {
    const raw = JSON.stringify(S);
    try { localStorage.setItem(KEY, raw); } catch (e) { mem = raw; }
    listeners.forEach(f => { try { f(); } catch (e) { } });
    pushTracker();
  }
  function rollover() {
    const today = dayKey(), st = S.streak;
    if (st.last && st.last !== today) {
      const gap = diffDays(st.last, today);
      if (gap === 2 && st.freezes > 0) { st.freezes--; st.last = dayKey(Date.now() - DAY); st.saved = true; }
      else if (gap > 1) st.count = 0;
    }
    const wk = weekKey();
    if (st.freezeWeek !== wk) { st.freezeWeek = wk; if (st.freezes < 2) st.freezes++; }
    if (S.week.key !== wk) S.week = { key: wk, days: 0, paid: false };
    if (S.quest.date !== today) S.quest = { date: today, picks: [], done: [] };
  }
  function day() {
    const k = dayKey();
    if (!S.days[k]) S.days[k] = { a: 0, c: 0, xp: 0, lab: 0, games: 0, lesson: 0, mission: 0 };
    return S.days[k];
  }
  /* день засчитывается в серию: 10 ответов ИЛИ 5 минут в студии ИЛИ миссия */
  function checkStreak() {
    const d = day(), today = dayKey(), st = S.streak;
    if (st.last === today) return false;
    if (d.a >= 10 || d.lab >= 5 || d.mission > 0) {
      const gap = st.last ? diffDays(st.last, today) : 99;
      st.count = gap <= 1 ? st.count + 1 : 1;
      st.last = today; st.best = Math.max(st.best, st.count);
      return true;
    }
    return false;
  }
  const LEVELS = [[0, 'Новичок'], [100, 'Оператор'], [300, 'Синтезист'], [700, 'Саунд-дизайнер'], [1500, 'Продюсер'], [3000, 'Архитектор тьмы'], [6000, 'Принц ночи']];
  function level(xp) {
    xp = xp === undefined ? S.xp : xp; let i = 0;
    while (i + 1 < LEVELS.length && xp >= LEVELS[i + 1][0]) i++;
    const next = LEVELS[i + 1];
    return { i, name: LEVELS[i][1], from: LEVELS[i][0], to: next ? next[0] : null };
  }
  function addXP(n) { S.xp += n; day().xp += n; }

  /* ответ в любой игре или карточке */
  function answer(correct, xp) {
    const d = day(), wasDone = d.a >= S.settings.goal;
    d.a++; if (correct) { d.c++; addXP(xp === undefined ? 2 : xp); }
    const streakUp = checkStreak();
    const goalNow = !wasDone && d.a >= S.settings.goal;
    if (goalNow) addXP(10);
    save();
    return { streakUp, goalNow };
  }
  function labMinute() { const d = day(); d.lab++; checkStreak(); save(); }

  function questPicks(allIds) {
    if (S.quest.picks.length) return S.quest.picks;
    const r = seedRand('q' + dayKey()), pool = allIds.slice(), out = [];
    while (out.length < 3 && pool.length) out.push(pool.splice(Math.floor(r() * pool.length), 1)[0]);
    S.quest.picks = out; save(); return out;
  }
  function questDone(id) {
    const q = S.quest; if (!q.picks.includes(id) || q.done.includes(id)) return null;
    q.done.push(id); addXP(5); let bonus = 0, weekly = 0;
    if (q.done.length >= q.picks.length) {
      addXP(15); bonus = 15; S.week.days++;
      if (S.week.days >= 5 && !S.week.paid) { S.week.paid = true; addXP(50); weekly = 50; }
    }
    save(); return { bonus, weekly };
  }

  /* карточки */
  const cardState = id => S.cards[id] || null;
  function reviewCard(id, grade) {
    S.cards[id] = review(S.cards[id], grade, Date.now(), S.settings.retention);
    save(); return S.cards[id];
  }
  function reset() { S = DEF(); save(); }
  function exportData() { return JSON.stringify(S); }
  function importData(txt) {
    const o = JSON.parse(txt); if (!o || typeof o !== 'object' || !o.settings) throw new Error('bad');
    S = o; load(); save();
  }
  function setRec(id, v) { if (!S.rec[id] || v > S.rec[id]) { S.rec[id] = v; save(); return true; } return false; }

  window.Store = {
    load, save, day, answer, addXP, level, LEVELS, labMinute, questPicks, questDone, cardState, reviewCard, reset,
    exportData, importData, setRec, dayKey, weekKey, onChange: f => listeners.push(f), seedRand,
    get S() { return S; }
  };
})();
