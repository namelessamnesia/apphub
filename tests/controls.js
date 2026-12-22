const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict')
global.window=global
for(let f of ['audio','x-data','x-engine'])vm.runInThisContext(fs.readFileSync('www/js/'+f+'.js','utf8'))
function sample(m,key,value){
 const bank=MichelVoiceBank(44100,m.id)
 let params={...m.defaults,noise:0,cut:.38,vib:.2,mod:.18,ultra:.5,osc3:.25,tri:.36,pwm:.5,wave1:1/3,wave2:0,glide:.28,rate:.54}
 for(const id in params)if(!(id in m.defaults))delete params[id]
 if(m.id==='apc'&&key!=='bpm')params.bpm=1
 if(key==="spread"||key==="density"){params.wave1=0;params.density=.7}
 if(key==="sync")params.semi1=.78
 params[key]=value
 let seed=3
 Math.random=()=>((seed=seed*16807%2147483647)/2147483647)
 const a=new Float32Array(m.id==='apc'?36000:12000),b=new Float32Array(a.length)
 bank.message({params,play:true,pattern:Array.from({length:16},(_,i)=>({on:true,note:i%2?60:51,slide:true,accent:true})),clips:Array(8).fill(1)})
 if(["arp","order","span","swing"].includes(key)){bank.message({play:false,params:{...params,arp:key==="arp"?value:1,bpm:1}});for(let n of [44,48])bank.message({on:n});for(let n of [44,48])bank.message({off:n})}
 bank.draw(a,b)
 return [...a,...b]
}
let count=0,fail=[]
for(let m of Object.values(MX))for(let c of m.parts){
 if(c.kind==='pad')continue
 let a=sample(m,c.id,0),b=sample(m,c.id,1)
 assert(a.every(Number.isFinite)&&b.every(Number.isFinite),m.id+c.id)
 let delta=a.reduce((sum,x,i)=>sum+Math.abs(x-b[i]),0)
 if(delta<.0001)fail.push(m.id+':'+c.id)
 count++
}
console.log(count,'continuous and stepped controls checked. No change:',fail)
assert.equal(fail.length,0)
