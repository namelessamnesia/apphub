package com.example.neuplayer

/** Картинки для треков без обложки. Каждый шестой такой трек при переключении получает логотип. */
object RandomCover {
    private val all = intArrayOf(
        R.drawable.cover_01, R.drawable.cover_02, R.drawable.cover_03, R.drawable.cover_04, R.drawable.cover_05, R.drawable.cover_06, R.drawable.cover_07, R.drawable.cover_08, R.drawable.cover_09, R.drawable.cover_10, R.drawable.cover_11, R.drawable.cover_12, R.drawable.cover_13, R.drawable.cover_14, R.drawable.cover_15, R.drawable.cover_16, R.drawable.cover_17, R.drawable.cover_18, R.drawable.cover_19, R.drawable.cover_20, R.drawable.cover_21, R.drawable.cover_22, R.drawable.cover_23, R.drawable.cover_24, R.drawable.cover_25, R.drawable.cover_26, R.drawable.cover_27, R.drawable.cover_28, R.drawable.cover_29, R.drawable.cover_30, R.drawable.cover_31, R.drawable.cover_32, R.drawable.cover_33, R.drawable.cover_34, R.drawable.cover_35, R.drawable.cover_36
    )
    private val monoSet = intArrayOf(
        R.drawable.mono_01, R.drawable.mono_02, R.drawable.mono_03, R.drawable.mono_04, R.drawable.mono_05, R.drawable.mono_06, R.drawable.mono_07
    )
    private val petriSet = intArrayOf(
        R.drawable.petri_01, R.drawable.petri_02, R.drawable.petri_03, R.drawable.petri_04, R.drawable.petri_05, R.drawable.petri_06, R.drawable.petri_07, R.drawable.petri_08, R.drawable.petri_09, R.drawable.petri_10, R.drawable.petri_11, R.drawable.petri_12
    )
    private val gun2Set = intArrayOf(R.drawable.gun2_01, R.drawable.gun2_02, R.drawable.gun2_03)
    private val gunSet = intArrayOf(R.drawable.gun_01, R.drawable.gun_02, R.drawable.gun_03)
    private val hermitSet = intArrayOf(
        R.drawable.hermit_01, R.drawable.hermit_02, R.drawable.hermit_03, R.drawable.hermit_04, R.drawable.hermit_05, R.drawable.hermit_06
    )
    private val knightSet = intArrayOf(
        R.drawable.knight_01, R.drawable.knight_02, R.drawable.knight_03, R.drawable.knight_04, R.drawable.knight_05, R.drawable.knight_06
    )
    private val doreSet = intArrayOf(
        R.drawable.dore_01, R.drawable.dore_02, R.drawable.dore_03, R.drawable.dore_04, R.drawable.dore_05, R.drawable.dore_06
    )
    private val prismSet = intArrayOf(
        R.drawable.chrome_01, R.drawable.chrome_02, R.drawable.chrome_03, R.drawable.chrome_04, R.drawable.chrome_05, R.drawable.chrome_06, R.drawable.chrome_07, R.drawable.chrome_08, R.drawable.chrome_09, R.drawable.chrome_10, R.drawable.chrome_11, R.drawable.chrome_12
    )
    private val grungeSet = intArrayOf(
        R.drawable.grunge_01, R.drawable.grunge_02, R.drawable.grunge_03, R.drawable.grunge_04, R.drawable.grunge_05, R.drawable.grunge_06, R.drawable.grunge_07, R.drawable.grunge_08, R.drawable.grunge_09, R.drawable.grunge_10, R.drawable.grunge_11, R.drawable.grunge_12
    )
    private val oilSet = intArrayOf(
        R.drawable.liquid_01, R.drawable.liquid_02, R.drawable.liquid_03, R.drawable.liquid_04, R.drawable.liquid_05, R.drawable.liquid_06, R.drawable.liquid_07, R.drawable.liquid_08, R.drawable.liquid_09, R.drawable.liquid_10, R.drawable.liquid_11, R.drawable.liquid_12
    )
    private val tonerSet = intArrayOf(
        R.drawable.toner_01, R.drawable.toner_02, R.drawable.toner_03, R.drawable.toner_04, R.drawable.toner_05, R.drawable.toner_06, R.drawable.toner_07, R.drawable.toner_08, R.drawable.toner_09, R.drawable.toner_10
    )
    private val matrixSet = intArrayOf(
        R.drawable.matrix_01, R.drawable.matrix_02, R.drawable.matrix_03, R.drawable.matrix_04, R.drawable.matrix_05, R.drawable.matrix_06, R.drawable.matrix_07, R.drawable.matrix_08, R.drawable.matrix_09, R.drawable.matrix_10
    )
    private val ditherSet = intArrayOf(
        R.drawable.dither_01, R.drawable.dither_02, R.drawable.dither_03, R.drawable.dither_04, R.drawable.dither_05, R.drawable.dither_06, R.drawable.dither_07, R.drawable.dither_08, R.drawable.dither_09, R.drawable.dither_10, R.drawable.dither_11
    )
    private val glitchSet = intArrayOf(
        R.drawable.glitch_01, R.drawable.glitch_02, R.drawable.glitch_03, R.drawable.glitch_04, R.drawable.glitch_05, R.drawable.glitch_06, R.drawable.glitch_07, R.drawable.glitch_08
    )
    private val leafSet = intArrayOf(
        R.drawable.leaf_01, R.drawable.leaf_02, R.drawable.leaf_03, R.drawable.leaf_04, R.drawable.leaf_05, R.drawable.leaf_06, R.drawable.leaf_07, R.drawable.leaf_08, R.drawable.leaf_09
    )
    private val entSet = intArrayOf(
        R.drawable.ent_01, R.drawable.ent_02, R.drawable.ent_03, R.drawable.ent_04, R.drawable.ent_05, R.drawable.ent_06, R.drawable.ent_07, R.drawable.ent_08, R.drawable.ent_09, R.drawable.ent_10, R.drawable.ent_11, R.drawable.ent_12
    )
    private val vhsSet = intArrayOf(
        R.drawable.vhs_01, R.drawable.vhs_02, R.drawable.vhs_03, R.drawable.vhs_04, R.drawable.vhs_05, R.drawable.vhs_06, R.drawable.vhs_07, R.drawable.vhs_08, R.drawable.vhs_09, R.drawable.vhs_10
    )
    private val bibSet = intArrayOf(
        R.drawable.bib_01, R.drawable.bib_02, R.drawable.bib_03, R.drawable.bib_04, R.drawable.bib_05, R.drawable.bib_06, R.drawable.bib_07, R.drawable.bib_08, R.drawable.bib_09, R.drawable.bib_10, R.drawable.bib_11, R.drawable.bib_12, R.drawable.bib_13, R.drawable.bib_14, R.drawable.bib_15, R.drawable.bib_16, R.drawable.bib_17, R.drawable.bib_18, R.drawable.bib_19, R.drawable.bib_20
    )
    private val highSet = intArrayOf(
        R.drawable.high_01, R.drawable.high_02, R.drawable.high_03, R.drawable.high_04, R.drawable.high_05, R.drawable.high_06, R.drawable.high_07, R.drawable.high_08
    )
    private val frcSet = intArrayOf(
        R.drawable.frc_01, R.drawable.frc_02, R.drawable.frc_03, R.drawable.frc_04, R.drawable.frc_05, R.drawable.frc_06
    )
    private val nrSet = intArrayOf(
        R.drawable.nr_01, R.drawable.nr_02, R.drawable.nr_03, R.drawable.nr_04, R.drawable.nr_05, R.drawable.nr_06
    )
    private val nbSet = intArrayOf(
        R.drawable.nb_01, R.drawable.nb_02, R.drawable.nb_03, R.drawable.nb_04, R.drawable.nb_05, R.drawable.nb_06
    )
    private val indSet = intArrayOf(
        R.drawable.ind_01, R.drawable.ind_02, R.drawable.ind_03, R.drawable.ind_04, R.drawable.ind_05
    )
    private val bravaSet = intArrayOf(R.drawable.brava_01, R.drawable.brava_02, R.drawable.brava_03, R.drawable.brava_04)
    private val alephSet = intArrayOf(
        R.drawable.aleph_01, R.drawable.aleph_02, R.drawable.aleph_03, R.drawable.aleph_04, R.drawable.aleph_05, R.drawable.aleph_06
    )
    private val wildSet = intArrayOf(
        R.drawable.wild_01, R.drawable.wild_02, R.drawable.wild_03, R.drawable.wild_04, R.drawable.wild_05, R.drawable.wild_06, R.drawable.wild_07, R.drawable.wild_08, R.drawable.wild_09, R.drawable.wild_10, R.drawable.wild_11, R.drawable.wild_12
    )
    /** Ключ темы: у «Хладни», «Петри», «Доре», «Рыцаря» и тем с постеров свои картинки. */
    var theme = ""
    /** false — свои картинки темы выключены, для треков без обложки берутся общие (см. [of]). */
    var themeCovers = true
    private var lastId: Long? = null
    private var lastLogo = false
    private var count = 0

