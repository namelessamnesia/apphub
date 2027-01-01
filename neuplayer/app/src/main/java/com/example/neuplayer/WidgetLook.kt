package com.example.neuplayer

import android.content.Context
import android.graphics.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.PathParser

/** Настройки виджета. Первое значение — по умолчанию. */
enum class WidgetOpt(val key: String, val label: String, val values: List<Pair<String, String>>) {
    BG("w_bg", "Фон", listOf("theme" to "Цвет темы", "logo" to "Логотип", "cover" to "Обложка", "clear" to "Прозрачный")),
    COVER("w_cover", "Обложка", listOf("left" to "Слева", "right" to "Справа", "none" to "Скрыта")),
    WAVE("w_wave", "Волна", listOf("echo" to "Эхо", "bars" to "Столбики", "line" to "Линия", "dots" to "Точки", "pearl" to "Перламутр", "neon" to "Неон", "moire" to "Муар", "flame" to "Спектр", "noise" to "Помехи", "aurora" to "Аврора", "opart" to "Оп-арт", "chrome" to "Хром", "grunge" to "Гранж", "oil" to "Нефть", "toner" to "Тонер", "led" to "Светодиоды", "dither" to "Дизеринг", "glitch" to "Сбой", "leaf" to "Листья", MAYHEM_RED to "Mayhem · Оранж", MAYHEM_BW to "Mayhem · Серая", "col_purple" to "Пурпур", "col_moon" to "Луна и плато", "col_ridge" to "Хребет", "col_rainbow" to "Радуга", "bw_1" to "Проявка I", "bw_2" to "Проявка II", "bw_3" to "Проявка III", "red_1" to "Красный негатив I", "red_2" to "Красный негатив II", "red_3" to "Красный негатив III", "slide_1" to "Слайды I", "slide_2" to "Слайды II", "slide_3" to "Слайды III", "night_1" to "Ночная плёнка I", "night_2" to "Ночная плёнка II", "night_3" to "Ночная плёнка III", "cine_1" to "Cinestill I", "cine_2" to "Cinestill II", "cine_3" to "Cinestill III", "k400_1" to "K400 I", "k400_2" to "K400 II", "k400_3" to "K400 III", "entity" to "Сущность", "vhs" to "Развёртка", "wild_bloom" to "Цветение", "wild_butterfly" to "Бабочка", "wild_swallow" to "Ласточка", "wild_lion" to "Лев", "wild_leopard" to "Леопард", "wild_horse_paint" to "Скакун", "wild_horse_blur" to "Вороной", BRAVA to "Brava · Красная линия", "bible_1" to "Ботаника I", "bible_2" to "Ботаника II", "hl_wing" to "Крыло", "hl_moth" to "Мотылёк", "frc_mosaic" to "Мозаика", "frc_pixels" to "Клетки-точки", "nr_grid" to "Ночная сетка", "nr_lines" to "Ночные линии", "nb_grid" to "Ночная сетка ч/б", "nb_lines" to "Ночные линии ч/б", "ind_dense" to "Индиго", "ind_wings" to "Индиго: крылья", "none" to "Без волны")),
    POS("w_pos", "Где волна", listOf("middle" to "Над кнопками", "bottom" to "Под кнопками")),
    TEXT("w_text", "Подписи", listOf("both" to "Название и артист", "title" to "Только название", "none" to "Скрыты")),
    BUTTONS("w_btn", "Кнопки", listOf("on" to "Показаны", "off" to "Скрыты"));

    fun read(ctx: Context): String =
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).getString(key, null) ?: values.first().first
}

