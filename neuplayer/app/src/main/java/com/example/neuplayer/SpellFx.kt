package com.example.neuplayer

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Язык пламени: середина основания (x,y), полуширина (tx,ty), вылет кончика (nx,ny). */
private fun Path.lick(x: Float, y: Float, tx: Float, ty: Float, nx: Float, ny: Float) {
    moveTo(x - tx, y - ty)
    cubicTo(x - tx + nx * .5f, y - ty + ny * .5f, x - tx * .2f + nx * .5f, y - ty * .2f + ny * .6f, x + nx + tx * .7f, y + ny + ty * .7f)
    cubicTo(x + nx * .6f, y + ny * .6f, x + tx * 1.4f + nx * .4f, y + ty * 1.4f + ny * .4f, x + tx, y + ty)
    close()
}

private fun Path.sparkle(x: Float, y: Float, r: Float) {
    moveTo(x, y - r)
    cubicTo(x, y, x, y, x + r * .7f, y)
    cubicTo(x, y, x, y, x, y + r)
    cubicTo(x, y, x, y, x - r * .7f, y)
    cubicTo(x, y, x, y, x, y - r)
    close()
}

/** Перемотка «Языки»: двухцветное пламя, высота — громкость трека. */
internal fun DrawScope.tongues(amps: FloatArray, est: Float, live: Float, t: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val px = w * est
    val c = Look.colors
    val n = (w / (11f * d)).toInt().coerceAtLeast(6)
    val step = w / n
    val back = Path()
    val front = Path()
    for (i in 0 until n) {
        val amp = amps[((i + .5f) / n * (amps.size - 1)).toInt()].coerceIn(0f, 1f)
        val len = 5f * d + (cy - 8f * d) * amp.pow(1.4f)
        val flick = sin(t * 3f + i * 1.7f) * step * .3f + step * .4f
        for (s in intArrayOf(-1, 1)) {
            val l = if (s < 0) len else len * .65f
            val x = (i + .5f) * step
            back.lick(x, cy, step * .85f * s, 0f, flick, l * s)
            front.lick(x, cy, step * .5f * s, 0f, flick * .6f, l * .7f * s)
        }
    }
    for (part in 0..1) {
        clipRect(left = if (part == 0) 0f else px, right = if (part == 0) px else w) {
            val al = if (part == 0) 1f else .32f
            drawPath(back, c.accent, alpha = al)
            drawPath(front, c.ink, alpha = al)
            drawRect(c.ink, Offset(0f, cy - 2f * d), Size(w, 4f * d), alpha = al)
        }
    }
    clipPath(front) {
        drawIntoCanvas {
            val p = android.graphics.Paint().apply { color = c.bg.copy(alpha = .6f).toArgb(); strokeWidth = 1.1f * d }
            it.nativeCanvas.drawPoints(grain(w, size.height), p)
        }
    }
    val r = min(cy - d, 22f * d) * (.85f + .3f * live)
    if (c.fx == "cutout") {
        drawCircle(c.bg, r * .55f, Offset(px, cy))
        for ((dx, dy) in listOf(0f to 1f, 1f to 0f, .6f to .6f, .6f to -.6f)) {
            drawLine(c.accent, Offset(px - dx * r, cy - dy * r), Offset(px + dx * r, cy + dy * r), 1.6f * d)
        }
    } else {
        drawPath(Path().apply { sparkle(px, cy, r) }, c.bg)
        drawPath(Path().apply { sparkle(px, cy, r * .72f) }, c.ink)
    }
}

/** Рамка экрана: в «Магии» — пламя со звёздами и фиолетовым напылением, в «Вырезках» — тонкая линия и шипы. */
fun Modifier.spellFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(11)
    val edge = Path()
    var y = 64f * d
    while (y < h) {
        val t = (6f + r.nextFloat() * 5f) * d
        val len = (4f + r.nextFloat() * 8f) * d
        edge.lick(0f, y, 0f, t, len, 0f)
        edge.lick(w, y, 0f, -t, -len, 0f)
        y += t * 1.7f
    }
    var x = 0f
    while (x < w) {
        val t = (6f + r.nextFloat() * 6f) * d
        edge.lick(x, h, t, 0f, 0f, -(5f + r.nextFloat() * 11f) * d)
        x += t * 1.7f
    }
    val stars = Path()
    var sy = 90f * d
    while (sy < h) {
        stars.sparkle(3.5f * d, sy, 4.5f * d)
        stars.sparkle(w - 3.5f * d, sy + 42f * d, 4.5f * d)
        sy += 94f * d
    }
    val spray = List(1500) {
        val off = abs(r.nextGaussian()).toFloat() * 20f * d
        Offset(if (it % 2 == 0) off else w - off, r.nextFloat() * h)
    }
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        if (c.fx == "magic") {
            drawPoints(spray, PointMode.Points, c.accent.copy(alpha = .5f), strokeWidth = 1.5f * d)
            drawRect(c.ink, Offset.Zero.copy(y = 56f * d), Size(5f * d, h))
            drawRect(c.ink, Offset(w - 5f * d, 56f * d), Size(5f * d, h))
            drawPath(edge, c.ink)
            drawPath(stars, c.bg)
        } else if (c.fx == "cutout") {
            drawRect(c.accent, Offset(5f * d, 5f * d), Size(w - 10f * d, h - 10f * d), style = Stroke(d))
            clipRect(top = h * .8f) { drawPath(edge, c.accent) }
        }
    }
}

