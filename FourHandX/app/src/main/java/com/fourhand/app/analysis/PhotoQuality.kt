package com.fourhand.app.analysis

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Проверка пригодности фотографии до анализа. Пороги эмпирические, откалиброваны на синтетических снимках. */
object PhotoQuality {

    class Report(val issues: List<Issue>, val sharpness: Float, val contrast: Float, val inkFraction: Float)

    fun assess(g: Gray, inkFraction: Float): Report {
        val issues = ArrayList<Issue>()
        val side = min(g.w, g.h)
        if (side < 500) issues.add(Issue(1, "Низкое разрешение снимка (${g.w}×${g.h}): мелкие детали могут быть потеряны. Снимайте ближе или в большем разрешении."))

        // чернил обычно 1–5 % площади, поэтому «тёмный» уровень берём у самого края гистограммы
        val p5 = Imaging.percentile(g, 0.003f); val p50 = Imaging.percentile(g, 0.5f); val p95 = Imaging.percentile(g, 0.95f)
        val contrast = p95 - p5
        if (p50 < 60f) issues.add(Issue(2, "Снимок слишком тёмный. Включите свет, не загораживайте лист и переснимите."))
        else if (p5 > 200f && p50 > 235f) issues.add(Issue(2, "Снимок пересвечен: чернила почти не видны. Уберите блик или вспышку и переснимите."))
        else if (contrast < 40f) issues.add(Issue(2, "Слишком низкий контраст между письмом и бумагой. Используйте более тёмную ручку или больше света."))

        // неравномерность освещения
        val bg = Imaging.background(Imaging.limitSide(g, 400))
        val b5 = Imaging.percentile(bg, 0.05f); val b95 = Imaging.percentile(bg, 0.95f)
        if (b95 > 1f && (b95 - b5) / b95 > 0.45f) {
            issues.add(Issue(1, "Освещение очень неравномерное (тени или блики). Анализ учтёт это, но результат менее надёжен."))
        }

        // резкость: 99,7-й процентиль (у крупной одиночной буквы границ мало) градиента относительно контраста
        val s = Imaging.limitSide(g, 1000)
        val hist = IntArray(512)
        var cnt = 0
        for (y in 1 until s.h - 1) for (x in 1 until s.w - 1) {
            val gx = s.d[y * s.w + x + 1] - s.d[y * s.w + x - 1]
            val gy = s.d[(y + 1) * s.w + x] - s.d[(y - 1) * s.w + x]
            val m = max(abs(gx), abs(gy))
            hist[min(511, m.toInt())]++; cnt++
        }
        var acc = 0; var p99 = 0
        val target = (cnt * 0.997).toInt()
        for (i in 0 until 512) { acc += hist[i]; if (acc >= target) { p99 = i; break } }
        val sharp = if (contrast > 1f) p99 / contrast else 0f
        if (contrast >= 40f && sharp < SHARP_BLOCK) issues.add(Issue(2, "Снимок размыт (дрожание или нет фокуса). Протрите объектив, дайте камере сфокусироваться и переснимите."))
        else if (contrast >= 40f && sharp < SHARP_WARN) issues.add(Issue(1, "Снимок слегка размыт: тонкие линии могут измеряться неточно."))

        if (inkFraction < 0.0015f) issues.add(Issue(2, "Не удалось найти письмо на снимке. Проверьте, что в кадре виден написанный текст, и выделите область письма."))
        else if (inkFraction > 0.30f) issues.add(Issue(2, "Слишком много тёмных пикселей: вероятно, в кадр попал фон или снимок слишком тёмный. Обрежьте снимок по краям листа."))

        return Report(issues, sharp, contrast, inkFraction)
    }

    const val SHARP_BLOCK = 0.12f
    const val SHARP_WARN = 0.25f
}
