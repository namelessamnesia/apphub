package com.example.neuplayer

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Темы по плакатам «Рыбы» и «Медуза»: две волны-перемотки и оформление экрана.

/** Четырёхлучевая искра: середина (x,y), вылет луча r. */
private fun Path.glint(x: Float, y: Float, r: Float) {
    moveTo(x, y - r)
    cubicTo(x, y, x, y, x + r * .7f, y)
    cubicTo(x, y, x, y, x, y + r)
    cubicTo(x, y, x, y, x - r * .7f, y)
    cubicTo(x, y, x, y, x, y - r)
    close()
}

/** Чешуйка: полукруг, обращённый вниз. shut = false — только дуга, без верхней черты. */
private fun Path.cup(x: Float, y: Float, r: Float, shut: Boolean) {
    moveTo(x - r, y)
    cubicTo(x - r, y + r * 1.333f, x + r, y + r * 1.333f, x + r, y)
    if (shut) close()
}

/** Миндалевидный глаз: ширина 2·rx, высота 2·ry. */
private fun Path.almond(x: Float, y: Float, rx: Float, ry: Float) {
    moveTo(x - rx, y)
    quadraticTo(x, y - 2f * ry, x + rx, y)
    quadraticTo(x, y + 2f * ry, x - rx, y)
    close()
}

/**
 * Перемотка «Чешуя» (тема «Рыбы»): ряды рыбьей чешуи, высота столбика — громкость трека.
 * Ближе к оси чешуя бирюзовая, дальше фиолетовая; на месте воспроизведения — розовая искра.
 */
internal fun DrawScope.scales(amps: FloatArray, est: Float, live: Float, t: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val cols = (w / (9f * d)).toInt().coerceAtLeast(6)
    val colW = w / cols
    val rr = colW / 2f
    val rows = (half / rr).toInt() + 1
    // [сыграно / не сыграно] × [у оси / середина / край]
    val fills = Array(6) { Path() }
    val edges = arrayOf(Path(), Path())
    for (k in -rows..rows) {
        val dist = abs(k) * rr
        val y = cy + k * rr - rr / 2f
        val band = ((dist / half) * 3f).toInt().coerceIn(0, 2)
        val odd = abs(k) % 2 == 1
        for (i in 0..cols) {
            val x = if (odd) i * colW else (i + 0.5f) * colW
            if (x - rr >= w) continue
            val a = amps[(x.coerceIn(0f, w) / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.05f, 1f)
            if (dist > a * half) continue
            val p = if (x <= px) 0 else 1
            fills[p * 3 + band].cup(x, y, rr, true)
            edges[p].cup(x, y, rr, false)
        }
    }
    clipRect(0f, 0f, w, h) {
        for (p in 0..1) {
            val al = if (p == 0) 1f else 0.32f
            for (b in 0..2) drawPath(fills[p * 3 + b], c.echo[b + 1], alpha = al)
            drawPath(edges[p], c.bg, alpha = if (p == 0) 0.9f else 0.6f, style = Stroke(1.1f * d))
        }
    }
    // искра на месте воспроизведения, рядом три мерцающие поменьше
    val rad = min(cy - d, 16f * d) * (0.85f + 0.3f * live.coerceIn(0f, 1f))
    drawCircle(c.danger, rad * 1.25f, Offset(px, cy), alpha = 0.18f)
    drawPath(Path().apply { glint(px, cy, rad * 1.25f) }, c.bg)
    drawPath(Path().apply { glint(px, cy, rad) }, c.danger)
    drawPath(Path().apply { glint(px, cy, rad * 0.45f) }, c.ink)
    val twinkle = floatArrayOf(-26f, -14f, 22f, 10f, 40f, -9f)
    for (j in 0..2) {
        val ph = sin(t * 2.4f + j * 2.1f) * 0.5f + 0.5f
        val gx = px + twinkle[j * 2] * d
        val gy = (cy + twinkle[j * 2 + 1] * d).coerceIn(4f * d, h - 4f * d)
        drawPath(Path().apply { glint(gx, gy, (1.5f + 2.5f * ph) * d) }, c.danger, alpha = 0.35f + 0.65f * ph)
    }
}

/**
 * Перемотка «Взгляд» (тема «Медуза»): растр из зелёных точек, как на постере. Сыгранная часть — круглые точки,
 * остальная — «+» вполсилы. На месте воспроизведения — белый глаз, он приоткрывается с громкостью.
 */
internal fun DrawScope.gaze(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val sp = 4.4f * d
    val cols = (w / sp).toInt().coerceAtLeast(8)
    val cw = w / cols
    val rows = (half / sp).toInt() + 1
    for (i in 0 until cols) {
        val x = (i + 0.5f) * cw
        val a = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.05f, 1f)
        val reach = a * half
        val played = x <= px
        val off = if (i % 2 == 0) -sp / 4f else sp / 4f // шахматный растр
        for (k in -rows..rows) {
            val y = cy + k * sp + off
            val dist = abs(y - cy)
            if (dist > reach) continue
            val f = 1f - dist / reach // 1 у оси, 0 на кончике
            val rad = sp * (0.1f + 0.4f * f)
            val col = if (f > 0.66f) c.echo[0] else if (f > 0.33f) c.echo[1] else c.echo[2]
            if (played) {
                drawCircle(col, rad, Offset(x, y))
            } else {
                val s = rad * 1.1f
                drawLine(col, Offset(x - s, y), Offset(x + s, y), 1f * d, alpha = 0.5f)
                drawLine(col, Offset(x, y - s), Offset(x, y + s), 1f * d, alpha = 0.5f)
            }
        }
    }
    val er = min(half * 1.0f, 15f * d)
    val ry = er * (0.34f + 0.26f * live.coerceIn(0f, 1f))
    drawCircle(c.accent, er * 1.5f, Offset(px, cy), alpha = 0.16f)
    drawPath(Path().apply { almond(px, cy, er * 1.18f, ry * 1.4f) }, c.bg)
    drawPath(Path().apply { almond(px, cy, er, ry) }, c.ink)
}

