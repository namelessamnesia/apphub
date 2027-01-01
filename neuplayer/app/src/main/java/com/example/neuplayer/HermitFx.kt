package com.example.neuplayer

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs

// Тема «Отшельник»: трафаретная печать в пять красок
private val inks = intArrayOf(0xFF171514.toInt(), 0xFF5C2A29.toInt(), 0xFF87807A.toInt(), 0xFFD3AC72.toInt(), 0xFFEDE0C0.toInt())
private val gold = Color(0xFFEFC77F)

/** Обложка как оттиск плаката: пять красок и крошка. */
fun screenPrint(src: Bitmap, pal: IntArray = inks): Bitmap {
    val n = 420
    val px = IntArray(n * n)
    Bitmap.createScaledBitmap(src.copy(Bitmap.Config.ARGB_8888, false), n, n, true).getPixels(px, 0, n, 0, 0, n, n)
    val r = java.util.Random(7)
    for (i in px.indices) {
        val p = px[i]
        val lum = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10 + r.nextInt(57) - 28
        px[i] = pal[((lum - 12) / 50).coerceIn(0, 4)]
    }
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
}

private val grain: ShaderBrush by lazy {
    val n = 160
    val r = java.util.Random(3)
    val px = IntArray(n * n) {
        val v = r.nextInt(100)
        if (v < 6) 0x40F0E6CC else if (v < 24) 0x66000000 else 0
    }
    val tile = Bitmap.createScaledBitmap(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888), n * 2, n * 2, false)
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

private fun Path.lanternStar(x: Float, y: Float, r: Float) {
    moveTo(x, y - r * 1.5f)
    quadraticTo(x + r * .14f, y - r * .14f, x + r, y)
    quadraticTo(x + r * .14f, y + r * .14f, x, y + r * 1.5f)
    quadraticTo(x - r * .14f, y + r * .14f, x - r, y)
    quadraticTo(x - r * .14f, y - r * .14f, x, y - r * 1.5f)
    close()
}

/** Перемотка: звезда несёт свет сквозь темноту. Позади тёплая крошка, впереди запёкшийся красный. */
internal fun DrawScope.lanternWave(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 4f * d
    val px = w * est
    val near = ArrayList<Offset>()
    val past = ArrayList<Offset>()
    val ahead = ArrayList<Offset>()
    var x = d
    var i = 0
    while (x < w) {
        val h = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(.08f, 1f) * half
        var y = -h
        var j = 0
        while (y <= h) {
            val k = (i * 73856093) xor (j * 19349663)
            val p = Offset(x + ((k and 7) - 3) * .3f * d, cy + y + ((k shr 3 and 7) - 3) * .3f * d)
            val lit = abs(x - px) < (36f + 30f * live) * d * (.4f + (k shr 6 and 15) / 12f)
            (if (lit) near else if (x < px) past else ahead).add(p)
            y += 2.3f * d
            j++
        }
        x += 3.2f * d
        i++
    }
    drawPoints(ahead, PointMode.Points, Color(0xFF743331), 2f * d, StrokeCap.Round)
    drawPoints(past, PointMode.Points, Color(0xFF9A8C74), 2f * d, StrokeCap.Round)
    drawPoints(near, PointMode.Points, gold, 2f * d, StrokeCap.Round)
    val o = Offset(px, cy)
    drawCircle(Brush.radialGradient(listOf(Color(0x66EFC77F), Color.Transparent), o, 36f * d), 36f * d, o)
    drawPath(Path().apply { lanternStar(px, cy, (11f + 4f * live) * d) }, gold)
}

/** Громкость: крошка светится до звезды. */
internal fun DrawScope.starVolume(level: Float) {
    val d = density
    val x = size.width / 2f
    val h = size.height
    val top = h - 16f * d - (h - 32f * d) * level
    val on = ArrayList<Offset>()
    val off = ArrayList<Offset>()
    var y = 8f * d
    var j = 0
    while (y < h) {
        for (k in -2..2) {
            val n = ((j * 7 + k * 13) and 7) - 3
            (if (y >= top) on else off).add(Offset(x + k * 2.3f * d + n * .25f * d, y + n * .3f * d))
        }
        y += 2.6f * d
        j++
    }
    drawPoints(off, PointMode.Points, Color(0xFF5C2A29), 1.7f * d, StrokeCap.Round)
    drawPoints(on, PointMode.Points, Color(0xFFD3AC72), 1.9f * d, StrokeCap.Round)
    drawPath(Path().apply { lanternStar(x, top, 10f * d) }, gold)
}

/** Луна, башня и зернистая бумага поверх всего экрана. */
internal fun DrawScope.hermitFrame() {
    val d = density
    val w = size.width
    val h = size.height
    drawCircle(Color(0xFFD9B77C), 24f * d, Offset(w + 6f * d, 40f * d))
    drawCircle(Color(0xFF9A7D55), 5f * d, Offset(w - 7f * d, 33f * d))
    drawCircle(Color(0xFF9A7D55), 3f * d, Offset(w - 10f * d, 50f * d))
    val t = h - 170f * d
    val tower = Path().apply {
        moveTo(0f, h)
        lineTo(0f, t)
        for (k in 0..2) {
            val a = k * 9f * d
            lineTo(a, t); lineTo(a + 5f * d, t); lineTo(a + 5f * d, t + 8f * d); lineTo(a + 9f * d, t + 8f * d)
        }
        lineTo(28f * d, t + 22f * d); lineTo(21f * d, t + 30f * d); lineTo(23f * d, h)
        close()
    }
    drawPath(tower, Color(0xFF9A9691), alpha = .4f)
    for (k in 0..3) {
        drawRoundRect(Color(0xFF171514), Offset(8f * d, t + (44f + k * 30f) * d), Size(6f * d, 15f * d), CornerRadius(3f * d))
    }
    drawRect(grain)
}
