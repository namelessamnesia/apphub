package com.example.neuplayer

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Перемотка «Луч»: синяя линия света, которая и есть волна, и звезда-колышек на месте воспроизведения.
 * Всё сделано светом (сложением цветов), поэтому звезда и линия не стоят рядом, а перетекают друг в друга:
 *   · у звезды линия утолщается и разгорается тем же светом, что и лучи звезды, шва между ними нет;
 *   · позади звезды сыгранное горит ярко, впереди линия приглушена;
 *   · ореол вокруг линии толще на громких местах трека (это и есть форма волны);
 *   · пока играет, звезда чуть растягивается и тянет за собой светящийся хвост; пока её тянут пальцем,
 *     хвост длиннее и зависит от скорости и направления, как у кометы.
 * Три версии одной волны, у всех один и тот же ореол без текстуры (отличается только цвет света):
 *   · «Луч» (`WaveStyle.BEAM`): синий свет; все спрайты (звезда, хвост, ореол, ядро) считаются один раз при первом показе;
 *   · «Дымка» (`WaveStyle.MIST`): то же в стальных тонах (`STEEL_SET`);
 *   · «Блик» (`WaveStyle.SHEEN`): то же в шалфейно-серых тонах (`SAGE_SET`).
 * Текстурной заливки позади линии нет (убрана 15.12.2026 по просьбе: «Дымка» и «Блик» были залиты картинкой).
 * Рисуется сложением, поэтому на светлых темах почти не видно: волна рассчитана на тёмный фон.
 */

private fun ss(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Точка света силой [i] (0..1) основного цвета (r, g, b): у сильных точек белеет не больше чем на [whiten]. Цвет без премультипликации, альфа = сила. */
private fun lightPx(i: Float, whiten: Float, r0: Float, g0: Float, b0: Float): Int {
    val a = i.coerceIn(0f, 1f)
    val m = ss(0.30f, 0.85f, a) * whiten
    val r = r0 + (1f - r0) * m
    val g = g0 + (1f - g0) * m
    val b = b0 + (1f - b0) * m
    return ((a * 255f + 0.5f).toInt() shl 24) or
        ((r * 255f + 0.5f).toInt() shl 16) or
        ((g * 255f + 0.5f).toInt() shl 8) or
        (b * 255f + 0.5f).toInt()
}

private fun makeBitmap(w: Int, h: Int, fill: (Int, Int) -> Int): Bitmap {
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) px[y * w + x] = fill(x, y)
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
}

/** Спрайты одной палитры (основной цвет r, g, b): у «Луча» синяя, у «Дымки» стальная, у «Блика» шалфейно-серая. */
private class BeamSet(val cr: Float, val cg: Float, val cb: Float) {
    /** Четырёхконечная звезда: вогнутые лучи, белая сердцевина, синее свечение, лёгкое зерно как на картинке. */
    val star: Bitmap by lazy {
        val n = 192
        val rnd = java.util.Random(5)
        val eps = 0.05f
        val e4 = eps.pow(0.4f)
        makeBitmap(n, n) { x, y ->
            val u = (x + 0.5f) / (n / 2f) - 1f
            val v = (y + 0.5f) / (n / 2f) - 1f
            val a = sqrt(u * u + eps * eps).pow(0.4f)
            val b = sqrt(v * v + eps * eps).pow(0.4f)
            var i = exp(-(3.6f * max(0f, a + b - 2f * e4)).pow(1.25f)) * 1.3f
            i = i.coerceIn(0f, 1f) * ss(1f, 0.72f, sqrt(u * u + v * v))
            i = (i * (0.9f + 0.2f * rnd.nextFloat())).coerceIn(0f, 1f)
            lightPx(i, 1f, cr, cg, cb)
        }
    }

