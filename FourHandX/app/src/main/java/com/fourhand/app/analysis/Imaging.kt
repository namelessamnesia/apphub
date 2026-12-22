package com.fourhand.app.analysis

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Базовая обработка изображений без зависимостей от Android: работает и в приложении, и в JVM-тестах.
 * Яркость хранится в FloatArray, значения 0..255 (0 — чёрный).
 */
class Gray(val w: Int, val h: Int, val d: FloatArray) {
    operator fun get(x: Int, y: Int): Float = d[y * w + x]

    fun bilinear(x: Float, y: Float): Float {
        val xx = x.coerceIn(0f, (w - 1).toFloat())
        val yy = y.coerceIn(0f, (h - 1).toFloat())
        val x0 = xx.toInt(); val y0 = yy.toInt()
        val x1 = min(x0 + 1, w - 1); val y1 = min(y0 + 1, h - 1)
        val fx = xx - x0; val fy = yy - y0
        val a = d[y0 * w + x0] * (1 - fx) + d[y0 * w + x1] * fx
        val b = d[y1 * w + x0] * (1 - fx) + d[y1 * w + x1] * fx
        return a * (1 - fy) + b * fy
    }

    companion object {
        /** Яркость из пикселей ARGB (как в Bitmap.getPixels). */
        fun fromArgb(w: Int, h: Int, argb: IntArray): Gray {
            val o = FloatArray(w * h)
            for (i in o.indices) {
                val p = argb[i]
                val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
                o[i] = 0.299f * r + 0.587f * g + 0.114f * b
            }
            return Gray(w, h, o)
        }
    }
}

class Pt(val x: Float, val y: Float)

object Imaging {

