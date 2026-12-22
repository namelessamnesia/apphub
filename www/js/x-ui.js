(()=>{
 const {ACT,screens,esc,$,Course}=UI
 const names={k2:'Behringer K-2 MKII',sh:'Roland SH-101',mc:MX.mc.title,mini:MX.mini.title,mfb:MX.mfb.title,virus:MX.virus.title,max:MX.max.title,apc:MX.apc.title,juno:'Roland JUNO-106'}
 const button=(act,v,label,cl='')=>`<button class="${cl}" data-a="${act}" data-v="${v}">${label}</button>`
 const enter=id=>button(MX[id]?'xlab':'rig',id,'3D ↗','xpill')
 const archive=screens.home,studio=screens.studio,games=screens.games
 const panelList=()=>Object.entries(names).map(([id,name])=>`<div class="xrow">${button('xinfo',id,name)}${enter(id)}</div>`).join('')
 const list=()=>'<section class="mx"><div class="xcap">ИНСТРУМЕНТЫ</div>'+panelList()+'</section>'
 screens.studio=()=>list()+studio()
 screens.games=()=>'<div class="mx">'+button('xear','','Тренировка слуха • A/B →','xbar')+'</div>'+games()
 const work=id=>XWork.find(w=>w[0]===id)
 function progress(){return Store.S.mx??={banks:{},ears:{},cleared:{}}}
 const counts=()=>Object.values(progress().ears).reduce((a,x)=>[a[0]+x.right,a[1]+x.total],[0,0])
 screens.home=()=>{
   let s=Store.S,d=Store.day(),goal=s.settings.goal,due=Course.dueIds().length
   let next=XWork.find(([id])=>!Course.us('mx_'+id).m)||XWork[0],n=XWork.indexOf(next)+1
   const [right,total]=counts()
   return `<section class="mx">
    <header><strong>michel <em>×</em></strong><small>${esc(s.name||'Студия')} · ${s.streak.count} дн.</small></header>
    <div class="xhero">
     <button data-a="session" class="xday"><small>Сегодня</small><b>${d.a}<span> / ${goal}</span></b><span>${due} повторить</span><i>Начать занятие ↗</i></button>
     <button class="xscore" data-a="xear"><div class="xdial" style="--score:${total?right/total*360:0}deg"><b>${total?Math.round(right/total*100)+'%':'A/B'}</b></div>Слух →</button>
    </div>
    <div class="xpaths">${button("xnotes","","01 · Ноты")} ${button("xpatch","","02 · K-2")} ${button("xfl","","03 · FL 26")}</div>
    <div class="xcap">ПРАКТИКУМ   /   0${n} &nbsp; ИЗ &nbsp; 08</div>
    <div class="xfeature"><small>${names[next[0]]}</small><h2>${next[1]}</h2>
    ${button('unit','mx_'+next[0],'Урок','xpill')}${enter(next[0])}
    <div class="xsteps">${XWork.map(([id])=>'<i class="'+(Course.us('mx_'+id).m?'pass':'')+'"></i>').join('')}</div></div>
    ${button("xrecords","","Gesaffelstein • 8 разборов ↗","xbar")}
    ${button("xartists","","Методы артистов • интервью ↗","xbar")}
    ${button("xmaster","","Сведение и мастеринг • A/B ↗","xbar")}
    ${button('xall','','Все практикумы и инструменты ↗','xbar')}
    <div class="xcap">ПРОГРЕСС ПРАКТИКИ</div>
    ${[['Схемы K‑2',Object.keys(s.xpatch||{}).length,10],['Методы артистов',Object.values(s.xartist||{}).filter(Boolean).length,XArtists.length],['Обработка',Object.keys(s.mxMasters||{}).length,3],['Панели',Object.values(progress().cleared).reduce((a,b)=>a+b,0),18]].map(([label,count,max])=>'<div class="xrow"><span>'+label+'</span><progress max="'+max+'" value="'+count+'"></progress><small>'+count+' / '+max+'</small></div>').join('')}
    <details><summary>С чего начать?</summary><p>1. В «Нотах» послушай ля A4 и си-бемоль B♭4. Сравни их на клавиатуре. Затем выбери минор и нажми воспроизведение.</p><p>2. Открой «K-2», выбери «Ширина импульса» и соедини гнёзда в 3D. Сравни с тем же звуком без кабеля.</p><p>3. В FL 26 начни с четырёх ударов. Запиши одну партию. В разделе «Сведение и мастеринг» сравни её до и после обработки.</p></details>
    <details><summary>План дня и статистика Michel</summary>${archive()}</details></section>`
 }
 ACT.xall=()=>UI.push(()=>'<section class="mx"><h1>Студия X</h1><p>Выбери название для урока и справочника или открой панель сразу.</p>'+panelList()+'</section>')
 const shMap={vcfFreq:'cut',vcfRes:'q',vcfEnv:'env',vcfMod:'mod',vcfKey:'track',vcaMode:'gate',envA:'a',envD:'d',envS:'s',envR:'r',volume:'vol',porta:'glide',pw:'width',pwMode:'pwm',lfoRate:'rate',vcoMod:'vib',sqLvl:'pulse',sawLvl:'saw',subLvl:'sub'}
 const shExtra={
 lfoWave:'Форма модулятора определяет траекторию изменения параметра во времени. Случайная выборка удерживается до следующего такта.',
 subWave:'Деление частоты и коэффициент заполнения задают спектр субосциллятора.',
 gateMode:'В режиме Gate связанные ноты сохраняют фазу огибающей. Gate + Trig перезапускает её на каждой атаке.',
 portaMode:'В Auto частота скользит при перекрытии нот, в On — и при раздельной артикуляции.',
 transpose:'Сдвиг регистра на октаву умножает частоты на два или на одну вторую.',
 bendVco:'Диапазон отклонения основной частоты при боковом движении рычага.',
 bendVcf:'Масштабирует отклонение частоты среза фильтра от движения рычага.',
 lfoMod:'Устанавливает глубину модуляции VCO при толчке рычага от исполнителя.'
 }
 function guide(id){
   if(id==='k2')return [...K2D.C,...K2D.J].map(c=>({name:(c.en||c.sub||c.id)+' · '+c.ru,simple:c.simple||c.short||c.ru,pro:c.music||c.tryit||c.dir,task:c.tryit}))
   if(MX[id])return MX[id].parts
   return Object.values(RigSyn.CTL[id]).map(c=>({name:c.ru,simple:c.tip,pro:MX.mc.parts.find(x=>x.id===(shMap[c.id]||c.id))?.pro||shExtra[c.id]||'Диапазон панели '+c.min+' … '+c.max}))
 }
 ACT.xinfo=el=>{
   let id=el.dataset.v,w=work(id)
   UI.push(()=>`<section class="mx"><h1>${names[id]}</h1>${w?'<h2>'+w[1]+'</h2><p>'+w[2]+'</p>'+button('unit','mx_'+id,'Уроки','xpill'):''}
   ${enter(id)}<div class="xcap">СПРАВОЧНИК</div>
   ${guide(id).map(c=>`<details><summary>${esc(c.name)}</summary><p>${esc(c.simple)}</p><p class="xpro">${esc(c.pro)}</p>${c.task?'<p>'+esc(c.task)+'</p>':''}</details>`).join('')}</section>`)
 }
 // Insert a direct route from a workshop to its instrument.
 const unit=ACT.unit
 ACT.unit=el=>{
   unit(el)
   if(el.dataset.v.startsWith('mx_')){
     const id=el.dataset.v.slice(3),fn=UI.stack.pop()
     UI.push(()=>'<div class="mx">'+enter(id)+button('xinfo',id,'Справочник','xpill')+'</div>'+fn())
   }
 }
 const lessons={
 mc:[['cut',.18,.35,'Приглуши верх баса'],['q',.42,.6,'Подчеркни срез'],['glide',.12,.29,'Свяжи ноты со Slide']],
 mini:[['tri',.7,1,'Выведи треугольник вперёд'],['metal',.38,.6,'Добавь звон'],['s',0,.1,'Оставь короткое тело']],
 mfb:[['det',.53,.59,'Расстрой второй источник на 3–9 центов'],['osc3',.18,.35,'Добавь третий голос'],['semi3',.78,.81,'Настрой квинту']],
 virus:[['fm',.2,.4,'Добавь боковые полосы'],['cut2',.3,.45,'Смягчи верх вторым фильтром'],['mix',.9,1,'Оставь каскад фильтров']],
 max:[['a',0,.07,'Сделай быструю атаку'],['r',.27,.37,'Добавь послезвучие'],['wheel',.22,.45,'Введи вибрато']],
 apc:[['ch1',.8,1,'Выдели первую партию'],['pan3',.1,.32,'Отведи третью влево'],['cross',.7,.9,'Передай акцент второй группе']]
 }
 const fmt=(c,v)=>{
   if(c.options)return c.options[Math.round(v*(c.options.length-1))]
   if(c.id==='bpm')return Math.round(40+260*v)+' BPM'
   if(c.id.startsWith('semi'))return Math.round((v-.5)*24)+' пт'
   if(c.id==='det'||c.id==='tune')return Math.round((v-.5)*(c.id==='det'?100:200))+' ¢'
   if(c.id==='rate')return (.1*300**v).toFixed(2)+' Гц'
   if(c.id.startsWith('cut'))return Math.round(25*720**v)+' Гц'
   return Math.round(v*100)+'%'
 }
 const fresh=()=>Array.from({length:16},(_,i)=>({on:[0,3,6,8,10,14].includes(i),note:[36,36,36,39,36,36,43,36,36,36,46,36,36,36,39,36][i],accent:i===0,slide:i===6}))
 ACT.xlab=async el=>{
   const id=el.dataset.v,m=MX[id],apc=id==='apc'
   const bank=progress().banks[id]??={}
   let params={...m.defaults,...bank.params},pattern=bank.pattern||fresh(),clips=bank.clips||[0,0,0,0,-1,-1,-1,-1]
   let selected=m.parts.find(x=>x.id==='cut'),engine,stage,alive=true,playing=false,pro=false,step=0,task=Math.min(2,progress().cleared[id]||0),touched=false
   const $x=s=>document.querySelector('#mxlab '+s)
   for(let key in params)if(key.startsWith('pad'))params[key]=0
   const modelControls=m.parts.map((c,i)=>'<option value="'+i+'">'+esc(c.name)+'</option>').join('')
   UI.push(()=>`<section class="mx" id="mxlab"><header><b>${m.title}</b><small>Учебная модель</small></header>
   <div id="xstage"></div>
   <div class="xtools"><button id="xplay">▶ Цикл</button><button id="xnote">♪ Держи</button><button id="xzoom">＋ Узел</button><button id="xfit">Общий</button></div>
   <div class="xpanel"><div class="xrow"><select aria-label="Орган управления">${modelControls}</select><output></output></div>
   <input id="xrange" aria-label="Значение" type="range" min="0" max="1" step=".001">
   <button id="xlevel"></button><p id="xhelp"></p><p id="xhint" class="xpro"></p><button id="xprep" class="xpill">Услышать на примере</button></div>
   <section class="xscope"></section><div class="xtools"><button id="xsave">В память A</button><button id="xrecall">Вернуть A</button><button id="xreset">Исходный</button></div>
   <div class="xpanel"><small>ТРЕНИРОВКА</small><p id="xtask"></p><div class="xtools"><button id="xfind">Показать</button><button id="xcheck">Проверить</button></div></div>
   ${apc?'<p>Слева 8 дорожек × 5 сцен. Последняя колонка запускает ряд, красные кнопки останавливают клипы. Звучат внутренние партии Michel.</p>':'<div class="xcap">16 ШАГОВ · ВЫБЕРИ ДЛЯ ПРАВКИ</div><div id="xsteps"></div><div class="xtools" id="xedit"></div>'}
   <p>Тяни регулятор вверх или вниз. Горизонтальный фейдер веди вбок. Для поворота тяни за корпус. Двойное нажатие на значение вернёт исходную настройку.</p>
   </section>`)
   $('#page').scrollTop=0
   function persist(){Object.assign(bank,{params,pattern,clips});progress().banks[id]=bank;Store.save()}
   const send=e=>engine?.send(e)
   let previewTimer,previewing=false
   const manual=new Set()
   function preview(){
     if(playing||manual.size||!engine||apc||params.arp)return
     if(!previewing){send({on:48});previewing=true}
     clearTimeout(previewTimer)
     previewTimer=setTimeout(()=>{previewing=false;if(alive&&!manual.has(48))send({off:48})},620)
   }
   function manualNote(n,on){
     if(on)manual.add(n);else manual.delete(n)
     send(on?{on:n}:{off:n})
   }
   function play(on){clearTimeout(previewTimer);previewing=false;manual.clear();playing=on;send({play:on});$x('#xplay').textContent=on?'■ Стоп':'▶ Цикл';if(!on)$x('.now')?.classList.remove('now')}
   const hide=()=>{if(document.hidden){play(false);persist()}}
   document.addEventListener('visibilitychange',hide)
   const clearScope=MichelScope($x('.xscope'))
   UI.cleanup=()=>{clearTimeout(previewTimer);clearScope();alive=false;document.removeEventListener('visibilitychange',hide);engine?.dispose();stage?.dispose();persist()}
   function display(){
     const c=selected
     $x('select').value=m.parts.indexOf(c)
     $x('output').textContent=c.kind==='pad'?'▶':fmt(c,params[c.id])
     const slider=$x('input')
     slider.hidden=c.kind==='pad';slider.step=c.options?1/(c.options.length-1):.001;slider.value=params[c.id]
     $x('#xlevel').textContent=pro?'Техника · проще ↗':'На слух · подробнее ↗'
     $x('#xhelp').textContent=pro?c.pro:c.simple
     let h=''
     if(['a','d','r','fa','fd','fr'].includes(c.id))h='Огибающая слышна при новом запуске ноты. Сравни две атаки в цикле.'
     if(c.id==='metal'&&params.tri<.2)h='Подними Triangle, иначе эффект потеряется.'
     if(['speed','ultra'].includes(c.id)&&(!params.saw||!params.ultra))h='Нужны и Saw, и Ultrasaw.'
     if(['width','pwm'].includes(c.id)&&!(params.pulse||[1,2,3].some(i=>Math.round(params['wave'+i]*3)===1)))h='Выбери волну Pulse.'
     if(c.id==='spread'&&(!params.density||params.wave1!==0))h='Выбери Wave 1 → Saw и добавь Density.'
     if(['span','order','swing','arp'].includes(c.id))h='Включи Arp и держи несколько клавиш. Для Hold есть кнопка «Стоп нот».'
     if(['rate','delay'].includes(c.id)&&!(params.vib||params.mod))h='Подними Vibrato или LFO → VCF.'
     if(/^pan|^ch/.test(c.id)&&clips[+c.id.slice(-1)-1]===-1)h='Запусти клип на этой дорожке.'
     $x('#xhint').textContent=h
     $x('#xprep').hidden=c.kind==='pad'
   }
   function sync(){
     if(apc)clips.forEach((r,i)=>{for(let j=0;j<5;j++)params['clip'+j+i]=+(j===r)})
     send({params,clips,pattern});stage?.update(params);display()
   }
   function choose(key,trigger=true){
     selected=m.parts.find(c=>c.id===key);stage?.highlight(selected)
     if(trigger&&selected.kind==='pad'){
       if(key.startsWith('pad')){params[key]=1;manualNote(36+Number(key.slice(3)),true)}
       else if(key.startsWith('scene'))clips.fill(+key.at(-1))
       else if(key.startsWith('stop'))clips[+key.at(-1)-1]=-1
       else {let i=+key.at(-1),r=+key.at(-2);clips[i]=clips[i]===r?-1:r}
       sync();if(apc&&!playing&&!key.startsWith('stop'))play(true)
     }
     display();return params[key]
   }
   function release(key){if(alive&&key.startsWith('pad')){params[key]=0;manualNote(36+Number(key.slice(3)),false);stage?.update(params)}}
   function change(key,v){
     let c=m.parts.find(c=>c.id===key),n=c.options?c.options.length-1:1000
     params[key]=Math.round(Math.min(1,Math.max(0,v))*n)/n
     if(key===lessons[id][task]?.[0])touched=true
     send({params});stage?.update(params);display();preview()
   }
   function edit(){
     if(apc)return
     const s=pattern[step]
     $x('#xsteps').innerHTML=pattern.map((v,i)=>`<button class="${v.on?'active':''} ${step===i?'chosen':''}">${v.on?A.mname(v.note):i+1}${v.accent?'•':''}${v.slide?'↗':''}</button>`).join('')
     Array.from($x('#xsteps').children).forEach((b,i)=>b.onclick=()=>{step=i;edit()})
     $x('#xedit').innerHTML=''
     function action(label,fn){let b=document.createElement('button');b.textContent=label;b.onclick=()=>{fn();edit();send({pattern})};$x('#xedit').append(b)}
     action(s.on?'Пауза':'Вкл',()=>s.on=!s.on)
     action('−',()=>s.note=Math.max(24,s.note-1));action('+',()=>s.note=Math.min(84,s.note+1))
     action(s.accent?'• Акцент':'Акцент',()=>s.accent=!s.accent)
     if(id==='mc')action(s.slide?'↗ Slide':'Slide',()=>s.slide=!s.slide)
   }
   function showTask(){
     let t=lessons[id][task]
     if(!t){$x('#xtask').textContent='Готово. Попробуй повторить патч по памяти.';$x('#xcheck').textContent='Ещё раз';$x('#xfind').hidden=true;return}
     let [key,lo,hi,title]=t,c=m.parts.find(x=>x.id===key)
     $x('#xtask').textContent=(task+1)+'/3 · '+title+'. '+c.name+' от '+fmt(c,lo)+' до '+fmt(c,hi)+'.'
   }
   $x('#xcheck').onclick=()=>{
     if(task===3){task=0;$x('#xfind').hidden=false;$x('#xcheck').textContent='Проверить';showTask();return}
     let [key,lo,hi]=lessons[id][task]
     if(!touched)return UI.toast('Сначала настрой '+m.parts.find(c=>c.id===key).name)
     if(params[key]<lo||params[key]>hi)return UI.toast(params[key]<lo?'Подними значение':'Уменьши значение')
     task++;touched=false;progress().cleared[id]=Math.max(task,progress().cleared[id]||0);persist();showTask()
   }
   $x('#xfind').onclick=()=>{choose(lessons[id][task][0],false);stage?.focus(selected)}
   $x('select').onchange=e=>{let key=m.parts[e.target.value].id;choose(key);if(key.startsWith('pad'))setTimeout(()=>release(key),420)}
   $x('#xlevel').onclick=()=>{pro=!pro;display()}
   $x('#xrange').oninput=e=>change(selected.id,+e.target.value)
   $x('output').ondblclick=()=>change(selected.id,selected.initial)
   $x('#xprep').onclick=()=>{
     let key=selected.id
     if(['arp','span','order','swing'].includes(key)){
       play(false);params.arp=1;sync()
       for(let n of [48,51,55])send({on:n})
       return
     }
     if(['width','pwm'].includes(key)){
       if('pulse' in params){params.pulse=.9;params.saw=0}else params.wave1=1/3
     }
     if(['density','spread'].includes(key)){params.wave1=0;params.density=.8}
     if(['metal','tri'].includes(key)){params.tri=.9;params.saw=0;params.pulse=0;params.sub=0}
     if(['ultra','speed'].includes(key)){params.saw=.9;params.ultra=.7}
     if(['vib','rate','delay'].includes(key))params.vib=.34
     if(['mod','env','track','fa','fd','fs','fr'].includes(key)){params.cut=.26;params.env=.53}
     if(key==='glide'&&id==='mc')pattern[6].slide=true
     if(key==='sync')params.semi1=.8
     if(key==='semi3'||key==='wave3')params.osc3=.75
     if(key==='mix'||key==='cut2'||key==='q2'||key==='mode2'){params.mix=.95;params.cut2=.32}
     if(apc)clips.fill(0)
     sync();edit();play(true);UI.toast('Пример включён. Двигай выбранный регулятор.')
   }
   $x('#xplay').onclick=()=>play(!playing)
   if(id==='mini'){
     const panic=document.createElement('button');panic.textContent='Стоп нот';panic.onclick=()=>play(false);$x('.xtools').append(panic)
   }
   const hold=$x('#xnote')
   hold.onpointerdown=e=>{hold.setPointerCapture(e.pointerId);manualNote(48,true)}
   hold.onlostpointercapture=()=>manualNote(48,false)
   $x('#xzoom').onclick=()=>stage?.focus(selected)
   $x('#xfit').onclick=()=>stage?.focus()
   $x('#xsave').onclick=()=>{bank.slot=structuredClone({params,pattern,clips});persist();UI.toast('Сохранено в A')}
   $x('#xrecall').onclick=()=>{
     if(!bank.slot)return UI.toast('Сначала сохрани патч')
     ;({params,pattern,clips}=structuredClone(bank.slot));sync();edit()
   }
   $x('#xreset').onclick=()=>{play(false);params={...m.defaults};pattern=fresh();clips=[0,0,0,0,-1,-1,-1,-1];touched=false;sync();edit()}
   display();edit();showTask()
   const sound=MichelAudio(id,k=>{
     if(alive&&!apc&&playing){$x('.now')?.classList.remove('now');$x('#xsteps').children[(k+15)%16]?.classList.add('now')}
   })
   try{
     if(!window.THREE)await new Promise((ok,no)=>{let s=document.createElement('script');s.src='js/vendor/three.rig.min.js';s.onload=ok;s.onerror=no;document.head.append(s)})
     if(alive)stage=MichelStage($x('#xstage'),m,{choose,change,release,note:manualNote})
   }catch(e){console.warn(e);if(alive)$x('#xstage').textContent='WebGL недоступен. Выбери регулятор ниже.'}
   try{engine=await sound;if(!alive)return engine.dispose();sync();stage?.highlight(selected);if(playing)play(true)}
   catch(e){if(alive)UI.toast('Не удалось запустить звук')}
 }
 // Keep the explanation at the point of contact on the legacy instruments as well.
 window.MichelExplain=(id,c)=>{
   let text=id==='k2'?c:c&&guide(id)[Object.keys(RigSyn.CTL[id]).indexOf(c.id)]
   if(!text)return
   let panel=document.querySelector('#rig .xguide')
   if(!panel)return
   panel.hidden=false
   panel.querySelector('summary').textContent=c.ru+' • подробнее'
   panel.querySelector('article').innerHTML='<p>'+esc(text.simple)+'</p><p class="xpro">'+esc(text.music||text.pro)+'</p>'+esc(text.tryit)
 }
 const ear=[
   ['Где звук ярче?','cut',.22,.56,'Более высокий срез оставляет больше верхних гармоник. Слушай шорох над основной нотой.'],
   ['Где атака мягче?','a',.01,.38,'Сравни начало. При длинной атаке громкость нарастает постепенно.'],
   ['Где длиннее хвост?','r',.07,.37,'Слушай после отпускания клавиши. Сама нота в обоих примерах одинаковой длины.'],
   ['Где слышно вибрато?','vib',0,.36,'Слушай колебание высоты вокруг одной ноты.'],
   ['Где больше шума?','noise',0,.42,'Шипение не повторяет период основного тона.'],
   ['Где сильнее резонанс?','q',.05,.91,'Слушай узкий свист над басом возле частоты среза.']
 ]
 ACT.xear=()=>{
   const c=A.init(),history=progress().ears
   let source,round=-1,correct,heard,answered
   function stop(){try{source?.stop()}catch{}}
   function next(){
     stop()
     let choices=ear.map((_,i)=>i).filter(i=>i!==round)
     const weight=i=>{let h=history[i]||{right:0,total:0};return (1+h.total-h.right)/(h.total+2)}
     let dice=Math.random()*choices.reduce((a,i)=>a+weight(i),0)
     round=choices.find(i=>(dice-=weight(i))<=0)??choices[0]
     correct=Math.random()<.5?0:1;heard=new Set();answered=false
     let [q,key,lo,hi,why]=ear[round],note=UI.pick([40,43,45,48,52])
     const buffers=[0,1].map(i=>{
       const bank=MichelVoiceBank(c.sampleRate,'mini'),b=c.createBuffer(2,Math.floor(c.sampleRate*1.55),c.sampleRate)
       bank.message({params:{...MX.mini.defaults,cut:.48,env:0,s:.83,q:.1,[key]:i===correct?hi:lo},on:note})
       const n=Math.floor(c.sampleRate*.74),l=b.getChannelData(0),r=b.getChannelData(1)
       bank.draw(l.subarray(0,n),r.subarray(0,n));bank.message({off:note});bank.draw(l.subarray(n),r.subarray(n))
       const gain=Math.min(.055/Math.sqrt(l.reduce((a,x)=>a+x*x,0)/l.length),5)
       for(let j=0;j<l.length;j++){l[j]*=gain;r[j]*=gain}
       return b
     })
     const el=$('#xear')
     el.innerHTML=`<div class="xcap">СЛЕПОЕ СРАВНЕНИЕ   •   ${counts().join(' / ')}</div><h1>${q}</h1><p>Одна нота, один изменённый параметр. Послушай обе версии и выбери ответ.</p>
      <div class="xtools"><button>▶ A</button><button>▶ B</button></div><div class="xtools"><button disabled>Ответ A</button><button disabled>Ответ B</button></div><div id="xwhy" aria-live="polite"></div>`
     const buttons=el.querySelectorAll('button')
     for(let i=0;i<2;i++){
       buttons[i].onclick=()=>{
         stop();source=c.createBufferSource();source.buffer=buffers[i];source.connect(A.out());source.start()
         heard.add(i);buttons[i].classList.add('heard')
         if(heard.size===2&&!answered)buttons[2].disabled=buttons[3].disabled=false
       }
       buttons[i+2].onclick=()=>{
         if(answered||heard.size!==2)return
         answered=true;buttons[2].disabled=buttons[3].disabled=true
         let h=history[round]??={total:0,right:0};h.total++;h.right+=+(correct===i);Store.save()
         $('#xwhy').innerHTML='<div class="xpanel"><b>'+(i===correct?'Верно':'Верный ответ — '+['A','B'][correct])+'</b><p>'+why+'</p><small>'+MX.mini.parts.find(x=>x.id===key).name+' · '+(correct?[hi,lo]:[lo,hi]).map(v=>Math.round(v*100)+'%').join(' / ')+'</small></div><button class="xbar">Следующая пара →</button>'
         $('#xwhy button').onclick=next
       }
     }
   }
   UI.push(()=>'<section class="mx" id="xear"></section>')
   const hide=()=>{if(document.hidden)stop()}
   document.addEventListener('visibilitychange',hide)
   UI.cleanup=()=>{stop();document.removeEventListener('visibilitychange',hide)}
   next()
 }
})()
