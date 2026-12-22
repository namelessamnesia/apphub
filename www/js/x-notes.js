;(()=>{
 const {ACT,$,esc}=UI
 const spell=['C','D','E','F','G','A','B'],naturals=[0,2,4,5,7,9,11]
 const clefs={g:'Скрипичный · G4 на 2-й линии',f:'Басовый · F3 на 4-й',alto:'Альтовый · C4 на 3-й',tenor:'Теноровый · C4 на 4-й'}
 const chords={'Нота':[0],'Мажор':[0,4,7],'Минор':[0,3,7],'Уменьшённый':[0,3,6],'Увеличенный':[0,4,8],'sus2':[0,2,7],'sus4':[0,5,7],'Доминантсептаккорд':[0,4,7,10],'maj7':[0,4,7,11],'m7':[0,3,7,10],'m7♭5':[0,3,6,10]}
 const symbols=n=>n.replace('#','♯').replace('b','♭')
 const ru=n=>NT.RUN[n[0]]+(n.includes('#')?' диез':n.includes('b')?' бемоль':'')
 const asNote=(m,flat=false)=>(flat?'C Db D Eb E F Gb G Ab A Bb B'.split(' ')[m%12]:A.mname(m).slice(0,-1))+(Math.floor(m/12)-1)
 function build(name,kind,inversion){
   const base=A.n2m(name),letter=spell.indexOf(name[0]),oct=Number(name.at(-1))
   let result=chords[kind].map((d,j)=>{
     let i=letter+(j===1&&kind==='sus2'?1:j===1&&kind==='sus4'?3:j*2)
     let o=oct+Math.floor(i/7)+(j<inversion?1:0),l=spell[i%7],m=base+d+(j<inversion?12:0)
     let shift=m-A.n2m(l+o)
     return {m,n:Math.abs(shift)>1?asNote(m):l+(shift===1?'#':shift===-1?'b':'')+o}
   })
   return result.sort((a,b)=>a.m-b.m)
 }
 window.XChord=build
 ACT.xnotes=()=>{
   const options=(arr,val)=>arr.map(v=>'<option '+(v===val?'selected':'')+'>'+v+'</option>').join('')
   UI.push(()=>`<section class="mx" id="xnotes"><h1>Нота → аккорд</h1><p>Выбери букву, октаву и ключ. Ключ меняет положение ноты на бумаге. Высота остаётся прежней.</p>
   <div class="xrow"><select aria-label="Нота">${options('C C# Db D D# Eb E F F# Gb G G# Ab A A# Bb B'.split(' '),'A')}</select><select aria-label="Октава">${options([1,2,3,4,5,6],4)}</select><select aria-label="Аккорд">${options(Object.keys(chords))}</select></div>
   <div class="xrow"><select aria-label="Ключ">${options(Object.values(clefs))}</select><select aria-label="Обращение"></select></div>
   <div id="xstaff"></div>
   <details><summary>Почему A4 и B♭4 рядом?</summary><p>C D E F G A B — до ре ми фа соль ля си. Октава меняется от B к C. A4 — ля первой октавы, 440 Гц, MIDI 69. B♭4 — си-бемоль, 466,16 Гц, MIDI 70. В равномерном строе A♯4 звучит так же. Название зависит от роли в гамме.</p><p>♯ повышает на полутон, ♭ понижает, ♮ отменяет знак. Между ми и фа, си и до всего один полутон. В немецкой системе H обозначает си, B — си-бемоль. Здесь принята международная запись.</p><p class="xpro">f = 440 × 2^((MIDI − 69) / 12). Нумерация октав в программах различается. Если FL показывает среднее до как C5, то A4 в Michel будет A5 в Piano roll. Сверяй MIDI-номер и реальную настройку синта.</p></details>
   <details><summary>Ключи, длительности и паузы</summary><p>Считай линии снизу. Скрипичный ключ выделяет соль, басовый — фа. Середина ключа до указывает на C4. В альтовом это третья линия, в теноровом четвёртая. Ударный ключ обозначает инструменты по позициям.</p>
   ${NT.fig({time:[4,4],bpm:85,staves:[{clef:'g',items:NT.mel('C4:h D4:q R:q | E4:e F4:e G4:q A4:q Bb4:q ||')}]},{play:true})}
   <p>В первом такте половинная занимает два удара, четверть один, пауза ещё один. Во втором две восьмые делят первый удар. Точка добавляет половину исходной длительности. Лига между одинаковыми нотами объединяет их длительности.</p></details>
   <details><summary>Как собрать аккорд</summary><p>Считай полутоны от корня. Мажор даёт 0, 4, 7, минор — 0, 3, 7. Понижение средней ноты C–E–G на полутон даёт C–E♭–G. В первом обращении нижняя нота уходит вверх на октаву. В sus2 или sus4 терция заменена секундой или квартой.</p><p>В K‑2 сыграй голоса по очереди и запиши на отдельные дорожки. Для блока из трёх нот сразу открой JUNO‑106. В редких аккордах с двойными знаками здесь используется упрощённая энгармоническая запись.</p></details>
   <div class="xtools"><button data-a="unit" data-v="uNt">Курс с нуля</button><button data-a="nt">Чтение с листа</button><button data-a="xquiz">Четыре ключа</button></div></section>`)
   const [n,o,k,c,inv]=$('#xnotes').querySelectorAll('select')
   function draw(){
     const old=inv.selectedIndex
     inv.innerHTML=options(['Осн.','I обр.','II обр.','III обр.'].slice(0,chords[k.value].length))
     inv.selectedIndex=old>=0&&old<inv.length?old:0
     const a=build(n.value+o.value,k.value,inv.selectedIndex),clef=Object.keys(clefs)[c.selectedIndex]
     const hl=Object.fromEntries(a.map(({m})=>[A.mname(m),'ok']))
     const lo='C'+(Math.floor(a[0].m/12)-1),hi='B'+(Math.floor(a.at(-1).m/12)-1)
     const keys=a.map(x=>x.n)
     const seq=a.length===1?keys:[keys.join('+')+':h','R:q',...keys]
     NT.stop()
     $('#xstaff').innerHTML=NT.fig({bpm:92,staves:[{clef,items:NT.mel(seq.join(' '))}]},{play:true})+NT.pfig({lo,hi,hl,wk:28})+
       a.map(({m,n})=>'<div class="xrow"><b>'+symbols(n)+' · '+ru(n)+'</b><span>MIDI '+m+' · '+A.mtof(m).toFixed(2)+' Гц</span></div>').join('')+
       '<p>FL при C5 = 60 · '+a.map(({n})=>symbols(n.slice(0,-1))+(+n.at(-1)+1)).join(' / ')+'</p>'
   }
   for(let select of [n,o,k,c,inv])select.onchange=draw
   draw()
 }
 ACT.xquiz=()=>{
   UI.push(()=>'<section class="mx" id="xquiz"></section>')
   function next(){
     const clef=UI.pick(Object.keys(clefs)),pos=Math.floor(Math.random()*11)-1+NT.BOT[clef]
     const n=spell[pos%7]+UI.pick(['','','b','#'])+Math.floor(pos/7),m=A.n2m(n)
     let variants=UI.shuffle([n,asNote(m+2),asNote(m-1),asNote(m+12)])
     $('#xquiz').innerHTML='<small>'+clefs[clef]+'</small><h2>Какая это нота?</h2>'+NT.fig({staves:[{clef,items:NT.mel(n)}]},{play:true})+variants.map(v=>'<button class="xbar" data-answer="'+v+'">'+symbols(v)+' • '+ru(v)+'</button>').join('')+'<div id="xanswer"></div>'
     let buttons=$('#xquiz').querySelectorAll('[data-answer]')
     buttons.forEach(btn=>btn.onclick=()=>{
       buttons.forEach(x=>x.disabled=true)
       const ok=btn.dataset.answer===n
       let stat=Store.S.xclefs??={};let record=stat[clef]??=[0,0];record[0]+=+ok;record[1]++;Store.save()
       $('#xanswer').innerHTML='<p>'+(ok?'Верно. ':'Проверь ключ и знак. ')+symbols(n)+' · '+A.mtof(m).toFixed(2)+' Гц. По этому ключу '+record.join(' / ')+'</p><button class="xpill">Дальше →</button>'
       $('#xanswer button').onclick=next
     })
   }
   next()
 }
})()
