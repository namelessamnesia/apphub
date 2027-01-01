package com.example.neuplayer

import android.content.Context
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Тема «Pixel 3D»: всё собрано из кубиков-вокселей (три видимые грани: лицо, верх светлее, бок темнее).
 *  • Перемотка: волны трека не видно, ползунок — жёлтый смайлик из кубиков. Играет — прыгает в такт (с «сплющиванием» на приземлении),
 *    за ним тянется короткая волна из кубиков (высота — громкость трека в этой точке). Тянешь — смайлик приподнимается и дрожит.
 *  • Громкость: столбик из 10 кубиков. Смахнёшь кубик вбок — он и все кубики выше падают на пол справа, станет тише.
 *    Потянешь кубик с пола вверх — он возвращается в столбик (чем выше тянешь, тем больше кубиков), станет громче.
 *    Управляет громкостью системы (музыка), как остальные стили; кнопки телефона тоже двигают кубики.
 * Картинок нет — всё рисуется кодом.
 */

private val PIX_STOPS = listOf(Color(0xFF4AA8F0), Color(0xFF6F6CF0), Color(0xFF9A5CF0), Color(0xFFB84CF0))

/** Цвет кубика: от голубого через индиго к фиолетовому; t = 0…1. */
private fun pixGrad(t: Float): Color {
    val u = t.coerceIn(0f, 0.999f) * 3f
    val i = u.toInt()
    return lerp(PIX_STOPS[i], PIX_STOPS[i + 1], u - i)
}

private val vpath = Path()

/** Один кубик: (x, y) — левый верх лицевой грани, s — сторона. Верхняя и боковая грани уходят вверх-вправо. */
private fun DrawScope.voxel(x: Float, y: Float, s: Float, c: Color) {
    val d = s * 0.42f
    drawRect(c, Offset(x, y), Size(s, s))
    vpath.reset()
    vpath.moveTo(x, y); vpath.lineTo(x + d, y - d); vpath.lineTo(x + s + d, y - d); vpath.lineTo(x + s, y); vpath.close()
    drawPath(vpath, lerp(c, Color.White, 0.28f))
    vpath.reset()
    vpath.moveTo(x + s, y); vpath.lineTo(x + s + d, y - d); vpath.lineTo(x + s + d, y + s - d); vpath.lineTo(x + s, y + s); vpath.close()
    drawPath(vpath, lerp(c, Color.Black, 0.38f))
    drawRect(Color.Black.copy(alpha = 0.14f), Offset(x, y), Size(s, s), style = Stroke(max(0.6f, s * 0.03f)))
}

// ───────────────────────── смайлик-ползунок ─────────────────────────

private val SMILEY_Y = Color(0xFFF5B32C)
private val SMILEY_DARK = Color(0xFF2B2321)

/** 11×11: круг из кубиков, '#' — жёлтый, 'o' — тёмный (глаза и улыбка). */
private val SMILEY: Array<CharArray> = Array(11) { r ->
    CharArray(11) { c -> if (hypot(c - 5.0, r - 5.0) > 5.2) '.' else '#' }
}.also { g ->
    listOf(3 to 3, 4 to 3, 3 to 7, 4 to 7, 6 to 2, 7 to 3, 8 to 4, 8 to 5, 8 to 6, 7 to 7, 6 to 8).forEach { (r, c) -> g[r][c] = 'o' }
}

private fun cellOf(h: Float, d: Float): Float = min(5f * d, h * 0.52f / 11f)

