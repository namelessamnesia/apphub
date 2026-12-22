package com.fourhand.app.analysis

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.math.*

/** Independent of Android, the expected letter and any grading threshold. */
class LetterNet private constructor(private val layers: List<Array<FloatArray>>) {
    companion object {
        const val ABC = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
        fun load(bytes: ByteArray): LetterNet? = runCatching {
            require(bytes.size == 111728)
            val buf = ByteBuffer.wrap(bytes)
            require(buf.int == 0x46483231)
            val crc = CRC32().apply { update(bytes, 0, bytes.size - 4) }
            require(crc.value.toInt() == buf.getInt(bytes.size - 4))
            val layers = listOf(456, 192, 96, ABC.length).zipWithNext { n, m ->
                Array(m) {
                    val bias = buf.float
                    val scale = buf.float
                    require(bias.isFinite() && scale in 0f..1f)
                    FloatArray(n+1) { if (it == n) bias else buf.get()*scale }
                }
            }
            require(buf.remaining() == 4)
            LetterNet(layers)
        }.getOrNull()
    }

    data class Guess(val letter: Char, val alternative: Char, val confident: Boolean) {
        fun hint(expected: Char): String = when {
            !confident -> "Не удалось уверенно различить букву. Сравните её с образцом."
            letter == expected.uppercaseChar() -> "По форме читается «$letter». Проверьте детали по карте."
            else -> "Больше похоже на «$letter». Сравните с «$expected» перед повтором."
        }
    }

    /** 7×7 histograms of unoriented gradients with 8 bins + 8×8 ink density. */
    internal fun predict(pixels: FloatArray): Guess? {
        require(pixels.size == 1024)
        if (pixels.sum() !in 15f..600f) return null
        val x = FloatArray(1024)
        for (i in 33..1023) x[i] = (pixels[i]+pixels[i-1]+pixels[i-32]+pixels[i-33])*.25f
        var f = FloatArray(456)
        for (y in 0..31) for (u in 0..31) {
            val i = y*32+u
            f[392+y/4*8+u/4] += x[i]/16
            val dx = x[y*32+(u+1)%32]-x[y*32+(u+31)%32]
            val dy = x[(i+32)%1024]-x[(i+992)%1024]
            val mag = hypot(dx,dy)
            if (mag == 0f) continue
            val angle = (atan2(dy,dx)*8/PI + 8) % 8
            val k = angle.toInt()
            val part = (angle-k).toFloat()
            for (a in max(0,y/4-1)..min(6,y/4)) for (b in max(0,u/4-1)..min(6,u/4)) {
                val j = (a*7+b)*8
                f[j+k] += (1-part)*mag
                f[j+(k+1)%8] += part*mag
            }
        }
        for (i in 0 until 392 step 8) {
            var norm = 1f
            for (k in i until i+8) norm += f[k]*f[k]
            norm = sqrt(norm)
            for (k in i until i+8) f[k] /= norm
        }
        for ((index,layer) in layers.withIndex()) {
            f = FloatArray(layer.size) { j ->
                val weights = layer[j]
                var value = weights.last()
                for (i in f.indices) value += weights[i]*f[i]
                if (index < 2) max(0f,value) else value
            }
        }
        val top = f.indices.sortedByDescending { f[it] }
        val base = f[top[0]]
        val sum = f.sumOf { exp((it-base)/1.7) }
        return Guess(ABC[top[0]], ABC[top[1]], 1/sum >= .8 && (1-exp((f[top[1]]-base)/1.7))/sum >= .55)
    }

    fun mask(w: Int, h: Int, ink: BooleanArray): Guess? {
        require(w in 1..2048 && h in 1..2048 && w*h == ink.size)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (i in ink.indices) if (ink[i]) {
            x0 = min(x0,i%w); x1 = max(x1,i%w)
            y0 = min(y0,i/w); y1 = max(y1,i/w)
        }
        val dx = x1-x0+1; val dy = y1-y0+1
        if (min(dx,dy) < 5 || max(dx,dy) > 4*min(dx,dy)) return null
        val nx = 16+(12f*dx/max(dx,dy)).roundToInt()
        val ny = 16+(12f*dy/max(dx,dy)).roundToInt()
        val image = FloatArray(1024)
        for (y in 0 until ny) for (x in 0 until nx) {
            var count = 0
            for (a in 0..4) for (b in 0..4) {
                val v = y0+(y*10+a*2+1)*dy/(ny*10)
                val u = x0+(x*10+b*2+1)*dx/(nx*10)
                if (ink[v*w+u]) count++
            }
            image[((32-ny)/2+y)*32+(32-nx)/2+x] = count*.04f
        }
        return predict(image)
    }

    fun read(ink: List<List<Pt>>): Guess? {
        val raster = BooleanArray(180*180)
        fun stamp(p: Pt) {
            val u = p.x.roundToInt(); val v = p.y.roundToInt()
            for (a in -3..3) for (b in -3..3)
                if (a*a+b*b <= 10 && u+a in 0..179 && v+b in 0..179) raster[(v+b)*180+u+a] = true
        }
        for (line in ink) for ((i,p) in line.withIndex()) {
            stamp(p)
            val q = line.getOrNull(i+1) ?: continue
            val n = hypot(q.x-p.x,q.y-p.y).roundToInt()
            for (k in 1 until n) stamp(Pt(p.x+(q.x-p.x)*k/n,p.y+(q.y-p.y)*k/n))
        }
        return mask(180,180,raster)
    }
}
