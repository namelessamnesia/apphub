package com.example.neuplayer

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.AudioManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** Ключ темы «Кубик». */
const val CUBE_THEME = "cube"

/** Кубик и его положение живут, пока живо приложение: ушёл в библиотеку и вернулся — всё как оставил. */
private object CubeGame {
    val model = CubeModel()
    val view = CubeView()
}

private const val SNAP_ANGLE = 0.70f // ~40°: меньше — слой пружинит назад и трек не меняется
private const val QUARTER = (PI / 2).toFloat()

/** Один кадр перерисовки и всё, что меняется под пальцем. */
private class CubeAnim {
    var frame by mutableIntStateOf(0)
    var turn: CubeTurn? = null
    var pressed = -1
    var busy = false           // слой доезжает после отпускания
    var inertia: Job? = null
    var lastEmptyTap = 0L
    fun redraw() { frame++ }
}

private fun sceneFor(w: Float, h: Float) =
    CubeScene(CubeGame.model, CubeGame.view, w / 2f, h / 2f, min(w, h) / 5.3f)

/**
 * Экран плеера темы «Кубик»: чёрный фон и кубик, на нём все кнопки.
 *
 * Тап по наклейке — кнопка. Протянуть по кубику — повернуть слой, трек переключится
 * (влево или вверх — следующий, вправо или вниз — предыдущий). Протянуть по чёрному фону
 * или двумя пальцами — повертеть весь кубик. Двойной тап по фону — собрать кубик заново.
 */
