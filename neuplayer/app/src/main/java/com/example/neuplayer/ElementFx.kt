package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.sin

// Тема «Стихии» (картинки нарисованы в ChatGPT): десять стихий, у каждой своя волна-перемотка, столбик громкости и рука.
// Рука — «ползунок»: в волне она стоит на месте воспроизведения, в громкости держит уровень; пока тянешь, поза меняется.
// Картинки лежат тремя листами в res/drawable-nodpi (чёрный фон уже вырезан в прозрачность, цвета свои — красить не нужно):
//   el_waves.webp — 10 полос 1152×126, порядок как в [Element];
//   el_hands.webp — 7 рук в ряд × 2 позы (верхний ряд — покой, нижний — хват), порядок рук в поле [Element.hand];
//     у Рыцаря (5) и Колдуна (6) поза хвата такая же, как покой: отдельной картинки нет;
//   el_bars.webp  — 10 столбиков громкости в ряд, порядок как в [Element] (у Рыцаря меч, у Колдуна посох).

enum class Element(
    val key: String,
    val label: String,
    val note: String,
    val tint: Color,   // основной цвет стихии: иконки, подсветка
    val glow: Color,   // светлая сердцевина: штрихи, позиция, свечение под рукой
    val hand: Int      // какая из пяти рук держит ползунок
) {
    STORM("storm", "Гроза", "Синяя молния, рука в разрядах", Color(0xFF3C8CFF), Color(0xFFBFE4FF), 0),
    LAVA("lava", "Магма", "Расплав с каменной коркой, когтистые руки", Color(0xFFFF7A1A), Color(0xFFFFD27A), 2),
    VOID("void", "Бездна", "Фиолетовый дым, рука в синих искрах", Color(0xFF7B4DFF), Color(0xFFC9B2FF), 1),
    BLOOD("blood", "Кровь", "Алые потёки, окровавленная ладонь", Color(0xFFE02A24), Color(0xFFFF9A8A), 3),
    GOLD("gold", "Золото", "Золотая молния на чёрном", Color(0xFFE6BE6A), Color(0xFFFFF0C0), 0),
    EMBER("ember", "Жар", "Пламя и угли, когтистые руки", Color(0xFFE8701A), Color(0xFFFFC070), 2),
    BONE("bone", "Прах", "Кость и песок, бледный дым", Color(0xFFD8C4A0), Color(0xFFFFF4DC), 0),
    NEBULA("nebula", "Туманность", "Розово-фиолетовое облако, чёрная рука на звёздном небе", Color(0xFFE8688A), Color(0xFFFFB78A), 4),
    KNIGHT("knight", "Рыцарь", "Каменная дорожка с мхом, латная перчатка, громкость — меч", Color(0xFF7E9A4E), Color(0xFFD2DCC0), 5),
    SORCERER("sorcerer", "Колдун", "Фиолетовая каменистая тропа, рука зомби, громкость — посох", Color(0xFF6F5BE6), Color(0xFFA8EBC8), 6)
}

/** Листы картинок. Загружаются один раз при первом показе. */
object ElementArt {
    private var app: Context? = null
    private var wavesBmp: Bitmap? = null
    private var handsBmp: Bitmap? = null
    private var barsBmp: Bitmap? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    private fun load(res: Int): Bitmap? = app?.let { c ->
        BitmapFactory.decodeResource(c.resources, res, BitmapFactory.Options().apply { inScaled = false })
    }

    @Synchronized fun waves(): Bitmap? = wavesBmp ?: load(R.drawable.el_waves)?.also { wavesBmp = it }
    @Synchronized fun hands(): Bitmap? = handsBmp ?: load(R.drawable.el_hands)?.also { handsBmp = it }
    @Synchronized fun bars(): Bitmap? = barsBmp ?: load(R.drawable.el_bars)?.also { barsBmp = it }
}

private const val ELEMENTS = 10
private const val HAND_COLS = 7

/** Общие кисть и прямоугольники: рисуем по одному кадру за раз, поэтому на каждый кадр память не выделяем. */
private object Gfx {
    val paint = Paint().apply { isFilterBitmap = true; isAntiAlias = true }
    val src = Rect()
    val dst = RectF()
}

/** Рука из листа: [grab] — поза хвата (нижний ряд). Низ руки (рукав) уходит за нижнюю границу. */
private fun DrawScope.drawHand(el: Element, cx: Float, bottom: Float, height: Float, grab: Boolean, alpha: Int = 255) {
    val hands = ElementArt.hands() ?: return
    val hw = hands.width / HAND_COLS
    val hh = hands.height / 2
    val dw = height * hw / hh
    val sx = el.hand * hw
    val sy = if (grab) hh else 0
    Gfx.src.set(sx, sy, sx + hw, sy + hh)
    Gfx.dst.set(cx - dw / 2f, bottom - height, cx + dw / 2f, bottom)
    Gfx.paint.alpha = alpha
    drawContext.canvas.nativeCanvas.drawBitmap(hands, Gfx.src, Gfx.dst, Gfx.paint)
}

/**
 * Волна-перемотка «Стихии». Полоса-картинка режется на столбцы; каждый столбец растягивается по высоте
 * вместе с громкостью трека (амплитуды — `amps`, [WAVE_FINE] колонок, уже с пульсом у позиции). Сыгранное — ярко,
 * впереди — приглушено. На месте воспроизведения стоит рука; при перетаскивании она сжимает кулак (поза хвата).
 */
