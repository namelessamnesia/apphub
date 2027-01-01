package com.example.neuplayer

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp

/* Прямоугольник в долях от ширины и высоты кейса. */
internal fun DrawScope.part(x0: Float, y0: Float, x1: Float, y1: Float, color: Color, r: Float = 0f) =
    drawRoundRect(color, Offset(size.width * x0, size.height * y0), Size(size.width * (x1 - x0), size.height * (y1 - y0)), CornerRadius(size.width * r))

/* Квадратная обложка, заполняющая прямоугольник с обрезкой краёв. */
internal fun DrawScope.cover(art: Painter, filter: ColorFilter?, x0: Float, y0: Float, x1: Float, y1: Float) {
    val l = size.width * x0
    val t = size.height * y0
    val w = size.width * (x1 - x0)
    val h = size.height * (y1 - y0)
    val side = maxOf(w, h)
    clipRect(l, t, l + w, t + h) {
        translate(l + (w - side) / 2, t + (h - side) / 2) {
            with(art) { draw(Size(side, side), colorFilter = filter) }
        }
    }
}

/** Кассета в прозрачном кейсе: обложка на этикетке, справа вкладыш с названием. */
@Composable
fun CassetteCover(art: Painter, source: Bitmap?, title: String, filter: ColorFilter?, modifier: Modifier) {
    val mono = Look.colors.fx == "chladni"
    val hue = remember(source, mono) { if (!mono && source != null) discTint(source) else null }
    val paper = hue?.let { lerp(it, Color.White, 0.12f) } ?: Color(0xFFD9D9D6)
    val plastic = if (Look.tinted) hue else null
    val dark = Color(0xFF111114)
    Canvas(modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xFF09090B))) {
        val w = size.width
        val h = size.height
        part(0.05f, 0.035f, 0.95f, 0.965f, Color(0xFF232327), 0.04f)
        cover(art, filter, 0.11f, 0.10f, 0.90f, 0.90f)
        part(0.27f, 0.21f, 0.53f, 0.79f, dark, 0.03f)
        for (y in listOf(0.31f, 0.69f)) {
            val c = Offset(w * 0.40f, h * y)
            drawCircle(Color(0xFFD6D6DA), w * 0.095f, c)
            drawCircle(dark, w * 0.062f, c)
            for (k in 0 until 6) rotate(k * 60f, c) {
                drawLine(Color(0xFFD6D6DA), c + Offset(w * 0.035f, 0f), c + Offset(w * 0.064f, 0f), w * 0.02f)
            }
        }
        part(0.32f, 0.41f, 0.48f, 0.59f, Color(0xFF2C2C31), 0.02f)
        for (k in 0..3) part(0.35f, 0.445f + k * 0.035f, 0.45f, 0.449f + k * 0.035f, Color.White.copy(alpha = 0.5f))
        for (x in listOf(0.09f, 0.91f)) for (y in listOf(0.065f, 0.935f))
            drawCircle(Color.White.copy(alpha = 0.3f), w * 0.018f, Offset(w * x, h * y))
        // вкладыш
        part(0.66f, 0.025f, 0.965f, 0.975f, paper)
        part(0.695f, 0.52f, 0.93f, 0.90f, dark, 0.05f)
        cover(art, filter, 0.72f, 0.545f, 0.905f, 0.80f)
        var x = 0.72f
        for (k in 0 until 9) {
            val bar = if ((title.hashCode() shr k) and 1 == 1) 0.014f else 0.007f
            part(x, 0.915f, x + bar, 0.955f, dark)
            x += bar + 0.009f
        }
        val text = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = dark.toArgb()
            textSize = w * 0.12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val label = android.text.TextUtils.ellipsize(title.uppercase(), text, h * 0.43f, android.text.TextUtils.TruncateAt.END).toString()
        drawContext.canvas.nativeCanvas.apply {
            save()
            rotate(90f, w * 0.77f, h * 0.06f)
            drawText(label, w * 0.77f, h * 0.06f, text)
            restore()
        }
        // прозрачный кейс: оттенок, блик, кромки и защёлки
        if (plastic != null) drawRect(plastic.copy(alpha = 0.22f))
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.08f))))
        drawRoundRect(Color.White.copy(alpha = 0.55f), cornerRadius = CornerRadius(5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        part(0.025f, 0.018f, 0.031f, 0.982f, Color.White.copy(alpha = 0.3f))
        for (t in listOf(0.22f, 0.70f)) part(t, 0f, t + 0.08f, 0.022f, Color.White.copy(alpha = 0.4f))
    }
}
