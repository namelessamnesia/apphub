package app.nocturne.books

import kotlin.math.*

/** Preserve the synthesized pitch and articulation. Lengthen only quiet gaps near a sentence
 * boundary. Existing pauses count toward the target so they never stack up between periods. */
internal object NarratorPacing {
    // Remove only excess outer padding. Keep a cushion for weak consonants,
    // then let the existing punctuation logic assign the actual pause.
    fun edges(pcm:FloatArray,rate:Int):FloatArray {
        val gate=(pcm.maxOfOrNull { abs(it) } ?: 0f).times(.004f).coerceIn(.00065f,.0022f)
        val first=pcm.indexOfFirst { abs(it)>gate }
        if(first<0)return pcm
        val start=max(0,first-rate*65/1000)
        val end=min(pcm.size,pcm.indexOfLast { abs(it)>gate }+1+rate*115/1000)
        return if(start==0 && end==pcm.size)pcm else pcm.copyOfRange(start,end)
    }

    // Compare only voiced frames, so pauses do not trigger gain pumping.
    // Use one gain per language run and leave enough headroom for transients.
    fun matchLevel(x:FloatArray):FloatArray {
        var peak=0f
        var energy=0.0
        var count=0
        for(v in x) {
            val level=abs(v)
            peak=max(peak,level)
            if(level>.008f) { energy+=v*v; count++ }
        }
        if(count<240 || peak<.02f)return x
        val gain=min(.91f/peak,(.135/sqrt(energy/count)).toFloat().coerceIn(.55f,2.5f))
        for(i in x.indices)x[i]*=gain
        return x
    }

    private const val block = 110
    private val stops = Regex("""(?:[.!?…:;]+|(?<=\s)[—–])(?=[»"”’)]*(?:\s|$))""")
    private data class Rest(val start:Int, val end:Int)
    private fun target(mark:String, night:Boolean, dialogue:Boolean, rate:Int, scale:Float, paragraph:Boolean=false):Int {
        val ms=when {
            paragraph -> 675
            '…' in mark || "..." in mark -> 560
            '?' in mark -> 425
            '!' in mark -> 330
            '–' in mark || '—' in mark -> 200
            ':' in mark || ';' in mark -> 235
            mark.isBlank() || ',' in mark -> 105
            dialogue -> 265
            else -> 305
        }
        return (if(night) ms+(if(ms>150) 145 else 35) else ms).let { (it*scale*rate/1000).roundToInt() }
    }
    fun apply(samples:FloatArray,text:String,style:Int,rate:Int=ProfileAudio.RATE,
              scale:Float=1f,paragraph:Boolean=false,tailPause:Boolean=true):FloatArray {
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
            val missing=(target(m.value,night,dialogue,rate,scale)-(gap.end-gap.start)).coerceAtMost(rate/4)
            if(missing>block*3)additions.add(center to missing)
            cursor=gap.end
        }
        val tail=s.takeLastWhile { it in ".?!:;,…" }
        val extra=if(tailPause) (target(tail,night,dialogue,rate,scale,paragraph)-(samples.size-last)).coerceAtLeast(0) else 0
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

    /** Explicit pauses are inserted after conversion. Do not let a vocoder fill them with noise. */
    fun compose(plan:List<Utterance>,rate:Int,style:Int,scale:Float,
                generate:(Utterance)->FloatArray):FloatArray {
        val pieces=mutableListOf<FloatArray>()
        var total=0
        fun append(x:FloatArray) {
            total+=x.size
            require(total<=rate*90)
            pieces.add(x)
        }
        for((index,line) in plan.withIndex()) {
            val exact=line.breakMs
            if(line.text.isNotBlank()) {
                val x=generate(line)
                require(x.isNotEmpty() && x.all { it.isFinite() } && x.any { abs(it)>.0001f })
                val threshold=(x.maxOf {abs(it)}*.003f).coerceIn(.0001f,.0015f)
                val start=if(plan.getOrNull(index-1)?.breakMs!=null)
                    x.indexOfFirst {abs(it)>threshold}.coerceAtLeast(0) else 0
                val end=if(exact!=null) (x.indexOfLast {abs(it)>threshold}+1).takeIf{it>start} ?: x.size else x.size
                val cut=if(start>0 || end<x.size) x.copyOfRange(start,end) else x
                val fade=min(cut.size/2,rate/400)
                for(i in 0 until fade) {
                    val k=(i+1f)/fade
                    if(start>0)cut[i]*=k
                    if(end<x.size)cut[cut.lastIndex-i]*=k
                }
                append(apply(cut,line.text,style,rate,scale,line.paragraph,exact==null))
            }
            if(exact!=null) append(FloatArray((exact*rate/1000.0).roundToInt()))
        }
        if(total==0)return FloatArray(rate/10)
        if(pieces.size==1)return pieces[0]
        val result=FloatArray(total)
        var at=0
        for(piece in pieces){piece.copyInto(result,at);at+=piece.size}
        return result
    }
}