    /** Свой набор картинок темы; null — у темы своих нет, берутся общие. */
    private fun setFor(key: String): IntArray? = when (key) {
        "chladni" -> monoSet
        "petri" -> petriSet
        "gunslinger2" -> gun2Set
        "gunslinger" -> gunSet
        "hermit" -> hermitSet
        "knight" -> knightSet
        "dore" -> doreSet
        "prism" -> prismSet
        "grunge" -> grungeSet
        "oil" -> oilSet
        "toner" -> tonerSet
        "matrix" -> matrixSet
        "dither" -> ditherSet
        "glitch" -> glitchSet
        "leaf" -> leafSet
        ENT_PAPER -> entSet
        ENT_VHS -> vhsSet
        WILD -> wildSet
        DOT_BIBLE -> bibSet; DOT_HIGH -> highSet; DOT_FORCE -> frcSet
        DOT_NIGHT_RED -> nrSet; DOT_NIGHT_BW -> nbSet; DOT_INDIGO -> indSet
        BRAVA -> bravaSet
        ALEPH_THEME, ALEPH_LAMP_THEME -> alephSet
        else -> null
    }

    /** Есть ли у темы свои картинки (тогда в настройках показываем переключатель). */
    fun hasOwn(key: String): Boolean = setFor(key) != null

    /** Картинка для списков: у трека всегда одна и та же. */
    fun of(id: Long): Int {
        val set = (if (themeCovers) setFor(theme) else null) ?: all
        return set[kotlin.random.Random(id).nextInt(set.size)]
    }

    /** Трек без обложки стал текущим: считаем его один раз (экран и виджет получают одно и то же). */
    @Synchronized
    fun playing(id: Long): Int {
        if (id != lastId) {
            lastId = id
            count++
            lastLogo = count % 6 == 0
        }
        return peek(id)
    }

    /** То же без подсчёта — пока ещё неизвестно, есть ли у трека обложка. */
    @Synchronized
    fun peek(id: Long): Int = if (id == lastId && lastLogo) (if (theme == ALEPH_THEME || theme == ALEPH_LAMP_THEME) R.drawable.aleph_logo else R.drawable.logo_full) else of(id)
}

/** Картинки для радио без логотипа: у станции всегда одна и та же. */
fun radioCover(station: String): Int {
    val all = intArrayOf(R.drawable.radio_01, R.drawable.radio_02, R.drawable.radio_03, R.drawable.radio_04, R.drawable.radio_05)
    return all[Math.floorMod(station.hashCode(), all.size)]
}
