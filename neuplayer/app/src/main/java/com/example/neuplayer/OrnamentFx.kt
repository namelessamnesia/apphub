package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin

// Тема «Орнамент» по плакату «Ornamental Vectors»: сиреневая бумага и чёрная краска, как на ксерокопии.
// Рамка экрана: двойная линейка с квадратиками по углам, резной вьюн вдоль боков (картинка orn_vine.webp, красится цветом чернил),
// грязная печать: крап, пятна, царапины и светлые дырки от недокраса. В остальных темах ничего не рисует.

internal const val ORNAMENT = "ornament"

/** Лента-вьюн (tools/build_ornament_art.py). Загружается один раз при первом показе темы. */
object OrnArt {
    private var app: Context? = null
    private var vineBmp: Bitmap? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    @Synchronized
    fun vine(): Bitmap? = vineBmp ?: app?.let { c ->
        BitmapFactory.decodeResource(c.resources, R.drawable.orn_vine, BitmapFactory.Options().apply { inScaled = false })
            ?.also { vineBmp = it }
    }
}

fun Modifier.ornamentFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(77)
    fun dot() = Offset(r.nextFloat() * w, r.nextFloat() * h)
    val fine = List(3400) { dot() }       // мелкий крап
    val flakes = List(280) { dot() }      // крупинки
    val blots = List(36) { dot() }        // кляксы
    val dropout = List(480) { dot() }     // светлые дырки в краске
    val scratches = Path()
    for (i in 0 until 52) {
        val x = r.nextFloat() * w
        val y = r.nextFloat() * h
        val a = r.nextFloat() * 6.2832f
        val len = (5f + r.nextFloat() * 28f) * d
        scratches.moveTo(x, y)
        scratches.lineTo(x + cos(a) * len, y + sin(a) * len)
    }
    val streaks = Path()
    for (i in 0 until 6) {
        val sx = r.nextFloat() * w
        val y0 = r.nextFloat() * h * 0.7f
        streaks.moveTo(sx, y0)
        streaks.lineTo(sx + (r.nextFloat() - 0.5f) * 6f * d, y0 + (0.1f + r.nextFloat() * 0.3f) * h)
    }
    val vp = android.graphics.Paint().apply { isFilterBitmap = true }
    val src = android.graphics.Rect()
    val dst = android.graphics.RectF()
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        if (c.fx != ORNAMENT) return@onDrawWithContent
        val ink = c.text
        // вьюн вдоль боков (правый — зеркальный)
        val bmp = OrnArt.vine()
        if (bmp != null) {
            vp.colorFilter = PorterDuffColorFilter(ink.copy(alpha = 0.6f).toArgb(), PorterDuff.Mode.SRC_IN)
            src.set(0, 0, bmp.width, bmp.height)
            val tw = 15f * d
            val th = tw * bmp.height / bmp.width
            val cv = drawContext.canvas.nativeCanvas
            for (side in 0..1) {
                val save = cv.save()
                if (side == 1) cv.scale(-1f, 1f, w / 2f, 0f)
                var y = -th * (0.35f + 0.3f * side)
                while (y < h) {
                    dst.set(2f * d, y, 2f * d + tw, y + th)
                    cv.drawBitmap(bmp, src, dst, vp)
                    y += th
                }
                cv.restoreToCount(save)
            }
        }
        // двойная линейка и квадратики по углам
        val in1 = 5f * d
        val in2 = 8.5f * d
        drawRect(ink, Offset(in1, in1), Size(w - 2 * in1, h - 2 * in1), alpha = 0.8f, style = Stroke(1.2f * d))
        drawRect(ink, Offset(in2, in2), Size(w - 2 * in2, h - 2 * in2), alpha = 0.45f, style = Stroke(0.7f * d))
        val sq = 4.5f * d
        for (cx in floatArrayOf(in1, w - in1)) for (cy in floatArrayOf(in1, h - in1)) {
            drawRect(ink, Offset(cx - sq / 2, cy - sq / 2), Size(sq, sq), alpha = 0.9f)
        }
        // грязная печать поверх всего
        drawPath(streaks, ink, alpha = 0.07f, style = Stroke(1.4f * d))
        drawPoints(fine, PointMode.Points, ink.copy(alpha = 0.2f), strokeWidth = 1.1f * d)
        drawPoints(flakes, PointMode.Points, ink.copy(alpha = 0.34f), strokeWidth = 1.9f * d, cap = StrokeCap.Round)
        drawPoints(blots, PointMode.Points, ink.copy(alpha = 0.42f), strokeWidth = 3.4f * d, cap = StrokeCap.Round)
        drawPath(scratches, ink, alpha = 0.22f, style = Stroke(0.8f * d))
        drawPoints(dropout, PointMode.Points, Color(0xFFF1D6F7).copy(alpha = 0.5f), strokeWidth = 1.5f * d, cap = StrokeCap.Round)
    }
}
