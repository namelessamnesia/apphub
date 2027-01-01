package com.example.neuplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/** «Обсидиан»: глючный шар (кадры из двух присланных видео), его крутят пальцем для перемотки. */
private const val ORB_FRAMES = 60
private const val TURN_MS = 30000f // один оборот пальцем = 30 секунд трека

private val orbPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
}

/** Кадр из листа 8×8; `glitch` 0..1 рвёт картинку на сдвинутые полосы. */
fun DrawScope.drawOrb(frame: Int, turn: Float, glitch: Float) {
    val bmp = WaveTex.bitmap("orb") ?: return
    val i = ((frame % ORB_FRAMES) + ORB_FRAMES) % ORB_FRAMES
    val s = bmp.width / 8
    val side = size.height
    val left = (size.width - side) / 2f
    val bands = if (glitch > 0.05f) 12 else 1
    rotate(turn, Offset(size.width / 2f, size.height / 2f)) {
        for (b in 0 until bands) {
            val dx = if ((b * 7 + i) % 3 == 0) ((b * 37 + i * 13) % 11 - 5) / 5f * side * 0.12f * glitch else 0f
            val src = android.graphics.Rect(i % 8 * s, i / 8 * s + b * s / bands, i % 8 * s + s, i / 8 * s + (b + 1) * s / bands)
            val dst = android.graphics.RectF(left + dx, side * b / bands, left + side + dx, side * (b + 1) / bands)
            drawContext.canvas.nativeCanvas.drawBitmap(bmp, src, dst, orbPaint)
        }
    }
}

@Composable
fun OrbSeek(
    progress: Float, positionMs: Long, durationMs: Long, playing: Boolean,
    onChange: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier
) {
    val prog by rememberUpdatedState(progress)
    val dur by rememberUpdatedState(durationMs)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    var turn by remember { mutableFloatStateOf(0f) }
    var glitch by remember { mutableFloatStateOf(0f) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing) {
        var last = 0L
        while (true) withFrameNanos {
            if (it - last > 80_000_000L) { // 12 кадров в секунду, как в исходнике
                last = it
                if (playing) tick++
                glitch *= 0.7f
            }
        }
    }
    Canvas(
        modifier.fillMaxWidth().height(150.dp).pointerInput(Unit) {
            var angle = 0f
            var p = 0f
            fun at(o: Offset) = atan2(o.y - size.height / 2f, o.x - size.width / 2f)
            detectDragGestures(
                onDragStart = { angle = at(it); p = prog },
                onDragEnd = { done() },
                onDragCancel = { done() }
            ) { ch, _ ->
                ch.consume()
                val now = at(ch.position)
                var delta = now - angle
                if (delta > PI) delta -= (2 * PI).toFloat()
                if (delta < -PI) delta += (2 * PI).toFloat()
                angle = now
                if (dur > 0) p = (p + delta / (2 * PI).toFloat() * TURN_MS / dur).coerceIn(0f, 1f)
                turn += delta * (180f / PI.toFloat())
                glitch = (glitch + abs(delta) * 2f).coerceAtMost(1f)
                change(p)
            }
        }
    ) {
        drawOrb(tick + (turn / 6f).toInt(), turn, glitch)
        // тонкая дуга вокруг шара: где мы в треке
        val r = size.height - 2.dp.toPx()
        val o = Offset((size.width - r) / 2f, 1.dp.toPx())
        drawArc(Color.White, -90f, 360f * progress.coerceIn(0f, 1f), false, o, Size(r, r), style = Stroke(1.5f * density))
    }
}
