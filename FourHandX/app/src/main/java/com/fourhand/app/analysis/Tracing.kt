package com.fourhand.app.analysis

import kotlin.math.*

data class TraceResult(
    val coverage: Int, val precision: Int, val backwards: Int?, val count: Int, val expected: Int,
    val missing: Int?, val order: Boolean, val offset: Int, val scale: Int, val memory: Boolean,
    val gaps: List<Pt>, val outside: List<Pt>, val focus: Int, val template: List<List<Pt>>,
    val personal: Boolean, val aspect: Int,
) {
    val issue: String get() = when {
        missing != null || count < expected -> "part"
        coverage < 75 || precision < 75 || scale < 25 -> "form"
        !personal && count > expected -> "lift"
        !personal && backwards != null -> "direction"
        !personal && order -> "order"
        else -> ""
    }
    fun advice(letter: Char): String {
        val n = missing ?: focus
        val detail = when {
            n > 1 && letter.lowercaseChar() == 'ё' -> "точку над «$letter»"
            n > 1 && letter.lowercaseChar() == 'й' -> "верхнюю дужку"
            n == expected && letter == 'А' -> "перекладину"
            else -> "штрих №$n"
        }
        return when (issue) {
            "part" -> "Проверьте $detail. Сначала напишите его отдельно, затем всю букву."
            "form" -> if (scale < 25) "Слишком мелко для проверки. Напишите крупнее."
                else "Повторите $detail медленнее. Проверьте начало и повороты."
            "lift" -> "Лишний отрыв. Соедините части одного движения."
            "direction" -> "Сверьте направление штриха №$backwards с анимацией."
            "order" -> "Порядок отличается от прописи. Начните со штриха №$focus."
            else -> when {
                memory && offset > 12 -> "Форма узнаваема. В следующей попытке приблизьте букву к центру."
                memory && scale !in 75..115 -> "Форма узнаваема. Сравните размер с образцом."
                memory -> "Получилось без контура. Проверьте букву в новом слове."
                else -> "Попробуйте написать по памяти без контура."
            }
        }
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


private class Bounds(lines: List<List<Pt>>) {
    private val all = lines.flatten()
    private val width = all.maxOf { it.x }-all.minOf { it.x }
    private val height = all.maxOf { it.y }-all.minOf { it.y }
    val size = max(width,height).coerceAtLeast(1f)
    val x = all.minOf { it.x } + width/2
    val y = all.minOf { it.y } + height/2
    val ratio = width.coerceAtLeast(1f)/height.coerceAtLeast(1f)
}

/** Match whole strokes one-to-one before testing direction. Do not let a
 * long stroke hide a missing dot or consume the same dot twice. */
fun traceResult(target: List<List<Pt>>, ink: List<List<Pt>>, difficulty: Int,
                memory: Boolean = false, personal: Boolean = false): TraceResult? {
    val ref = target.filter { it.isNotEmpty() }.map(::uniform)
    val raw = ink.filter { it.isNotEmpty() }.map(::uniform)
    if (ref.isEmpty() || raw.isEmpty()) return null
    val a = Bounds(ref); val b = Bounds(raw)
    val scale = b.size/a.size
    val fit = if (memory && scale >= .25f) scale else 1f
    fun aligned(p: Pt) = if (memory) Pt(a.x+(p.x-b.x)/fit,a.y+(p.y-b.y)/fit) else p
    fun display(p: Pt) = if (memory) Pt(b.x+(p.x-a.x)*fit,b.y+(p.y-a.y)*fit) else p
    val actual = raw.map { it.map(::aligned) }
    val radius = listOf(11f,8f,5f)[difficulty.coerceIn(0,2)]
    val tol = radius*radius
    fun near(p: Pt, line: List<Pt>) = line.any {
        val dx = it.x-p.x; val dy = it.y-p.y
        dx*dx+dy*dy <= tol
    }
    fun percent(hit: Int, n: Int) = (100.0*hit/n).roundToInt()
    val flat = actual.flatten()
    val tpl = ref.flatten()
    val gaps = tpl.filterNot { near(it,flat) }
    val outside = flat.filterNot { near(it,tpl) }
    val coverage = percent(tpl.size-gaps.size,tpl.size)
    val precision = percent(flat.size-outside.size,flat.size)
    data class Match(val i: Int, val j: Int, val hit: Int, val quality: Int)
    val candidates = ref.flatMapIndexed { i, r ->
        actual.mapIndexed { j, line ->
            val hit = percent(r.count { near(it,line) },r.size)
            val tight = percent(line.count { near(it,r) },line.size)
            Match(i,j,hit,hit+tight)
        }
    }
    val pairs = arrayOfNulls<Match>(ref.size)
    val used = BooleanArray(actual.size)
    for (m in candidates.sortedByDescending { it.quality }) {
        if (!used[m.j] && pairs[m.i] == null && m.hit >= 35) {
            used[m.j] = true
            pairs[m.i] = m
        }
    }
    val missing = ref.indices.firstOrNull { i ->
        val hit = pairs[i]?.hit ?: 0
        hit < 55 && (ref.size > 1 && raw.size < ref.size ||
            ref[i].count { near(it,flat) }*100 < 55*ref[i].size ||
            ref[i].size <= 10 && hit == 0)
    }
    val order = if (pairs.all { it != null } && raw.size == ref.size)
        pairs.indexOfFirst { it!!.i != it.j }.takeIf { it >= 0 } else null
    val backwards = pairs.filterNotNull().firstOrNull { m ->
        val r = ref[m.i]; val s = actual[m.j]
        fun cost(reverse: Boolean) = (0..12).sumOf { k ->
            val t = if (reverse) 12-k else k
            dist(r[k*r.lastIndex/12],s[t*s.lastIndex/12]).toDouble()
        }
        cost(true)+48 < cost(false)
    }?.i
    val worst = ref.indices.minBy { pairs[it]?.hit ?: 0 }
    return TraceResult(coverage,precision,backwards?.plus(1),raw.size,ref.size,missing?.plus(1),
        order != null,hypot(a.x-b.x,a.y-b.y).roundToInt(),(100*scale).roundToInt(),memory,
        gaps.map(::display),outside.map(::display),(missing ?: backwards ?: order ?: worst)+1,
        ref.map { it.map(::display) }, personal, (100*b.ratio/a.ratio).roundToInt())
}

data class PenEvent(val point: Pt, val ms: Long, val pressure: Float? = null)

fun motionAdvice(lines: List<List<PenEvent>>, pen: Int): String {
    var rests = 0
    var jumps = 0
    var total = 0L
    var distance = 0f
    val up = mutableListOf<Float>()
    val down = mutableListOf<Float>()
    for (line in lines) {
        var last = 0f
        for ((a,b) in line.zipWithNext()) {
            val t = b.ms-a.ms
            if (t < 1) continue
            val d = dist(a.point,b.point)
            distance += d; total += t
            val v = d/t
            if (t > 300) rests++
            if (t in 8..80 && last > .015f && v > max(.35f, last*4)) jumps++
            last = if (t > 80) 0f else v
            val dy = b.point.y-a.point.y
            if (b.pressure != null && abs(dy) > .5f) (if (dy > 0) down else up).add(b.pressure)
        }
    }
    if (total < 100 || distance < 10) return ""
    val pressure = if (up.size >= 5 && down.size >= 5 && (up+down).distinct().size >= 4)
        "Нажим стилуса ↑ %.2f  ↓ %.2f".format(up.average(),down.average()) else ""
    val tip = when (pen) {
        1 -> if (pressure.isBlank()) "Кисть имитирует ширину. На бумаге утолщайте спуск и облегчайте подъём."
            else if (down.average() <= up.average()) "Для кисти попробуйте сильнее нажимать на спуске." else "На спуске нажим сильнее."
        2 -> "Для широкого пера сравните просветы и сохраняйте угол среза 45°."
        else -> if (rests+jumps > 1) "Повторите в ровном темпе. Паузы на поворотах допустимы." else ""
    }
    return listOf("Контакт %.1f с • паузы $rests • ускорения $jumps".format(total/1000.0),pressure,tip)
        .filter { it.isNotBlank() }.joinToString("\n")
}


// Bounded sketch for comparison. No timestamps or stylus readings in the sketch.
fun packInk(lines: List<List<Pt>>): String {
    val total = lines.sumOf { it.size }.coerceAtLeast(1)
    return lines.take(20).filter { it.isNotEmpty() }.joinToString(".") { line ->
        val n = (220*line.size/total).coerceIn(min(2,line.size),line.size)
        buildString {
            for (i in 0 until n) {
                val p = line[i*line.lastIndex/max(1,n-1)]
                for (v in listOf(p.x,p.y)) append(v.roundToInt().coerceIn(0,180).toString(16).padStart(2,'0'))
            }
        }
    }
}

fun unpackInk(s: String): List<List<Pt>> = runCatching {
    if (s.isBlank()) return emptyList()
    require(s.length <= 1200)
    s.split('.').map { token ->
        require(token.isNotEmpty() && token.length%4 == 0)
        token.chunked(4).map {
            val x = it.take(2).toInt(16); val y = it.takeLast(2).toInt(16)
            require(x in 0..180 && y in 0..180)
            Pt(x.toFloat(),y.toFloat())
        }
    }
}.getOrDefault(emptyList())
