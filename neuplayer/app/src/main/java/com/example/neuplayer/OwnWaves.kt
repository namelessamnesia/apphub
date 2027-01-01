package com.example.neuplayer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Свои волны тем: рисуются кодом, позицию показывают сами. */

private fun peak(a: FloatArray, i: Int, n: Int): Float {
    var m = 0f
    for (k in i * a.size / n until (i + 1) * a.size / n) m = maxOf(m, a[k])
    return m.coerceAtMost(1f)
}

/** «Обсидиан»: осколки чёрного стекла с гранями; сыгранные ловят свет по кромке. */
fun DrawScope.obsidianShards(a: FloatArray, est: Float) {
    val n = 24
    val step = size.width / n
    val cy = size.height / 2f
    for (i in 0 until n) {
        val x = (i + 0.5f) * step
        val h = (0.1f + 0.9f * peak(a, i, n)) * cy * 0.95f
        val lean = step * 0.35f * sin(i * 2.4f)
        val top = Offset(x + lean, cy - h)
        val bottom = Offset(x - lean, cy + h * 0.8f)
        val left = Offset(x - step * 0.46f, cy + step * 0.3f * sin(i * 1.7f))
        val right = Offset(x + step * 0.46f, cy - step * 0.3f * sin(i * 3.1f))
        val played = x <= est * size.width
        fun face(side: Offset, color: Color) = drawPath(Path().apply {
            moveTo(top.x, top.y); lineTo(side.x, side.y); lineTo(bottom.x, bottom.y); close()
        }, color)
        face(left, if (played) Color(0xFF8E9097) else Color(0xFF1C1D20))
        face(right, if (played) Color(0xFF26272B) else Color(0xFF0E0E10))
        drawLine(if (played) Color.White else Color(0xFF4A4C52), top, left, density)
        drawLine(Color(0xFF4A4C52), top, bottom, density * 0.6f)
    }
    drawLine(Color.White, Offset(est * size.width, 0f), Offset(est * size.width, size.height), density)
}

/** «Ночь · красная»: линии рельефа, вершины растут с громкостью; позиция — жёлтая метка приводки. */
fun DrawScope.nightRelief(a: FloatArray, est: Float, t: Float) {
    val c = Look.colors
    val w = size.width
    val lines = 9
    val pts = 96
    for (l in 0 until lines) {
        val base = size.height * (0.35f + 0.63f * l / (lines - 1))
        val lift = size.height * 0.34f * (1f - abs(l - 4) / 7f)
        fun path(from: Int, to: Int) = Path().apply {
            for (i in from..to) {
                val x = w * i / pts
                val k = (i * a.size / pts).coerceIn(0, a.size - 1)
                val v = (a[maxOf(k - 1, 0)] + a[k] + a[minOf(k + 1, a.size - 1)]) / 3f
                val y = base - v * lift + sin(i * 0.45f + l * 1.3f + t * 0.6f) * 2f * density
                if (i == from) moveTo(x, y) else lineTo(x, y)
            }
        }
        val cut = (est * pts).toInt().coerceIn(0, pts)
        drawPath(path(0, cut), if (l % 4 == 0) c.accent2 else c.accent, style = Stroke(1.3f * density))
        drawPath(path(cut, pts), c.accent.copy(alpha = 0.28f), style = Stroke(density))
    }
    val p = Offset(est * w, size.height * 0.16f)
    val r = 6f * density
    drawCircle(c.accent2, r, p, style = Stroke(1.4f * density))
    drawLine(c.accent2, Offset(p.x - r * 1.8f, p.y), Offset(p.x + r * 1.8f, p.y), 1.2f * density)
    drawLine(c.accent2, Offset(p.x, p.y - r * 1.8f), Offset(p.x, size.height), 1.2f * density)
}

private val typePaint = android.graphics.Paint().apply {
    isAntiAlias = true; typeface = android.graphics.Typeface.MONOSPACE; textAlign = android.graphics.Paint.Align.CENTER
}

/** «Ночь · ч/б»: столбцы машинописных знаков; на позиции инверсная колонка. */
fun DrawScope.nightType(a: FloatArray, est: Float) {
    val n = 34
    val rows = 9
    val cw = size.width / n
    val rh = size.height / rows
    val glyphs = "SLEEPINTHENIGHT0379/+×•:"
    val cur = (est * n).toInt().coerceIn(0, n - 1)
    typePaint.textSize = minOf(rh, cw * 1.5f)
    drawRect(Look.colors.text, Offset(cur * cw, 0f), Size(cw, size.height))
    for (i in 0 until n) {
        val count = (1 + peak(a, i, n) * (rows - 1)).toInt()
        for (r in 0 until count) {
            val color = when {
                i == cur -> Look.colors.bg
                i < cur -> Look.colors.text
                else -> Look.colors.textFaint
            }
            typePaint.color = color.toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                glyphs[(i * 7 + r * 5) % glyphs.length].toString(),
                (i + 0.5f) * cw, size.height - r * rh - rh * 0.2f, typePaint
            )
        }
    }
}

