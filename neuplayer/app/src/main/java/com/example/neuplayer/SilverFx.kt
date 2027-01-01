package com.example.neuplayer

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.*
import kotlin.math.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity

@Composable
private fun phase(ms: Int) = rememberInfiniteTransition(label = "s").animateFloat(
    0f, (2 * PI).toFloat(), infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "p")

/** Свет на полированной банке: полосы отражения скользят по тексту. */
@Composable
fun Modifier.silverShine(): Modifier {
    // свои хромовые алфавиты уже с металлом и бликами: второй свет поверх них только смазывает
    if (!Look.colors.fx.startsWith("silver") || Look.font == AppFont.CHROME_DROP || Look.font == AppFont.CHROME_WIRE) return this
    val tex = ImageBitmap.imageResource(when (Look.colors.fx) {
        "silver1" -> R.drawable.letter_1; "silver2" -> R.drawable.letter_2; "silver3" -> R.drawable.letter_3
        "silver4" -> R.drawable.letter_4; else -> R.drawable.letter_5 })
    val metal = remember(tex) { ShaderBrush(ImageShader(tex, TileMode.Mirror, TileMode.Mirror)) }
    val p by phase(9000)
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        val lift = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            1.7f, 0f, 0f, 0f, 75f, 0f, 1.7f, 0f, 0f, 75f, 0f, 0f, 1.7f, 0f, 75f, 0f, 0f, 0f, 1f, 0f))) }
        drawIntoCanvas { it.saveLayer(size.toRect(), lift); drawContent(); it.restore() }
        val x = size.width * sin(p)
        drawRect(Brush.linearGradient(
            0f to Color(0xFFD6D8DE), 0.3f to Color.White, 0.42f to Color(0xFFE4E6EB),
            0.55f to Color(0xFFB0B3BA), 0.75f to Color(0xFFF4F5F7), 1f to Color(0xFFD6D8DE),
            start = Offset(x, 0f), end = Offset(x + size.width, size.width * 0.6f),
            tileMode = TileMode.Mirror), blendMode = BlendMode.Modulate)
        drawRect(metal, blendMode = BlendMode.Modulate) // фактура металла темы на буквах
    }
}

@Composable
private fun atlas() = ImageBitmap.imageResource(when (Look.colors.fx) {
    "silver1" -> R.drawable.ui_1; "silver2" -> R.drawable.ui_2; "silver3" -> R.drawable.ui_3; "silver4" -> R.drawable.ui_4
    "silver5" -> R.drawable.ui_5; "silver6" -> R.drawable.ui_6; else -> R.drawable.ui_7 })

private val CELLS = listOf("Favorite", "FavoriteBorder", "PlayArrow", "Pause", "SkipPrevious", "SkipNext", "Shuffle", "Repeat", "RepeatOne")

/** Литые кнопки из металла темы; false, если для значка такой нет. */
@Composable
fun silverIcon(icon: ImageVector, size: Dp, modifier: Modifier, alpha: Float): Boolean {
    if (!Look.colors.fx.startsWith("silver")) return false
    val i = CELLS.indexOf(icon.name.substringAfterLast('.'))
    if (i < 0) return false
    val img = atlas()
    Canvas(modifier.size(size)) {
        val d = (this.size.width * 1.15f).roundToInt()
        val o = ((this.size.width - d) / 2).roundToInt()
        drawImage(img, IntOffset(i * 192, 0), IntSize(192, 192), IntOffset(o, o), IntSize(d, d), alpha = alpha, filterQuality = FilterQuality.High)
    }
    return true
}

/** Вместо волны: желоб, литой прут и купол из металла темы; свет ложится только на металл. */
@Composable
fun SilverSeek(progress: Float, onChange: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val p by phase(7000)
    val img = atlas()
    val r = with(LocalDensity.current) { 17.dp.toPx() }
    Canvas(modifier.fillMaxWidth().height(96.dp).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .pointerInput(Unit) { detectTapGestures { change(((it.x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)); done() } }
        .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { done() }, onDragCancel = { done() }) { e, _ ->
            change(((e.position.x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)) } }) {
        val y = this.size.height / 2
        val h = 16.dp.toPx().roundToInt()
        val x = r + (this.size.width - 2 * r) * progress.coerceIn(0f, 1f)
        fun row(top: Int) = drawImage(img, IntOffset(0, top), IntSize(1080, 48),
            IntOffset(0, (y - h / 2).roundToInt()), IntSize(this.size.width.roundToInt(), h), filterQuality = FilterQuality.High)
        row(192)
        val g = x * (0.5f + 0.5f * sin(p))
        clipRect(right = x) {
            row(240)
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(0.5f), Color.Transparent), g - 3 * r, g + 3 * r), blendMode = BlendMode.SrcAtop)
        }
        val d = (2 * r).roundToInt()
        drawImage(img, IntOffset(9 * 192, 0), IntSize(192, 192), IntOffset((x - r).roundToInt(), (y - r).roundToInt()), IntSize(d, d), filterQuality = FilterQuality.High)
    }
}
