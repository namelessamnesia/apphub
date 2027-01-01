package com.example.neuplayer

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// Две темы «Aleph» (Gesaffelstein) по присланным картинкам (tools/build_aleph_art.py, исходники в tools/aleph_src):
//  • «Aleph»  — графит: волна платы, поверх неё алеф со схемой (он же ползунок), громкость — луч;
//  • «Aleph · Lamp» — тёплый свет: та же волна платы, луч с простым алефом, лёгкий дым и редкие звёзды, громкость — лампа.
// Картинки не перерисованы: волна заливает силуэт громкости через WaveTex (ключ "aleph"), алеф, луч, лампа и звёзды
// лежат в res/drawable-nodpi как есть (алеф со схемой — с каймой по краю, иначе его чёрный контур не виден на тёмном).

/** Ключи тем: по ним печать обложек и наборы обложек понимают, что это «Aleph». */
internal const val ALEPH_THEME = "aleph"
internal const val ALEPH_LAMP_THEME = "aleph_lamp"

/** Картинки темы: читаются один раз при первом показе. */
object AlephArt {
    private var app: Context? = null
    private val cache = HashMap<Int, ImageBitmap?>()

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    private fun load(id: Int): ImageBitmap? {
        synchronized(cache) {
            if (cache.containsKey(id)) return cache[id]
            val a = app ?: return null
            val bmp = try {
                BitmapFactory.decodeResource(a.resources, id, BitmapFactory.Options().apply { inScaled = false })
            } catch (_: Throwable) {
                null
            }
            val img = bmp?.asImageBitmap()
            cache[id] = img
            return img
        }
    }

    val ic: ImageBitmap? get() = load(R.drawable.aleph_ic)       // алеф со схемой, 370×440
    val ray: ImageBitmap? get() = load(R.drawable.aleph_ray)     // луч, остриё сверху, свечение у основания
    val lamp: ImageBitmap? get() = load(R.drawable.aleph_lamp)   // лампа тремя частями: узел, трубки, узел
    val stars: ImageBitmap? get() = load(R.drawable.aleph_stars) // восемь звёзд 64×64 в ряд
    val smoke: ImageBitmap? get() = load(R.drawable.aleph_smoke) // четыре клуба дыма 256×256 в ряд
}

/** Высоты частей листа лампы, пиксели (лист 200 px в ширину). */
private const val LAMP_TOP = 159
private const val LAMP_MID = 38
private const val LAMP_BOT = 159

private fun Colorway.ex(i: Int): Color = echo[i.coerceIn(0, echo.size - 1)]

