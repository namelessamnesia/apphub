package com.example.neuplayer

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Тема «Кубик»: кубик 3×3, на наклейках кнопки плеера. Здесь только модель и геометрия, без Android:
 * повороты слоёв, проекция в перспективе и список многоугольников для рисования. Рисует и ловит
 * касания `CubeUi.kt`.
 *
 * Кубик занимает куб [-1.5, 1.5], сторона кубика-элемента равна 1. Оси: x вправо, y вверх, z к зрителю.
 */

/** Кнопки на наклейках. `NONE` — пустая цветная наклейка. */
enum class CubeFn {
    NONE, PLAY, LIKE, LIBRARY, MENU, SHUFFLE, REPEAT,
    BACK, FWD, VOL_UP, VOL_DOWN, LYRICS, QUEUE, EQ, SLEEP, ADD
}

/** Что сейчас происходит в плеере: от этого зависят значки. */
data class CubeStatus(
    val playing: Boolean = false,
    val liked: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = 0 // 0 — выключен, 1 — один трек, 2 — вся очередь (как в Media3)
)

/** Наклейка: где сидит (кубик [p]), куда смотрит [n], её цвет [color] и кнопка [fn]. */
class CubeSticker(val p: IntArray, val n: IntArray, val color: Int, val fn: CubeFn)

/** Поворачиваемый сейчас слой: ось 0..2, слой -1..1, угол в радианах. */
class CubeTurn(val axis: Int, val layer: Int, var angle: Float)

/** Заливка многоугольника. Если [color2] не равен [color], это градиент от первой точки ко второй. */
class CubePoly(
    val pts: FloatArray,
    val color: Int,
    val color2: Int = color,
    val x0: Float = 0f, val y0: Float = 0f, val x1: Float = 0f, val y1: Float = 0f
)

/** Видимая клетка наружной грани — для касаний. */
class CubeHit(val pts: FloatArray, val sticker: Int)

class CubeFrame(val polys: List<CubePoly>, val hits: List<CubeHit>)

private const val WHITE = 0xFFF6F6F2.toInt()
private const val YELLOW = 0xFFF2E205.toInt()
private const val BLUE = 0xFF3D74F5.toInt()
private const val BLACK = 0xFF0B0B10.toInt()
private const val LIME = 0xFFDDF59A.toInt()
private const val CORAL = 0xFFFF5A3C.toInt()
private const val INK = 0xFF07070C.toInt()
private const val RED = 0xFFF0263C.toInt()
private const val LIT = 0xFF2BFF88.toInt()

private const val PLASTIC = 0xFF0F22F0.toInt()      // синий пластик, рамка вокруг наклеек
private const val PLASTIC_DEEP = 0xFF050C6E.toInt() // щели между кубиками
private const val CORE = 0xFF15151C.toInt()         // внутренности, видны во время поворота

private const val CAMERA = 14f

// значки 11×11, «#» — закрашенный пиксель
private fun art(vararg rows: String): Array<String> = arrayOf(*rows)

private val I_PLAY = art(
    "...........", "..##.......", "..####.....", "..######...", "..########.", "..#########",
    "..########.", "..######...", "..####.....", "..##.......", "...........")
private val I_PAUSE = art(
    "...........", "..###.###..", "..###.###..", "..###.###..", "..###.###..", "..###.###..",
    "..###.###..", "..###.###..", "..###.###..", "..###.###..", "...........")
private val I_HEART = art(
    "...........", ".###...###.", "#####.#####", "###########", "###########", ".#########.",
    "..#######..", "...#####...", "....###....", ".....#.....", "...........")
private val I_HEART_LINE = art(
    "...........", ".###...###.", "#...#.#...#", "#....#....#", "#.........#", ".#.......#.",
    "..#.....#..", "...#...#...", "....#.#....", ".....#.....", "...........")
private val I_LIBRARY = art(
    "...........", "##..#######", "##..#######", "...........", "##..#######", "##..#######",
    "...........", "##..#######", "##..#######", "...........", "...........")
