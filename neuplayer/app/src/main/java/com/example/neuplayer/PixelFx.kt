package com.example.neuplayer

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

// Темы «Пиксель»: ступенчатые значки с «фото» внутри. Оформлены только кнопки, волна и углы обложки,
// фон, текст и списки остаются обычными. Картинки собирает tools/build_pixel_art.py.

const val PX_SKY = "px_sky"
const val PX_DENIM = "px_denim"
const val PX_GLASS = "px_glass"

fun isPixel() = Look.colors.fx.startsWith("px_")

private fun atlasRes() = when (Look.colors.fx) {
    PORTAL -> R.drawable.px_portal
    PX_DENIM -> R.drawable.px_denim
    PX_GLASS -> R.drawable.px_glass
    else -> R.drawable.px_sky
}

/** Порядок клеток в атласе. */
private val PX_CELLS = listOf("ArrowBackIosNew", "Shuffle", "SkipPrevious", "PlayArrow", "Pause", "SkipNext",
    "Repeat", "RepeatOne", "Favorite", "FavoriteBorder", "MoreVert")

/** Пиксельный значок темы; false — тема не пиксельная или такого значка в наборе нет. */
@Composable
fun pixelIcon(icon: ImageVector, size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f): Boolean {
    if (isAnsi()) return ansiIcon(icon, size, modifier, alpha)
    if (!isPixel() && !isPortal()) return false
    val i = PX_CELLS.indexOf(icon.name.substringAfterLast('.'))
    if (i < 0) return false
    val img = ImageBitmap.imageResource(atlasRes())
    Canvas(modifier.size(size)) {
        val d = (this.size.width * 1.15f).roundToInt()
        val o = ((this.size.width - d) / 2).roundToInt()
        drawImage(img, IntOffset(i * 192, 0), IntSize(192, 192), IntOffset(o, o), IntSize(d, d),
            alpha = alpha, filterQuality = FilterQuality.High)
    }
    return true
}

/** Многоугольник со слегка скруглёнными вершинами. */
private fun roundedPoly(points: List<Offset>, r: Float): Path {
    val p = points.filterIndexed { i, v -> (v - points[(i + points.size - 1) % points.size]).getDistance() > 0.5f }
    return Path().apply {
        for (i in p.indices) {
            val v = p[i]
            fun toward(o: Offset): Offset {
                val d = (o - v).getDistance()
                return v + (o - v) * (minOf(r, d / 2f) / d)
            }
            val from = toward(p[(i + p.size - 1) % p.size])
            val to = toward(p[(i + 1) % p.size])
            if (i == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
            quadraticBezierTo(v.x, v.y, to.x, to.y)
        }
        close()
    }
}

/** Прямоугольник со ступенчатыми углами: две ступеньки по [step]. */
class SteppedShape(private val step: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { step.toPx() }
        val w = size.width
        val h = size.height
        val pts = listOf(
            Offset(2 * s, 0f), Offset(w - 2 * s, 0f), Offset(w - 2 * s, s), Offset(w - s, s), Offset(w - s, 2 * s), Offset(w, 2 * s),
            Offset(w, h - 2 * s), Offset(w - s, h - 2 * s), Offset(w - s, h - s), Offset(w - 2 * s, h - s), Offset(w - 2 * s, h),
            Offset(2 * s, h), Offset(2 * s, h - s), Offset(s, h - s), Offset(s, h - 2 * s), Offset(0f, h - 2 * s),
            Offset(0f, 2 * s), Offset(s, 2 * s), Offset(s, s), Offset(2 * s, s)
        )
        return Outline.Generic(roundedPoly(pts, s * 0.35f))
    }
}

/** Полосы заливки для волны (ряд 1 атласа). Загружаются один раз. */
object PixelArt {
    private var app: Context? = null
    private val cache = HashMap<Int, ImageBitmap>()

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun atlas(): ImageBitmap? {
        val ctx = app ?: return null
        val res = if (isPixel()) atlasRes() else R.drawable.px_sky // в атласе «стекла» полосы заливки нет
        return cache.getOrPut(res) {
            BitmapFactory.decodeResource(ctx.resources, res, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap()
        }
    }
}

/** Волна «Пиксель»: ступенчатый силуэт; сыгранное залито «фото», впереди обычный ровный цвет. */
fun DrawScope.pixelWave(amps: FloatArray, est: Float) {
    val img = PixelArt.atlas() ?: return
    val n = 40
    val cw = size.width / n
    val cell = 4.dp.toPx()
    val cy = size.height / 2
    val top = ArrayList<Offset>(n * 2)
    val bottom = ArrayList<Offset>(n * 2)
    for (i in 0 until n) {
        val from = i * amps.size / n
        val to = maxOf(from + 1, (i + 1) * amps.size / n)
        var sum = 0f
        for (k in from until to) sum += amps[k]
        val half = (sum / (to - from) * (cy - 2.dp.toPx()) / cell).roundToInt().coerceIn(1, (cy / cell).toInt()) * cell
        top.add(Offset(i * cw, cy - half)); top.add(Offset((i + 1) * cw, cy - half))
        bottom.add(Offset(i * cw, cy + half)); bottom.add(Offset((i + 1) * cw, cy + half))
    }
    bottom.reverse()
    val x = size.width * est.coerceIn(0f, 1f)
    val srcW = (192 * size.width / size.height).roundToInt().coerceIn(1, 1056)
    clipPath(roundedPoly(top + bottom, 1.5.dp.toPx())) {
        clipRect(right = x) {
            drawImage(img, IntOffset(0, 192), IntSize(srcW, 192), IntOffset.Zero,
                IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
        }
        clipRect(left = x) { drawRect(Look.colors.track) }
    }
}