/** Волна трека картинкой: сыгранная часть цветами темы, остальное приглушено. */
fun widgetWave(style: String, amps: FloatArray?, seed: Long, progress: Float, c: Colorway): Bitmap {
    val w = 480
    val h = 64
    val n = if (style == "bars") 40 else 60
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val rnd = kotlin.random.Random(seed)
    if (style == BRAVA) { // красная линия с обложки Brava, как нарисована
        BravaArt.drawWidget(cv, w.toFloat(), h.toFloat(), progress)
        return bmp
    }
    if (style == MAYHEM_RED || style == MAYHEM_BW) { // готовая волна с логотипа, без звезды-колышка
        MayhemArt.drawWidget(cv, style == MAYHEM_BW, w.toFloat(), h.toFloat(), progress)
        return bmp
    }
    if (WaveTex.has(style)) {
        val shape = FloatArray(n) { i ->
            if (amps != null && amps.size > n) {
                var m = 0f
                for (j in i * amps.size / n until (i + 1) * amps.size / n) m = maxOf(m, amps[j])
                m
            } else 0.25f + rnd.nextFloat() * 0.6f
        }
        WaveTex.draw(cv, style, shape, w.toFloat(), h.toFloat(), progress)
        return bmp
    }
    val step = w / n.toFloat()
    var px = 0f
    var py = h / 2f
    for (i in 0 until n) {
        val a = if (amps != null && amps.size > n) {
            var m = 0f
            for (j in i * amps.size / n until (i + 1) * amps.size / n) m = maxOf(m, amps[j])
            m.coerceIn(0.08f, 1f)
        } else 0.25f + rnd.nextFloat() * 0.6f
        val x = (i + 0.5f) * step
        val half = a * h / 2f
        val played = i < progress * n
        p.color = (if (played) c.accent else c.accent2).toArgb()
        p.alpha = if (played) 255 else 90
        when (style) {
            "bars" -> cv.drawRoundRect(x - step * 0.3f, h / 2f - half, x + step * 0.3f, h / 2f + half, 4f, 4f, p)
            "dots" -> {
                var y = 0f
                while (y <= half) {
                    cv.drawCircle(x, h / 2f - y, 2.6f, p)
                    cv.drawCircle(x, h / 2f + y, 2.6f, p)
                    y += 8f
                }
            }
            "line" -> {
                val y = h / 2f + (if (i % 2 == 0) -half else half) * 0.9f
                p.strokeWidth = 3f
                if (i > 0) cv.drawLine(px, py, x, y, p)
                px = x
                py = y
            }
            "pearl" -> {
                p.color = intArrayOf(0xFF5FE0B0.toInt(), 0xFF7FD8D0.toInt(), 0xFFF2B8D8.toInt(), 0xFFB9A8FF.toInt())[(i / 6) % 4]
                p.alpha = if (played) 255 else 90
                for (k in -1..1) {
                    val len = half * (0.5f + rnd.nextFloat() * 0.5f)
                    cv.drawRoundRect(x + k * 2.6f - 1.2f, h / 2f - len, x + k * 2.6f + 1.2f, h / 2f + len * 0.8f, 2f, 2f, p)
                }
            }
            "neon" -> {
                val y = h / 2f + (if (i % 2 == 0) -half else half) * 0.92f
                if (i > 0) {
                    for ((width, color) in listOf(8f to 0xFF2060FF.toInt(), 3.5f to 0xFF7FD0FF.toInt(), 1.2f to -1)) {
                        p.color = color
                        p.alpha = (if (played) 255 else 90) / (if (width > 5f) 3 else 1)
                        p.strokeWidth = width
                        p.strokeCap = Paint.Cap.ROUND
                        cv.drawLine(px, py, x, y, p)
                    }
                }
                px = x
                py = y
            }
            "led" -> {
                val rows = 7
                val rh = h / rows.toFloat()
                val rad = minOf(step, rh) * 0.4f
                val lit = (a * (rows / 2) + 1f).toInt().coerceIn(1, rows / 2 + 1)
                for (r in 0 until rows) {
                    val on = kotlin.math.abs(r - rows / 2) < lit
                    p.color = (if (!on) c.ink else if (played) c.accent else c.accent2).toArgb()
                    p.alpha = if (!on) 22 else if (played) 255 else 120
                    cv.drawCircle(x, (r + 0.5f) * rh, if (on) rad else rad * 0.55f, p)
                }
            }
            "opart" -> {
                var y = h / 2f - half
                while (y < h / 2f + half) {
                    cv.drawCircle(x + kotlin.math.sin(y * 0.14f + i * 0.4f) * 2f, y, 1.6f + kotlin.math.sin(y * 0.25f + i * 0.5f), p)
                    y += 2.5f
                }
            }
            else -> {
                p.alpha = if (played) 170 else 60
                cv.drawOval(x - step * 1.6f, h / 2f - half, x + step * 0.6f, h / 2f + half, p)
            }
        }
    }
    return bmp
}

