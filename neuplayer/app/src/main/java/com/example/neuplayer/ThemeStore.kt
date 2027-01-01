package com.example.neuplayer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Вид, который идёт в комплекте с темой: волна, громкость, эффект текста, шрифт, уголки на обложке.
 * Встроенные темы ставят свой набор при выборе (таблица ниже), свои темы хранят набор в файле.
 */
data class LookSet(
    val wave: WaveStyle,
    val volume: VolStyle,
    val textFx: TextFx,
    val font: AppFont,
    /** null — уголки не трогать. */
    val brackets: Boolean? = null
)

/** Что в палитре (ряд кружков в списке тем): иконки, тень иконок, полоса, текст. */
fun Colorway.palette(): List<Color> = listOf(accent, accent2) + stripe + text

/** Вернуть палитру обратно в поля темы. Размер должен совпасть с [palette]. */
fun Colorway.withPalette(p: List<Color>): Colorway {
    val n = stripe.size
    if (p.size != 3 + n) return this
    return copy(accent = p[0], accent2 = p[1], stripe = p.subList(2, 2 + n).toList(), text = p[2 + n])
}

/** Поменять местами два цвета палитры. */
fun Colorway.swapPalette(a: Int, b: Int): Colorway {
    val p = palette().toMutableList()
    if (a !in p.indices || b !in p.indices || a == b) return this
    val t = p[a]
    p[a] = p[b]
    p[b] = t
    return withPalette(p)
}

/** Одна строка в списке «Все цвета» редактора темы. */
class ColorRole(val id: String, val label: String, val group: String)

/** Свои темы: хранение, файл для отправки друзьям, разбор присланного файла. */
object ThemeStore {
    const val EXT = "neutheme"
    private const val VERSION = 1

    /**
     * Темы со своим оформлением поверх цветов: рамка, печать обложек, свои картинки, прорези.
     * Это все встроенные, кроме «простых» (у них нечего включать) и динамической «Стихии».
     */
    val fxKeys: Set<String> by lazy {
        Colorways.all.map { it.key }.toSet() - setOf("classic", "thermo", "motion", "dusk", "esfeer", "elements", "zring", "drexciya", "pixel3d", "pixel3d_night")
    }

    /** Свои темы в порядке создания. Состояние Compose: список в меню обновляется сам. */
    var custom by mutableStateOf<List<Colorway>>(emptyList())
        private set

    private var looks = mapOf<String, LookSet>()
    private var stamps = mapOf<String, Long>()
    private var loaded = false

    // ───────────── наборы вида встроенных тем (раньше жили в Look.chooseColors) ─────────────

