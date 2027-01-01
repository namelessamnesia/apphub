package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Перемотка «Колесо Z»: круг из двенадцати звёзд с монограммой в центре катится по тонкой линии.
 * Качение настоящее, без проскальзывания: угол = пройденный путь / радиус. Радиус подобран так,
 * что за весь трек выходит один оборот, поэтому в начале и в конце буква стоит ровно.
 * Само колесо всегда рисуется в полную яркость; изредка по нему пробегает серебряный блик.
 */

/** Картинка колеса: белое на прозрачном, центр картинки — центр круга. */
object ZRingArt {
    private var bmp: Bitmap? = null

    fun init(ctx: Context) {
        if (bmp != null) return
        bmp = BitmapFactory.decodeResource(
            ctx.applicationContext.resources, R.drawable.zring,
            BitmapFactory.Options().apply { inScaled = false }
        )
    }

    fun get(): Bitmap? = bmp
}

/** Радиус колеса для полосы перемотки шириной [w] и высотой [h]. */
fun zRingRadius(w: Float, h: Float, density: Float): Float =
    min(w / (2f * PI.toFloat() + 2f), h / 2f - 2f * density).coerceAtLeast(1f)

/** Позиция 0..1 по касанию в точке [x]: палец держит центр колеса. */
fun zRingSeek(x: Float, w: Float, h: Float, density: Float): Float {
    val r = zRingRadius(w, h, density)
    return ((x - r) / (w - 2f * r).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

private const val GLINT_PERIOD_MS = 6500L
private const val GLINT_MS = 1100L

private val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) // блик ложится только на звёзды и буквы
}
private val glintColors = intArrayOf(
    0x00AAB6C6, 0xE6AAB6C6.toInt(), 0xFFFFFFFF.toInt(), 0xE6BCC7D6.toInt(), 0x00BCC7D6
)
private val glintStops = floatArrayOf(0f, 0.3f, 0.5f, 0.7f, 1f)
private val box = RectF()

/** `est` — позиция 0..1, `shine` — разрешён ли блик (музыка играет или колесо тянут). */
fun DrawScope.zRing(est: Float, shine: Boolean) {
    val art = ZRingArt.get() ?: return
    val w = size.width
    val h = size.height
    val dp = density
    val r = zRingRadius(w, h, dp)
    val travel = (w - 2f * r).coerceAtLeast(0f)
    val p = est.coerceIn(0f, 1f)
    val cx = r + travel * p
    val cy = h / 2f
    val angle = Math.toDegrees((travel * p / r).toDouble()).toFloat()

    drawIntoCanvas { canvas ->
        val cv = canvas.nativeCanvas

        // линия, по которой катится колесо: пройденная часть чуть ярче
        val floor = cy + r + 1f * dp
        linePaint.strokeWidth = 1f * dp
        linePaint.color = 0x24FFFFFF
        cv.drawLine(0f, floor, w, floor, linePaint)
        linePaint.color = 0x73FFFFFF
        cv.drawLine(0f, floor, cx, floor, linePaint)

        val now = SystemClock.uptimeMillis()
        val inGlint = now % GLINT_PERIOD_MS
        val glint = shine && inGlint < GLINT_MS
        val k = inGlint / GLINT_MS.toFloat()

        box.set(cx - r, cy - r, cx + r, cy + r)
        val layer = if (glint) cv.saveLayer(box, null) else cv.save()
        cv.save()
        cv.rotate(angle, cx, cy)
        cv.drawBitmap(art, null, box, wheelPaint)
        cv.restore()
        if (glint) {
            // полоса идёт наискось слева направо; свет стоит на месте, а колесо под ним крутится
            val band = r * 0.55f
            val at = -r - band + (2f * r + 2f * band) * k
            val dx = 0.819f
            val dy = 0.574f
            val mx = cx + at * dx
            val my = cy + at * dy
            glintPaint.shader = LinearGradient(
                mx - band * dx, my - band * dy, mx + band * dx, my + band * dy,
                glintColors, glintStops, Shader.TileMode.CLAMP
            )
            cv.drawRect(box, glintPaint)
        }
        cv.restoreToCount(layer)

        // искра на одной из звёзд, пока блик проходит середину
        if (glint && k > 0.3f && k < 0.8f) {
            val a = sin(PI.toFloat() * (k - 0.3f) / 0.5f)
            val star = ((now / GLINT_PERIOD_MS) * 5L % 12L).toInt()
            val rad = Math.toRadians((angle + star * 30f - 90f).toDouble()).toFloat()
            val sx = cx + cos(rad) * r * 0.86f
            val sy = cy + sin(rad) * r * 0.86f
            val len = r * 0.24f * a
            sparkPaint.color = 0xFFDCE4F0.toInt()
            sparkPaint.alpha = (230f * a).toInt()
            sparkPaint.strokeWidth = 1f * dp
            cv.drawLine(sx - len, sy, sx + len, sy, sparkPaint)
            cv.drawLine(sx, sy - len, sx, sy + len, sparkPaint)
        }
    }
}
