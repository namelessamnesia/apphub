global.window=global
global.UI={ACT:{}}
for(let f of ['k2data','k2dsp','x-cables'])require('../www/js/'+f)
const assert=require('node:assert/strict')
for(let [name,,,,params,links] of XPatch){
 let routes={}
 for(let [a,b] of links){
   assert.equal(K2D.jack(a).dir,'out');assert.equal(K2D.jack(b).dir,'in')
   assert(!routes[b]);routes[b]=a
 }
 function render(r){
   let seed=7;Math.random=()=>((seed=seed*16807%2147483647)/2147483647)
   const k=K2.core(44100)
   Object.assign(k.P,{vco1wave:3.33,mix1:7,mix2:0,hpc:0,lpc:7,eg2s:8,vol:5},params)
   k.setRoutes(r);k.noteOn(48)
   let x=new Float32Array(44100*2)
   k.process(x,x.length);assert(x.every(Number.isFinite));return x
 }
 let a=render({}),b=render(routes)
 const delta=Math.sqrt(a.reduce((s,x,i)=>s+(x-b[i])**2,0)/a.length)
 console.log(name,delta.toFixed(5))
 assert(delta>1e-4)
}
