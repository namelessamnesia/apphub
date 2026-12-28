package app.nocturne.ambience

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Названия синтезируемых звуков (id → подпись). Файлов не нужно: звук рассчитывается на лету, без повторов. */
object SynthKinds {
    /** Имитации. */
    val sounds = listOf(
        "tape" to "Магнитофон",
        "cassette" to "Кассета",
        "vinyl" to "Винил",
        "fire" to "Костёр",
        "fireplace" to "Камин",
    )

    /** Шумы природы и цветные шумы. */
    val noises = listOf(
        "room" to "Тихий зал",
        "window" to "Дождь за стеклом",
        "leaves" to "Шелест листвы",
        "rain" to "Дождь",
        "wind" to "Ветер",
        "ocean" to "Море",
        "white" to "Белый шум",
        "pink" to "Розовый шум",
        "brown" to "Коричневый шум",
    )

    /** Частоты: бинауральные ритмы (нужны наушники) и чистые тона. */
    val tones = listOf(
        "bin_delta" to "Дельта 2 Гц",
        "bin_theta" to "Тета 6 Гц",
        "bin_alpha" to "Альфа 10 Гц",
        "bin_beta" to "Бета 20 Гц",
        "bin_gamma" to "Гамма 40 Гц",
        "hz432" to "432 Гц",
        "hz528" to "528 Гц",
    )

    val all = sounds + noises + tones
    val ids: Set<String> = all.map { it.first }.toSet()
    fun title(id: String): String = all.firstOrNull { it.first == id }?.second ?: id
}

/**
 * Генератор «шумов-имитаций». Чистый Kotlin, без Android: пишет стерео-кадры (L, R) в диапазоне -1..1.
 * Слои: шипение, низкий гул/рёв, гул мотора с «плаванием» скорости, случайные потрескивания (щелчки).
 */
class SoundGen(kind: String, private val sr: Int = 44100) {
    private class Layer(rate: Float, val amp: Float, decaySec: Float, sr: Int) {
        val prob = rate / sr
        val decay = exp(-1f / (decaySec * sr)).toFloat()
        var eL = 0f
        var eR = 0f
    }

    private class Recipe(
        val hissFc: Float, val hiss: Float,
        val roarFc: Float, val roar: Float, val roarMod: Boolean,
        val humHz: Float, val hum: Float, val wowHz: Float, val wowDepth: Float,
        val layers: List<Triple<Float, Float, Float>>, // частота событий в секунду, громкость, затухание (с)
        val modSec: Float = 0.4f, // как быстро «гуляет» громкость рёва (секунды)
        val swellHz: Float = 0f, // медленная волна громкости (прибой), 0 — нет
    )

    private val r: Recipe = when (kind) {
        // катушечный магнитофон: мотор, шипение ленты, редкие щелчки
        "tape" -> Recipe(2500f, 0.030f, 140f, 0.09f, false, 50f, 0.04f, 0.55f, 0.004f,
            listOf(Triple(0.7f, 0.10f, 0.004f), Triple(3f, 0.025f, 0.0015f)))
        // кассета: более яркое шипение, тихий моторчик
        "cassette" -> Recipe(4200f, 0.045f, 220f, 0.05f, false, 130f, 0.012f, 1.3f, 0.002f,
            listOf(Triple(0.35f, 0.07f, 0.004f)))
        // винил: шорох иглы, частые мелкие трески, редкие крупные щелчки
        "vinyl" -> Recipe(1800f, 0.022f, 70f, 0.05f, false, 0f, 0f, 0f, 0f,
            listOf(Triple(16f, 0.10f, 0.0012f), Triple(0.7f, 0.34f, 0.0025f), Triple(3f, 0.05f, 0.0008f)))
        // костёр: рёв пламени и резкие стреляющие трески
        "fire" -> Recipe(5000f, 0.006f, 520f, 0.15f, true, 0f, 0f, 0f, 0f,
            listOf(Triple(22f, 0.22f, 0.0016f), Triple(2.8f, 0.55f, 0.0045f), Triple(60f, 0.05f, 0.0007f)))
        // Reading beds: avoid strong consonant-band hiss and sudden transients.
        "room" -> Recipe(900f, .001f, 155f, .049f, true, 0f, 0f, 0f, 0f, emptyList(), modSec=25f)
        "window" -> Recipe(1050f,.005f, 480f,.060f,true,0f,0f,0f,0f,
            listOf(Triple(22f,.013f,.012f),Triple(2f,.019f,.019f)),modSec=12f)
        "leaves" -> Recipe(1400f,.006f,740f,.045f,true,0f,0f,0f,0f,
            listOf(Triple(8f,.014f,.028f)),modSec=5.8f)
        // дождь: ровный высокочастотный шум и мелкие капли
        "rain" -> Recipe(900f, 0.085f, 3200f, 0.05f, true, 0f, 0f, 0f, 0f,
            listOf(Triple(140f, 0.07f, 0.0006f), Triple(18f, 0.10f, 0.0012f)), modSec = 1.5f)
        // ветер: низкий шум с порывами
        "wind" -> Recipe(1500f, 0.01f, 380f, 0.15f, true, 0f, 0f, 0f, 0f, emptyList(), modSec = 2.8f)
        // море: шум прибоя с неравномерными волнами
        "ocean" -> Recipe(1200f, 0.013f, 450f, 0.105f, true, 0f, 0f, 0f, 0f, emptyList(), modSec = 1.8f, swellHz = 0.11f)
        // камин: тише и мягче
        else -> Recipe(5000f, 0.004f, 330f, 0.11f, true, 0f, 0f, 0f, 0f,
            listOf(Triple(9f, 0.18f, 0.002f), Triple(1.1f, 0.45f, 0.0055f), Triple(30f, 0.04f, 0.0008f)))
    }

