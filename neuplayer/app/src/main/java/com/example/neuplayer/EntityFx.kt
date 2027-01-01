package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Две темы по гравюрам с крылатой сущностью (tools/entity_src):
//  «Сущность · Бумага» — чёрно-зелёная краска с фиолетовым крапом и красными глазами на бледной сине-серой бумаге (светлая);
//  «Сущность · VHS»    — розово-сиреневая печать на чёрном, строчная развёртка видеокассеты, красные глаза (тёмная).
// Здесь: волны «Сущность» и «Развёртка» (крылья по громкости, на позиции воспроизведения голова в капюшоне с красными глазами),
// шкалы громкости «Мантия» и «Сияние», рамка экрана `entityFrame()`. Цвета лежат в Theme.kt (`Colorways.entityPaper`, `entityVhs`).
// Картинки: ent_01…12, vhs_01…10 (обложки), tx_entity и tx_vhs (заливка волн); собираются tools/build_entity_art.py.

/** Ключи тем: по ним рамка экрана, печать обложек и набор картинок понимают, что рисовать. */
internal const val ENT_PAPER = "entity_paper"
internal const val ENT_VHS = "entity_vhs"

private val VIOLET = Color(0xFFA090F0)   // крап на мантии
private val BROWN = Color(0xFF4C3620)    // обводка оттиска
private val GREEN = Color(0xFFC2DB63)    // желто-зелёное свечение плёнки
private val BODY = Color(0xFF0B1E0E)     // чёрно-зелёная краска тела

/** Две картинки-заливки (960×200). Загружаются один раз при первом показе волны. */
object EntArt {
    private var app: Context? = null
    private var speckBmp: Bitmap? = null
    private var glowBmp: Bitmap? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    @Synchronized
    private fun load(id: Int): Bitmap? = app?.let { c ->
        BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false })
    }

    @Synchronized
    fun speck(): Bitmap? = speckBmp ?: load(R.drawable.tx_entity)?.also { speckBmp = it }

    @Synchronized
    fun glow(): Bitmap? = glowBmp ?: load(R.drawable.tx_vhs)?.also { glowBmp = it }
}