private val I_MENU = art(
    "...........", "....###....", "....###....", "....###....", "...........", "....###....",
    "....###....", "...........", "....###....", "....###....", "....###....")
private val I_SHUFFLE = art(
    "........#..", "........##.", "###....####", "..##..##.#.", "...####....", "....##.....",
    "...####....", "..##..##.#.", "###....####", "........##.", "........#..")
private val I_REPEAT = art(
    ".......#...", ".......##..", "..########.", ".##....##..", "##.....#...", "#.........#",
    "...#.....##", "..##....##.", ".########..", "..##.......", "...#.......")
private val I_REPEAT_ONE = art(
    ".......#...", ".......##..", "..########.", ".##....##..", "##..##.#...", "#....#....#",
    "...#.#...##", "..##.##.##.", ".########..", "..##.......", "...#.......")
private val I_BACK = art(
    "...........", ".....#....#", "....##...##", "...###..###", "..####.####", ".##########",
    "..####.####", "...###..###", "....##...##", ".....#....#", "...........")
private val I_FWD = art(
    "...........", "#....#.....", "##...##....", "###..###...", "####.####..", "##########.",
    "####.####..", "###..###...", "##...##....", "#....#.....", "...........")
private val I_VOL_UP = art(
    "...........", "....#......", "...##...#..", "..###...#..", "#####.#####", "#####...#..",
    "#####...#..", "..###......", "...##......", "....#......", "...........")
private val I_VOL_DOWN = art(
    "...........", "....#......", "...##......", "..###......", "#####.#####", "#####......",
    "#####......", "..###......", "...##......", "....#......", "...........")
private val I_LYRICS = art(
    "...........", ".#########.", "#.........#", "#.#######.#", "#.........#", "#.#####...#",
    "#.........#", ".#########.", "..##.......", "..#........", "...........")
private val I_QUEUE = art(
    "...........", "########...", "...........", "########...", "......#....", "####..##...",
    "......###..", "####..##...", "......#....", "...........", "...........")
private val I_EQ = art(
    "..#........", "..#.....#..", ".###....#..", ".###....#..", "..#....###.", "..#.#..###.",
    "..#.#...#..", "..####..#..", "..####..#..", "..#.#...#..", "..#.#...#..")
private val I_SLEEP = art(
    "...........", "....###....", "..###......", ".###.......", ".###.......", ".###.......",
    ".####....#.", "..#######..", "...#####...", "...........", "...........")
private val I_ADD = art(
    "...........", "....###....", "....###....", "....###....", ".#########.", ".#########.",
    ".#########.", "....###....", "....###....", "....###....", "...........")

private fun iconOf(fn: CubeFn, s: CubeStatus): Array<String>? = when (fn) {
    CubeFn.NONE -> null
    CubeFn.PLAY -> if (s.playing) I_PAUSE else I_PLAY
    CubeFn.LIKE -> if (s.liked) I_HEART else I_HEART_LINE
    CubeFn.LIBRARY -> I_LIBRARY
    CubeFn.MENU -> I_MENU
    CubeFn.SHUFFLE -> I_SHUFFLE
    CubeFn.REPEAT -> if (s.repeat == 1) I_REPEAT_ONE else I_REPEAT
    CubeFn.BACK -> I_BACK
    CubeFn.FWD -> I_FWD
    CubeFn.VOL_UP -> I_VOL_UP
    CubeFn.VOL_DOWN -> I_VOL_DOWN
    CubeFn.LYRICS -> I_LYRICS
    CubeFn.QUEUE -> I_QUEUE
    CubeFn.EQ -> I_EQ
    CubeFn.SLEEP -> I_SLEEP
    CubeFn.ADD -> I_ADD
}

/** Включённый режим: наклейка «загорается» (меняется цветом со значком). */
private fun isOn(fn: CubeFn, s: CubeStatus) =
    (fn == CubeFn.SHUFFLE && s.shuffle) || (fn == CubeFn.REPEAT && s.repeat != 0)

class CubeModel {
    var stickers: List<CubeSticker> = solved()
        private set

