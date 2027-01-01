package com.example.neuplayer

import kotlin.math.*

/**
 * Поверхность рифлёного колеса громкости: узкий металлический ролик, вид спереди. Только арифметика, без Android.
 *
 * Экранная строка y соответствует углу θ на цилиндре (сверху отрицательный, снизу положительный), а на самом металле
 * это место s = R·θ + [render] `offset`. Насечки и зерно привязаны к s, поэтому прокручиваются вместе с пальцем.
 * Свет привязан к θ и к наклону грани, поэтому блики стоят на месте: комната не вращается.
 *
 * @param w, h     размер видимой части ролика в пикселях
 * @param pitch    шаг насечки по поверхности, пиксели
 * @param grain    зерно металла темы, [GRAIN_W] × [GRAIN_L] значений около нуля: поперёк ролика × по окружности
 */
class WheelSurface(val w: Int, val h: Int, private val pitch: Float, private val grain: FloatArray?) {
    private val radius = (h / 2f) / sin(EDGE)
    private val theta = FloatArray(h * SUB)
    private val arc = FloatArray(h * SUB)   // R·θ
    private val limb = FloatArray(h * SUB)  // затемнение там, где ролик уходит в паз
    private val across = FloatArray(w)      // скругление обода поперёк
    private val chamfer = FloatArray(w)     // фаски на концах насечек
    private val tilt = FloatArray(PROFILE)  // наклон грани внутри одного шага
    private val hollow = FloatArray(PROFILE) // затенение в канавке
    private val env = FloatArray(ENV)       // что отражается под данным углом

    init {
        for (i in theta.indices) {
            val y = (i + 0.5f) / SUB - h / 2f
            theta[i] = asin((y / radius).coerceIn(-1f, 1f))
            arc[i] = radius * theta[i]
            limb[i] = 0.3f + 0.7f * sqrt(cos(theta[i]))
        }
        for (x in 0 until w) {
            val u = (x + 0.5f) / w
            across[x] = 0.36f + 0.64f * sin(PI.toFloat() * u).pow(0.6f)
            val edge = min(u, 1f - u)
            chamfer[x] = if (edge < 0.2f) 1f - edge / 0.2f else 0f
        }
        for (i in 0 until PROFILE) {
            val u = i / PROFILE.toFloat()
            val d = 1f / PROFILE
            val slope = (height(u + d) - height(u - d)) / (2 * d)
            tilt[i] = -atan(slope * 0.24f)
            hollow[i] = 0.3f + 0.7f * height(u)
        }
        for (i in 0 until ENV) {
            val a = i / (ENV - 1f) * 2 * ENV_HALF - ENV_HALF
            fun lamp(at: Float, wide: Float) = exp(-((a - at) / wide) * ((a - at) / wide))
            // окно сверху, мягкий отсвет снизу и общий слабый свет комнаты
            env[i] = 0.10f + 0.78f * lamp(-0.46f, 0.36f) + 0.40f * lamp(0.55f, 0.22f) + 0.46f * max(0f, cos(a + 0.3f)).pow(2)
        }
    }

    /** Выпуклый зуб и узкая канавка: 0 — дно, 1 — вершина. */
    private fun height(at: Float): Float {
        val u = at - floor(at)
        fun step(a: Float, b: Float): Float {
            val t = ((u - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }
        val dome = 0.82f + 0.18f * sin(PI.toFloat() * (u / 0.82f).coerceIn(0f, 1f))
        return step(0f, 0.3f) * (1f - step(0.56f, 0.82f)) * dome
    }

    /** Кадр в [out] (ARGB, w×h). `offset` — насколько провёрнута поверхность, пиксели; при росте насечки уезжают вверх. */
    fun render(offset: Float, out: IntArray) {
        require(out.size >= w * h)
        val row = IntArray(SUB)
        for (y in 0 until h) {
            var light = 0f
            var shine = 0f
            var ridge = 0f
            for (k in 0 until SUB) {
                val i = y * SUB + k
                val s = arc[i] + offset
                var u = s / pitch
                u -= floor(u)
                val p = (u * PROFILE).toInt().coerceIn(0, PROFILE - 1)
                val a = (theta[i] + tilt[p]).coerceIn(-ENV_HALF, ENV_HALF)
                val e = env[((a + ENV_HALF) / (2 * ENV_HALF) * (ENV - 1)).toInt()]
                light += e * hollow[p] * limb[i]
                ridge += hollow[p]
                shine += limb[i]
                row[k] = Math.floorMod(floor(s).toInt(), 2 * GRAIN_L).let { if (it < GRAIN_L) it else 2 * GRAIN_L - 1 - it }
            }
            light /= SUB
            ridge /= SUB
            shine /= SUB
            for (x in 0 until w) {
                var v = light
                if (grain != null) {
                    val gx = x * GRAIN_W / w
                    var g = 0f
                    for (k in 0 until SUB) g += grain[row[k] * GRAIN_W + gx]
                    v *= (1f + g / SUB * 1.3f).coerceIn(0.5f, 1.45f)
                }
                // лёгкий контраст и чуть холодный оттенок серебра
                v = v.coerceIn(0f, 1f)
                v = (v * v * (3 - 2 * v) * 0.55f + v * 0.45f) * across[x]
                // торцы зубьев скруглены: у самого края канавка расширяется, а на углу грани ловится искра
                val c = chamfer[x]
                v *= 1f - c * c * (1f - ridge * ridge) * 0.95f
                v = (v + c * (1f - c) * ridge * ridge * shine * 0.22f).coerceIn(0f, 1f)
                val r = (v * 250).toInt()
                val gr = (v * 251).toInt()
                val b = (v * 255).toInt()
                out[y * w + x] = (0xFF shl 24) or (r shl 16) or (gr shl 8) or b
            }
        }
    }

    companion object {
        const val GRAIN_W = 48
        const val GRAIN_L = 1000
        private const val SUB = 3
        private const val PROFILE = 256
        private const val ENV = 1024
        private const val ENV_HALF = 2f
        private const val EDGE = 1.36f // угол, под которым ролик уходит в паз

        /** Из куска металла (яркости [GRAIN_W] строк по [GRAIN_L] точек) убирает форму прута и оставляет зерно. */
        fun grainFrom(lum: FloatArray): FloatArray {
            val out = FloatArray(GRAIN_W * GRAIN_L)
            for (a in 0 until GRAIN_W) {
                var mean = 0f
                for (l in 0 until GRAIN_L) mean += lum[a * GRAIN_L + l]
                mean /= GRAIN_L
                for (l in 0 until GRAIN_L) out[l * GRAIN_W + a] = lum[a * GRAIN_L + l] - mean
            }
            return out
        }
    }
}
