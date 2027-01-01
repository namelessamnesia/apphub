package com.example.neuplayer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** Новые эффекты включаются только от этого кегля: перевод (14–16 sp) и неактивные строки (18 sp) остаются чистыми. */
private const val NEW_FROM_SP = 19f

/** Доля пропетой активной строки (0..1) для «Прогрева»; вне экрана текста — null. */
val LocalLineProgress = compositionLocalOf<(() -> Float)?> { null }

@Composable
fun NewFxText(
    fx: TextFx, text: String, modifier: Modifier, style: TextStyle, color: Color, sp: Float,
    overflow: TextOverflow, softWrap: Boolean, maxLines: Int, minLines: Int,
    onTextLayout: ((TextLayoutResult) -> Unit)?
) {
    // без значений по умолчанию: все аргументы передаются явно
    @Composable
    fun layer(st: TextStyle, m: Modifier, report: ((TextLayoutResult) -> Unit)?) {
        BasicText(text, m, st, report, overflow, softWrap, maxLines, minLines)
    }

    val main = style.merge(TextStyle(color = color))
    if (sp < NEW_FROM_SP) {
        layer(main, modifier, onTextLayout)
        return
    }
    val density = LocalDensity.current.density
    val px = sp * density
    val e = Look.colors.echo

    Box(modifier, propagateMinConstraints = true) {
        when (fx) {
            TextFx.HALO -> {
                layer(main.copy(shadow = Shadow(e[2].copy(alpha = 0.75f), Offset.Zero, px * 0.7f)), Modifier, null)
                layer(main.copy(shadow = Shadow(e[0], Offset.Zero, px * 0.25f)), Modifier, onTextLayout)
            }
            TextFx.GHOST -> {
                for (i in 2 downTo 1) {
                    layer(
                        style.merge(TextStyle(color = e[i].copy(alpha = 0.6f - i * 0.14f), shadow = Shadow(e[i], Offset.Zero, px * 0.3f))),
                        Modifier.graphicsLayer { translationX = i * px * 0.16f; translationY = -i * px * 0.11f },
                        null
                    )
                }
                layer(main, Modifier, onTextLayout)
            }
            TextFx.DRIP -> {
                // потёк стекается в буквы за 0,7 с; в покое остаётся тонкая цветная кромка снизу
                val a = remember(text) { Animatable(1f) }
                LaunchedEffect(text) { a.snapTo(1f); a.animateTo(0f, tween(700)) }
                for (i in 6 downTo 1) {
                    layer(
                        style.merge(TextStyle(color = e[(i - 1) / 2])),
                        Modifier.graphicsLayer {
                            translationY = i * px * (0.012f + 0.05f * a.value)
                            alpha = 1f - i * 0.1f
                        },
                        null
                    )
                }
                layer(main, Modifier, onTextLayout)
            }
            TextFx.WARM -> {
                val progress = LocalLineProgress.current
                var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                val brush = Brush.horizontalGradient(listOf(Look.colors.accent, e[1], e[2]))
                layer(style.merge(TextStyle(color = color.copy(alpha = 0.38f))), Modifier, { layout = it; onTextLayout?.invoke(it) })
                // заливка идёт по строкам: сначала первая, потом перенос
                layer(style.merge(TextStyle(brush = brush)), Modifier.drawWithContent {
                    val l = layout ?: return@drawWithContent
                    val widths = List(l.lineCount) { l.getLineRight(it) - l.getLineLeft(it) }
                    var rest = (progress?.invoke() ?: 0.6f).coerceIn(0f, 1f) * widths.sum()
                    for (i in widths.indices) {
                        if (rest <= 0f) break
                        val left = l.getLineLeft(i)
                        clipRect(left, l.getLineTop(i), left + minOf(rest, widths[i]), l.getLineBottom(i)) {
                            this@drawWithContent.drawContent()
                        }
                        rest -= widths[i]
                    }
                }, null)
            }
            TextFx.FOAM -> {
                val bg = Look.colors.bg
                val brush = remember(color, bg, px) { ShaderBrush(foamShader(color.toArgb(), bg.toArgb(), px)) }
                layer(style.merge(TextStyle(brush = brush)), Modifier, onTextLayout)
            }
            else -> layer(main, Modifier, onTextLayout)
        }
    }
}

/** Пузыри: цвет текста с круглыми «дырками» фона и светлыми ободками. */
private fun foamShader(color: Int, bg: Int, px: Float): android.graphics.Shader {
    val size = (px * 1.3f).toInt().coerceAtLeast(48)
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    cv.drawColor(color)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val r = java.util.Random(7)
    repeat(60) {
        val rad = size * (0.025f + r.nextFloat() * r.nextFloat() * 0.09f)
        val x = rad + r.nextFloat() * (size - 2 * rad)
        val y = rad + r.nextFloat() * (size - 2 * rad)
        p.style = android.graphics.Paint.Style.FILL
        p.color = bg
        p.alpha = 170
        cv.drawCircle(x, y, rad, p)
        p.style = android.graphics.Paint.Style.STROKE
        p.strokeWidth = size * 0.012f
        p.color = android.graphics.Color.WHITE
        p.alpha = 120
        cv.drawCircle(x, y, rad, p)
    }
    val repeat = android.graphics.Shader.TileMode.REPEAT
    return android.graphics.BitmapShader(bmp, repeat, repeat)
}
