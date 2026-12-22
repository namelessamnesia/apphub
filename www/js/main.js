/* Michel — запуск, онбординг, кнопка «назад» Android. */
(function () {
  'use strict';
  const { $, esc, ACT } = UI;
  Store.load();
  setTimeout(() => { const sp = document.getElementById('splash'); if (sp) sp.remove(); }, 2000);
  A.setVolume(Store.S.settings.volume);

  UI.onboard = function () {
    const p = $('#page'); p.hidden = false;
    p.innerHTML = '<div style="display:flex;align-items:center;gap:14px;margin-top:30px"><img src="img/logo.png" alt="" style="width:84px;height:auto"><h1 style="margin:0">Michel X</h1></div><div class="sub">Учебный тренажёр: синтез, ударные, компрессия, сатурация, вокал и структура треков — в духе тёмного электро Gesaffelstein и The Hacker.</div>' +
      '<div class="lbl">Как тебя зовут?</div><input type="text" id="ob_n" placeholder="Имя" value="' + esc(Store.S.name || '') + '">' +
      '<div class="lbl">Когда будешь заниматься? (сигнал «если — то»)</div><input type="text" id="ob_c" placeholder="Например: после кофе открываю Michel" value="' + esc(Store.S.settings.cue || '') + '">' +
      '<div class="lbl">Цель на день</div><div class="pills">' + [20, 30, 50].map(v => '<button class="pill ' + (Store.S.settings.goal === v ? 'on' : '') + '" data-a="obgoal" data-v="' + v + '">' + v + '</button>').join('') + '</div><div class="sub small mt">Для серии хватает 10 ответов — маленький минимум важнее героических рывков.</div>' +
      '<button class="btn primary mt" style="margin-top:26px" data-a="obgo">Поехали</button>';
  };
  ACT.obgoal = el => { Store.S.settings.goal = +el.dataset.v; Store.save(); document.querySelectorAll('[data-a=obgoal]').forEach(b => b.classList.toggle('on', b === el)); };
  ACT.obgo = () => { Store.S.name = $('#ob_n').value.trim(); Store.S.settings.cue = $('#ob_c').value.trim(); Store.S.onboarded = true; Store.save(); $('#page').hidden = true; UI.stack = []; UI.render(); A.init(); };

  UI.render();
  if (!Store.S.onboarded) UI.onboard();
  UI.applyReminder(false);
  Store.onChange(() => { /* экран перерисовывается явно */ });

  // системная кнопка «назад» (Capacitor)
  try {
    const App = window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.App;
    if (App) App.addListener('backButton', () => { if (UI.stack.length) UI.pop(); else if (UI.tab !== 'home') { UI.tab = 'home'; UI.render(); } else App.minimizeApp && App.minimizeApp(); });
  } catch (e) { }
  document.addEventListener('visibilitychange', () => { if (document.hidden) A.stop && A.stop(); else { Store.load(); if (!UI.stack.length) UI.render(); } });
})();
