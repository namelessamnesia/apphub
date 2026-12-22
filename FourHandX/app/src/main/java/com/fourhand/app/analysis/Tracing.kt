package com.fourhand.app.analysis

import kotlin.math.*

/** Coordinates are independent of device resolution, on a 180 × 180 square. */
data class TraceResult(val coverage: Int, val precision: Int, val backwards: Int?, val count: Int, val expected: Int) {
    val advice: String get() = when {
        count < expected -> "Не хватает штрихов. Начинайте каждую часть с отмеченной точки."
        count > expected -> "Проверьте лишние отрывы. Попробуйте соединить участки одного штриха."
        backwards != null -> "Проверьте направление штриха №$backwards. Начинайте с точки на образце."
        coverage < 75 -> "Часть образца осталась открытой. Посмотрите на повороты и окончания."
        precision < 75 -> "Линия часто выходит за контур. Замедлитесь на поворотах."
        else -> "Контур близок к образцу. Спрячьте подсказку и повторите по памяти."
    }
}

fun Glyph.traceTemplate(slant: Int): List<List<Pt>> {
    val tilt = tan(Math.toRadians(slant.coerceIn(0, 30).toDouble())).toFloat()
    val lines = polylines(1.5f).map { line -> line.map { Pt(it.x + (100 - it.y) * tilt, it.y) } }
    val points = lines.flatten()
    val left = points.minOf { it.x }; val top = points.minOf { it.y }
    val w = points.maxOf { it.x } - left; val h = points.maxOf { it.y } - top
    val scale = 132f / maxOf(w, h, 1f)
    return lines.map { line -> line.map { Pt(90 + (it.x - left - w / 2) * scale, 90 + (it.y - top - h / 2) * scale) } }
}

private fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

// Resample by distance, so a pause or a fast stylus swipe cannot skew a percentage.
private fun uniform(line: List<Pt>): List<Pt> {
    if (line.size < 2) return line
    val lengths = line.zipWithNext { a,b -> dist(a,b) }
    val total = lengths.sum()
    if (total < .05f) return line.take(1)
    val count = ceil(total / 1.5f).toInt().coerceIn(1, 380)
    var j = 0
    var base = 0f
    return (0..count).map { i ->
        val at = total * i / count
        while (j < lengths.lastIndex && base + lengths[j] < at) { base += lengths[j]; j++ }
        val t = ((at - base) / max(lengths[j], .001f)).coerceIn(0f, 1f)
        val a = line[j]; val b = line[j + 1]
        Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    }
}

fun traceResult(target: List<List<Pt>>, ink: List<List<Pt>>, difficulty: Int): TraceResult? {
    val reference = target.filter { it.isNotEmpty() }.map(::uniform)
    val actual = ink.filter { it.isNotEmpty() }.map(::uniform)
    if (reference.isEmpty() || actual.isEmpty()) return null
    val radius = listOf(11f, 8f, 5f)[difficulty.coerceIn(0, 2)]
    fun near(a: Pt, b: Pt) = (a.x-b.x).pow(2) + (a.y-b.y).pow(2) <= radius*radius
    fun matches(a: List<Pt>, b: List<Pt>): Int =
        (100.0 * a.count { p -> b.any { near(it, p) } } / a.size).roundToInt()
    val template = reference.flatten()
    val drawn = actual.flatten()
    val reversed = reference.zip(actual).indexOfFirst { (a, b) ->
        val samples = 12
        fun cost(reverse: Boolean) = (0..samples).sumOf { i ->
            val j = if (reverse) samples - i else i
            dist(a[i*a.lastIndex/samples], b[j*b.lastIndex/samples]).toDouble()
        }
        cost(true) + samples * 4 < cost(false)
    }
    return TraceResult(matches(template, drawn), matches(drawn, template), reversed.takeIf { it >= 0 }?.plus(1),
        actual.size, reference.size)
}