    private val bundles: Map<String, LookSet> = mapOf(
        PX_SKY to LookSet(WaveStyle.PIXEL_PHOTO, VolStyle.LINE, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        PX_DENIM to LookSet(WaveStyle.PIXEL_PHOTO, VolStyle.LINE, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        PX_GLASS to LookSet(WaveStyle.PIXEL_PHOTO, VolStyle.LINE, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        PORTAL to LookSet(WaveStyle.PORTAL, VolStyle.LINE, TextFx.PLAIN, AppFont.DEER, brackets = false),
        "drexciya" to LookSet(WaveStyle.DREXCIYA, VolStyle.NONE, TextFx.PLAIN, AppFont.DREXCIYA, brackets = false),
        "pixel3d" to LookSet(WaveStyle.PIXEL3D, VolStyle.CUBES, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        "pixel3d_night" to LookSet(WaveStyle.PIXEL3D, VolStyle.CUBES, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        "gesamt" to LookSet(WaveStyle.GESAMT, VolStyle.NONE, TextFx.PLAIN, AppFont.GESAMT, brackets = false),
        CUBE_THEME to LookSet(WaveStyle.ECHO, VolStyle.LINE, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        "zring" to LookSet(WaveStyle.ZRING, VolStyle.NONE, TextFx.PLAIN, AppFont.GROTESK, brackets = false),
        // Brodinski · Brava: красная линия-волна и радужный столбик с обложки, красный текст с синим разносом, шрифт «Брава»
        "brava" to LookSet(WaveStyle.BRAVA, VolStyle.BRAVA, TextFx.DUO, AppFont.BRAVA),
        // Aleph: волна платы с алефом-ползунком, громкость — луч; «Lamp»: луч, простой алеф, дым и звёзды, громкость — лампа
        ALEPH_THEME to LookSet(WaveStyle.CIRCUIT, VolStyle.ALEPH_RAY, TextFx.DUO, AppFont.ALEPH),
        ALEPH_LAMP_THEME to LookSet(WaveStyle.CIRCUIT_RAY, VolStyle.ALEPH_LAMP, TextFx.PLAIN, AppFont.ALEPH),
        "elements" to LookSet(WaveStyle.ELEMENT, VolStyle.ELEMENT, TextFx.DUO, AppFont.GRIM),
        "petri" to LookSet(WaveStyle.ECHO, VolStyle.GLOW, TextFx.DUO, AppFont.GROTESK),
        "gravure" to LookSet(WaveStyle.WIRE, VolStyle.LINE, TextFx.PLAIN, AppFont.POSTER),
        "magic" to LookSet(WaveStyle.TONGUES, VolStyle.HALFTONE, TextFx.DUO, AppFont.GRIMOIRE),
        "cutout" to LookSet(WaveStyle.TONGUES, VolStyle.LINE, TextFx.PLAIN, AppFont.CUTOUT),
        "pisces" to LookSet(WaveStyle.SCALES, VolStyle.HALFTONE, TextFx.DUO, AppFont.NEPTUNE),
        "medusa" to LookSet(WaveStyle.GAZE, VolStyle.HALFTONE, TextFx.PLAIN, AppFont.STONE),
        "kali" to LookSet(WaveStyle.GARLAND, VolStyle.GRAIN, TextFx.DUO, AppFont.KALI),
        "michael" to LookSet(WaveStyle.WINGS, VolStyle.STREAKS, TextFx.PLAIN, AppFont.SPUR),
        "dore" to LookSet(WaveStyle.EMPYREAN, VolStyle.GRAIN, TextFx.PLAIN, AppFont.GRIT),
        "castle" to LookSet(WaveStyle.HATCH, VolStyle.HATCH, TextFx.PLAIN, AppFont.GOTHIC),
        "ruins" to LookSet(WaveStyle.IVY, VolStyle.CHAIN, TextFx.DUO, AppFont.FRAKTUR),
        "greenknight" to LookSet(WaveStyle.PRINT, VolStyle.HALFTONE, TextFx.OUTLINE, AppFont.GRIM),
        // Mayhem: готовая волна, тонкая линия громкости, обычный текст; вид держат шрифт и цвета, а не эффекты
        MOSAIC to LookSet(WaveStyle.TRAM, VolStyle.PIPE, TextFx.PLAIN, AppFont.ANSI),
        ANSI to LookSet(WaveStyle.KAIJU, VolStyle.PIXELS, TextFx.PLAIN, AppFont.ANSI),
        "mayhem_red" to LookSet(WaveStyle.SIGNAL, VolStyle.LINE, TextFx.PLAIN, AppFont.MAYHEM),
        "mayhem_bw" to LookSet(WaveStyle.SIGNAL, VolStyle.LINE, TextFx.PLAIN, AppFont.MAYHEM),
        "prism" to LookSet(WaveStyle.CHROME, VolStyle.GLOW, TextFx.TRAIL, AppFont.LIQUID),
        "grunge" to LookSet(WaveStyle.GRUNGE, VolStyle.STREAKS, TextFx.OUTLINE, AppFont.DISTRESS),
        "oil" to LookSet(WaveStyle.OIL, VolStyle.GRAIN, TextFx.RIPPLE, AppFont.PUDDLE),
        "toner" to LookSet(WaveStyle.TONER, VolStyle.HALFTONE, TextFx.DUO, AppFont.FAX),
        "matrix" to LookSet(WaveStyle.LED, VolStyle.DOTGRID, TextFx.DOTS, AppFont.CRT),
        "dither" to LookSet(WaveStyle.DITHER, VolStyle.PIXELS, TextFx.DUO, AppFont.ARCADE),
        "glitch" to LookSet(WaveStyle.GLITCH, VolStyle.SLICE, TextFx.STRIPES, AppFont.GLITCH),
        "leaf" to LookSet(WaveStyle.LEAF, VolStyle.GRAIN, TextFx.OUTLINE, AppFont.CELLS),
        "ornament" to LookSet(WaveStyle.IVY, VolStyle.CHAIN, TextFx.PLAIN, AppFont.BLACKLETTER),
        "entity_paper" to LookSet(WaveStyle.ENTITY, VolStyle.ROBE, TextFx.DUO, AppFont.GRIT),
        "entity_vhs" to LookSet(WaveStyle.VHS, VolStyle.RADIANCE, TextFx.STRIPES, AppFont.SCAN),
        "chladni" to LookSet(WaveStyle.OPART, VolStyle.HALFTONE, TextFx.STRIPES, AppFont.GROTESK),
        "knight" to LookSet(WaveStyle.KNIGHT, VolStyle.SWORD, TextFx.PLAIN, AppFont.PIXEL),
        "hermit" to LookSet(WaveStyle.LANTERN, VolStyle.STAR, TextFx.PLAIN, AppFont.HERMIT),
        "gunslinger" to LookSet(WaveStyle.GUNFIRE, VolStyle.KNIFE, TextFx.DUO, AppFont.GUN),
        "gunslinger2" to LookSet(WaveStyle.GUNFIRE2, VolStyle.KNIFE2, TextFx.DUO, AppFont.GUN),
        // плакаты «Страх», «Ведьма», «Пратт» и Inferno: у каждого своя волна, громкость, текст и шрифт
        "fear" to LookSet(WaveStyle.FEAR, VolStyle.HALFTONE, TextFx.DUO, AppFont.FRAKTUR),
        "hills" to LookSet(WaveStyle.FEAR, VolStyle.HALFTONE, TextFx.DUO, AppFont.FRAKTUR),
        "witch" to LookSet(WaveStyle.WOODS, VolStyle.LINE, TextFx.GHOST, AppFont.OMEN),
        "pratt" to LookSet(WaveStyle.LANCET, VolStyle.LINE, TextFx.DUO, AppFont.SCROLL),
        "stamp" to LookSet(WaveStyle.ECHO, VolStyle.GAUGE, TextFx.DUO, AppFont.GROTESK, brackets = false),
        "silver1" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "silver2" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "silver3" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "silver4" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "silver5" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "silver6" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "silver7" to LookSet(WaveStyle.CHROME, VolStyle.WHEEL, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "mercury" to LookSet(WaveStyle.MERCURY_BEADS, VolStyle.GLOW, TextFx.PLAIN, AppFont.MERCURY, brackets = false),
        "obsidian" to LookSet(WaveStyle.ORB, VolStyle.GLOW, TextFx.PLAIN, AppFont.OBSIDIAN, brackets = false),
        "inferno" to LookSet(WaveStyle.HEXES, VolStyle.GLOW, TextFx.DUO, AppFont.BLIPPO),
        // «Бестиарий» (семь плакатов со зверями): волна из вырезки с леопардом, громкость из вырезки со львом
        "wild" to LookSet(WaveStyle.WILD_LEOPARD, VolStyle.WILD_LION, TextFx.DUO, AppFont.HERMIT),
        DOT_BIBLE to LookSet(WaveStyle.HERBARIUM, VolStyle.PIXELS, TextFx.PLAIN, AppFont.KALI),
        DOT_HIGH to LookSet(WaveStyle.HAZE, VolStyle.DOTGRID, TextFx.DOTS, AppFont.DOTS),
        DOT_FORCE to LookSet(WaveStyle.PIXEL_MOTH, VolStyle.PIXELS, TextFx.PLAIN, AppFont.TALL),
        DOT_NIGHT_RED to LookSet(WaveStyle.RELIEF, VolStyle.DOTGRID, TextFx.PLAIN, AppFont.TALL),
        DOT_NIGHT_BW to LookSet(WaveStyle.TYPEWRITER, VolStyle.DOTGRID, TextFx.PLAIN, AppFont.TALL),
        DOT_INDIGO to LookSet(WaveStyle.FLOCK, VolStyle.HALFTONE, TextFx.DOTS, AppFont.GROTESK)
    )

    /** Набор вида темы; у «Классики», «Термо» и других без своего набора — null (вид не трогаем). */
    fun bundleOf(c: Colorway): LookSet? = if (c.custom) looks[c.key] else bundles[c.key]

    // ───────────── список ─────────────

    fun every(): List<Colorway> = Colorways.all + custom

    fun find(ctx: Context, key: String?): Colorway? {
        ensureLoaded(ctx) // свои темы грузятся при первом обращении, даже если выбрана встроенная
        if (key == null) return null
        Colorways.all.firstOrNull { it.key == key }?.let { return it }
        return custom.firstOrNull { it.key == key }
    }

    private fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "themes")

    @Synchronized
    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        loaded = true
        val files = dir(ctx).listFiles { f -> f.isFile && f.extension == EXT } ?: return
        val found = ArrayList<Triple<Long, Colorway, LookSet>>()
        for (f in files) {
            try {
                val p = parse(f.readText()) ?: continue
                found.add(Triple(p.created, p.colors.copy(custom = true), p.look))
            } catch (_: Exception) {
            }
        }
        found.sortBy { it.first }
        custom = found.map { it.second }
        looks = found.associate { it.second.key to it.third }
        stamps = found.associate { it.second.key to it.first }
    }

    // ───────────── создание, сохранение, удаление ─────────────

    fun newId(): String = "u_" + UUID.randomUUID().toString().replace("-", "").take(8)

    /** Свежее имя для темы «на основе другой». */
    private fun freeName(base: String): String {
        val taken = every().map { it.label }.toSet()
        var n = 2
        var name = "$base (своя)"
        while (name in taken) { name = "$base (своя $n)"; n++ }
        return name
    }

    /** Заготовка для редактора: null — «с чистого листа» (цвета «Классики», без плакатного оформления). */
    fun draftFrom(base: Colorway?): Colorway {
        if (base == null) {
            return Colorways.classic.copy(key = newId(), label = "Новая тема", custom = true, fx = "", baseKey = "")
        }
        // «Стихии» перекрашивается под выбранную стихию: своя тема берёт цвета той, что включена сейчас
        val src = if (base.key == "elements") elementColorway(Look.element) else base
        return src.copy(
            key = newId(), label = freeName(base.label), custom = true,
            baseKey = if (base.custom) base.baseKey else base.key,
            fx = if (base.fx in fxKeys) base.fx else ""
        )
    }

    /** Набор вида для заготовки: у основы свой, иначе — то, что включено сейчас. */
    fun lookFor(base: Colorway?): LookSet =
        (if (base == null) null else bundleOf(base)) ?: currentLook()

    fun currentLook(): LookSet = LookSet(Look.wave, Look.volume, Look.textFx, Look.font, Look.brackets)

    fun save(ctx: Context, c: Colorway, look: LookSet): Colorway {
        ensureLoaded(ctx)
        val name = c.label.trim().take(40).ifEmpty { "Моя тема" }
        val fixed = c.copy(label = name, custom = true, light = c.bg.luminance() > 0.4f)
        val created = stamps[fixed.key] ?: System.currentTimeMillis()
        val d = dir(ctx)
        d.mkdirs()
        File(d, fixed.key + "." + EXT).writeText(toJson(fixed, look, created))
        custom = if (custom.any { it.key == fixed.key }) custom.map { if (it.key == fixed.key) fixed else it } else custom + fixed
        looks = looks + (fixed.key to look)
        stamps = stamps + (fixed.key to created)
        return fixed
    }

    fun delete(ctx: Context, key: String) {
        ensureLoaded(ctx)
        File(dir(ctx), "$key.$EXT").delete()
        custom = custom.filter { it.key != key }
        looks = looks - key
        stamps = stamps - key
    }

    // ───────────── редактор: цвета по ролям ─────────────

    private val baseRoles: List<ColorRole> = listOf(
        ColorRole("bg", "Фон", "Фон"),
        ColorRole("surface", "Панели и шторки", "Фон"),
        ColorRole("inset", "Углубления: поля, поиск", "Фон"),
        ColorRole("tile", "Плитка без обложки", "Фон"),
        ColorRole("text", "Основной текст", "Текст"),
        ColorRole("textDim", "Приглушённый текст", "Текст"),
        ColorRole("textFaint", "Подсказки", "Текст"),
        ColorRole("textEcho", "Второй оттенок: тень, контур", "Текст"),
        ColorRole("trActive", "Перевод: текущая строка", "Текст"),
        ColorRole("trIdle", "Перевод: остальные", "Текст"),
        ColorRole("accent", "Иконки", "Иконки и акценты"),
        ColorRole("accent2", "Тень иконок, контуры", "Иконки и акценты"),
        ColorRole("danger", "Предупреждение", "Иконки и акценты"),
        ColorRole("ink", "Яркие штрихи: позиция, громкость", "Иконки и акценты"),
        ColorRole("lines", "Рамки и линии", "Линии"),
        ColorRole("echo0", "Волна 1: у позиции", "Волна-перемотка"),
        ColorRole("echo1", "Волна 2", "Волна-перемотка"),
        ColorRole("echo2", "Волна 3", "Волна-перемотка"),
        ColorRole("echo3", "Волна 4: у края", "Волна-перемотка"),
        ColorRole("knob", "Ползунок: кружок", "Ползунок"),
        ColorRole("track", "Ползунок: дорожка", "Ползунок"),
        ColorRole("artTop", "Обложка без картинки: верх", "Обложки"),
        ColorRole("artBottom", "Обложка без картинки: низ", "Обложки"),
        ColorRole("grainTop", "Зерно: верх", "Обложки"),
        ColorRole("grainBottom", "Зерно: низ", "Обложки")
    )

    /** Роли этой темы: полос столько, сколько цветов в её полосе (у одних три, у других пять). */
    fun rolesOf(c: Colorway): List<ColorRole> {
        val stripes = c.stripe.indices.map { ColorRole("stripe$it", "Полоса ${it + 1}", "Полоса под шторкой") }
        return baseRoles.takeWhile { it.group != "Ползунок" } + stripes + baseRoles.dropWhile { it.group != "Ползунок" }
    }

    private fun idx(id: String): Int = id.last().digitToInt()

    fun roleColor(c: Colorway, id: String): Color = when {
        id.startsWith("echo") && id != "echoFade" -> c.echo.getOrElse(idx(id)) { Color.Black }
        id.startsWith("stripe") -> c.stripe.getOrElse(idx(id)) { Color.Black }
        id == "lines" -> c.line.copy(alpha = 1f)
        else -> slot(c, id)
    }

    fun withRole(c: Colorway, id: String, v: Color): Colorway = when {
        id.startsWith("echo") && id != "echoFade" -> {
            val i = idx(id)
            if (i !in c.echo.indices) c
            else {
                val e = c.echo.toMutableList()
                e[i] = v
                // последний цвет волны растворяется в прозрачность
                c.copy(echo = e, echoFade = if (i == e.lastIndex) v.copy(alpha = 0f) else c.echoFade)
            }
        }
        id.startsWith("stripe") -> {
            val i = idx(id)
            if (i !in c.stripe.indices) c
            else c.copy(stripe = c.stripe.toMutableList().also { it[i] = v })
        }
        // цвет линий меняется, а их прозрачность у каждой своя — остаётся
        id == "lines" -> c.copy(
            line = v.copy(alpha = c.line.alpha),
            lineSoft = v.copy(alpha = c.lineSoft.alpha),
            lineStrong = v.copy(alpha = c.lineStrong.alpha)
        )
        else -> setSlot(c, id, v)
    }

    // ───────────── поля темы по именам (для файла) ─────────────

    private val slotIds = listOf(
        "bg", "surface", "text", "textDim", "textFaint", "accent", "accent2", "danger",
        "line", "lineSoft", "lineStrong", "inset", "knob", "track", "tile", "ink", "echoFade",
        "grainTop", "grainBottom", "artTop", "artBottom", "trActive", "trIdle", "textEcho"
    )

    private fun slot(c: Colorway, id: String): Color = when (id) {
        "bg" -> c.bg; "surface" -> c.surface; "text" -> c.text; "textDim" -> c.textDim
        "textFaint" -> c.textFaint; "accent" -> c.accent; "accent2" -> c.accent2; "danger" -> c.danger
        "line" -> c.line; "lineSoft" -> c.lineSoft; "lineStrong" -> c.lineStrong; "inset" -> c.inset
        "knob" -> c.knob; "track" -> c.track; "tile" -> c.tile; "ink" -> c.ink; "echoFade" -> c.echoFade
        "grainTop" -> c.grainTop; "grainBottom" -> c.grainBottom; "artTop" -> c.artTop
        "artBottom" -> c.artBottom; "trActive" -> c.trActive; "trIdle" -> c.trIdle; "textEcho" -> c.textEcho
        else -> Color.Black
    }

    private fun setSlot(c: Colorway, id: String, v: Color): Colorway = when (id) {
        "bg" -> c.copy(bg = v); "surface" -> c.copy(surface = v); "text" -> c.copy(text = v)
        "textDim" -> c.copy(textDim = v); "textFaint" -> c.copy(textFaint = v)
        "accent" -> c.copy(accent = v); "accent2" -> c.copy(accent2 = v); "danger" -> c.copy(danger = v)
        "line" -> c.copy(line = v); "lineSoft" -> c.copy(lineSoft = v); "lineStrong" -> c.copy(lineStrong = v)
        "inset" -> c.copy(inset = v); "knob" -> c.copy(knob = v); "track" -> c.copy(track = v)
        "tile" -> c.copy(tile = v); "ink" -> c.copy(ink = v); "echoFade" -> c.copy(echoFade = v)
        "grainTop" -> c.copy(grainTop = v); "grainBottom" -> c.copy(grainBottom = v)
        "artTop" -> c.copy(artTop = v); "artBottom" -> c.copy(artBottom = v)
        "trActive" -> c.copy(trActive = v); "trIdle" -> c.copy(trIdle = v); "textEcho" -> c.copy(textEcho = v)
        else -> c
    }

    // ───────────── файл темы (.neutheme, обычный JSON) ─────────────

    private fun hex(c: Color): String = "#%08X".format(c.toArgb())

    private fun parseColor(s: String?): Color? {
        if (s == null) return null
        val t = s.trim().removePrefix("#")
        if (t.length != 6 && t.length != 8) return null
        val v = t.toLongOrNull(16) ?: return null
        return Color((if (t.length == 6) (0xFF000000L or v) else v).toInt())
    }

    fun toJson(c: Colorway, look: LookSet?, created: Long = System.currentTimeMillis()): String {
        val o = JSONObject()
        o.put("neutheme", VERSION)
        o.put("id", c.key)
        o.put("name", c.label)
        o.put("created", created)
        o.put("base", if (c.custom) c.baseKey else c.key)
        o.put("fx", c.fx)
        val k = JSONObject()
        for (id in slotIds) k.put(id, hex(slot(c, id)))
        val echo = JSONArray()
        c.echo.forEach { echo.put(hex(it)) }
        k.put("echo", echo)
        val stripe = JSONArray()
        c.stripe.forEach { stripe.put(hex(it)) }
        k.put("stripe", stripe)
        o.put("colors", k)
        if (look != null) {
            val l = JSONObject()
            l.put("wave", look.wave.key)
            l.put("volume", look.volume.key)
            l.put("textfx", look.textFx.key)
            l.put("font", look.font.key)
            look.brackets?.let { l.put("brackets", it) }
            o.put("look", l)
        }
        return o.toString(1)
    }

    internal fun importText(ctx: Context, text: String, backup: Boolean = false): Colorway {
        val parsed = requireNotNull(parse(text)) { "Неверный файл темы" }
        val c = parsed.colors
        if (backup) custom.firstOrNull { it.key == c.key }?.let { return it }
        return save(ctx, c.copy(key = if (backup) c.key else newId()), parsed.look)
    }

    private class Parsed(val colors: Colorway, val look: LookSet, val created: Long)

    private fun parse(text: String): Parsed? {
        val o = JSONObject(text)
        if (o.optInt("neutheme", 0) < 1) return null
        val k = o.optJSONObject("colors") ?: return null
        var c = Colorways.classic
        for (id in slotIds) parseColor(k.optString(id, null))?.let { c = setSlot(c, id, it) }
        val echo = k.optJSONArray("echo")
        if (echo != null && echo.length() == 4) {
            val list = (0 until 4).map { parseColor(echo.optString(it, null)) ?: c.echo[it] }
            c = c.copy(echo = list)
        }
        val stripe = k.optJSONArray("stripe")
        if (stripe != null && stripe.length() in 2..8) {
            val list = (0 until stripe.length()).map { parseColor(stripe.optString(it, null)) ?: c.stripe.first() }
            c = c.copy(stripe = list)
        }
        val fx = o.optString("fx", "").let { if (it in fxKeys) it else "" }
        val base = o.optString("base", "").let { b -> if (Colorways.all.any { it.key == b }) b else "" }
        val key = o.optString("id", "").let { if (it.matches(Regex("u_[0-9a-f]{8}"))) it else newId() }
        c = c.copy(
            key = key,
            label = o.optString("name", "Тема").trim().take(40).ifEmpty { "Тема" },
            custom = true, baseKey = base, fx = fx,
            light = c.bg.luminance() > 0.4f
        )
        val l = o.optJSONObject("look")
        val look = LookSet(
            wave = WaveStyle.entries.firstOrNull { it.key == l?.optString("wave") } ?: Look.wave,
            volume = VolStyle.entries.firstOrNull { it.key == l?.optString("volume") } ?: Look.volume,
            textFx = TextFx.entries.firstOrNull { it.key == l?.optString("textfx") } ?: Look.textFx,
            font = AppFont.entries.firstOrNull { it.key == l?.optString("font") } ?: Look.font,
            brackets = if (l != null && l.has("brackets")) l.optBoolean("brackets", true) else null
        )
        return Parsed(c, look, o.optLong("created", System.currentTimeMillis()))
    }
}
