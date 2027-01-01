package com.example.neuplayer

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.foundation.layout.Box
import android.graphics.Shader
import android.graphics.BitmapShader
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.delay

// ───────────────────────── стиль текста ─────────────────────────

/**
 * Как рисуется текст.
 * PLAIN — как раньше; DUO — как иконки: заливка и смещённая тень второго оттенка;
 * OUTLINE — контур без заливки (крупный текст) и та же смещённая тень; мелкий текст остаётся читаемым (DUO).
 */
enum class TextFx(val key: String, val label: String, val note: String) {
    PLAIN("plain", "Обычный", "Сплошная заливка, как было"),
    DUO("duo", "Дуо", "Заливка и смещённая тень оттенка темы, как у иконок"),
    OUTLINE("outline", "Контур", "Крупный текст — только контур; мелкий — дуо, чтобы читался"),
    TRAIL("trail", "Шлейф", "Цветной смаз вниз от крупных букв"),
    RIPPLE("ripple", "Эхо-кольца", "Красное расходящееся свечение"),
    STRIPES("stripes", "Полоски", "Буквы, нарезанные горизонтальными штрихами"),
    DOTS("dots", "Растр", "Буквы из плотной сетки точек"),
    HALO("halo", "Ореол", "Мягкое двухцветное свечение вокруг букв"),
    WARM("warm", "Прогрев", "Цвет заливает строку, пока она звучит"),
    GHOST("ghost", "Призрак", "Светящиеся копии позади букв"),
    DRIP("drip", "Потёк", "Цвет стекается в буквы при смене строки"),
    FOAM("foam", "Пена", "Буквы из пузырей")
}

/** Эффект текста для всего дерева. Тема кладёт сюда `Look.textFx`; меню «Оформление» переопределяет его для образцов. */
val LocalTextFx = compositionLocalOf { TextFx.PLAIN }

/** Крупнее этого кегля (sp) в режиме «Контур» текст становится полым. */
private const val HOLLOW_FROM_SP = 20f

