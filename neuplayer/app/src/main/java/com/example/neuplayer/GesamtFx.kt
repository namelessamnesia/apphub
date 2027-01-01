package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.min

/*
 * Тема «Gesamtkunstwerk»: чёрная плёнка вместо фона и серп с молотом вместо волны.
 * Волны трека не видно совсем. Серп и молот — только ползунок: стоит там, где сейчас играет трек,
 * едет вправо по ходу трека, его можно взять пальцем и перетащить (или тапнуть по полосе) для перемотки.
 * Не вращается и не пульсирует.
 */

internal const val GESAMT = "gesamt"

/** Картинки темы: герб (белое на прозрачном) и текстура плёнки. Грузятся один раз при первом показе. */
object GesamtArt {
    private var app: Context? = null
    private var emblem: Bitmap? = null
    private var film: Bitmap? = null
    private var filmBrush: ShaderBrush? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    @Synchronized
    fun emblem(): Bitmap? = emblem ?: app?.let { c ->
        BitmapFactory.decodeResource(c.resources, R.drawable.gesamt_emblem, BitmapFactory.Options().apply { inScaled = false })
    }?.also { emblem = it }

    /** Кисть с плиткой текстуры (1 пиксель картинки = 1 пиксель экрана), null — если не загрузилась. */
    @Synchronized
    fun filmBrush(): ShaderBrush? = filmBrush ?: app?.let { c ->
        val b = film ?: BitmapFactory.decodeResource(c.resources, R.drawable.gesamt_film, BitmapFactory.Options().apply { inScaled = false })
            ?.also { film = it }
        b?.let { ShaderBrush(ImageShader(it.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)) }
    }?.also { filmBrush = it }
}

/** Высота герба на полосе высотой [h]. */
private fun emblemH(h: Float, d: Float): Float = min(h * 0.92f, 64f * d)

/** Ширина герба при той же высоте (пропорции картинки). */
private fun emblemW(h: Float, d: Float): Float {
    val e = GesamtArt.emblem()
    val eh = emblemH(h, d)
    return if (e == null) eh else eh * e.width / e.height
}

/** Позиция 0..1 по касанию в точке [x]: палец держит центр герба, сам герб не вылезает за края полосы. */
fun gesamtSeek(x: Float, w: Float, h: Float, d: Float): Float {
    val pad = emblemW(h, d) / 2f
    return ((x - pad) / (w - 2f * pad).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

private val emblemPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
private val box = RectF()

/** `est` — позиция 0..1. Полоса: тонкая линия, пройденная часть ярче, и серп с молотом на текущем месте. */
fun DrawScope.gesamtSlider(est: Float) {
    val art = GesamtArt.emblem() ?: return
    val w = size.width
    val h = size.height
    val dp = density
    val eh = emblemH(h, dp)
    val ew = eh * art.width / art.height
    val travel = (w - ew).coerceAtLeast(0f)
    val cx = ew / 2f + travel * est.coerceIn(0f, 1f)
    val cy = h / 2f

    drawIntoCanvas { canvas ->
        val cv = canvas.nativeCanvas
        trackPaint.strokeWidth = 1f * dp
        trackPaint.color = 0x24FFFFFF
        cv.drawLine(0f, cy, w, cy, trackPaint)
        trackPaint.color = 0x80FFFFFF.toInt()
        cv.drawLine(0f, cy, cx, cy, trackPaint)

        box.set(cx - ew / 2f, cy - eh / 2f, cx + ew / 2f, cy + eh / 2f)
        cv.drawBitmap(art, null, box, emblemPaint)
    }
}

/** Плёнка на всём экране в теме «Gesamtkunstwerk» (и в своих тёмных темах, сделанных на её основе). Складывается с чёрным фоном. */
fun Modifier.gesamtFrame(): Modifier = drawWithCache {
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        if (c.fx != GESAMT || c.light) return@onDrawWithContent
        val brush = GesamtArt.filmBrush() ?: return@onDrawWithContent
        drawRect(brush, blendMode = BlendMode.Plus)
    }
}
