package com.fourhand.app.analysis

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Геометрический анализ почерка по фотографии. Только локальные вычисления, без сети.
 *
 * Конвейер: выравнивание освещения → бинаризация → компоненты связности → оценка перекоса листа →
 * разбиение на строки (профиль плотности чернил) → метрики, специфичные для типа упражнения.
 * Каждая метрика возвращает оценку 0..100 ИЛИ null с причиной, если данных мало.
 * Оценка отражает регулярность (повторяемость, ровность), а не «красоту» и не разборчивость.
 */
object Analyzer {

    private val DEBUG = System.getProperty("fh.debug") != null
    private val HEIGHT_GOOD = System.getProperty("fh.hg")?.toDouble() ?: 0.10
    private val HEIGHT_BAD = System.getProperty("fh.hb")?.toDouble() ?: 0.30
    private val WIN_MULT = System.getProperty("fh.win")?.toDouble() ?: 6.0

    // ───────────── внутренние структуры ─────────────

    private class Blob(val n: Int, val ox: IntArray, val oy: IntArray) {
        var minOX = Int.MAX_VALUE; var minOY = Int.MAX_VALUE; var maxOX = -1; var maxOY = -1
        lateinit var xs: FloatArray
        lateinit var ys: FloatArray
        var minX = 0f; var maxX = 0f; var minY = 0f; var maxY = 0f
        val w get() = maxX - minX + 1f
        val h get() = maxY - minY + 1f
        val cx get() = (minX + maxX) / 2f
        val cy get() = (minY + maxY) / 2f
        init {
            for (i in 0 until n) {
                if (ox[i] < minOX) minOX = ox[i]; if (ox[i] > maxOX) maxOX = ox[i]
                if (oy[i] < minOY) minOY = oy[i]; if (oy[i] > maxOY) maxOY = oy[i]
            }
        }
        fun rotate(ca: Float, sa: Float) {
            xs = FloatArray(n); ys = FloatArray(n)
            minX = Float.MAX_VALUE; minY = Float.MAX_VALUE; maxX = -Float.MAX_VALUE; maxY = -Float.MAX_VALUE
            for (i in 0 until n) {
                val x = ox[i] * ca + oy[i] * sa
                val y = -ox[i] * sa + oy[i] * ca
                xs[i] = x; ys[i] = y
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
            }
        }
    }

    private class Line(val blobs: List<Blob>) {
        val xs: FloatArray
        val ys: FloatArray
        var xh = 0.0; var top = 0.0; var base = 0.0
        val minX get() = blobs.minOf { it.minX }
        val maxX get() = blobs.maxOf { it.maxX }
        init {
            val n = blobs.sumOf { it.n }
            xs = FloatArray(n); ys = FloatArray(n)
            var k = 0
            for (b in blobs) { System.arraycopy(b.xs, 0, xs, k, b.n); System.arraycopy(b.ys, 0, ys, k, b.n); k += b.n }
        }
    }

    private class Win(val cx: Double, val top: Double, val base: Double, val slant: Double?)

    private class Ctx(val w: Int, val h: Int, val ca: Float, val sa: Float) {
        val marks = ArrayList<Mark>()
        val notes = ArrayList<String>()
        /** Из повёрнутой системы координат в систему снимка. */
        fun ox(x: Double, y: Double) = (x * ca - y * sa).toFloat()
        fun oy(x: Double, y: Double) = (x * sa + y * ca).toFloat()
        fun line(x1: Double, y1: Double, x2: Double, y2: Double, warn: Boolean) {
            marks.add(Mark(Mark.LINE, ox(x1, y1), oy(x1, y1), ox(x2, y2), oy(x2, y2), warn))
        }
    }

    // ───────────── статистика ─────────────

    private fun mean(a: List<Double>) = if (a.isEmpty()) 0.0 else a.sum() / a.size
    private fun std(a: List<Double>): Double {
        if (a.size < 2) return 0.0
        val m = mean(a)
        return sqrt(a.sumOf { (it - m) * (it - m) } / a.size)
    }
    private fun cv(a: List<Double>): Double { val m = mean(a); return if (abs(m) < 1e-9) 0.0 else std(a) / m }
    private fun median(a: List<Double>): Double {
        if (a.isEmpty()) return 0.0
        val s = a.sorted(); val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }

    private fun unknown(m: Metric, why: String) = MetricResult(m, null, 0f, "—", why)

    private fun conf(n: Int, full: Int): Float = min(1f, n.toFloat() / full)

    private fun make(m: Metric, v: Double, good: Double, bad: Double, n: Int, full: Int, minN: Int, value: String, comment: (Int) -> String): MetricResult {
        if (n < minN) return unknown(m, "Недостаточно данных (найдено элементов: $n, нужно не менее $minN).")
        val s = score(v, good, bad)
        return MetricResult(m, s, conf(n, full), value, comment(s))
    }

    // ───────────── вход ─────────────