/**
 * Оформление экрана в темах «Рыбы» (зерно, фиолетовая пыль, розовые искры по краям)
 * и «Медуза» (плёночное зерно и светлая полоска слева с «+», как панель на постере). В остальных темах ничего не рисует.
 */
fun Modifier.zodiacFrame(): Modifier = drawWithCache {
    val d = density
    val w = size.width
    val h = size.height
    val r = java.util.Random(31)
    fun dot() = Offset(r.nextFloat() * w, r.nextFloat() * h)
    val fine = List(2400) { dot() }
    val flakes = List(220) { dot() }
    val sparks = Path()
    var y = 80f * d
    var n = 0
    while (y < h) {
        sparks.glint(if (n % 2 == 0) 6f * d else w - 6f * d, y, (3f + r.nextFloat() * 3.5f) * d)
        y += (70f + r.nextFloat() * 70f) * d
        n++
    }
    val marks = Path()
    var my = 40f * d
    while (my < h) {
        marks.moveTo(3f * d, my - 2f * d)
        marks.lineTo(3f * d, my + 2f * d)
        marks.moveTo(1f * d, my)
        marks.lineTo(5f * d, my)
        my += 72f * d
    }
    // «Михаил»: жёлтые узоры в углах и синие гравированные прожилки по бокам
    val corners = Path()
    for ((ox, oy) in listOf(2f * d to 34f * d, w - 2f * d to 34f * d, 2f * d to h - 2f * d, w - 2f * d to h - 2f * d)) {
        fun x(u: Float) = ox + u * 22f * d * (if (ox < w / 2) 1f else -1f)
        fun y(v: Float) = oy + v * 22f * d * (if (oy < h / 2) 1f else -1f)
        corners.moveTo(x(0f), y(0f))
        corners.lineTo(x(1f), y(0f))
        corners.cubicTo(x(.9f), y(.22f), x(.68f), y(.25f), x(.6f), y(.12f))
        corners.cubicTo(x(.62f), y(.42f), x(.4f), y(.5f), x(.28f), y(.28f))
        corners.cubicTo(x(.5f), y(.4f), x(.42f), y(.62f), x(.12f), y(.6f))
        corners.cubicTo(x(.25f), y(.68f), x(.22f), y(.9f), x(0f), y(1f))
        corners.close()
    }
    val veins = Path()
    for (k in 0..3) for (side in 0..1) {
        var vy = 0f
        while (vy <= h) {
            val off = (1f + k * 2.6f) * d + sin(vy / (26f * d) + k * 1.3f + side * 2f) * 2.2f * d
            val vx = if (side == 0) off else w - off
            if (vy == 0f) veins.moveTo(vx, vy) else veins.lineTo(vx, vy)
            vy += 6f * d
        }
    }
    // «Доре»: горизонтальный штрих, как небо на гравюрах, и бисер для рамки
    val hatch = Path()
    var hy = 0f
    while (hy < h) { hatch.moveTo(0f, hy); hatch.lineTo(w, hy); hy += 3f * d }
    val bead = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5f * d))
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        if (c.fx == "pisces") {
            drawPoints(fine, PointMode.Points, Color(0x24FFFFFF), strokeWidth = 1.1f * d)
            drawPoints(flakes, PointMode.Points, Color(0x557A56D0), strokeWidth = 1.8f * d, cap = StrokeCap.Round)
            drawPath(sparks, c.danger, alpha = 0.9f)
        } else if (c.fx == "medusa") {
            drawPoints(fine, PointMode.Points, Color(0x299CCB5A), strokeWidth = 1.2f * d)
            drawPoints(flakes, PointMode.Points, Color(0x40DAD7CE), strokeWidth = 1.6f * d, cap = StrokeCap.Round)
            drawRect(c.text, Offset.Zero, Size(6f * d, h), alpha = 0.92f)
            drawPath(marks, c.bg, style = Stroke(1.1f * d))
        } else if (c.fx == "kali") {
            drawPoints(fine, PointMode.Points, Color(0x30E4E3DD), strokeWidth = 1.2f * d)
            drawPoints(flakes, PointMode.Points, Color(0x8011141C), strokeWidth = 2f * d, cap = StrokeCap.Round)
            drawPath(sparks, c.ink, alpha = 0.7f)
        } else if (c.fx == "michael") {
            drawPoints(fine, PointMode.Points, Color(0x22F1DE9C), strokeWidth = 1.1f * d)
            drawPoints(flakes, PointMode.Points, Color(0x80000000), strokeWidth = 2.2f * d, cap = StrokeCap.Round)
            drawPath(veins, c.echo[2], alpha = 0.75f, style = Stroke(1.2f * d))
            drawPath(corners, c.ink)
        } else if (c.fx == "hermit") {
            hermitFrame()
        } else if (c.fx == "knight") {
            knightFrame()
        } else if (c.fx == "dore") {
            drawPath(hatch, c.text, alpha = 0.035f, style = Stroke(d))
            drawPoints(flakes, PointMode.Points, Color(0x59DAD7D0), strokeWidth = 1.3f * d, cap = StrokeCap.Round)
            // рамка, как вокруг буквицы: две линии, между ними бисер, по углам розетки
            drawRect(c.text, Offset(3f * d, 3f * d), Size(w - 6f * d, h - 6f * d), alpha = 0.6f, style = Stroke(d))
            drawRect(c.text, Offset(9f * d, 9f * d), Size(w - 18f * d, h - 18f * d), alpha = 0.35f, style = Stroke(0.7f * d))
            drawRect(c.text, Offset(6f * d, 6f * d), Size(w - 12f * d, h - 12f * d), alpha = 0.7f,
                style = Stroke(2.2f * d, cap = StrokeCap.Round, pathEffect = bead))
            for (ox in floatArrayOf(7f * d, w - 7f * d)) for (oy in floatArrayOf(7f * d, h - 7f * d)) {
                drawCircle(c.bg, 7f * d, Offset(ox, oy))
                drawCircle(c.text, 6f * d, Offset(ox, oy), alpha = 0.7f, style = Stroke(d))
                for (k in 0 until 8) {
                    val a = k * PI.toFloat() / 4f
                    drawCircle(c.text, 1.1f * d, Offset(ox + cos(a) * 3.4f * d, oy + sin(a) * 3.4f * d), alpha = 0.85f)
                }
            }
        }
    }
}

