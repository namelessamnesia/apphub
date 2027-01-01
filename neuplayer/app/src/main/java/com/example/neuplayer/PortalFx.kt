package com.example.neuplayer

import android.graphics.Bitmap
import android.graphics.Paint
import kotlin.math.abs
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

// Тема «Растр»: плакат из цветных знакомест, букв и белых точек.

const val PORTAL = "portal"

fun isPortal() = Look.colors.fx == PORTAL

private val Pal = intArrayOf(0xFF0B0710.toInt(), 0xFF3B12C8.toInt(), 0xFF7A27C2.toInt(),
    0xFFE8231C.toInt(), 0xFFFF9A00.toInt(), 0xFF96C5BA.toInt())
private const val Letters = "5SXKDBR#?"

/** Обложка как на плакате: клетки по яркости, в клетках буквы, по контурам белые точки. */
private fun raster(source: Bitmap): Bitmap {
    val src = if (source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, false)
    val n = 40
    val side = minOf(src.width, src.height)
    val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    val small = Bitmap.createScaledBitmap(square, n, n, true)
    val out = Bitmap.createBitmap(n * 16, n * 16, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f; textAlign = Paint.Align.CENTER }
    val rnd = java.util.Random(7)
    val level = Array(n) { y -> IntArray(n) { x ->
        val c = small.getPixel(x, y)
        val lum = (0.3f * android.graphics.Color.red(c) + 0.59f * android.graphics.Color.green(c) + 0.11f * android.graphics.Color.blue(c)) / 255f
        (lum * 6).toInt().coerceIn(0, 5)
    } }
    for (y in 0 until n) for (x in 0 until n) {
        val l = level[y][x]
        paint.color = Pal[l]
        canvas.drawRect(x * 16f, y * 16f, x * 16f + 16, y * 16f + 16, paint)
        if (l < 5) {
            paint.color = if (l < 3) 0xFFC9B8FF.toInt() else Pal[0]
            canvas.drawText(Letters[rnd.nextInt(Letters.length)].toString(), x * 16f + 8, y * 16f + 13, paint)
        }
    }
    paint.color = 0xFFFFFFFF.toInt()
    for (y in 0 until n) for (x in 0 until n - 1)
        if (abs(level[y][x] - level[y][x + 1]) >= 3 && rnd.nextInt(3) == 0)
            canvas.drawCircle(x * 16f + 16, y * 16f + 8, 4f + rnd.nextInt(6), paint)
    return out
}

@Composable
fun PortalCover(bitmap: Bitmap?, modifier: Modifier) {
    if (bitmap == null) return
    val art = remember(bitmap) { raster(bitmap).asImageBitmap() }
    Canvas(modifier) { drawImage(art, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())) }
}

/** Волна на чёрной плашке: сыгранное из клеток с буквами, впереди белые точки. */
fun DrawScope.portalWave(amps: FloatArray, est: Float) {
    drawRect(Color(0xFF0B0710))
    val cell = size.height / 8
    val cols = (size.width / cell).toInt().coerceAtLeast(8)
    val cw = size.width / cols
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = cell * 0.8f; textAlign = Paint.Align.CENTER }
    for (i in 0 until cols) {
        val a = amps[i * (amps.size - 1) / (cols - 1)].coerceIn(0f, 1f)
        val lit = (a * 8).roundToInt().coerceIn(1, 8)
        for (r in 0 until lit) {
            val y = size.height - (r + 1) * cell
            val h = ((i * 31 + r * 17) xor (i * r)) and 0x7fffffff
            if (i < est * cols) {
                val k = (1 + (r + h % 3) / 2).coerceAtMost(4)
                drawRect(Color(Pal[k]), Offset(i * cw, y), Size(cw, cell))
                paint.color = if (k < 3) 0xFFC9B8FF.toInt() else Pal[0]
                drawContext.canvas.nativeCanvas.drawText(Letters[h % Letters.length].toString(), i * cw + cw / 2, y + cell * 0.8f, paint)
            } else {
                drawCircle(Color.White, cell * (0.16f + 0.08f * (h % 4)), Offset(i * cw + cw / 2, y + cell / 2))
            }
        }
    }
}

/** Фиолетовая полоса с вертикальной строкой по левому краю. */
fun Modifier.deerFrame(): Modifier = drawWithContent {
    drawContent()
    if (!isPortal()) return@drawWithContent
    val w = 13.dp.toPx()
    drawRect(Color(0xFF7A27C2), size = Size(w, size.height))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF1E9FF.toInt(); textSize = 9.dp.toPx(); typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.rotate(90f)
    canvas.drawText("звук не знает границ · (дальше в шум) · не останавливайся", 48.dp.toPx(), -3.5.dp.toPx(), paint)
    canvas.restore()
}