    fun analyze(src: Gray, spec: Spec): Analysis {
        val g = Imaging.limitSide(src, 1400)
        val flat = Imaging.flatten(g)
        val strict = spec.paper == Paper.RULED || spec.paper == Paper.GRID || spec.paper == Paper.NOTEBOOK
        val raw = Imaging.binarize(flat, strict)
        var ink = 0
        for (b in raw) if (b) ink++
        val q = PhotoQuality.assess(g, ink.toFloat() / raw.size)
        val issues = ArrayList(q.issues)
        if (issues.any { it.level >= 2 }) return Analysis(issues, emptyList(), emptyList(), emptyList(), flat)

        val lb = Imaging.label(raw, g.w, g.h)
        val minArea = max(8, (g.w * g.h * 6e-6).toInt())
        val keepIdx = IntArray(lb.comps.size + 1) { -1 }
        var nb = 0
        fun touches(c: Imaging.Comp) = c.minX == 0 || c.minY == 0 || c.maxX == g.w - 1 || c.maxY == g.h - 1
        val cand = lb.comps.filter { it.area >= minArea }
        val inner = cand.count { !touches(it) }
        for (c in cand) {
            // Компоненты на границе кадра — обычно край листа, тень, фон или обрезанные буквы.
            // Если внутри кадра есть достаточно элементов, граничные отбрасываем.
            if (touches(c) && (inner >= 4 || (min(c.w, c.h) < 0.06 * max(c.w, c.h) && (c.w > g.w * 0.5 || c.h > g.h * 0.5)))) {
                if (DEBUG) println("drop border comp ${c.minX},${c.minY}-${c.maxX},${c.maxY}")
                continue
            }
            keepIdx[c.id] = nb++
        }
        if (nb == 0) {
            issues.add(Issue(2, "Не удалось выделить письмо: после очистки фона ничего не осталось. Выделите область письма и переснимите при хорошем свете."))
            return Analysis(issues, emptyList(), emptyList(), emptyList(), flat)
        }
        val counts = IntArray(nb)
        for (v in lb.lab) if (v != 0 && keepIdx[v] >= 0) counts[keepIdx[v]]++
        val oxs = Array(nb) { IntArray(counts[it]) }; val oys = Array(nb) { IntArray(counts[it]) }
        val fill = IntArray(nb)
        for (y in 0 until g.h) for (x in 0 until g.w) {
            val v = lb.lab[y * g.w + x]
            if (v == 0) continue
            val k = keepIdx[v]
            if (k < 0) continue
            oxs[k][fill[k]] = x; oys[k][fill[k]] = y; fill[k]++
        }
        val blobs = List(nb) { Blob(counts[it], oxs[it], oys[it]) }

        // перекос листа по профилю плотности (все точки чернил)
        val skew = estimateSkew(blobs)
        val rad = Math.toRadians(skew.toDouble())
        val ca = cos(rad).toFloat(); val sa = sin(rad).toFloat()
        for (b in blobs) b.rotate(ca, sa)
        val ctx = Ctx(g.w, g.h, ca, sa)
        if (abs(skew) >= 0.5f) {
            ctx.notes.add("Общий наклон строк на снимке ≈ ${"%.1f".format(skew)}° учтён при расчёте. Если лист снят с перекосом, выровняйте снимок при обрезке.")
        }

        val out = ArrayList<MetricResult>()
        val bands = mutableListOf<Band>()
        when (spec.kind) {
            Kind.LINES_PARALLEL -> out += linesParallel(blobs, ctx)
            Kind.LINES_HORIZONTAL -> out += linesHorizontal(blobs, ctx)
            Kind.WAVES -> out += waves(blobs, ctx)
            Kind.ARCS -> out += elementRow(blobs, ctx, withSlant = true)
            Kind.CIRCLES -> out += circles(blobs, ctx, spec)
            Kind.LETTER_ROW -> out += elementRow(blobs, ctx, withSlant = true)
            Kind.SPIRAL -> out += spiral(blobs, ctx)
            Kind.GLYPH -> out += GlyphMatch.analyze(blobs.map { b -> b.ox.zip(b.oy) }, spec, ctx.notes)
            Kind.LOOPS, Kind.JOINS, Kind.WORDS, Kind.SENTENCES, Kind.TEXT, Kind.SPEED, Kind.SLANT ->
                out += textLike(blobs, ctx, spec, bands)
            Kind.NONE -> ctx.notes.add("Для этого упражнения автоматическая проверка не предусмотрена.")
        }
        val quality = "Контраст ${q.contrast.roundToInt()} / 255 • резкость %.2f • чернила %.1f%%".format(q.sharpness,q.inkFraction*100)
        val checked = if (issues.isEmpty()) out else out.map {
            MetricResult(it.metric,it.score,min(.49f,it.confidence),it.value,it.comment)
        }
        val mask = if (spec.kind == Kind.GLYPH)
            BooleanArray(raw.size) { lb.lab[it] != 0 && keepIdx[lb.lab[it]] >= 0 } else null
        return Analysis(issues, checked, ctx.marks, ctx.notes, flat, bands, mask, quality)
    }

    // ───────────── перекос ─────────────

    private fun estimateSkew(blobs: List<Blob>): Float {
        var total = 0
        for (b in blobs) total += b.n
        val stride = max(1, total / 60000)
        val px = ArrayList<Float>(); val py = ArrayList<Float>()
        var k = 0
        for (b in blobs) for (i in 0 until b.n) { if (k++ % stride == 0) { px.add(b.ox[i].toFloat()); py.add(b.oy[i].toFloat()) } }
        if (px.size < 200) return 0f
        var best = -1.0; var bestA = 0f
        var a = -6f
        val scores = ArrayList<Double>()
        while (a <= 6.001f) {
            val r = Math.toRadians(a.toDouble()); val c = cos(r).toFloat(); val s = sin(r).toFloat()
            var mn = Float.MAX_VALUE; var mx = -Float.MAX_VALUE
            val ys = FloatArray(px.size)
            for (i in px.indices) { val y = -px[i] * s + py[i] * c; ys[i] = y; if (y < mn) mn = y; if (y > mx) mx = y }
            val hist = IntArray(((mx - mn) / 3f).toInt() + 2)
            for (y in ys) hist[((y - mn) / 3f).toInt()]++
            var sc = 0.0
            for (h in hist) sc += h.toDouble() * h
            scores.add(sc)
            if (sc > best) { best = sc; bestA = a }
            a += 0.25f
        }
        // если выраженного максимума нет (одиночные штрихи/круги), перекос не вносим
        val avg = scores.average()
        return if (best / avg > 1.12) bestA else 0f
    }

    // ───────────── разбиение на строки ─────────────

    private fun bands(blobs: List<Blob>): List<List<Blob>> {
        if (blobs.size <= 1) return listOf(blobs)
        val medH = median(blobs.map { it.h.toDouble() })
        var mn = Float.MAX_VALUE; var mx = -Float.MAX_VALUE
        for (b in blobs) { if (b.minY < mn) mn = b.minY; if (b.maxY > mx) mx = b.maxY }
        val size = (mx - mn).toInt() + 1
        val hist = FloatArray(size)
        for (b in blobs) for (i in 0 until b.n) hist[(b.ys[i] - mn).toInt()] += 1f
        val r = max(1, (medH / 5).toInt())
        val sm = FloatArray(size)
        for (pass in 0 until 2) {
            val src = if (pass == 0) hist else sm.copyOf()
            for (i in 0 until size) {
                var s = 0f; var c = 0
                for (k in max(0, i - r)..min(size - 1, i + r)) { s += src[k]; c++ }
                sm[i] = s / c
            }
        }
        var maxV = 0f
        for (v in sm) if (v > maxV) maxV = v
        val peaks = ArrayList<Int>()
        for (i in 0 until size) {
            val l = if (i > 0) sm[i - 1] else -1f; val rr = if (i < size - 1) sm[i + 1] else -1f
            if (sm[i] >= 0.2f * maxV && sm[i] > l && sm[i] >= rr) peaks.add(i)
        }
        if (peaks.isEmpty()) return listOf(blobs)
        // слияние пиков без заметного провала между ними
        val merged = ArrayList<Int>(); merged.add(peaks[0])
        val cuts = ArrayList<Int>()
        for (p in peaks.drop(1)) {
            val q = merged.last()
            var mi = q; for (k in q..p) if (sm[k] < sm[mi]) mi = k
            if (sm[mi] > 0.6f * min(sm[q], sm[p])) { if (sm[p] > sm[q]) merged[merged.size - 1] = p }
            else { merged.add(p); cuts.add(mi) }
        }
        val groups = List(cuts.size + 1) { ArrayList<Blob>() }
        for (b in blobs) {
            val yy = (b.cy - mn).toInt()
            var gi = 0
            while (gi < cuts.size && yy > cuts[gi]) gi++
            groups[gi].add(b)
        }
        return groups.filter { it.isNotEmpty() }.map { it.sortedBy { b -> b.cx } }
    }

    private fun sortedLines(blobs: List<Blob>): List<Line> =
        bands(blobs).map { Line(it.sortedBy { b -> b.cx }) }.sortedBy { l -> l.blobs.map { it.cy.toDouble() }.average() }

    // ───────────── основная полоса (x-height) ─────────────