/**
 * Замена `androidx.compose.material3.Text` для всего приложения (тот же набор параметров).
 * Файлы приложения не импортируют Text из Material3, поэтому берут эту функцию из пакета.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current
) {
    val fx = LocalTextFx.current
    val density = LocalDensity.current.density
    val sp = when {
        fontSize.isSp -> fontSize.value
        style.fontSize.isSp -> style.fontSize.value
        else -> 14f
    }
    val base = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> LocalContentColor.current
    }
    if (fx >= TextFx.HALO) {
        val merged = style.merge(TextStyle(
            fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily,
            letterSpacing = letterSpacing, textDecoration = textDecoration, lineHeight = lineHeight,
            textAlign = textAlign ?: TextAlign.Unspecified
        ))
        NewFxText(fx, text, modifier, merged, base, sp, overflow, softWrap, maxLines, minLines, onTextLayout)
        return
    }
    val echo = Look.colors.textEcho
    val big = sp >= 18f
    val pattern = if (big && (fx == TextFx.STRIPES || fx == TextFx.DOTS)) {
        remember(fx, base, density, sp) { ShaderBrush(patternShader(fx == TextFx.DOTS, base.toArgb(), sp * density)) }
    } else null
    val extra: TextStyle = when {
        fx == TextFx.PLAIN -> TextStyle.Default
        pattern != null -> TextStyle(brush = pattern)
        big && fx == TextFx.RIPPLE -> TextStyle(shadow = Shadow(Color(0xFFE0265A), Offset.Zero, sp * density * 0.35f))
        fx == TextFx.OUTLINE && sp >= HOLLOW_FROM_SP -> {
            // контур: полые буквы + смещённая копия контура второго оттенка
            val w = (sp * 0.04f).coerceIn(0.9f, 1.5f) * density
            val off = (sp * 0.055f).coerceIn(1.0f, 2.0f) * density
            TextStyle(
                drawStyle = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round),
                shadow = Shadow(color = echo, offset = Offset(off, off), blurRadius = 0f)
            )
        }
        else -> {
            // дуо (и мелкий текст в режиме «Контур»): заливка + жёсткая тень второго оттенка
            val off = (sp * 0.055f).coerceIn(0.7f, 2.0f) * density
            val a = if (sp < 13f) 0.7f else 0.9f
            TextStyle(shadow = Shadow(color = echo.copy(alpha = a), offset = Offset(off, off), blurRadius = 0f))
        }
    }
    @Composable
    fun layer(m: Modifier, c: Color, st: TextStyle, report: Boolean) {
    if (st.brush != null) {
        // узор: BasicText, чтобы цвет Material не перекрыл кисть
        androidx.compose.foundation.text.BasicText(
            text = text,
            modifier = m,
            style = style.merge(TextStyle(
                fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily,
                letterSpacing = letterSpacing, textDecoration = textDecoration, lineHeight = lineHeight,
                textAlign = textAlign ?: TextAlign.Unspecified
            )).merge(st),
            onTextLayout = if (report) onTextLayout else null,
            overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines
        )
        return
    }
    androidx.compose.material3.Text(
        text = text,
        modifier = m,
        color = c,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = if (report) onTextLayout else null,
        style = style.merge(st)
    )
    }
    val main = if (pattern != null) Color.Unspecified else base
    if (!big || (fx != TextFx.TRAIL && fx != TextFx.RIPPLE)) {
        layer(modifier, main, extra, true)
        return
    }
    // копии под основным текстом: дальние рисуются первыми
    Box(modifier, propagateMinConstraints = true) {
        if (fx == TextFx.TRAIL) {
            val tints = listOf(Color(0xFF0E7F99), Color(0xFFD8D24A), Color(0xFFFFB02E), Color(0xFFC8321E))
            for (i in 12 downTo 1) {
                val t = tints[3 - (i - 1) / 3]
                layer(Modifier.graphicsLayer { translationY = i * sp * density * 0.06f }, t.copy(alpha = 0.75f - i * 0.05f), TextStyle.Default, false)
            }
        } else {
            for (i in 3 downTo 1) {
                layer(Modifier.graphicsLayer { scaleX = 1f + i * 0.04f; scaleY = 1f + i * 0.22f },
                    Color(0xFFE0265A).copy(alpha = 0.36f - i * 0.09f), TextStyle.Default, false)
            }
        }
        layer(Modifier, base, extra, true)
    }
}

/** Повторяющийся узор цветом текста: полоски или точки. */
private fun patternShader(dots: Boolean, color: Int, px: Float): Shader {
    val step = (px / 8f).toInt().coerceAtLeast(4)
    val bmp = Bitmap.createBitmap(step, step, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    paint.color = color
    if (dots) cv.drawCircle(step / 2f, step / 2f, step * 0.56f, paint)
    else cv.drawRect(0f, 0f, step.toFloat(), step * 0.68f, paint)
    return BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
}

// ───────────────────────── громкость сбоку ─────────────────────────

/** Вид вертикальной громкости на экране плеера. */
enum class VolStyle(val key: String, val label: String, val note: String, val strip: Int = -1) {
    NONE("none", "Скрыть", "Обложка по центру, громкость — кнопками телефона"),
    GAUGE("gauge", "Шкала", "Спектральная полоса с перекрестием и делениями"),
    GRAIN("grain", "Зерно", "Зернистая шкала, как было"),
    GLOW("glow", "Свечение", "Размытый градиент с плёночным зерном, края рассыпаются"),
    HALFTONE("halftone", "Растр", "Точки растют вместе с уровнем, как печать"),
    STREAKS("streaks", "Полосы", "Горизонтальные штрихи со шлейфом, как смазанное движение"),
    LINE("line", "Линия", "Тонкая линия и кружок, без текстуры"),
    WHEEL("wheel", "Колесо", "Рифлёный металлический ролик в пазу, как на кассетном плеере; щелчок на каждом шаге"),
    HATCH("hatch", "Штриховка", "Гравёрные штрихи столбиком до уровня"),
    CHAIN("chain", "Цепь", "Вертикальная цепь: звенья загораются вместе с уровнем"),
    KNIFE2("knife2", "Нож 2", "Стальной клинок в огне"),
    KNIFE("knife", "Нож", "Огонь ползёт по клинку"),
    STAR("star", "Звезда", "Крошка светится до звезды"),
    SWORD("sword", "Меч", "Клинок загорается вместе с уровнем"),
    DOTGRID("dotgrid", "Матрица", "Сетка светодиодов: горят до уровня, остальные тлеют"),
    PIXELS("pixels", "Пиксели", "Крупные пиксели с дизерингом на границе уровня"),
    CUBES("cubes", "Кубики", "Столбик из кубиков: смахни кубик вбок — тише, подними с пола — громче"),
    SLICE("slice", "Сдвиг", "Полосы со сдвигом по горизонтали, как сбой картинки"),
    PIPE("pipe", "Труба", "Труба наполняется клетками, по ней лезет человечек"),
    ELEMENT("element", "Стихии", "Столбик стихии из картинки, уровень держит рука; коснулся — сжала кулак"),
    // ползунки-картинки: полоски вырезаны из присланных листов как есть, уровень — яркая часть снизу вверх (StripFx.kt)
    SPEC1("strip_spec1", "Спектр I", "Таблица спектров: красный внизу, фиолетовый вверху", 0),
    SPEC2("strip_spec2", "Спектр II", "Таблица спектров: красный внизу, фиолетовый вверху", 1),
    SPEC3("strip_spec3", "Спектр III", "Таблица спектров: красный внизу, фиолетовый вверху", 2),
    SPEC4("strip_spec4", "Спектр IV", "Таблица спектров: красный внизу, фиолетовый вверху", 3),
    SPEC5("strip_spec5", "Спектр V", "Таблица спектров: красный внизу, фиолетовый вверху", 4),
    PLATE1("strip_plate1", "Плита 1", "Таблица цветных спектров (Plate I)", 5),
    PLATE2("strip_plate2", "Плита 2", "Таблица цветных спектров (Plate I)", 6),
    STAR4("strip_star4", "Звёздный тип 4", "Старая таблица спектров звёзд, комет и туманностей", 7),
    STAR4C("strip_star4c", "Звёздный тип 4c", "Старая таблица спектров звёзд, комет и туманностей", 8),
    COMET("strip_comet", "Комета Когиа", "Старая таблица спектров звёзд, комет и туманностей", 9),
    NEBULA("strip_nebula", "Туманности", "Старая таблица спектров звёзд, комет и туманностей", 10),
    VHS1("strip_vhs1", "VHS RCA", "Корешок видеокассеты, как на картинке", 11),
    VHS2("strip_vhs2", "VHS Gemini", "Корешок видеокассеты, как на картинке", 12),
    VHS3("strip_vhs3", "VHS Polaroid белая", "Корешок видеокассеты, как на картинке", 13),
    VHS4("strip_vhs4", "VHS Kodak", "Корешок видеокассеты, как на картинке", 14),
    VHS5("strip_vhs5", "VHS Polaroid B24", "Корешок видеокассеты, как на картинке", 15),
    VHS6("strip_vhs6", "VHS Polaroid цветная", "Корешок видеокассеты, как на картинке", 16),
    VHS7("strip_vhs7", "VHS BASF", "Корешок видеокассеты, как на картинке", 17),
    VHS8("strip_vhs8", "VHS Orchid", "Корешок видеокассеты, как на картинке", 18),
    VHS9("strip_vhs9", "VHS Maxell", "Корешок видеокассеты, как на картинке", 19),
    FILM44("strip_film44", "Плёнка 44", "Киноплёнка с кадрами-фигурами", 20),
    FILM43("strip_film43", "Плёнка 43", "Киноплёнка с кадрами-фигурами", 21),
    FILM42("strip_film42", "Плёнка 42", "Киноплёнка с кадрами-фигурами", 22),
    FILM41("strip_film41", "Плёнка 41", "Киноплёнка с кадрами-фигурами", 23),
    RED1("strip_red1", "Красный негатив 1", "Красный плёночный негатив", 24),
    RED2("strip_red2", "Красный негатив 2", "Красный плёночный негатив", 25),
    RED3("strip_red3", "Красный негатив 3", "Красный плёночный негатив", 26),
    RED4("strip_red4", "Красный негатив 4", "Красный плёночный негатив", 27),
    RED5("strip_red5", "Красный негатив 5", "Красный плёночный негатив", 28),
    RED6("strip_red6", "Красный негатив 6", "Красный плёночный негатив", 29),
    BW1("strip_bw1", "Плёнка ч/б 1", "Чёрно-белая плёнка с перфорацией", 30),
    BW2("strip_bw2", "Плёнка ч/б 2", "Чёрно-белая плёнка с перфорацией", 31),
    BW3("strip_bw3", "Плёнка ч/б 3", "Чёрно-белая плёнка с перфорацией", 32),
    BW4("strip_bw4", "Плёнка ч/б 4", "Чёрно-белая плёнка с перфорацией", 33),
    BW5("strip_bw5", "Плёнка ч/б 5", "Чёрно-белая плёнка с перфорацией", 34),
    COL1("strip_col1", "Цветной негатив 1", "Цветной негатив Kodak", 35),
    COL2("strip_col2", "Цветной негатив 2", "Цветной негатив Kodak", 36),
    COL3("strip_col3", "Цветной негатив 3", "Цветной негатив Kodak", 37),
    COL4("strip_col4", "Цветной негатив 4", "Цветной негатив Kodak", 38),
    KODACHROME("strip_kodachrome", "Kodachrome", "Киноплёнка с антилопами в саванне, жёлтый край с надписью", 39),
    BEACH("strip_beach", "Пляж", "Цветная плёнка: закат и брызги на берегу", 40),
    ROBE("robe", "Мантия", "Мантия с шипами: чёрная с крапом до уровня, на уровне открываются красные глаза"),
    RADIANCE("radiance", "Сияние", "Лучи от оси, как над светящейся книгой: до уровня горят с цветовым разносом плёнки"),
    BRAVA("brava", "Брава", "Радужный столбик с красным контуром с обложки Brodinski — Brava: до уровня яркий, на уровне горячая риска"),
    ALEPH_RAY("aleph_ray", "Луч", "Луч света от дна до уровня громкости; выше уровня едва заметный призрак"),
    ALEPH_LAMP("aleph_lamp", "Лампа", "Две трубки между бронзовыми узлами: до уровня горят и светят, выше гаснут"),
    WILD_LION("strip_wild_lion", "Лев", "Вертикальная вырезка плаката: морда и красный язык", 41),
    WILD_LEOPARD("strip_wild_leopard", "Леопард", "Вертикальная вырезка плаката: птицы, пасть и клыки на синем", 42),
    WILD_BLOOM("strip_wild_bloom", "Цветение", "Вертикальная вырезка плаката «Bloom»: буква, цветок и стебель", 43),
    WILD_SWALLOW("strip_wild_swallow", "Ласточка", "Вертикальная вырезка плаката: ASCII-растр и ласточка", 44)
}

/** Устойчивый «шум» 0..1 по двум числам: одинаковый на каждом кадре, поэтому узор не мерцает. */
private fun vhash(a: Int, b: Int): Float {
    var x = a * 374761393 + b * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

/** Зерно: x, y, размер, яркость, порог рассыпания (все в долях 0..1, кроме размера). */
private val volDots: List<FloatArray> by lazy {
    val r = java.util.Random(11)
    List(1400) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 0.9f, 0.35f + r.nextFloat() * 0.65f, r.nextFloat()) }
}

