package com.fourhand.app.analysis

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Сравнение написанной буквы с эталоном.
 *
 * Метод: (1) оценка и снятие наклона, (2) нормировка по ограничивающему прямоугольнику (форма не зависит от размера),
 * (3) утончение до скелета (Zhang–Suen), (4) симметричное расстояние Chamfer между скелетом и эталонной осевой линией.
 * Chamfer по скелету устойчив к толщине линии и небольшим сдвигам; Hu-моменты и Template Matching плохо различают
 * буквы со сходным силуэтом (и/п, о/а), а Shape Context заметно тяжелее без выигрыша на таком размере.
 * Результат — ориентировочный: почерк индивидуален, допуск намеренно широкий, достоверность ограничена.
 */
object GlyphMatch {
    private const val N = 40

    class Result(val distance: Double, val similarity: Int, val slant: Double, val userHoles: Int, val tplHoles: Int, val aspectRatio: Double)

    fun analyze(blobs: List<List<Pair<Int, Int>>>, spec: Spec, notes: MutableList<String>): List<MetricResult> {
        val tpl = spec.template
        if (tpl == null || tpl.isEmpty()) return listOf(MetricResult(Metric.FORM_MATCH, null, 0f, "—", "Для этой буквы нет эталона штрихов."))
        val mx = blobs.maxOfOrNull { it.size } ?: 0
        val pts = ArrayList<Pair<Int, Int>>()
        val body = blobs.maxByOrNull { it.size } ?: emptyList()
        val left = body.minOfOrNull { it.first } ?: 0
        val right = body.maxOfOrNull { it.first } ?: 0
        val top = body.minOfOrNull { it.second } ?: 0
        val h = (body.maxOfOrNull { it.second } ?: top)-top
        val accents = blobs.filter { b ->
            b.size >= max(8,mx/700) && b.size < mx/2 &&
                b.all { it.second < top && it.second >= top-h*.7 && it.first in (left-h/4)..(right+h/2) }
        }
        for (b in blobs) if (b.size >= max(10, mx / 15) || b in accents) pts.addAll(b)
        val marks = tpl.drop(1).count { s -> s.isNotEmpty() && s.maxOf { it.y } < tpl.first().minOf { it.y } }
        val missing = marks > accents.size
        if (missing) notes.add("Проверьте верхнюю часть буквы. Видно отдельных знаков ${accents.size} из $marks. Возможно, деталь слилась с буквой или обрезана.")
        if (pts.size < 150) return listOf(MetricResult(Metric.FORM_MATCH, null, 0f, "—", "Буква слишком мала на снимке. Пишите крупно: примерно на половину ячейки или больше."))
        val r = compare(pts, tpl) ?: return listOf(MetricResult(Metric.FORM_MATCH, null, 0f, "—", "Не удалось выделить форму буквы."))
        val parts = ArrayList<String>()
        parts.add(when {
            r.similarity >= 80 -> "Структура буквы близка к эталону."
            r.similarity >= 55 -> "Структура буквы в целом совпадает с эталоном, но есть отличия в расположении элементов."
            else -> "Структура буквы заметно отличается от эталона."
        })
        if (r.userHoles != r.tplHoles) parts.add("Замкнутых контуров: у вас ${r.userHoles}, в эталоне ${r.tplHoles}.")
        if (r.aspectRatio > 1.35) parts.add("Буква шире эталона примерно в ${"%.1f".format(r.aspectRatio)} раза.")
        else if (r.aspectRatio < 0.74) parts.add("Буква уже эталона примерно в ${"%.1f".format(1 / r.aspectRatio)} раза.")
        parts.add("Оценка ориентировочная: у почерка может быть своя допустимая форма.")
        notes.add("Наклон буквы ≈ ${"%.0f".format(r.slant)}° снят перед сравнением.")
        val conf = min(0.7f, pts.size / 1500f)
        return listOf(MetricResult(Metric.FORM_MATCH, if (missing) min(70, r.similarity) else r.similarity, if (missing) min(.45f,conf) else conf, "расстояние до эталона ${"%.3f".format(r.distance)}", parts.joinToString(" ")))
    }

    private fun shearBest(pts: List<Pair<Int, Int>>): Double {
        var bestS = -1.0; var bestA = 0.0
        var a = -35.0
        val yc = pts.map { it.second }.average()
        while (a <= 35.0) {
            val t = tan(Math.toRadians(a))
            var mn = Double.MAX_VALUE; var mxv = -Double.MAX_VALUE
            for (p in pts) { val v = p.first + (p.second - yc) * t; if (v < mn) mn = v; if (v > mxv) mxv = v }
            val hist = IntArray((mxv - mn).toInt() + 2)
            for (p in pts) hist[(p.first + (p.second - yc) * t - mn).toInt()]++
            var s = 0.0; for (c in hist) s += c.toDouble() * c
            if (s > bestS) { bestS = s; bestA = a }
            a += 2.5
        }
        return bestA
    }

    /** Нормирует облако точек в сетку N×N: bbox → единичный квадрат. */
    private fun toGrid(xs: DoubleArray, ys: DoubleArray): BooleanArray {
        var x0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
        for (i in xs.indices) { x0 = min(x0, xs[i]); x1 = max(x1, xs[i]); y0 = min(y0, ys[i]); y1 = max(y1, ys[i]) }
        val g = BooleanArray(N * N)
        val w = max(1e-6, x1 - x0); val h = max(1e-6, y1 - y0)
        for (i in xs.indices) {
            val gx = min(N - 1, ((xs[i] - x0) / w * (N - 1)).toInt()); val gy = min(N - 1, ((ys[i] - y0) / h * (N - 1)).toInt())
            g[gy * N + gx] = true
        }
        return g
    }