    /**
     * Возвращает [верх, низ] основной полосы плотности, либо null.
     * Полоса — область вокруг главного максимума сглаженного профиля, где плотность ≥ 50 % максимума
     * (так круглые буквы с двумя «горбами» объединяются в одну полосу); низ уточняется по самому крутому
     * спаду плотности, чтобы длинные нижние выносные элементы не сдвигали базовую линию.
     */
    private fun coreBand(ys: FloatArray, n: Int): DoubleArray? {
        if (n < 20) return null
        var mn = Float.MAX_VALUE; var mx = -Float.MAX_VALUE
        for (i in 0 until n) { if (ys[i] < mn) mn = ys[i]; if (ys[i] > mx) mx = ys[i] }
        val size = (mx - mn).toInt() + 1
        if (size < 6) return null
        val h = FloatArray(size)
        for (i in 0 until n) h[(ys[i] - mn).toInt()] += 1f
        fun smooth(src: FloatArray, r: Int): FloatArray {
            val o = FloatArray(size)
            for (i in 0 until size) { var a = 0f; var c = 0; for (k in max(0, i - r)..min(size - 1, i + r)) { a += src[k]; c++ }; o[i] = a / c }
            return o
        }
        val s = smooth(h, max(1, size / 10))
        var pk = 0
        for (i in 1 until size) if (s[i] > s[pk]) pk = i
        val thr = 0.5f * s[pk]
        var t = pk; while (t > 0 && s[t - 1] >= thr) t--
        var b = pk; while (b < size - 1 && s[b + 1] >= thr) b++
        // уточнение низа: крутейший спад мелко сглаженного профиля вблизи грубой границы
        val f = smooth(h, 1)
        val k = max(2, size / 30)
        val lim = min(size - k - 1, b + (b - t) / 3)
        var best = -Float.MAX_VALUE; var bi = b
        for (i in max(pk, b - (b - t) / 3)..lim) { val d = f[i] - f[i + k]; if (d > best) { best = d; bi = i } }
        val bottom = bi + k / 2.0
        return if (bottom - t < 3) null else doubleArrayOf((mn + t).toDouble(), mn + bottom)
    }

    // ───────────── наклон ─────────────

    private val ANG = FloatArray(33) { -40f + it * 2.5f }
    private val TAN = DoubleArray(33) { tan(Math.toRadians(ANG[it].toDouble())) }

    /** Наклон от вертикали в градусах (вправо +) и «чёткость» максимума; null — не определить. */
    private fun slantOf(px: FloatArray, py: FloatArray, n: Int, yRef: Float): Pair<Double, Double>? {
        if (n < 40) return null
        val scores = DoubleArray(33)
        for (a in 0 until 33) {
            val t = TAN[a].toFloat()
            var mn = Float.MAX_VALUE; var mx = -Float.MAX_VALUE
            for (i in 0 until n) { val v = px[i] + (py[i] - yRef) * t; if (v < mn) mn = v; if (v > mx) mx = v }
            val hist = IntArray((mx - mn).toInt() + 2)
            for (i in 0 until n) hist[(px[i] + (py[i] - yRef) * t - mn).toInt()]++
            var s = 0.0
            for (c in hist) s += c.toDouble() * c
            scores[a] = s
        }
        var b = 0
        for (i in 1 until 33) if (scores[i] > scores[b]) b = i
        var off = 0.0
        if (b in 1..31) {
            val y0 = scores[b - 1]; val y1 = scores[b]; val y2 = scores[b + 1]
            val den = y0 - 2 * y1 + y2
            if (abs(den) > 1e-9) off = (0.5 * (y0 - y2) / den).coerceIn(-0.5, 0.5) * 2.5
        }
        val avg = scores.average()
        return Pair(ANG[b] + off, scores[b] / avg)
    }

    // ───────────── окна вдоль строки ─────────────

    private fun windows(l: Line, withSlant: Boolean): List<Win> {
        val core = coreBand(l.ys, l.ys.size) ?: return emptyList()
        l.top = core[0]; l.base = core[1]; l.xh = core[1] - core[0] + 1
        if (l.xh < 6) return emptyList()
        val ww = (WIN_MULT * l.xh).coerceIn(40.0, 400.0)
        val step = ww / 2
        val res = ArrayList<Win>()
        var x0 = l.minX.toDouble()
        val maxX = l.maxX
        val wx = FloatArray(l.xs.size); val wy = FloatArray(l.xs.size)
        while (x0 + ww * 0.6 <= maxX + 1) {
            var n = 0
            for (i in l.xs.indices) {
                val x = l.xs[i]
                if (x >= x0 && x < x0 + ww) { wx[n] = x; wy[n] = l.ys[i]; n++ }
            }
            if (n >= max(30.0, 0.06 * ww * l.xh)) {
                val cb = coreBand(wy, n)
                if (cb != null && cb[1] - cb[0] + 1 >= 4) {
                    var sl: Double? = null
                    if (withSlant) {
                        // точки в диапазоне вокруг основной полосы (без далёких выносных элементов)
                        var m = 0
                        val lo = (cb[0] - 1.2 * l.xh).toFloat(); val hi = (cb[1] + 0.8 * l.xh).toFloat()
                        val sx = FloatArray(n); val sy = FloatArray(n)
                        for (i in 0 until n) if (wy[i] in lo..hi) { sx[m] = wx[i]; sy[m] = wy[i]; m++ }
                        val r = slantOf(sx, sy, m, cb[1].toFloat())
                        if (r != null && r.second >= 1.15) sl = r.first
                    }
                    if (DEBUG) println("win x=${x0.toInt()} n=$n top=${cb[0].toInt()} base=${cb[1].toInt()} h=${(cb[1] - cb[0] + 1).toInt()} slant=$sl xhLine=${l.xh.toInt()}")
                    res.add(Win(x0 + ww / 2, cb[0], cb[1], sl))
                }
            }
            x0 += step
        }
        return res
    }

    /**
     * Высоты вершин строчных букв над базовой линией (по верхнему контуру строки).
     * Столбцы с чернилами выше 1,5 высоты полосы (выносные элементы) пропускаются; вершина — заметный локальный минимум контура.
     */
    private fun apexHeights(l: Line, a: Double, b: Double): List<Double> {
        val xh = l.xh
        val x0 = kotlin.math.floor(l.minX).toInt(); val x1 = kotlin.math.ceil(l.maxX).toInt()
        val top = DoubleArray(x1 - x0 + 1) { Double.NaN }
        val bad = BooleanArray(x1 - x0 + 1)
        for (i in l.xs.indices) {
            val k = l.xs[i].toInt() - x0
            if (k < 0 || k >= top.size) continue
            val base = a + b * l.xs[i]
            val y = l.ys[i].toDouble()
            if (y < base - 1.5 * xh) { bad[k] = true; continue }
            if (top[k].isNaN() || y < top[k]) top[k] = y
        }
        for (k in top.indices) if (bad[k]) top[k] = Double.NaN
        val r = max(2, (0.3 * xh).toInt())
        val res = ArrayList<Double>()
        var i = r
        while (i < top.size - r) {
            val t = top[i]
            if (t.isNaN()) { i++; continue }
            var mnv = t; var mxv = t; var ok = true
            for (j in i - r..i + r) {
                val v = top[j]
                if (v.isNaN()) continue
                if (v < t - 1e-9) { ok = false; break }
                if (v > mxv) mxv = v
            }
            if (ok && mxv - t >= 0.2 * xh) {
                val h = (a + b * (x0 + i)) - t
                if (h in 0.55 * xh..1.4 * xh) res.add(h)
                i += r
            } else i++
        }
        return res
    }