/** Длина каждого штриха для стиля «Полосы» (0.45..1), чтобы шлейф был неровным. */
private val volStreaks: FloatArray by lazy {
    val r = java.util.Random(5)
    FloatArray(40) { 0.45f + r.nextFloat() * 0.55f }
}

/** Цвет вдоль шкалы: низ — `grainBottom`, верх — `grainTop`; t = 0 сверху, 1 снизу. */
private fun ramp(t: Float): Color = lerp(Look.colors.grainTop, Look.colors.grainBottom, t)

/** Цвет «эха» по высоте: от сердцевины (внизу) к краю (вверху) — для стиля «Свечение». */
private fun echoAt(t: Float): Color {
    val e = Look.colors.echo
    val x = (1f - t).coerceIn(0f, 1f) * (e.size - 1)
    val i = x.toInt().coerceAtMost(e.size - 2)
    return lerp(e[i], e[i + 1], x - i)
}

/**
 * Рисует шкалу выбранного стиля в `DrawScope` шириной ~30 dp. `level` — 0..1, снизу вверх.
 * Одна функция на экран плеера и на образцы в меню «Оформление».
 */
fun DrawScope.drawVolume(style: VolStyle, level: Float, grab: Boolean = false) {
    val dp = density
    val c = Look.colors
    val x0 = 7f * dp
    val x1 = 19f * dp
    val w = x1 - x0
    val h = size.height
    val top = h * (1f - level)

    when (style) {
        VolStyle.NONE -> return

        VolStyle.WHEEL -> { wheelPreview(level); return } // свои паз и риски
        VolStyle.CUBES -> { cubesPreview(level); return }

        VolStyle.GAUGE -> { gaugeVolume(level, grab); return }

        VolStyle.ELEMENT -> { elementVolume(Look.element, level, grab); return } // свои риска и рука

        VolStyle.BRAVA -> { bravaVolume(level, grab); return } // готовый столбик с обложки, своя риска уровня

        // ползунки-картинки (полоски из листов): своя риска уровня
        VolStyle.SPEC1,
        VolStyle.SPEC2,
        VolStyle.SPEC3,
        VolStyle.SPEC4,
        VolStyle.SPEC5,
        VolStyle.PLATE1,
        VolStyle.PLATE2,
        VolStyle.STAR4,
        VolStyle.STAR4C,
        VolStyle.COMET,
        VolStyle.NEBULA,
        VolStyle.VHS1,
        VolStyle.VHS2,
        VolStyle.VHS3,
        VolStyle.VHS4,
        VolStyle.VHS5,
        VolStyle.VHS6,
        VolStyle.VHS7,
        VolStyle.VHS8,
        VolStyle.VHS9,
        VolStyle.FILM44,
        VolStyle.FILM43,
        VolStyle.FILM42,
        VolStyle.FILM41,
        VolStyle.RED1,
        VolStyle.RED2,
        VolStyle.RED3,
        VolStyle.RED4,
        VolStyle.RED5,
        VolStyle.RED6,
        VolStyle.BW1,
        VolStyle.BW2,
        VolStyle.BW3,
        VolStyle.BW4,
        VolStyle.BW5,
        VolStyle.COL1,
        VolStyle.COL2,
        VolStyle.COL3,
        VolStyle.COL4,
        VolStyle.KODACHROME,
        VolStyle.BEACH,
        VolStyle.WILD_LION,
        VolStyle.WILD_LEOPARD,
        VolStyle.WILD_BLOOM,
        VolStyle.WILD_SWALLOW -> { stripVolume(style.strip, level, grab); return }

        VolStyle.GRAIN -> {
            for (i in 0..15) {
                val y = h * i / 15f
                drawLine(c.ink.copy(alpha = 0.4f), Offset(x1, y), Offset(x1 + (if (i % 5 == 0) 5f else 3f) * dp, y), 1f * dp)
            }
            for (j in 0 until 900) {
                val d = volDots[j]
                val y = d[1] * h
                val lit = y >= top
                drawCircle(ramp(d[1]).copy(alpha = if (lit) d[3] else 0.12f * d[3]), d[2] * dp * 0.6f, Offset(x0 + d[0] * w, y))
            }
            drawRect(c.ink.copy(alpha = 0.55f), Offset(x0, 0f), Size(w, h), style = Stroke(1f * dp))
        }

        VolStyle.GLOW -> {
            // фон-углубление
            drawRoundRect(c.ink.copy(alpha = 0.07f), Offset(x0, 0f), Size(w, h), CornerRadius(w / 2))
            // залитая часть: градиент «эха» от низа к текущему уровню
            if (level > 0.005f) {
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(echoAt(0f), echoAt(0.35f), echoAt(0.7f), echoAt(1f)),
                        startY = top, endY = h
                    ),
                    Offset(x0, top), Size(w, h - top), CornerRadius(w / 2)
                )
            }
            // мягкое гало над уровнем: слои с убывающей прозрачностью
            val halo = 22f * dp
            val steps = 9
            for (i in 0 until steps) {
                val k = i / steps.toFloat()
                val spread = (2f + 6f * k) * dp
                drawRoundRect(
                    echoAt(0f).copy(alpha = 0.16f * (1f - k)),
                    Offset(x0 - spread, top - halo * k), Size(w + spread * 2, halo * 0.5f), CornerRadius(w)
                )
            }
            // плёночное зерно: внутри залитой части — светлое и тёмное, выше — рассыпается
            for (d in volDots) {
                val y = d[1] * h
                val x = x0 - 3f * dp + d[0] * (w + 6f * dp)
                if (y >= top) {
                    val col = if (d[4] > 0.5f) Color.White else Color.Black
                    drawCircle(col.copy(alpha = 0.22f * d[3]), d[2] * dp * 0.45f, Offset(x, y))
                } else {
                    val dist = ((top - y) / halo).coerceAtLeast(0f)
                    if (dist < 1f && d[4] < (1f - dist) * 0.55f) {
                        drawCircle(echoAt(0f).copy(alpha = 0.8f * d[3] * (1f - dist)), d[2] * dp * 0.5f, Offset(x, y))
                    }
                }
            }
        }

        VolStyle.HALFTONE -> {
            val step = 4.2f * dp
            val cols = 4
            val rows = (h / step).toInt().coerceAtLeast(1)
            val gx = x0 + (w - step * (cols - 1)) / 2f
            for (r in 0 until rows) {
                val y = (r + 0.5f) * h / rows
                val t = y / h
                for (k in 0 until cols) {
                    // сдвиг через ряд — растр под 45°
                    val x = gx + k * step + if (r % 2 == 0) 0f else step / 2f
                    if (y >= top) {
                        val rad = step * 0.5f * (0.28f + 0.72f * t)
                        drawCircle(ramp(t), rad, Offset(x, y))
                    } else {
                        drawCircle(c.ink.copy(alpha = 0.18f), 0.55f * dp, Offset(x, y))
                    }
                }
            }
        }

        VolStyle.STREAKS -> {
            val n = 28
            for (i in 0 until n) {
                val y = (i + 0.5f) * h / n
                val lit = y >= top
                val t = y / h
                val len = w * volStreaks[i % volStreaks.size]
                val bar = 1.4f * dp
                if (lit) {
                    // шлейф: две бледные копии, сдвинутые вправо
                    drawRoundRect(ramp(t).copy(alpha = 0.18f), Offset(x0 + 8f * dp, y - bar / 2), Size(len, bar), CornerRadius(bar))
                    drawRoundRect(ramp(t).copy(alpha = 0.38f), Offset(x0 + 4f * dp, y - bar / 2), Size(len, bar), CornerRadius(bar))
                    drawRoundRect(ramp(t), Offset(x0, y - bar / 2), Size(len, bar), CornerRadius(bar))
                } else {
                    drawRoundRect(c.ink.copy(alpha = 0.14f), Offset(x0, y - bar / 2), Size(len * 0.55f, bar), CornerRadius(bar))
                }
            }
        }

        VolStyle.HATCH -> {
            // гравёрные штрихи столбиком, как волна «Штриховка»: до уровня яркие, выше — еле заметные
            drawRect(c.ink.copy(alpha = 0.22f), Offset(x0, 0f), Size(w, h), style = Stroke(1f * dp))
            val gap = 3.3f * dp
            for (part in 0..1) {
                clipRect(left = x0, top = if (part == 0) top else 0f, right = x1, bottom = if (part == 0) h else top) {
                    var y = -w
                    while (y < h + w) {
                        val col = if (part == 0) ramp(((y + w / 2f) / h).coerceIn(0f, 1f)) else c.ink.copy(alpha = 0.1f)
                        drawLine(col, Offset(x0, y + w), Offset(x1, y), 1.15f * dp)
                        y += gap
                    }
                }
            }
        }

        VolStyle.CHAIN -> {
            // звенья идут снизу вверх: анфас и сбоку по очереди; выше уровня — едва видные
            val cx = (x0 + x1) / 2f
            val pitch = 11f * dp
            val n = (h / pitch).toInt().coerceAtLeast(2)
            for (i in 0 until n) {
                val y = h - (i + 0.5f) * pitch
                val col = if (y >= top) ramp(y / h) else c.ink.copy(alpha = 0.16f)
                if (i % 2 == 0) {
                    val lw = 1.7f * dp
                    val bw = w * 0.86f - lw
                    val bh = pitch * 1.55f - lw
                    drawRoundRect(col, Offset(cx - bw / 2f, y - bh / 2f), Size(bw, bh), CornerRadius(bw / 2f), style = Stroke(lw))
                } else {
                    val bw = w * 0.26f
                    drawRoundRect(col, Offset(cx - bw / 2f, y - pitch / 2f), Size(bw, pitch), CornerRadius(bw / 2f))
                }
            }
        }

        VolStyle.SWORD -> swordVolume(level)
        VolStyle.ROBE -> robeVolume(level)
        VolStyle.RADIANCE -> radianceVolume(level)
        VolStyle.ALEPH_RAY -> alephRayVolume(level)
        VolStyle.ALEPH_LAMP -> alephLampVolume(level)
        VolStyle.STAR -> starVolume(level)
        VolStyle.KNIFE -> knifeVolume(level)
        VolStyle.KNIFE2 -> knifeVolume2(level)
        VolStyle.DOTGRID -> {
            val step = 4.6f * dp
            val cols = 3
            val rows = (h / step).toInt().coerceAtLeast(1)
            val gx = x0 + (w - step * (cols - 1)) / 2f
            for (r in 0 until rows) {
                val y = (r + 0.5f) * h / rows
                val t = y / h
                for (k in 0 until cols) {
                    val x = gx + k * step
                    if (y >= top) drawCircle(ramp(t), step * 0.38f, Offset(x, y))
                    else drawCircle(c.ink.copy(alpha = 0.16f), step * 0.2f, Offset(x, y))
                }
            }
        }

        VolStyle.PIPE -> pipeVolume(level)

        VolStyle.PIXELS -> {
            val cell = 3.4f * dp
            val cols = (w / cell).toInt().coerceAtLeast(2)
            val rows = (h / cell).toInt().coerceAtLeast(1)
            val gx = x0 + (w - cell * cols) / 2f
            for (r in 0 until rows) {
                val y = r * cell
                val t = (y / h).coerceIn(0f, 1f)
                val below = (y + cell / 2f) - top // >0 — внутри залитой части
                for (k in 0 until cols) {
                    val n = vhash(k, r)
                    val x = gx + k * cell
                    if (below >= 0f) {
                        // у границы пикселей меньше — дизеринг, глубже плотная заливка
                        val dens = (0.45f + below / (10f * dp)).coerceAtMost(1f)
                        if (n < dens) drawRect(ramp(t), Offset(x, y), Size(cell * 0.92f, cell * 0.92f))
                    } else if (-below < 8f * dp && n < 0.22f * (1f - (-below) / (8f * dp))) {
                        drawRect(ramp(t).copy(alpha = 0.7f), Offset(x, y), Size(cell * 0.92f, cell * 0.92f))
                    } else if (n < 0.1f) {
                        drawRect(c.ink.copy(alpha = 0.14f), Offset(x, y), Size(cell * 0.92f, cell * 0.92f))
                    }
                }
            }
        }

        VolStyle.SLICE -> {
            val n = 26
            val bar = h / n * 0.62f
            for (i in 0 until n) {
                val y = (i + 0.5f) * h / n
                val t = y / h
                val shift = (vhash(i, 3) - 0.5f) * 9f * dp
                val len = w * (0.55f + 0.45f * vhash(i, 7))
                if (y >= top) {
                    // две копии со сдвигом: основная цветом иконок, «призрак» — вторым оттенком
                    drawRect(c.accent2.copy(alpha = 0.55f), Offset(x0 - shift, y - bar / 2f), Size(len, bar))
                    drawRect(ramp(t), Offset(x0 + shift * 0.4f, y - bar / 2f), Size(len, bar * 0.8f))
                } else {
                    drawRect(c.ink.copy(alpha = 0.13f), Offset(x0, y - bar / 4f), Size(len * 0.5f, bar / 2f))
                }
            }
        }

        VolStyle.LINE -> {
            val cx = (x0 + x1) / 2f
            drawLine(c.ink.copy(alpha = 0.25f), Offset(cx, 0f), Offset(cx, h), 1f * dp, StrokeCap.Round)
            drawLine(c.accent2, Offset(cx, top), Offset(cx, h), 2.2f * dp, StrokeCap.Round)
        }
    }

    // риска и кружок — одинаково для всех стилей, чтобы было за что браться
    drawLine(c.ink, Offset(0f, top), Offset(x1 + 6f * dp, top), 1.5f * dp)
    drawCircle(c.ink, 3.2f * dp, Offset(x1 + 9f * dp, top), style = Stroke(1.2f * dp))
}