    /** Хвост: ярче всего у правого края (там звезда), к левому гаснет; тонкий по высоте. Для хвоста вправо рисуется зеркально. */
    val tail: Bitmap by lazy {
        makeBitmap(128, 32) { x, y ->
            val u = (x + 0.5f) / 128f
            val v = ((y + 0.5f) / 16f - 1f) * 3f
            lightPx(u.pow(1.6f) * exp(-v * v), 0.6f, cr, cg, cb)
        }
    }

    /** Ореол: вертикальный профиль, один столбец; растягивается по высоте громкости. */
    val halo: Bitmap by lazy {
        makeBitmap(1, 64) { _, y ->
            val q = abs((y + 0.5f) / 32f - 1f)
            lightPx(exp(-(q * 2.1f).pow(1.8f)), 0f, cr, cg, cb)
        }
    }

    /** Ядро: тонкая светлая линия по оси; профиль на высоте от −2 до 2 «толщин». */
    val core: Bitmap by lazy {
        makeBitmap(1, 48) { _, y ->
            val q = ((y + 0.5f) / 24f - 1f) * 2f
            lightPx(exp(-(1.5f * q).pow(2)), 0.75f, cr, cg, cb)
        }
    }

    private fun addPaint() = Paint().apply {
        isFilterBitmap = true
        isAntiAlias = false
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }

    val haloPaint = addPaint()
    val corePaint = addPaint()
    val tailPaint = addPaint()
    val starPaint = addPaint()
}

/** Вид «Луча»: цвет света. */
internal enum class BeamLook { BLUE, STEEL, SAGE }

private val BLUE_SET = BeamSet(0.10f, 0.55f, 1f)
private val STEEL_SET = BeamSet(0.46f, 0.64f, 0.78f)
private val SAGE_SET = BeamSet(0.62f, 0.74f, 0.68f)
private val dst = RectF()

/** То, что «Лучу» нужно помнить между кадрами: скорость звезды и плавные переходы. Рисование идёт по одному кадру за раз. */
private object BeamState {
    var lastNs = 0L
    var lastEst = 0f
    var vel = 0f      // доля трека в секунду, со знаком
    var dir = 1       // куда ползёт звезда: 1 вправо, −1 влево (хвост остаётся с другой стороны)
    var grabK = 0f    // 0..1: звезду тянут пальцем
    var moveK = 0f    // 0..1: музыка играет

    fun step(est: Float, moving: Boolean, grab: Boolean) {
        val now = System.nanoTime()
        val dt = (now - lastNs) / 1e9f
        if (dt > 0.12f) { // долго не рисовали (экран закрывался, меню): начинаем с нуля
            vel = 0f
            lastNs = now
            lastEst = est
            return
        }
        if (dt < 0.0005f) return // несколько вызовов в один кадр (образцы в меню)
        val vi = ((est - lastEst) / dt).coerceIn(-4f, 4f)
        vel += (vi - vel) * min(1f, dt * 10f)
        grabK += ((if (grab) 1f else 0f) - grabK) * min(1f, dt * 14f)
        moveK += ((if (moving) 1f else 0f) - moveK) * min(1f, dt * 6f)
        if (abs(vel) > 0.05f) dir = if (vel >= 0f) 1 else -1
        lastNs = now
        lastEst = est
    }
}

/** Основной размер звезды на полосе высотой [h]. */
private fun beamSize(h: Float, d: Float): Float = min(h * 0.88f, 88f * d)