    /** Подгонка прямой y = a + b·x методом наименьших квадратов; возвращает (a, b, RMS остатка). */
    private fun fitLine(x: List<Double>, y: List<Double>): Triple<Double, Double, Double> {
        val n = x.size
        val mx = x.average(); val my = y.average()
        var sxx = 0.0; var sxy = 0.0
        for (i in 0 until n) { sxx += (x[i] - mx) * (x[i] - mx); sxy += (x[i] - mx) * (y[i] - my) }
        val b = if (sxx < 1e-9) 0.0 else sxy / sxx
        val a = my - b * mx
        var r = 0.0
        for (i in 0 until n) { val e = y[i] - (a + b * x[i]); r += e * e }
        return Triple(a, b, sqrt(r / n))
    }

    // ───────────── текст, соединения, петли, наклон ─────────────

    private fun textLike(blobs: List<Blob>, ctx: Ctx, spec: Spec, bands: MutableList<Band>): List<MetricResult> {
        val lines = sortedLines(blobs)
        val out = ArrayList<MetricResult>()
        val wins = lines.map { windows(it, true) }
        if (spec.kind in setOf(Kind.WORDS,Kind.SENTENCES,Kind.TEXT,Kind.SPEED)) {
            for (line in lines) {
                val band = Band(line.minX,line.blobs.minOf { it.minY },line.maxX,line.blobs.maxOf { it.maxY },ctx.ca,ctx.sa)
                if (band.width > band.height && band.height >= 10 && line.xs.size > 80) bands.add(band)
            }
        }
        val usable = lines.indices.filter { wins[it].size >= 3 }
        if (usable.size >= 4) {
            fun variation(i: Int): Double {
                val row = wins[i]
                val fit = fitLine(row.map { it.cx }, row.map { it.base })
                val h = row.map { it.base-it.top }
                return fit.third / max(1.0,median(h)) + cv(h)
            }
            val n = usable.size / 2
            val start = median(usable.take(n).map { variation(it) })
            val end = median(usable.takeLast(n).map { variation(it) })
            if (end > start*1.35 && end-start > .055) {
                ctx.notes.add("К концу страницы сильнее меняются высота и линия письма. Сделайте паузу и повторите последнюю строку. Возможны усталость или искажение снимка.")
            }
        }
        if (usable.isEmpty()) {
            val why = "Строка слишком короткая или буквы слишком мелкие для измерения. Пишите крупнее или обрежьте снимок ближе к тексту."
            return listOf(Metric.EVENNESS, Metric.HEIGHT, Metric.SLANT_STAB).map { unknown(it, why) }
        }

        // высота строчных: разброс вершин букв над базовой линией
        run {
            val hs = ArrayList<Double>()
            for (i in usable) {
                val w = wins[i]
                val (a, bb, _) = fitLine(w.map { it.cx }, w.map { it.base })
                hs.addAll(apexHeights(lines[i], a, bb))
            }
            if (hs.size < 8) out.add(unknown(Metric.HEIGHT, "Найдено слишком мало вершин строчных букв (${hs.size}). Для связного письма высота оценивается по строке из 8+ букв."))
            else {
                val c = cv(hs)
                out.add(make(Metric.HEIGHT, c, HEIGHT_GOOD, HEIGHT_BAD, hs.size, 24, 8, "разброс высоты вершин ${pct(c)}") { s ->
                    when {
                        s >= 80 -> "Высота строчных букв ровная (разброс ${pct(c)})."
                        s >= 50 -> "Высота строчных букв заметно отличается: разброс ${pct(c)}."
                        else -> "Высота строчных букв сильно скачет: разброс ${pct(c)}. Следите за верхней линией строки."
                    }
                })
            }
        }
        // ровность строки
        run {
            var wsum = 0; var acc = 0.0
            val slopes = ArrayList<Double>()
            for (i in usable) {
                val w = wins[i]
                val (a, b, rms) = fitLine(w.map { it.cx }, w.map { it.base })
                val xh = lines[i].xh
                acc += (rms / xh) * (rms / xh) * w.size; wsum += w.size
                slopes.add(Math.toDegrees(atan(b)))
                val x1 = w.first().cx; val x2 = w.last().cx
                val s = score(rms / xh, 0.05, 0.22)
                ctx.line(x1, a + b * x1, x2, a + b * x2, s < 60)
                ctx.line(x1, a + b * x1 - xh, x2, a + b * x2 - xh, s < 60)
            }
            val e = sqrt(acc / wsum)
            val tilt = if (slopes.size >= 2) std(slopes) else 0.0
            out.add(make(Metric.EVENNESS, e, 0.05, 0.22, wsum, 10, 3, "отклонение ${pct(e)} высоты строчной") { s ->
                val extra = if (tilt > 1.5) " Строки идут под разным наклоном (разброс ${"%.1f".format(tilt)}°)." else ""
                when {
                    s >= 80 -> "Базовая линия ровная.$extra"
                    s >= 50 -> "Строка слегка «плавает» относительно базовой линии (${pct(e)} высоты строчной).$extra"
                    else -> "Строка заметно прыгает вверх-вниз (${pct(e)} высоты строчной). Опирайтесь на линейку или направляющую.$extra"
                }
            })
        }
        // наклон
        run {
            val sl = ArrayList<Double>()
            for (i in usable) for (w in wins[i]) if (w.slant != null) sl.add(w.slant)
            val m = mean(sl); val sd = std(sl)
            out.add(make(Metric.SLANT_STAB, sd, 3.0, 10.0, sl.size, 14, 5, "разброс ±${"%.1f".format(sd)}°, средний наклон ${"%.0f".format(m)}°") { s ->
                when {
                    s >= 80 -> "Наклон стабильный: средний ${"%.0f".format(m)}° от вертикали, разброс ±${"%.1f".format(sd)}°."
                    s >= 50 -> "Наклон букв меняется в пределах строки (±${"%.1f".format(sd)}° вокруг ${"%.0f".format(m)}°)."
                    else -> "Наклон сильно «гуляет» (±${"%.1f".format(sd)}°). Держите одно положение листа и руки, ориентируйтесь на параллельные штрихи."
                }
            })
            val t = spec.targetSlant
            if (spec.kind == Kind.SLANT && t != null && sl.size >= 5) {
                val d = abs(m - t)
                out.add(make(Metric.SLANT_TARGET, d, 3.0, 12.0, sl.size, 14, 5, "средний ${"%.0f".format(m)}° при цели ${"%.0f".format(t)}°") { s ->
                    if (s >= 80) "Наклон близок к заданному." else "Средний наклон ${"%.0f".format(m)}° отличается от заданного ${"%.0f".format(t)}° на ${"%.0f".format(d)}°."
                })
            }
        }
        // интервалы между словами и расположение
        val wg = ArrayList<Double>()
        for (l in lines) {
            if (l.xh < 6) continue
            val thr = 0.5 * l.xh
            var runMax = l.blobs.first().maxX.toDouble()
            for (b in l.blobs.drop(1)) {
                val gap = b.minX - runMax
                if (gap >= thr) wg.add(gap / l.xh)
                if (b.maxX > runMax) runMax = b.maxX.toDouble()
            }
        }
        if (spec.kind in setOf(Kind.WORDS, Kind.SENTENCES, Kind.TEXT, Kind.SPEED, Kind.SLANT, Kind.JOINS)) {
            val c = cv(wg)
            out.add(make(Metric.WORD_SPACING, c, 0.2, 0.55, wg.size, 8, 4, "разброс ${pct(c)}, средний ${"%.1f".format(mean(wg))} высоты строчной") { s ->
                when {
                    s >= 80 -> "Промежутки между словами ровные."
                    s >= 50 -> "Интервалы между словами заметно неравномерные (разброс ${pct(c)})."
                    else -> "Интервалы между словами слишком неравномерные: некоторые слова слипаются, другие разбросаны."
                }
            })
        }
        if (spec.kind in setOf(Kind.SENTENCES, Kind.TEXT, Kind.SPEED)) {
            if (lines.size >= 3) {
                val starts = lines.map { it.minX.toDouble() }
                val xhAvg = lines.map { it.xh }.average()
                val dx = std(starts) / max(xhAvg, 1.0)
                val cy = lines.map { l -> l.blobs.map { it.cy.toDouble() }.average() }
                val pitches = (1 until cy.size).map { cy[it] - cy[it - 1] }
                val pc = cv(pitches)
                val comb = (dx / 3.0 * 0.5 + pc / 0.2 * 0.5)
                out.add(make(Metric.LAYOUT, comb, 0.2, 1.0, lines.size, 5, 3, "левый край ±${"%.1f".format(dx)} высоты строчной, межстрочный разброс ${pct(pc)}") { s ->
                    when {
                        s >= 80 -> "Строки выровнены по левому краю, межстрочные промежутки ровные."
                        else -> "Левый край или межстрочные промежутки заметно «плывут»."
                    }
                })
            } else out.add(unknown(Metric.LAYOUT, "Для оценки расположения нужно не менее трёх строк."))
        }
        // выбросы по высоте — отмечаем на снимке
        val medH = median(blobs.map { it.h.toDouble() })
        for (b in blobs) if (medH > 0 && abs(b.h - medH) / medH > 0.6 && lines.size == 1 && blobs.size > 4) {
            ctx.marks.add(Mark(Mark.BOX, b.minOX.toFloat(), b.minOY.toFloat(), b.maxOX.toFloat(), b.maxOY.toFloat(), true))
        }
        return out
    }