    fun reset() { stickers = solved() }

    /** Повернуть слой на четверть оборота, [dir] = ±1 (правило правой руки вокруг оси). */
    fun turn(axis: Int, layer: Int, dir: Int) {
        val i = (axis + 1) % 3
        val j = (axis + 2) % 3
        for (s in stickers) {
            if (s.p[axis] != layer) continue
            for (v in arrayOf(s.p, s.n)) {
                val a = v[i]
                val b = v[j]
                v[i] = -dir * b
                v[j] = dir * a
            }
        }
    }

    private fun solved(): List<CubeSticker> {
        val out = ArrayList<CubeSticker>(54)
        // грань читается глядя на неё снаружи: три строки сверху вниз
        fun face(n: IntArray, right: IntArray, up: IntArray, color: Int, vararg fns: CubeFn) {
            for (row in 0..2) for (col in 0..2) {
                val p = IntArray(3) { n[it] + right[it] * (col - 1) + up[it] * (1 - row) }
                out.add(CubeSticker(p, n.copyOf(), color, fns[row * 3 + col]))
            }
        }
        val o = CubeFn.NONE
        // центры не уезжают при поворотах крайних слоёв, поэтому на них главное
        face(intArrayOf(0, 0, 1), intArrayOf(1, 0, 0), intArrayOf(0, 1, 0), WHITE,
            o, CubeFn.VOL_UP, o, CubeFn.BACK, CubeFn.PLAY, CubeFn.FWD, o, CubeFn.VOL_DOWN, o)
        face(intArrayOf(1, 0, 0), intArrayOf(0, 0, -1), intArrayOf(0, 1, 0), YELLOW,
            o, CubeFn.ADD, o, CubeFn.QUEUE, CubeFn.LIKE, CubeFn.LYRICS, o, CubeFn.PLAY, o)
        face(intArrayOf(0, 1, 0), intArrayOf(1, 0, 0), intArrayOf(0, 0, -1), LIME,
            o, CubeFn.QUEUE, o, CubeFn.LIKE, CubeFn.LIBRARY, CubeFn.PLAY, o, CubeFn.LYRICS, o)
        face(intArrayOf(-1, 0, 0), intArrayOf(0, 0, 1), intArrayOf(0, 1, 0), BLACK,
            o, CubeFn.EQ, o, CubeFn.SLEEP, CubeFn.MENU, CubeFn.ADD, o, CubeFn.LIKE, o)
        face(intArrayOf(0, 0, -1), intArrayOf(-1, 0, 0), intArrayOf(0, 1, 0), BLUE,
            o, CubeFn.VOL_UP, o, CubeFn.PLAY, CubeFn.SHUFFLE, CubeFn.LIKE, o, CubeFn.VOL_DOWN, o)
        face(intArrayOf(0, -1, 0), intArrayOf(1, 0, 0), intArrayOf(0, 0, 1), CORAL,
            o, CubeFn.PLAY, o, CubeFn.BACK, CubeFn.REPEAT, CubeFn.FWD, o, CubeFn.QUEUE, o)
        return out
    }
}

/** Ориентация всего кубика: матрица 3×3 по строкам, вид = R · точка. */
class CubeView {
    var m = FloatArray(9)
        private set

    init { reset() }

    fun reset() {
        m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        rotate(0f, -0.55f) // чуть вбок
        rotate(0.45f, 0f)  // и сверху
    }

    /** Повернуть вокруг экранных осей: [ax] — горизонтальной, [ay] — вертикальной. */
    fun rotate(ax: Float, ay: Float) {
        apply(1, ay)
        apply(0, ax)
        // погрешности копятся: строки заново делаем единичными и перпендикулярными
        val a = floatArrayOf(m[0], m[1], m[2])
        val b = floatArrayOf(m[3], m[4], m[5])
        norm(a)
        val d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        for (k in 0..2) b[k] -= d * a[k]
        norm(b)
        val c = cross(a, b)
        m = floatArrayOf(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2])
    }

    private fun apply(axis: Int, angle: Float) {
        if (angle == 0f) return
        val i = (axis + 1) % 3
        val j = (axis + 2) % 3
        val c = cos(angle)
        val s = sin(angle)
        for (col in 0..2) {
            val x = m[i * 3 + col]
            val y = m[j * 3 + col]
            m[i * 3 + col] = c * x - s * y
            m[j * 3 + col] = s * x + c * y
        }
    }
}

