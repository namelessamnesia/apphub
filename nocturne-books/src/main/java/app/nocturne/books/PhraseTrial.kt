package app.nocturne.books

import kotlin.math.*

/** Optional contours on accented Russian clauses. No automatic speaker inference. */
internal object PhraseTrial {
    fun contour(slot:Int)=if(slot in 3..7) 1+(slot-3)%2 else slot
    private val clauses=Regex("[^,;:.?!…]+[,;:.?!…]?")
    private val lift=floatArrayOf(.12f,.105f,.09f)
    private val hold=floatArrayOf(.14f,.145f,.115f)
    fun shape(s:String,c:Controls,slot:Int) {
        if(slot !in 0..2)return
        for(part in clauses.findAll(s)) {
            val range=part.range
            val accents=range.filter { s[it]=='ё' || (it>range.first && s[it-1]=='+' && s[it].isLetter()) }
            if(accents.isEmpty())continue
            val turn=when(s[range.last]) {
                in ",;:" -> 1f
                '?' -> -.22f
                else -> -.68f
            }
            for(i in range) {
                if(!s[i].isLetter())continue
                val j=i+1
                fun weight(k:Int)=max(0f,1f-abs(i-k)/4f)
                val start=if(accents.size>1)weight(accents.first()) else 0f
                val end=weight(accents.last())
                c.pitch[j]=(c.pitch[j]*(1+lift[slot]*(start+turn*end))).coerceIn(.75f,1.30f)
                c.rate[j]=(c.rate[j]*(1-hold[slot]*end)).coerceIn(.70f,1.35f)
            }
        }
    }

    /** Detect missing noisy consonants from the source. Only scale existing output. */
    fun tail(x:FloatArray,y:FloatArray,slot:Int) {
        if(slot !in 0..2 || y.size-x.size !in 0 until ProfileAudio.STEP)return
        val hop=ProfileAudio.RATE/100
        val count=x.size/hop
        if(count<6)return
        val first=max(0,count-60)
        val u=FloatArray(count-first)
        var ax=0.0
        var ay=0.0
        for(i in 0 until count*hop) {
            ax+=x[i]*x[i]
            ay+=y[i]*y[i]
        }
        if(ax<x.size*1e-7 || ay<x.size*1e-7)return
        val cap=when(slot){0->.30f;1->.50f;else->.55f}
        for(k in first until count) {
            var a=0f
            var b=0f
            var sharp=0f
            for(i in k*hop until (k+1)*hop) {
                val delta=x[i]-x[max(0,i-1)]
                sharp+=delta*delta
                a+=x[i]*x[i]
                b+=y[i]*y[i]
            }
            if(a<ax*.001/count || b<ay*.00025/count)continue
            val lost=(.78*sqrt(a*ay/(b*ax))-1).toFloat().coerceIn(0f,cap)
            u[k-first]=lost*((sharp/a-.18f)/.34f).coerceIn(0f,1f)
        }
        var from=first*hop
        var prev=0f
        for(k in 0..u.size) {
            val to=if(k==u.size)x.size else (first+k)*hop+hop/2
            val next=if(k==u.size)0f else .6f*u[k]+.2f*(u.getOrElse(k-1){0f}+u.getOrElse(k+1){0f})
            for(i in from until to)y[i]*=1f+prev+(next-prev)*(i-from)/(to-from)
            prev=next
            from=to
        }
    }
}
