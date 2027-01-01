package com.example.neuplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp

private val PAPER = Color(0xFFF4F1EA)
private val RED = Color(0xFFD9342B)
private val SPECTRUM = listOf(Color(0xFF1E5BFF), Color(0xFFB45CF0), Color(0xFFFF4A3D), Color(0xFFFFC56B), Color.White)

private fun DrawScope.write(s: String, x: Float, y: Float, sizePx: Float, color: Color, mono: Boolean = true, max: Float = 0f) {
    val p = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.color = color.toArgb(); p.textSize = sizePx
    if (mono) p.typeface = android.graphics.Typeface.MONOSPACE
    val t = if (max > 0f) android.text.TextUtils.ellipsize(s, p, max, android.text.TextUtils.TruncateAt.END).toString() else s
    drawContext.canvas.nativeCanvas.drawText(t, x, y, p)
}

/** Шкала громкости как на марке: перекрестие, тонкая спектральная полоса, деления и квадрат. */
fun DrawScope.gaugeVolume(level: Float, grab: Boolean) {
    val d = density
    val x = 13f * d
    val top = 14f * d
    val bottom = size.height - 12f * d
    val y = bottom - (bottom - top) * level
    val dim = Color.White.copy(alpha = 0.35f)
    drawLine(dim, Offset(x - 8 * d, 6 * d), Offset(x + 8 * d, 6 * d), d * 0.8f)
    drawLine(dim, Offset(x, 0f), Offset(x, top), d * 0.8f)
    drawLine(dim, Offset(x, top), Offset(x, bottom), d * 0.8f)
    val bar = if (grab) 6f * d else 4f * d
    drawRect(Brush.verticalGradient(SPECTRUM, startY = top, endY = bottom), Offset(x - bar / 2, y), Size(bar, bottom - y))
    for (i in 0..10) {
        val t = top + (bottom - top) * i / 10
        drawLine(dim, Offset(x + 6 * d, t), Offset(x + (if (i % 5 == 0) 11 else 9) * d, t), d * 0.8f)
    }
    drawRect(Color.White, Offset(x - 2.5f * d, size.height - 5 * d), Size(5 * d, 5 * d))
}

private fun DrawScope.target(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, c, style = Stroke(1f))
    drawLine(color, c - Offset(r * 1.4f, 0f), c + Offset(r * 1.4f, 0f), 1f)
    drawLine(color, c - Offset(0f, r * 1.4f), c + Offset(0f, r * 1.4f), 1f)
}

private fun DrawScope.dots(x: Float, y: Float, step: Float, color: Color) {
    for (i in 0..3) for (j in 0..5) drawCircle(color, 1.2f, Offset(x + (i - 1.5f) * step, y + j * step))
}

