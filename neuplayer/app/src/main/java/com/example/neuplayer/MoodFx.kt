package com.example.neuplayer

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Темы «Страх · прибой», «Страх · холмы», «Ведьма», «Пратт» и «Inferno» (Boards of Canada):
// четыре волны-перемотки и рамка экрана. Всё рисуется только цветами текущей темы.

/** Гарнитура для волны «Страх»: та же, что у шрифта «Фрактура» (латиница — UnifrakturCook). Грузится один раз. */
object MoodFx {
    @Volatile
    var face: Typeface = Typeface.SERIF

    fun init(ctx: Context) {
        try {
            face = ctx.applicationContext.resources.getFont(R.font.fraktur)
        } catch (e: Exception) {
            // останется системная с засечками
        }
    }
}

/** Общие буферы: рисование идёт по одному кадру за раз, поэтому память на каждый кадр не выделяется. */
private object Mx {
    val outer = Path()
    val inner = Path()
    val under = Path()
    val fills = Array(6) { Path() }
    val flower = Path()
    val core = Path()
}

private val SIDES = intArrayOf(-1, 1)

/** Устойчивый «шум» 0..1 по двум числам: одинаковый на каждом кадре, поэтому ничего не мерцает само по себе. */
private fun mh(a: Int, b: Int): Float {
    var x = a * 374761393 + b * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

private fun Float.clamp01(): Float = coerceIn(0f, 1f)

/** Размер меток относительно высоты волны на плеере (96 dp): в образце меню они мельче, чтобы не закрывать его целиком. */
private fun DrawScope.markK(): Float = (size.height / (96f * density)).coerceIn(0.4f, 1f)

// ── Страх: буквы «Fear is a Liar» вместо столбиков ──

private const val FEAR_TEXT = "Fear is a Liar. "
private val fearPaint = android.graphics.Paint().apply { isAntiAlias = true }
private val fearBox = android.graphics.Rect()
private val fearAdv = FloatArray(FEAR_TEXT.length)

/**
 * Перемотка «Страх» (плакат «Fear is a Liar»): надпись из плаката набрана по оси, высота каждой буквы —
 * громкость трека; внизу бледное отражение. Пройденная часть красная, остальная приглушена,
 * три точки «• • •» ведут по треку.
 */
internal fun DrawScope.fearLetters(amps: FloatArray, est: Float, live: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = (cy - 4f * d).coerceAtLeast(2f)
    val px = w * est
    val c = Look.colors
    val red = c.accent.toArgb()
    val mist = c.accent2.toArgb()
    drawIntoCanvas { cv ->
        val cn = cv.nativeCanvas
        val p = fearPaint
        p.typeface = MoodFx.face
        p.textSize = h * 0.3f
        p.getTextBounds("F", 0, 1, fearBox)
        val capH = fearBox.height().toFloat().coerceAtLeast(1f)
        p.getTextWidths(FEAR_TEXT, fearAdv)
        var x = 0f
        var k = 0
        while (x < w) {
            val i = k % FEAR_TEXT.length
            val adv = fearAdv[i].coerceAtLeast(1f)
            if (FEAR_TEXT[i] != ' ') {
                val mid = x + adv / 2f
                val a = amps[(mid / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.06f, 1f)
                val s = half * a / capH
                val played = mid <= px
                cn.save()
                cn.translate(x, cy)
                cn.scale(1f, s)
                p.color = red
                p.alpha = if (played) 255 else 80
                cn.drawText(FEAR_TEXT, i, i + 1, 0f, 0f, p)
                cn.restore()
                cn.save()
                cn.translate(x, cy)
                cn.scale(1f, -s * 0.7f)
                p.color = mist
                p.alpha = if (played) 120 else 40
                cn.drawText(FEAR_TEXT, i, i + 1, 0f, 0f, p)
                cn.restore()
            }
            x += adv
            k++
        }
    }
    val mk = markK()
    val r = 2.3f * d * mk * (0.85f + 0.3f * live.clamp01())
    for (j in -1..1) {
        val y = cy + j * half * 0.55f
        drawCircle(c.bg, r + 1.6f * d * mk, Offset(px, y))
        drawCircle(c.ink, r, Offset(px, y))
    }
}

// ── Чаща: стволы в тумане и светящиеся глаза ──

private val WOODS_CUTS = floatArrayOf(0f, 0.45f, 0.8f, 1f)
private val WOODS_ALPHA = floatArrayOf(1f, 0.55f, 0.22f)

/**
 * Перемотка «Чаща» (плакат «The Witch»): тонкие стволы в тумане, высота — громкость трека; у оси они плотнее,
 * к краям тают. В темноте впереди мерцают глаза, на месте воспроизведения — пара ярких.
 */
internal fun DrawScope.woodsWave(amps: FloatArray, est: Float, live: Float, t: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = (cy - 3f * d).coerceAtLeast(2f)
    val px = w * est
    val c = Look.colors
    val mk = markK()
    drawRect(c.echo[2], Offset(0f, cy - 3f * d), Size(w, 6f * d), alpha = 0.1f)
    val n = (w / (6.5f * d)).toInt().coerceAtLeast(10)
    val step = w / n
    for (i in 0 until n) {
        val x = (i + 0.5f) * step
        val a = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.05f, 1f)
        val len = half * a.pow(1.15f)
        val wd = (0.9f + 1.7f * mh(i, 1)) * d
        val played = x <= px
        val col = if (played) c.echo[1] else c.echo[2]
        val base = if (played) 1f else 0.55f
        for (j in 0..2) {
            val r0 = len * WOODS_CUTS[j]
            val r1 = len * WOODS_CUTS[j + 1]
            val al = base * WOODS_ALPHA[j]
            drawLine(col, Offset(x, cy - r1), Offset(x, cy - r0), wd, alpha = al)
            drawLine(col, Offset(x, cy + r0), Offset(x, cy + r1), wd, alpha = al)
        }
    }
    for (k in 0 until 6) {
        val ex = (0.06f + 0.88f * mh(k, 11)) * w
        val ey = cy + (mh(k, 29) - 0.5f) * 2f * half * 0.85f
        if (((t * 0.31f + k * 0.37f) % 1f) > 0.9f) continue // моргнул
        val ahead = ex > px
        val al = if (ahead) 0.55f + 0.35f * sin(t * 1.9f + k * 2.3f) else 0.18f
        for (s in SIDES) {
            drawCircle(c.ink, 2.8f * d * mk, Offset(ex + s * 3.2f * d * mk, ey), alpha = al * 0.2f)
            drawCircle(c.ink, 1.15f * d * mk, Offset(ex + s * 3.2f * d * mk, ey), alpha = al)
        }
    }
    val er = 2.4f * d * mk * (0.85f + 0.3f * live.clamp01())
    for (s in SIDES) {
        val ex = px + s * 6f * d * mk
        drawCircle(c.ink, er * 3.2f, Offset(ex, cy), alpha = 0.18f)
        drawCircle(c.bg, er * 1.5f, Offset(ex, cy))
        drawCircle(c.ink, er, Offset(ex, cy))
    }
}

// ── Витраж: стрельчатые окна и звезда ──

/** Стрельчатая арка с основанием на (x, y): sgn = −1 — вверх, +1 — вниз (отражение). */
private fun Path.pointedArch(x: Float, y: Float, bw: Float, hgt: Float, sgn: Float) {
    moveTo(x - bw, y)
    lineTo(x - bw, y + sgn * hgt * 0.55f)
    quadraticTo(x - bw, y + sgn * hgt * 0.9f, x, y + sgn * hgt)
    quadraticTo(x + bw, y + sgn * hgt * 0.9f, x + bw, y + sgn * hgt * 0.55f)
    lineTo(x + bw, y)
}

/**
 * Перемотка «Витраж» (афиша Jessica Pratt): ряд стрельчатых окон, высота — громкость трека; на громких местах
 * внутри второе, меньшее. Под осью они отражаются, как море в окне афиши. Звезда с лучами ведёт по треку.
 */
internal fun DrawScope.lancetWave(amps: FloatArray, est: Float, live: Float, t: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = (cy - 3f * d).coerceAtLeast(2f)
    val px = w * est
    val c = Look.colors
    val n = (w / (11f * d)).toInt().coerceAtLeast(6)
    val step = w / n
    Mx.outer.reset()
    Mx.inner.reset()
    Mx.under.reset()
    for (i in 0 until n) {
        val x = (i + 0.5f) * step
        val a = amps[(x / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.05f, 1f)
        val hgt = 5f * d + (half - 5f * d).coerceAtLeast(0f) * a.pow(1.15f)
        val bw = step * 0.38f
        Mx.outer.pointedArch(x, cy, bw, hgt, -1f)
        Mx.under.pointedArch(x, cy, bw, hgt * 0.7f, 1f)
        if (a > 0.45f) Mx.inner.pointedArch(x, cy, bw * 0.5f, hgt * 0.62f, -1f)
    }
    val line = Stroke(1.1f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)
    for (part in 0..1) {
        val al = if (part == 0) 1f else 0.32f
        clipRect(left = if (part == 0) 0f else px, right = if (part == 0) px else w) {
            drawLine(c.accent2, Offset(0f, cy), Offset(w, cy), 1f * d, alpha = 0.6f * al)
            drawPath(Mx.outer, c.accent2, alpha = al, style = line)
            drawPath(Mx.inner, c.text, alpha = 0.7f * al, style = line)
            drawPath(Mx.under, c.accent2, alpha = 0.35f * al, style = line)
        }
    }
    val mk = markK()
    val r = min(cy - d, 15f * d * mk).coerceAtLeast(2f * d) * (0.85f + 0.3f * live.clamp01())
    drawCircle(c.bg, r * 1.3f, Offset(px, cy))
    val spin = t * 0.15f
    for (k in 0 until 12) {
        val ang = spin + k * (PI / 6).toFloat()
        val len = if (k % 2 == 0) r else r * 0.6f
        drawLine(
            c.accent,
            Offset(px + cos(ang) * r * 0.3f, cy + sin(ang) * r * 0.3f),
            Offset(px + cos(ang) * len, cy + sin(ang) * len),
            1.2f * d * maxOf(mk, 0.7f),
            cap = StrokeCap.Round
        )
    }
    drawCircle(c.accent, r * 0.2f, Offset(px, cy))
}

// ── Соты: шестиугольники от жёлтого к красному ──

private val HEX_X = floatArrayOf(1f, 0.5f, -0.5f, -1f, -0.5f, 0.5f)
private val HEX_Y = floatArrayOf(0f, 0.8660254f, 0.8660254f, 0f, -0.8660254f, -0.8660254f)

/** Шестиугольник с вершиной справа и плоским верхом: середина (x, y), радиус r. */
private fun Path.hexCell(x: Float, y: Float, r: Float) {
    moveTo(x + HEX_X[0] * r, y + HEX_Y[0] * r)
    for (k in 1..5) lineTo(x + HEX_X[k] * r, y + HEX_Y[k] * r)
    close()
}

/**
 * Перемотка «Соты» (Boards of Canada — Inferno): сота из шестиугольников, высота столбца — громкость трека;
 * у оси жёлтые, дальше оранжевые, у края красные. На месте воспроизведения — цветок из семи сот, как на постере.
 */
internal fun DrawScope.hexWave(amps: FloatArray, est: Float, live: Float, t: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = (cy - 3f * d).coerceAtLeast(2f)
    val px = w * est
    val c = Look.colors
    val r = (half / 4.2f).coerceIn(3f * d, 5.6f * d)
    val colStep = r * 1.5f
    val hh = r * 1.7320508f
    val cols = (w / colStep).toInt() + 1
    for (p in Mx.fills) p.reset()
    for (i in 0 until cols) {
        val x = i * colStep + r
        if (x - r > w) break
        val a = amps[(x.coerceIn(0f, w) / w * (amps.size - 1)).toInt().coerceIn(0, amps.size - 1)].coerceIn(0.05f, 1f)
        val reach = a * half
        val off = if (i % 2 == 0) 0f else hh / 2f
        val rows = (reach / hh).toInt() + 1
        for (k in -rows..rows) {
            val y = cy + off + k * hh
            val dist = abs(y - cy)
            if (dist > reach) continue
            val band = ((dist / half) * 3f).toInt().coerceIn(0, 2)
            Mx.fills[(if (x <= px) 0 else 3) + band].hexCell(x, y, r * 0.88f)
        }
    }
    for (pp in 0..1) {
        for (b in 0..2) drawPath(Mx.fills[pp * 3 + b], c.echo[b], alpha = if (pp == 0) 1f else 0.3f)
    }
    // цветок из семи сот: шесть вокруг одной
    val mk = markK()
    val big = min(half * 0.26f, 9.5f * d).coerceAtLeast(2f * d) * (0.9f + 0.25f * live.clamp01())
    val pitch = big * 1.7320508f
    Mx.flower.reset()
    Mx.core.reset()
    Mx.core.hexCell(px, cy, big * 0.9f)
    for (k in 0 until 6) {
        val ang = (PI / 6).toFloat() + k * (PI / 3).toFloat()
        Mx.flower.hexCell(px + cos(ang) * pitch, cy + sin(ang) * pitch, big * 0.9f)
    }
    drawCircle(c.danger, big * 3.1f, Offset(px, cy), alpha = 0.2f)
    drawPath(Mx.flower, c.bg, style = Stroke(3f * d * mk, join = StrokeJoin.Round))
    drawPath(Mx.core, c.bg, style = Stroke(3f * d * mk, join = StrokeJoin.Round))
    drawPath(Mx.flower, c.accent2)
    drawPath(Mx.core, c.accent)
    drawCircle(c.ink, big * 0.32f, Offset(px, cy), alpha = 0.75f + 0.25f * sin(t * 5f))
}

// ── Рамка экрана ──

/** Лист на тонком черенке: от (x, y) к кончику (tx, ty), wid — полуширина. */
private fun Path.vineLeaf(x: Float, y: Float, tx: Float, ty: Float, wid: Float) {
    val mx = (x + tx) / 2f
    val my = (y + ty) / 2f
    val dx = tx - x
    val dy = ty - y
    val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
    val nx = -dy / len * wid
    val ny = dx / len * wid
    moveTo(x, y)
    quadraticTo(mx + nx, my + ny, tx, ty)
    quadraticTo(mx - nx, my - ny, x, y)
    close()
}

/**
 * Оформление экрана (смотрит на `Look.colors.fx`, поэтому достаётся и своим темам на основе этих): плёночное зерно в пяти темах и, у каждой, свой штрих у самого края, где нет содержимого:
 * в «Страхе» красные точки в углах, в «Ведьме» глаза в темноте, в «Пратт» вьющийся стебель с листьями,
 * в Inferno столбик сот по бокам. В остальных темах ничего не рисует.
 */
fun Modifier.moodFrame(): Modifier = drawWithCache {
    val key = Look.colors.fx
    val d = density
    val w = size.width
    val h = size.height
    val mine = key == "fear" || key == "hills" || key == "witch" || key == "pratt" || key == "inferno"
    if (!mine || w <= 0f || h <= 0f) {
        onDrawWithContent { drawContent() }
    } else {
        val rnd = java.util.Random(23)
        fun dot() = Offset(rnd.nextFloat() * w, rnd.nextFloat() * h)
        val fine = List(2400) { dot() }
        val beads = ArrayList<Offset>()
        val eyes = ArrayList<Offset>()
        val buds = ArrayList<Offset>()
        val stem = Path()
        val leaves = Path()
        val cells = Path()
        val lit = Path()
        when (key) {
            "fear", "hills" -> {
                val inset = 4.5f * d
                val gap = 11f * d
                for (sx in 0..1) {
                    for (sy in 0..1) {
                        val x0 = if (sx == 0) inset else w - inset
                        val y0 = if (sy == 0) inset else h - inset
                        val dx = if (sx == 0) gap else -gap
                        val dy = if (sy == 0) gap else -gap
                        for (j in 0..2) beads.add(Offset(x0 + dx * j, y0))
                        for (j in 1..2) beads.add(Offset(x0, y0 + dy * j))
                    }
                }
            }
            "witch" -> {
                val span = (h / d - 140f).coerceAtLeast(10f)
                for (k in 0 until 7) {
                    val off = (5f + rnd.nextFloat() * 11f) * d
                    val x = if (k % 2 == 0) off else w - off
                    val y = (70f + rnd.nextFloat() * span) * d
                    eyes.add(Offset(x - 2.6f * d, y))
                    eyes.add(Offset(x + 2.6f * d, y))
                }
            }
            "pratt" -> {
                for (side in 0..1) {
                    val sgn = if (side == 0) 1f else -1f
                    val bx = if (side == 0) 5.5f * d else w - 5.5f * d
                    var y = 64f * d
                    var n = 0
                    stem.moveTo(bx, y)
                    while (y < h - 28f * d) {
                        y += 5f * d
                        val x = bx + sgn * (1.4f + sin(y / (26f * d))) * 1.6f * d
                        stem.lineTo(x, y)
                        n++
                        if (n % 7 == 3) {
                            val up = if ((n / 7) % 2 == 0) -1f else 1f
                            leaves.vineLeaf(x, y, x + sgn * 9f * d, y + up * 6.5f * d, 2.2f * d)
                        }
                        if (n % 23 == 11) buds.add(Offset(x + sgn * 1.2f * d, y))
                    }
                }
            }
            "inferno" -> {
                val r = 3.4f * d
                val hh = r * 1.7320508f
                for (side in 0..1) {
                    val x = if (side == 0) 7f * d else w - 7f * d
                    var y = 58f * d
                    while (y < h - 22f * d) {
                        cells.hexCell(x, y, r)
                        if (rnd.nextFloat() < 0.07f) lit.hexCell(x, y, r * 0.8f)
                        y += hh
                    }
                }
            }
        }
        onDrawWithContent {
            drawContent()
            val c = Look.colors
            val grain = when (key) {
                "fear" -> Color(0x26E8F3F6)
                "hills" -> Color(0x22D3DDD2)
                "witch" -> Color(0x24FFFFFF)
                "pratt" -> Color(0x1EC9C6E8)
                else -> Color(0x24FFE2B0)
            }
            drawPoints(fine, PointMode.Points, grain, strokeWidth = 1.1f * d)
            when (key) {
                "fear", "hills" -> drawPoints(beads, PointMode.Points, c.accent, strokeWidth = 3.4f * d, cap = StrokeCap.Round)
                "witch" -> {
                    drawPoints(eyes, PointMode.Points, c.ink.copy(alpha = 0.18f), strokeWidth = 7f * d, cap = StrokeCap.Round)
                    drawPoints(eyes, PointMode.Points, c.ink.copy(alpha = 0.7f), strokeWidth = 2.2f * d, cap = StrokeCap.Round)
                }
                "pratt" -> {
                    drawPath(stem, c.accent2, alpha = 0.55f, style = Stroke(1f * d))
                    drawPath(leaves, c.accent2, alpha = 0.5f)
                    drawPoints(buds, PointMode.Points, c.accent, strokeWidth = 3f * d, cap = StrokeCap.Round)
                }
                "inferno" -> {
                    drawPath(cells, c.accent, alpha = 0.2f, style = Stroke(0.8f * d))
                    drawPath(lit, c.accent2, alpha = 0.55f)
                }
                else -> Unit
            }
        }
    }
}