/** Вертикальная громкость рядом с обложкой. Управляет громкостью системы (музыка). Стиль — `Look.volume`. */
@Composable
fun VolumeBar(modifier: Modifier = Modifier) {
    val style = Look.volume
    if (style == VolStyle.NONE) return
    if (style == VolStyle.WHEEL) { WheelVolume(modifier); return }
    if (style == VolStyle.CUBES) { CubeVolume(modifier); return }
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    val stream = android.media.AudioManager.STREAM_MUSIC
    val max = remember { am.getStreamMaxVolume(stream).coerceAtLeast(1) }
    var level by remember { mutableFloatStateOf(am.getStreamVolume(stream).toFloat() / max) }
    var touching by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            if (!touching) level = am.getStreamVolume(stream).toFloat() / max
            delay(400)
        }
    }
    val set: (Float) -> Unit = { f ->
        level = f.coerceIn(0f, 1f)
        am.setStreamVolume(stream, Math.round(level * max), 0)
    }
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { o -> set(1f - o.y / size.height) } }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { touching = true },
                    onDragEnd = { touching = false },
                    onDragCancel = { touching = false }
                ) { ch, _ -> ch.consume(); set(1f - ch.position.y / size.height) }
            }
    ) { drawVolume(style, level, touching) }
}