internal fun DrawScope.elementWave(el: Element, amps: FloatArray, est: Float, t: Float, moving: Boolean, grab: Boolean) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val x = w * est
    val bmp = ElementArt.waves()
    if (bmp != null) {
        val strip = bmp.height / ELEMENTS
        val sy = el.ordinal * strip
        val cols = WAVE_FINE
        val cw = w / cols
        val sw = bmp.width / cols
        val natural = w / bmp.width * strip // высота полосы на экране без растяжения
        val maxH = h - 4f * d
        val cv = drawContext.canvas.nativeCanvas
        for (i in 0 until cols) {
            val a0 = amps[(i - 1).coerceAtLeast(0)]
            val a1 = amps[i]
            val a2 = amps[(i + 1).coerceAtMost(cols - 1)]
            val a = ((a0 + 2f * a1 + a2) / 4f).coerceIn(0.05f, 1.1f)
            val dh = (natural * (0.45f + 1.35f * a)).coerceAtMost(maxH)
            Gfx.src.set(i * sw, sy, (i + 1) * sw, sy + strip)
            Gfx.dst.set(i * cw, cy - dh / 2f, (i + 1) * cw + 0.7f, cy + dh / 2f)
            Gfx.paint.alpha = if ((i + 0.5f) * cw <= x) 255 else 85
            cv.drawBitmap(bmp, Gfx.src, Gfx.dst, Gfx.paint)
        }
    }
    // свечение стихии под рукой
    val gr = h * 0.62f
    drawCircle(
        Brush.radialGradient(
            listOf(el.glow.copy(alpha = if (grab) 0.55f else 0.32f), el.tint.copy(alpha = 0.12f), Color.Transparent),
            center = Offset(x, cy), radius = gr
        ), gr, Offset(x, cy)
    )
    // рука: при хвате крупнее, в покое чуть «дышит»
    val dh = h * (if (grab) 1.02f else 0.9f)
    val hw = ElementArt.hands()?.let { dh * (it.width / HAND_COLS) / (it.height / 2) } ?: 0f
    val hx = if (hw > 0f && w > hw) x.coerceIn(hw * 0.42f, w - hw * 0.42f) else x
    val bob = if (moving) sin(t * 5f) * 1.6f * d else 0f
    drawHand(el, hx, h + 3f * d + bob, dh, grab)
}

/**
 * Громкость «Стихии»: столбик-картинка растянут на всю высоту, выше уровня — призрак, ниже — ярко.
 * Рука держит уровень (пальцы чуть выше риски) и при касании сжимается.
 */
fun DrawScope.elementVolume(el: Element, level: Float, grab: Boolean) {
    val d = density
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val top = h * (1f - level.coerceIn(0f, 1f))
    val bars = ElementArt.bars()
    val bw = minOf(w * 0.8f, 26f * d)
    if (bars != null) {
        val slot = bars.width / ELEMENTS
        val cv = drawContext.canvas.nativeCanvas
        Gfx.src.set(el.ordinal * slot, 0, (el.ordinal + 1) * slot, bars.height)
        Gfx.dst.set(cx - bw / 2f, 0f, cx + bw / 2f, h)
        Gfx.paint.alpha = 48
        cv.drawBitmap(bars, Gfx.src, Gfx.dst, Gfx.paint)
        cv.save()
        cv.clipRect(0f, top, w, h)
        Gfx.paint.alpha = 255
        cv.drawBitmap(bars, Gfx.src, Gfx.dst, Gfx.paint)
        cv.restore()
    }
    // риска уровня
    drawLine(el.glow, Offset(cx - bw / 2f - 3f * d, top), Offset(cx + bw / 2f + 3f * d, top), 1.5f * d, StrokeCap.Round)
    val hands = ElementArt.hands() ?: return
    val hw = minOf(w * 1.2f, h * 0.55f)
    val hh = hw * (hands.height / 2) / (hands.width / HAND_COLS)
    val handTop = (top - hh * 0.18f).coerceIn(-4f * d, maxOf(-4f * d, h - hh))
    drawHand(el, cx, handTop + hh, hh, grab)
}

/** Образец для меню «Оформление»: столбик выбранной стихии. */
fun DrawScope.elementPreview(el: Element) = elementVolume(el, 0.62f, false)

/** Цвета темы «Стихии» под выбранную стихию: чёрный фон, остальное — от цвета стихии. */
fun elementColorway(e: Element): Colorway {
    val bg = Color(0xFF050404)
    val dim = lerp(e.tint, bg, 0.55f)
    return Colorway(
        key = "elements", label = "Стихии",
        bg = bg, surface = Color(0xFF0E0C0B),
        text = Color(0xFFEDE6DE), textDim = Color(0xFF8C8279), textFaint = Color(0xFF574F49),
        accent = e.tint, accent2 = e.glow, danger = e.tint,
        line = e.tint.copy(alpha = 0.22f), lineSoft = e.tint.copy(alpha = 0.12f), lineStrong = e.tint.copy(alpha = 0.45f),
        inset = Color(0xFF020202), knob = Color(0xFF1A1514), track = Color(0xFF2A2321), tile = Color(0xFF14100F),
        ink = e.glow,
        echo = listOf(e.glow, e.tint, lerp(e.tint, bg, 0.4f), dim), echoFade = e.tint.copy(alpha = 0f),
        stripe = listOf(dim, e.tint, e.glow),
        grainTop = e.glow, grainBottom = dim,
        artTop = lerp(e.tint, bg, 0.6f), artBottom = bg,
        trActive = e.glow, trIdle = Color(0xFF7A6F66),
        textEcho = lerp(e.tint, bg, 0.45f)
    )
}
