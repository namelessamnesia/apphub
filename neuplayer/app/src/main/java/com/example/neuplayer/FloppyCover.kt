package com.example.neuplayer

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter

/** Обложка с названием: кассета или дискета. */
class Shell(val title: String, val style: Int)

@Composable
fun ShellCover(art: Painter, source: Bitmap?, shell: Shell, filter: ColorFilter?, modifier: Modifier) {
    if (shell.style == 4) CardCover(art, shell.title, filter, modifier)
    else if (shell.style == 3) FloppyCover(art, source, shell.title, filter, modifier)
    else CassetteCover(art, source, shell.title, filter, modifier)
}

/** Дискета 3,5″: обложка на этикетке, название на шторке. С «Цветным пластиком» корпус в тон обложки, без него чёрный. */
@Composable
fun FloppyCover(art: Painter, source: Bitmap?, title: String, filter: ColorFilter?, modifier: Modifier) {
    val mono = Look.colors.fx == "chladni"
    val hue = remember(source, mono) { if (!mono && source != null) discTint(source) else null }
    val colored = if (Look.tinted) hue else null
    val dark = Color(0xFF141416)
    val body = colored?.let { lerp(it, Color.Black, 0.12f) } ?: Color(0xFF242426)
    val shutter = if (colored != null) dark else hue?.let { lerp(it, Color.White, 0.2f) } ?: Color(0xFFC9C9CE)
    val mark = if (colored != null) dark else Color.White.copy(alpha = 0.45f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val shape = Path().apply {
            moveTo(w * 0.02f, h * 0.02f); lineTo(w * 0.88f, h * 0.02f); lineTo(w * 0.98f, h * 0.11f)
            lineTo(w * 0.98f, h * 0.98f); lineTo(w * 0.02f, h * 0.98f); close()
        }
        drawPath(shape, body)
        part(0.10f, 0.02f, 0.82f, 0.37f, Color.Black.copy(alpha = 0.18f), 0.03f)
        part(0.23f, 0.02f, 0.77f, 0.34f, shutter, 0.025f)
        part(0.56f, 0.06f, 0.69f, 0.30f, body, 0.012f)
        part(0.10f, 0.44f, 0.90f, 0.98f, Color.Black.copy(alpha = 0.3f), 0.035f)
        cover(art, filter, 0.12f, 0.46f, 0.88f, 0.96f)
        for (x in listOf(0.04f, 0.915f)) part(x, 0.88f, x + 0.045f, 0.93f, Color(0xFF09090B))
        val arrow = Path().apply {
            moveTo(w * 0.065f, h * 0.07f); lineTo(w * 0.095f, h * 0.12f); lineTo(w * 0.035f, h * 0.12f); close()
        }
        drawPath(arrow, mark)
        part(0.055f, 0.12f, 0.075f, 0.17f, mark)
        part(0.25f, 0.07f, 0.54f, 0.19f, Color.White.copy(alpha = 0.94f), 0.015f)
        val text = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = dark.toArgb()
            textSize = w * 0.07f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val label = android.text.TextUtils.ellipsize(title.uppercase(), text, w * 0.26f, android.text.TextUtils.TruncateAt.END).toString()
        drawContext.canvas.nativeCanvas.drawText(label, w * 0.265f, h * 0.155f, text)
        text.color = mark.toArgb()
        text.textSize = w * 0.08f
        drawContext.canvas.nativeCanvas.drawText("HD", w * 0.84f, h * 0.20f, text)
        drawPath(shape, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent, Color.Transparent)))
        drawPath(shape, Color.White.copy(alpha = 0.25f), style = Stroke(1f))
    }
}