/** Позиция 0..1 по касанию в точке [x]: палец держит центр смайлика, сам он не вылезает за края полосы. */
fun pixelSeek(x: Float, w: Float, h: Float, d: Float): Float {
    val pad = 11f * cellOf(h, d) / 2f
    return ((x - pad) / (w - 2f * pad).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

/** `est` — позиция 0..1, `live` — громкость трека здесь (0..1), `t` — секунды, `moving` — играет, `grab` — смайлик держат. */
fun DrawScope.pixelSlider(est: Float, live: Float, t: Float, moving: Boolean, grab: Boolean) {
    val dp = density
    val w = size.width
    val h = size.height
    val cell = cellOf(h, dp)
    val fw = 11f * cell
    val cx = fw / 2f + (w - fw).coerceAtLeast(0f) * est.coerceIn(0f, 1f)
    val ground = h - 12f * dp
    val ph = (t % 0.5f) / 0.5f
    val hopMax = 16f * dp
    val hop = if (moving && !grab) abs(sin(PI.toFloat() * ph)) * hopMax else 0f
    val lift = if (grab) 10f * dp else 0f

    // короткая волна из кубиков за смайликом: ближние столбики выше, дальние ниже
    if (moving || grab) {
        val bs = 5f * dp
        val gap = 7.5f * dp
        val cols = 7
        for (k in cols - 1 downTo 0) {
            val x = cx - fw / 2f - (k + 1) * gap
            if (x < 0f) continue
            val amp = (0.5f + 0.5f * sin(t * 7f + k * 0.8f)) * (0.5f + 0.5f * (1f - ph))
            val n = (amp * (1f + live * 3f) * (1f - k / (cols + 1f))).roundToInt().coerceAtLeast(1)
            val col = pixGrad(k / (cols - 1f))
            for (j in 0 until n) voxel(x, ground - (j + 1) * bs, bs, col)
        }
    }

    // тень на земле сужается, пока смайлик в воздухе
    val air = hop + lift
    val rx = fw * 0.62f * (1f - air / (70f * dp)).coerceIn(0.5f, 1f)
    drawOval(Look.colors.ink.copy(alpha = 0.14f), Offset(cx + 4f * dp - rx, ground + 2f * dp), Size(rx * 2f, 10f * dp))

    // смайлик: на приземлении сплющивается, в прыжке слегка вытягивается
    val sy = if (moving && !grab && hop < 2.5f * dp) 0.86f else 1f + min(hop / hopMax, 1f) * 0.06f
    withTransform({
        translate(cx, ground - hop - lift)
        if (grab) rotate(sin(t * 16f) * 4f, Offset.Zero)
        scale(1f / sy, sy, Offset.Zero)
    }) {
        for (r in 10 downTo 0) for (c in 0..10) {
            val ch = SMILEY[r][c]
            if (ch != '.') voxel(-fw / 2f + c * cell, (r - 11) * cell, cell, if (ch == 'o') SMILEY_DARK else SMILEY_Y)
        }
    }
}

// ───────────────────────── громкость из кубиков ─────────────────────────

private const val CUBES_N = 10
private const val UW = 3.67f   // ширина всей сцены в кубиках (столбик, зазор, куча на полу и глубина граней)
private const val UH = 10.67f  // высота: столбик, глубина верхних граней и плита пола

/** Координаты в кубиках: x вправо, y вниз; пол на y = CUBES_N. Кубик i стоит в столбике на высоте i либо лежит в куче справа. */
private class CubeSim(val n: Int, vol0: Int) {
    val x = FloatArray(n)
    val y = FloatArray(n)
    val vx = FloatArray(n)
    val vy = FloatArray(n)
    val st = IntArray(n)                     // 0 лежит, 1 в столбике, 2 летит
    val kick = FloatArray(n) { 0.21f }       // толчок вбок при броске

    fun stackY(i: Int) = n - (i + 1f)
    fun pileX(i: Int) = 1.25f + (n - 1 - i) % 2
    fun pileY(i: Int) = n - ((n - 1 - i) / 2 + 1f)

    init {
        for (i in 0 until n) {
            if (i < vol0) { x[i] = 0f; y[i] = stackY(i); st[i] = 1 } else { x[i] = pileX(i); y[i] = pileY(i); st[i] = 0 }
        }
    }

    fun throwFrom(i: Int, k: Float) { for (j in i until n) kick[j] = k }

    fun atRest(vol: Int): Boolean {
        for (i in 0 until n) {
            if (i < vol) { if (abs(x[i]) > 0.003f || abs(y[i] - stackY(i)) > 0.003f) return false } else if (st[i] != 0) return false
        }
        return true
    }

    /** Один шаг физики; [k] — сколько «кадров по 1/60 с» прошло. */
    fun step(vol: Int, k: Float) {
        for (i in 0 until n) {
            if (i < vol) {
                st[i] = 1
                val f = 1f - 0.72f.pow(k)
                x[i] += (0f - x[i]) * f
                y[i] += (stackY(i) - y[i]) * f
            } else {
                if (st[i] == 1) { st[i] = 2; vy[i] = -0.21f; vx[i] = kick[i] }
                val tx = pileX(i)
                val ty = pileY(i)
                if (st[i] == 2) {
                    vy[i] += 0.029f * k
                    y[i] += vy[i] * k
                    x[i] += vx[i] * k
                    vx[i] *= 0.94f.pow(k)
                    x[i] += (tx - x[i]) * (1f - 0.9f.pow(k))
                    if (y[i] >= ty && vy[i] > 0f) {
                        y[i] = ty
                        vy[i] *= -0.35f
                        if (abs(vy[i]) < 0.083f) { st[i] = 0; x[i] = tx }
                    }
                } else { x[i] = tx; y[i] = ty }
            }
        }
    }
}

private class CubeGeo(w: Float, h: Float) {
    val s = min(w / UW, h / UH)
    val ox = (w - UW * s) / 2f
    val oy = (h - UH * s) / 2f + 0.42f * s
}

/** Громкость кубиками рядом с обложкой. Управляет громкостью системы (музыка). Стиль — [VolStyle.CUBES]. Нужна ширина около 76 dp. */
@Composable
fun CubeVolume(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val stream = AudioManager.STREAM_MUSIC
    val maxVol = remember { am.getStreamMaxVolume(stream).coerceAtLeast(1) }
    val sysCubes = { (am.getStreamVolume(stream).toFloat() / maxVol * CUBES_N).roundToInt().coerceIn(0, CUBES_N) }
    var vol by remember { mutableIntStateOf(sysCubes()) }
    var touching by remember { mutableStateOf(false) }
    var frame by remember { mutableLongStateOf(0L) }
    val sim = remember { CubeSim(CUBES_N, vol) }
    val order = remember { IntArray(CUBES_N) }

    val setVol: (Int) -> Unit = { v ->
        val nv = v.coerceIn(0, CUBES_N)
        if (nv != vol) {
            vol = nv
            am.setStreamVolume(stream, (nv.toFloat() / CUBES_N * maxVol).roundToInt(), 0)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    // кнопки телефона двигают кубики
    LaunchedEffect(Unit) {
        while (true) {
            if (!touching) { val s = sysCubes(); if (s != vol) vol = s }
            delay(400)
        }
    }
    // кадры только пока что-то движется
    LaunchedEffect(vol) {
        var last = 0L
        do {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else (now - last) / 1e9f
                last = now
                sim.step(vol, (dt * 60f).coerceIn(0f, 2.5f))
                frame = now
            }
        } while (!sim.atRest(vol))
    }

    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val geo = CubeGeo(size.width.toFloat(), size.height.toFloat())
                val ux = (down.position.x - geo.ox) / geo.s
                val uy = (down.position.y - geo.oy) / geo.s
                var kind = 0 // 1 — кубик в столбике, 2 — куча на полу
                var idx = 0
                val v0 = vol
                if (ux < 1.2f) {
                    if (uy in 0f..(CUBES_N + 0.3f)) {
                        val i = floor(CUBES_N - uy).toInt().coerceIn(0, CUBES_N - 1)
                        if (i < vol) { kind = 1; idx = i }
                    }
                } else if (vol < CUBES_N) kind = 2
                if (kind == 0) return@awaitEachGesture
                touching = true
                if (kind == 2) setVol(v0 + 1)
                var done = false
                val x0 = down.position.x
                val y0 = down.position.y
                val slop = 10.dp.toPx()
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) {
                        if (kind == 1 && !done) { sim.throwFrom(idx, 0.21f); setVol(idx) } // тап по кубику
                        ch.consume()
                        break
                    }
                    val dx = ch.position.x - x0
                    if (kind == 1 && !done && abs(dx) > slop) {
                        done = true
                        sim.throwFrom(idx, if (dx > 0f) 0.29f else -0.12f)
                        setVol(idx)
                    }
                    if (kind == 2) setVol(min(CUBES_N, v0 + 1 + max(0, floor((y0 - ch.position.y) / geo.s).toInt())))
                    ch.consume()
                }
                touching = false
            }
        }
    ) {
        @Suppress("UNUSED_VARIABLE") val fr = frame // перерисовка на каждый кадр физики
        val geo = CubeGeo(size.width, size.height)
        val s = geo.s
        drawRect(Look.colors.line, Offset(geo.ox, geo.oy + CUBES_N * s), Size(3.4f * s, 0.25f * s))
        // порядок рисования: нижние первыми, при равной высоте левые первыми
        for (i in 0 until CUBES_N) order[i] = i
        for (a in 1 until CUBES_N) {
            val v = order[a]
            var b = a - 1
            while (b >= 0 && (sim.y[order[b]] < sim.y[v] || (sim.y[order[b]] == sim.y[v] && sim.x[order[b]] > sim.x[v]))) { order[b + 1] = order[b]; b-- }
            order[b + 1] = v
        }
        for (i in order) voxel(geo.ox + sim.x[i] * s, geo.oy + sim.y[i] * s, s, pixGrad(i / (CUBES_N - 1f)))
    }
}

/** Образец в меню «Оформление»: только столбик до уровня [level]. */
fun DrawScope.cubesPreview(level: Float) {
    val n = CUBES_N
    val s = min(size.width / 1.45f, size.height / (n + 0.5f))
    val ox = (size.width - 1.42f * s) / 2f
    val oy = (size.height - (n + 0.45f) * s) / 2f + 0.42f * s
    val on = (level.coerceIn(0f, 1f) * n).roundToInt()
    for (i in 0 until on) voxel(ox, oy + (n - (i + 1)) * s, s, pixGrad(i / (n - 1f)))
    drawRect(Look.colors.line, Offset(ox, oy + n * s), Size(1.4f * s, 0.2f * s))
}