    // ───────────── ряды отдельных элементов ─────────────

    private fun filterElems(blobs: List<Blob>): List<Blob> {
        if (blobs.isEmpty()) return blobs
        val ma = median(blobs.map { it.n.toDouble() }); val mh = median(blobs.map { it.h.toDouble() })
        return blobs.filter { it.n >= 0.2 * ma && it.h >= 0.3 * mh }
    }

    /** Нормализованный растр 32×32 для сравнения форм. */
    private fun raster(b: Blob): BooleanArray {
        val s = 32
        val cnt = IntArray(s * s)
        val w = (b.maxOX - b.minOX + 1).toFloat(); val h = (b.maxOY - b.minOY + 1).toFloat()
        for (i in 0 until b.n) {
            val x = min(s - 1, ((b.ox[i] - b.minOX) / w * s).toInt()); val y = min(s - 1, ((b.oy[i] - b.minOY) / h * s).toInt())
            cnt[y * s + x]++
        }
        val cellArea = (w / s) * (h / s)
        val on = BooleanArray(s * s) { cnt[it] >= 0.25f * cellArea }
        val d = on.copyOf()
        for (y in 0 until s) for (x in 0 until s) if (on[y * s + x]) {
            for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy; if (xx in 0 until s && yy in 0 until s) d[yy * s + xx] = true }
        }
        return d
    }

    private fun iou(a: BooleanArray, b: BooleanArray): Double {
        var i = 0; var u = 0
        for (k in a.indices) { if (a[k] && b[k]) i++; if (a[k] || b[k]) u++ }
        return if (u == 0) 0.0 else i.toDouble() / u
    }

    private fun elementRow(blobs0: List<Blob>, ctx: Ctx, withSlant: Boolean): List<MetricResult> {
        val blobs = filterElems(blobs0)
        val rows = bands(blobs).filter { it.size >= 2 }
        val n = rows.sumOf { it.size }
        val out = ArrayList<MetricResult>()
        if (n < 4) {
            val why = "Найдено слишком мало отдельных элементов ($n). Пишите буквы раздельно, не соединяя, и снимайте весь ряд."
            return listOf(Metric.HEIGHT, Metric.SPACING, Metric.SHAPE, Metric.SLANT_STAB, Metric.EVENNESS).map { unknown(it, why) }
        }
        val medW = median(blobs.map { it.w.toDouble() })
        val merged = blobs.count { it.w > 1.8 * medW }
        if (merged > 0) ctx.notes.add("Часть элементов ($merged) слиплась с соседними: для точной оценки пишите раздельно, с зазором.")

        // высота
        run {
            var acc = 0.0; var ws = 0
            for (r in rows) { acc += cv(r.map { it.h.toDouble() }) * r.size; ws += r.size }
            val c = acc / ws
            out.add(make(Metric.HEIGHT, c, 0.07, 0.22, ws, 8, 4, "разброс высоты ${pct(c)}") { s ->
                when {
                    s >= 80 -> "Высота элементов одинаковая (разброс ${pct(c)})."
                    s >= 50 -> "Высота элементов заметно отличается (разброс ${pct(c)})."
                    else -> "Высота элементов сильно скачет (${pct(c)}). Ориентируйтесь на две направляющие: верхнюю и нижнюю."
                }
            })
            val mh = median(blobs.map { it.h.toDouble() })
            for (b in blobs) if (abs(b.h - mh) / mh > 0.25) ctx.marks.add(Mark(Mark.BOX, b.minOX.toFloat(), b.minOY.toFloat(), b.maxOX.toFloat(), b.maxOY.toFloat(), true))
        }
        // интервалы: расстояния между центрами подряд идущих элементов
        run {
            val pitch = ArrayList<Double>(); val gaps = ArrayList<Double>()
            for (r in rows) for (i in 1 until r.size) {
                pitch.add((r[i].cx - r[i - 1].cx).toDouble()); gaps.add((r[i].minX - r[i - 1].maxX).toDouble())
            }
            val c = cv(pitch)
            val gc = cv(gaps)
            out.add(make(Metric.SPACING, c, 0.08, 0.30, pitch.size, 8, 3, "разброс шага ${pct(c)}") { s ->
                when {
                    s >= 80 -> "Интервалы между элементами ровные (шаг ±${pct(c)})."
                    s >= 50 -> "Интервалы между элементами заметно неравномерные (шаг ±${pct(c)}, зазоры ±${pct(gc)})."
                    else -> "Интервалы сильно неравномерные: шаг меняется на ${pct(c)}. Мысленно делите строку на равные ячейки."
                }
            })
        }
        // согласованность формы
        run {
            val rs = blobs.map { raster(it) }
            var best = 0; var bestV = -1.0
            for (i in rs.indices) { var s = 0.0; for (j in rs.indices) if (i != j) s += iou(rs[i], rs[j]); if (s > bestV) { bestV = s; best = i } }
            val sims = rs.indices.filter { it != best }.map { iou(rs[it], rs[best]) }
            val m = mean(sims)
            out.add(make(Metric.SHAPE, 1.0 - m, 0.25, 0.55, sims.size + 1, 8, 4, "сходство форм ${pct(m)}") { s ->
                when {
                    s >= 80 -> "Форма элементов повторяется стабильно."
                    s >= 50 -> "Форма элементов заметно «гуляет» от повторения к повторению."
                    else -> "Элементы заметно отличаются по форме: следите за одинаковым движением руки."
                }
            })
        }
        // наклон каждого элемента
        if (withSlant) {
            val sl = ArrayList<Double>()
            for (b in blobs) {
                val r = slantOf(b.xs, b.ys, b.n, b.maxY)
                if (r != null && r.second >= 1.15) sl.add(r.first)
            }
            val sd = std(sl)
            out.add(make(Metric.SLANT_STAB, sd, 3.0, 10.0, sl.size, 8, 4, "разброс ±${"%.1f".format(sd)}°, средний ${"%.0f".format(mean(sl))}°") { s ->
                when {
                    s >= 80 -> "Наклон элементов единый (±${"%.1f".format(sd)}°)."
                    s >= 50 -> "Наклон элементов меняется (±${"%.1f".format(sd)}°)."
                    else -> "Наклон сильно меняется (±${"%.1f".format(sd)}°). Держите руку и лист в одном положении."
                }
            })
        }
        // ровность по нижним краям
        run {
            var wsum = 0; var acc = 0.0
            for (r in rows) {
                val mh = r.map { it.h.toDouble() }.average()
                val (a, b, rms) = fitLine(r.map { it.cx.toDouble() }, r.map { it.maxY.toDouble() })
                acc += (rms / mh) * (rms / mh) * r.size; wsum += r.size
                val x1 = r.first().cx.toDouble(); val x2 = r.last().cx.toDouble()
                ctx.line(x1, a + b * x1, x2, a + b * x2, score(rms / mh, 0.05, 0.2) < 60)
            }
            val e = sqrt(acc / wsum)
            out.add(make(Metric.EVENNESS, e, 0.05, 0.20, wsum, 8, 4, "отклонение ${pct(e)} высоты") { s ->
                when {
                    s >= 80 -> "Элементы стоят на одной линии."
                    s >= 50 -> "Нижняя линия элементов слегка «плавает»."
                    else -> "Элементы не стоят на одной линии: ряд «пляшет» вверх-вниз."
                }
            })
        }
        return out
    }

    // ───────────── параллельные линии ─────────────

    private fun strokeAxis(b: Blob): DoubleArray {
        // [угол от вертикали (вправо +), вытянутость, длина, изогнутость (доля длины)]
        val mx = b.xs.average(); val my = b.ys.average()
        var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for (i in 0 until b.n) { val dx = b.xs[i] - mx; val dy = b.ys[i] - my; sxx += dx * dx; syy += dy * dy; sxy += dx * dy }
        sxx /= b.n; syy /= b.n; sxy /= b.n
        val tr = sxx + syy; val det = sxx * syy - sxy * sxy
        val disc = sqrt(max(0.0, tr * tr / 4 - det))
        val l1 = tr / 2 + disc; val l2 = max(1e-6, tr / 2 - disc)
        val phi = 0.5 * atan2(2 * sxy, sxx - syy)
        var dx = cos(phi); var dy = sin(phi)
        if (dy > 0) { dx = -dx; dy = -dy }
        val ang = Math.toDegrees(atan2(dx, -dy))
        val len = sqrt(12 * l1)
        // изогнутость: средний поперечный сдвиг по 10 интервалам вдоль оси
        val bins = 10
        val su = DoubleArray(bins); val sc = IntArray(bins)
        val vs = DoubleArray(b.n); val us = DoubleArray(b.n)
        var vmin = Double.MAX_VALUE; var vmax = -Double.MAX_VALUE
        for (i in 0 until b.n) {
            val ddx = b.xs[i] - mx; val ddy = b.ys[i] - my
            val v = ddx * dx + ddy * dy; val u = -ddx * dy + ddy * dx
            vs[i] = v; us[i] = u
            if (v < vmin) vmin = v; if (v > vmax) vmax = v
        }
        for (i in 0 until b.n) {
            val k = min(bins - 1, ((vs[i] - vmin) / (vmax - vmin + 1e-9) * bins).toInt())
            su[k] += us[i]; sc[k]++
        }
        val px = ArrayList<Double>(); val py = ArrayList<Double>()
        for (k in 0 until bins) if (sc[k] > 0) { px.add(k.toDouble()); py.add(su[k] / sc[k]) }
        val bow = if (px.size >= 4) {
            val (a, bb, _) = fitLine(px, py)
            var mxr = 0.0
            for (i in px.indices) mxr = max(mxr, abs(py[i] - (a + bb * px[i])))
            mxr / max(len, 1.0)
        } else 0.0
        return doubleArrayOf(ang, sqrt(l1 / l2), len, bow)
    }

    private fun linesParallel(blobs0: List<Blob>, ctx: Ctx): List<MetricResult> {
        val blobs = filterElems(blobs0)
        val ax = blobs.map { strokeAxis(it) to it }.filter { it.first[1] >= 4.0 }
        val n = ax.size
        val out = ArrayList<MetricResult>()
        if (n < 4) {
            val why = "Найдено слишком мало отдельных штрихов ($n). Штрихи не должны пересекаться и касаться друг друга."
            return listOf(Metric.PARALLEL, Metric.STRAIGHT, Metric.HEIGHT, Metric.SPACING).map { unknown(it, why) }
        }
        val angles = ax.map { it.first[0] }
        val sd = std(angles)
        out.add(make(Metric.PARALLEL, sd, 2.0, 8.0, n, 8, 4, "разброс углов ±${"%.1f".format(sd)}°, средний ${"%.0f".format(mean(angles))}°") { s ->
            when {
                s >= 80 -> "Штрихи параллельны: разброс ±${"%.1f".format(sd)}°."
                s >= 50 -> "Штрихи заметно «веером»: углы отличаются на ±${"%.1f".format(sd)}°."
                else -> "Штрихи сильно расходятся (±${"%.1f".format(sd)}°). Держите одно положение листа и ведите руку одинаково."
            }
        })
        val bow = mean(ax.map { it.first[3] })
        out.add(make(Metric.STRAIGHT, bow, 0.015, 0.07, n, 8, 4, "изогнутость ${pct(bow)} длины") { s ->
            if (s >= 80) "Штрихи прямые." else "Штрихи заметно изогнуты (${pct(bow)} длины): рисуйте движением всей руки, а не кисти."
        })
        val lens = ax.map { it.first[2] }
        val lc = cv(lens)
        out.add(make(Metric.HEIGHT, lc, 0.07, 0.25, n, 8, 4, "разброс длины ${pct(lc)}") { s ->
            if (s >= 80) "Длина штрихов одинаковая." else "Длина штрихов заметно различается (${pct(lc)})."
        })
        val rows = bands(ax.map { it.second }).filter { it.size >= 2 }
        val pitch = ArrayList<Double>()
        for (r in rows) for (i in 1 until r.size) pitch.add((r[i].cx - r[i - 1].cx).toDouble())
        val pc = cv(pitch)
        out.add(make(Metric.SPACING, pc, 0.08, 0.30, pitch.size, 8, 3, "разброс шага ${pct(pc)}") { s ->
            if (s >= 80) "Промежутки между штрихами ровные." else "Промежутки между штрихами неравномерные (${pct(pc)})."
        })
        val med = median(lens)
        for ((a, b) in ax) if (abs(a[0] - mean(angles)) > 2.5 * max(sd, 1.0) || abs(a[2] - med) / med > 0.3) {
            ctx.marks.add(Mark(Mark.BOX, b.minOX.toFloat(), b.minOY.toFloat(), b.maxOX.toFloat(), b.maxOY.toFloat(), true))
        }
        return out
    }

    private fun linesHorizontal(blobs0: List<Blob>, ctx: Ctx): List<MetricResult> {
        val blobs = filterElems(blobs0).filter { it.w >= 3 * it.h }
        val out = ArrayList<MetricResult>()
        if (blobs.isEmpty()) {
            val why = "Горизонтальные линии не найдены: линия должна быть заметно длиннее своей толщины и не касаться других."
            return listOf(Metric.EVENNESS, Metric.SPACING).map { unknown(it, why) }
        }
        var acc = 0.0; var ws = 0
        for (b in blobs) {
            val cols = HashMap<Int, Pair<Double, Int>>()
            for (i in 0 until b.n) { val k = b.xs[i].toInt(); val p = cols[k]; cols[k] = if (p == null) Pair(b.ys[i].toDouble(), 1) else Pair(p.first + b.ys[i], p.second + 1) }
            val xs = cols.keys.sorted()
            val (a, bb, rms) = fitLine(xs.map { it.toDouble() }, xs.map { cols[it]!!.let { p -> p.first / p.second } })
            val len = (b.maxX - b.minX).toDouble()
            acc += (rms / len) * (rms / len) * xs.size; ws += xs.size
            ctx.line(xs.first().toDouble(), a + bb * xs.first(), xs.last().toDouble(), a + bb * xs.last(), score(rms / len, 0.004, 0.02) < 60)
        }
        val e = sqrt(acc / ws)
        out.add(make(Metric.EVENNESS, e, 0.004, 0.02, blobs.size, 4, 1, "отклонение ${"%.2f".format(e * 100)} % длины") { s ->
            when {
                s >= 80 -> "Линии ровные."
                s >= 50 -> "Линии слегка «гуляют» вверх-вниз."
                else -> "Линии заметно волнистые или идут дугой: ведите руку предплечьем, не кистью."
            }
        })
        val sorted = blobs.sortedBy { it.cy }
        val pitch = (1 until sorted.size).map { (sorted[it].cy - sorted[it - 1].cy).toDouble() }
        val pc = cv(pitch)
        out.add(make(Metric.SPACING, pc, 0.08, 0.30, pitch.size, 6, 3, "разброс шага ${pct(pc)}") { s ->
            if (s >= 80) "Расстояния между линиями ровные." else "Расстояния между линиями заметно неравномерные (${pct(pc)})."
        })
        return out
    }

    // ───────────── окружности и овалы ─────────────

    private class Shape(val aspect: Double, val wobble: Double, val closed: Boolean, val size: Double)

    private fun shapeOf(b: Blob): Shape? {
        val pad = 2
        val w = b.maxOX - b.minOX + 1 + 2 * pad; val h = b.maxOY - b.minOY + 1 + 2 * pad
        if (w < 8 || h < 8) return null
        val ink = BooleanArray(w * h)
        for (i in 0 until b.n) ink[(b.oy[i] - b.minOY + pad) * w + (b.ox[i] - b.minOX + pad)] = true
        val outside = BooleanArray(w * h)
        val st = IntArray(w * h); var sp = 0
        st[sp++] = 0; outside[0] = true
        while (sp > 0) {
            val i = st[--sp]; val x = i % w; val y = i / w
            if (x > 0 && !ink[i - 1] && !outside[i - 1]) { outside[i - 1] = true; st[sp++] = i - 1 }
            if (x < w - 1 && !ink[i + 1] && !outside[i + 1]) { outside[i + 1] = true; st[sp++] = i + 1 }
            if (y > 0 && !ink[i - w] && !outside[i - w]) { outside[i - w] = true; st[sp++] = i - w }
            if (y < h - 1 && !ink[i + w] && !outside[i + w]) { outside[i + w] = true; st[sp++] = i + w }
        }
        var filled = 0; var inkN = 0
        var sx = 0.0; var sy = 0.0
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (!outside[i]) { filled++; sx += x; sy += y }
            if (ink[i]) inkN++
        }
        val closed = filled - inkN >= max(4.0, 0.02 * filled)
        val cx = sx / filled; val cy = sy / filled
        var mxx = 0.0; var myy = 0.0; var mxy = 0.0
        for (y in 0 until h) for (x in 0 until w) if (!outside[y * w + x]) { val dx = x - cx; val dy = y - cy; mxx += dx * dx; myy += dy * dy; mxy += dx * dy }
        mxx /= filled; myy /= filled; mxy /= filled
        val tr = mxx + myy; val det = mxx * myy - mxy * mxy
        val disc = sqrt(max(0.0, tr * tr / 4 - det))
        val l1 = tr / 2 + disc; val l2 = max(1e-6, tr / 2 - disc)
        val phi = 0.5 * atan2(2 * mxy, mxx - myy)
        val a = 2 * sqrt(l1); val bb = 2 * sqrt(l2)
        var acc = 0.0; var cnt = 0
        for (k in 0 until 72) {
            val th = 2 * Math.PI * k / 72
            var r = 0.0
            while (true) {
                val x = (cx + (r + 0.5) * cos(th)).roundToInt(); val y = (cy + (r + 0.5) * sin(th)).roundToInt()
                if (x < 0 || y < 0 || x >= w || y >= h || outside[y * w + x]) break
                r += 0.5
            }
            val d = th - phi
            val re = a * bb / sqrt((bb * cos(d)) * (bb * cos(d)) + (a * sin(d)) * (a * sin(d)))
            val e = (r - re) / re
            acc += e * e; cnt++
        }
        return Shape(sqrt(l1 / l2), sqrt(acc / cnt), closed, sqrt(filled.toDouble()))
    }

    private fun circles(blobs0: List<Blob>, ctx: Ctx, spec: Spec): List<MetricResult> {
        val blobs = filterElems(blobs0)
        val shapes = blobs.mapNotNull { b -> shapeOf(b)?.let { b to it } }
        val out = ArrayList<MetricResult>()
        val n = shapes.size
        if (n < 3) {
            val why = "Найдено слишком мало отдельных фигур ($n). Рисуйте фигуры раздельно, не касаясь друг друга."
            return listOf(Metric.ROUNDNESS, Metric.CLOSURE, Metric.HEIGHT).map { unknown(it, why) }
        }
        val closedFrac = shapes.count { it.second.closed }.toDouble() / n
        out.add(make(Metric.CLOSURE, 1 - closedFrac, 0.05, 0.4, n, 6, 3, "замкнуто ${pct(closedFrac)} фигур") { s ->
            if (s >= 80) "Фигуры замкнуты." else "Часть фигур не замкнута (${pct(1 - closedFrac)}): доводите линию до точки старта."
        })
        val closed = shapes.filter { it.second.closed }
        if (closed.size >= 3) {
            val wob = median(closed.map { it.second.wobble })
            val asp = median(closed.map { it.second.aspect })
            val target = spec.targetAspect
            var v = wob / 0.04
            val aspDev = if (target != null) abs(ln(asp / target)) else cv(closed.map { it.second.aspect })
            val comb = max(v, aspDev / 0.06) / 4.0       // 0.25 ≈ граница «хорошо»
            out.add(make(Metric.ROUNDNESS, comb, 0.25, 1.0, closed.size, 6, 3,
                "неровность контура ${pct(wob)}, отношение осей ${"%.2f".format(asp)}") { s ->
                when {
                    s >= 80 -> "Контур гладкий, форма повторяется (отношение осей ${"%.2f".format(asp)})."
                    target != null && abs(ln(asp / target)) > 0.15 -> "Фигуры вытянуты: отношение осей ${"%.2f".format(asp)} вместо ${"%.2f".format(target)}."
                    wob > 0.08 -> "Контур неровный, с изломами (${pct(wob)} радиуса)."
                    else -> "Форма заметно меняется от фигуры к фигуре."
                }
            })
            val sz = cv(closed.map { it.second.size })
            out.add(make(Metric.HEIGHT, sz, 0.07, 0.25, closed.size, 6, 3, "разброс размера ${pct(sz)}") { s ->
                if (s >= 80) "Размер фигур одинаковый." else "Размер фигур заметно меняется (${pct(sz)})."
            })
            val msz = median(closed.map { it.second.size })
            for ((b, s) in closed) if (abs(s.size - msz) / msz > 0.25 || s.wobble > 0.12) {
                ctx.marks.add(Mark(Mark.BOX, b.minOX.toFloat(), b.minOY.toFloat(), b.maxOX.toFloat(), b.maxOY.toFloat(), true))
            }
        } else {
            out.add(unknown(Metric.ROUNDNESS, "Замкнутых фигур меньше трёх — форму оценить нельзя."))
        }
        return out
    }

    // ───────────── волны ─────────────

    private fun waves(blobs: List<Blob>, ctx: Ctx): List<MetricResult> {
        val b = blobs.maxByOrNull { it.n } ?: return emptyList()
        val x0 = b.minX.toInt(); val x1 = b.maxX.toInt()
        val sum = DoubleArray(x1 - x0 + 1); val cnt = IntArray(x1 - x0 + 1)
        for (i in 0 until b.n) { val k = b.xs[i].toInt() - x0; sum[k] += b.ys[i]; cnt[k]++ }
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        for (k in sum.indices) if (cnt[k] > 0) { xs.add((x0 + k).toDouble()); ys.add(sum[k] / cnt[k]) }
        val why = "Волна не выделена: линия должна быть непрерывной и содержать не менее трёх периодов."
        if (ys.size < 30) return listOf(Metric.RHYTHM, Metric.HEIGHT, Metric.EVENNESS).map { unknown(it, why) }
        val r = max(1, ys.size / 80)
        val sm = DoubleArray(ys.size) { i -> var s = 0.0; var c = 0; for (k in max(0, i - r)..min(ys.size - 1, i + r)) { s += ys[k]; c++ }; s / c }
        val lo = sm.min(); val hi = sm.max()
        val prom = 0.25 * (hi - lo)
        // экстремумы с минимальной «значимостью»
        val ext = ArrayList<Pair<Int, Boolean>>() // индекс, максимум?
        var dirUp = true; var cand = 0
        for (i in 1 until sm.size) {
            if (dirUp) { if (sm[i] > sm[cand]) cand = i else if (sm[cand] - sm[i] > prom) { ext.add(cand to true); dirUp = false; cand = i } }
            else { if (sm[i] < sm[cand]) cand = i else if (sm[i] - sm[cand] > prom) { ext.add(cand to false); dirUp = true; cand = i } }
        }
        if (ext.size < 5) return listOf(Metric.RHYTHM, Metric.HEIGHT, Metric.EVENNESS).map { unknown(it, why) }
        val amps = (1 until ext.size).map { abs(sm[ext[it].first] - sm[ext[it - 1].first]) }
        val per = (2 until ext.size).map { xs[ext[it].first] - xs[ext[it - 2].first] }
        val ca = cv(amps); val cp = cv(per)
        val out = ArrayList<MetricResult>()
        out.add(make(Metric.RHYTHM, cp, 0.07, 0.30, per.size, 5, 3, "разброс периода ${pct(cp)}") { s ->
            when {
                s >= 80 -> "Ритм ровный: период волны повторяется."
                s >= 50 -> "Ритм заметно «плывёт» (период ±${pct(cp)})."
                else -> "Ритм неровный: волны то сжимаются, то растягиваются."
            }
        })
        out.add(make(Metric.HEIGHT, ca, 0.08, 0.30, amps.size, 5, 3, "разброс амплитуды ${pct(ca)}") { s ->
            if (s >= 80) "Высота волн одинаковая." else "Высота волн заметно меняется (${pct(ca)})."
        })
        val valleysX = ext.filter { !it.second }.map { xs[it.first] }; val valleysY = ext.filter { !it.second }.map { sm[it.first] }
        if (valleysX.size >= 3) {
            val (a, bb, rms) = fitLine(valleysX, valleysY)
            val e = rms / max(mean(amps), 1.0)
            ctx.line(valleysX.first(), a + bb * valleysX.first(), valleysX.last(), a + bb * valleysX.last(), e > 0.2)
            out.add(make(Metric.EVENNESS, e, 0.08, 0.35, valleysX.size, 5, 3, "отклонение ${pct(e)} амплитуды") { s ->
                if (s >= 80) "Волна идёт вдоль ровной линии." else "Волна уходит вверх или вниз от базовой линии."
            })
        }
        return out
    }

    // ───────────── спираль ─────────────

    private fun spiral(blobs: List<Blob>, ctx: Ctx): List<MetricResult> {
        val b = blobs.maxByOrNull { it.n } ?: return emptyList()
        val why = "Спираль не выделена или содержит слишком мало витков."
        val cy = b.ys.average().toFloat(); val cx = b.xs.average().toFloat()
        val rowTol = max(1f, b.h / 100f)
        val xs = ArrayList<Double>()
        for (i in 0 until b.n) if (abs(b.ys[i] - cy) <= rowTol) xs.add(b.xs[i].toDouble())
        xs.sort()
        val centers = ArrayList<Double>()
        var start = 0
        for (i in 1..xs.size) {
            if (i == xs.size || xs[i] - xs[i - 1] > 2.0) {
                if (i > start) centers.add((xs[start] + xs[i - 1]) / 2)
                start = i
            }
        }
        val right = centers.filter { it > cx }.sorted(); val left = centers.filter { it < cx }.sortedDescending()
        val gaps = ArrayList<Double>()
        for (i in 1 until right.size) gaps.add(right[i] - right[i - 1])
        for (i in 1 until left.size) gaps.add(left[i - 1] - left[i])
        if (gaps.size < 4) return listOf(unknown(Metric.SPACING, why))
        val c = cv(gaps)
        return listOf(make(Metric.SPACING, c, 0.12, 0.4, gaps.size, 6, 4, "разброс шага витков ${pct(c)}") { s ->
            if (s >= 80) "Витки спирали расположены равномерно." else "Расстояние между витками заметно меняется (${pct(c)})."
        })
    }
}
