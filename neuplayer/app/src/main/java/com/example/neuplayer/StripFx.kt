package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas

// Ползунки громкости из картинок: спектры, видеокассеты, киноплёнка, негативы. Ничего не перерисовано: полоски вырезаны
// из присланных листов как есть (горизонтальная плёнка повёрнута на 90°, чтобы левый край был внизу), см. tools/build_strips.py.
// Десять листов vs_1…vs_10 лежат в res/drawable-nodpi, полоски стоят в ряд; таблица STRIP_RECTS говорит, где какая.
// Порядок полосок тот же, что у значений VolStyle со strip >= 0 (поле strip — номер в таблице).

/** Листы с полосками. Загружаются по одному при первом показе. */
object StripArt {
    private var app: Context? = null
    private val sheets = arrayOfNulls<Bitmap>(10)
    private val ids = intArrayOf(
        R.drawable.vs_1, R.drawable.vs_2, R.drawable.vs_3, R.drawable.vs_4,
        R.drawable.vs_5, R.drawable.vs_6, R.drawable.vs_7, R.drawable.vs_8, R.drawable.vs_9, R.drawable.vs_10
    )

    fun init(ctx: Context) { app = ctx.applicationContext }

    @Synchronized
    fun sheet(i: Int): Bitmap? = sheets[i] ?: app?.let { c ->
        BitmapFactory.decodeResource(c.resources, ids[i], BitmapFactory.Options().apply { inScaled = false })
            ?.also { sheets[i] = it }
    }
}

/** По пять чисел на полоску: лист (0…7), x, y, ширина, высота внутри листа. */
private val STRIP_RECTS = intArrayOf(
    0, 0, 0, 58, 736,
    0, 62, 0, 56, 736,
    0, 122, 0, 58, 736,
    0, 184, 0, 57, 736,
    0, 245, 0, 57, 736,
    1, 0, 0, 88, 685,
    1, 92, 0, 38, 685,
    2, 0, 0, 109, 999,
    2, 113, 0, 108, 999,
    2, 225, 0, 146, 999,
    2, 375, 0, 105, 999,
    3, 0, 0, 58, 509,
    3, 62, 0, 78, 509,
    3, 144, 0, 71, 509,
    3, 219, 0, 75, 509,
    3, 298, 0, 74, 509,
    3, 376, 0, 79, 509,
    3, 459, 0, 70, 509,
    3, 533, 0, 76, 509,
    3, 613, 0, 59, 509,
    4, 0, 0, 131, 1212,
    4, 135, 0, 63, 1184,
    4, 202, 0, 129, 1132,
    4, 335, 0, 124, 1184,
    5, 0, 0, 178, 736,
    5, 182, 0, 168, 736,
    5, 354, 0, 165, 736,
    5, 523, 0, 165, 736,
    5, 692, 0, 166, 736,
    5, 862, 0, 166, 736,
    6, 0, 0, 100, 564,
    6, 104, 0, 97, 442,
    6, 205, 0, 98, 506,
    6, 307, 0, 96, 473,
    6, 407, 0, 98, 564,
    7, 0, 0, 160, 736,
    7, 164, 0, 164, 736,
    7, 332, 0, 166, 736,
    7, 502, 0, 169, 736,
    8, 0, 0, 562, 1200,
    8, 566, 0, 266, 1148,
    9, 0, 0, 235, 1200,
    9, 239, 0, 240, 1200,
    9, 483, 0, 221, 1200,
    9, 708, 0, 183, 1200
)

private object StripGfx {
    val paint = Paint().apply { isFilterBitmap = true; isAntiAlias = true }
    val src = Rect()
    val dst = RectF()
}

/**
 * Громкость-картинка: полоска растянута на всю высоту, выше уровня она призрачная, ниже — яркая.
 * Над уровнем тонкая риска цветом чернил темы; пока тянешь, полоска чуть шире.
 */
fun DrawScope.stripVolume(index: Int, level: Float, grab: Boolean) {
    val r = index * 5
    if (r < 0 || r + 4 >= STRIP_RECTS.size) return
    val d = density
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val top = h * (1f - level.coerceIn(0f, 1f))
    val sheet = StripArt.sheet(STRIP_RECTS[r]) ?: return
    val bw = minOf(w * (if (grab) 0.95f else 0.8f), (if (grab) 30f else 26f) * d)
    StripGfx.src.set(STRIP_RECTS[r + 1], STRIP_RECTS[r + 2], STRIP_RECTS[r + 1] + STRIP_RECTS[r + 3], STRIP_RECTS[r + 2] + STRIP_RECTS[r + 4])
    StripGfx.dst.set(cx - bw / 2f, 0f, cx + bw / 2f, h)
    val cv = drawContext.canvas.nativeCanvas
    StripGfx.paint.alpha = 56
    cv.drawBitmap(sheet, StripGfx.src, StripGfx.dst, StripGfx.paint)
    cv.save()
    cv.clipRect(0f, top, w, h)
    StripGfx.paint.alpha = 255
    cv.drawBitmap(sheet, StripGfx.src, StripGfx.dst, StripGfx.paint)
    cv.restore()
    drawLine(Look.colors.ink, Offset(cx - bw / 2f - 3f * d, top), Offset(cx + bw / 2f + 3f * d, top), 1.6f * d, StrokeCap.Round)
}
