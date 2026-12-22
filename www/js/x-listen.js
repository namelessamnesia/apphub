(()=>{
 const {ACT,$}=UI
 const bands=['20–60','60–120','120–250','250–500','500–1000','1–2 к','2–4 к','4–8 к','8–11 к']
 const clock=t=>Math.floor(t/60)+':'+(Math.floor(t)%60).toString().padStart(2,'0')+(t%1?'.'+Math.floor(t%1*10):'')
 const tasks=[
  ['Сдвиг акцента без нового баса','Сравни 3:24 и 3:39. В первом переходе резко уходит верхняя полоса, во втором возвращается энергия ниже 60 Гц. Хлопни ровные четверти, пока меняется плотность.','В FL оставь один MIDI-рисунок. На восемь тактов выключи верхний слой и отдельно верни низ. Сравни ощущение входа с исходником.'],
  ['Пауза внизу','В 3:03 и около 5:35 резко уменьшается энергия 20–60 Гц. Сравни возвращение в 5:50 и 6:05. Обрати внимание на два этапа.','Сохрани верхний ритм и автоматизируй уровень басовой шины двумя ступенями. При 126 BPM восемь тактов 4/4 длятся около 15,24 с. Проверь совпадение маркеров на слух.'],
  ['Контраст внутри плотного микса','Сравни 2:09 и 3:10. Первый контраст заметнее в самом низу, следующий — в области 4–8 кГц. Малый LRA всей записи не исключает резкой смены тембра.','Сохрани плотность середины, убери суб на четыре такта. На следующем проходе оставь суб и убери хэты. Попытайся узнать версии вслепую.'],
  ['Как нарастает середина','Сравни 0:32, 0:47 и 1:02 по полосе 1–2 кГц. Проверь, слышишь ли повторяющиеся входы в одном регистре. На 1:14 меняется уже самый верх.','Сделай три варианта одной фразы. В каждом постепенно открывай один фильтр. Отдельно попробуй добавление второго синта и сравни, что ближе.'],
  ['Пустота перед возвратом','На 2:06 снижается активность 4–8 кГц, около 2:21 резко проявляется область 8–11 кГц. На 2:56 проверь отдельно низ.','Собери две версии паузы. В первой заглуши партию, во второй закрой LP. Сравни хвост, шум и атаку первой вернувшейся ноты.'],
  ['Двойной счёт','Считай фрагмент с 2:15 сначала на 71, затем на 142. В 2:42 снова растёт низ. Сравни с движением от 3:22 к 3:50.','Запиши один рисунок при 71 BPM. Удвой темп, удвой длительности нот и расстояния между ними в долях. Проверь совпадение во времени.'],
  ['Регистр и пространство','На 1:27 и 4:00 резко меняется верх 4–8 кГц. В окне около 2:32 проверь пары около 49/98 и 69/137 Гц. Удвоение частоты может означать обертон.','Введи G1 и C♯2 по научной нумерации. Добавь октаву отдельным слоем и сравни с одной пилой. Оставь только то, что слышно в оригинале.'],
  ['Широкий диапазон плотности','Послушай переход от 0:51 к 1:10. Сначала меняется диапазон 20–60 Гц, затем 60–120. Сравни с провалом верхов на 2:43 и их возвращением в 3:11.','Раздели вес и читаемость баса. В первом проходе введи чистую основу, во втором верни её перегруженную копию без саба. Проверь разницу в моно.']
 ]
 const openRecipe=ACT.recipe
 ACT.recipe=el=>el.dataset.v==='r10'?ACT.xrecord({dataset:{v:1}}):openRecipe(el)
 ACT.xrecords=()=>UI.push(()=>`<section class="mx"><small>АНАЛИЗ FLAC · 08</small><h1>Gesaffelstein</h1>
  <p>Выбери запись. Измерения доступны сразу. Для прослушивания выбери свой FLAC внутри разбора.</p>
  ${MichelRecords.map((r,i)=>`<button class="xrec" data-a="xrecord" data-v="${i}"><b>${r.title}</b><small>${clock(r.duration)} · ${r.bpm} BPM</small></button>`).join('')}
  <details><summary>Откуда взялись данные</summary><p>Восемь полных стереозаписей, 44,1 кГц. Громкость, LRA и пик отсчётов рассчитаны FFmpeg ebur128. Темп выбран по периодичности положительных изменений спектра. Двойной и половинный счёт возможны.</p><p>Для карты взята полусумма L и R при 22,05 кГц. Каждое окно длится 0,5 с, применяется окно Ханна. Полосы нормированы раздельно относительно собственного максимума на глубину 44 дБ. Карта не показывает частоты выше 11 кГц. Нижняя дорожка — относительный RMS стереосигнала.</p><p>Изменения найдены сравнением средних уровней полос в дБ за четыре секунды до и после маркера. Выбраны девять разнесённых контрастов, крайние десять секунд исключены. Это ориентиры для слуха. Стереомастер не раскрывает точные пресеты, MIDI или авторский порядок обработки.</p></details></section>`)
 ACT.xrecord=el=>{
   const i=+el.dataset.v,r=MichelRecords[i],task=tasks[i]
   let url,loop=false,start=r.start,mute=false
   UI.push(()=>`<section class="mx" id="xr"><small>GESAFFELSTEIN · ${clock(r.duration)}</small><h1>${r.title}</h1>
   <div class="xmetrics">${[[r.bpm,'BPM ≈'],[r.lufs,'LUFS-I'],[r.lra,'LRA · LU'],[r.peak,'Peak dBFS']].map(([v,k])=>'<div><b>'+v+'</b><small>'+k+'</small></div>').join('')}</div>
   <p>Пульсации в минуту по силе пика · ${r.periods.join(' / ')}. Рабочая сетка ${r.bpm} BPM. Шаг 1/16 ≈ ${Math.round(15000/r.bpm)} мс.</p>
   <h2>${task[0]}</h2><p>${task[1]}</p>
   <input type="file" accept=".flac,audio/*" aria-label="Местная аудиозапись"><audio controls preload="metadata"></audio>
   <div class="xtools"><button id="xloop">Цикл 4 такта</button><button id="xgrid">К рисунку</button></div>
   <canvas width="1000" height="368" aria-label="Карта девяти полос и RMS"></canvas>
   <input id="xseek" type="range" min="0" step=".5" max="${r.duration}" value="${start}" aria-label="Время на карте">
   <div id="xread"></div>
   <details><summary>Как читать карту</summary><p>Двигай указатель. Внизу бас и отдельная белая дорожка общей энергии, наверху тарелки и шум. Жёлтый означает сильный участок внутри своей полосы. Для сравнения двух разных полос по абсолютному уровню эта карта не подходит. Корреляция L/R меняется от −1 до +1.</p></details>
   <h2>Контрасты</h2><p>Нажми время для прослушивания с четырьмя секундами до перехода. Справа показано изменение самой контрастной полосы.</p>
   ${r.changes.map(([t,k,d])=>`<button class="xrec" data-seek="${t}"><b>${clock(t)}</b><span>${bands[k]} Гц · ${d>0?'+':''}${d} дБ</span></button>`).join('')}
   <h2>Пульс · ${clock(r.start)}</h2>
   <p>Средние атаки за четыре цикла по 16 шагов. Лайм — сильнее внутри ряда. Первая ячейка привязана к заметному низкому удару. Это оценка, она может не совпасть с первой долей.</p>
   ${['Низ · примерно 22–150 Гц','Середина · 150–1080 Гц','Верх · 1,08–9 кГц'].map((label,j)=>'<small>'+label+'</small><div class="xbeats">'+r.grid.map((v,k)=>'<i style="background:rgba(183,252,68,'+(.06+.94*v[j]/100)+');color:'+(v[j]>50?'black':'white')+'">'+(k+1)+'</i>').join('')+'</div>').join('')}
   <h2>Проверка высоты</h2><p>Нажми частоту, чтобы услышать синус для сравнения. Указаны пики 34–440 Гц в окнах по полсекунды и ближайшие ноты при A4 = 440 Гц. Пик может принадлежать бочке, обертону или нескольким партиям.</p>
   ${r.tones.map(([t,notes])=>'<div class="xrow"><button data-time="'+t+'">'+clock(t)+'</button>'+notes.map(([hz,name])=>'<button class="xfreq" data-hz="'+hz+'">'+name+'<br>'+hz+'</button>').join('')+'</div>').join('')}
   <div class="xpanel"><small>РЕКОНСТРУКЦИЯ В FL STUDIO</small><p>${task[2]}</p></div></section>`)
   const root=$('#xr'),cv=root.querySelector('canvas'),ctx=cv.getContext('2d'),audio=root.querySelector('audio'),slider=$('#xseek')
   const H=r.history
   function plot(t){
     ctx.fillStyle='#191a20';ctx.fillRect(0,0,1000,368)
     H.forEach((row,k)=>{
       let x=k*1000/H.length,w=1000/H.length+1
       for(let b=0;b<9;b++){
         let u=row[b]/100
         ctx.fillStyle='hsl('+(262-208*u)+' 84% '+(9+57*u)+'%)'
         ctx.fillRect(x,(8-b)*34,w,33)
       }
       ctx.fillStyle='#eee';ctx.fillRect(x,338-row[9]*.27,w,.54*row[9])
     })
     ctx.fillStyle='#b7fc44';ctx.fillRect(t/r.duration*1000,0,5,368)
     ctx.font='bold 22px sans-serif'
     bands.forEach((s,b)=>{ctx.fillStyle='#000a';ctx.fillRect(0,(8-b)*34,124,31);ctx.fillStyle='white';ctx.fillText(s,4,(8-b)*34+24)})
     const row=H[Math.min(H.length-1,Math.floor(t*2))]
     $('#xread').textContent=clock(t)+' · RMS '+row[9]+'% · корреляция '+(row[10]/100).toFixed(2)
     slider.value=t
   }
   function seek(t,play=false){
     start=t;plot(t)
     if(url&&Number.isFinite(audio.duration)){audio.currentTime=t;if(play)audio.play().catch(()=>UI.toast('Нажми ▶ в плеере'))}
     else if(play)UI.toast('Подключи свой FLAC вверху разбора')
   }
   slider.oninput=()=>seek(+slider.value)
   cv.onclick=e=>seek(e.offsetX/cv.clientWidth*r.duration)
   root.querySelector('input[type=file]').onchange=e=>{
     const file=e.target.files[0];if(!file)return
     if(url)URL.revokeObjectURL(url)
     url=URL.createObjectURL(file);audio.src=url
     audio.onloadedmetadata=()=>{if(Math.abs(audio.duration-r.duration)>1)UI.toast('Другая длительность. Таймкоды могут смещаться');seek(start)}
     audio.onerror=()=>UI.toast('Формат недоступен в этом браузере')
   }
   audio.ontimeupdate=()=>{if(loop&&audio.currentTime>=start+960/r.bpm)audio.currentTime=start;plot(audio.currentTime)}
   $('#xgrid').onclick=()=>seek(r.start,true)
   $('#xloop').onclick=e=>{loop=!loop;e.target.classList.toggle('heard',loop);if(loop)seek(start,true)}
   let osc
   root.onclick=e=>{
     const btn=e.target.closest('button');if(!btn)return
     const d=btn.dataset
     if(d.seek)seek(+d.seek-4,true)
     if(d.time)seek(+d.time,true)
     if(d.hz){
       const c=A.init(),g=c.createGain(),t=c.currentTime
       if(osc)osc.disconnect()
       osc=c.createOscillator();osc.frequency.value=+d.hz
       g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(.13,t+.02);g.gain.linearRampToValueAtTime(0,t+.84)
       osc.connect(g).connect(A.out());osc.start();osc.stop(t+.85)
     }
   }
   plot(start)
   UI.cleanup=()=>{audio.ontimeupdate=audio.onerror=audio.onloadedmetadata=null;audio.pause();if(url)URL.revokeObjectURL(url);osc?.disconnect()}
 }
})()
