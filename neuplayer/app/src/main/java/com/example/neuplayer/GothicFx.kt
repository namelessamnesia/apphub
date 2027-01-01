package com.example.neuplayer

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Волны и рамка для тем «Замок», «Руины» и «Зелёный рыцарь». Все рисуют только цветами текущей темы.

/** Общие буферы: рисование идёт по одному кадру за раз, поэтому память на каждый кадр не выделяется. */
private object Gx {
    val outer = Path()
    val inner = Path()
    val line = Path()
    val mark = Path()
    val bx = FloatArray(64)
    val by = FloatArray(64)
    val dots = Array(16) { FloatArray(2 * 3000) }
    val dotN = IntArray(16)
    val dotWidth = floatArrayOf(1.0f, 1.9f, 2.6f, 3.3f)
    val paint = android.graphics.Paint().apply { isAntiAlias = true; strokeCap = android.graphics.Paint.Cap.ROUND }
}

private fun Colorway.ec(i: Int): Color = echo[i.coerceIn(0, echo.size - 1)]

/** Силуэт громкости, зеркальный относительно оси; `k` сжимает его к оси. */
private fun silhouette(p: Path, amps: FloatArray, w: Float, cy: Float, half: Float, k: Float) {
    p.reset()
    val n = amps.size
    p.moveTo(0f, cy)
    for (i in 0 until n) p.lineTo((i + 0.5f) * w / n, cy - amps[i].coerceIn(0.06f, 1f) * half * k)
    p.lineTo(w, cy)
    for (i in n - 1 downTo 0) p.lineTo((i + 0.5f) * w / n, cy + amps[i].coerceIn(0.06f, 1f) * half * k)
    p.close()
}

// ── Штриховка: гравёрные штрихи внутри силуэта, в самом громком — перекрёстные ──

/** Перемотка «Штриховка»: пройденная часть яркая, остальная приглушённая; высота — громкость трека. */
internal fun DrawScope.hatch(amps: FloatArray, est: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 4f * d
    val px = w * est
    val c = Look.colors
    silhouette(Gx.outer, amps, w, cy, half, 1f)
    silhouette(Gx.inner, amps, w, cy, half, 0.55f)
    val slope = h * 0.75f
    val gap = 3.3f * d
    for (part in 0..1) {
        val al = if (part == 0) 1f else 0.3f
        clipRect(left = if (part == 0) 0f else px, right = if (part == 0) px else w) {
            clipPath(Gx.outer) {
                var x = -slope
                while (x < w + slope) {
                    drawLine(c.ec(0), Offset(x, h), Offset(x + slope, 0f), 1.15f * d, alpha = al)
                    x += gap
                }
                clipPath(Gx.inner) {
                    var x2 = -slope
                    while (x2 < w + slope) {
                        drawLine(c.ec(1), Offset(x2, 0f), Offset(x2 + slope, h), 0.9f * d, alpha = al * 0.95f)
                        x2 += gap * 1.15f
                    }
                }
            }
            drawPath(Gx.outer, c.ink, alpha = if (part == 0) 0.95f else 0.3f, style = Stroke(1f * d))
        }
    }
}

// ── Плющ: две вьющиеся линии с петлями, петли растут с громкостью ──

