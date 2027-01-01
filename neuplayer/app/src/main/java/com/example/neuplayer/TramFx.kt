package com.example.neuplayer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
import kotlin.math.roundToInt

// Волна «Трамвай» и громкость «Труба» в цветах темы «Мозаика».

private val Red = Color(0xFFDD1010)
private val Blue = Color(0xFF1F4E93)
private val Gold = Color(0xFFF8B824)
private val Green = Color(0xFF127840)
private val Mix = listOf(Red, Gold, Blue, Green, Color.White)

// Человечек: w голова (белая), r куртка, b ноги.
private val RUN = listOf(
    listOf("...ww..", "...ww..", "..rrr..", ".r.rrr.", "...rr.r", "...bb..", "..b..bb", ".b....."),
    listOf("...ww..", "...ww..", "...rr..", "..rrr..", "..rrrr.", "...bb..", "...bb..", "..b.b.."))
private val CLIMB = listOf(
    listOf("r.ww...", "r.ww..r", ".rrrrrr", "..rr...", "..rr...", "..bbbb.", "..b..b.", "..b...."),
    listOf("..ww..r", "r.ww..r", "rrrrrr.", "...rr..", "...rr..", ".bbbb..", ".b..b..", "....b.."))

private fun DrawScope.man(frame: List<String>, x: Float, y: Float, c: Float) {
    frame.forEachIndexed { r, row ->
        row.forEachIndexed { k, ch ->
            val color = when (ch) { 'w' -> Color.White; 'r' -> Red; 'b' -> Gold; else -> null }
            if (color != null) drawRect(color, Offset(x + k * c, y + r * c), Size(c, c))
        }
    }
}

/** Дорожка: рельс, под ним клетки по громкости трека, на рельсе трамвай в точке воспроизведения. */
fun DrawScope.tramWave(amps: FloatArray, est: Float, t: Float, moving: Boolean) {
    val w = size.width
    val h = size.height
    val rail = h * 0.66f
    val cols = (w / (6 * density)).toInt().coerceAtLeast(8)
    val cw = w / cols
    val rows = ((h - rail) / cw).toInt().coerceAtLeast(2)
    val rh = (h - rail - 2 * density) / rows
    for (i in 0 until cols) {
        val a = amps[i * (amps.size - 1) / (cols - 1)].coerceIn(0f, 1f)
        val lit = (a * rows).roundToInt().coerceIn(1, rows)
        for (r in 0 until lit) {
            val color = Mix[(i / 2 * 3 + r * 2) % Mix.size]
            drawRect(color, Offset(i * cw, rail + 2 * density + r * rh), Size(cw * 0.86f, rh * 0.86f),
                alpha = if (i < est * cols) 1f else 0.32f)
        }
    }
    drawRect(Color.White, Offset(0f, rail), Size(w, 1.5f * density))

    val th = h * 0.30f
    val tw = th * 2.3f
    val x = (w * est - tw / 2).coerceIn(0f, (w - tw).coerceAtLeast(0f))
    val y = rail - th - th * 0.14f
    drawRect(Red, Offset(x, y), Size(tw, th))
    drawRect(Gold, Offset(x, y), Size(tw, th * 0.14f))
    for (k in 0 until 4) drawRect(Color.White, Offset(x + tw * (0.06f + k * 0.235f), y + th * 0.28f), Size(tw * 0.17f, th * 0.36f))
    drawRect(Blue, Offset(x, y + th * 0.74f), Size(tw, th * 0.14f))
    for (k in listOf(0.14f, 0.70f)) drawRect(Gold, Offset(x + tw * k, y + th), Size(tw * 0.16f, th * 0.16f))

    val c = h * 0.30f / 8
    val step = if (moving) ((t * 8).toInt() and 1) else 1
    man(RUN[step], x + tw / 2 - 3.5f * c, y - 8 * c, c)
}

/** Труба: клетки поднимаются с уровнем, человечек лезет по ней и меняет хват через каждые несколько процентов. */
fun DrawScope.pipeVolume(level: Float) {
    val w = size.width
    val h = size.height
    val pw = minOf(w * 0.7f, 22 * density)
    val left = (w - pw) / 2
    val cell = pw / 3
    val rows = (h / cell).toInt().coerceAtLeast(1)
    val rh = h / rows
    for (r in 0 until rows) {
        val full = (rows - r - 0.5f) / rows <= level
        for (k in 0 until 3) {
            if (full) drawRect(Mix[abs(r * 2 + k) % 4], Offset(left + k * cell, r * rh), Size(cell * 0.9f, rh * 0.9f))
        }
    }
    drawRect(Color.White, Offset(left - 2 * density, 0f), Size(1.5f * density, h))
    drawRect(Color.White, Offset(left + pw, 0f), Size(1.5f * density, h))
    for (k in 0..4) drawRect(Gold, Offset(left - 4 * density, k * (h - 3 * density) / 4), Size(pw + 8 * density, 3 * density))

    val c = minOf(w, 28 * density) / 7
    val y = (h * (1f - level) - 3 * c).coerceIn(0f, (h - 8 * c).coerceAtLeast(0f))
    val frame = CLIMB[(level * 16).toInt() and 1]
    // чёрная подложка, чтобы фигурка читалась поверх цветных клеток
    frame.forEachIndexed { r, row -> row.forEachIndexed { k, ch ->
        if (ch != '.') drawRect(Color.Black, Offset((w - 7 * c) / 2 + (k - 0.35f) * c, y + (r - 0.35f) * c), Size(c * 1.7f, c * 1.7f))
    } }
    man(frame, (w - 7 * c) / 2, y, c)
}