private fun hz(a: Int, b: Int): Float {
    var x = a * 374761393 + b * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

private fun DrawScope.sprite(
    img: ImageBitmap, sx: Int, sy: Int, sw: Int, sh: Int,
    x: Float, y: Float, w: Float, h: Float,
    alpha: Float = 1f, tint: Color? = null, add: Boolean = false
) {
    if (w < 1f || h < 1f) return
    drawImage(
        image = img,
        srcOffset = IntOffset(sx, sy), srcSize = IntSize(sw, sh),
        dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
        alpha = alpha,
        colorFilter = if (tint != null) ColorFilter.tint(tint) else null,
        blendMode = if (add) BlendMode.Plus else BlendMode.SrcOver,
        filterQuality = FilterQuality.Medium
    )
}

/** Простой алеф с присланной картинки (контур снят с неё): высота 1, ширина 0.806, центр в нуле, y вниз. */
private val alephPts = floatArrayOf(
        -0.3941f, 0.4881f, -0.3651f, 0.4709f, -0.3537f, 0.4612f, -0.3426f, 0.4484f,
        -0.3346f, 0.4353f, -0.3287f, 0.421f, -0.324f, 0.388f, -0.3269f, 0.3496f,
        -0.3354f, 0.3049f, -0.3452f, 0.2642f, -0.3771f, 0.1603f, -0.3815f, 0.1417f,
        -0.3844f, 0.1218f, -0.3847f, 0.1035f, -0.3798f, 0.0651f, -0.3653f, 0.0181f,
        -0.3548f, -0.0044f, -0.3416f, -0.027f, -0.3278f, -0.0462f, -0.3079f, -0.0694f,
        -0.2737f, -0.1021f, -0.324f, -0.1453f, -0.3506f, -0.1756f, -0.3707f, -0.206f,
        -0.39f, -0.25f, -0.4006f, -0.2926f, -0.4026f, -0.3108f, -0.4027f, -0.3361f,
        -0.401f, -0.3544f, -0.3954f, -0.3791f, -0.3874f, -0.4014f, -0.3791f, -0.4188f,
        -0.3615f, -0.4462f, -0.3486f, -0.4608f, -0.3347f, -0.4735f, -0.3048f, -0.4914f,
        -0.2836f, -0.4985f, -0.2731f, -0.4995f, -0.2817f, -0.4876f, -0.2875f, -0.4713f,
        -0.2894f, -0.4537f, -0.2877f, -0.433f, -0.2818f, -0.4106f, -0.2735f, -0.3904f,
        -0.2608f, -0.3682f, -0.2459f, -0.3474f, -0.2043f, -0.3007f, -0.129f, -0.2301f,
        -0.0248f, -0.1398f, 0.0321f, -0.0948f, 0.0582f, -0.0766f, 0.1743f, -0.2094f,
        0.0963f, -0.26f, 0.0755f, -0.2777f, 0.0623f, -0.2929f, 0.0495f, -0.3142f,
        0.0435f, -0.332f, 0.0415f, -0.3554f, 0.0449f, -0.3803f, 0.0508f, -0.3983f,
        0.0602f, -0.4182f, 0.0741f, -0.4393f, 0.0897f, -0.4576f, 0.1061f, -0.4724f,
        0.1218f, -0.4833f, 0.1418f, -0.4936f, 0.158f, -0.4989f, 0.153f, -0.4731f,
        0.1535f, -0.4529f, 0.1592f, -0.4312f, 0.17f, -0.4099f, 0.1863f, -0.3894f,
        0.2122f, -0.3658f, 0.2408f, -0.3448f, 0.3222f, -0.2921f, 0.3554f, -0.2639f,
        0.3712f, -0.2439f, 0.3838f, -0.2179f, 0.3897f, -0.1872f, 0.3886f, -0.1596f,
        0.3842f, -0.1402f, 0.3783f, -0.1249f, 0.3658f, -0.1026f, 0.3519f, -0.0843f,
        0.3178f, -0.0515f, 0.2962f, -0.0354f, 0.2648f, -0.0165f, 0.2631f, -0.0175f,
        0.2702f, -0.0431f, 0.2725f, -0.0691f, 0.2706f, -0.0909f, 0.2645f, -0.1133f,
        0.2559f, -0.1313f, 0.2444f, -0.1482f, 0.2188f, -0.175f, 0.2f, -0.1907f,
        0.1972f, -0.1895f, 0.0971f, -0.0739f, 0.0845f, -0.0576f, 0.1728f, 0.0069f,
        0.2618f, 0.0794f, 0.3059f, 0.1207f, 0.3304f, 0.1467f, 0.3512f, 0.1736f,
        0.3654f, 0.1961f, 0.3799f, 0.2238f, 0.3934f, 0.2608f, 0.4005f, 0.2941f,
        0.4027f, 0.3165f, 0.4027f, 0.342f, 0.398f, 0.3785f, 0.3889f, 0.4097f,
        0.378f, 0.4338f, 0.367f, 0.4513f, 0.3525f, 0.4689f, 0.3343f, 0.4864f,
        0.3167f, 0.4987f, 0.3166f, 0.4551f, 0.3134f, 0.4354f, 0.3069f, 0.4107f,
        0.3011f, 0.3972f, 0.2919f, 0.3816f, 0.2621f, 0.3462f, 0.2046f, 0.2926f,
        0.064f, 0.1763f, -0.0968f, 0.0369f, -0.2054f, -0.0519f, -0.251f, -0.0861f,
        -0.266f, -0.0753f, -0.2822f, -0.0594f, -0.2952f, -0.0421f, -0.304f, -0.0252f,
        -0.3096f, -0.0078f, -0.312f, 0.0108f, -0.3107f, 0.0333f, -0.3065f, 0.0511f,
        -0.2962f, 0.0738f, -0.2794f, 0.0983f, -0.1748f, 0.2067f, -0.151f, 0.2352f,
        -0.1294f, 0.2668f, -0.1084f, 0.3055f, -0.0965f, 0.3376f, -0.0913f, 0.3691f,
        -0.0936f, 0.3944f, -0.099f, 0.4102f, -0.1053f, 0.4222f, -0.1138f, 0.434f,
        -0.1251f, 0.4456f, -0.1528f, 0.4647f, -0.1844f, 0.4781f, -0.2174f, 0.4854f,
        -0.2456f, 0.4883f
)

private val alephPath: Path by lazy {
    Path().apply {
        moveTo(alephPts[0], alephPts[1])
        var i = 2
        while (i < alephPts.size) {
            lineTo(alephPts[i], alephPts[i + 1])
            i += 2
        }
        close()
    }
}

/**
 * «Плата»: волна из картинки (силуэт — громкость трека, сыгранное ярче), на месте воспроизведения — алеф со схемой.
 * Общая линия позиции из `WaveSeek` здесь не рисуется: ползунком служит сама буква.
 */
internal fun DrawScope.circuitWave(amps: FloatArray, est: Float, live: Float) {
    drawContext.canvas.nativeCanvas.let { WaveTex.draw(it, "aleph", amps, size.width, size.height, est) }
    val ic = AlephArt.ic ?: return
    val h = size.height
    val hh = h * 0.5f
    val ww = hh * ic.width / ic.height
    val px = size.width * est
    sprite(ic, 0, 0, ic.width, ic.height, px - ww / 2f, (h - hh) / 2f, ww, hh, alpha = 0.9f + 0.1f * live.coerceIn(0f, 1f))
}

/**
 * «Плата с лучом»: та же волна, но ползунок — луч света с простым алефом посередине. Луч подсвечивает дорожки вокруг,
 * от него идёт лёгкий дым и изредка вспыхивают звёзды (спрайты с присланной картинки). Анимация идёт, пока играет трек.
 */
internal fun DrawScope.circuitRayWave(amps: FloatArray, est: Float, live: Float, t: Float, moving: Boolean) {
    drawContext.canvas.nativeCanvas.let { WaveTex.draw(it, "aleph", amps, size.width, size.height, est) }
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val px = w * est
    val c = Look.colors
    val lv = live.coerceIn(0f, 1f)

    // тёплый свет на дорожках вокруг луча
    val gw = 44f * d
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, c.ex(1).copy(alpha = 0.16f + 0.08f * lv), Color.Transparent),
            startX = px - gw, endX = px + gw
        ),
        topLeft = Offset(px - gw, 0f), size = Size(2f * gw, h), blendMode = BlendMode.Plus
    )

    // дым: шесть клубов плывут вдоль полосы, у луча гуще
    val smoke = AlephArt.smoke
    if (smoke != null) {
        val tt = if (moving) t else 0f
        for (j in 0 until 6) {
            val sz = (62f + 50f * hz(j, 4)) * d
            val span = w + 2f * sz
            val x = (((hz(j, 1) * span + tt * (5f + 9f * hz(j, 2)) * d) % span) + span) % span - sz
            val y = cy + (hz(j, 3) - 0.5f) * h * 0.7f
            val near = exp(-(((x - px) / (90f * d)) * ((x - px) / (90f * d))))
            val a = (0.07f + 0.06f * hz(j, 5)) * (0.35f + 0.65f * near)
            sprite(smoke, (j % 4) * 256, 0, 256, 256, x - sz / 2f, y - sz / 2f, sz, sz, alpha = a, tint = c.ex(1))
        }
    }

    // луч сверху и снизу от центра, остриё к краям полосы
    val ray = AlephArt.ray
    if (ray != null) {
        val rh = cy * 0.96f
        val rw = rh * ray.width / ray.height
        val ra = 0.85f + 0.15f * lv
        sprite(ray, 0, 0, ray.width, ray.height, px - rw / 2f, cy - rh, rw, rh, alpha = ra, tint = c.ex(0), add = true)
        withTransform({ scale(1f, -1f, Offset(px, cy)) }) {
            sprite(ray, 0, 0, ray.width, ray.height, px - rw / 2f, cy - rh, rw, rh, alpha = ra, tint = c.ex(0), add = true)
        }
    }

    // звёзды: редкие короткие вспышки, между ними еле тлеют
    val stars = AlephArt.stars
    if (stars != null) {
        val tt = if (moving) t else 0f
        for (j in 0 until 12) {
            val sx = 6f * d + hz(j, 11) * (w - 12f * d)
            val sy = 6f * d + hz(j, 12) * (h - 12f * d)
            val per = 6f + 7f * hz(j, 13)
            val ph = ((tt / per + hz(j, 14)) % 1f)
            val flash = if (ph < 0.1f) sin(PI.toFloat() * ph / 0.1f) else 0f
            val a = (0.2f + 0.08f * sin(tt * 0.9f + j) + 0.7f * flash).coerceIn(0f, 1f)
            val sz = (6f + 8f * hz(j, 15)) * d * (1f + 0.25f * flash)
            sprite(stars, (j % 8) * 64, 0, 64, 64, sx - sz / 2f, sy - sz / 2f, sz, sz, alpha = a, tint = c.ex(0), add = true)
        }
    }

    // сияние и простой алеф на луче
    val ah = h * 0.4f
    val glowR = ah * 1.1f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(c.ex(1).copy(alpha = 0.30f + 0.12f * lv), Color.Transparent),
            center = Offset(px, cy), radius = glowR
        ),
        radius = glowR, center = Offset(px, cy), blendMode = BlendMode.Plus
    )
    withTransform({
        translate(px, cy)
        scale(ah, ah, Offset.Zero)
    }) {
        drawPath(alephPath, c.ink, alpha = 0.94f)
    }
}