/** Обложка-марка: зубчатый край, номинал, печать; по бокам тонкая приборная графика. */
@Composable
fun StampCover(art: Painter, filter: ColorFilter?, modifier: Modifier) {
    val bg = Look.colors.bg
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val big = w > 150.dp.toPx()
        val sw = w * if (big) 0.64f else 0.76f
        val l = (w - sw) / 2
        drawRect(PAPER, Offset(l, 0f), Size(sw, h))
        val pad = w * 0.028f
        cover(art, filter, (l + pad) / w, pad / h, (l + sw - pad) / w, 1f - pad / h)
        val r = w * 0.012f
        val nx = (sw / (r * 3.3f)).toInt().coerceAtLeast(1)
        for (i in 0..nx) for (y in listOf(0f, h)) drawCircle(bg, r, Offset(l + sw * i / nx, y))
        val ny = (h / (r * 3.3f)).toInt().coerceAtLeast(1)
        for (i in 0..ny) for (x in listOf(l, l + sw)) drawCircle(bg, r, Offset(x, h * i / ny))
        if (!big) return@Canvas
        val ix = l + pad * 2.2f
        write("HI-FI", l + sw - pad - w * 0.15f, h * 0.085f, w * 0.055f, Color.White)
        drawLine(Color.White, Offset(ix, h * 0.05f), Offset(ix, h * 0.11f), 1.5f)
        drawCircle(Color.White, w * 0.012f, Offset(ix, h * 0.135f), style = Stroke(1.5f))
        write("音", ix - w * 0.022f, h * 0.19f, w * 0.045f, Color.White, false)
        write("楽", ix - w * 0.022f, h * 0.24f, w * 0.045f, Color.White, false)
        drawLine(Color.White, Offset(ix, h * 0.26f), Offset(ix, h * 0.34f), 1.5f)
        drawRect(RED, Offset(l + sw - pad - w * 0.075f, h - pad - w * 0.075f), Size(w * 0.055f, w * 0.055f))
        val c = Color.White.copy(alpha = 0.45f)
        val lx = l / 2
        val rx = w - l / 2
        target(Offset(lx, h * 0.07f), w * 0.018f, c)
        dots(lx, h * 0.46f, w * 0.022f, c)
        drawRect(c, Offset(lx - w * 0.025f, h * 0.62f), Size(w * 0.05f, w * 0.05f), style = Stroke(1f))
        write("neu", lx - w * 0.06f, h * 0.91f, w * 0.045f, Color.White, false)
        write("player", lx - w * 0.06f, h * 0.96f, w * 0.045f, Color.White, false)
        target(Offset(rx, h * 0.07f), w * 0.042f, c)
        drawLine(c, Offset(rx, h * 0.15f), Offset(rx, h * 0.23f), 1f)
        for (i in 0..3) drawRect(Color.White, Offset(rx - i - 1f, h * (0.24f + i * 0.018f)), Size(2f * i + 2f, 2f * i + 2f))
        for (i in 0..5) drawRect(c, Offset(rx - w * 0.025f, h * (0.36f + i * 0.012f)), Size(w * 0.05f, if (i < 3) 4f else 1.5f))
        dots(rx, h * 0.52f, w * 0.022f, c)
        drawLine(c, Offset(rx, h * 0.68f), Offset(rx, h * 0.86f), 1f)
        write("再", rx - w * 0.02f, h * 0.90f, w * 0.04f, Color.White, false)
        write("生", rx - w * 0.02f, h * 0.94f, w * 0.04f, Color.White, false)
        drawCircle(RED, w * 0.008f, Offset(rx, h * 0.975f))
    }
}

/** Карточка-билет: обложка с россыпью моноширинных знаков, тёмная плашка, голографический квадрат. */
@Composable
fun CardCover(art: Painter, title: String, filter: ColorFilter?, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(4.dp))) {
        val w = size.width
        val h = size.height
        cover(art, filter, 0f, 0f, 1f, 0.62f)
        val rnd = kotlin.random.Random(title.hashCode())
        val set = "XI8#M/_0H4S"
        val step = w * 0.055f
        repeat(18) {
            val x = rnd.nextInt(15) * step
            val y = rnd.nextInt(14) * h * 0.04f
            val cols = 1 + rnd.nextInt(5)
            val rows = 1 + rnd.nextInt(3)
            drawRect(Color.White.copy(alpha = 0.10f), Offset(x, y), Size(cols * step, rows * h * 0.04f))
            for (row in 0 until rows) write(String(CharArray(cols) { set[rnd.nextInt(set.length)] }),
                x, y + (row + 0.85f) * h * 0.04f, w * 0.06f, Color.White.copy(alpha = 0.85f))
        }
        val n = w * 0.05f
        val t = h * 0.585f
        val panel = Path().apply {
            moveTo(0f, t + n); lineTo(n, t); lineTo(w - n, t); lineTo(w, t + n); lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(panel, Color(0xFF262221))
        write(title, w * 0.07f, h * 0.70f, w * 0.12f, Color.White, false, w * 0.86f)
        write("NEUPLAYER", w * 0.07f, h * 0.785f, w * 0.07f, Color.White)
        drawLine(Color.White.copy(alpha = 0.15f), Offset(w * 0.07f, h * 0.825f), Offset(w * 0.93f, h * 0.825f), 1f)
        write("#" + (title.hashCode() and 0xFFFFF).toString().padStart(6, '0'), w * 0.07f, h * 0.89f, w * 0.065f, Color.White.copy(alpha = 0.4f))
        val s = w * 0.15f
        val o = Offset(w * 0.93f - s, h - s - w * 0.06f)
        drawRect(Brush.linearGradient(listOf(Color(0xFFE9C8FF), Color(0xFF9EF6FF), Color(0xFFF7F53A), Color(0xFFFFD8A8)), o, o + Offset(s, s)), o, Size(s, s))
        for ((i, k) in listOf(0.3f, 0.6f, 0.45f).withIndex())
            drawRect(Color(0x66205040), o + Offset(s * (0.24f + i * 0.2f), s * (0.8f - k)), Size(s * 0.11f, s * k))
    }
}