/** Череп без глазниц: середина (x,y), полуширина около r. */
private fun Path.skull(x: Float, y: Float, r: Float) {
    moveTo(x - r * .55f, y + r * .55f)
    cubicTo(x - r * 1.25f, y + r * .25f, x - r * 1.1f, y - r, x, y - r)
    cubicTo(x + r * 1.1f, y - r, x + r * 1.25f, y + r * .25f, x + r * .55f, y + r * .55f)
    lineTo(x + r * .42f, y + r * 1.05f)
    lineTo(x - r * .42f, y + r * 1.05f)
    close()
}

/**
 * Перемотка «Гирлянда» (тема «Кали»): зернистые столбики показывают громкость, по оси нанизаны черепа,
 * на месте воспроизведения трезубец (древко — общая черта позиции из `WaveSeek`).
 */
internal fun DrawScope.garland(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    fun amp(x: Float) = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.05f, 1f)
    val grainDots = PathEffect.dashPathEffect(floatArrayOf(0.1f, 3.6f * d))
    var x = 2f * d
    while (x < w) {
        val h = amp(x) * half
        val played = x <= px
        drawLine(if (played) c.echo[1] else c.echo[2], Offset(x, cy - h), Offset(x, cy + h),
            1.8f * d, StrokeCap.Round, grainDots, if (played) 0.85f else 0.6f)
        x += 3.6f * d
    }
    val n = (w / (20f * d)).toInt().coerceAtLeast(5)
    val step = w / n
    val rMax = min(step * 0.56f, half * 0.5f)
    drawLine(c.ink, Offset(0f, cy), Offset(w, cy), 1f * d, alpha = 0.5f)
    for (i in 0 until n) {
        val sx = (i + 0.5f) * step
        val r = rMax * (0.45f + 0.55f * amp(sx))
        val sy = cy + sin(i * 0.9f) * 2.5f * d
        val head = Path().apply { skull(sx, sy, r) }
        drawPath(head, c.bg, style = Stroke(2.4f * d))
        drawPath(head, if (sx <= px) c.ink else c.echo[2])
        drawCircle(c.echo[3], r * .28f, Offset(sx - r * .42f, sy + r * .08f))
        drawCircle(c.echo[3], r * .28f, Offset(sx + r * .42f, sy + r * .08f))
        drawCircle(c.echo[3], r * .13f, Offset(sx, sy + r * .52f))
    }
    val k = d * (1f + 0.15f * live.coerceIn(0f, 1f))
    val fork = Path().apply {
        moveTo(px - 8f * k, 6f * d)
        quadraticTo(px - 12f * k, 21f * d, px, 22f * d)
        quadraticTo(px + 12f * k, 21f * d, px + 8f * k, 6f * d)
        moveTo(px, 22f * d)
        lineTo(px, 3f * d)
    }
    drawPath(fork, c.bg, style = Stroke(5f * d, cap = StrokeCap.Round))
    drawPath(fork, c.ink, style = Stroke(2f * d, cap = StrokeCap.Round))
    drawPath(Path().apply { glint(px, 5f * d, 5f * d) }, c.ink)
}

