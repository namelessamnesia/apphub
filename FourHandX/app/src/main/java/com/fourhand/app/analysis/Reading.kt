package com.fourhand.app.analysis

import kotlin.math.*

data class Band(val left: Float, val top: Float, val right: Float, val bottom: Float,
                val cos: Float = 1f, val sin: Float = 0f) {
    val width get() = right-left
    val height get() = bottom-top
    /** Keep the input bounded for CPU-only devices, and rotate back to the
     * original image once per sample. Pad unused tensor columns with zero. */
    fun tensor(page: Gray): Pair<Int,FloatArray> {
        val h = height.coerceAtLeast(8f)*1.20f
        val w = width+h*.34f
        val used = (48*w/h).roundToInt().coerceIn(8,1856)
        val stride = max(640,((used*3/2+31)/32)*32)
        val plane = stride*48
        val input = FloatArray(plane*3)
        for (i in 0..47) for (j in 0 until used) {
            val u = left-h*.17f+(j+.5f)*w/used
            val v = top-height*.10f+(i+.5f)*h/48
            val x = u*cos-v*sin; val y = v*cos+u*sin
            val value = if (x<0 || x>=page.w || y<0 || y>=page.h) 1f else page.bilinear(x,y)/127.5f-1f
            val k = i*stride+j
            input[k] = value; input[k+plane] = value; input[k+2*plane] = value
        }
        return stride to input
    }
}

data class Reading(val text: String, val weak: Int, val total: Int)

fun decode(probs: Array<FloatArray>, labels: List<String>): Reading {
    var previous = -1
    var weak = 0
    var total = 0
    val out = StringBuilder()
    for (row in probs) {
        require(row.size == labels.size)
        var k = 0
        for (i in 1 until row.size) if (row[i] > row[k]) k = i
        if (k != 0 && k != previous) {
            require(row[k].isFinite())
            total++
            if (row[k] < .60f) { weak++; out.append('·') } else out.append(labels[k])
        }
        previous = k
    }
    val text = out.toString().trim()
    return if (total == 0 || weak*2 > total) Reading("…",weak,total) else Reading(text,weak,total)
}

/** Align at word level, so one skipped word does not flag the rest of the page. */
fun compareText(reference: String, transcription: String): String {
    fun words(t: String) = Regex("[а-яёa-z0-9·]+").findAll(t.lowercase()).map { it.value }.take(150).toList()
    val a = words(reference); val b = words(transcription)
    if (a.isEmpty() || b.isEmpty()) return ""
    val d = Array(a.size+1) { IntArray(b.size+1) }
    for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
        d[i][j] = if (a[i] == b[j]) d[i+1][j+1]+1 else max(d[i+1][j],d[i][j+1])
    }
    var i = 0; var j = 0
    val review = mutableListOf<String>()
    while (i < a.size) {
        if (j < b.size && a[i] == b[j]) { i++; j++ }
        else if (j < b.size && d[i][j+1] > d[i+1][j]) j++
        else { review.add(a[i]); i++ }
    }
    val matches = d[0][0]
    return "Совпало по порядку $matches из ${a.size} слов." +
        (if (review.isEmpty()) "" else " Сверьте с фото: "+review.take(6).joinToString(", ")+".") +
        (if (b.size > matches) " В распознанном тексте есть другие слова." else "")
}