/** Картинка-фон виджета: скруглённая и затемнённая, чтобы текст читался. */
fun widgetBackdrop(src: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
    val cv = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val k = maxOf(480f / src.width, 240f / src.height)
    p.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply {
            setScale(k, k)
            postTranslate((480 - src.width * k) / 2, (240 - src.height * k) / 2)
        })
    }
    cv.drawRoundRect(0f, 0f, 480f, 240f, 40f, 40f, p)
    p.shader = null
    p.color = 0xAA000000.toInt()
    cv.drawRoundRect(0f, 0f, 480f, 240f, 40f, 40f, p)
    return out
}

// ───────────────────────── кнопки виджета: как в плеере ─────────────────────────

/** Контуры иконок Material Rounded (сетка 24×24) — те же, что `Icons.Rounded.*` в приложении. */
private val ICON_DATA = mapOf(
    "prev" to "M7 6c.55 0 1 .45 1 1v10c0 .55-.45 1-1 1s-1-.45-1-1V7c0-.55.45-1 1-1zm3.66 6.82 5.77 4.07c.66.47 1.58-.01 1.58-.82V7.93c0-.81-.91-1.28-1.58-.82l-5.77 4.07a1 1 0 0 0 0 1.64z",
    "next" to "m7.58 16.89 5.77-4.07c.56-.4.56-1.24 0-1.63L7.58 7.11C6.91 6.65 6 7.12 6 7.93v8.14c0 .81.91 1.28 1.58.82zM16 7v10c0 .55.45 1 1 1s1-.45 1-1V7c0-.55-.45-1-1-1s-1 .45-1 1z",
    "play" to "M8 6.82v10.36c0 .79.87 1.27 1.54.84l8.14-5.18a1 1 0 0 0 0-1.69L9.54 5.98A.998.998 0 0 0 8 6.82z",
    "pause" to "M8 19c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2s-2 .9-2 2v10c0 1.1.9 2 2 2zm6-12v10c0 1.1.9 2 2 2s2-.9 2-2V7c0-1.1-.9-2-2-2s-2 .9-2 2z",
    "shuffle" to "M10.59 9.17 6.12 4.7a.996.996 0 1 0-1.41 1.41l4.46 4.46 1.42-1.4zm4.76-4.32 1.19 1.19L4.7 17.88a.996.996 0 1 0 1.41 1.41L17.96 7.46l1.19 1.19a.5.5 0 0 0 .85-.36V4.5c0-.28-.22-.5-.5-.5h-3.79a.5.5 0 0 0-.36.85zm-.52 8.56-1.41 1.41 3.13 3.13-1.2 1.2a.5.5 0 0 0 .36.85h3.79c.28 0 .5-.22.5-.5v-3.79c0-.45-.54-.67-.85-.35l-1.19 1.19-3.13-3.14z",
    "repeat" to "M7 7h10v1.79c0 .45.54.67.85.35l2.79-2.79c.2-.2.2-.51 0-.71l-2.79-2.79a.5.5 0 0 0-.85.36V5H6c-.55 0-1 .45-1 1v4c0 .55.45 1 1 1s1-.45 1-1V7zm10 10H7v-1.79c0-.45-.54-.67-.85-.35l-2.79 2.79c-.2.2-.2.51 0 .71l2.79 2.79a.5.5 0 0 0 .85-.36V19h11c.55 0 1-.45 1-1v-4c0-.55-.45-1-1-1s-1 .45-1 1v3z",
    "repeat_one" to "M7 7h10v1.79c0 .45.54.67.85.35l2.79-2.79c.2-.2.2-.51 0-.71l-2.79-2.79a.5.5 0 0 0-.85.36V5H6c-.55 0-1 .45-1 1v4c0 .55.45 1 1 1s1-.45 1-1V7zm10 10H7v-1.79c0-.45-.54-.67-.85-.35l-2.79 2.79c-.2.2-.2.51 0 .71l2.79 2.79a.5.5 0 0 0 .85-.36V19h11c.55 0 1-.45 1-1v-4c0-.55-.45-1-1-1s-1 .45-1 1v3zm-4-2.75V9.81c0-.45-.36-.81-.81-.81a.74.74 0 0 0-.36.09l-1.49.74a.61.61 0 0 0-.34.55c0 .34.28.62.62.62h.88v3.25c0 .41.34.75.75.75s.75-.34.75-.75z"
)