    private val mode: Int = when {
        kind == "white" -> 1
        kind == "pink" -> 2
        kind == "brown" -> 3
        kind.startsWith("bin_") -> 4
        kind.startsWith("hz") -> 5
        else -> 0
    }

    // несущая и разница частот для бинауральных ритмов (левое и правое ухо слышат разные тона)
    private val toneBase: Double = when (kind) {
        "hz432" -> 432.0
        "hz528" -> 528.0
        else -> 170.0
    }
    private val toneBeat: Double = when (kind) {
        "bin_delta" -> 2.0
        "bin_theta" -> 6.0
        "bin_alpha" -> 10.0
        "bin_beta" -> 20.0
        "bin_gamma" -> 40.0
        else -> 0.0
    }
    private var phL = 0.0
    private var phR = 0.0
    private var swellPhase = 0.0
    private var swellRate = r.swellHz
    private var swellDepth = .55f
    private var pL0 = 0f; private var pL1 = 0f; private var pL2 = 0f
    private var pR0 = 0f; private var pR1 = 0f; private var pR2 = 0f
    private var brL = 0f; private var brR = 0f

    private fun pink(w: Float, ch: Int): Float {
        // экономичный фильтр Пола Келлета (−3 дБ на октаву)
        return if (ch == 0) {
            pL0 = 0.99765f * pL0 + w * 0.0990460f
            pL1 = 0.96300f * pL1 + w * 0.2965164f
            pL2 = 0.57000f * pL2 + w * 1.0526913f
            (pL0 + pL1 + pL2 + w * 0.1848f) * 0.11f
        } else {
            pR0 = 0.99765f * pR0 + w * 0.0990460f
            pR1 = 0.96300f * pR1 + w * 0.2965164f
            pR2 = 0.57000f * pR2 + w * 1.0526913f
            (pR0 + pR1 + pR2 + w * 0.1848f) * 0.11f
        }
    }

    private fun fillSpecial(out: FloatArray, frames: Int) {
        val twoPi = 2.0 * PI
        for (i in 0 until frames) {
            var l: Float
            var rr: Float
            when (mode) {
                1 -> { l = rnd() * .095f; rr = rnd() * .095f }
                2 -> { l = pink(rnd(), 0) * .45f; rr = pink(rnd(), 1) * .45f }
                3 -> {
                    brL = (brL + rnd() * 0.02f) * 0.998f
                    brR = (brR + rnd() * 0.02f) * 0.998f
                    l = brL * .52f; rr = brR * .52f
                }
                else -> { // 4, 5: тоны с очень тихой подложкой из розового шума, чтобы не утомляли
                    phL += twoPi * toneBase / sr
                    phR += twoPi * (toneBase + toneBeat) / sr
                    if (phL > twoPi) phL -= twoPi
                    if (phR > twoPi) phR -= twoPi
                    val bedL = pink(rnd(), 0) * .22f
                    val bedR = pink(rnd(), 1) * .22f
                    l = sin(phL).toFloat() * .036f + bedL
                    rr = sin(phR).toFloat() * .036f + bedR
                }
            }
            out[2 * i] = lim(l)
            out[2 * i + 1] = lim(rr)
        }
    }

