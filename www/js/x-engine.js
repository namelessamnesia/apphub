// Pure stereo renderer, no DOM, shared by the audio thread and offline tests.
function MichelVoiceBank(sr,id){
 const apc=id==='apc',mc=id==='mc',poly=['virus','max','apc'].includes(id)
 let p={},voices=[],last=0,clock=0,index=0,pattern=[],clips=[],running=false
 const tau=2*Math.PI, sin=t=>Math.sin(t*tau),fract=t=>t-Math.floor(t)
 let arpNotes=[],held=[],arpClock=0,arpIndex=0
 function arpeggiate(){
   const notes=[]
   for(let i=0;i<=Math.round(p.span*3);i++)for(let n of arpNotes)notes.push(n+12*i)
   notes.sort((a,b)=>a-b)
   const mode=Math.round(3*p.order)
   if(mode===1)notes.reverse()
   if(mode===2)notes.push(...notes.slice().reverse())
   const note=notes[mode===3?Math.floor(Math.random()*notes.length):arpIndex%notes.length]
   const dur=sr*15/Math.round(40+260*p.bpm)*(1+(arpIndex%2?-1:1)*.4*p.swing)
   start(note,1,false,-1,dur*.67);arpClock+=dur;arpIndex++
 }
 function start(note,velocity=1,slide=false,ch=-1,length=0){
   if(!poly)voices.length=0
   const target=440*Math.pow(2,(note-69)/12)
   const glide=(!mc||slide)?Math.round(sr*2*(p.glide||0)**2):0
   voices.push({note,velocity,ch,length,target,phases:new Float64Array(8),from:glide&&last?last:target,glide,t:0,off:-1,x:0,y:0,z:0,f:[0,0],g:[0,0],fb:0})
   if(voices.length>24)voices.shift()
   last=target
 }
 function message(e){
   if(e.params){
     if(e.params.arp!==p.arp){arpNotes=[];held=[];arpClock=arpIndex=0;voices=[]}
     p=e.params
   }
   if(e.pattern)pattern=e.pattern
   if(e.clips){for(let v of voices)if(v.ch>=0&&clips[v.ch]!==e.clips[v.ch]&&v.off<0)v.off=v.t;clips=e.clips}
   if(e.play!==undefined){running=e.play;index=clock=0;voices=[];last=0;held=[];arpNotes=[];arpIndex=arpClock=0}
   if(p.arp){
     if(e.on!=null){
       if(!held.length){arpNotes=[];arpIndex=arpClock=0}
       if(!held.includes(e.on))held.push(e.on)
       if(!arpNotes.includes(e.on))arpNotes.push(e.on)
     }
     if(e.off!=null){held=held.filter(n=>n!==e.off);if(p.arp<1)arpNotes=held.slice()}
     return
   }
   if(e.on!=null)start(e.on)
   if(e.off!=null)for(let v of voices)if(v.note===e.off&&v.off<0)v.off=v.t
 }
 function sequence(){
   const step=sr*15/Math.round(40+260*(p.bpm??.31))
   if(apc){
     clips.forEach((r,ch)=>{
       if(r<0||((index+ch*3)%[4,8,2,4,6,8,3,4][ch])!==0)return
       let delta=[0,3,7,10,12][(r+Math.floor(index/4)+ch)%5]
       start([36,43,60,48,55,67,72,79][ch]+delta,.36,false,ch,step*(.6+r*.32))
     })
   }else{
     let s=pattern[index]
     if(s?.on)start(s.note,s.accent?1+(p.acc??.5)*.62:.84,s.slide,-1,step*.84)
   }
   index=(index+1)%16
   clock+=step
 }
 function contour(t,off,a,d,s,r){
   const attack=.002+a*a*1.5,decay=.002+d*d*5
   const age=(off<0?t:off)/sr
   let level=age<attack?age/attack:s+(1-s)*Math.max(0,1-(age-attack)/decay)
   return off<0?level:level*Math.max(0,1-(t-off)/sr/(.004+r*r*5))
 }
 // Trapezoidal state-variable filter.
 function filter(state,x,fc,q,mode){
   const g=Math.tan(Math.PI*Math.max(15,Math.min(sr*.43,fc))/sr),k=2-1.91*q
   const b=(state[0]+g*(x-state[1]))/(1+g*(g+k)),l=state[1]+g*b
   state[0]=2*b-state[0];state[1]=2*l-state[1]
   const h=x-k*b-l
   const n=Math.round((mode||0)*3);return n===0?l:n===1?b:n===2?h:h+l
 }
 function wave(t,w,pw){
   const n=Math.round(w*3)
   return n===0?2*t-1:n===1?(t<pw?1:-1):n===2?1-4*Math.abs(t-.5):sin(t)
 }
 function draw(left,right){
   const mult=2**((Math.round((p.oct??.5)*4)-2)+(Math.round((p.range??.5)*2)-1)+(((p.tune??.5)-.5)*2+((p.bend??.5)-.5)*4)/12)
   const ratio=i=>2**(Math.round(((p['semi'+i]??.5)-.5)*24)/12)
   const r1=ratio(1),r2=ratio(2)*2**(((p.det??.5)-.5)/12),r3=ratio(3)
   for(let i=0;i<left.length;i++){
     if(running&&clock--<=0)sequence()
     if(arpNotes.length&&arpClock--<=0)arpeggiate()
     let l=0,r=0
     for(let j=voices.length-1;j>=0;j--){
       let v=voices[j],t=v.t++/sr
       if(v.length&&v.t>=v.length&&v.off<0)v.off=v.t
       let amp=contour(v.t,v.off,p.a,p.d,p.s,p.r)
       let fe=p.fa==null?amp:contour(v.t,v.off,p.fa,p.fd,p.fs,p.fr)
       if(p.gate>.5)amp=v.off<0?1:Math.max(0,1-(v.t-v.off)/(.006*sr))
       if(amp===0&&v.off>=0){voices.splice(j,1);continue}
       const lf=sin(t*.1*300**(p.rate??.55))*Math.min(1,t/((p.delay||0)+.001))
       let freq=(v.glide&&v.t<v.glide?v.from*(v.target/v.from)**(v.t/v.glide):v.target)*mult*2**(lf*((p.vib||0)*.16+(p.wheel||0)*.04))
       v.z=fract(v.z+freq*r3/sr)
       let modFreq=freq*(1+(p.fm3||0)*.93*(p.fm3?wave(v.z,p.wave3,.5):0))
       v.x=fract(v.x+modFreq*r1/sr/2)
       const y=v.y+modFreq*r2/sr
       if(p.sync&&y>=1)v.x=0
       v.y=fract(y)
       const x=fract(2*v.x),pw=.5-.46*(p.width??.1)*(p.pwm===0?fe:p.pwm===1?(1+lf)/2:1)
       let sample=0
       if(p.wave1!=null){
         let b=wave(v.y,p.wave2,pw),a=wave(fract(x+(p.fm||0)*b),p.wave1,pw)
         if(p.density&&p.wave1===0){
           for(let h=0;h<8;h++){
             let amt=Math.max(0,Math.min(1,p.density*8-h))
             v.phases[h]=fract(v.phases[h]+freq*r1/sr*2**((h%2?1:-1)*(1+(h>>1))*p.spread/120))
             a+=amt*(2*v.phases[h]-1)
           }
           a/=Math.sqrt(1+p.density*8)
         }
         sample=a*(p.osc1??1-p.bal)+b*(p.osc2??p.bal)+wave(v.z,p.wave3,pw)*p.osc3+a*b*p.ring+b*wave(v.z,p.wave3,pw)*(p.ring23||0)
       }else{
         let tri=wave(x,2/3,pw)
         sample=2*(x-.5)*(p.saw??.68)+(x<pw?1:-1)*(p.pulse??.16)
         if(p.ultra)sample+=p.saw*p.ultra*(fract(x+.15*sin(t*(.1+8*p.speed)))+fract(x+.13*sin(t*1.27))-1)
         if(p.tri)sample+=p.tri*(p.metal?Math.asin(Math.sin(tri*Math.PI*(.5+4*p.metal)))*2/Math.PI:tri)
       }
       sample+=(v.x<.5?1:-1)*(p.sub||0)+(Math.random()*2-1)*(p.noise||0)
       sample=Math.tanh(sample*(1+5*(p.drive||0))+v.fb*(p.brute||0)*1.6)
       const oct=fe*p.env*4+lf*(p.mod||0)*3+(p.track||0)*(v.note-48)/12+Math.max(0,v.velocity-1)
       let out=filter(v.f,sample,25*720**p.cut*2**oct,p.q,p.mode)
       if(p.cut2!=null)out+=(filter(v.g,out,25*720**p.cut2,p.q2,p.mode2)-out)*p.mix
       v.fb=out*amp
       let gain=.23*p.vol*v.velocity*amp,pan=.5
       if(v.ch>=0){
         pan=p['pan'+(v.ch+1)]
         gain*=p['ch'+(v.ch+1)]*(v.ch<4?Math.cos(p.cross*Math.PI/2):Math.sin(p.cross*Math.PI/2))
       }
       l+=out*gain*Math.sqrt(1-pan);r+=out*gain*Math.sqrt(pan)
     }
     left[i]=Math.tanh(l);right[i]=Math.tanh(r)
   }
   return index
 }
 return {message,draw}
}
window.MichelAudio=async function(id,notify){
 const c=A.init()
 let node
 if(c.audioWorklet){
   const src=MichelVoiceBank.toString()+`
   class Lab extends AudioWorkletProcessor{
     constructor(o){
       super();this.bank=MichelVoiceBank(sampleRate,o.processorOptions.id)
       this.port.onmessage=e=>this.bank.message(e.data)
     }
     process(i,o){
       let k=this.bank.draw(...o[0])
       if(this.k!==k)this.port.postMessage(this.k=k)
       return true
     }
   }
   registerProcessor('michel-lab',Lab)`
   try{
     if(!c.mxReady){
       const url=URL.createObjectURL(new Blob([src],{type:'text/javascript'}))
       c.mxReady=c.audioWorklet.addModule(url).finally(()=>URL.revokeObjectURL(url))
     }
     await c.mxReady
     node=new AudioWorkletNode(c,'michel-lab',{numberOfInputs:0,outputChannelCount:[2],processorOptions:{id}})
     node.port.onmessage=e=>notify(e.data)
   }catch(err){console.warn(err)}
 }
 if(!node){
   node=c.createScriptProcessor(512,0,2)
   let bank=MichelVoiceBank(c.sampleRate,id),prev
   node.onaudioprocess=({outputBuffer:b})=>{
     let k=bank.draw(b.getChannelData(0),b.getChannelData(1))
     if(k!==prev)notify(prev=k)
   }
   node.post=e=>bank.message(structuredClone(e))
 }
 node.connect(A.out())
 return {send:e=>node.port?node.port.postMessage(e):node.post(e),dispose(){node.disconnect();if(node.port)node.port.close();else node.onaudioprocess=null}}
}
