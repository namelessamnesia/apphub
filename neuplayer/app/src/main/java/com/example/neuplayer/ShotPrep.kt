package com.example.neuplayer

/**
 * Подготовка снимка экрана к распознаванию. Чистый Kotlin без Android: на вход пиксели ARGB, на выходе серая картинка.
 *
 * Зачем: на снимках Spotify и Яндекс Музыки фон тёмный, а исполнитель написан тусклым серым мелким шрифтом. Tesseract такое
 * читает плохо. Поэтому: серое изображение → если фон тёмный, переворачиваем (чёрный текст на белом) → гамма 2,0, которая
 * затемняет серые тона и делает тусклый текст читаемым → увеличение мелкого текста (телефон до ширины ~1080 px, остальное до ×3).
 * Параметры подобраны на десяти настоящих снимках (Spotify, Яндекс Музыка, SoundCloud).
 */
internal object ShotPrep {
    /** Серая картинка: по байту на пиксель, строки подряд, без отступов. */
    class Gray(val w: Int, val h: Int, val px: ByteArray)

    /** Во сколько раз увеличить: телефонный снимок (высокий) до ширины 1080, остальные до ×3, но не шире 3000 px. */
    fun scaleFor(w: Int, h: Int): Double =
        if (h > 1.5 * w) maxOf(1.0, 1080.0 / w) else minOf(3.0, 3000.0 / w)

    private val gamma = ByteArray(256) { i ->
        val x = i / 255.0
        (255.0 * x * x).toInt().coerceIn(0, 255).toByte()
    }

    fun prepare(argb: IntArray, w: Int, h: Int): Gray {
        require(w > 0 && h > 0 && argb.size >= w * h) { "Пустой снимок" }
        val n = w * h
        val g = ByteArray(n)
        var sum = 0L
        for (i in 0 until n) {
            val c = argb[i]
            val r = (c shr 16) and 255
            val gr = (c shr 8) and 255
            val b = c and 255
            val v = (4899 * r + 9617 * gr + 1868 * b + 8192) shr 14
            g[i] = v.toByte()
            sum += v
        }
        val invert = sum.toDouble() / n < 100.0
        for (i in 0 until n) {
            var v = g[i].toInt() and 255
            if (invert) v = 255 - v
            g[i] = gamma[v]
        }
        val scale = scaleFor(w, h)
        if (scale > 0.999 && scale < 1.001) return Gray(w, h, g)
        val nw = maxOf(1, Math.round(w * scale).toInt())
        val nh = maxOf(1, Math.round(h * scale).toInt())
        return Gray(nw, nh, resize(g, w, h, nw, nh))
    }

    /** Билинейное масштабирование (те же формулы, что у cv2.INTER_LINEAR). */
    private fun resize(src: ByteArray, w: Int, h: Int, nw: Int, nh: Int): ByteArray {
        val out = ByteArray(nw * nh)
        val fx = w.toDouble() / nw
        val fy = h.toDouble() / nh
        val x0 = IntArray(nw)
        val x1 = IntArray(nw)
        val wx = FloatArray(nw)
        for (x in 0 until nw) {
            val sx = ((x + 0.5) * fx - 0.5).coerceIn(0.0, (w - 1).toDouble())
            val i = sx.toInt()
            x0[x] = i
            x1[x] = minOf(i + 1, w - 1)
            wx[x] = (sx - i).toFloat()
        }
        for (y in 0 until nh) {
            val sy = ((y + 0.5) * fy - 0.5).coerceIn(0.0, (h - 1).toDouble())
            val j = sy.toInt()
            val j1 = minOf(j + 1, h - 1)
            val wy = (sy - j).toFloat()
            val r0 = j * w
            val r1 = j1 * w
            val o = y * nw
            for (x in 0 until nw) {
                val a = src[r0 + x0[x]].toInt() and 255
                val b = src[r0 + x1[x]].toInt() and 255
                val c = src[r1 + x0[x]].toInt() and 255
                val d = src[r1 + x1[x]].toInt() and 255
                val t = a + (b - a) * wx[x]
                val u = c + (d - c) * wx[x]
                out[o + x] = (t + (u - t) * wy + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }
}