@Composable
fun CubeStage(c: PlayerController, modifier: Modifier, onButton: (CubeFn) -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val anim = remember { CubeAnim() }
    val press by rememberUpdatedState(onButton)
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val path = remember { android.graphics.Path() }

    fun status() = CubeStatus(
        playing = c.isPlaying,
        liked = c.current?.let { it.id in c.favorites } == true,
        shuffle = c.shuffle,
        repeat = c.repeat
    )

    fun tap(fn: CubeFn) {
        when (fn) {
            CubeFn.NONE -> {}
            CubeFn.PLAY -> if (c.isPlaying) c.pause() else c.resume()
            CubeFn.LIKE -> c.current?.let { c.toggleFav(it) }
            CubeFn.SHUFFLE -> c.toggleShuffle()
            CubeFn.REPEAT -> c.cycleRepeat()
            CubeFn.BACK -> c.skipBy(-10_000L)
            CubeFn.FWD -> c.skipBy(10_000L)
            CubeFn.VOL_UP, CubeFn.VOL_DOWN -> {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (fn == CubeFn.VOL_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI // на экране ничего, кроме кубика, поэтому громкость показывает система
                )
            }
            else -> press(fn) // меню, библиотека и прочие экраны открывает страница плеера
        }
    }

    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                anim.inertia?.cancel()
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val scene = sceneFor(w, h)
                val index = if (anim.busy) null else scene.hit(scene.build(status(), null), down.position.x, down.position.y)
                val slop = viewConfiguration.touchSlop
                val spinPerPx = 3.6f / w
                var total = Offset.Zero
                var mode = 0 // 0 — ещё тап, 1 — крутим слой, 2 — вертим кубик
                var grabVec: FloatArray? = null
                var vx = 0f
                var vy = 0f
                var lastMove = down.uptimeMillis
                if (index != null) { anim.pressed = index; anim.redraw() }
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.filter { it.pressed }
                        if (fingers.isEmpty()) {
                            event.changes.forEach { it.consume() }
                            break
                        }
                        var d = Offset.Zero
                        fingers.forEach { d += it.positionChange() }
                        d /= fingers.size.toFloat()
                        event.changes.forEach { it.consume() }
                        total += d

                        if (fingers.size > 1 && mode != 2) { // два пальца — всегда вертим весь кубик
                            mode = 2
                            anim.turn = null
                            anim.pressed = -1
                        }
                        if (mode == 0 && total.getDistance() > slop) {
                            anim.pressed = -1
                            if (index != null) {
                                val (turn, vec) = sceneFor(w, h).grab(index, total.x, total.y)
                                anim.turn = turn
                                grabVec = vec
                                mode = 1
                            } else mode = 2
                        }
                        val vec = grabVec
                        if (mode == 1 && vec != null) {
                            anim.turn?.angle = (total.x * vec[0] + total.y * vec[1]).coerceIn(-QUARTER, QUARTER)
                            anim.redraw()
                        } else if (mode == 2 && d != Offset.Zero) {
                            CubeGame.view.rotate(d.y * spinPerPx, d.x * spinPerPx)
                            val now = fingers.first().uptimeMillis
                            val dt = (now - lastMove).coerceAtLeast(1L)
                            vx = d.x * spinPerPx / dt
                            vy = d.y * spinPerPx / dt
                            lastMove = now
                            anim.redraw()
                        }
                    }

                    when (mode) {
                        0 -> {
                            anim.pressed = -1
                            anim.redraw()
                            if (index != null) {
                                val fn = CubeGame.model.stickers[index].fn
                                if (fn != CubeFn.NONE) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                tap(fn)
                            } else if (!anim.busy) {
                                val now = SystemClock.uptimeMillis()
                                if (now - anim.lastEmptyTap < 350L) { // двойной тап по фону — собрать заново
                                    CubeGame.model.reset()
                                    CubeGame.view.reset()
                                    anim.redraw()
                                    anim.lastEmptyTap = 0L
                                } else anim.lastEmptyTap = now
                            }
                        }
                        1 -> {
                            val turn = anim.turn
                            if (turn != null) {
                                val done = abs(turn.angle) >= SNAP_ANGLE
                                val dir = if (turn.angle > 0f) 1 else -1
                                // направление пальца решает, вперёд по очереди или назад
                                val forward = if (abs(total.x) >= abs(total.y)) total.x < 0f else total.y < 0f
                                anim.busy = true
                                scope.launch {
                                    try {
                                        animate(turn.angle, if (done) dir * QUARTER else 0f, animationSpec = tween(170)) { value, _ ->
                                            turn.angle = value
                                            anim.redraw()
                                        }
                                        if (done) {
                                            CubeGame.model.turn(turn.axis, turn.layer, dir)
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            if (forward) c.next() else c.prev()
                                        }
                                    } finally {
                                        anim.turn = null
                                        anim.busy = false
                                        anim.redraw()
                                    }
                                }
                            }
                        }
                        2 -> {
                            // бросил с разгона — кубик ещё немного крутится сам
                            val still = SystemClock.uptimeMillis() - lastMove > 80L
                            if (!still && hypot(vx, vy) > 0.0008f) {
                                var sx = vx * 16f
                                var sy = vy * 16f
                                anim.inertia = scope.launch {
                                    while (hypot(sx, sy) > 0.002f) {
                                        withFrameNanos { }
                                        CubeGame.view.rotate(sy, sx)
                                        sx *= 0.94f
                                        sy *= 0.94f
                                        anim.redraw()
                                        delay(1)
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    // жест отменили (открылся другой экран) — не оставляем слой и кнопку зависшими
                    anim.pressed = -1
                    if (!anim.busy) anim.turn = null
                }
            }
        }
    ) {
        anim.frame // перерисовка под пальцем и во время анимации
        val scene = sceneFor(size.width, size.height)
        val frame = scene.build(status(), anim.turn, anim.pressed)
        drawIntoCanvas { canvas ->
            val cv = canvas.nativeCanvas
            for (poly in frame.polys) {
                val p = poly.pts
                path.rewind()
                path.moveTo(p[0], p[1])
                var i = 2
                while (i < p.size) {
                    path.lineTo(p[i], p[i + 1])
                    i += 2
                }
                path.close()
                paint.color = poly.color
                paint.shader = if (poly.color2 == poly.color) null
                else LinearGradient(poly.x0, poly.y0, poly.x1, poly.y1, poly.color, poly.color2, Shader.TileMode.CLAMP)
                cv.drawPath(path, paint)
            }
        }
    }
}
