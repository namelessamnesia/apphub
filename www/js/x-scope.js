// Tap the existing stereo output (Web Audio's analyser downmixes to mono).
window.MichelScope=host=>{
 const a=A.analyser()
 if(!a||!host)return ()=>{}
 const old=a.smoothingTimeConstant
 a.smoothingTimeConstant=.42
 host.innerHTML='<div class="xtools"><button>Волна</button><button>Спектр</button><button>Сонограмма</button></div><canvas width="720" height="252"></canvas><small></small><details><summary>Что здесь видно?</summary><p>Волна показывает, как меняется сигнал за несколько миллисекунд. Подними ноту на октаву и посчитай повторения. На том же отрезке их станет вдвое больше.</p><p>Спектр показывает энергию частот прямо сейчас. Левый край — бас. Подними резонанс и передвигай срез, следя за движущимся пиком. На оси частот каждая октава занимает одинаковое место.</p><p>Сонограмма накапливает спектр во времени. Верх — высокие частоты, справа поступают новые данные. Горизонтальная линия — устойчивый тон, вертикальная вспышка — краткая широкополосная атака. Шкала цвета от −90 до −10 дБ относительно полной шкалы анализатора.</p><p class="xpro">Здесь показан моносигнал общего выхода после защиты от перегрузки. FFT 2048. Низкие ноты в соседних полутонах могут сливаться. Ярчайший пик не всегда основной тон. Скорость прокрутки зависит от частоты отрисовки.</p></details>'
 const cv=host.querySelector('canvas'),g=cv.getContext('2d'),buttons=host.querySelectorAll('button')
 const samples=new Float32Array(a.fftSize),bins=new Float32Array(a.frequencyBinCount)
 let mode=1,raf=0,last=-1000
 const step=A.ctx().sampleRate/a.fftSize,coord=f=>Math.log(f/30)/Math.log(16000/30)
 function set(i){mode=i;buttons.forEach((b,j)=>b.classList.toggle('heard',i===j));g.fillStyle='#101112';g.fillRect(0,0,720,252)}
 buttons.forEach((b,i)=>b.onclick=()=>set(i))
 set(1)
 function tick(now){
   raf=requestAnimationFrame(tick)
   if(now-last<48||document.hidden)return
   last=now
   if(mode===2)g.drawImage(cv,-4,0)
   else{g.fillStyle='#101112';g.fillRect(0,0,720,252)}
   g.font='20px sans-serif';g.lineWidth=2
   const cap=host.querySelector('small')
   if(!mode){
     a.getFloatTimeDomainData(samples)
     g.fillStyle='#33363a';g.fillRect(0,125,720,2)
     let start=0
     while(start<750&&(samples[start]>0||samples[start+1]<=0))start++
     g.beginPath();g.strokeStyle='#b7fc44'
     for(let j=0;j<1024;j++)g.lineTo(j*720/1024,126-120*samples[start+j])
     g.stroke();cap.textContent='Окно '+(1024000/A.ctx().sampleRate).toFixed(1)+' мс · амплитуда ±1'
     return
   }
   a.getFloatFrequencyData(bins)
   let peak=1
   for(let j=2;j<bins.length;j++)if(bins[j]>bins[peak])peak=j
   cap.textContent='Шаг FFT '+step.toFixed(1)+' Гц · '+(bins[peak]<-90?'пауза':'пик ≈ '+Math.round(step*peak)+' Гц')
   if(mode===1){
     g.fillStyle='#777b86'
     for(let f of [50,100,200,500,1000,2000,5000,10000]){
       let x=coord(f)*720;g.fillRect(x,0,1,216);g.fillText(f>=1000?f/1000+'k':f,x-13,243)
     }
     g.beginPath();g.strokeStyle='#b7fc44'
     for(let j=1;j<bins.length;j++)g.lineTo(coord(j*step)*720,218-215*Math.min(1,Math.max(0,(bins[j]+90)/90)))
     g.stroke()
   }else{
     for(let y=0;y<252;y++){
       const hz=30*(16000/30)**(1-y/252),v=Math.min(1,Math.max(0,(bins[Math.round(hz/step)]+90)/80))
       g.fillStyle='hsl('+(268-210*v)+' 86% '+(7+60*v)+'%)';g.fillRect(716,y,4,1)
     }
     g.fillStyle='white';for(let f of [50,200,1000,5000])g.fillText(f+' Гц',6,(1-coord(f))*252)
   }
 }
 raf=requestAnimationFrame(tick)
 return ()=>{cancelAnimationFrame(raf);a.smoothingTimeConstant=old}
}
