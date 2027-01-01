package com.example.neuplayer

import android.graphics.BlurMaskFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private const val GLOW = 0xFF2E9E28.toInt()
private const val LEAF = 0xFF2C7F2A.toInt()
private const val HOT = 0xFFFF4A28.toInt()
private const val RED = 0xFFFF2A08.toInt()
private const val BLACK = 0xFF171312.toInt()

private val pt = Paint()
private var dotsW = 0f
private var dots = FloatArray(0)

/** Зерно: пересчитывается только при смене ширины, поэтому не мерцает. */
internal fun grain(w: Float, h: Float): FloatArray {
    if (w != dotsW) {
        val r = java.util.Random(5)
        dots = FloatArray(3200) { r.nextFloat() * (if (it % 2 == 0) w else h) }
        dotsW = w
    }
    return dots
}

/** Изогнутый шип: вогнутые бока, острый кончик. Обход всех шипов в одну сторону — без дыр на пересечениях. */
private fun Path.thorn(x: Float, y: Float, dx: Float, dy: Float, bw: Float) {
    val s = sign(dy)
    moveTo(x - bw * s, y)
    quadTo(x + dx * .12f - bw * .12f * s, y + dy * .28f, x + dx, y + dy)
    quadTo(x + dx * .25f + bw * .2f * s, y + dy * .3f, x + bw * s, y)
    close()
}

/**
 * Колючая проволока вместо волны: две скрученные жилы, длина шипов — громкость трека,
 * на месте воспроизведения — намотанный узел. В теме «Гравюра» печатается чёрным по красному.
 */
