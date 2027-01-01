package com.example.neuplayer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

// Две темы по обложкам Mayhem: «Mayhem · Оранж» (оранжевый на чёрном, как на листе букв) и «Mayhem · Серая»
// (серые с обложек на тёмно-сером). Цвета лежат в Theme.kt (`Colorways.mayhemRed`, `mayhemBw`), шрифт — `neu_mayhem.ttf`,
// зерно экрана — MayhemPaper.kt. Здесь: волны (готовая картинка «Сигнал» и две нарисованные перемотки) и печать обложек.
// Сами обложки и надпись с них в приложение не вставлены.

/** Ключи тем: по ним рамка экрана и печать обложек понимают, что рисовать. */
internal const val MAYHEM_RED = "mayhem_red"
internal const val MAYHEM_BW = "mayhem_bw"

/** Устойчивый «шум» 0..1 по двум числам: на каждом кадре одинаковый, поэтому ничего не мерцает. */
private fun mix(a: Int, b: Int): Float {
    var x = a * 374761393 + b * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

/** Четырёхлучевая искра ✦: середина (x,y), вылет луча r. */
private fun Path.flare(x: Float, y: Float, r: Float) {
    moveTo(x, y - r)
    cubicTo(x, y, x, y, x + r * .7f, y)
    cubicTo(x, y, x, y, x, y + r)
    cubicTo(x, y, x, y, x - r * .7f, y)
    cubicTo(x, y, x, y, x, y - r)
    close()
}

/**
 * Перемотка «Оплав» (тема «Mayhem · Оранж»): острые шипы вверх и подтёки с каплями вниз, как у оплавленного заголовка.
 * Длина — громкость трека; на месте воспроизведения искра ✦ (общая черта позиции — из `WaveSeek`).
 * Сыгранное — яркой краской, остальное — тёмной и вполсилы.
 */
internal fun DrawScope.melt(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val n = (w / (4.6f * d)).toInt().coerceAtLeast(10)
    val cw = w / n
    val spikes = arrayOf(Path(), Path()) // [сыграно, не сыграно]
    val stems = arrayOf(Path(), Path())
    val drops = arrayOf(ArrayList<Offset>(), ArrayList<Offset>())
    for (i in 0 until n) {
        val x = (i + 0.5f) * cw
        val a = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.06f, 1f)
        val p = if (x <= px) 0 else 1
        // шип вверх, вершина чуть сдвинута вправо, как зубец
        spikes[p].moveTo(x - cw * 0.38f, cy)
        spikes[p].lineTo(x + cw * 0.06f, cy - a * half)
        spikes[p].lineTo(x + cw * 0.38f, cy)
        spikes[p].close()
        // подтёк вниз: примерно у каждого второго столбика длинный с каплей, у остальных короткий
        val long = mix(i, 3) > 0.45f
        val len = a * half * (if (long) 0.55f + 0.45f * mix(i, 9) else 0.1f + 0.12f * mix(i, 5))
        stems[p].moveTo(x, cy)
        stems[p].lineTo(x, cy + len)
        if (long) drops[p].add(Offset(x, cy + len))
    }
    drawLine(c.echo[2], Offset(0f, cy), Offset(w, cy), 1.2f * d, alpha = 0.7f)
    drawPath(spikes[1], c.echo[2], alpha = 0.5f)
    drawPath(stems[1], c.echo[2], alpha = 0.5f, style = Stroke(1.5f * d, cap = StrokeCap.Round))
    drawPath(spikes[0], c.echo[1])
    drawPath(stems[0], c.echo[0], style = Stroke(1.7f * d, cap = StrokeCap.Round))
    for (o in drops[1]) drawCircle(c.echo[2], 1.9f * d, o, alpha = 0.6f)
    for (o in drops[0]) drawCircle(c.ink, 2.3f * d, o)
    // искра на месте воспроизведения: тёмная подложка, яркие лучи, светлая сердцевина
    val r = min(cy - d, 15f * d) * (0.85f + 0.3f * live.coerceIn(0f, 1f))
    drawPath(Path().apply { flare(px, cy, r * 1.3f) }, c.bg)
    drawPath(Path().apply { flare(px, cy, r) }, c.ink)
    drawPath(Path().apply { flare(px, cy, r * 0.4f) }, c.danger)
}

/**
 * Перемотка «Ксерокс» (тема «Mayhem · Серая»): растр под 45°, как у фотографий на плакате. Точки крупнеют к оси
 * и сливаются в чёрно-белое пятно; высота растра — громкость трека. Сыгранное — белое, остальное — серое и мельче.
 * На месте воспроизведения метка совмещения (круг с перекрестием), какие печатают на краях листа.
 */
internal fun DrawScope.screen45(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val cols = (w / (4.4f * d)).toInt().coerceAtLeast(10)
    val cw = w / cols
    val rows = (half / cw).toInt() + 1
    for (i in 0 until cols) {
        val x = (i + 0.5f) * cw
        val a = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.06f, 1f)
        val reach = a * half
        val played = x <= px
        for (k in -rows..rows) {
            if ((i + k) % 2 != 0) continue // шахматная решётка: соседи по диагонали, то есть растр под 45°
            val y = cy + k * cw
            val f = 1f - abs(y - cy) / reach // 1 у оси, 0 на кончике
            if (f <= 0f) continue
            val rad = cw * 0.72f * f.pow(0.8f)
            if (rad < 0.3f * d) continue
            if (played) drawCircle(c.ink, rad, Offset(x, y))
            else drawCircle(c.echo[2], rad * 0.85f, Offset(x, y), alpha = 0.55f)
        }
    }
    val r = min(cy - 5f * d, 9f * d) * (0.9f + 0.2f * live.coerceIn(0f, 1f))
    val arm = r + 4f * d
    val o = Offset(px, cy)
    drawCircle(c.bg, arm, o)
    drawCircle(c.ink, r, o, style = Stroke(1.2f * d))
    drawLine(c.ink, Offset(px - arm, cy), Offset(px + arm, cy), 1.2f * d)
    drawLine(c.ink, Offset(px, cy - arm), Offset(px, cy + arm), 1.2f * d)
    drawCircle(c.ink, 1.7f * d, o)
}

