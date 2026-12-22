const assert=require('node:assert/strict')
global.window=global
require('../www/js/x-records')
assert.equal(MichelRecords.length,8)
for(const r of MichelRecords){
 assert.equal(r.grid.length,16)
 assert(r.periods.some(t=>Math.abs(t-r.bpm)<.09))
 assert.equal(r.tones.length,8)
 assert(r.changes.length===9&&r.changes.every(([s,b])=>s<r.duration&&b<9))
 assert(Math.abs(r.history.length/2-r.duration)<=.5)
 assert(r.history.every(row=>row.length===11&&row.every(Number.isFinite)))
 assert(r.start+960/r.bpm<r.duration)
 console.log(r.title,r.bpm,r.duration,r.lufs)
}
