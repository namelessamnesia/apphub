package com.example.neuplayer

import kotlin.math.*

/** A short set of windowed, mono frames. Twelve pitch classes over three octaves. */
internal class Tonality {
    private val bins = DoubleArray(12)
    private val samples = DoubleArray(2048)
    private var frame = 0
    private var n = 0

    fun push(s: Int, rate: Int, channels: Int) {
        if (rate < 4000 || channels <= 0) return
        val div = maxOf(1,rate / 5500)
        val index = frame++
        if (index % (div * channels) != 0 || index / channels % (rate * 3) >= rate) return
        samples[n++] = s.toDouble()
        if (n != samples.size) return
        n = 0
        analyze(rate.toDouble()/div)
    }

    private fun analyze(hz: Double) {
        for (i in samples.indices) samples[i] *= 0.5 - 0.5 * cos(2 * PI * i / samples.size)
        for (midi in 48..83) {
            val f = 440.0 * 2.0.pow((midi-69)/12.0)
            val k = 2 * cos(2 * PI * f / hz)
            var a = 0.0
            var b = 0.0
            for (s in samples) {
                val v = s + k*a - b
                b = a
                a = v
            }
            bins[midi%12] += sqrt(maxOf(0.0,a*a + b*b - k*a*b))
        }
    }

    fun key(): String {
        if (bins.sum() < 1.0) return ""
        val profiles = listOf(
            doubleArrayOf(6.35,2.23,3.48,2.33,4.38,4.09,2.52,5.19,2.39,3.66,2.29,2.88),
            doubleArrayOf(6.33,2.68,3.52,5.38,2.60,3.53,2.54,4.75,3.98,2.69,3.34,3.17))
        val labels = listOf("C","C♯","D","E♭","E","F","F♯","G","A♭","A","B♭","B")
        var label = ""
        var best = 0.4
        for ((mode,p) in profiles.withIndex()) {
            val ref = p.map { it-p.average() }
            val signal = bins.map { it-bins.average() }
            val scale = sqrt(ref.sumOf { it*it }*signal.sumOf { it*it })
            if (scale <= 0) continue
            for (root in 0..11) {
                val score = (0..11).sumOf { ref[it]*signal[(it+root)%12] }/scale
                if (score > best) {
                    best = score
                    label = labels[root] + if (mode == 0) " мажор" else " минор"
                }
            }
        }
        return label
    }
}

internal fun replayLevel(tags: String, album: Boolean): Float {
    val header = tags.replace("\u0000","").uppercase()
    fun field(key: String) = Regex("REPLAYGAIN_" + key + "[ =:]*([+-]?[0-9]+(?:[.][0-9]+)?)")
        .find(header)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it.isFinite() }
    val kind = if (album && field("ALBUM_GAIN") != null) "ALBUM" else "TRACK"
    val gain = field(kind + "_GAIN") ?: return 1f
    val peak = field(kind + "_PEAK")?.takeIf { it > 0 } ?: 1.0
    // ExoPlayer volume is capped at unity. Never boost an unknown peak.
    return minOf(1.0,1.0/peak,10.0.pow(gain.coerceIn(-35.0,20.0)/20.0)).toFloat()
}

internal fun loopPoint(a: Long,b: Long,position: Long): Long? =
    a.takeIf { a >= 0 && b >= a + 1000 && position >= b }
