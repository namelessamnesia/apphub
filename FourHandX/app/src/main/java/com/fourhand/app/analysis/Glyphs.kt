package com.fourhand.app.analysis

/** Штрих буквы: ломаная («L») или гладкая кривая через точки («S», Catmull-Rom). */
class Stroke(val smooth: Boolean, val pts: List<Pt>)

class Glyph(val id: String, val adv: Float, val strokes: List<Stroke>) {
    /** Штрихи в виде ломаных с шагом ≈ [step] единиц сетки (для рисования и анимации). */
    fun polylines(step: Float = 2f): List<List<Pt>> = strokes.map { Glyphs.sample(it, step) }
}

/**
 * Формат файла описан в docs/GLYPH_FORMAT.md. Парсер терпимо относится к пустым строкам и комментариям (#).
 * Сетка: верх заглавных y=0, верх строчных y=50, базовая линия y=100, низ выносных y=150.
 */
object Glyphs {
    fun parse(text: String): Map<String, Glyph> {
        val res = LinkedHashMap<String, Glyph>()
        var id: String? = null; var adv = 60f
        var strokes = ArrayList<Stroke>()
        fun flush() { val i = id; if (i != null && strokes.isNotEmpty()) res[i] = Glyph(i, adv, strokes) }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("G ")) {
                flush()
                val parts = line.split(Regex("\\s+"))
                id = parts.getOrNull(1); adv = 60f; strokes = ArrayList()
                for (p in parts.drop(2)) if (p.startsWith("adv=")) adv = p.removePrefix("adv=").toFloatOrNull() ?: 60f
            } else if (line.startsWith("S ") || line.startsWith("L ")) {
                val pts = ArrayList<Pt>()
                for (tok in line.substring(2).trim().split(Regex("\\s+"))) {
                    val xy = tok.split(",")
                    val x = xy.getOrNull(0)?.toFloatOrNull(); val y = xy.getOrNull(1)?.toFloatOrNull()
                    if (x != null && y != null) pts.add(Pt(x, y))
                }
                if (pts.size >= 2) strokes.add(Stroke(line[0] == 'S', pts))
            }
        }
        flush()
        return res
    }

    fun sample(s: Stroke, step: Float): List<Pt> {
        val p = s.pts
        val out = ArrayList<Pt>()
        if (!s.smooth || p.size < 3) {
            for (i in 0 until p.size - 1) {
                val a = p[i]; val b = p[i + 1]
                val d = kotlin.math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
                val n = kotlin.math.max(1, (d / step).toInt())
                for (k in 0 until n) { val t = k.toFloat() / n; out.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)) }
            }
            out.add(p.last())
            return out
        }
        for (i in 0 until p.size - 1) {
            val p0 = if (i == 0) p[0] else p[i - 1]; val p1 = p[i]; val p2 = p[i + 1]
            val p3 = if (i + 2 < p.size) p[i + 2] else p[p.size - 1]
            val d = kotlin.math.sqrt((p2.x - p1.x) * (p2.x - p1.x) + (p2.y - p1.y) * (p2.y - p1.y))
            val n = kotlin.math.max(2, (d / step).toInt())
            for (k in 0 until n) {
                val t = k.toFloat() / n; val t2 = t * t; val t3 = t2 * t
                fun c(a: Float, b: Float, cc: Float, dd: Float) =
                    0.5f * ((2 * b) + (-a + cc) * t + (2 * a - 5 * b + 4 * cc - dd) * t2 + (-a + 3 * b - 3 * cc + dd) * t3)
                out.add(Pt(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y)))
            }
        }
        out.add(p.last())
        return out
    }
}
