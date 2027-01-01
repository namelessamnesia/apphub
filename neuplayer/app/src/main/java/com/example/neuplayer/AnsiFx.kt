package com.example.neuplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import kotlin.math.floor

// Тема «ANSI · Ящер»: значки из крупных пикселей и строки текста из «знакомест» со штриховкой.

const val ANSI = "ansi"
const val MOSAIC = "mosaic"

private val Red = Color(0xFFDD1010)
private val Blue = Color(0xFF1F4E93)
private val Gold = Color(0xFFF8B824)
private val Green = Color(0xFF127840)
private val Patches = listOf(Red, Gold, Blue, Red, Gold, Green, Color.White)

fun isMosaic() = Look.colors.fx == MOSAIC

fun isAnsi() = Look.colors.fx == ANSI || isMosaic()

private val Cyan = Color(0xFF00F0F0)
private val Lime = Color(0xFF8CFF00)

private val HEART = listOf(
    "..###...###..", ".#####.#####.", "#############", "#############", "#############",
    ".###########.", "..#########..", "...#######...", "....#####....", ".....###.....", "......#......")

private val GLYPHS = mapOf(
    "Favorite" to HEART,
    "FavoriteBorder" to HEART.mapIndexed { y, r ->
        String(CharArray(r.length) { x ->
            val inner = listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)
                .all { (a, b) -> HEART.getOrNull(b)?.getOrNull(a) == '#' }
            if (r[x] == '#' && !inner) '#' else '.'
        })
    },
    "PlayArrow" to listOf("##.......", "####.....", "######...", "########.", "#########",
        "########.", "######...", "####.....", "##......."),
    "Pause" to List(9) { "###...###" },
    "SkipNext" to listOf("##.....##", "####...##", "######.##", "#########", "#########",
        "#########", "######.##", "####...##", "##.....##"),
    "SkipPrevious" to listOf("##.....##", "##...####", "##.######", "#########", "#########",
        "#########", "##.######", "##...####", "##.....##"),
    "Shuffle" to listOf("........#..", "###....###.", "...#..#.#..", "....##.....", "....##.....",
        "...#..#.#..", "###....###.", "........#.."),
    "Repeat" to listOf(".......#...", "..########.", ".#.....#...", "#.........#", "#.........#",
        "...#.....#.", ".########..", "...#......."),
    "RepeatOne" to listOf(".......#...", "..########.", ".#.....#...", "#....#....#", "#....#....#",
        "...#.....#.", ".########..", "...#......."),
    "ArrowBackIosNew" to listOf("....##", "...##.", "..##..", ".##...", "##....",
        ".##...", "..##..", "...##.", "....##"),
    "MoreVert" to listOf("##", "##", "..", "##", "##", "..", "##", "##"),
    "Translate" to listOf("..#........", "#####......", ".#.#.......", "..#....#...", ".#.#..#.#..",
        "#...#.#.#..", "......###..", ".....#...#.", ".....#...#.")
)

/** Пиксельный значок: бирюза, нижняя и правая кромка лаймом. */
@Composable
fun ansiIcon(icon: ImageVector, size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f): Boolean {
    val g = GLYPHS[icon.name.substringAfterLast('.')] ?: return false
    val mosaic = isMosaic()
    Canvas(modifier.size(size)) {
        val w = g[0].length
        val cell = floor(this.size.minDimension * 0.92f / maxOf(w, g.size)).coerceAtLeast(1f)
        val ox = floor((this.size.width - cell * w) / 2)
        val oy = floor((this.size.height - cell * g.size) / 2)
        g.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                if (ch == '#') {
                    val edge = g.getOrNull(y + 1)?.getOrNull(x) != '#' || row.getOrNull(x + 1) != '#'
                    val patch = Patches[(((x / 2) * 5 + (y / 2) * 3 + g.size) % Patches.size)]
                    drawRect(if (mosaic) patch else if (edge) Lime else Cyan, Offset(ox + x * cell, oy + y * cell), Size(cell, cell), alpha = alpha)
                }
            }
        }
    }
    return true
}