/** Громкость «Луч»: луч света от дна; остриё — на уровне громкости, выше него едва заметный призрак луча. */
internal fun DrawScope.alephRayVolume(level: Float) {
    val ray = AlephArt.ray ?: return
    val d = density
    val c = Look.colors
    val h = size.height
    val top = h * (1f - level)
    val bw = 24f * d
    val x = 13f * d - bw / 2f
    sprite(ray, 0, 0, ray.width, ray.height, x, 0f, bw, h, alpha = 0.2f, tint = c.ex(1), add = true)
    if (h - top > 2f) sprite(ray, 0, 0, ray.width, ray.height, x, top, bw, h - top, tint = c.ex(0), add = true)
}

/**
 * Громкость «Лампа»: две трубки между бронзовыми узлами. Ниже уровня трубки горят и светят, выше — стекло едва видно.
 * Узлы сверху и снизу нарисованы целиком, трубки растягиваются на любую высоту.
 */
internal fun DrawScope.alephLampVolume(level: Float) {
    val lamp = AlephArt.lamp ?: return
    val d = density
    val c = Look.colors
    val h = size.height
    val top = h * (1f - level)
    val bw = 24f * d
    val x = 13f * d - bw / 2f
    val k = bw / lamp.width
    val th = LAMP_TOP * k
    val bh = LAMP_BOT * k
    val tubeTop = th
    val tubeBot = h - bh
    val tubeH = tubeBot - tubeTop
    if (tubeH < 4f * d) return
    sprite(lamp, 0, LAMP_TOP, lamp.width, LAMP_MID, x, tubeTop, bw, tubeH, alpha = 0.22f)
    val litTop = max(tubeTop, top)
    if (tubeBot - litTop > 1f) {
        clipRect(top = litTop, bottom = tubeBot) {
            sprite(lamp, 0, LAMP_TOP, lamp.width, LAMP_MID, x, tubeTop, bw, tubeH)
        }
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, c.ex(1).copy(alpha = 0.22f), Color.Transparent),
                startX = x - 6f * d, endX = x + bw + 6f * d
            ),
            topLeft = Offset(x - 6f * d, litTop), size = Size(bw + 12f * d, tubeBot - litTop), blendMode = BlendMode.Plus
        )
    }
    sprite(lamp, 0, 0, lamp.width, LAMP_TOP, x, 0f, bw, th)
    sprite(lamp, 0, lamp.height - LAMP_BOT, lamp.width, LAMP_BOT, x, h - bh, bw, bh)
}
