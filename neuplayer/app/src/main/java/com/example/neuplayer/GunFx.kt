package com.example.neuplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import kotlin.math.sin

// Тема «Стрелок»: ночная пустыня, неоновое пламя и нож

object GunArt {
    var knife: ImageBitmap? = null
}

val gunInks = intArrayOf(0xFF0A081C.toInt(), 0xFF2A2474.toInt(), 0xFF6E46D2.toInt(), 0xFFF4652A.toInt(), 0xFFF3E9FF.toInt())

@Composable
fun gunSkyFor(key: String): ImageBitmap? {
    if (key != "gunslinger") return null
    GunArt.knife = ImageBitmap.imageResource(R.drawable.gun_knife)
    return ImageBitmap.imageResource(R.drawable.gun_sky)
}

fun Modifier.gunSky(sky: ImageBitmap?): Modifier =
    if (sky == null) this else drawBehind { drawImage(sky, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }

private val layers = listOf(
    1.18f to Color(0xFF2FBF6A), 1f to Color(0xFF8A45FF), .8f to Color(0xFFFF4D8D),
    .58f to Color(0xFFFF7A2A), .3f to Color(0xFFFFD36E)
)

private fun clock(): Float = (System.nanoTime() % 100_000_000_000L) / 1e9f

private fun twinkle(x: Float, y: Float, r: Float) = Path().apply {
    moveTo(x, y - r * 1.4f)
    quadraticTo(x, y, x + r, y)
    quadraticTo(x, y, x, y + r * 1.4f)
    quadraticTo(x, y, x - r, y)
    quadraticTo(x, y, x, y - r * 1.4f)
    close()
}

/** Пламя вдоль оси y = cy длиной len: слои контуров, языки загнуты по ветру, внутри тёмные жилы. */
private fun DrawScope.flame(len: Float, cy: Float, half: Float, alpha: Float, amp: (Float) -> Float) {
    val d = density
    val t = clock()
    val n = (len / (3f * d)).toInt().coerceAtLeast(2)
    layers.forEachIndexed { l, (scale, color) ->
        val path = Path()
        path.moveTo(0f, cy)
        for (side in floatArrayOf(-1f, 1f)) {
            for (i in 0..n) {
                val x = len * (if (side < 0) i else n - i) / n
                val u = x / d
                val wave = .72f + .22f * sin(u * .13f - t * 5f + l + side) + .18f * sin(u * .31f - t * 9f + l * 2)
                val h = amp(x) * half * scale * wave * (if (side < 0) 1f else .65f)
                path.lineTo(x + h * .5f + 3f * d * sin(u * .21f - t * 7f), cy + side * h)
            }
        }
        path.close()
        drawPath(path, color, alpha = alpha)
    }
    for (k in -1..1) {
        val vein = Path()
        for (i in 0..n) {
            val x = len * i / n
            val y = cy + amp(x) * half * (.28f * k + .12f * sin(x / d * .16f - t * 6f + k * 2))
            if (i == 0) vein.moveTo(x, y) else vein.lineTo(x, y)
        }
        drawPath(vein, Color(0xFF4A1E9E), alpha = alpha * .8f, style = Stroke(1.4f * d))
    }
    val sparks = List(n) { i ->
        val x = (len * i / n + t * 30f * d) % len
        Offset(x, cy - amp(x) * half * (1.05f + .35f * sin(i * 12.9f)))
    }
    drawPoints(sparks, PointMode.Points, Color(0xFF6CFFA0), 1.6f * d, StrokeCap.Round, alpha = alpha)
}

/** Перемотка: пламя, высота — громкость трека. */
internal fun DrawScope.gunfire(amps: FloatArray, est: Float) {
    val d = density
    val w = size.width
    val cy = size.height * .62f
    val px = w * est
    val amp = { x: Float -> amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(.12f, 1f) }
    clipRect(left = px) { this@gunfire.flame(w, cy, this@gunfire.size.height * .5f, .26f, amp) }
    clipRect(right = px) { this@gunfire.flame(w, cy, this@gunfire.size.height * .5f, 1f, amp) }
    drawPath(twinkle(px, cy, 13f * d), Color(0xFFF3E9FF))
}

/** Громкость: нож, по клинку от гарды вверх ползёт огонь. */
internal fun DrawScope.knifeVolume(level: Float) {
    val knife = GunArt.knife ?: return
    val d = density
    val guard = size.height * .76f
    val len = (guard - size.height * .03f) * level
    if (len > 4f * d) {
        withTransform({
            translate(size.width / 2f, guard)
            rotate(-90f, Offset.Zero)
        }) {
            flame(len, 0f, size.width * .5f, 1f) { v -> 1f - .55f * (v / len) }
        }
    }
    drawImage(knife, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    drawPath(twinkle(size.width / 2f, guard - len, 7f * d), Color(0xFFF3E9FF))
}