/** «Индиго»: стая птиц; размах крыльев по громкости, сыгранные машут. */
fun DrawScope.birdFlock(a: FloatArray, est: Float, t: Float) {
    val c = Look.colors
    val n = 22
    val step = size.width / n
    fun bird(x: Float, y: Float, s: Float, flap: Float, color: Color, width: Float) {
        for (side in listOf(-1f, 1f)) drawPath(Path().apply {
            moveTo(x, y)
            quadraticBezierTo(x + side * s * 0.45f, y - s * flap, x + side * s, y - s * flap * 0.35f)
        }, color, style = Stroke(width, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
    for (i in 0 until n) {
        val x = (i + 0.5f) * step
        val v = peak(a, i, n)
        val y = size.height / 2f + sin(i * 1.9f) * size.height * 0.22f
        val played = x <= est * size.width
        val flap = if (played) 0.55f + 0.35f * sin(t * 5f + i) else 0.3f
        bird(x, y, step * (0.3f + v * 0.9f), flap, if (played) c.accent else c.textFaint, (1f + 2.5f * v) * density)
    }
    bird(est * size.width, size.height / 2f, step * 1.8f, 0.6f + 0.4f * sin(t * 7f), c.text, 3.5f * density)
}

/** «Сила природы»: пиксельные клетки с точками; на позиции пиксельный мотылёк. */
fun DrawScope.pixelMoth(a: FloatArray, est: Float, t: Float) {
    val c = Look.colors
    val cell = size.height / 11f
    val n = (size.width / cell).toInt()
    val cw = size.width / n
    val cy = size.height / 2f
    for (i in 0 until n) {
        val half = (peak(a, i, n) * 5f).toInt()
        val played = (i + 0.5f) * cw <= est * size.width
        for (r in -half..half) {
            val o = Offset(i * cw, cy + r * cell - cell / 2f)
            val mid = Offset(o.x + cw / 2f, o.y + cell / 2f)
            if (played) {
                drawRect(c.text, o, Size(cw - density, cell - density))
                if ((i + r) % 2 == 0) drawCircle(c.bg, cell * 0.18f, mid)
            } else drawCircle(c.textFaint, cell * 0.16f, mid)
        }
    }
    val wing = arrayOf("XX...XX", "XXX.XXX", ".XXXXX.", "..XXX..", ".XX.XX.")
    val p = cell * 0.8f
    val open = 0.55f + 0.45f * abs(sin(t * 4f))
    for ((r, row) in wing.withIndex()) for ((k, ch) in row.withIndex()) if (ch == 'X')
        drawRect(c.accent, Offset(est * size.width + (k - 3.5f) * p * open, cy + (r - 2.5f) * p), Size(p * open, p))
}

/** «Нагорье»: растровая дымка крыла; крупнее точки там, где громче. */
fun DrawScope.wingHaze(a: FloatArray, est: Float, t: Float) {
    val c = Look.colors
    val gap = size.height / 12f
    val n = (size.width / gap).toInt()
    val cw = size.width / n
    for (i in 0 until n) {
        val v = peak(a, i, n)
        val x = (i + 0.5f) * cw
        val played = x <= est * size.width
        for (r in 0 until 12) {
            val y = (r + 0.5f) * gap + sin(i * 0.3f + t) * 3f * density
            val d = abs(y - size.height / 2f - sin(i * 0.17f) * gap) / (size.height / 2f * (0.2f + v))
            if (d >= 1f) continue
            val color = if (!played) c.textFaint else if ((i * 3 + r * 7) % 5 == 0) c.text else c.accent
            drawCircle(color, gap * 0.52f * (1f - d * d), Offset(x + (r % 2) * cw / 2f, y))
        }
    }
    val o = Offset(est * size.width, size.height / 2f)
    drawCircle(Brush.radialGradient(listOf(Color.White, c.accent.copy(alpha = 0f)), o, gap * 2.5f), gap * 2.5f, o)
}

/** «Библия природы»: пиксельные ростки; сыгранные зеленеют и цветут крестиками. */
fun DrawScope.herbarium(a: FloatArray, est: Float) {
    val c = Look.colors
    val n = 26
    val cw = size.width / n
    val p = cw / 3f
    val ground = size.height - p
    for (i in 0 until n) {
        val x = i * cw + p
        val rows = (2 + peak(a, i, n) * ((ground / p) - 5)).toInt()
        val played = i * cw <= est * size.width
        val green = if (played) c.accent else c.textFaint
        for (r in 0 until rows) {
            val y = ground - (r + 1) * p
            drawRect(green, Offset(x, y), Size(p * 0.9f, p * 0.9f))
            if (r % 3 == 1) drawRect(green, Offset(x + if ((r + i) % 2 == 0) p else -p, y - p * 0.5f), Size(p * 0.9f, p * 0.9f))
        }
        val top = Offset(x + p / 2f, ground - (rows + 1.5f) * p)
        val flower = if (played) c.accent2 else c.textFaint
        for (s in listOf(-1f, 1f)) drawLine(flower, Offset(top.x - p, top.y - p * s), Offset(top.x + p, top.y + p * s), density * 1.6f)
    }
    drawLine(c.text, Offset(0f, ground), Offset(size.width, ground), density)
    drawLine(c.text, Offset(est * size.width, 0f), Offset(est * size.width, size.height), density * 1.5f)
}
