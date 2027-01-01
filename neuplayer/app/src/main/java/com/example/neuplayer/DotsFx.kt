package com.example.neuplayer

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap

// Шесть тем по постерам с растром, пикселями и точками:
//   bible «Библия природы» — «Bible Natural History» (20 плиток-гравюр, превращённых в пиксельную мозаику со значками);
//   highland «Нагорье» — «Silver Haze» и «Highland Thistle» (светодиодные буквы из точек, лиловый растр мотылька);
//   force «Сила природы» — «Force of nature» (чёрные клетки-пиксели с точками на светлой бумаге);
//   night_red «Ночь · красная» и night_bw «Ночь · ч/б» — «Sleep in the night» (сетка букв, линии рельефа, мятая бумага);
//   indigo «Индиго» — «Voice of soul» (густой синий растр, чёрные тяжёлые заголовки, глубокий синий кант по краям).
// Картинки в них (обложки-заглушки и текстуры волн) вырезаны из самих постеров, tools/build_dots_art.py. Здесь только рамка поверх экрана:
// те приметы постеров, которые не вырезать картинкой. Привязана к ключу темы (`fx`), поэтому действует и на свои темы на их основе.

internal const val DOT_BIBLE = "bible"
internal const val DOT_HIGH = "highland"
internal const val DOT_FORCE = "force"
internal const val DOT_NIGHT_RED = "night_red"
internal const val DOT_NIGHT_BW = "night_bw"
internal const val DOT_INDIGO = "indigo"

/** Ключи всех шести тем; у них обложки-заглушки уже «напечатаны» в цветах постера, поэтому печатный фильтр на них не кладётся. */
internal val DOTS_FX = setOf(DOT_BIBLE, DOT_HIGH, DOT_FORCE, DOT_NIGHT_RED, DOT_NIGHT_BW, DOT_INDIGO)

fun Modifier.dotsFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(31)
    fun dot() = Offset(r.nextFloat() * w, r.nextFloat() * h)
    val fine = List(1600) { dot() }
    val flakes = List(110) { dot() }
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        val fx = c.fx
        if (fx !in DOTS_FX) return@onDrawWithContent
        val ink = c.text
        when (fx) {
            DOT_INDIGO -> {
                // глубокий синий кант слева и справа, как поля постера «Voice of soul»
                val band = 11f * d
                drawRect(Color(0xFF2F167E), Offset.Zero, Size(band, h))
                drawRect(Color(0xFF2F167E), Offset(w - band, 0f), Size(band, h))
            }
            DOT_NIGHT_RED, DOT_NIGHT_BW -> {
                // линии сгиба, как на мятом постере «Sleep in the night»: вертикаль по 57% ширины и две горизонтали справа от неё
                val vx = w * 0.57f
                val line = Color(0xFFF4EBD2)
                drawLine(line, Offset(vx, 0f), Offset(vx, h), 1.1f * d, alpha = 0.26f)
                drawLine(line, Offset(vx, h * 0.46f), Offset(w, h * 0.46f), 1.0f * d, alpha = 0.22f)
                drawLine(line, Offset(vx, h * 0.74f), Offset(w, h * 0.74f), 1.0f * d, alpha = 0.2f)
            }
            DOT_HIGH -> {
                // уголки-скобки, как у подписей «HIGHLAND MORNING» на афише
                val inset = 9f * d
                val len = 14f * d
                val sw = 1.3f * d
                for (sx in floatArrayOf(inset, w - inset)) for (sy in floatArrayOf(inset, h - inset)) {
                    val dx = if (sx < w / 2) len else -len
                    val dy = if (sy < h / 2) len else -len
                    drawLine(ink, Offset(sx, sy), Offset(sx + dx, sy), sw, alpha = 0.55f)
                    drawLine(ink, Offset(sx, sy), Offset(sx, sy + dy), sw, alpha = 0.55f)
                }
            }
            DOT_BIBLE -> {
                // тонкие цветные вертикальные «артефакты» сканирования, как между плитками на постере
                val cols = intArrayOf(0xFFEF2826.toInt(), 0xFF2156E6.toInt(), 0xFFFAC926.toInt(), 0xFFD34AA8.toInt(), 0xFFFDF1D4.toInt())
                val xs = floatArrayOf(0.07f, 0.31f, 0.52f, 0.77f, 0.93f)
                for (i in xs.indices) drawLine(Color(cols[i]), Offset(w * xs[i], 0f), Offset(w * xs[i], h), 1f * d, alpha = 0.16f)
            }
            else -> Unit
        }
        // зерно бумаги и печати: тёмное на светлых темах, светлое на тёмных
        val grain = if (c.light) Color(0xFF1A1A1A) else Color(0xFFEDE8DC)
        drawPoints(fine, PointMode.Points, grain.copy(alpha = if (c.light) 0.12f else 0.09f), strokeWidth = 1.1f * d)
        drawPoints(flakes, PointMode.Points, grain.copy(alpha = if (c.light) 0.2f else 0.15f), strokeWidth = 1.8f * d, cap = StrokeCap.Round)
    }
}