/**
 * Перемотка «Крылья» (тема «Михаил»): перья от оси вверх и вниз, длина — громкость трека,
 * на месте воспроизведения меч в сиянии (середина клинка — общая черта позиции из `WaveSeek`).
 */
internal fun DrawScope.wings(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val n = (w / (7.5f * d)).toInt().coerceAtLeast(8)
    val step = w / n
    val m = (px / step).toInt().coerceIn(0, n)
    // от краёв к мечу, чтобы ближние перья ложились сверху
    for (i in (0 until m) + (n - 1 downTo m)) {
        val x = (i + 0.5f) * step
        val len = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.1f, 1f) * half
        val played = i < m
        val lean = if (played) -step * 1.3f else step * 1.3f
        for (s in floatArrayOf(-1f, 1f)) {
            val rise = s * len * (if (s < 0f) 1f else .8f)
            val feather = Path().apply {
                moveTo(x - step * .7f, cy)
                quadraticTo(x - step * .8f + lean * .4f, cy + rise * .75f, x + lean, cy + rise)
                quadraticTo(x + step * .9f + lean * .4f, cy + rise * .55f, x + step * .7f, cy)
                close()
            }
            drawPath(feather, if (played) c.echo[1] else c.echo[3])
            drawPath(feather, c.bg, style = Stroke(1f * d))
            drawLine(if (played) c.echo[0] else c.echo[2], Offset(x, cy), Offset(x + lean * .8f, cy + rise * .82f), 0.8f * d)
        }
    }
    val gy = 16f * d
    for (k in 0 until 16) {
        val a = k * PI.toFloat() / 8f + .2f
        val far = (if (k % 2 == 0) 18f else 13f) * d * (0.85f + 0.3f * live.coerceIn(0f, 1f))
        drawLine(c.ink, Offset(px + cos(a) * 7f * d, gy + sin(a) * 7f * d), Offset(px + cos(a) * far, gy + sin(a) * far), 0.8f * d, alpha = 0.7f)
    }
    val blade = Path().apply {
        moveTo(px - 2.8f * d, gy)
        lineTo(px + 2.8f * d, gy)
        lineTo(px, size.height - d)
        close()
    }
    drawPath(blade, c.bg, style = Stroke(3f * d))
    drawPath(blade, c.ink)
    val hilt = Path().apply {
        moveTo(px, 5f * d)
        lineTo(px, gy - d)
        moveTo(px - 10f * d, gy + 2f * d)
        quadraticTo(px, gy - 3f * d, px + 10f * d, gy + 2f * d)
    }
    drawPath(hilt, c.bg, style = Stroke(5f * d, cap = StrokeCap.Round))
    drawPath(hilt, c.ink, style = Stroke(2.2f * d, cap = StrokeCap.Round))
    drawCircle(c.ink, 2.5f * d, Offset(px, 4f * d))
}