/** Плитка 8×8: 0 и 1 — косая штриховка в разные стороны, 2 — шашечки. */
private fun tile(kind: Int, color: Color, px: Int): Brush {
    val n = 8 * px
    val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    for (y in 0 until n) for (x in 0 until n) {
        val a = x / px
        val c = y / px
        val on = when (kind) {
            0 -> (a + c) % 4 < 2
            1 -> (a - c + 8) % 4 < 2
            else -> (a / 2 + c / 2) % 2 == 0
        }
        if (on) b.setPixel(x, y, color.toArgb())
    }
    return ShaderBrush(ImageShader(b.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** Строка, которая сейчас не поётся: часть букв вывернута на цветной клетке, пробелы заштрихованы. */
@Composable
fun AnsiLine(line: String, seed: Int) {
    if (isMosaic()) { MosaicLine(line, seed); return }
    val px = LocalDensity.current.density.toInt().coerceAtLeast(1)
    val tiles = remember(px) { List(6) { tile(it % 3, if (it < 3) Cyan else Lime, px) } }
    fun hash(i: Int) = (((seed + 1) * 73856093) xor ((i + 7) * 19349663)) and 0x7fffffff
    fun solid(i: Int) = line[i].isLetterOrDigit() && hash(i) % 5 == 0
    fun color(i: Int) = if (hash(i) / 7 % 4 == 0) Lime else Cyan
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val text = buildAnnotatedString {
        line.forEachIndexed { i, ch ->
            withStyle(SpanStyle(color = if (solid(i)) Color.Black else color(i))) { append(ch) }
        }
    }
    BasicText(
        text,
        Modifier.fillMaxWidth().drawBehind {
            val l = layout ?: return@drawBehind
            for (i in 0 until minOf(line.length, l.layoutInput.text.length)) {
                val r = l.getBoundingBox(i)
                if (r.width <= 0f) continue
                if (solid(i)) drawRect(color(i), r.topLeft, r.size)
                else if (line[i] == ' ') drawRect(tiles[hash(i) % 6], r.topLeft, r.size)
            }
            // хвост из двух-пяти клеток после конца строки
            val last = l.getBoundingBox(line.lastIndex)
            var x = last.right + last.width
            repeat(2 + hash(99) % 4) { k ->
                if (x + last.width <= size.width) drawRect(tiles[hash(k + 100) % 6], Offset(x, last.top), last.size)
                x += last.width
            }
        },
        style = TextStyle(fontFamily = Look.display, fontSize = 16.sp, lineHeight = 21.sp),
        onTextLayout = { layout = it }
    )
}

/** Клетка мозаики на месте пробела: цветной квадрат с точкой, спираль, штрих или дуга. */
private fun DrawScope.mosaicCell(r: Rect, h: Int) {
    val color = Patches[h / 11 % Patches.size]
    val side = minOf(r.width, r.height)
    val o = Offset(r.left, r.center.y - side / 2)
    val u = side / 7f
    fun box(x: Int, y: Int, w: Int, hh: Int, c: Color = color) =
        drawRect(c, Offset(o.x + x * u, o.y + y * u), Size(w * u, hh * u))
    when (h % 5) {
        0 -> { box(0, 0, 7, 7); box(3, 3, 1, 1, Color.Black) }
        1 -> { box(0, 0, 7, 1); box(6, 0, 1, 7); box(0, 6, 7, 1); box(0, 2, 1, 5); box(0, 2, 5, 1); box(4, 2, 1, 3); box(2, 4, 3, 1) }
        2 -> drawLine(color, Offset(r.left, r.bottom), Offset(r.right, r.top), u)
        3 -> drawArc(color, (h % 4) * 90f, 180f, false, o, Size(side, side), style = Stroke(u))
        else -> box(3, 3, 2, 2)
    }
}

/** Неактивная строка в теме «Мозаика»: часть букв на цветных клетках, пробелы и хвост из узоров. */
@Composable
private fun MosaicLine(line: String, seed: Int) {
    fun hash(i: Int) = (((seed + 1) * 73856093) xor ((i + 7) * 19349663)) and 0x7fffffff
    fun solid(i: Int) = line[i].isLetterOrDigit() && hash(i) % 4 == 0
    fun patch(i: Int) = listOf(Red, Blue, Gold, Green)[hash(i) / 13 % 4]
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val text = buildAnnotatedString {
        line.forEachIndexed { i, ch ->
            val color = if (solid(i) && patch(i) == Gold) Color.Black else Color.White
            withStyle(SpanStyle(color = color)) { append(ch) }
        }
    }
    BasicText(
        text,
        Modifier.fillMaxWidth().drawBehind {
            val l = layout ?: return@drawBehind
            for (i in 0 until minOf(line.length, l.layoutInput.text.length)) {
                val r = l.getBoundingBox(i)
                if (r.width <= 0f) continue
                if (solid(i)) drawRect(patch(i), r.topLeft, r.size)
                else if (line[i] == ' ') mosaicCell(r, hash(i))
            }
            val last = l.getBoundingBox(line.lastIndex)
            var x = last.right
            repeat(3 + hash(99) % 5) { k ->
                if (x + last.width <= size.width) mosaicCell(Rect(x, last.top, x + last.width, last.bottom), hash(k + 100))
                x += last.width
            }
        },
        style = TextStyle(fontFamily = Look.display, fontSize = 16.sp, lineHeight = 21.sp),
        onTextLayout = { layout = it }
    )
}
