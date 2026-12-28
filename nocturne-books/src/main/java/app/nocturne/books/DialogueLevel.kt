package app.nocturne.books

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Playback only. The cache and chapter reserve retain the original samples. */
internal object DialogueLevel {
    fun apply(raw:ByteArray,exit:String,night:Boolean):ByteArray {
        if(raw.size<2048)return raw
        val input=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        if(input.getInt(40)!=raw.size-44 || input.getShort(34).toInt()!=16 ||
           input.getShort(22).toInt()!=1)return raw
        val rate=input.getInt(24)
        if(rate !in 8000..96000)return raw
        val n=(raw.size-44)/2
        val hop=rate/100
        val power=DoubleArray(n/hop)
        var peak=0
        var end=0
        for(i in 0 until n) {
            val a=abs(input.getShort(44+i*2).toInt())
            peak=max(peak,a)
            if(a>32)end=i+1
            if(i/hop<power.size)power[i/hop]+=a.toDouble()*a/hop
        }
        if(peak<600 || end==0)return raw
        val active=power.filter { it>peak.toDouble()*peak*.001 }
        if(active.size<4)return raw
        val rms=sqrt(active.average())
        val gain=min(((if(night)3100.0 else 4200.0)/rms).coerceIn(.75,1.32),32000.0/peak)
        // Only trim excess digital silence at speaker changes. Keep explicit breaks.
        val limit=when(exit) { "aside" -> 330; "reply" -> 540; else -> 0 }
        val length=if(limit==0)n else min(n,end+rate*(limit+if(night)140 else 0)/1000)
        val copy=raw.copyOf(44+length*2)
        val out=ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(4,copy.size-8)
        out.putInt(40,copy.size-44)
        val ramp=rate/300
        for(i in 0 until length) {
            val fade=minOf(i,length-1-i,ramp).toDouble()/ramp
            out.putShort(44+i*2,(input.getShort(44+i*2)*gain*fade).roundToInt().toShort())
        }
        return copy
    }
}
