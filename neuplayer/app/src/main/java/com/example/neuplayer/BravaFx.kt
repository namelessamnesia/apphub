package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Тема «Brodinski · Brava» (по обложке альбома Brava): почти чёрный фон, красное свечение, радужный хром и немного синего.
// Волна, полоса громкости и шрифт сделаны вне приложения и лежат здесь как есть, ничего не перерисовано:
//   · волна — красная светящаяся линия (`brava_wave.webp`, фон с белого переведён в прозрачность, tools/make_brava_art.py);
//   · громкость — радужный столбик с красным контуром (`brava_bar.webp`);
//   · шрифт «Брава» (`neu_brava.ttf`) собран из присланного листа букв, tools/build_brava_font.py.
// Добавлено вокруг них: толщина свечения волны от громкости трека, ядро и дымок на месте воспроизведения,
// дым и пузырьки поверх экрана (как от бульбулятора на обложке), виньетка и зерно. Цвета темы лежат в Theme.kt (`Colorways.brava`).

/** Ключ темы: по нему рамка экрана, дым и картинки-заглушки понимают, что рисовать. */
internal const val BRAVA = "brava"

/** Картинки темы: волна, столбик громкости и лист дыма. Загружаются один раз. */
object BravaArt {
    private var app: Context? = null
    private val cache = HashMap<Int, Bitmap>()
    private var puffs: Array<Bitmap>? = null
    val paint = Paint().apply { isFilterBitmap = true; isAntiAlias = true }
    val src = Rect()
    val dst = RectF()

    /** Цвета дыма по возрасту: у основания красный, дальше малиновый, фиолетовый и холодный серый. */
    private val tints: Array<PorterDuffColorFilter> = intArrayOf(
        0xFFFF3A2A.toInt(), 0xFFE03060.toInt(), 0xFF9A3C9E.toInt(),
        0xFF6A58D0.toInt(), 0xFF9094B8.toInt(), 0xFFA8A8BC.toInt()
    ).map { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }.toTypedArray()

