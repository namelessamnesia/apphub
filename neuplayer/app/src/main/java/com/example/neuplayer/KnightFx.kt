package com.example.neuplayer

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.min
import kotlin.math.roundToInt

// Тема «Рыцарь»: всё в два цвета, полутона — упорядоченным дизерингом (матрица Байера)

private val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private val brushes = HashMap<Long, ShaderBrush>()

/** Плитка из точек: level от 0 до 16, cell — размер точки в пикселях. */
private fun DrawScope.dots(level: Int, color: Color = Color.White): ShaderBrush {
    val cell = (1.5f * density).roundToInt().coerceAtLeast(2)
    return brushes.getOrPut(color.toArgb().toLong() * 10000 + level * 50 + cell) {
        val n = 4 * cell
        val px = IntArray(n * n) { i ->
            if (bayer[(i / n / cell) * 4 + (i % n) / cell] < level) color.toArgb() else 0
        }
        ShaderBrush(ImageShader(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
}

/** Обложка в один бит. */
fun dither1bit(src: Bitmap): Bitmap {
    val n = 240
    val small = Bitmap.createScaledBitmap(src.copy(Bitmap.Config.ARGB_8888, false), n, n, true)
    val px = IntArray(n * n)
    small.getPixels(px, 0, n, 0, 0, n, n)
    for (i in px.indices) {
        val p = px[i]
        val lum = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10
        val boosted = (lum - 128) * 13 / 10 + 128
        px[i] = if (boosted > bayer[((i / n) and 3) * 4 + ((i % n) and 3)] * 16 + 8) -1 else 0xFF000000.toInt()
    }
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
}

/** Лежащий рыцарь как на надгробии: голова слева, в ногах пёс. x — доли ширины, y — доли роста вверх от плиты. */
private fun knightPath(w: Float, base: Float, kh: Float) = Path().apply {
    fun x(v: Float) = v * w
    fun y(v: Float) = base - v * kh
    fun l(a: Float, b: Float) = lineTo(x(a), y(b))
    fun q(a: Float, b: Float, c: Float, d: Float) = quadraticTo(x(a), y(b), x(c), y(d))
    moveTo(x(.005f), y(0f))
    l(.005f, .18f); q(.02f, .3f, .06f, .25f) // подушка
    cubicTo(x(.035f), y(.55f), x(.06f), y(.82f), x(.11f), y(.82f)) // шлем
    cubicTo(x(.16f), y(.82f), x(.18f), y(.66f), x(.17f), y(.48f))
    l(.19f, .38f)
    cubicTo(x(.2f), y(.72f), x(.255f), y(.76f), x(.27f), y(.58f)) // наплечник
    q(.31f, .78f, .345f, .66f) // грудь
    l(.36f, 1f); l(.39f, .64f) // сложенные ладони
    q(.42f, .54f, .46f, .44f)
    l(.49f, .55f); l(.53f, .45f) // пояс
    q(.58f, .54f, .63f, .46f)
    q(.66f, .74f, .70f, .44f) // наколенник
    l(.865f, .3f); l(.89f, .32f); l(.905f, .8f) // носок сапога
    q(.94f, .56f, .935f, .24f)
    q(.955f, .56f, .975f, .52f); l(.985f, .62f); l(.995f, .4f); l(.995f, 0f) // пёс
    close()
}

/** Перемотка по лежащему рыцарю: сыгранная часть белая, впереди — редкая точка; штрихи под плитой — громкость. */
internal fun DrawScope.knightWave(amps: FloatArray, est: Float) {
    val d = density
    val w = size.width
    val base = size.height - 28f * d
    val kh = base - 6f * d
    val px = w * est
    val body = knightPath(w, base, kh)
    drawPath(body, dots(4), style = Stroke(8f * d))
    drawPath(body, dots(6))
    drawPath(body, Color.White, alpha = 0.55f, style = Stroke(d))
    clipRect(right = px) {
        drawPath(body, Color.White)
        clipRect(top = base - kh * .26f) { drawPath(body, dots(5, Color.Black)) }
    }
    // доспех: забрало, ворот, рука, пояс, поножи, меч вдоль тела
    fun cut(x0: Float, y0: Float, x1: Float, y1: Float, t: Float = 1.6f) =
        drawLine(Color.Black, Offset(x0 * w, base - y0 * kh), Offset(x1 * w, base - y1 * kh), t * d)
    cut(.11f, .64f, .172f, .62f, 2.4f); cut(.09f, .78f, .09f, .3f, 1.2f)
    cut(.19f, .38f, .2f, 0f); cut(.235f, .5f, .29f, .24f); cut(.29f, .24f, .365f, .66f)
    cut(.455f, .44f, .455f, 0f); cut(.485f, .44f, .485f, 0f)
    cut(.63f, .46f, .635f, 0f); cut(.70f, .44f, .70f, 0f); cut(.875f, .3f, .875f, 0f)
    cut(.40f, .17f, .82f, .17f, 2.2f); cut(.42f, .32f, .42f, .03f, 2.2f); cut(.375f, .17f, .40f, .17f, 4f)
    // плита и громкость
    drawRect(Color.White, Offset(0f, base + d), Size(w, 2f * d))
    val step = 4f * d
    var x = 0f
    while (x < w) {
        val a = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.08f, 1f)
        drawRect(if (x <= px) SolidColor(Color.White) else dots(6), Offset(x, base + 5f * d), Size(2.6f * d, a * 22f * d))
        x += step
    }
    // чёрный кант под белой чертой позиции, чтобы она читалась на белом
    drawLine(Color.Black, Offset(px, 0f), Offset(px, size.height), 5f * d)
}

/** Громкость — меч остриём вверх: клинок заливается белым до уровня. */
internal fun DrawScope.swordVolume(level: Float) {
    val d = density
    val x = size.width / 2f
    val h = size.height
    val guard = h - 40f * d
    val tip = 2f * d
    val half = min(size.width * .24f, 7f * d)
    val blade = Path().apply {
        moveTo(x - half, guard); lineTo(x - half, tip + 20f * d); lineTo(x, tip)
        lineTo(x + half, tip + 20f * d); lineTo(x + half, guard); close()
    }
    drawPath(blade, dots(4))
    val top = guard - (guard - tip) * level
    clipRect(top = top) { drawPath(blade, Color.White) }
    drawPath(blade, Color.White, style = Stroke(1.2f * d))
    drawLine(Color.Black, Offset(x, tip + 22f * d), Offset(x, guard), 1.4f * d)
    val gw = min(size.width, 30f * d)
    drawRect(Color.White, Offset(x - gw / 2, guard), Size(gw, 5f * d))
    drawRect(dots(9), Offset(x - 3.5f * d, guard + 5f * d), Size(7f * d, 22f * d))
    drawCircle(Color.White, 6.5f * d, Offset(x, h - 8f * d))
    drawCircle(Color.Black, 2.2f * d, Offset(x, h - 8f * d))
}

/** Экран: зерно, боковые «штрихкоды» и трава из точек внизу, как на плакате. */
internal fun DrawScope.knightFrame() {
    val d = density
    val w = size.width
    val h = size.height
    drawRect(dots(1), alpha = 0.12f)
    var i = 0
    var y = 0f
    while (y < h) {
        for (col in 0..1) {
            if ((i * 7 + col * 3) % 5 < 3) {
                val brush = if ((i + col) % 3 == 0) dots(8) else SolidColor(Color.White)
                drawRect(brush, Offset(col * 5f * d, y), Size(3f * d, 14f * d), alpha = 0.8f)
                drawRect(brush, Offset(w - 3f * d - col * 5f * d, y + 7f * d), Size(3f * d, 14f * d), alpha = 0.8f)
            }
        }
        y += 14f * d
        i++
    }
    var x = 0f
    var k = 0
    while (x < w) {
        val tall = (4 + (k * 37) % 11) * d
        drawRect(dots(9), Offset(x, h - tall), Size(2f * d, tall))
        x += 2.5f * d
        k++
    }
}
