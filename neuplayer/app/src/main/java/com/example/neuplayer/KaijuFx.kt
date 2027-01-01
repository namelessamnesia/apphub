package com.example.neuplayer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

// Волна «Аксолотль» темы «ANSI · Ящер»: высота домов — громкость трека, за чудищем остаются руины.

private val Cyan = Color(0xFF00F0F0)
private val Lime = Color(0xFF8CFF00)

// g тело, l жабры и брюхо, k глаз
private val BEAST = listOf(
    "............l..l..l.",
    "............ll.l.ll.",
    ".............lllll..",
    "..........ggggggggg.",
    ".........gggggggkggg",
    ".........ggggggggggg",
    "..g.....gggggggllll.",
    ".gg....ggggggggg....",
    ".g....ggggglllgg.gg.",
    ".gg..gggggllllggggg.",
    "..gggggggglllllg....",
    "...gggggggglllgg....")
private val FEET = listOf("....ggg.....ggg.....", "......ggg..ggg......")

private fun hash(a: Int, b: Int) = (((a + 3) * 73856093) xor ((b + 11) * 19349663)) and 0x7fffffff

fun DrawScope.kaijuWave(amps: FloatArray, est: Float, t: Float, moving: Boolean) {
    val w = size.width
    val h = size.height
    val cell = h / 18
    val cols = (w / cell).toInt().coerceAtLeast(8)
    val head = (est * cols).toInt()
    // дома по три клетки с просветом в одну
    for (i in 0 until cols) {
        if (i % 4 == 3) continue
        val house = i / 4
        val a = amps[(house * 4 + 1).coerceAtMost(cols - 1) * (amps.size - 1) / (cols - 1)].coerceIn(0f, 1f)
        val ruined = i < head
        val tall = if (ruined) 1 + hash(i, 0) % 3 else (3 + a * 13).toInt()
        for (r in 0 until tall) {
            val n = hash(i, r)
            val window = !ruined && i % 4 == 1 && r % 2 == 1
            if (window || (ruined && n % 4 == 0)) continue
            val color = if (ruined || house % 3 == 0) Lime else Cyan
            // «штриховка»: часть клеток половинные
            val half = n % 5 == 0
            drawRect(color, Offset(i * cell, h - (r + 1) * cell),
                Size(cell * if (half) 0.5f else 0.92f, cell * 0.92f), alpha = if (ruined) 0.45f else 1f)
        }
    }

    val c = h * 0.82f / 13
    val step = if (moving) (t * 4).toInt() and 1 else 0
    val x = w * est - 17 * c // морда на месте воспроизведения
    val y = h - 13 * c - step * c * 0.5f
    (BEAST + FEET[step]).forEachIndexed { r, row ->
        row.forEachIndexed { k, ch ->
            if (ch != '.') {
                val p = Offset(x + k * c, y + r * c)
                drawRect(Color.Black, Offset(p.x - c * 0.4f, p.y - c * 0.4f), Size(c * 1.8f, c * 1.8f))
            }
        }
    }
    (BEAST + FEET[step]).forEachIndexed { r, row ->
        row.forEachIndexed { k, ch ->
            val color = when (ch) { 'g' -> Cyan; 'l' -> Lime; 'k' -> Color.Black; else -> null }
            if (color != null) drawRect(color, Offset(x + k * c, y + r * c), Size(c * 1.02f, c * 1.02f))
        }
    }
    // обломки из-под морды
    if (moving) for (i in 0 until 9) {
        val p = (t * 1.6f + i * 0.13f) % 1f
        drawRect(if (i % 2 == 0) Lime else Cyan,
            Offset(w * est + p * (2 + i % 4) * 2 * c, h - (4 * p * (1 - p)) * (3 + i % 5) * 1.5f * c - c),
            Size(c * 0.7f, c * 0.7f), alpha = 1f - p)
    }
}