private fun duo(dark: Color, light: Color): ColorFilter {
    fun row(a: Float, b: Float) = floatArrayOf((b - a) * .299f, (b - a) * .587f, (b - a) * .114f, 0f, a * 255f)
    return ColorFilter.colorMatrix(
        ColorMatrix(row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    )
}

/** Ключ темы «Бестиарий». */
internal const val WILD = "wild"

/** Двухкрасочная печать обложек в плакатных темах; в остальных — null. */
fun printFilter(): ColorFilter? {
    val c = Look.colors
    return if (c.custom) customPrint(c) else when (c.key) {
        "gravure" -> redPrint
        "magic" -> duo(Color(0xFF3A2570), Color(0xFFEDE6C6))
        "cutout" -> duo(Color(0xFFA81E16), Color(0xFFF2EFEA))
        "pisces" -> duo(Color(0xFF2A1E5C), Color(0xFF8DE6D8))
        "medusa" -> duo(Color(0xFF07100A), Color(0xFFB4D98C))
        "kali" -> duo(Color(0xFF0E1B2C), Color(0xFFD5DFE0))
        "michael" -> duo(Color(0xFF121418), Color(0xFFA9CBE8))
        "dore" -> duo(Color(0xFF0B0B0B), Color(0xFFE6E2D8))
        "castle" -> duo(Color(0xFF15160F), Color(0xFFE9714A))
        "ruins" -> duo(Color(0xFF150E2A), Color(0xFFF3A9D8))
        "greenknight" -> duo(Color(0xFF0B1408), Color(0xFFB4E03A))
        MOSAIC -> duo(Color(0xFF000000), Color(0xFFF8B824))
        ANSI -> duo(Color(0xFF000000), Color(0xFF00F0F0))
        MAYHEM_RED -> photocopy(Color(0xFF080707), Color(0xFFF94B2A), 1.2f)
        MAYHEM_BW -> photocopy(Color(0xFF1B1B1B), Color(0xFFE4E6E6), 1.15f)
        ORNAMENT -> photocopy(Color(0xFF1D101D), Color(0xFFE2B4F0), 1.3f)
        ENT_PAPER -> photocopy(Color(0xFF0B1E0E), Color(0xFFCBD3D9), 1.25f)
        ENT_VHS -> photocopy(Color(0xFF0A0F08), Color(0xFFE7A1F3), 1.25f)
        WILD -> duo(Color(0xFF081030), Color(0xFFF0E2C2))
        ALEPH_THEME -> duo(Color(0xFF040404), Color(0xFFD0D0D0))
        ALEPH_LAMP_THEME -> duo(Color(0xFF060504), Color(0xFFE9DCC0))
        DOT_HIGH -> duo(Color(0xFF060606), Color(0xFFD6CEE6))
        DOT_FORCE -> duo(Color(0xFF161613), Color(0xFFF3F3F3))
        DOT_NIGHT_RED -> duo(Color(0xFF140E0D), Color(0xFFE14427))
        DOT_NIGHT_BW -> duo(Color(0xFF101010), Color(0xFFE6E6E6))
        DOT_INDIGO -> duo(Color(0xFF2F167E), Color(0xFFFFFFFF))
        "fear" -> duo(Color(0xFF0A161C), Color(0xFFA9CFDD))
        "hills" -> duo(Color(0xFF07161A), Color(0xFFB7C7B1))
        "witch" -> duo(Color(0xFF111112), Color(0xFFE2E1E3))
        "pratt" -> duo(Color(0xFF1A1418), Color(0xFFB0ACE0))
        "inferno" -> duo(Color(0xFF241008), Color(0xFFFBC02D))
        else -> null
    }
}

/** Темы, у которых есть двухкрасочная печать обложек (см. [printFilter]). */
private val printFx = setOf(
    ALEPH_THEME, ALEPH_LAMP_THEME,
    "gravure", "magic", "cutout", "pisces", "medusa", "kali", "michael", "dore",
    "castle", "ruins", "greenknight", ANSI, MOSAIC, MAYHEM_RED, MAYHEM_BW, ORNAMENT, ENT_PAPER, ENT_VHS, WILD,
    DOT_HIGH, DOT_FORCE, DOT_NIGHT_RED, DOT_NIGHT_BW, DOT_INDIGO,
    "fear", "hills", "witch", "pratt", "inferno"
)

/**
 * Печать обложек для своей темы: если в основе была тема с печатью (и плакатное оформление не выключено),
 * обложки красятся в два цвета самой темы. Светлая тема: тёмный → фон; тёмная: глубокая тень → цвет зерна.
 */
private fun customPrint(c: Colorway): ColorFilter? {
    if (c.fx !in printFx) return null
    val dark = if (c.light) androidx.compose.ui.graphics.lerp(c.text, c.accent, .5f)
    else androidx.compose.ui.graphics.lerp(c.inset, c.accent2, .35f)
    val light = if (c.light) c.bg else c.grainTop
    return duo(dark, light)
}