/** Позиция 0..1 по касанию в точке [x]: под пальцем центр звезды, а сама звезда не вылезает за края полосы. */
fun beamSeek(x: Float, w: Float, h: Float, d: Float): Float {
    val pad = beamSize(h, d) * 0.30f
    return ((x - pad) / (w - 2f * pad).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

/** Громкость в точке `f` (0..1 по ширине): линейно между соседними колонками. */
private fun ampAtX(a: FloatArray, f: Float): Float {
    val pos = (f * a.size - 0.5f).coerceIn(0f, a.size - 1.001f)
    val i = pos.toInt()
    return (a[i] + (a[i + 1] - a[i]) * (pos - i)).coerceIn(0f, 1f)
}

/**
 * Рисует «Луч». `amps` — громкость по колонкам (с пульсом у позиции), `est` — позиция 0..1, `live` — громкость сейчас,
 * `t` — время в секундах, `moving` — играет, `grab` — звезду тянут пальцем.
 */
internal fun DrawScope.beamWave(amps: FloatArray, est: Float, live: Float, t: Float, moving: Boolean, grab: Boolean, look: BeamLook = BeamLook.BLUE) {
    val art = when (look) { BeamLook.BLUE -> BLUE_SET; BeamLook.STEEL -> STEEL_SET; BeamLook.SAGE -> SAGE_SET }
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val cv = drawContext.canvas.nativeCanvas
    val st = BeamState
    val e = est.coerceIn(0f, 1f)
    st.step(e, moving, grab)

    val s0 = beamSize(h, d)
    val pad = s0 * 0.30f
    val xs = pad + (w - 2f * pad).coerceAtLeast(1f) * e
    val sp = min(abs(st.vel) / 1.2f, 1f) // 0 — стоит или плывёт вместе с треком, 1 — быстрая перемотка
    val s = s0 * (1f + 0.06f * (live.coerceIn(0f, 1f) - 0.35f) * st.moveK + 0.16f * st.grabK)

    // линия: ореол и ядро столбцами. Границы столбцов по целым пикселям, чтобы сложение не давало полос
    val cols = 160
    val sig = s * 0.30f
    val tr = s * 0.22f
    for (i in 0 until cols) {
        val xa = (i * w / cols).toInt().toFloat()
        val xb = if (i == cols - 1) w else ((i + 1) * w / cols).toInt().toFloat()
        if (xb <= xa) continue
        val xc = (xa + xb) / 2f
        val amp = ampAtX(amps, xc / w)
        val dd = xc - xs
        val near = exp(-(dd / sig).pow(2)) // близость к звезде: там свет разгорается
        val base = (1f - ss(0f, tr, dd) * 0.58f) * ss(0f, 0.07f * w, xc) * ss(0f, 0.07f * w, w - xc)
        val aHalo = min(base + 0.55f * near, 1.6f)
        val aCore = min(base + 1.1f * near, 1f)
        val half = (h / 2f - 2f * d) * (0.08f + 0.92f * amp)
        dst.set(xa, cy - half, xb, cy + half)
        art.haloPaint.alpha = ((0.35f + 0.65f * amp) * aHalo * 0.85f * 255f).toInt().coerceIn(0, 255)
        cv.drawBitmap(art.halo, null, dst, art.haloPaint)
        val ch = 0.9f * d + 5f * d * near
        art.corePaint.alpha = (aCore * 255f).toInt().coerceIn(0, 255)
        dst.set(xa, cy - 2f * ch, xb, cy + 2f * ch)
        cv.drawBitmap(art.core, null, dst, art.corePaint)
    }

    // хвост за звездой: короткий, пока играет, и длинный, когда тянут; растёт со скоростью, лежит против направления движения
    val tailL = s * (0.16f + 0.22f * st.moveK + 1.5f * sp)
    val th = (s * 0.045f * (1f - 0.35f * sp) + 1.2f * d) * 3f
    art.tailPaint.alpha = ((0.55f + 0.4f * sp) * 255f).toInt().coerceIn(0, 255)
    cv.save()
    if (st.dir < 0) cv.scale(-1f, 1f, xs, cy)
    dst.set(xs - tailL, cy - th, xs, cy + th)
    cv.drawBitmap(art.tail, null, dst, art.tailPaint)
    cv.restore()

    // сама звезда: при быстром движении вытягивается вдоль линии, вертикальный луч слегка мерцает
    val sx = s * (1f + 0.35f * sp) / 2f
    val sy = s * (0.95f + 0.05f * sin(t * 2.3f)) / 2f
    art.starPaint.alpha = 255
    dst.set(xs - sx, cy - sy, xs + sx, cy + sy)
    cv.drawBitmap(art.star, null, dst, art.starPaint)
}
