package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/* Обложка в виде диска в прозрачном кейсе: картинка, центр диска, пластик с бликами. */
private const val DISC = 0.837f
private const val HUB = 0.128f
private val CASE = Color(0xFF09090B)

/** Цвет пластика: самый заметный оттенок обложки; у чёрно-белых остаётся прозрачным. */
fun discTint(src: Bitmap): Color? {
    val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
    val small = Bitmap.createScaledBitmap(soft, 12, 12, true)
    val weight = FloatArray(12)
    val hue = FloatArray(12)
    val hsv = FloatArray(3)
    for (x in 0 until 12) for (y in 0 until 12) {
        android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
        val k = (hsv[0] / 30f).toInt() % 12
        val q = hsv[1] * hsv[1] * hsv[2]
        weight[k] += q
        hue[k] += hsv[0] * q
    }
    val best = (0..11).maxByOrNull { weight[it] } ?: 0
    if (weight[best] < 1.5f) return null
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(hue[best] / weight[best], 0.8f, 1f)))
}

@Composable
fun resBitmap(id: Int): Bitmap? {
    val res = LocalContext.current.resources
    return remember(id) {
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inSampleSize = 8; inScaled = false })
    }
}

@Composable
fun DiscCover(art: Painter, source: Bitmap?, spin: Boolean, filter: ColorFilter?, modifier: Modifier) {
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spin) {
        if (!spin) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            angle.floatValue = (angle.floatValue + (now - last) * 45e-9f) % 360f // оборот за 8 секунд
            last = now
        }
    }
    val wanted = Look.tinted && Look.colors.fx != "chladni"
    val tint = remember(source, wanted) { if (wanted && source != null) discTint(source) else null }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(CASE), contentAlignment = Alignment.Center) {
        Image(
            painter = art,
            contentDescription = null,
            colorFilter = filter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(DISC).graphicsLayer { rotationZ = angle.floatValue }.clip(CircleShape)
        )
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            drawCircle(Color.Black, w * HUB)
            drawCircle(Color.White.copy(alpha = 0.18f), w * 0.061f, style = Stroke(1f))
            for (dx in listOf(-0.058f, 0.058f)) for (dy in listOf(-0.058f, 0.058f))
                drawCircle(Color.White.copy(alpha = 0.16f), w * 0.015f, center + Offset(dx * w, dy * w), style = Stroke(1f))
            if (tint != null) drawRect(tint.copy(alpha = 0.28f))
            // в маленьких превью пластик тонкий — добавляем заметную рамку
            if (w < 80.dp.toPx()) drawRect((tint ?: Color.White).copy(alpha = 0.55f), style = Stroke(3.dp.toPx()))
        }
        Image(
            painter = painterResource(R.drawable.case_glass),
            contentDescription = null,
            colorFilter = tint?.let { ColorFilter.tint(lerp(Color.White, it, 0.45f)) },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** То же для виджета — неподвижная картинка. */
fun discBitmap(ctx: Context, art: Bitmap, tinted: Boolean, px: Int = 240): Bitmap {
    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    c.drawColor(CASE.toArgb())
    val h = px / 2f
    val s = px * DISC / minOf(art.width, art.height)
    p.shader = android.graphics.BitmapShader(art, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
        setLocalMatrix(android.graphics.Matrix().apply { setScale(s, s); postTranslate(h - art.width * s / 2, h - art.height * s / 2) })
    }
    c.drawCircle(h, h, h * DISC, p)
    p.shader = null
    p.color = android.graphics.Color.BLACK
    c.drawCircle(h, h, px * HUB, p)
    val tint = if (tinted) discTint(art) else null
    if (tint != null) c.drawColor(tint.copy(alpha = 0.28f).toArgb())
    p.color = android.graphics.Color.WHITE
    p.colorFilter = tint?.let { android.graphics.PorterDuffColorFilter(lerp(Color.White, it, 0.45f).toArgb(), android.graphics.PorterDuff.Mode.SRC_IN) }
    val glass = BitmapFactory.decodeResource(ctx.resources, R.drawable.case_glass, BitmapFactory.Options().apply { inScaled = false })
    c.drawBitmap(glass, null, android.graphics.Rect(0, 0, px, px), p)
    return out
}