private fun DrawScope.strand(
    amps: FloatArray, est: Float, period: Float, phase: Float, ryK: Float,
    color: Color, width: Float, berries: Color?
) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 4f * d
    val px = w * est
    val steps = 16
    val loops = (w / period).toInt() + 4
    val p = Gx.line
    p.reset()
    var nb = 0
    for (j in -steps until loops * steps) {
        val th = j.toFloat() / steps * 2f * PI.toFloat() + phase
        val xb = j.toFloat() / steps * period
        val a = amps[((xb / w) * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0f, 1f)
        val ry = half * (0.12f + 0.88f * a) * ryK
        val rx = min(ry * 0.55f, 7.5f * d)
        val x = xb - rx * sin(th)
        val y = cy - ry * cos(th)
        if (j == -steps) p.moveTo(x, y) else p.lineTo(x, y)
        // ягодка на вершине каждой петли
        if (berries != null && j >= 0 && j % steps == 0 && nb < Gx.bx.size) {
            Gx.bx[nb] = x
            Gx.by[nb] = y
            nb++
        }
    }
    for (part in 0..1) {
        val al = if (part == 0) 1f else 0.3f
        clipRect(left = if (part == 0) 0f else px, right = if (part == 0) px else w) {
            drawPath(p, color, alpha = al, style = Stroke(width * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (berries != null) {
                for (i in 0 until nb) {
                    drawCircle(berries, 1.5f * d, Offset(Gx.bx[i], Gx.by[i]), alpha = al)
                }
            }
        }
    }
}

/** Перемотка «Плющ»: дальняя жила — второй цвет, ближняя — главный; ромб на месте воспроизведения. */
internal fun DrawScope.ivy(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val c = Look.colors
    val cy = size.height / 2f
    val px = size.width * est
    strand(amps, est, 21f * d, 1.3f, 0.82f, c.accent2, 1.4f, null)
    strand(amps, est, 15f * d, 0f, 1f, c.accent, 1.3f, c.ink)
    val rr = (5f + 4f * live.coerceIn(0f, 1f)) * d
    val m = Gx.mark
    m.reset()
    m.moveTo(px, cy - rr)
    m.lineTo(px + rr * 0.6f, cy)
    m.lineTo(px, cy + rr)
    m.lineTo(px - rr * 0.6f, cy)
    m.close()
    drawPath(m, c.bg)
    drawPath(m, c.ink, style = Stroke(1.2f * d))
}

// ── Растр: печатная сетка точек, ядро крупное и яркое, к краям точки мельчают ──

/** Перемотка «Растр»: сетка под 45°, размер точки — близость к оси, цвет — полоса «эха» от ядра к краю. */
internal fun DrawScope.printDots(amps: FloatArray, est: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 3f * d
    val c = Look.colors
    val step = 3.5f * d
    val rows = (h / step).toInt().coerceAtLeast(2)
    val cols = (w / step).toInt() + 1
    val n = Gx.dotN
    n.fill(0)
    for (r in 0 until rows) {
        val y = (r + 0.5f) * h / rows
        val shift = if (r % 2 == 0) 0f else 0.5f
        for (k in 0 until cols) {
            val x = (k + 0.5f + shift) * step
            if (x > w) continue
            val a = amps[((x / w) * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0f, 1f)
            val ext = a * half
            if (ext < 0.5f * d) continue
            val dist = abs(y - cy) / ext
            if (dist > 1f) continue
            val s = 1f - dist.pow(1.4f)
            if (s < 0.06f) continue
            val sz = if (s < 0.25f) 0 else if (s < 0.5f) 1 else if (s < 0.75f) 2 else 3
            val band = if (dist < 0.3f) 0 else if (dist < 0.6f) 1 else if (dist < 0.85f) 2 else 3
            val b = band * 4 + sz
            val at = n[b]
            if (at + 2 <= Gx.dots[b].size) {
                Gx.dots[b][at] = x
                Gx.dots[b][at + 1] = y
                n[b] = at + 2
            }
        }
    }
    val cv = drawContext.canvas.nativeCanvas
    val pt = Gx.paint
    // сначала всё приглушённо, потом пройденная часть поверх яркой
    for (pass in 0..1) {
        cv.save()
        if (pass == 1) cv.clipRect(0f, 0f, w * est, h)
        for (b in 0 until 16) {
            if (n[b] == 0) continue
            pt.strokeWidth = Gx.dotWidth[b % 4] * d
            pt.color = c.ec(b / 4).copy(alpha = if (pass == 0) 0.3f else 1f).toArgb()
            cv.drawPoints(Gx.dots[b], 0, n[b], pt)
        }
        cv.restore()
    }
}

// ── Рамка экрана ──

private fun Path.inkStar(x: Float, y: Float, r: Float) {
    moveTo(x, y - r)
    cubicTo(x, y, x, y, x + r * .7f, y)
    cubicTo(x, y, x, y, x, y + r)
    cubicTo(x, y, x, y, x - r * .7f, y)
    cubicTo(x, y, x, y, x, y - r)
    close()
}

private fun Path.rhomb(x: Float, y: Float, r: Float) {
    moveTo(x, y - r)
    lineTo(x + r, y)
    lineTo(x, y + r)
    lineTo(x - r, y)
    close()
}

/**
 * Рамка экрана и плёночное зерно в готических темах.
 * «Замок» — тонкие линии по бокам со звёздами, как на архивных плакатах; «Руины» — розовая рамка с ромбами в углах;
 * «Зелёный рыцарь» — двойная рамка, как на афише. В остальных темах ничего не рисует.
 */
fun Modifier.gothicFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(19)
    val dust = List(1700) { Offset(r.nextFloat() * w, r.nextFloat() * h) }
    val stars = Path()
    var sy = 120f * d
    while (sy < h) {
        stars.inkStar(7f * d, sy, 5.5f * d)
        stars.inkStar(w - 7f * d, sy + 55f * d, 5.5f * d)
        sy += 110f * d
    }
    val corners = Path()
    corners.rhomb(6f * d, 6f * d, 4f * d)
    corners.rhomb(w - 6f * d, 6f * d, 4f * d)
    corners.rhomb(6f * d, h - 6f * d, 4f * d)
    corners.rhomb(w - 6f * d, h - 6f * d, 4f * d)
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        when (c.fx) {
            "castle" -> {
                drawLine(c.text.copy(alpha = 0.16f), Offset(7f * d, 60f * d), Offset(7f * d, h), d)
                drawLine(c.text.copy(alpha = 0.16f), Offset(w - 7f * d, 60f * d), Offset(w - 7f * d, h), d)
                drawPath(stars, c.accent, alpha = 0.85f)
            }
            "ruins" -> {
                drawRect(c.accent.copy(alpha = 0.5f), Offset(6f * d, 6f * d), Size(w - 12f * d, h - 12f * d), style = Stroke(d))
                drawPath(corners, c.accent, alpha = 0.9f)
            }
            "greenknight" -> {
                drawRect(c.accent.copy(alpha = 0.38f), Offset(5f * d, 5f * d), Size(w - 10f * d, h - 10f * d), style = Stroke(d))
                drawRect(c.accent.copy(alpha = 0.18f), Offset(9f * d, 9f * d), Size(w - 18f * d, h - 18f * d), style = Stroke(d))
            }
            else -> return@onDrawWithContent
        }
        drawPoints(dust, PointMode.Points, c.text.copy(alpha = 0.07f), strokeWidth = 1.1f * d)
    }
}
