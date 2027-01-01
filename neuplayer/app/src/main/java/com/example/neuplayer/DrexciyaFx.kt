package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.min

/*
 * Тема DREXCIYA: белый фон, синий #0070C0 и шрифт, похожий на заголовок присланной афиши (Cinzel + кириллица Forum,
 * `res/font/drexciya.ttf`). Вместо волны — синяя фигурка: только ползунок. Волны трека не видно. Фигурка стоит на текущем месте трека,
 * едет вправо по ходу трека, её можно взять пальцем (или тапнуть по полосе) и перемотать. Не вращается и не пульсирует.
 */

internal const val DREXCIYA = "drexciya"

/** Картинка фигурки (синее на прозрачном), грузится один раз при первом показе. */
object DrexciyaArt {
    private var app: Context? = null
    private var bmp: Bitmap? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    @Synchronized
    fun figure(): Bitmap? = bmp ?: app?.let { c ->
        BitmapFactory.decodeResource(c.resources, R.drawable.drexciya_figure, BitmapFactory.Options().apply { inScaled = false })
    }?.also { bmp = it }
}

/** Высота фигурки на полосе высотой [h]. */
private fun figureH(h: Float, d: Float): Float = min(h * 0.96f, 92f * d)

private fun figureW(h: Float, d: Float): Float {
    val a = DrexciyaArt.figure()
    val fh = figureH(h, d)
    return if (a == null) fh * 0.58f else fh * a.width / a.height
}

/** Позиция 0..1 по касанию в точке [x]: палец держит центр фигурки, сама она не вылезает за края полосы. */
fun drexciyaSeek(x: Float, w: Float, h: Float, d: Float): Float {
    val pad = figureW(h, d) / 2f
    return ((x - pad) / (w - 2f * pad).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

private val figurePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
private val box = RectF()

/** `est` — позиция 0..1. Тонкая линия по низу фигурки (пройденная часть синяя) и сама фигурка. */
fun DrawScope.drexciyaSlider(est: Float) {
    val art = DrexciyaArt.figure() ?: return
    val w = size.width
    val h = size.height
    val dp = density
    val fh = figureH(h, dp)
    val fw = fh * art.width / art.height
    val travel = (w - fw).coerceAtLeast(0f)
    val cx = fw / 2f + travel * est.coerceIn(0f, 1f)
    val cy = h / 2f
    val floor = cy + fh / 2f - 2f * dp

    drawIntoCanvas { canvas ->
        val cv = canvas.nativeCanvas
        linePaint.strokeWidth = 1f * dp
        linePaint.color = 0x400070C0
        cv.drawLine(0f, floor, w, floor, linePaint)
        linePaint.color = 0xFF0070C0.toInt()
        cv.drawLine(0f, floor, cx, floor, linePaint)

        box.set(cx - fw / 2f, cy - fh / 2f, cx + fw / 2f, cy + fh / 2f)
        cv.drawBitmap(art, null, box, figurePaint)
    }
}
