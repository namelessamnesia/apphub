package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// Громкость «Колесо»: рифлёный ролик в пазу, как на кассетном плеере, и ряд выбитых рисок рядом.
// Металл берётся из листа кнопок темы «Серебро» (ui_1…ui_7), в остальных темах — сталь (ui_5).

/** Зерно металла для колеса: вырезается из прута листа кнопок, один раз на лист. */
object WheelArt {
    private var app: Context? = null
    private val cache = HashMap<Int, FloatArray?>()

    fun init(ctx: Context) { app = ctx.applicationContext }

    private fun sheet(fx: String) = when (fx) {
        "silver1" -> R.drawable.ui_1; "silver2" -> R.drawable.ui_2; "silver3" -> R.drawable.ui_3; "silver4" -> R.drawable.ui_4
        "silver6" -> R.drawable.ui_6; "silver7" -> R.drawable.ui_7; else -> R.drawable.ui_5
    }

    fun grain(fx: String): FloatArray? {
        val res = sheet(fx)
        if (cache.containsKey(res)) return cache[res]
        val c = app ?: return null
        val bmp = BitmapFactory.decodeResource(c.resources, res, BitmapFactory.Options().apply { inScaled = false })
        val grain = bmp?.let { b ->
            val px = IntArray(WheelSurface.GRAIN_L * WheelSurface.GRAIN_W)
            // светлый прут: строки 240…287, концы скруглены, поэтому берётся середина
            b.getPixels(px, 0, WheelSurface.GRAIN_L, 40, 240, WheelSurface.GRAIN_L, WheelSurface.GRAIN_W)
            WheelSurface.grainFrom(FloatArray(px.size) { i ->
                val p = px[i]
                ((p shr 16 and 0xFF) * 0.3f + (p shr 8 and 0xFF) * 0.59f + (p and 0xFF) * 0.11f) / 255f
            })
        }
        cache[res] = grain
        return grain
    }
}

/** Картинка ролика под один размер: пересчитывается, только когда колесо провернулось или сменился металл. */
private class WheelPainter {
    private var surface: WheelSurface? = null
    private var pixels = IntArray(0)
    private var bitmap: Bitmap? = null
    private var fx = ""
    private var offset = Float.NaN

    fun frame(w: Int, h: Int, pitch: Float, themeFx: String, at: Float): Bitmap {
        var s = surface
        if (s == null || s.w != w || s.h != h || fx != themeFx) {
            s = WheelSurface(w, h, pitch, WheelArt.grain(themeFx))
            surface = s
            fx = themeFx
            pixels = IntArray(w * h)
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            offset = Float.NaN
        }
        val b = bitmap!!
        if (at != offset) {
            s.render(at, pixels)
            b.setPixels(pixels, 0, w, 0, 0, w, h)
            offset = at
        }
        return b
    }
}

/** Образец в меню «Оформление». */
private val previewPainter by lazy { WheelPainter() }

internal fun DrawScope.wheelPreview(level: Float) = wheel(previewPainter, level, 10)

private fun DrawScope.wheel(painter: WheelPainter, level: Float, steps: Int) {
    val dp = density
    val slotW = 22f * dp
    val left = size.width - slotW
    val inset = 2.5f * dp
    val round = CornerRadius(6f * dp)

    // паз: чёрная щель, верхняя кромка в тени, нижняя ловит свет
    drawRoundRect(Color.Black, Offset(left, 0f), Size(slotW, size.height), round)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF1C1D20), Color(0xFF3B3D42), Color(0xFF77797F))),
        Offset(left, 0f), Size(slotW, size.height), round, style = Stroke(1.6f * dp)
    )
    val w = (slotW - 2 * inset).roundToInt()
    val h = (size.height - 2 * inset).roundToInt()
    if (w > 0 && h > 0) {
        val image = painter.frame(w, h, 10f * dp, Look.colors.fx, level * h)
        drawImage(image.asImageBitmap(), Offset((left + inset).roundToInt().toFloat(), inset.roundToInt().toFloat()))
    }

    // риски: до уровня полированные, выше матовые
    val lit = (level * steps).roundToInt()
    val margin = 6f * dp
    val tickW = 7f * dp
    val tickH = 4f * dp
    val gap = (size.height - 2 * margin) / (steps - 1)
    for (i in 1..steps) {
        val y = size.height - margin - (i - 1) * gap - tickH / 2
        if (i <= lit) {
            drawRect(
                Brush.verticalGradient(listOf(Color.White, Color(0xFFD8DAE0), Color(0xFF8E9097), Color(0xFFF2F3F6)), y, y + tickH),
                Offset(0f, y), Size(tickW, tickH)
            )
        } else {
            drawRect(Color(0xFF45464B), Offset(0f, y), Size(tickW, tickH))
            drawRect(Color(0xFF1B1C1F), Offset(0f, y), Size(tickW, 1f * dp))
        }
    }
}

/**
 * Колесо громкости на экране плеера. Крутится пальцем вверх-вниз (не прыгает к месту касания, как и настоящее колесо),
 * на каждом шаге системной громкости короткий щелчок вибрацией. Пока не трогаешь, слегка приглушено.
 */
@Composable
fun WheelVolume(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }
    val stream = android.media.AudioManager.STREAM_MUSIC
    val max = remember { am.getStreamMaxVolume(stream).coerceAtLeast(1) }
    val steps = max.coerceIn(10, 30)
    var level by remember { mutableFloatStateOf(am.getStreamVolume(stream).toFloat() / max) }
    var pressed by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) level = am.getStreamVolume(stream).toFloat() / max
            delay(400)
        }
    }
    // под пальцем колесо идёт без задержки; от кнопок телефона — плавно доворачивается
    val shown by animateFloatAsState(level, if (dragging) snap() else tween(180), label = "wheel")
    val light by animateFloatAsState(
        if (pressed || dragging) 1f else 0.74f, tween(if (pressed || dragging) 120 else 700), label = "wheelLight"
    )
    val painter = remember { WheelPainter() }
    Canvas(
        modifier
            .graphicsLayer { alpha = light }
            .pointerInput(Unit) {
                detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false })
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, dy ->
                    change.consume()
                    val before = (level * steps).roundToInt()
                    level = (level - dy / size.height).coerceIn(0f, 1f)
                    am.setStreamVolume(stream, (level * max).roundToInt(), 0)
                    if ((level * steps).roundToInt() != before) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
    ) { wheel(painter, shown, steps) }
}