// картинка кнопки — это кнопка экрана плеера (размеры в его dp), в виджете она в 2/3 натуральной величины
private const val BTN_K = 2f // пикселей картинки на 1 dp экрана плеера (ряд 60 dp → 40 dp в виджете)
private val btnCache = HashMap<String, Bitmap>()

/**
 * Кнопка виджета («shuffle», «prev», «play», «pause», «next», «repeat», «repeat_one») так же, как в `ControlsRow`:
 * `DuoIcon` (тень `accent2` со сдвигом, сверху `accent`), [alpha] — приглушение, [dot] — точка включённого режима,
 * у play/pause — овальная рамка `PlayPill`. У темы «Хладни» — пять горизонтальных прорезей.
 * Пропорции ячеек (48 и 104 на 60) должны совпадать с `layout_weight` в `widget_player.xml`.
 */
fun widgetButton(kind: String, c: Colorway, alpha: Float = 1f, dot: Boolean = false): Bitmap = synchronized(btnCache) {
    // ключ включает цвета: свою тему можно менять, не меняя её имени
    btnCache.getOrPut("${c.key}|${c.fx}|${c.accent.toArgb()}|${c.accent2.toArgb()}|$kind|$alpha|$dot") { drawWidgetButton(kind, c, alpha, dot) }
}

private fun drawWidgetButton(kind: String, c: Colorway, alpha: Float, dot: Boolean): Bitmap {
    val pill = kind == "play" || kind == "pause"
    val w = ((if (pill) 104f else 48f) * BTN_K).toInt()
    val h = (60f * BTN_K).toInt()
    val side = (if (pill) 34f else 26f) * BTN_K // сторона иконки
    val shift = 2f * BTN_K                      // сдвиг тени
    val left = (w - side) / 2f
    val top = (h - side) / 2f

    val path = Path(PathParser.createPathFromPathData(ICON_DATA.getValue(kind)))
    path.transform(Matrix().apply {
        setScale(side / 24f, side / 24f)
        postTranslate(left, top)
    })

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val layer = cv.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
    p.color = c.accent2.toArgb()
    p.alpha = (217 * alpha).toInt()
    cv.save()
    cv.translate(shift, shift)
    cv.drawPath(path, p)
    cv.restore()
    p.color = c.accent.toArgb()
    p.alpha = (255 * alpha).toInt()
    cv.drawPath(path, p)
    if (c.fx == "chladni") {
        val cut = Paint()
        cut.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        val step = side / 6f
        for (i in 1..5) cv.drawRect(left, top + i * step, left + side * 1.2f, top + i * step + step * 0.28f, cut)
    }
    cv.restoreToCount(layer)

    if (pill) {
        val line = 1.5f * BTN_K // после уменьшения до 2/3 получается ровно 1 dp
        p.style = Paint.Style.STROKE
        p.strokeWidth = line
        p.color = c.accent2.toArgb()
        p.alpha = 191
        cv.drawRoundRect(line / 2, line / 2, w - line / 2, h - line / 2, h / 2f, h / 2f, p)
    }
    if (dot) {
        p.style = Paint.Style.FILL
        p.color = c.accent.toArgb()
        p.alpha = 255
        cv.drawCircle(w / 2f, 49f * BTN_K, 2f * BTN_K, p)
    }
    return bmp
}