    /** Оттенки плёнки пузыря: поворот цвета до ±55°. Толщина плёнки у настоящих пузырей разная, так один и тот же пузырь не повторяется один в один. */
    private val HUE_DEG = floatArrayOf(-55f, -32f, -14f, 0f, 14f, 32f, 55f)
    val HUE_N = HUE_DEG.size
    private val hues: Array<ColorMatrixColorFilter> = Array(HUE_DEG.size) { i ->
        val r = Math.toRadians(HUE_DEG[i].toDouble())
        val c = kotlin.math.cos(r).toFloat()
        val sn = sin(r).toFloat()
        // поворот оттенка с сохранением яркости (матрица hueRotate)
        ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            0.213f + c * 0.787f - sn * 0.213f, 0.715f - c * 0.715f - sn * 0.715f, 0.072f - c * 0.072f + sn * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + sn * 0.143f, 0.715f + c * 0.285f + sn * 0.140f, 0.072f - c * 0.072f - sn * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - sn * 0.787f, 0.715f - c * 0.715f + sn * 0.715f, 0.072f + c * 0.928f + sn * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )))
    }

    fun hue(i: Int): ColorMatrixColorFilter = hues[i.coerceIn(0, hues.size - 1)]

    fun init(ctx: Context) { app = ctx.applicationContext }

    @Synchronized
    private fun load(res: Int): Bitmap? = cache[res] ?: app?.let { c ->
        BitmapFactory.decodeResource(
            c.resources, res, BitmapFactory.Options().apply { inScaled = false }
        )?.also { cache[res] = it }
    }

    fun wave(): Bitmap? = load(R.drawable.brava_wave)
    fun bar(): Bitmap? = load(R.drawable.brava_bar)

    /**
     * Пузыри с радужной плёнкой: лист `brava_bubbles.webp` (две присланные картинки на чёрном фоне, яркость стала прозрачностью,
     * tools/make_brava_art.py). Прямоугольники x, y, ширина, высота: 0 большой с дымом и надписью, 1 вытянутый, 2 смятый, 3 шар.
     */
    private val BUBBLE_RECTS = intArrayOf(
        0, 0, 610, 600,
        614, 0, 328, 306,
        614, 310, 260, 227,
        614, 541, 290, 297
    )
    /** Четыре размера пузырей: какие картинки берутся, диаметр на экране «от, до» (dp), непрозрачность и скорость подъёма (чем крупнее, тем плавнее и прозрачнее). Шар идёт и средним, и малым. */
    val BUBBLE_SPRITES = arrayOf(intArrayOf(0), intArrayOf(1, 2), intArrayOf(3), intArrayOf(3))
    val BUBBLE_DIA = floatArrayOf(130f, 190f, 62f, 100f, 34f, 58f, 18f, 30f)
    val BUBBLE_ALPHA = floatArrayOf(0.5f, 0.62f, 0.8f, 0.85f)
    /** Базовые доли классов (сумма не важна, берётся отношение): крупный редко, шар чаще всех. Подряд одинаковая картинка не идёт, поэтому шар не бывает чаще половины, а крупный из-за этого выходит около 10% (проверено моделью). */
    val BUBBLE_SHARE = floatArrayOf(0.03f, 0.22f, 0.25f, 0.17f)
    val BUBBLE_SPEED = floatArrayOf(0.6f, 0.8f, 1f, 1.15f)

    fun bubbleSheet(): Bitmap? = load(R.drawable.brava_bubbles)

    /** Кладёт в [src] прямоугольник пузыря `i` на листе. */
    fun bubbleSrc(i: Int) {
        val k = i.coerceIn(0, BUBBLE_RECTS.size / 4 - 1) * 4
        src.set(BUBBLE_RECTS[k], BUBBLE_RECTS[k + 1], BUBBLE_RECTS[k] + BUBBLE_RECTS[k + 2], BUBBLE_RECTS[k + 1] + BUBBLE_RECTS[k + 3])
    }

    /** Один из четырёх клубов дыма (лист 2×2, белый с прозрачностью; красится цветовым фильтром). */
    @Synchronized
    fun puff(i: Int): Bitmap? {
        puffs?.let { return it[i and 3] }
        val sheet = load(R.drawable.brava_smoke) ?: return null
        val s = sheet.width / 2
        val list = Array(4) { k -> Bitmap.createBitmap(sheet, (k % 2) * s, (k / 2) * s, s, s) }
        puffs = list
        return list[i and 3]
    }

    /** Цвет дыма для возраста `f` (0 — только родился, 1 — рассеялся). */
    fun tint(f: Float): PorterDuffColorFilter = tints[(f * 5.99f).toInt().coerceIn(0, tints.size - 1)]

    /** Волна для виджета: та же картинка, середина по высоте; сыгранное яркое, остальное приглушено. */
    fun drawWidget(cv: android.graphics.Canvas, w: Float, h: Float, progress: Float) {
        val b = wave() ?: return
        val bandH = (b.height * 0.62f).toInt()
        val top = (b.height - bandH) / 2
        val from = Rect(0, top, b.width, top + bandH)
        val to = RectF(0f, 0f, w, h)
        val px = w * progress.coerceIn(0f, 1f)
        val p = Paint().apply { isFilterBitmap = true; isAntiAlias = true } // свой Paint: виджет рисуется не в основном потоке
        cv.save(); cv.clipRect(0f, 0f, px, h)
        p.alpha = 255
        cv.drawBitmap(b, from, to, p)
        cv.restore()
        cv.save(); cv.clipRect(px, 0f, w, h)
        p.alpha = 100
        cv.drawBitmap(b, from, to, p)
        cv.restore()
    }
}

