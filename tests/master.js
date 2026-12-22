const vm=require('node:vm'),fs=require('node:fs'),assert=require('node:assert/strict')
global.UI={ACT:{}}
vm.runInThisContext(fs.readFileSync('www/js/x-master.js','utf8'))
const tone=Float32Array.from({length:48000},(_,n)=>.1*Math.sin(Math.PI*n/24))
let a=mxMeter(tone,tone)
console.log('1kHz stereo -20 dBFS',a)
assert(Math.abs(a.loud+20)<.1&&Math.abs(a.crest-3.0103)<.001&&a.corr===1)
assert.equal(mxMeter(tone,tone.map(x=>-x)).mono,-Infinity)
const source=mxBeat()
let p={threshold:-15,ratio:3,attack:18,release:130,width:100,gain:0,hz:240,q:1,eq:0,ceiling:-1}
console.log('A',mxMeter(...source))
for(let threshold of [-15,-12,-9,-6,0]){
 let o=mxProcess(source,{...p,threshold})
 console.log(threshold,o.maxGR,o.hits,mxMeter(...o.channels).pk,mxMeter(...o.channels).loud)
}
let o=mxProcess(source,{...p,ratio:1,ceiling:0,width:0})
assert.deepEqual(o.channels[0],o.channels[1])
assert(mxProcess(source,{...p,gain:15}).hits>0)