    private val layers = r.layers.map { Layer(it.first, it.second, it.third, sr) }

    private var rng = (System.nanoTime().toInt() or 1)
    private fun rnd(): Float { // xorshift32 → [-1; 1)
        var x = rng
        x = x xor (x shl 13); x = x xor (x ushr 17); x = x xor (x shl 5)
        rng = x
        return (x and 0x7fffffff) / 1073741824f - 1f
    }
    private fun rnd01(): Float = (rnd() + 1f) * 0.5f

    private fun lpCoef(fc: Float): Float = 1f - exp(-2.0 * PI * fc / sr).toFloat()

    private val aRoar = lpCoef(r.roarFc)
    private val aHiss = lpCoef(r.hissFc)
    // нормировка: после фильтра шум имеет заметно меньшую мощность — возвращаем её к единице
    private val roarNorm = 1f / (0.577f * sqrt(aRoar / (2f - aRoar)))

    private var roarL = 0f; private var roarR = 0f
    private var hissLpL = 0f; private var hissLpR = 0f
    private var mod = 1f; private var modTarget = 1f; private var modCount = 0
    private val modK = 1f / (maxOf(0.25f, r.modSec * 0.5f) * sr)
    private var humPhase = 0.0
    private var wowPhase = 0.0

    private fun lim(x: Float): Float = x / (1f + 0.8f * abs(x))

    /** Заполняет out кадрами (L, R, L, R, …). */
    fun fill(out: FloatArray, frames: Int) {
        if (mode != 0) { fillSpecial(out, frames); return }
        val twoPi = 2.0 * PI
        for (i in 0 until frames) {
            if (--modCount <= 0) {
                modCount = (sr * (r.modSec * (0.4f + rnd01()))).toInt().coerceAtLeast(1)
                modTarget = 0.55f + 0.9f * rnd01()
            }
            mod += (modTarget - mod) * modK
            var m = if (r.roarMod) mod else 1f
            if (r.swellHz > 0f) {
                swellPhase += twoPi * swellRate / sr
                if (swellPhase > twoPi) {
                    swellPhase -= twoPi
                    swellRate = r.swellHz * (.52f + .91f * rnd01())
                    swellDepth = .28f + .46f * rnd01()
                }
                m *= 1f - swellDepth * (.5f - .5f * kotlin.math.cos(swellPhase).toFloat())
            }

            roarL += aRoar * (rnd() - roarL)
            roarR += aRoar * (rnd() - roarR)
            var l = roarL * roarNorm * r.roar * m
            var rr = roarR * roarNorm * r.roar * m

            val hl = rnd(); val hr = rnd()
            hissLpL += aHiss * (hl - hissLpL)
            hissLpR += aHiss * (hr - hissLpR)
            l += (hl - hissLpL) * r.hiss * 1.7f
            rr += (hr - hissLpR) * r.hiss * 1.7f

            if (r.hum > 0f) {
                wowPhase += twoPi * r.wowHz / sr
                val f = r.humHz * (1.0 + r.wowDepth * sin(wowPhase))
                humPhase += twoPi * f / sr
                if (humPhase > twoPi) humPhase -= twoPi
                val h = (sin(humPhase) + 0.5 * sin(2 * humPhase) + 0.25 * sin(3 * humPhase)).toFloat() * r.hum
                l += h; rr += h
            }

            for (ly in layers) {
                if (rnd01() < ly.prob) {
                    val q = rnd01()
                    val a = ly.amp * (0.25f + 0.75f * q * q)
                    val g = rnd01()
                    ly.eL += a * (1f - 0.6f * g)
                    ly.eR += a * (0.4f + 0.6f * g)
                }
                ly.eL *= ly.decay
                ly.eR *= ly.decay
                l += ly.eL * rnd()
                rr += ly.eR * rnd()
            }
            out[2 * i] = lim(l)
            out[2 * i + 1] = lim(rr)
        }
    }
}
