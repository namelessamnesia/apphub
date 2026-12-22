package com.fourhand.app.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.fourhand.app.analysis.Glyph
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Рукописные шрифты из assets/fonts (все под лицензией SIL OFL, тексты лицензий лежат рядом). */
object HandFonts {
    private val cache = HashMap<String, Typeface?>()
    @Synchronized
    fun get(ctx: Context, name: String): Typeface? = cache.getOrPut(name) {
        try { Typeface.createFromAsset(ctx.applicationContext.assets, "fonts/$name.ttf") } catch (e: Exception) { null }
    }
}

@Composable
fun SampleText(text: String, font: String, size: Int, modifier: Modifier = Modifier, color: Color = C.text, align: TextAlign = TextAlign.Center) {
    val ctx = LocalContext.current
    val family = remember(font) { HandFonts.get(ctx, font)?.let { FontFamily(it) } ?: FontFamily.Default }
    Text(
        text, modifier, color = color, fontSize = (size * C.scale).sp, textAlign = align, fontFamily = family,
        lineHeight = (size * C.scale * 1.35f).sp,
    )
}

// ───────────── анимация порядка штрихов ─────────────

/**
 * Буква по данным штрихов (glyphs/ru.txt): направляющие строки, штрихи по порядку с нумерацией,
 * «перо» движется по траектории. Наклон [slantDeg] применяется при отрисовке (в данных буква вертикальна).
 */