/** Общие кисти: рисование идёт по одному кадру за раз, поэтому выделять память на каждый кадр не нужно. */
private object EntBuf {
    val fill = Paint().apply { isAntiAlias = true }
    val line = Paint().apply {
        isAntiAlias = true; style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val tex = Paint().apply { isAntiAlias = true; isFilterBitmap = true }
    val mx = Matrix()
    var speckShader: BitmapShader? = null
    var glowShader: BitmapShader? = null
    private var dashFor = 0f
    private var dashEffect: DashPathEffect? = null

    /** Пунктир «жилок» на крыльях; пересоздаётся только при смене плотности экрана. */
    fun dash(d: Float): DashPathEffect {
        if (dashEffect == null || dashFor != d) {
            dashEffect = DashPathEffect(floatArrayOf(5f * d, 3.4f * d), 0f)
            dashFor = d
        }
        return dashEffect!!
    }
}

/** Устойчивый «шум» 0..1 по двум числам: на каждом кадре одинаковый, поэтому ничего не мерцает. */
private fun eh(a: Int, b: Int): Float {
    var x = a * 374761393 + b * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

/** Сколько «пальцев» у крыла при данной ширине. */
private fun fingersFor(w: Float, d: Float): Int = (w / (19f * d)).toInt().coerceIn(7, 22)

/** Высота каждого пальца крыла: самая громкая точка своего участка трека. */
private fun wingTips(amps: FloatArray, fingers: Int): FloatArray = FloatArray(fingers) { j ->
    val from = j * amps.size / fingers
    val to = min(amps.size, max(from + 1, (j + 1) * amps.size / fingers))
    var m = 0f
    for (k in from until to) m = max(m, amps[k])
    m.coerceIn(0.14f, 1f)
}

private const val DIP = 0.3f // насколько перепонка проваливается между пальцами

/**
 * Силуэт крыльев: сверху зубцы по громкости, между зубцами вогнутые дуги перепонки, как у летучей мыши;
 * снизу то же самое, но короче в [low] раз. Левый и правый край сходятся на оси.
 */
private fun wingPath(tips: FloatArray, w: Float, cy: Float, half: Float, low: Float): android.graphics.Path {
    val n = tips.size
    val step = w / n
    val p = android.graphics.Path()
    p.moveTo(0f, cy)
    for (j in 0 until n) {
        val x = (j + 0.5f) * step
        val y = cy - tips[j] * half
        if (j == 0) {
            p.lineTo(x, y)
        } else {
            val ax = x - step
            val ay = cy - tips[j - 1] * half
            val mx = x - step / 2f
            val my = cy - DIP * min(tips[j - 1], tips[j]) * half
            p.quadTo(2f * mx - (ax + x) / 2f, 2f * my - (ay + y) / 2f, x, y)
        }
    }
    p.lineTo(w, cy)
    for (j in n - 1 downTo 0) {
        val x = (j + 0.5f) * step
        val y = cy + tips[j] * half * low
        if (j == n - 1) {
            p.lineTo(x, y)
        } else {
            val bx = x + step
            val by = cy + tips[j + 1] * half * low
            val mx = x + step / 2f
            val my = cy + DIP * min(tips[j + 1], tips[j]) * half * low
            p.quadTo(2f * mx - (bx + x) / 2f, 2f * my - (by + y) / 2f, x, y)
        }
    }
    p.close()
    return p
}

/**
 * Голова в капюшоне на месте воспроизведения: острая арка, плечи с шипами, красные глаза, которые чуть раздуваются
 * от громкости. [fill] — краска тела, [edge] — обводка; при [split] обводка раздваивается розовым и зелёным, как на плёнке.
 */
private fun DrawScope.entityHead(cx: Float, cy: Float, hh: Float, live: Float, fill: Color, edge: Color, split: Boolean) {
    val d = density
    val c = Look.colors
    val hw = hh * 0.3f
    val top = cy - hh * 0.56f
    val bottom = cy + hh * 0.44f
    val hood = Path().apply {
        moveTo(cx, top)
        cubicTo(cx + hw * 0.6f, top, cx + hw * 1.05f, top + hh * 0.30f, cx + hw, cy - hh * 0.04f)
        lineTo(cx + hw * 1.95f, cy + hh * 0.16f)
        lineTo(cx + hw * 1.5f, cy + hh * 0.2f)
        lineTo(cx + hw * 1.8f, bottom)
        lineTo(cx - hw * 1.8f, bottom)
        lineTo(cx - hw * 1.5f, cy + hh * 0.2f)
        lineTo(cx - hw * 1.95f, cy + hh * 0.16f)
        lineTo(cx - hw, cy - hh * 0.04f)
        cubicTo(cx - hw * 1.05f, top + hh * 0.30f, cx - hw * 0.6f, top, cx, top)
        close()
    }
    if (split) {
        translate(-1.6f * d, 0f) { drawPath(hood, c.accent, alpha = 0.75f, style = Stroke(1.3f * d)) }
        translate(1.6f * d, 0f) { drawPath(hood, GREEN, alpha = 0.6f, style = Stroke(1.3f * d)) }
    }
    drawPath(hood, fill)
    drawPath(hood, edge, style = Stroke(1.5f * d))
    // крап на плечах
    for (k in 0 until 6) {
        val sx = (if (k % 2 == 0) -1f else 1f) * hw * (0.5f + 1.0f * eh(k, 3))
        val sy = cy + hh * (0.08f + 0.3f * eh(k, 8))
        drawCircle(VIOLET, 0.8f * d, Offset(cx + sx, sy), alpha = 0.85f)
    }
    // глаза
    val ey = cy - hh * 0.2f
    val ex = hw * 0.46f
    val r = (min(1.7f, hh / d * 0.075f) + 0.6f * live.coerceIn(0f, 1f)) * d
    for (s in floatArrayOf(-1f, 1f)) {
        val o = Offset(cx + s * ex, ey)
        drawCircle(c.danger, r * 3.3f, o, alpha = 0.2f)
        drawCircle(c.danger, r * 1.9f, o, alpha = 0.42f)
        drawOval(c.danger, Offset(o.x - r * 1.5f, o.y - r * 0.8f), Size(r * 3f, r * 1.6f))
        drawCircle(Color(0xFFFFC4C8), r * 0.35f, o)
    }
}

private fun headHeight(half: Float, d: Float) = min(half * 0.82f, 34f * d)

/**
 * Перемотка «Сущность» (тема «Сущность · Бумага»): крылья летучей мыши, высота зубцов — громкость трека.
 * Сыгранное — чёрная печать с фиолетовым крапом и коричневой обводкой, жилки пунктиром; впереди — пустой контур,
 * как ещё не отпечатанный оттиск. На месте воспроизведения голова в капюшоне с красными глазами.
 */
internal fun DrawScope.entityWave(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val cv = drawContext.canvas.nativeCanvas
    val fingers = fingersFor(w, d)
    val tips = wingTips(amps, fingers)
    val step = w / fingers
    val body = wingPath(tips, w, cy, half, 0.62f)
    val edge = if (c.light) BROWN else c.accent2

    // впереди: пустой контур
    cv.save()
    cv.clipRect(px, 0f, w, h)
    EntBuf.fill.shader = null
    EntBuf.fill.color = c.text.copy(alpha = 0.1f).toArgb()
    cv.drawPath(body, EntBuf.fill)
    EntBuf.line.shader = null
    EntBuf.line.pathEffect = null
    EntBuf.line.strokeWidth = d
    EntBuf.line.color = c.text.copy(alpha = 0.5f).toArgb()
    cv.drawPath(body, EntBuf.line)
    cv.restore()

    // сыгранное: печать
    cv.save()
    cv.clipRect(0f, 0f, px, h)
    val bmp = EntArt.speck()
    if (bmp != null) {
        val sh = EntBuf.speckShader ?: BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also { EntBuf.speckShader = it }
        EntBuf.mx.setScale(d * 0.3f, d * 0.3f)
        sh.setLocalMatrix(EntBuf.mx)
        EntBuf.tex.shader = sh
        cv.drawPath(body, EntBuf.tex)
    } else {
        EntBuf.fill.shader = null
        EntBuf.fill.color = BODY.toArgb()
        cv.drawPath(body, EntBuf.fill)
    }
    // жилки на крыльях: пунктир от оси к каждому зубцу
    val bones = android.graphics.Path()
    for (j in 0 until fingers) {
        val x = (j + 0.5f) * step
        bones.moveTo(x, cy - tips[j] * half + 3f * d)
        bones.lineTo(x, cy + tips[j] * half * 0.62f - 2f * d)
    }
    EntBuf.line.shader = null
    EntBuf.line.pathEffect = EntBuf.dash(d)
    EntBuf.line.strokeWidth = 1f * d
    EntBuf.line.color = VIOLET.copy(alpha = 0.8f).toArgb()
    cv.drawPath(bones, EntBuf.line)
    EntBuf.line.pathEffect = null
    EntBuf.line.strokeWidth = 1.6f * d
    EntBuf.line.color = edge.toArgb()
    cv.drawPath(body, EntBuf.line)
    cv.restore()

    val hh = headHeight(half, d)
    val hx = px.coerceIn(hh * 0.6f + 2f * d, max(hh * 0.6f + 2f * d, w - hh * 0.6f - 2f * d))
    entityHead(hx, cy, hh, live, if (c.light) BODY else c.bg, edge, false)
}

/**
 * Перемотка «Развёртка» (тема «Сущность · VHS»): те же крылья, но выложенные строками развёртки из кадра светящейся книги
 * (розовое, жёлто-зелёное, белое). Часть строк сбита и сдвинута, края раздвоены розовым и зелёным, внизу снег.
 * Сбои перескакивают несколько раз в секунду, пока трек играет. На месте воспроизведения голова с красными глазами.
 */
internal fun DrawScope.vhsWave(amps: FloatArray, est: Float, live: Float, t: Float, moving: Boolean) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val cv = drawContext.canvas.nativeCanvas
    val fingers = fingersFor(w, d)
    val tips = wingTips(amps, fingers)
    val body = wingPath(tips, w, cy, half, 0.7f)
    val tick = if (moving) (t * 7f).toInt() else 0

    // цветовой разнос: розовая и зелёная копии контура
    EntBuf.line.shader = null
    EntBuf.line.pathEffect = null
    EntBuf.line.strokeWidth = 1.2f * d
    cv.save()
    cv.translate(-1.5f * d, 0f)
    EntBuf.line.color = c.accent.copy(alpha = 0.6f).toArgb()
    cv.drawPath(body, EntBuf.line)
    cv.restore()
    cv.save()
    cv.translate(1.5f * d, 0f)
    EntBuf.line.color = GREEN.copy(alpha = 0.5f).toArgb()
    cv.drawPath(body, EntBuf.line)
    cv.restore()

    // строки развёртки внутри контура: сыгранное ярко, остальное вполсилы
    val bmp = EntArt.glow()
    if (bmp != null) {
        val sh = EntBuf.glowShader ?: BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { EntBuf.glowShader = it }
        EntBuf.mx.setScale(w / bmp.width, h / bmp.height)
        sh.setLocalMatrix(EntBuf.mx)
        EntBuf.tex.shader = sh
        EntBuf.tex.style = Paint.Style.STROKE
        EntBuf.tex.strokeWidth = 1.5f * d
        val pitch = 2.6f * d
        val rows = (h / pitch).toInt()
        for (part in 0..1) {
            cv.save()
            if (part == 0) cv.clipRect(0f, 0f, px, h) else cv.clipRect(px, 0f, w, h)
            cv.clipPath(body)
            EntBuf.tex.alpha = if (part == 0) 255 else 80
            for (r in 0..rows) {
                val y = r * pitch
                if (eh(r, tick) > 0.93f) {
                    // сбитая строка: сдвигается вместе с картинкой, контур остаётся на месте
                    cv.save()
                    cv.translate((eh(r, tick + 50) - 0.5f) * 22f * d, 0f)
                    cv.drawLine(-30f * d, y, w + 30f * d, y, EntBuf.tex)
                    cv.restore()
                } else {
                    cv.drawLine(0f, y, w, y, EntBuf.tex)
                }
            }
            cv.restore()
        }
        EntBuf.tex.shader = null
        EntBuf.tex.style = Paint.Style.FILL
        EntBuf.tex.alpha = 255
    }

    // сбои слежения: короткие яркие чёрточки поверх, снег у нижнего края
    for (k in 0 until 5) {
        val y = cy + (eh(k, tick + 9) * 2f - 1f) * half
        val x = eh(k, tick + 31) * w
        val len = (10f + eh(k, tick + 77) * 34f) * d
        drawLine(if (k % 2 == 0) c.ink else c.accent, Offset(x, y), Offset(x + len, y), 1.1f * d, alpha = 0.7f)
    }
    for (k in 0 until 60) {
        val x = eh(k, tick + 3) * w
        val y = min(h - 1.2f * d, cy + half * (0.8f + 0.35f * eh(k, tick + 5)))
        drawRect(c.ink, Offset(x, y), Size(1.3f * d, 1.1f * d), alpha = 0.15f + 0.4f * eh(k, 8))
    }

    val hh = headHeight(half, d)
    val hx = px.coerceIn(hh * 0.6f + 2f * d, max(hh * 0.6f + 2f * d, w - hh * 0.6f - 2f * d))
    entityHead(hx, cy, hh, live, c.bg, c.accent, true)
}

/**
 * Громкость «Мантия» (тема «Сущность · Бумага»): узкая мантия с шипами по бокам, как у сущности на оттиске.
 * До уровня — чёрная с фиолетовым крапом, выше — только бледный контур. На уровне открываются красные глаза.
 */
internal fun DrawScope.robeVolume(level: Float) {
    val d = density
    val c = Look.colors
    val h = size.height
    val cx = 13f * d
    val hw = 3.6f * d
    val top = h * (1f - level)
    val pitch = 7f * d
    val n = (h / pitch).toInt().coerceAtLeast(2)
    // шипы по бокам: до уровня тёмные, выше — бледные
    for (i in 0 until n) {
        val y = h - (i + 0.5f) * pitch
        val lit = y >= top
        val col = if (lit) c.ink else c.ink.copy(alpha = 0.2f)
        for (s in floatArrayOf(-1f, 1f)) {
            val len = (2.2f + 2.6f * eh(i, if (s < 0f) 1 else 2)) * d
            val thorn = Path().apply {
                moveTo(cx + s * hw, y - 2.3f * d)
                lineTo(cx + s * (hw + len), y + 0.8f * d)
                lineTo(cx + s * hw, y + 2.3f * d)
                close()
            }
            drawPath(thorn, col)
        }
    }
    drawRect(c.ink.copy(alpha = 0.2f), Offset(cx - hw, 0f), Size(hw * 2f, top), style = Stroke(d))
    if (level > 0.01f) {
        drawRect(c.ink, Offset(cx - hw, top), Size(hw * 2f, h - top))
        for (k in 0 until 30) {
            val sx = cx - hw + d + (hw * 2f - 2f * d) * eh(k, 11)
            val sy = top + (h - top) * eh(k, 13)
            drawCircle(VIOLET, (0.5f + 0.5f * eh(k, 15)) * d, Offset(sx, sy), alpha = 0.9f)
        }
        // глаза на уровне
        if (level > 0.04f) for (s in floatArrayOf(-1f, 1f)) {
            val o = Offset(cx + s * 1.7f * d, top + 4f * d)
            drawCircle(c.danger, 2.6f * d, o, alpha = 0.3f)
            drawCircle(c.danger, 1.1f * d, o)
        }
    }
}

/**
 * Громкость «Сияние» (тема «Сущность · VHS»): от оси вверх расходятся лучи, как над светящейся книгой. До уровня горят
 * тремя копиями (розовая, зелёная, белая со смещением, как цветовой разнос плёнки), выше едва тлеют.
 */
internal fun DrawScope.radianceVolume(level: Float) {
    val d = density
    val c = Look.colors
    val h = size.height
    val cx = 13f * d
    val top = h * (1f - level)
    val pitch = 5.5f * d
    val n = (h / pitch).toInt().coerceAtLeast(2)
    drawLine(c.ink.copy(alpha = 0.18f), Offset(cx, 0f), Offset(cx, h), d)
    for (i in 0 until n) {
        val y = h - (i + 0.5f) * pitch
        val len = (4.2f + 2.8f * eh(i, 2)) * d
        if (y < top) {
            drawLine(c.ink.copy(alpha = 0.14f), Offset(cx - len * 0.6f, y - len * 0.5f), Offset(cx + len * 0.6f, y - len * 0.5f), d)
            continue
        }
        val col = lerp(c.grainTop, c.grainBottom, y / h)
        for (s in floatArrayOf(-1f, 1f)) {
            val tip = Offset(cx + s * len, y - len * 0.9f)
            drawLine(c.accent, Offset(cx - 1f * d, y), tip.copy(x = tip.x - d), 1.1f * d, StrokeCap.Round, alpha = 0.55f)
            drawLine(GREEN, Offset(cx + 1f * d, y), tip.copy(x = tip.x + d), 1.1f * d, StrokeCap.Round, alpha = 0.5f)
            drawLine(col, Offset(cx, y), tip, 1.3f * d, StrokeCap.Round)
        }
    }
    // яркая точка на конце оси
    drawCircle(c.ink, 1.8f * d, Offset(cx, top))
}

/**
 * Оформление экрана в темах «Сущность». «Бумага»: зерно оттиска, фиолетовые крупинки у краёв, коричневые шипы по бокам,
 * пятна старения бумаги. «VHS»: строчная развёртка, полосы слежения, розовая и зелёная кайма по бокам, снег снизу.
 * В остальных темах ничего не рисует.
 */
fun Modifier.entityFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(404)
    fun dot() = Offset(r.nextFloat() * w, r.nextFloat() * h)
    val fine = List(3000) { dot() }
    // фиолетовые крупинки теснятся у боковых краёв
    val specks = List(170) {
        val off = abs(r.nextGaussian().toFloat()) * 26f * d
        Offset(if (r.nextBoolean()) off else w - off, r.nextFloat() * h)
    }
    // шипы по бокам, как на краю мантии
    val thorns = Path()
    var ty = 6f * d
    var k = 0
    while (ty < h) {
        val len = (3.5f + 3.5f * eh(k, 21)) * d
        thorns.moveTo(0f, ty); thorns.lineTo(len, ty + 3.2f * d); thorns.lineTo(0f, ty + 6.4f * d); thorns.close()
        thorns.moveTo(w, ty + 5f * d); thorns.lineTo(w - len, ty + 8.2f * d); thorns.lineTo(w, ty + 11.4f * d); thorns.close()
        ty += (13f + 5f * eh(k, 23)) * d
        k++
    }
    val stains = List(7) { Triple(dot(), (40f + r.nextFloat() * 70f) * d, 0.03f + r.nextFloat() * 0.035f) }
    // VHS: строки развёртки одним путём
    val scan = Path()
    var sy = 0f
    while (sy < h) { scan.moveTo(0f, sy); scan.lineTo(w, sy); sy += 3f * d }
    val bands = List(4) { floatArrayOf(r.nextFloat() * h, (1.5f + r.nextFloat() * 2.5f) * d, r.nextFloat() * 0.5f * w) }
    val snow = List(520) {
        val u = r.nextFloat()
        Offset(r.nextFloat() * w, h - 70f * d * u * u)
    }
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        if (c.fx == ENT_PAPER) {
            for ((o, rad, a) in stains) drawCircle(BROWN, rad, o, alpha = a)
            drawPoints(fine, PointMode.Points, c.text.copy(alpha = 0.13f), strokeWidth = 1.1f * d)
            drawPoints(specks, PointMode.Points, VIOLET.copy(alpha = 0.6f), strokeWidth = 2.4f * d, cap = StrokeCap.Round)
            drawPath(thorns, BROWN, alpha = 0.4f)
        } else if (c.fx == ENT_VHS) {
            drawPath(scan, Color.Black, alpha = 0.2f, style = Stroke(d))
            drawRect(Brush.horizontalGradient(listOf(c.accent.copy(alpha = 0.2f), Color.Transparent), 0f, 14f * d), Offset.Zero, Size(14f * d, h))
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, GREEN.copy(alpha = 0.16f)), w - 14f * d, w),
                Offset(w - 14f * d, 0f), Size(14f * d, h)
            )
            for (b in bands) {
                drawRect(c.accent, Offset(0f, b[0]), Size(w, b[1]), alpha = 0.07f)
                drawRect(c.ink, Offset(b[2], b[0]), Size(w * 0.3f, d), alpha = 0.16f)
            }
            drawPoints(fine, PointMode.Points, c.ink.copy(alpha = 0.08f), strokeWidth = 1.1f * d)
            drawPoints(snow, PointMode.Points, c.ink.copy(alpha = 0.35f), strokeWidth = 1.3f * d)
        }
    }
}
