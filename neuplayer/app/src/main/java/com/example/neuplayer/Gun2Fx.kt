package com.example.neuplayer

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

// «Стрелок 2»: пламя считается по точкам из шума, тот же расчёт, что в tools/build_gun2_art.py

object Gun2Art {
    var knife: ImageBitmap? = null
}

@Composable
fun gun2SkyFor(key: String): ImageBitmap? {
    if (key != "gunslinger2") return null
    Gun2Art.knife = ImageBitmap.imageResource(R.drawable.gun2_knife)
    return ImageBitmap.imageResource(R.drawable.gun2_sky)
}

private val lattice = FloatArray(65536).also { a ->
    val r = java.util.Random(5)
    for (i in a.indices) a[i] = r.nextFloat()
}

private fun noise(x: Float, y: Float): Float {
    val fx = floor(x)
    val fy = floor(y)
    var u = x - fx
    var v = y - fy
    u *= u * (3f - 2f * u)
    v *= v * (3f - 2f * v)
    val x0 = fx.toInt() and 255
    val x1 = (x0 + 1) and 255
    val y0 = (fy.toInt() and 255) shl 8
    val y1 = ((fy.toInt() + 1) and 255) shl 8
    val a = lattice[y0 or x0]
    val b = lattice[y0 or x1]
    val c = lattice[y1 or x0]
    val d = lattice[y1 or x1]
    return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
}

private fun fbm(x: Float, y: Float): Float =
    (noise(x, y) * .5f + noise(x * 2.03f + 17f, y * 2.03f + 9f) * .25f + noise(x * 4.12f + 51.5f, y * 4.12f + 27.3f) * .125f) / .875f

private class Fire(private val w: Int, private val h: Int) {
    private val px = IntArray(w * h)
    private val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val image = bitmap.asImageBitmap()

    fun frame(t: Float, env: (Float) -> Float): ImageBitmap {
        for (x in 0 until w) {
            val a = env(x / (w - 1f))
            for (y in 0 until h) px[y * w + x] = cell(x, y, a, t)
        }
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
        return image
    }

    private fun cell(x: Int, y: Int, a: Float, t: Float): Int {
        val dy = y - h * .72f
        val xs = x + dy * 1.1f
        val up = a * h * .6f * (.35f + 1.3f * noise(xs * .065f - t * 2.2f, t * .7f + 3f))
        val q = if (dy < 0) -dy / (up + 1f) else dy / (h * .1f + a * h * .12f)
        if (q > 2.75f) return 0
        val wx = fbm(xs * .03f - t, y * .05f)
        val wy = fbm(xs * .03f - t + 5.2f, y * .05f + 1.3f)
        val v = dy + 9f * sin(xs * .06f - t * 3f + 5f * wx) + 34f * (wy - .5f)
        val heat = 1.28f - q + (fbm(xs * .014f - t * 1.6f + 1.6f * wx, v * .11f + t * .6f).also { vein = it } - .5f) * 3f
        return when {
            heat > .42f && heat < 1.16f && abs((vein * 17f).mod(1f) - .5f) < .09f -> 0xFF3E1280.toInt()
            heat > 1.5f -> 0xFFFFF4D6.toInt()
            heat > 1.16f -> 0xFFFFC85A.toInt()
            heat > .86f -> 0xFFFF7420.toInt()
            heat > .6f -> 0xFFFF3E8C.toInt()
            heat > .34f -> 0xFF803CFA.toInt()
            heat > .05f && (((x * 73856093) xor (y * 19349663)) shr 3).mod(3) == 0 -> 0xFF46E682.toInt()
            else -> 0
        }
    }

    private var vein = 0f
}

private val waveFire by lazy { Fire(300, 104) }
private val knifeFire by lazy { Fire(150, 60) }

private fun seconds(): Float = (System.nanoTime() % 1_000_000_000_000L) / 1e9f

private fun DrawScope.spark(x: Float, y: Float, r: Float) {
    val star = Path().apply {
        moveTo(x, y - r * 1.5f)
        quadraticTo(x, y, x + r, y)
        quadraticTo(x, y, x, y + r * 1.5f)
        quadraticTo(x, y, x - r, y)
        quadraticTo(x, y, x, y - r * 1.5f)
        close()
    }
    drawPath(star, Color(0xFFF3E9FF))
}

/** Перемотка: языки пламени, их высота — громкость трека. */
internal fun DrawScope.gunfire2(amps: FloatArray, est: Float) {
    val image = waveFire.frame(seconds() * .9f) { u ->
        amps[(u * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(.14f, 1f)
    }
    val full = IntSize(size.width.toInt(), size.height.toInt())
    val px = size.width * est
    clipRect(left = px) { drawImage(image, dstSize = full, alpha = .3f) }
    clipRect(right = px) { drawImage(image, dstSize = full) }
    spark(px, size.height * .72f, 12f * density)
}

/** Громкость: нож, огонь срывается с лезвия от гарды до уровня. */
internal fun DrawScope.knifeVolume2(level: Float) {
    val knife = Gun2Art.knife ?: return
    val w = size.width
    val guard = size.height * .76f
    val len = (guard - size.height * .02f) * level
    drawImage(
        knife,
        dstOffset = IntOffset((-w * .25f).toInt(), 0),
        dstSize = IntSize((w * 1.5f).toInt(), size.height.toInt())
    )
    if (len > 8f * density) {
        val image = knifeFire.frame(seconds() * .9f) { u -> 1f - .6f * u }
        withTransform({
            translate(w * .32f, guard)
            rotate(-90f, Offset.Zero)
        }) {
            drawImage(
                image,
                dstOffset = IntOffset(0, (-w * .9f).toInt()),
                dstSize = IntSize(len.toInt(), (w * 1.25f).toInt()),
                alpha = .92f
            )
        }
    }
    spark(w / 2f, guard - len, 7f * density)
}