@Composable
fun GlyphView(g: Glyph, slantDeg: Float, animate: Boolean, modifier: Modifier = Modifier, pace: Int = 1) {
    val lines = remember(g) { g.polylines(2f) }
    val lens = remember(g) { lines.map { pl -> var s = 0f; for (i in 1 until pl.size) s += hypot(pl[i].x - pl[i - 1].x, pl[i].y - pl[i - 1].y); s } }
    val total = max(1f, lens.sum())
    var prog by remember(g, animate) { mutableStateOf(if (animate) 0f else 1f) }
    LaunchedEffect(g, animate, pace) {
        if (!animate) { prog = 1f; return@LaunchedEffect }
        val dur = ((1400 + total * 14) * listOf(1.6f, 1f, .65f)[pace.coerceIn(0, 2)]).toLong() * 1_000_000L
        val hold = 1_400_000_000L
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val e = (now - start) % (dur + hold)
            prog = if (e >= dur) 1f else e.toFloat() / dur
        }
    }
    val tanS = tan(Math.toRadians(slantDeg.toDouble())).toFloat()
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    val cText = C.text; val cAcc = C.accent; val cGold = C.gold; val cMuted = C.muted
    Canvas(modifier) {
        val s0 = 100f * tanS; val s1 = -50f * tanS
        val minShift = min(0f, min(s0, s1)); val maxShift = max(0f, max(s0, s1))
        val originU = -10f + minShift
        val uw = (g.adv + 10f) - (-10f) + (maxShift - minShift)
        val uh = 184f
        val sc = min(size.width / uw, size.height / uh)
        val padX = (size.width - uw * sc) / 2f; val padY = (size.height - uh * sc) / 2f
        fun px(x: Float, y: Float) = Offset((x + (100f - y) * tanS - originU) * sc + padX, (y + 24f) * sc + padY)
        for ((y, a) in listOf(0f to 0.10f, 50f to 0.16f, 100f to 0.34f, 150f to 0.10f)) {
            drawLine(cMuted.copy(alpha = a), Offset(0f, py(y, sc, padY)), Offset(size.width, py(y, sc, padY)), strokeWidth = if (y == 100f) 2f else 1f)
        }
        var remain = prog * total
        for ((si, pl) in lines.withIndex()) {
            if (remain <= 0f) break
            val path = Path()
            path.moveTo(px(pl[0].x, pl[0].y).x, px(pl[0].x, pl[0].y).y)
            var last = pl[0]
            var used = 0f
            for (i in 1 until pl.size) {
                val seg = hypot(pl[i].x - pl[i - 1].x, pl[i].y - pl[i - 1].y)
                if (remain - used >= seg) {
                    val q = px(pl[i].x, pl[i].y); path.lineTo(q.x, q.y); used += seg; last = pl[i]
                } else {
                    val t = if (seg > 0f) (remain - used) / seg else 0f
                    val x = pl[i - 1].x + (pl[i].x - pl[i - 1].x) * t; val y = pl[i - 1].y + (pl[i].y - pl[i - 1].y) * t
                    val q = px(x, y); path.lineTo(q.x, q.y); last = com.fourhand.app.analysis.Pt(x, y); used = remain
                    break
                }
            }
            val done = used >= lens[si] - 0.01f
            drawPath(path, if (done) cText else cAcc, style = Stroke(width = 4.2f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val st = px(pl[0].x, pl[0].y)
            drawCircle(cGold, radius = 6.5f * sc, center = st)
            drawIntoCanvas { c ->
                paint.color = (if (C.palette.light) Color.White else Color.Black).toArgb(); paint.textSize = 8.5f * sc
                c.nativeCanvas.drawText("${si + 1}", st.x, st.y + 3f * sc, paint)
            }
            if (!done) { val e = px(last.x, last.y); drawCircle(cGold, radius = 5f * sc, center = e) }
            remain -= lens[si]
        }
    }
}

private fun py(y: Float, sc: Float, padY: Float) = (y + 24f) * sc + padY

// ───────────── перья ─────────────

/** Рисует траекторию выбранным «пером». u — масштаб (px на условный dp). */
fun DrawScope.penStroke(pts: List<Offset>, pen: String, color: Color, u: Float) {
    if (pts.size < 2) return
    when (pen) {
        "broad30", "broad45" -> {
            val a = Math.toRadians(if (pen == "broad30") 30.0 else 45.0)
            val dx = cos(a).toFloat(); val dy = -sin(a).toFloat()
            val nib = 9f * u
            val dense = resample(pts, 1.2f * u)
            for (q in dense) drawLine(color, Offset(q.x - dx * nib / 2, q.y - dy * nib / 2), Offset(q.x + dx * nib / 2, q.y + dy * nib / 2), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
        }
        "pointed", "brush" -> {
            val thin = (if (pen == "brush") 1.6f else 1.0f) * u
            val thick = (if (pen == "brush") 7.5f else 5.0f) * u
            for (i in 1 until pts.size) {
                val a = pts[i - 1]; val b = pts[i]
                val len = hypot(b.x - a.x, b.y - a.y)
                if (len < 0.01f) continue
                val down = max(0f, (b.y - a.y) / len)
                drawLine(color, a, b, strokeWidth = thin + (thick - thin) * down * down, cap = StrokeCap.Round)
            }
        }
        else -> {
            val path = Path()
            path.moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
            drawPath(path, color, style = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun resample(p: List<Offset>, step: Float): List<Offset> {
    val out = ArrayList<Offset>()
    out.add(p[0])
    for (i in 1 until p.size) {
        val a = p[i - 1]; val b = p[i]
        val len = hypot(b.x - a.x, b.y - a.y)
        val n = max(1, (len / step).toInt())
        for (k in 1..n) { val t = k.toFloat() / n; out.add(Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)) }
    }
    return out
}

// ───────────── схемы базовых движений ─────────────

/** Траектории учебной схемы в пикселях области w×h. */
fun drillPaths(d: String, w: Float, h: Float): List<List<Offset>> {
    val res = ArrayList<List<Offset>>()
    val m = h * 0.12f
    val top = m; val bot = h - m; val mid = h / 2f
    when (d) {
        "lines_vertical" -> {
            val n = 9
            for (i in 0 until n) { val x = w * (0.08f + 0.84f * i / (n - 1)); res.add(listOf(Offset(x, top), Offset(x, bot))) }
        }
        "lines_slanted" -> {
            val n = 9; val sh = (bot - top) * 0.36f
            for (i in 0 until n) { val x = w * (0.1f + 0.78f * i / (n - 1)); res.add(listOf(Offset(x, bot), Offset(x + sh, top))) }
        }
        "lines_horizontal" -> {
            val n = 4
            for (i in 0 until n) { val y = h * (0.15f + 0.7f * i / (n - 1)); res.add(listOf(Offset(w * 0.06f, y), Offset(w * 0.94f, y))) }
        }
        "waves" -> {
            val pts = ArrayList<Offset>(); val periods = 6
            val steps = 240
            for (i in 0..steps) { val t = i.toFloat() / steps; pts.add(Offset(w * (0.05f + 0.9f * t), mid + (bot - top) * 0.36f * sin(2 * PI * periods * t).toFloat())) }
            res.add(pts)
        }
        "arcs" -> {
            val n = 6; val pts = ArrayList<Offset>()
            val seg = w * 0.9f / n
            for (k in 0 until n) for (i in 0..24) {
                val t = i / 24f
                pts.add(Offset(w * 0.05f + k * seg + seg * t, bot - (bot - top) * 0.85f * sin(PI * t).toFloat()))
            }
            res.add(pts)
        }
        "circles" -> {
            val n = 5; val r = min(w / n / 2.6f, (bot - top) / 2f)
            for (k in 0 until n) {
                val cx = w * (0.1f + 0.8f * k / (n - 1)); val pts = ArrayList<Offset>()
                for (i in 0..48) { val a = -PI / 2 + 2 * PI * i / 48 * 1.03; pts.add(Offset(cx + r * cos(a).toFloat(), mid + r * sin(a).toFloat())) }
                res.add(pts)
            }
        }
        "ovals" -> {
            val n = 5; val ry = (bot - top) / 2f; val rx = ry * 0.55f; val tilt = Math.toRadians(-22.0)
            for (k in 0 until n) {
                val cx = w * (0.1f + 0.8f * k / (n - 1)); val pts = ArrayList<Offset>()
                for (i in 0..48) {
                    val a = -PI / 2 + 2 * PI * i / 48 * 1.03
                    val x = rx * cos(a); val y = ry * sin(a)
                    pts.add(Offset(cx + (x * cos(tilt) - y * sin(tilt)).toFloat(), mid + (x * sin(tilt) + y * cos(tilt)).toFloat()))
                }
                res.add(pts)
            }
        }
        "loops", "chain" -> {
            val small = d == "chain"
            val turns = if (small) 8 else 5
            val ry = (bot - top) * (if (small) 0.22f else 0.45f)
            val pts = ArrayList<Offset>(); val step = w * 0.9f / turns
            val steps = turns * 40
            for (i in 0..steps) {
                val t = i.toFloat() / steps * turns * 2 * PI
                val x = w * 0.05f + step * (t / (2 * PI)).toFloat() - step * 0.55f * sin(t).toFloat()
                val y = mid - ry * cos(t).toFloat() * (if (small) 1f else 1.0f)
                pts.add(Offset(x, y))
            }
            res.add(pts)
        }
        "spiral" -> {
            val pts = ArrayList<Offset>(); val rMax = min(w * 0.45f, (bot - top) / 2f); val turns = 3.5
            for (i in 0..300) { val t = i / 300.0; val a = t * turns * 2 * PI; val r = rMax * t; pts.add(Offset(w / 2 + (r * cos(a)).toFloat(), mid + (r * sin(a)).toFloat())) }
            res.add(pts)
        }
        "zigzag" -> {
            val n = 8; val pts = ArrayList<Offset>()
            for (i in 0..n) pts.add(Offset(w * (0.06f + 0.88f * i / n), if (i % 2 == 0) bot else top))
            res.add(pts)
        }
        else -> { // ladder
            val n = 8
            res.add(listOf(Offset(w * 0.05f, top), Offset(w * 0.95f, top)))
            res.add(listOf(Offset(w * 0.05f, bot), Offset(w * 0.95f, bot)))
            for (i in 0 until n) { val x = w * (0.1f + 0.8f * i / (n - 1)); res.add(listOf(Offset(x, top), Offset(x, bot))) }
        }
    }
    return res
}

@Composable
fun DrillView(d: String, pen: String, modifier: Modifier = Modifier) {
    val cText = C.text; val cMuted = C.muted
    Canvas(modifier) {
        val u = size.height / 110f
        // направляющие: две линии строки
        drawLine(cMuted.copy(alpha = 0.18f), Offset(0f, size.height * 0.12f), Offset(size.width, size.height * 0.12f), strokeWidth = 1f)
        drawLine(cMuted.copy(alpha = 0.18f), Offset(0f, size.height * 0.88f), Offset(size.width, size.height * 0.88f), strokeWidth = 1f)
        for (p in drillPaths(d, size.width, size.height)) penStroke(p, pen, cText, u)
    }
}

// ───────────── образцы с дефектами ─────────────

/** Слово, написанное шрифтом: «хорошо» — целиком, «плохо» — по буквам с заданным дефектом. */
fun drawDefectSample(c: android.graphics.Canvas, tf: Typeface?, text: String, w: Float, h: Float, defect: String, bad: Boolean, color: Int, seed: Long) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.typeface = tf; p.color = color
    val base = h * 0.66f
    var size0 = h * 0.46f
    p.textSize = size0
    var total = p.measureText(text)
    if (total > w * 0.92f) { size0 *= w * 0.92f / total; p.textSize = size0; total = p.measureText(text) }
    if (!bad) { c.drawText(text, (w - total) / 2f, base, p); return }
    val rnd = java.util.Random(seed)
    val n = text.length
    var x = (w - total) / 2f
    for (i in 0 until n) {
        var size = size0; var dy = 0f; var sk = 0f; var extra = 0f
        val r = rnd.nextFloat() - 0.5f
        when (defect) {
            "height" -> size = size0 * (1f + r * 0.8f)
            "baseline" -> dy = r * size0 * 0.55f
            "slant" -> sk = r * 1.1f
            "spacing" -> extra = (r + 0.2f) * size0 * 0.7f
            "size" -> size = size0 * (0.6f + 0.95f * i / max(1, n - 1))
        }
        p.textSize = size
        val ch = text[i].toString()
        val adv = p.measureText(ch)
        c.save(); c.translate(x, base + dy); c.skew(-sk, 0f)
        c.drawText(ch, 0f, 0f, p)
        c.restore()
        x += adv + extra
    }
}

@Composable
fun DefectSample(text: String, defect: String, bad: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val tf = remember { HandFonts.get(ctx, "marck") }
    val col = C.text.toArgb()
    Canvas(modifier) {
        drawIntoCanvas { c -> drawDefectSample(c.nativeCanvas, tf, text, size.width, size.height, defect, bad, col, 7L) }
        drawLine(C.muted.copy(alpha = 0.25f), Offset(0f, size.height * 0.66f), Offset(size.width, size.height * 0.66f), strokeWidth = 1f)
    }
}