internal fun DrawScope.wire(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 5f * d
    val px = w * est
    val print = Look.colors.fx == "gravure"
    val body = Path()
    val core = Path()
    val a = Path()
    val b = Path()
    fun sway(x: Float) = sin(x / (41f * d)) * 3f * d
    var x = 0f
    while (x <= w + 3f * d) {
        val tw = sin(x / (7f * d)) * 3.2f * d
        if (x == 0f) { a.moveTo(x, cy + tw); b.moveTo(x, cy - tw) }
        else { a.lineTo(x, cy + sway(x) + tw); b.lineTo(x, cy + sway(x) - tw) }
        x += 2.5f * d
    }
    fun barb(bx: Float, by: Float, dx: Float, dy: Float, bw: Float) {
        body.thorn(bx, by, dx, dy, bw)
        core.thorn(bx + dx * .06f, by + dy * .08f, dx * .5f, dy * .58f, bw * .36f)
    }
    val n = (w / (23f * d)).toInt().coerceAtLeast(3)
    for (i in 0 until n) {
        val bx = (i + .5f) * w / n
        val amp = amps[(bx / w * (amps.size - 1)).toInt()].coerceIn(0f, 1f)
        val len = 7f * d + (half - 7f * d) * amp.pow(1.5f)
        val lean = if (i % 2 == 0) 1f else -1f
        val y = cy + sway(bx)
        barb(bx, y, lean * 8f * d, -len * (if (lean > 0) 1f else .7f), 4.6f * d)
        barb(bx + 4f * d, y, -lean * 7f * d, len * (if (lean > 0) .7f else 1f), 4.2f * d)
        if (i % 3 == 1) barb(bx - 2f * d, y, -13f * d, -lean * len * .3f, 3f * d)
    }
    // узел на месте воспроизведения
    val kh = min(13f * d, half * .6f) * (.85f + .3f * live)
    val knot = Path()
    for (k in -2..1) {
        val l = px + k * 5.5f * d
        knot.moveTo(l, cy + kh)
        knot.cubicTo(l - 2f * d, cy - kh * 1.4f, l + 11f * d, cy - kh * 1.4f, l + 6f * d, cy + kh * .9f)
    }
    barb(px - 9f * d, cy, -6f * d, -half, 4.8f * d)
    barb(px + 9f * d, cy, 7f * d, half, 4.8f * d)

    drawIntoCanvas { cv ->
        val c = cv.nativeCanvas
        fun put(p: Path, color: Int, alpha: Float, width: Float, blur: Float = 0f, fill: Boolean = false, dash: Boolean = false) {
            pt.reset()
            pt.isAntiAlias = true
            pt.color = color
            pt.alpha = (alpha * 255).toInt()
            pt.style = if (fill) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
            pt.strokeWidth = width * d
            pt.strokeCap = Paint.Cap.ROUND
            pt.strokeJoin = Paint.Join.ROUND
            if (blur > 0f) pt.maskFilter = BlurMaskFilter(blur * d, BlurMaskFilter.Blur.NORMAL)
            if (dash) pt.pathEffect = DashPathEffect(floatArrayOf(12f * d, 10f * d), 0f)
            c.drawPath(p, pt)
        }
        fun specks(color: Int, width: Float) {
            pt.reset()
            pt.color = color
            pt.strokeWidth = width * d
            c.drawPoints(grain(w, h), pt)
        }
        if (print) {
            pt.reset()
            pt.color = RED
            c.drawRect(0f, 0f, w, h, pt)
            specks(0x99FFC21A.toInt(), 1f)
            // цепочка-орнамент по низу плашки
            var ox = 6f * d
            val ring = Path()
            while (ox < w - 4f * d) { ring.addCircle(ox, h - 4f * d, 2.3f * d, Path.Direction.CW); ox += 6f * d }
            put(ring, BLACK, 1f, .9f)
        }
        for (part in 0..1) {
            c.save()
            if (part == 0) c.clipRect(0f, 0f, px, h) else c.clipRect(px, 0f, w, h)
            val al = if (part == 0) 1f else .38f
            if (print) {
                put(body, BLACK, al, 1f, fill = true)
                put(a, BLACK, al, 3.6f)
                put(b, BLACK, al, 3.6f)
                put(core, RED, al, .7f)
                put(a, RED, al, .8f, dash = true)
            } else {
                put(body, GLOW, al * .8f, 4f, 5f, true)
                put(a, GLOW, al * .8f, 8f, 5f)
                put(body, LEAF, al, 1f, 1.1f, true)
                put(a, LEAF, al, 5f, .8f)
                put(b, LEAF, al, 5f, .8f)
                put(core, HOT, al, .6f, .8f, true)
                put(a, HOT, al, 1.8f, .5f, dash = true)
                c.save()
                c.clipPath(body)
                specks(0x88101010.toInt(), 1f)
                c.restore()
            }
            c.restore()
        }
        if (print) {
            put(knot, BLACK, 1f, 4.2f)
            put(knot, RED, 1f, 1f)
        } else {
            put(knot, GLOW, .85f, 8f, 5f)
            put(knot, LEAF, 1f, 5f, .7f)
            put(knot, HOT, 1f, 2.2f, .6f)
        }
    }
}

/** Обложки в «Гравюре» — двухкрасочный оттиск: чёрное и красное. */
val redPrint: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            .38f, .74f, .14f, 0f, -18f,
            .06f, .11f, .02f, 0f, 6f,
            0f, 0f, 0f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

/** Типографская пыль поверх всего экрана в «Гравюре». */
fun Modifier.posterDust(): Modifier = drawWithCache {
    val r = java.util.Random(7)
    fun dot() = Offset(r.nextFloat() * size.width, r.nextFloat() * size.height)
    val fine = List(2600) { dot() }
    val flakes = List(260) { dot() }
    onDrawWithContent {
        drawContent()
        if (Look.colors.fx == "gravure") {
            drawPoints(fine, PointMode.Points, Color(0x2EFFFFFF), strokeWidth = 1.1f * density)
            drawPoints(flakes, PointMode.Points, Color(0x66F4E7D3), strokeWidth = 1.9f * density, cap = StrokeCap.Round)
        }
    }
}