private fun norm(v: FloatArray) {
    val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    for (k in 0..2) v[k] /= l
}

private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
    a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]
)

private fun shade(color: Int, k: Float): Int {
    val r = (((color shr 16) and 255) * k).toInt().coerceIn(0, 255)
    val g = (((color shr 8) and 255) * k).toInt().coerceIn(0, 255)
    val b = ((color and 255) * k).toInt().coerceIn(0, 255)
    return (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
}

private fun lighten(color: Int, k: Float): Int {
    fun ch(shift: Int): Int {
        val v = (color shr shift) and 255
        return (v + (255 - v) * k).toInt().coerceIn(0, 255)
    }
    return (color and 0xFF000000.toInt()) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/**
 * Проекция и сборка кадра. [cx], [cy] — центр на экране, [unit] — пикселей на сторону кубика-элемента.
 */
class CubeScene(
    private val model: CubeModel,
    private val view: CubeView,
    private val cx: Float,
    private val cy: Float,
    private val unit: Float
) {
    private val polys = ArrayList<CubePoly>(600)
    private val hits = ArrayList<CubeHit>(32)

    fun project(x: Float, y: Float, z: Float, out: FloatArray, at: Int) {
        val m = view.m
        val vx = m[0] * x + m[1] * y + m[2] * z
        val vy = m[3] * x + m[4] * y + m[5] * z
        val vz = m[6] * x + m[7] * y + m[8] * z
        val f = CAMERA / (CAMERA - vz)
        out[at] = cx + vx * f * unit
        out[at + 1] = cy - vy * f * unit
    }

    private fun spin(v: FloatArray, turn: CubeTurn?) {
        if (turn == null) return
        val i = (turn.axis + 1) % 3
        val j = (turn.axis + 2) % 3
        val c = cos(turn.angle)
        val s = sin(turn.angle)
        val a = v[i]
        val b = v[j]
        v[i] = c * a - s * b
        v[j] = s * a + c * b
    }

    /** Кадр. [pressed] — номер нажатой наклейки (она чуть вдавлена), -1 — нет. */
    fun build(status: CubeStatus, turn: CubeTurn?, pressed: Int = -1): CubeFrame {
        polys.clear()
        hits.clear()
        if (turn == null) {
            box(-1, 1, -1, status, null, pressed)
        } else {
            // три пластины вдоль оси поворота; дальние от камеры рисуются первыми
            val eye = view.m[6 + turn.axis] * CAMERA
            listOf(-1, 0, 1).sortedByDescending { abs(eye - it) }.forEach { l ->
                box(l, l, turn.axis, status, if (l == turn.layer) turn else null, pressed)
            }
        }
        return CubeFrame(ArrayList(polys), ArrayList(hits))
    }

    /** Брусок из слоёв [lo]..[hi] вдоль оси [axis] (-1 — весь кубик). Он выпуклый: хватает отсечь задние грани. */
    private fun box(lo: Int, hi: Int, axis: Int, status: CubeStatus, turn: CubeTurn?, pressed: Int) {
        for (k in 0..2) for (side in intArrayOf(-1, 1)) {
            val layer = if (k == axis) (if (side < 0) lo else hi) else side // кубики, лежащие на этой грани
            val outer = layer == side
            val at = layer + side * 0.5f
            val nv = floatArrayOf(0f, 0f, 0f).also { it[k] = side.toFloat(); spin(it, turn) }
            val fc = floatArrayOf(0f, 0f, 0f).also { it[k] = at; spin(it, turn) }
            val m = view.m
            val n = FloatArray(3) { r -> m[r * 3] * nv[0] + m[r * 3 + 1] * nv[1] + m[r * 3 + 2] * nv[2] }
            val c = FloatArray(3) { r -> m[r * 3] * fc[0] + m[r * 3 + 1] * fc[1] + m[r * 3 + 2] * fc[2] }
            val facing = -n[0] * c[0] - n[1] * c[1] + n[2] * (CAMERA - c[2])
            if (facing <= 0f) continue
            val light = 0.62f + 0.44f * (-0.35f * n[0] + 0.55f * n[1] + 0.76f * n[2]).coerceAtLeast(0f)
            val k2 = light.coerceAtMost(1.04f)

            val u = (k + 1) % 3
            val v = (k + 2) % 3
            val uRange = if (u == axis) lo..hi else -1..1
            val vRange = if (v == axis) lo..hi else -1..1
            for (a in uRange) for (b in vRange) {
                val center = FloatArray(3)
                center[k] = at
                center[u] = a.toFloat()
                center[v] = b.toFloat()
                var index = -1
                if (outer) {
                    index = model.stickers.indexOfFirst {
                        it.n[k] == side && it.p[u] == a && it.p[v] == b && it.p[k] == layer
                    }
                }
                cell(center, k, side, k2, outer, index, status, turn, pressed)
            }
        }
    }

    private fun cell(
        center: FloatArray, k: Int, side: Int, light: Float, outer: Boolean, index: Int,
        status: CubeStatus, turn: CubeTurn?, pressed: Int
    ) {
        // направления на грани «вправо» и «вверх»: берём то, что на экране ближе всего к вертикали,
        // чтобы значки всегда читались ровно, как бы ни крутили кубик
        val normal = FloatArray(3)
        normal[k] = side.toFloat()
        var up = FloatArray(3)
        var best = -Float.MAX_VALUE
        val p0 = FloatArray(2)
        val p1 = FloatArray(2)
        val c0 = center.copyOf().also { spin(it, turn) }
        project(c0[0], c0[1], c0[2], p0, 0)
        for (ax in 0..2) {
            if (ax == k) continue
            for (sg in intArrayOf(-1, 1)) {
                val t = FloatArray(3).also { it[ax] = sg.toFloat() }
                val q = FloatArray(3) { center[it] + t[it] * 0.4f }.also { spin(it, turn) }
                project(q[0], q[1], q[2], p1, 0)
                val dx = p1[0] - p0[0]
                val dy = p1[1] - p0[1]
                val score = -dy / sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
                if (score > best) {
                    best = score
                    up = t
                }
            }
        }
        val right = cross(up, normal)

        fun quad(points: FloatArray): FloatArray { // пары (вправо, вверх) → экран
            val out = FloatArray(points.size)
            var i = 0
            while (i < points.size) {
                val q = FloatArray(3) { center[it] + right[it] * points[i] + up[it] * points[i + 1] }
                spin(q, turn)
                project(q[0], q[1], q[2], out, i)
                i += 2
            }
            return out
        }

        fun square(h: Float) = floatArrayOf(-h, -h, h, -h, h, h, -h, h)
        fun rounded(h: Float, r: Float): FloatArray {
            val out = FloatArray(4 * 5 * 2)
            var i = 0
            for (corner in 0..3) {
                val sx = if (corner == 0 || corner == 3) 1f else -1f
                val sy = if (corner < 2) 1f else -1f
                for (step in 0..4) {
                    val ang = (corner * 90f + step * 22.5f) * (Math.PI.toFloat() / 180f)
                    out[i++] = sx * (h - r) + r * cos(ang)
                    out[i++] = sy * (h - r) + r * sin(ang)
                }
            }
            return out
        }
        fun grad(points: FloatArray, from: Int, to: Int) {
            val g = quad(floatArrayOf(-0.3f, 0.45f, 0.3f, -0.45f))
            polys.add(CubePoly(quad(points), from, to, g[0], g[1], g[2], g[3]))
        }

        val body = if (outer) PLASTIC else CORE
        polys.add(CubePoly(quad(square(0.503f)), shade(if (outer) PLASTIC_DEEP else 0xFF07070A.toInt(), light)))
        grad(rounded(0.485f, 0.11f), shade(lighten(body, 0.28f), light), shade(body, light * 0.82f))
        if (!outer || index < 0) return

        val s = model.stickers[index]
        val on = isOn(s.fn, status)
        val dark = s.color == BLACK || s.color == BLUE || s.color == CORAL
        val face = if (on) LIT else s.color // включённый режим горит зелёным на любой грани
        val ink = if (dark && !on) WHITE else INK
        val h = if (index == pressed) 0.35f else 0.41f
        grad(rounded(h, 0.085f), shade(lighten(face, 0.16f), light), shade(face, light * 0.9f))

        val icon = iconOf(s.fn, status)
        if (icon != null) {
            val color = if (s.fn == CubeFn.LIKE && status.liked) (if (s.color == CORAL) WHITE else RED) else ink
            val px = h * 1.56f / 11f
            val half = px * 5.5f
            for (row in 0..10) {
                var col = 0
                while (col < 11) {
                    if (icon[row][col] != '#') { col++; continue }
                    var end = col
                    while (end < 11 && icon[row][end] == '#') end++
                    val x0 = -half + col * px
                    val x1 = -half + end * px
                    val y1 = half - row * px
                    val y0 = y1 - px * 1.06f
                    polys.add(CubePoly(quad(floatArrayOf(x0, y0, x1, y0, x1, y1, x0, y1)), shade(color, light)))
                    col = end
                }
            }
        }
        hits.add(CubeHit(quad(square(0.5f)), index))
    }

    /** Наклейка под пальцем или null, если попали мимо кубика. */
    fun hit(frame: CubeFrame, x: Float, y: Float): Int? {
        for (i in frame.hits.indices.reversed()) {
            val p = frame.hits[i].pts
            var inside = false
            var j = p.size - 2
            var k = 0
            while (k < p.size) {
                if ((p[k + 1] > y) != (p[j + 1] > y) &&
                    x < (p[j] - p[k]) * (y - p[k + 1]) / (p[j + 1] - p[k + 1]) + p[k]
                ) inside = !inside
                j = k
                k += 2
            }
            if (inside) return frame.hits[i].sticker
        }
        return null
    }

    /**
     * Какой слой крутить, если взяли наклейку [index] и потянули на ([dx], [dy]).
     * Возвращает поворот с нулевым углом и вектор: угол = смещение пальца · вектор.
     */
    fun grab(index: Int, dx: Float, dy: Float): Pair<CubeTurn, FloatArray> {
        val s = model.stickers[index]
        val normal = FloatArray(3) { s.n[it].toFloat() }
        val center = FloatArray(3) { s.p[it] + s.n[it] * 0.5f }
        val p0 = FloatArray(2).also { project(center[0], center[1], center[2], it, 0) }
        var bestCos = -1f
        var bestTurn = CubeTurn(0, 0, 0f)
        var bestVec = floatArrayOf(0f, 0f)
        for (ax in 0..2) {
            if (s.n[ax] != 0) continue
            val t = FloatArray(3).also { it[ax] = 1f }
            val p1 = FloatArray(2)
            project(center[0] + t[0], center[1] + t[1], center[2] + t[2], p1, 0)
            val ex = p1[0] - p0[0]
            val ey = p1[1] - p0[1]
            val len = sqrt(ex * ex + ey * ey).coerceAtLeast(0.001f)
            val along = abs(dx * ex + dy * ey) / (len * sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f))
            if (along > bestCos) {
                bestCos = along
                val w = cross(normal, t) // вокруг этой оси точка грани едет в сторону t
                val axis = (0..2).first { w[it] != 0f }
                bestTurn = CubeTurn(axis, s.p[axis], 0f)
                // чем сильнее грань видна с ребра, тем короче вектор; не даём повороту стать бешеным
                val l = len.coerceAtLeast(unit * 0.45f)
                val k = w[axis] / (len * l * 1.5f)
                bestVec = floatArrayOf(ex * k, ey * k)
            }
        }
        return bestTurn to bestVec
    }
}
