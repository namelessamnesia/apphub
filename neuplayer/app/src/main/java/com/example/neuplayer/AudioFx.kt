package com.example.neuplayer

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** Эквалайзер и бас. Живёт в одном процессе со службой воспроизведения, экран напрямую меняет настройки. */
object AudioFx {
    var fxOn by mutableStateOf(false)
        private set
    var levels by mutableStateOf(List(5) { 0 })
        private set
    var freqs by mutableStateOf(listOf(60, 230, 910, 3600, 14000))
        private set
    var minLevel by mutableIntStateOf(-1500)
        private set
    var maxLevel by mutableIntStateOf(1500)
        private set
    var bass by mutableIntStateOf(0)
        private set
    var preset by mutableStateOf("Свой")
        private set

    /** Авто-режим: на каждом треке пресет подбирается по жанру. */
    var auto by mutableStateOf(false)
        private set

    val presets: List<Pair<String, List<Int>>> = listOf(
        "Плоский" to listOf(0, 0, 0, 0, 0),
        "Бас" to listOf(6, 4, 0, 0, 0),
        "Вокал" to listOf(-2, 0, 3, 3, 1),
        "Яркий" to listOf(0, 0, 1, 4, 6),
        "Рок" to listOf(4, 2, -1, 2, 4),
        "Электроника" to listOf(5, 3, 0, 2, 4),
        "Классика" to listOf(3, 1, -1, 1, 3)
    )

    private var prefs: SharedPreferences? = null
    private var eq: Equalizer? = null
    private var bb: BassBoost? = null
    private var loaded = false

    private var muffled = false

    /** Глухой звук «из коробки»: временно режет средние и верхние частоты, настройки не меняет. */
    fun muffle(on: Boolean) {
        if (muffled == on) return
        muffled = on
        applyAll()
    }

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.getSharedPreferences("neu", Context.MODE_PRIVATE)
        prefs = p
        fxOn = p.getBoolean("eq_on", false)
        bass = p.getInt("eq_bass", 0)
        preset = p.getString("eq_preset", "Свой") ?: "Свой"
        auto = p.getBoolean("eq_auto", false)
        val s = p.getString("eq_levels", null)
        if (!s.isNullOrBlank()) {
            val l = s.split(',').mapNotNull { it.toIntOrNull() }
            if (l.isNotEmpty()) levels = l
        }
    }

    fun attach(ctx: Context, session: Int) {
        load(ctx)
        if (session == 0) return
        release()
        try {
            val e = Equalizer(0, session)
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            minLevel = range[0].toInt()
            maxLevel = range[1].toInt()
            freqs = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
            if (levels.size != n) levels = List(n) { 0 }
            eq = e
        } catch (ex: Exception) {
            eq = null
        }
        try {
            val b = BassBoost(0, session)
            if (b.strengthSupported) {
                bb = b
            } else {
                b.release()
                bb = null
            }
        } catch (ex: Exception) {
            bb = null
        }
        applyAll()
    }

    fun release() {
        try { eq?.release() } catch (_: Exception) {}
        try { bb?.release() } catch (_: Exception) {}
        eq = null
        bb = null
    }

    private fun applyAll() {
        val e = eq
        if (e != null) {
            try {
                e.setEnabled(fxOn || muffled)
                val shown = if (!muffled) { if (fxOn) levels else List(levels.size) { 0 } } else List(levels.size) { i ->
                    val hz = freqs.getOrElse(i) { 1000 }
                    if (hz < 300) 0 else if (hz < 700) -700 else minLevel
                }
                shown.forEachIndexed { i, l ->
                    e.setBandLevel(i.toShort(), l.coerceIn(minLevel, maxLevel).toShort())
                }
            } catch (_: Exception) {
            }
        }
        val b = bb
        if (b != null) {
            try {
                b.setEnabled(fxOn && bass > 0)
                b.setStrength(bass.toShort())
            } catch (_: Exception) {
            }
        }
    }

    private fun save() {
        prefs?.edit()
            ?.putBoolean("eq_on", fxOn)
            ?.putInt("eq_bass", bass)
            ?.putString("eq_levels", levels.joinToString(","))
            ?.putString("eq_preset", preset)
            ?.putBoolean("eq_auto", auto)
            ?.apply()
    }

    fun toggle() {
        fxOn = !fxOn
        save()
        applyAll()
    }

    fun updateLevel(i: Int, mb: Int) {
        val l = levels.toMutableList()
        if (i !in l.indices) return
        l[i] = mb.coerceIn(minLevel, maxLevel)
        levels = l
        preset = "Свой"
        auto = false
        save()
        applyAll()
    }

    fun updateBass(v: Int) {
        bass = v.coerceIn(0, 1000)
        save()
        applyAll()
    }

    /** Ручной выбор пресета (выключает авто-режим). */
    fun applyPreset(name: String) {
        auto = false
        setPresetInternal(name)
    }

    private fun setPresetInternal(name: String) {
        val g = presets.firstOrNull { it.first == name }?.second ?: return
        val n = levels.size
        levels = List(n) { i ->
            val src = if (n == 1) 0 else (i * 4.0 / (n - 1)).roundToInt()
            (g[src] * 100).coerceIn(minLevel, maxLevel)
        }
        preset = name
        save()
        applyAll()
    }

    @JvmName("applyAutoMode")
    fun setAuto(on: Boolean) {
        auto = on
        if (on) fxOn = true
        save()
        applyAll()
    }

    private val autoMap: Map<String, String> = mapOf(
        "Техно" to "Электроника", "Хаус" to "Электроника", "Транс" to "Электроника",
        "Электро" to "Электроника", "Электронная" to "Электроника", "IDM" to "Электроника",
        "Drum & Bass" to "Электроника", "Дабстеп" to "Электроника", "Итало-диско" to "Электроника",
        "Диско" to "Электроника",
        "Рок" to "Рок", "Панк" to "Рок", "Метал" to "Рок",
        "Классика" to "Классика", "Джаз" to "Классика", "Саундтрек" to "Классика", "Эмбиент" to "Классика",
        "Хип-хоп" to "Бас", "Регги / Даб" to "Бас", "Фанк" to "Бас", "Трип-хоп" to "Бас",
        "Поп" to "Яркий", "Синти-поп / New wave" to "Яркий",
        "Соул / R&B" to "Вокал", "Блюз" to "Вокал", "Фолк / Кантри" to "Вокал",
        "Латино" to "Вокал", "Мировая" to "Вокал"
    )

    /** Вызывается при смене трека: в авто-режиме подбирает пресет по жанру. */
    fun autoFor(genres: List<String>) {
        if (!auto) return
        val name = genres.firstNotNullOfOrNull { autoMap[it] } ?: "Плоский"
        if (preset != name) setPresetInternal(name)
    }
}