/**
 * Перемотка «Эмпирей» (тема «Доре»): штрихи-дуги с общим центром в точке воспроизведения,
 * как круги ангелов на гравюре. Крайняя точка дуги стоит на своём месте трека, высота — громкость.
 */
internal fun DrawScope.empyrean(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val cy = size.height / 2f
    val half = cy - 3f * d
    val px = w * est
    val c = Look.colors
    val cut = PathEffect.dashPathEffect(floatArrayOf(9f * d, 1.5f * d, 3f * d, 1.5f * d))
    val n = (w / (5f * d)).toInt().coerceAtLeast(12)
    for (i in 0 until n) {
        val x = (i + 0.5f) * w / n
        val h = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.08f, 1f) * half
        val r = abs(x - px).coerceAtLeast(1f)
        val sweep = if (r <= h) 90f else asin(h / r) * 180f / PI.toFloat()
        val played = x <= px
        drawArc(
            if (played) c.ink else c.echo[2],
            startAngle = (if (played) 180f else 0f) - sweep, sweepAngle = 2f * sweep, useCenter = false,
            topLeft = Offset(px - r, cy - r), size = Size(2f * r, 2f * r),
            alpha = (1f - 0.3f * r / w).coerceIn(0f, 1f),
            style = Stroke((if (i % 2 == 0) 1.7f else 1f) * d, pathEffect = cut)
        )
    }
    // сияние в центре
    val o = Offset(px, cy)
    val glow = (10f + 6f * live.coerceIn(0f, 1f)) * d
    drawCircle(Brush.radialGradient(listOf(c.ink, c.ink.copy(alpha = 0.35f), Color.Transparent), o, glow * 1.7f), glow * 1.7f, o)
    for (k in 0 until 28) {
        val a = k * PI.toFloat() / 14f
        val len = glow * (if (k % 4 == 0) 2.2f else if (k % 2 == 0) 1.6f else 1.1f)
        drawLine(c.ink, o, Offset(px + cos(a) * len, cy + sin(a) * len), 0.7f * d, alpha = 0.85f)
    }
    drawCircle(c.ink, 4.5f * d, o)
}