    private fun integral(g: Gray): DoubleArray {
        val w = g.w; val h = g.h
        val s = DoubleArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var row = 0.0
            for (x in 0 until w) {
                row += g.d[y * w + x]
                s[(y + 1) * (w + 1) + (x + 1)] = s[y * (w + 1) + (x + 1)] + row
            }
        }
        return s
    }

    private fun rectMean(s: DoubleArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int): Float {
        // [x0,x1) × [y0,y1)
        val a = s[y1 * (w + 1) + x1] - s[y0 * (w + 1) + x1] - s[y1 * (w + 1) + x0] + s[y0 * (w + 1) + x0]
        return (a / ((x1 - x0).toDouble() * (y1 - y0))).toFloat()
    }

    fun boxBlur(g: Gray, r: Int): Gray {
        if (r <= 0) return g
        val s = integral(g)
        val o = FloatArray(g.w * g.h)
        for (y in 0 until g.h) {
            val y0 = max(0, y - r); val y1 = min(g.h, y + r + 1)
            for (x in 0 until g.w) {
                o[y * g.w + x] = rectMean(s, g.w, max(0, x - r), y0, min(g.w, x + r + 1), y1)
            }
        }
        return Gray(g.w, g.h, o)
    }

    /** Уменьшение усреднением по площади: размер делится на f (f >= 1). */
    fun downscale(g: Gray, f: Float): Gray {
        if (f <= 1.0001f) return g
        val nw = max(1, (g.w / f).toInt()); val nh = max(1, (g.h / f).toInt())
        val s = integral(g)
        val o = FloatArray(nw * nh)
        for (y in 0 until nh) {
            val y0 = min(g.h - 1, floor(y * f).toInt()); val y1 = max(y0 + 1, min(g.h, ceil((y + 1) * f).toInt()))
            for (x in 0 until nw) {
                val x0 = min(g.w - 1, floor(x * f).toInt()); val x1 = max(x0 + 1, min(g.w, ceil((x + 1) * f).toInt()))
                o[y * nw + x] = rectMean(s, g.w, x0, y0, x1, y1)
            }
        }
        return Gray(nw, nh, o)
    }

    fun limitSide(g: Gray, maxSide: Int): Gray {
        val m = max(g.w, g.h)
        return if (m <= maxSide) g else downscale(g, m.toFloat() / maxSide)
    }

    private fun maxFilter(g: Gray, r: Int): Gray {
        val tmp = FloatArray(g.w * g.h)
        for (y in 0 until g.h) for (x in 0 until g.w) {
            var m = 0f
            for (k in max(0, x - r)..min(g.w - 1, x + r)) m = max(m, g.d[y * g.w + k])
            tmp[y * g.w + x] = m
        }
        val o = FloatArray(g.w * g.h)
        for (y in 0 until g.h) for (x in 0 until g.w) {
            var m = 0f
            for (k in max(0, y - r)..min(g.h - 1, y + r)) m = max(m, tmp[k * g.w + x])
            o[y * g.w + x] = m
        }
        return Gray(g.w, g.h, o)
    }

    private fun upscale(s: Gray, w: Int, h: Int): Gray {
        val o = FloatArray(w * h)
        val kx = s.w.toFloat() / w; val ky = s.h.toFloat() / h
        for (y in 0 until h) for (x in 0 until w) {
            o[y * w + x] = s.bilinear((x + 0.5f) * kx - 0.5f, (y + 0.5f) * ky - 0.5f)
        }
        return Gray(w, h, o)
    }

    /** Оценка освещённости листа без чернил (закрытие по максимуму + размытие в уменьшенном масштабе). */
    fun background(g: Gray): Gray {
        val f = max(1f, max(g.w, g.h) / 200f)
        val s = downscale(g, f)
        val bl = boxBlur(maxFilter(s, 2), 2)
        return upscale(bl, g.w, g.h)
    }

    /** Выравнивание освещения: тени и градиенты исчезают, бумага ≈ 255. */
    fun flatten(g: Gray): Gray {
        val bg = background(g)
        val o = FloatArray(g.d.size)
        for (i in o.indices) o[i] = (g.d[i] / max(bg.d[i], 30f) * 255f).coerceIn(0f, 255f)
        return Gray(g.w, g.h, o)
    }

    fun percentile(g: Gray, p: Float): Float {
        val hist = IntArray(256)
        for (v in g.d) hist[v.toInt().coerceIn(0, 255)]++
        val target = (g.d.size * p).toLong()
        var acc = 0L
        for (i in 0..255) { acc += hist[i]; if (acc >= target) return i.toFloat() }
        return 255f
    }

    /** Порог Оцу по гистограмме (середина между средними двух классов — устойчиво на двухуровневых изображениях); возвращает порог и разницу средних. */
    fun otsu(g: Gray): Pair<Float, Float> {
        val hist = IntArray(256)
        for (v in g.d) hist[v.toInt().coerceIn(0, 255)]++
        val total = g.d.size.toDouble()
        var sumAll = 0.0
        for (i in 0..255) sumAll += i.toDouble() * hist[i]
        var wB = 0.0; var sumB = 0.0; var best = -1.0; var thr = 128f; var gap = 0f
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0.0) continue
            val wF = total - wB
            if (wF == 0.0) break
            sumB += t.toDouble() * hist[t]
            val mB = sumB / wB; val mF = (sumAll - sumB) / wF
            val between = wB * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; thr = ((mB + mF) / 2).toFloat(); gap = (mF - mB).toFloat() }
        }
        return Pair(thr, gap)
    }

    /**
     * Бинаризация выровненного изображения. true = чернила.
     * [strict] — линованная/клетчатая бумага: порог ниже, чтобы светлая разлиновка не попадала в чернила.
     */
    fun binarize(flat: Gray, strict: Boolean): BooleanArray {
        val (t0, gap) = otsu(flat)
        var t = t0
        if (gap < 60f) t = min(t, 0.72f * 255f)   // очень слабый контраст: Оцу ненадёжен
        t = min(t, 0.80f * 255f)
        if (strict) t = min(t, 0.62f * 255f)
        val m = BooleanArray(flat.d.size)
        for (i in m.indices) m[i] = flat.d[i] < t
        return m
    }

    // ───────────── компоненты связности ─────────────

    class Comp(val id: Int) {
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxX = -1; var maxY = -1
        var area = 0; var sx = 0L; var sy = 0L
        val w get() = maxX - minX + 1
        val h get() = maxY - minY + 1
        val cx get() = sx.toDouble() / area
        val cy get() = sy.toDouble() / area
    }

    class Labels(val w: Int, val h: Int, val lab: IntArray, val comps: List<Comp>)

    /** Разметка 8-связных компонент (два прохода, union-find). */
    fun label(mask: BooleanArray, w: Int, h: Int): Labels {
        val lab = IntArray(w * h)
        var parent = IntArray(1024)
        var next = 1
        fun find(a: Int): Int { var x = a; while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x] }; return x }
        fun union(a: Int, b: Int) { val ra = find(a); val rb = find(b); if (ra != rb) { if (ra < rb) parent[rb] = ra else parent[ra] = rb } }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (!mask[i]) continue
            var l = 0
            fun take(nx: Int, ny: Int) {
                if (nx < 0 || nx >= w || ny < 0) return
                val v = lab[ny * w + nx]
                if (v == 0) return
                if (l == 0) l = v else if (l != v) union(l, v)
            }
            take(x - 1, y); take(x - 1, y - 1); take(x, y - 1); take(x + 1, y - 1)
            if (l == 0) {
                if (next >= parent.size) parent = parent.copyOf(parent.size * 2)
                parent[next] = next; l = next; next++
            }
            lab[i] = l
        }
        val remap = IntArray(next)
        var n = 0
        for (k in 1 until next) { if (find(k) == k) { n++; remap[k] = n } }
        val comps = ArrayList<Comp>(n)
        for (k in 1..n) comps.add(Comp(k))
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val v = lab[i]
            if (v == 0) continue
            val id = remap[find(v)]
            lab[i] = id
            val c = comps[id - 1]
            c.area++; c.sx += x; c.sy += y
            if (x < c.minX) c.minX = x; if (x > c.maxX) c.maxX = x
            if (y < c.minY) c.minY = y; if (y > c.maxY) c.maxY = y
        }
        return Labels(w, h, lab, comps)
    }

    // ───────────── перспектива ─────────────

    /** Решает 8×8 методом Гаусса; возвращает h0..h7 (h8 = 1) для отображения «выход → исходник». */
    fun homography(dst: Array<Pt>, src: Array<Pt>): DoubleArray? {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val u = dst[i].x.toDouble(); val v = dst[i].y.toDouble()
            val x = src[i].x.toDouble(); val y = src[i].y.toDouble()
            a[2 * i] = doubleArrayOf(u, v, 1.0, 0.0, 0.0, 0.0, -u * x, -v * x, x)
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, u, v, 1.0, -u * y, -v * y, y)
        }
        for (c in 0 until 8) {
            var p = c
            for (r in c + 1 until 8) if (abs(a[r][c]) > abs(a[p][c])) p = r
            if (abs(a[p][c]) < 1e-10) return null
            val t = a[c]; a[c] = a[p]; a[p] = t
            for (r in 0 until 8) {
                if (r == c) continue
                val f = a[r][c] / a[c][c]
                for (k in c until 9) a[r][k] -= f * a[c][k]
            }
        }
        return DoubleArray(8) { a[it][8] / a[it][it] }
    }

    /** Исправление перспективы: углы в порядке ЛВ, ПВ, ПН, ЛН (в пикселях исходника). */
    fun warp(g: Gray, c: Array<Pt>, maxSide: Int = 1600): Gray? {
        fun dist(a: Pt, b: Pt) = sqrt(((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y)).toDouble()).toFloat()
        var ow = max(dist(c[0], c[1]), dist(c[3], c[2]))
        var oh = max(dist(c[0], c[3]), dist(c[1], c[2]))
        if (ow < 16f || oh < 16f) return null
        val k = min(1f, maxSide / max(ow, oh))
        ow *= k; oh *= k
        val W = max(2, ow.toInt()); val H = max(2, oh.toInt())
        val dst = arrayOf(Pt(0f, 0f), Pt(W - 1f, 0f), Pt(W - 1f, H - 1f), Pt(0f, H - 1f))
        val hm = homography(dst, c) ?: return null
        val o = FloatArray(W * H)
        for (y in 0 until H) for (x in 0 until W) {
            val den = hm[6] * x + hm[7] * y + 1.0
            val sx = ((hm[0] * x + hm[1] * y + hm[2]) / den).toFloat()
            val sy = ((hm[3] * x + hm[4] * y + hm[5]) / den).toFloat()
            o[y * W + x] = if (sx < -1 || sy < -1 || sx > g.w || sy > g.h) 255f else g.bilinear(sx, sy)
        }
        return Gray(W, H, o)
    }

    /** Поворот на угол (градусы, по часовой в координатах экрана), пустое место заполняется белым. */
    fun rotate(g: Gray, deg: Float): Gray {
        val a = Math.toRadians(deg.toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        val cx = (g.w - 1) / 2f; val cy = (g.h - 1) / 2f
        val o = FloatArray(g.w * g.h)
        for (y in 0 until g.h) for (x in 0 until g.w) {
            val dx = x - cx; val dy = y - cy
            val sx = cx + dx * ca + dy * sa
            val sy = cy - dx * sa + dy * ca
            o[y * g.w + x] = if (sx < 0 || sy < 0 || sx > g.w - 1 || sy > g.h - 1) 255f else g.bilinear(sx, sy)
        }
        return Gray(g.w, g.h, o)
    }

    /**
     * Поиск листа на снимке: светлая область, четыре крайние точки.
     * Возвращает углы ЛВ, ПВ, ПН, ЛН или null, если лист не выделился уверенно.
     */
    fun detectPage(g: Gray): Array<Pt>? {
        val f = max(1f, max(g.w, g.h) / 200f)
        val s = boxBlur(downscale(g, f), 1)
        val (t, gap) = otsu(s)
        if (gap < 35f) return null
        val bright = BooleanArray(s.d.size) { s.d[it] > t }
        val lb = label4(bright, s.w, s.h)
        val best = lb.comps.maxByOrNull { it.area } ?: return null
        val frac = best.area.toFloat() / (s.w * s.h)
        if (frac < 0.25f || frac > 0.97f) return null
        var tl = Pt(0f, 0f); var tr = tl; var br = tl; var bl = tl
        var vTl = Float.MAX_VALUE; var vBr = -Float.MAX_VALUE; var vTr = -Float.MAX_VALUE; var vBl = Float.MAX_VALUE
        for (y in 0 until s.h) for (x in 0 until s.w) {
            if (lb.lab[y * s.w + x] != best.id) continue
            val p = x + y; val q = x - y
            if (p < vTl) { vTl = p.toFloat(); tl = Pt(x.toFloat(), y.toFloat()) }
            if (p > vBr) { vBr = p.toFloat(); br = Pt(x.toFloat(), y.toFloat()) }
            if (q > vTr) { vTr = q.toFloat(); tr = Pt(x.toFloat(), y.toFloat()) }
            if (q < vBl) { vBl = q.toFloat(); bl = Pt(x.toFloat(), y.toFloat()) }
        }
        fun up(p: Pt) = Pt((p.x + 0.5f) * f, (p.y + 0.5f) * f)
        val res = arrayOf(up(tl), up(tr), up(br), up(bl))
        // вырожденный четырёхугольник (площадь мала) — отказ
        var area = 0f
        for (i in 0 until 4) { val a = res[i]; val b = res[(i + 1) % 4]; area += a.x * b.y - b.x * a.y }
        return if (abs(area) / 2f < 0.2f * g.w * g.h) null else res
    }

    private fun label4(mask: BooleanArray, w: Int, h: Int): Labels {
        // 4-связность через заливку: достаточно для выделения листа
        val lab = IntArray(w * h)
        val comps = ArrayList<Comp>()
        val stack = IntArray(w * h)
        for (s0 in 0 until w * h) {
            if (!mask[s0] || lab[s0] != 0) continue
            val c = Comp(comps.size + 1); comps.add(c)
            var sp = 0; stack[sp++] = s0; lab[s0] = c.id
            while (sp > 0) {
                val i = stack[--sp]; val x = i % w; val y = i / w
                c.area++; c.sx += x; c.sy += y
                if (x < c.minX) c.minX = x; if (x > c.maxX) c.maxX = x
                if (y < c.minY) c.minY = y; if (y > c.maxY) c.maxY = y
                if (x > 0 && mask[i - 1] && lab[i - 1] == 0) { lab[i - 1] = c.id; stack[sp++] = i - 1 }
                if (x < w - 1 && mask[i + 1] && lab[i + 1] == 0) { lab[i + 1] = c.id; stack[sp++] = i + 1 }
                if (y > 0 && mask[i - w] && lab[i - w] == 0) { lab[i - w] = c.id; stack[sp++] = i - w }
                if (y < h - 1 && mask[i + w] && lab[i + w] == 0) { lab[i + w] = c.id; stack[sp++] = i + w }
            }
        }
        return Labels(w, h, lab, comps)
    }
}