/** Громкость в столбике `i` из `cols` с лёгким сглаживанием по соседям, чтобы кромка свечения не ступенилась. */
private fun ampAt(amps: FloatArray, i: Int, cols: Int): Float {
    val j = i.coerceIn(0, cols - 1)
    return amps[((j + 0.5f) / cols * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0f, 1f)
}

/**
 * Перемотка «Брава»: красная светящаяся линия с обложки, как нарисована, на всю ширину полосы.
 * Картинка режется на столбцы; высота каждого меняется с громкостью трека, поэтому на громких местах свечение толще,
 * на тихих линия тоньше. Сыгранное яркое, остальное приглушено. На месте воспроизведения горячее ядро и дымок.
 */
internal fun DrawScope.bravaWave(amps: FloatArray, est: Float, live: Float, t: Float, moving: Boolean) {
    val wave = BravaArt.wave() ?: return
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val px = w * est
    val cv = drawContext.canvas.nativeCanvas
    val p = BravaArt.paint
    p.colorFilter = null
    val cols = 72
    val bw = wave.width
    val sh = wave.height
    for (i in 0 until cols) {
        val a = 0.25f * ampAt(amps, i - 1, cols) + 0.5f * ampAt(amps, i, cols) + 0.25f * ampAt(amps, i + 1, cols)
        val xa = (i * w / cols).toInt().toFloat()
        val xb = if (i == cols - 1) w else ((i + 1) * w / cols).toInt().toFloat()
        val mid = (xa + xb) / 2f
        // у позиции воспроизведения линия чуть «дышит» в такт громкости
        val near = exp(-((mid - px) / (30f * d)).pow(2))
        val breath = if (moving) near * (0.22f * live + 0.05f * sin(t * 9f)) else 0f
        val k = (0.42f + 0.74f * a + breath).coerceIn(0.3f, 1.25f)
        val half = h * 0.5f * k
        BravaArt.src.set(i * bw / cols, 0, ((i + 1) * bw / cols).coerceAtLeast(i * bw / cols + 1), sh)
        BravaArt.dst.set(xa, cy - half, xb, cy + half)
        p.alpha = if (mid <= px) 255 else 96
        cv.drawBitmap(wave, BravaArt.src, BravaArt.dst, p)
    }
    val ink = Look.colors.ink
    // ядро и ореол на месте воспроизведения
    val r = 5f * d * (0.9f + 0.35f * live.coerceIn(0f, 1f))
    drawCircle(ink, r * 3.4f, Offset(px, cy), alpha = 0.16f)
    drawCircle(ink, r * 2.0f, Offset(px, cy), alpha = 0.32f)
    drawCircle(Color(0xFFFFEDE4), r * 0.75f, Offset(px, cy), alpha = 0.95f)
    if (!moving) return
    // дымок над позицией: девять клубов в разных фазах поднимаются, растут и краснеют в серое
    val n = 9
    val rise = (cy - 2f * d) * (0.65f + 0.7f * live.coerceIn(0f, 1f))
    for (j in 0 until n) {
        val ph = (t * 0.55f + j.toFloat() / n) % 1f
        val bmp = BravaArt.puff(j) ?: continue
        val x = px + sin(ph * 6f + j * 1.7f) * 9f * d * ph + (j % 3 - 1) * 2f * d
        val y = cy - 3f * d - ph * rise
        val sc = (10f + 34f * ph) * d / bmp.width
        p.colorFilter = BravaArt.tint(ph)
        p.alpha = (min(1f, ph / 0.12f) * (1f - ph).pow(1.4f) * 0.55f * 255f).toInt().coerceIn(0, 255)
        cv.save()
        cv.translate(x, y)
        cv.rotate(j * 47f + ph * 40f)
        cv.scale(sc, sc)
        cv.drawBitmap(bmp, -bmp.width / 2f, -bmp.height / 2f, p)
        cv.restore()
    }
    p.colorFilter = null
}

/**
 * Громкость «Брава»: радужный столбик с красным контуром с обложки, как нарисован. Выше уровня он призрачный,
 * ниже яркий; на уровне горячая риска со свечением. Пока тянешь, столбик чуть шире.
 */
internal fun DrawScope.bravaVolume(level: Float, grab: Boolean) {
    val bar = BravaArt.bar() ?: return
    val d = density
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val top = h * (1f - level.coerceIn(0f, 1f))
    // картинка вместе со свечением; ширина по её пропорциям, при касании шире
    val natural = h * bar.width / bar.height
    val bw = min(w, natural * (if (grab) 1.35f else 1f))
    val cv = drawContext.canvas.nativeCanvas
    val p = BravaArt.paint
    p.colorFilter = null
    BravaArt.dst.set(cx - bw / 2f, 0f, cx + bw / 2f, h)
    p.alpha = 64
    cv.drawBitmap(bar, null, BravaArt.dst, p)
    cv.save()
    cv.clipRect(0f, top, w, h)
    p.alpha = 255
    cv.drawBitmap(bar, null, BravaArt.dst, p)
    cv.restore()
    val half = bw * 0.30f
    drawCircle(Look.colors.ink, 6f * d, Offset(cx, top), alpha = 0.30f)
    drawLine(Color(0xFFFFEDE4), Offset(cx - half, top), Offset(cx + half, top), 1.8f * d, StrokeCap.Round)
}

// ───────────────────────── дым и пузырьки поверх экрана ─────────────────────────

private class Puff {
    var on = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var age = 0f
    var life = 1f
    var size = 0f
    var rot = 0f
    var spin = 0f
    var tex = 0
    var seed = 0f
    var amax = 0f
}

private class Bubble {
    var on = false
    var x = 0f      // где сейчас по горизонтали, без качания, px
    var y = 0f
    var vx = 0f     // собственный снос, px/с: затухает, дальше ведёт ветер
    var r = 0f      // половина большей стороны на экране, px
    var vy = 0f
    var age = 0f
    var seed = 0f
    var tex = 0     // номер картинки на листе пузырей
    var cls = 0     // размерный класс
    var tilt = 0f   // наклон, градусы
    var amax = 1f   // непрозрачность
    var flip = 1f   // 1 или −1: зеркало по горизонтали
    var hue = 3     // номер оттенка плёнки (BravaArt.hue)
    var sway = 0f   // размах качания из стороны в сторону, px
    var swayW = 1f  // его частота, рад/с
    var wob = 0.03f // дрожание формы (сплюснуться и вытянуться), доля
    var wobW = 5f   // его частота, рад/с
    var popAt = -1f // возраст, в котором лопнет (меньше нуля: долетит)
    var popT = -1f  // время с начала лопания (меньше нуля: цел)
}

/**
 * Дым как у бульбулятора: клубы рождаются у нижнего края тремя «струями», поднимаются, закручиваются, растут и тают;
 * цвет от красного у основания к фиолетовому и серому. Рядом поднимаются пузыри с радужной плёнкой (фото из `brava_bubbles.webp`: большой с дымом, вытянутый, смятый и шар;
 * четыре размера, чуть покачиваются на ходу). Количество дыма и скорость зависят
 * от громкости трека в этом месте, на резком скачке громкости (удар) выбрасывается дополнительный клуб.
 * Состояние живёт в этом объекте (никакого мерцания и никаких выделений памяти на кадр: частицы переиспользуются).
 */
internal class SmokeSim {
    private val rnd = java.util.Random(System.nanoTime()) // у каждого запуска своя последовательность: с фиксированным числом первые пузыри всегда одинаковые и стартуют из одного места
    private val puffs = Array(60) { Puff() }
    private val bubbles = Array(7) { Bubble() }
    private var acc = 0f
    private var bubbleIn = 2f + rnd.nextFloat() * 3f // секунд до следующего пузыря
    private var lastCls = -1   // что рождалось последним: подряд одинаковые не идут
    private var lastTex = -1
    private var lastTex2 = -1
    private val candCls = IntArray(8)    // кандидаты: класс и картинка (строятся из BUBBLE_SPRITES)
    private val candTex = IntArray(8)
    private val candW = FloatArray(8)
    private val candNow = FloatArray(8)
    private var candN = 0
    private val lanes = 5      // экран делится на полосы, новый пузырь не в тех же, что два последних
    private var lane1 = -1
    private var lane2 = -1
    private var clock = 0f
    var lastNs = 0L
    var level = 0.4f
    var alive = 0
        private set

    init {
        for (c in BravaArt.BUBBLE_SPRITES.indices) {
            val pick = BravaArt.BUBBLE_SPRITES[c]
            for (t in pick) {
                candCls[candN] = c
                candTex[candN] = t
                candW[candN] = BravaArt.BUBBLE_SHARE[c] / pick.size
                candN++
            }
        }
    }

    private fun spawn(w: Float, h: Float, d: Float) {
        val p = puffs.firstOrNull { !it.on } ?: return
        val col = when (rnd.nextInt(3)) { 0 -> 0.18f; 1 -> 0.5f; else -> 0.82f }
        p.on = true
        p.x = w * col + (rnd.nextFloat() - 0.5f) * w * 0.14f
        p.size = (70f + rnd.nextFloat() * 60f) * d
        p.y = h + p.size * 0.2f
        p.vy = -(60f + rnd.nextFloat() * 40f + 50f * level) * d
        p.vx = (rnd.nextFloat() - 0.5f) * 14f * d
        p.life = h / -p.vy * (0.85f + rnd.nextFloat() * 0.4f) // долетает почти до верха
        p.age = 0f
        p.rot = rnd.nextFloat() * 360f
        p.spin = (rnd.nextFloat() - 0.5f) * 14f
        p.tex = rnd.nextInt(4)
        p.seed = rnd.nextFloat()
        p.amax = 0.10f + 0.16f * level.coerceIn(0f, 1f)
    }

    /**
     * Выбор пузыря: кандидаты это пары «класс, картинка» из `BUBBLE_SPRITES`. Вес кандидата: доля класса `BUBBLE_SHARE`,
     * поровну между его картинками; та же картинка, что у прошлого пузыря, не берётся вовсе, а та, что была перед ним, берётся втрое реже;
     * тот же класс, что был последним, втрое реже; крупный только один на экране. Возвращает номер кандидата.
     */
    private fun pickCandidate(heroOn: Boolean): Int {
        var total = 0f
        for (i in 0 until candN) {
            var wgt = candW[i]
            if (candCls[i] == 0 && heroOn) wgt = 0f
            if (candTex[i] == lastTex) wgt = 0f else if (candTex[i] == lastTex2) wgt *= 0.3f
            if (candCls[i] == lastCls) wgt *= 0.3f
            candNow[i] = wgt
            total += wgt
        }
        var roll = rnd.nextFloat() * total
        for (i in 0 until candN) {
            roll -= candNow[i]
            if (roll < 0f) return i
        }
        for (i in candN - 1 downTo 0) if (candNow[i] > 0f) return i // запас на округление
        return 0
    }

    /** Ветер, px/с: медленно меняется со временем и высотой; один на всех, поэтому пузыри плывут согласованно, а не каждый сам по себе. */
    private fun wind(d: Float, y: Float): Float =
        (sin(clock * 0.21f + y * 0.0035f / d) * 14f + sin(clock * 0.09f + 1.7f) * 9f) * d

    private fun spawnBubble(w: Float, h: Float, d: Float) {
        val b = bubbles.firstOrNull { !it.on } ?: return
        var heroOn = false
        for (o in bubbles) if (o.on && o.cls == 0) heroOn = true
        val k = pickCandidate(heroOn)
        val cls = candCls[k]
        val tex = candTex[k]
        lastTex2 = lastTex
        lastTex = tex
        lastCls = cls
        // место: полоса экрана, которой не было у двух последних
        var lane = 0
        for (attempt in 0 until 8) {
            lane = rnd.nextInt(lanes)
            if (lane != lane1 && lane != lane2) break
        }
        lane2 = lane1
        lane1 = lane
        val dia = BravaArt.BUBBLE_DIA[cls * 2] + rnd.nextFloat() * (BravaArt.BUBBLE_DIA[cls * 2 + 1] - BravaArt.BUBBLE_DIA[cls * 2])
        b.on = true
        b.cls = cls
        b.tex = tex
        b.r = dia * d / 2f
        b.amax = (BravaArt.BUBBLE_ALPHA[cls] * (0.85f + 0.3f * rnd.nextFloat())).coerceAtMost(1f)
        b.x = (w * (lane + 0.1f + 0.8f * rnd.nextFloat()) / lanes).coerceIn(b.r * 0.4f, w - b.r * 0.4f)
        b.y = h + b.r
        b.vy = (34f + rnd.nextFloat() * 36f) * BravaArt.BUBBLE_SPEED[cls] * d
        b.vx = (rnd.nextFloat() - 0.5f) * 20f * d
        b.age = 0f
        b.seed = rnd.nextFloat()
        b.tilt = (rnd.nextFloat() - 0.5f) * 14f
        b.flip = if (cls != 0 && rnd.nextBoolean()) -1f else 1f // большой с надписью не зеркалим
        b.hue = if (cls == 0) 2 + rnd.nextInt(3) else rnd.nextInt(BravaArt.HUE_N)
        val big = (b.r / (90f * d)).coerceIn(0f, 1f) // 0 маленький, 1 крупный: крупные качаются шире, а плёнкой дрожат слабее
        b.sway = (4f + rnd.nextFloat() * 10f) * d * (0.8f + big)
        b.swayW = 0.5f + rnd.nextFloat() * 0.9f
        b.wob = (0.02f + 0.035f * rnd.nextFloat()) * (1.15f - 0.6f * big)
        b.wobW = 3.5f + rnd.nextFloat() * 4f
        // половина пузырей лопается на полпути (большой долетает до верха)
        b.popAt = if (cls != 0 && rnd.nextFloat() < 0.5f) h / b.vy * (0.3f + 0.5f * rnd.nextFloat()) else -1f
        b.popT = -1f
    }

    /** Один шаг: `target` — громкость трека сейчас (0..1), `emit` — играет ли музыка (на паузе новый дым не рождается). */
    fun step(dt: Float, w: Float, h: Float, d: Float, target: Float, emit: Boolean) {
        clock += dt
        val jump = target - level
        level += (target - level) * min(1f, dt * 4f)
        if (emit && w > 0f && h > 0f) {
            acc += (1.6f + 3.6f * level) * dt
            if (jump > 0.14f) acc += 2f // удар: короткий выброс
            while (acc >= 1f) { acc -= 1f; spawn(w, h, d) }
            bubbleIn -= dt
            if (bubbleIn <= 0f) {
                spawnBubble(w, h, d)
                // следующий через случайное время, не ровными интервалами: на громких местах чаще, иногда «пара» почти сразу
                val mean = 1f / (0.11f + 0.17f * level.coerceIn(0f, 1f))
                bubbleIn = if (rnd.nextFloat() < 0.18f) 0.6f + rnd.nextFloat() * 0.8f else 1.4f - ln(1f - rnd.nextFloat()) * mean
            }
        }
        var n = 0
        for (p in puffs) {
            if (!p.on) continue
            p.age += dt
            if (p.age >= p.life) { p.on = false; continue }
            n++
            val f = p.age / p.life
            // боковой «завиток»: сила растёт с возрастом
            val curl = sin(clock * 0.8f + p.y * 0.006f / d + p.seed * 6.28f) * 26f * d * f
            p.x += (p.vx + curl) * dt
            p.y += p.vy * dt
            p.vx *= 1f - 0.4f * dt
            p.rot += p.spin * dt
        }
        for (b in bubbles) {
            if (!b.on) continue
            b.age += dt
            b.y -= b.vy * (0.8f + 0.2f * sin(clock * 0.8f + b.seed * 6.28f)) * dt // подъём неровный: то чуть быстрее, то медленнее
            b.x += (b.vx + wind(d, b.y)) * dt
            b.vx *= 1f - 0.25f * dt
            if (b.popT >= 0f) {
                b.popT += dt
                if (b.popT > 0.16f) b.on = false
            } else if (b.popAt > 0f && b.age >= b.popAt) {
                b.popT = 0f
            }
            if (b.y < -b.r || b.x < -2f * b.r || b.x > w + 2f * b.r) b.on = false
            if (b.on) n++ // пузырь ещё на экране: кадры идут, пока он не уплыл
        }
        alive = n
    }

    fun draw(cv: android.graphics.Canvas, h: Float, d: Float) {
        val paint = BravaArt.paint
        for (p in puffs) {
            if (!p.on) continue
            val f = p.age / p.life
            val bmp = BravaArt.puff(p.tex) ?: continue
            val a = p.amax * min(1f, f / 0.1f) * (1f - f).pow(1.25f)
            if (a < 0.004f) continue
            val sc = p.size * (1f + 2.3f * f.pow(0.8f)) / bmp.width
            paint.colorFilter = BravaArt.tint(f)
            paint.alpha = (a * 255f).toInt().coerceIn(0, 255)
            cv.save()
            cv.translate(p.x, p.y)
            cv.rotate(p.rot)
            cv.scale(sc, sc)
            cv.drawBitmap(bmp, -bmp.width / 2f, -bmp.height / 2f, paint)
            cv.restore()
        }
        paint.colorFilter = null
        val sheet = BravaArt.bubbleSheet() ?: return
        for (b in bubbles) {
            if (!b.on) continue
            val x = b.x + sin(clock * b.swayW + b.seed * 6.28f) * b.sway
            val edge = (b.y / (0.15f * h)).coerceIn(0f, 1f) // у верха пузырь гаснет
            val pop = if (b.popT >= 0f) (b.popT / 0.16f).coerceIn(0f, 1f) else 0f // 0 цел, 1 лопнул
            val a = min(1f, b.age / 0.8f) * edge * b.amax * (1f - pop)
            if (a < 0.01f) continue
            BravaArt.bubbleSrc(b.tex)
            val s = b.r * 2f / maxOf(BravaArt.src.width(), BravaArt.src.height())
            val hw = BravaArt.src.width() * s / 2f
            val hh = BravaArt.src.height() * s / 2f
            BravaArt.dst.set(-hw, -hh, hw, hh)
            val q = sin(clock * b.wobW + b.seed * 12.5f) * b.wob // плёнка дрожит: то сплюснется, то вытянется
            val burst = 1f + 0.25f * pop                          // лопаясь, чуть раздувается и гаснет
            paint.alpha = (a * 255f).toInt().coerceIn(0, 255)
            paint.colorFilter = BravaArt.hue(b.hue)
            cv.save()
            cv.translate(x, b.y)
            cv.rotate(b.tilt + sin(clock * 0.6f + b.seed * 6.28f) * 4f) // чуть покачивается: блики и «окно» на плёнке не должны крутиться
            cv.scale(b.flip * (1f + q) * burst, (1f - q) * burst)
            cv.drawBitmap(sheet, BravaArt.src, BravaArt.dst, paint)
            cv.restore()
        }
        paint.colorFilter = null
        paint.alpha = 255
    }
}

/** Одна на всё приложение: слой дыма пропадает с подэкранов, и с `remember` дым и пузыри каждый раз начинались бы заново. */
private val sharedSim = SmokeSim()

/**
 * Слой дыма поверх экрана (тема «Brodinski · Brava»). Ничего не перехватывает: касания идут к экрану под ним.
 * Кадры идут, пока играет музыка и пока не рассеялся последний клуб; около 30 кадров в секунду, этого хватает для дыма.
 */
@Composable
fun BravaSmoke(c: PlayerController) {
    val ctx = LocalContext.current
    val sim = sharedSim
    val t = c.current
    val amps by produceState<FloatArray?>(null, t?.id) {
        value = null
        value = t?.let { WaveData.get(ctx, it) }
    }
    val playing = c.isPlaying
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing) {
        var last = 0L
        while (playing || sim.alive > 0) {
            withFrameNanos { now ->
                if (now - last >= 30_000_000L) { last = now; frame = now }
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val now = frame // чтение состояния: перерисовка на каждый кадр
        val dt = if (sim.lastNs == 0L || now <= sim.lastNs) 0f else min((now - sim.lastNs) / 1e9f, 0.1f)
        sim.lastNs = now
        val a = amps
        val dur = c.durationMs
        val target = if (a != null && a.size > 8 && dur > 0) {
            val pos = (c.positionMs.toFloat() / dur).coerceIn(0f, 1f) * (a.size - 1)
            val i = pos.toInt().coerceIn(0, a.size - 2)
            a[i] + (a[i + 1] - a[i]) * (pos - i)
        } else 0.5f
        sim.step(dt, size.width, size.height, density, target.coerceIn(0f, 1f), playing)
        sim.draw(drawContext.canvas.nativeCanvas, size.height, density)
    }
}

/**
 * Оформление экрана в теме «Brodinski · Brava»: тёмная виньетка по краям, красный отсвет снизу и плёночное зерно.
 * В остальных темах ничего не рисует.
 */
fun Modifier.bravaFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(31)
    val grain = List(2200) { Offset(r.nextFloat() * w, r.nextFloat() * h) }
    val vignette = Brush.radialGradient(
        0.0f to Color.Transparent,
        0.55f to Color.Transparent,
        1.0f to Color(0x9906030A),
        center = Offset(w / 2f, h / 2f),
        radius = kotlin.math.hypot(w, h) / 2f
    )
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        if (c.fx == BRAVA) {
            drawRect(vignette)
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, c.ink.copy(alpha = 0.10f)), startY = h * 0.72f, endY = h)
            )
            drawPoints(grain, PointMode.Points, Color.White.copy(alpha = 0.05f), strokeWidth = 1.2f * d, cap = StrokeCap.Round)
        }
    }
}
