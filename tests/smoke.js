const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict')
global.window=global
global.addEventListener=()=>{}
const els={}
function stub(){return {addEventListener(){},querySelector(){return stub()},style:{},classList:{add(){},remove(){}},getContext:()=>({scale(){},translate(){},fillRect(){},fillText(){},strokeRect(){}})}}
global.document={createElement:stub,querySelector:s=>els[s]??=stub(),addEventListener(){},getElementById:()=>null}
for(const [,file] of fs.readFileSync('www/index.html','utf8').matchAll(/script src="([^"]+)"/g))
 vm.runInThisContext(fs.readFileSync('www/'+file,'utf8'),{filename:file})
vm.runInThisContext(fs.readFileSync('www/js/vendor/three.rig.min.js','utf8'))
assert(UI.screens.home().includes('xear'))
assert(UI.screens.studio().includes('MAX49'))
console.log(COURSE.length,'units',UI.Course.cards().length,'cards')
for(let u of COURSE.filter(x=>x.id.startsWith('mx_'))){
 UI.ACT.unit({dataset:{v:u.id}})
 assert(els['#page'].innerHTML.includes(u.title))
 UI.pop()
}
for(let m of Object.values(MX)){
 const scene=MichelScene(THREE,m)
 assert.equal(scene.targets.length,m.parts.length+m.keys)
 assert.equal(Object.keys(scene.visuals).length,m.parts.length)
 for(let c of m.parts){
   assert(c.simple&&c.pro&&c.initial>=0&&c.initial<=1)
   scene.visuals[c.id](1)
 }
 scene.dispose()
 for(let sr of [44100,48000]){
   const bank=MichelVoiceBank(sr,m.id)
   const l=new Float32Array(16384),r=new Float32Array(l.length)
   bank.message({params:m.defaults,on:45});bank.draw(l,r)
   assert(l.some(v=>Math.abs(v)>.001),m.id+' silent')
   for(let val of [0,1,.5]){
     let params=Object.fromEntries(m.parts.map(c=>[c.id,val]))
     bank.message({params,on:60});bank.draw(l,r);assert(l.every(Number.isFinite)&&r.every(Number.isFinite))
   }
   bank.message({params:m.defaults,play:true,pattern:Array(16).fill({on:true,note:48,accent:true}),clips:Array(8).fill(1)})
   bank.draw(l,r);assert(l.some(v=>Math.abs(v)>.001))
   bank.message({play:false});bank.draw(l,r);assert(l.every(x=>x===0))
 }
 console.log(m.title,m.parts.length,'controls',m.keys,'keys')
}
assert.deepEqual(XChord('Bb3','Минор',1).map(x=>x.n),['Db4','F4','Bb4'])
assert.equal(A.n2m('Bb4'),70)
for(let clef of ['g','f','alto','tenor']){
 const spec={staves:[{clef,items:NT.mel('A4 Bb4 C4+Eb4+G4')}]}
 const svg=NT.render(spec).svg
 assert(!/NaN|undefined/.test(svg))
 assert.deepEqual(NT.events(spec).map(e=>e.midi),[[69],[70],[60,63,67]])
}
console.log('4 clefs, accidentals, chord inversion OK')
assert.equal(XArtists.length,26)
console.log('K2',K2D.C.length,'controls',K2D.J.length,'jacks. SH',Object.keys(RigSyn.CTL.sh).length,'Juno',Object.keys(RigSyn.CTL.juno).length)
console.log('Lessons',COURSE.reduce((n,c)=>n+c.lessons.length,0))
for(let k of ['xrecords','xall','xpatch','xfl','xinfo']){
 UI.ACT[k]({dataset:{v:'k2'}})
 assert(!els['#page'].innerHTML.includes('undefined'),k)
 UI.pop()
}
for(let id of ['sh','mini','mc','virus','mfb','max','apc','juno']){
 UI.ACT.xinfo({dataset:{v:id}})
 assert(!els['#page'].innerHTML.includes('undefined'),id)
 UI.pop()
}