/** Картинки волны и звезды-колышка для «Сигнала»: по одной на каждую тему. Загружаются один раз. */
object MayhemArt {
    private var app: android.content.Context? = null
    private val cache = HashMap<Int, android.graphics.Bitmap>()
    val paint = android.graphics.Paint().apply { isFilterBitmap = true; isAntiAlias = true }
    val dst = android.graphics.RectF()
    /** Серую волну чуть подсвечиваем в сыгранной части: в файле она тёмная. */
    val bright = android.graphics.ColorMatrixColorFilter(
        android.graphics.ColorMatrix().apply { setScale(1.7f, 1.7f, 1.7f, 1f) }
    )

    fun init(ctx: android.content.Context) { app = ctx.applicationContext }

    @Synchronized
    private fun load(res: Int): android.graphics.Bitmap? = cache[res] ?: app?.let { c ->
        android.graphics.BitmapFactory.decodeResource(
            c.resources, res, android.graphics.BitmapFactory.Options().apply { inScaled = false }
        )?.also { cache[res] = it }
    }

    /**
     * Волна для виджета плеера: та же картинка, без звезды. Полоса виджета узкая (480×64), поэтому берём
     * среднюю часть картинки по высоте, чтобы волна не превращалась в тонкую ниточку.
     */
    fun drawWidget(cv: android.graphics.Canvas, bw: Boolean, w: Float, h: Float, progress: Float) {
        val b = wave(bw) ?: return
        val bandH = (b.height * 0.56f).toInt()
        val top = (b.height - bandH) / 2
        val src = android.graphics.Rect(0, top, b.width, top + bandH)
        val dst = android.graphics.RectF(0f, 0f, w, h)
        val px = w * progress.coerceIn(0f, 1f)
        val p = android.graphics.Paint().apply { isFilterBitmap = true; isAntiAlias = true } // свой Paint: виджет рисуется не в основном потоке
        p.colorFilter = if (bw) bright else null
        cv.save(); cv.clipRect(0f, 0f, px, h)
        p.alpha = 255
        cv.drawBitmap(b, src, dst, p)
        cv.restore()
        cv.save(); cv.clipRect(px, 0f, w, h)
        p.colorFilter = null
        p.alpha = if (bw) 110 else 100
        cv.drawBitmap(b, src, dst, p)
        cv.restore()
    }

    fun wave(bw: Boolean) = load(if (bw) R.drawable.mayhem_wave_bw else R.drawable.mayhem_wave_red)
    fun star(bw: Boolean) = load(if (bw) R.drawable.mayhem_star_bw else R.drawable.mayhem_star_red)
}

/**
 * Перемотка «Сигнал» (обе темы Mayhem): готовая картинка волны с логотипа на всю ширину полосы
 * (алая в «Mayhem · Оранж», серая в «Mayhem · Серая»). Форма у неё постоянная, как нарисована.
 * Сыгранное яркое, несыгранное тусклое. На месте воспроизведения звезда-колышек из своей картинки.
 */
internal fun DrawScope.signal(amps: FloatArray, est: Float, live: Float) {
    val bw = Look.colors.fx == MAYHEM_BW
    val wave = MayhemArt.wave(bw) ?: return
    val star = MayhemArt.star(bw)
    val w = size.width
    val h = size.height
    val px = w * est
    val cv = drawContext.canvas.nativeCanvas
    val p = MayhemArt.paint
    val dst = MayhemArt.dst
    dst.set(0f, 0f, w, h)
    p.colorFilter = if (bw) MayhemArt.bright else null
    cv.save()
    cv.clipRect(0f, 0f, px, h)
    p.alpha = 255
    cv.drawBitmap(wave, null, dst, p)
    cv.restore()
    cv.save()
    cv.clipRect(px, 0f, w, h)
    p.alpha = if (bw) 110 else 100
    p.colorFilter = null
    cv.drawBitmap(wave, null, dst, p)
    cv.restore()
    if (star != null) {
        val k = 0.92f + 0.08f * live.coerceIn(0f, 1f)
        val sh = h * k
        val sw = sh * star.width / star.height
        dst.set(px - sw / 2f, (h - sh) / 2f, px + sw / 2f, (h + sh) / 2f)
        p.alpha = 255
        cv.drawBitmap(star, null, dst, p)
    }
}

/**
 * Печать обложек как фотокопия: яркость, жёсткий контраст, затем краска от `dark` (тени) к `light` (света).
 * При `contrast = 1` это обычная двухкрасочная печать (`duo` в SpellFx.kt).
 */
internal fun photocopy(dark: Color, light: Color, contrast: Float): ColorFilter {
    fun row(a: Float, b: Float) = floatArrayOf(
        (b - a) * contrast * .299f, (b - a) * contrast * .587f, (b - a) * contrast * .114f, 0f,
        a * 255f + (b - a) * 127.5f * (1f - contrast)
    )
    return ColorFilter.colorMatrix(
        ColorMatrix(row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    )
}
