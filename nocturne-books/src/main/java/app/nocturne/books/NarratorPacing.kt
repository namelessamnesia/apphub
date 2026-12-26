package app.nocturne.books

import kotlin.math.*

/** Preserve the synthesized pitch and articulation. Lengthen only quiet gaps near a sentence
 * boundary. Existing pauses count toward the target so they never stack up between periods. */
internal object NarratorPacing {
    private const val rate = ProfileAudio.RATE
    private const val block = 110
    private val stops = Regex("""[.!?…]+(?=[»"”’)]*(?:\s|$))""")
    private data class Rest(val start:Int, val end:Int)
    private fun target(mark:String, night:Boolean, dialogue:Boolean):Int {
        val ms=when {
            '…' in mark || "..." in mark -> 510
            '?' in mark -> 395
            '!' in mark -> 330
            ':' in mark || ';' in mark -> 235
            mark.isBlank() || ',' in mark -> 105
            dialogue -> 265
            else -> 305
        }
        return (if(night) ms+(if(ms>150) 145 else 35) else ms)*rate/1000
    }
    fun apply(samples:FloatArray,text:String,style:Int):FloatArray {
        if(style==0 || samples.size<block*10) return samples
        val night=style==2
        val dialogue=text.trimStart().firstOrNull() in listOf('—','–','«')
        val s=text.trimEnd(' ','»','”','"','’',')','\n','\u2029')
        val volume=FloatArray(samples.size/block) { i ->
            var energy=0f
            for(k in 0 until block) { val v=samples[i*block+k]; energy+=v*v }
            sqrt(energy/block)
        }
        val max=volume.maxOrNull() ?: return samples
        if(max<.002f || !max.isFinite())return samples
        val quiet=(max*.025f).coerceIn(.0008f,.0045f)
        val gaps=mutableListOf<Rest>()
        var from=0
        var last=0
        for(i in volume.indices) {
            if(volume[i] >= quiet) {
                if(i-from>=18 && from>8)gaps.add(Rest(from*block,i*block))
                from=i+1
                last=from*block
            }
        }
        if(last==0)return samples
        val additions=mutableListOf<Pair<Int,Int>>()
        var cursor=0
        for (m in stops.findAll(s).take(30)) {
            if(m.range.last>=s.lastIndex)break
            val near=last*(m.range.last+1)/s.length.coerceAtLeast(1)
            val gap=gaps.filter { it.start>=cursor }.minByOrNull { abs((it.start+it.end)/2-near) } ?: continue
            val center=(gap.start+gap.end)/2
            if(abs(center-near)>min(last/7,rate*7/10))continue
            val missing=(target(m.value,night,dialogue)-(gap.end-gap.start)).coerceAtMost(rate/4)
            if(missing>block*3)additions.add(center to missing)
            cursor=gap.end
        }
        val tail=s.takeLastWhile { it in ".?!:;,…" }
        val extra=(target(tail,night,dialogue)-(samples.size-last)).coerceAtLeast(0)
        val size=samples.size+additions.sumOf { it.second }+extra
        if(size>rate*90)return samples
        val result=FloatArray(size)
        var src=0
        var dst=0
        for((at,count) in additions) {
            samples.copyInto(result,dst,src,at)
            dst+=at-src
            // Short ramps at the quiet splice, avoiding a step in the noise floor.
            for(i in 1..block)result[dst-i]*=i.toFloat()/block
            dst+=count
            src=at
            for(i in 0 until block) result[dst++]=samples[src++]*i.toFloat()/block
        }
        samples.copyInto(result,dst,src)
        if(night) {
            // Mild dynamic compression, slower release, never boost the quiet parts.
            var gain=1f
            for(i in result.indices) {
                val peak=abs(result[i])
                val aim=if(peak<=.12f)1f else .75f+.03f/peak
                gain+=(aim-gain)*(if(aim<gain).012f else .00055f)
                result[i]*=gain
            }
        }
        return result
    }
}