    private fun close(g: BooleanArray): BooleanArray {
        val d = g.copyOf()
        for (y in 0 until N) for (x in 0 until N) if (g[y * N + x]) {
            for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy; if (xx in 0 until N && yy in 0 until N) d[yy * N + xx] = true }
        }
        return d
    }

    /** Утончение Zhang–Suen. */
    private fun thin(src: BooleanArray): BooleanArray {
        val g = src.copyOf()
        fun p(x: Int, y: Int) = if (x in 0 until N && y in 0 until N && g[y * N + x]) 1 else 0
        var changed = true
        while (changed) {
            changed = false
            for (step in 0 until 2) {
                val del = ArrayList<Int>()
                for (y in 0 until N) for (x in 0 until N) {
                    if (!g[y * N + x]) continue
                    val p2 = p(x, y - 1); val p3 = p(x + 1, y - 1); val p4 = p(x + 1, y); val p5 = p(x + 1, y + 1)
                    val p6 = p(x, y + 1); val p7 = p(x - 1, y + 1); val p8 = p(x - 1, y); val p9 = p(x - 1, y - 1)
                    val b = p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9
                    if (b < 2 || b > 6) continue
                    val seq = intArrayOf(p2, p3, p4, p5, p6, p7, p8, p9, p2)
                    var a = 0
                    for (k in 0 until 8) if (seq[k] == 0 && seq[k + 1] == 1) a++
                    if (a != 1) continue
                    if (step == 0) { if (p2 * p4 * p6 != 0 || p4 * p6 * p8 != 0) continue }
                    else { if (p2 * p4 * p8 != 0 || p2 * p6 * p8 != 0) continue }
                    del.add(y * N + x)
                }
                if (del.isNotEmpty()) { changed = true; for (i in del) g[i] = false }
            }
        }
        return g
    }

    private fun holes(g: BooleanArray): Int {
        val seen = BooleanArray(N * N)
        var n = 0
        val st = IntArray(N * N)
        for (s in 0 until N * N) {
            if (g[s] || seen[s]) continue
            var sp = 0; st[sp++] = s; seen[s] = true
            var touches = false; var area = 0
            while (sp > 0) {
                val i = st[--sp]; val x = i % N; val y = i / N
                area++
                if (x == 0 || y == 0 || x == N - 1 || y == N - 1) touches = true
                if (x > 0 && !g[i - 1] && !seen[i - 1]) { seen[i - 1] = true; st[sp++] = i - 1 }
                if (x < N - 1 && !g[i + 1] && !seen[i + 1]) { seen[i + 1] = true; st[sp++] = i + 1 }
                if (y > 0 && !g[i - N] && !seen[i - N]) { seen[i - N] = true; st[sp++] = i - N }
                if (y < N - 1 && !g[i + N] && !seen[i + N]) { seen[i + N] = true; st[sp++] = i + N }
            }
            if (!touches && area >= 6) n++
        }
        return n
    }

    private fun chamfer(a: BooleanArray, b: BooleanArray): Double {
        val pa = ArrayList<Int>(); val pb = ArrayList<Int>()
        for (i in 0 until N * N) { if (a[i]) pa.add(i); if (b[i]) pb.add(i) }
        if (pa.isEmpty() || pb.isEmpty()) return 1.0
        fun dir(p: List<Int>, q: List<Int>): Double {
            var s = 0.0
            for (i in p) {
                var m = Double.MAX_VALUE
                val x = i % N; val y = i / N
                for (j in q) { val dx = (x - j % N).toDouble(); val dy = (y - j / N).toDouble(); val d = dx * dx + dy * dy; if (d < m) m = d }
                s += sqrt(m)
            }
            return s / p.size / (N - 1)
        }
        return (dir(pa, pb) + dir(pb, pa)) / 2
    }

    fun compare(pts: List<Pair<Int, Int>>, tpl: List<List<Pt>>): Result? {
        val slant = shearBest(pts)
        val yc = pts.map { it.second }.average()
        val t = tan(Math.toRadians(slant))
        val ux = DoubleArray(pts.size) { pts[it].first + (pts[it].second - yc) * t }
        val uy = DoubleArray(pts.size) { pts[it].second.toDouble() }
        val ug = toGrid(ux, uy)
        // эталон: плотная выборка по осевой линии
        val tx = ArrayList<Double>(); val ty = ArrayList<Double>()
        for (s in tpl) for (p in s) { tx.add(p.x.toDouble()); ty.add(p.y.toDouble()) }
        if (tx.isEmpty()) return null
        val tg = toGrid(tx.toDoubleArray(), ty.toDoubleArray())
        val uSk = thin(close(ug))
        val tSk = thin(close(tg))
        val d = chamfer(uSk, tSk)
        val sim = score(d, 0.045, 0.14)
        val uw = (ux.max() - ux.min()); val uh = (uy.max() - uy.min())
        val tw = (tx.max() - tx.min()); val th = (ty.max() - ty.min())
        val asp = if (uh > 0 && th > 0 && tw > 0) (uw / uh) / (tw / th) else 1.0
        return Result(d, sim, slant, holes(close(close(ug))), holes(close(close(tg))), asp)
    }
}
