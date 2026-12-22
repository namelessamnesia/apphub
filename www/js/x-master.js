// Stereo, 48 kHz, ITU-R BS.1770-5 Annex 1. Sample peaks are not true peaks.
function mxMeter(L,R){
 const block=19200,hop=4800
 if(L.length!==R.length||L.length<block)throw Error('Нужно не менее 400 мс стереосигнала')
 function biquad(b0,b1,b2,a1,a2){
   let a=0,b=0
   return x=>{const y=b0*x+a;a=b1*x-a1*y+b;b=b2*x-a2*y;return y}
 }
 function filter(){
   let shelf=biquad(1.53512485958697,-2.69169618940638,1.19839281085285,-1.69065929318241,.73248077421585)
   let high=biquad(1,-2,1,-1.99004745483398,.99007225036621)
   return x=>high(shelf(x))
 }
 let fl=filter(),fr=filter(),sum=0,ll=0,rr=0,lr=0,peak=0
 const energies=[],ring=new Float64Array(block),db=x=>10*Math.log10(x)
 for(let i=0;i<L.length;i++){
   const l=L[i],r=R[i],k=i%block
   peak=Math.max(peak,Math.abs(l),Math.abs(r));ll+=l*l;rr+=r*r;lr+=l*r
   const energy=fl(l)**2+fr(r)**2
   sum+=energy-ring[k];ring[k]=energy
   if(i>=block-1&&(i+1)%hop===0)energies.push(sum/block)
 }
 const mean=xs=>xs.length?xs.reduce((a,x)=>a+x,0)/xs.length:0
 const passed=energies.filter(x=>db(x)-.691>-70)
 const threshold=mean(passed)*.1
 const loud=db(mean(passed.filter(x=>x>threshold)))-.691
 const rms=db((ll+rr)/(2*L.length)),pk=db(peak*peak)
 return {pk,rms,loud,crest:peak?pk-rms:0,corr:ll*rr?lr/Math.sqrt(ll*rr):0,mono:ll+rr?db(Math.max(0,.5+lr/(ll+rr))):0}
}
// Peak-linked feed-forward compressor and M/S processing. Inputs remain unchanged.
function mxProcess([L,R],p){
 let l=new Float32Array(L.length),r=new Float32Array(L.length),reduction=0,maxGR=0
 const attack=Math.exp(-1/(48*p.attack)),release=Math.exp(-1/(48*p.release))
 const amp=10**(p.gain/20),ceiling=10**(p.ceiling/20)
 const w=p.width/100
 // Peaking EQ in both channels, independent state.
 const angle=2*Math.PI*p.hz/48000,alpha=Math.sin(angle)/(2*p.q),A=10**(p.eq/40),a0=1+alpha/A
 const b0=(1+alpha*A)/a0,b1=-2*Math.cos(angle)/a0,b2=(1-alpha*A)/a0,a2=(1-alpha/A)/a0
 function equalizer(){let s=0,t=0;return x=>{let y=b0*x+s;s=b1*(x-y)+t;t=b2*x-a2*y;return y}}
 let eqL=equalizer(),eqR=equalizer(),hits=0
 for(let i=0;i<L.length;i++){
   const x=eqL(L[i]),y=eqR(R[i]),mid=(x+y)/2,side=w*(x-y)/2
   const a=mid+side,b=mid-side
   const level=20*Math.log10(Math.max(1e-10,Math.abs(a),Math.abs(b)))
   const target=Math.max(0,level-p.threshold)*(1-1/p.ratio)
   let coeff=target>reduction?attack:release
   reduction=coeff*reduction+(1-coeff)*target
   maxGR=Math.max(maxGR,reduction)
   let g=amp*10**(-reduction/20)
   if(Math.max(Math.abs(a),Math.abs(b))*g>ceiling)hits++
   l[i]=Math.min(ceiling,Math.max(-ceiling,a*g));r[i]=Math.min(ceiling,Math.max(-ceiling,b*g))
 }
 return {channels:[l,r],maxGR,hits}
}
function mxBeat(){
 const l=new Float32Array(48000*4),r=new Float32Array(l.length)
 let seed=7
 for(let i=0;i<l.length;i++){
   const t=i/48000,k=t%.5,h=t%.125
   let kick=.78*Math.sin(2*Math.PI*(52*k+2.8*(1-Math.exp(-45*k))))*Math.exp(-12*k)
   let pitch=[55,65.406,82.407,73.416][Math.floor(t)%4]
   let bass=.29*Math.tanh(3*Math.sin(2*Math.PI*t*pitch))*(1-Math.exp(-16*k))*(1-.55*h/.125)
   seed=(seed*16807)%2147483647
   const hat=(seed/2147483647-.5)*Math.exp(-73*h)*(k>=.25?.55:.23)
   const pad=.1*Math.sin(2*Math.PI*4*pitch*t)+.05*Math.sin(2*Math.PI*6*pitch*t)
   l[i]=.83*(kick+bass+hat+pad);r[i]=.83*(kick+bass+hat*.42-pad*.83)
 }
 return [l,r]
}
;(()=>{
 const controls=[
 ['hz','Частота',40,12000,10,240,'Гц','Найди область, которая мешает. Сначала подними EQ, проведи по спектру, затем верни усиление к нулю.','Центр параметрического полосового эквалайзера. При 0 дБ частота и Q не меняют сигнал.'],
 ['eq','EQ',-12,12,.5,0,'дБ','Ослабь гул или подчеркни щелчок. Сравни в полном миксе.','Пиковый IIR-фильтр второго порядка. Регулирует амплитуду вокруг выбранной частоты в обоих каналах.'],
 ['q','Ширина • Q',.3,9,.1,1,'','Чем выше число, тем уже область коррекции. При EQ = 0 эффекта нет.','Добротность задаёт ширину полосы. Узкий подъём может давать заметное послезвучие.'],
 ['threshold','Порог',-42,0,1,-15,'дБFS','Опускай, пока громкие удары не начнут отступать. При Ratio 1:1 компрессии нет.','Пиковый детектор выбирает больший модуль из L и R. Оба канала получают одинаковое ослабление.'],
 ['ratio','Ratio',1,12,.5,3,':1','Насколько сильно удерживать пики над порогом. Начни с 2:1.','При 4:1 превышение на 8 дБ после установления даёт 2 дБ на выходе. Колено жёсткое.'],
 ['attack','Атака',.5,80,.5,18,'мс','Короткая атака придавит щелчок бочки. Увеличь время, чтобы пропустить начало удара.','Постоянная времени нарастания подавления в дБ. За одну постоянную проходит около 63% изменения.'],
 ['release','Возврат',10,700,5,130,'мс','Слушай бас после удара. Слишком долгий возврат удержит следующую ноту в глубине.','Постоянная времени восстановления усиления. Сравни с длительностью восьмой при 120 BPM, то есть 250 мс.'],
 ['width','Стерео',0,200,1,100,'%','Ноль сводит оба канала к середине. Проверь, что осталось от широкого слоя.','M=(L+R)/2, S=(L−R)/2. Усиливается только S, затем каналы собираются обратно.'],
 ['gain','Gain',-16,16,.5,0,'дБ','Верни громкость после компрессии. Следи за числом срезанных пиков.','Постоянное усиление перед жёстким клиппером. Оно не меняет работу детектора.'],
 ['ceiling','Клиппер',-12,0,.1,-1,'дБFS','Срезает выступающие вершины. Слишком низкий потолок добавляет треск.','Мгновенное ограничение отсчётов без передискретизации. Межсемпловые пики могут быть выше.']
 ]
 const defaults=()=>Object.fromEntries(controls.map(([id,,,,v])=>[id,v]))
 const stages=[
 ['Сохрани удар','Установи Ratio не ниже 2:1 и добейся ослабления от 2 до 4 дБ без срезанных пиков. Переключай A и B, слушая атаку бочки.',(p,o)=>p.ratio>=2&&o.maxGR>=2&&o.maxGR<=4&&!o.hits],
 ['Моносовместимость','Сведи обработанную версию в моно регулятором «Стерео». Проверь, что корреляция приблизилась к +1. Почему синт стал тише?',(p,o,b)=>!p.width&&b.corr>.999],
 ['Контроль мастера','Верни ширину к 100%. Установи пик B между −3 и −1 дБFS и сохрани разницу громкости A и B не более 1 LU без клиппинга.',(p,o,b,a)=>p.width===100&&b.pk>=-3&&b.pk<=-1&&!o.hits&&Math.abs(a.loud-b.loud)<=1]
 ]
 const q=s=>document.querySelector('#xmaster '+s)
 const num=x=>Number.isFinite(x)?x.toFixed(2):'−∞'
 UI.ACT.xmaster=()=>{
   const ctx=A.init()
   let p=defaults(),source=mxBeat(),a=mxMeter(...source),b,out,task=0,active=-1,match=true,closed=false,job=0,timer,heard=new Set()
   let nodes=[],gains=[]
   UI.push(()=>`<section id="xmaster" class="mx"><h1>Мастеринг</h1>
    <p>Сравни A (исходник) и B (обработка). Для начала оставь встроенный бит. После изменения настройки версия B пересчитывается.</p>
    <details><summary>Загрузить свой микс</summary><p>Локально, до 24 МБ. Анализ первых 12 секунд. Стерео или моно с дублированием канала, 48 кГц.</p><input type="file" accept="audio/*"><div id="filename">Бит Michel • 120 BPM</div></details>
    <div class="xmonitor"><div class="xtools"><button id="xa">▶ A</button><button id="xb">▶ B</button><button id="xs">■ Стоп</button></div><button id="xmatch">Сравнение при равной громкости ✓</button>
    <canvas width="640" height="94"></canvas><div id="xmstat"></div></div>
    <div class="xpanel"><small>ПРОВЕРКА НА ПРАКТИКЕ</small><p id="xmgoal"></p><button class="xpill" id="xmcheck">Проверить</button></div>
    <select aria-label="Параметр обработки">${controls.map((c,i)=>'<option value="'+i+'">'+c[1]+'</option>').join('')}</select>
    <div id="xmcontrols"></div><button class="xbar" id="xmreset">Сброс обработки</button>
    <details><summary>Как читать измерения</summary><p>LUFS-I оценивает громкость фрагмента с частотным взвешиванием и отсечением тихих блоков. Изменение на 1 LU соответствует изменению усиления на 1 дБ при неизменном наборе блоков. Универсальной цели для музыки нет.</p><p>Peak — максимальный отсчёт. RMS — среднеквадратический уровень по обоим каналам. Crest — разница пика и RMS в дБ. GR — максимальное ослабление компрессором. Срезы считаются по стереокадрам.</p><p>Корреляция около +1 означает похожую форму каналов. Отрицательная корреляция указывает на риск потери энергии в моно. Δ Mono показывает изменение RMS при полусумме.</p><p>Показания относятся к буферам до выравнивания и общего выхода. Это учебный расчёт по ITU-R BS.1770-5, без измерителя True Peak.</p></details></section>`)
   function stop(){nodes.forEach(n=>{n.stop();n.disconnect()});gains.forEach(g=>g.disconnect());nodes=[];gains=[];active=-1}
   function listen(i){
     if(!nodes.length){
       const t=ctx.currentTime+.05
       for(let data of [source,out.channels]){
         let n=ctx.createBufferSource(),g=ctx.createGain()
         n.buffer=ctx.createBuffer(2,data[0].length,48000);data.forEach((x,j)=>n.buffer.copyToChannel(x,j))
         n.loop=true;g.gain.value=0;n.connect(g).connect(A.out());n.start(t);nodes.push(n);gains.push(g)
       }
     }
     active=i;heard.add(i)
     let ref=Math.min(a.loud,b.loud)
     gains.forEach((g,j)=>{
       const level=[a,b][j].loud
       g.gain.setTargetAtTime(i===j?.55*(match&&Number.isFinite(ref)?10**((ref-level)/20):1):0,ctx.currentTime,.008)
     })
     mark()
   }
   function mark(){['#xa','#xb'].forEach((s,j)=>q(s).classList.toggle('heard',active===j))}
   function calc(){
     clearTimeout(timer);let prev=active;stop()
     out=mxProcess(source,p);b=mxMeter(...out.channels)
     q('#xmstat').innerHTML='<div>Метрика</div><b>A</b><b>B</b>'+[['loud','LUFS-I'],['pk','Peak dBFS'],['rms','RMS dBFS'],['crest','Crest dB'],['corr','Корреляция'],['mono','Δ Mono dB']].map(([k,label])=>'<div>'+label+'</div><div>'+num(a[k])+'</div><div>'+num(b[k])+'</div>').join('')+'<div>GR / срезы</div><b>'+num(out.maxGR)+' дБ</b><b>'+out.hits+'</b>'
     const g=q('canvas').getContext('2d')
     g.clearRect(0,0,640,94)
     ;[source,out.channels].forEach(([L,R],j)=>{
       g.fillStyle=j?'#b7fc44':'#afa0fa'
       for(let x=0;x<640;x++){
         let max=0
         for(let n=Math.floor(x*L.length/640);n<(x+1)*L.length/640;n++)max=Math.max(max,Math.abs(L[n]),Math.abs(R[n]))
         g.fillRect(x,23+48*j-22*max,1,Math.max(1,44*max))
       }
     })
     if(prev>=0)listen(prev);else mark()
   }
   function draw(){
     const [id,label,min,max,step,,unit,simple,pro]=controls[+q('select').value]
     q('#xmcontrols').innerHTML=`<div class="xrow"><b>${label}</b><output>${p[id]} ${unit}</output></div><input aria-label="${label}" type="range" min="${min}" max="${max}" step="${step}" value="${p[id]}"><p>${simple}</p><details><summary>Техника</summary><p>${pro}</p></details>`
     q('input[type=range]').oninput=e=>{p[id]=+e.target.value;q('output').textContent=p[id]+' '+unit;clearTimeout(timer);timer=setTimeout(calc,90)}
   }
   q('select').onchange=draw
   q('#xmreset').onclick=()=>{p=defaults();draw();calc()}
   q('#xa').onclick=()=>listen(0);q('#xb').onclick=()=>listen(1);q('#xs').onclick=()=>{stop();mark()}
   q('#xmatch').onclick=e=>{match=!match;e.target.textContent=match?'Сравнение при равной громкости ✓':'Выравнивание выключено';if(active>=0)listen(active)}
   function goal(){q('#xmgoal').textContent=stages[task].slice(0,2).join('. ')}
   q('#xmcheck').onclick=()=>{
     calc()
     if(heard.size<2)return UI.toast('Сначала сравни A и B')
     if(!stages[task][2](p,out,b,a))return UI.toast(['Проверь Ratio, порог и GR','Поставь ширину в 0%','Проверь Gain, ширину и срезы'][task])
     Store.S.mxMasters??={};Store.S.mxMasters[task]=true;Store.save()
     UI.toast(task===2?'Все три проверки пройдены':'Зачтено');task=(task+1)%3;heard.clear();goal()
   }
   q('input[type=file]').onchange=async e=>{
     const file=e.target.files[0];if(!file)return
     let token=++job
     try{
       if(file.size>24*1024**2)throw Error('Выбери файл до 24 МБ')
       const offline=new OfflineAudioContext(2,48000,48000)
       const buf=await offline.decodeAudioData(await file.arrayBuffer())
       if(closed||job!==token)return
       if(buf.numberOfChannels>2)throw Error('Выбери моно или стерео')
       let data=[0,Math.min(1,buf.numberOfChannels-1)].map(c=>buf.getChannelData(c).slice(0,576000))
       let measured=mxMeter(...data)
       if(!Number.isFinite(measured.loud))throw Error('Начало слишком тихое для измерения')
       source=data;a=measured;heard.clear();stop();q('#filename').textContent=file.name;calc()
     }catch(err){if(!closed)UI.toast(err.message)}
   }
   function hide(){if(document.hidden){stop();mark()}}
   document.addEventListener('visibilitychange',hide)
   UI.cleanup=()=>{closed=true;clearTimeout(timer);stop();document.removeEventListener('visibilitychange',hide)}
   goal();draw();calc()
 }
})()
