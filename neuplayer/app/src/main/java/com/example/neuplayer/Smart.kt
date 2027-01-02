package com.example.neuplayer

import java.util.Locale

data class PlayStat(val count: Int, val last: Long)

data class TrackInfo(
    val t: Track,
    val genres: List<String>,
    val year: Int,
    val vocal: String,
    val country: String,
    val lang: String,
    val lossless: Boolean,
    val lenBucket: Int
)

data class SmartFilter(
    val genres: Set<String> = emptySet(),
    val decades: Set<Int> = emptySet(),
    val years: Set<Int> = emptySet(),
    val strictGenres: Boolean = true,
    val vocals: Set<String> = emptySet(),
    val countries: Set<String> = emptySet(),
    val langs: Set<String> = emptySet(),
    val lengths: Set<Int> = emptySet(),
    val flags: Set<String> = emptySet(),
    val quality: String = "",
    val query: String = "",
    val limit: Int = 0,
    val sort: String = "rand",
    val a: Long = 0, val b: Long = 0, val op: String = "minus",
    val exclude: String = "", val minutes: Int = 0,
    val bpmMin: Int = 0, val bpmMax: Int = 0
)

private val splitRe = Regex("""\s+(?:feat\.?|ft\.?|featuring|vs\.?|with)\s+|\s*[;,]\s*""", RegexOption.IGNORE_CASE)

/** Основной исполнитель без «feat.» и перечислений. */
fun primaryArtist(name: String): String = name.split(splitRe).first().trim()

/**
 * Относится ли трек к исполнителю [name]: тег совпадает целиком, или исполнитель назван в перечислении («X feat. Y», «Y, X»),
 * или это основной исполнитель, определённый по папке для «Неизвестный исполнитель». Регистр не важен.
 */
fun artistMatches(t: Track, name: String): Boolean {
    if (name.isBlank()) return false
    if (t.artist.equals(name, ignoreCase = true)) return true
    if (t.artist.split(splitRe).any { it.trim().equals(name, ignoreCase = true) }) return true
    return artistOf(t).equals(name, ignoreCase = true)
}

private val genreRules: List<Pair<String, List<String>>> = listOf(
    "Трип-хоп" to listOf("trip hop", "trip-hop", "triphop"),
    "Техно" to listOf("techno", "техно"),
    "Хаус" to listOf("house", "хаус"),
    "Транс" to listOf("trance"),
    "Эмбиент" to listOf("ambient", "drone", "new age"),
    "IDM" to listOf("idm", "braindance", "glitch", "intelligent"),
    "Drum & Bass" to listOf("drum and bass", "drum & bass", "dnb", "jungle"),
    "Дабстеп" to listOf("dubstep", "grime"),
    "Итало-диско" to listOf("italo"),
    "Диско" to listOf("disco"),
    "Электро" to listOf("=electro", "electroclash", "electro funk"),
    "Синти-поп / New wave" to listOf("synth", "new wave", "darkwave", "coldwave"),
    "Фанк" to listOf("funk"),
    "Соул / R&B" to listOf("soul", "r&b", "rnb", "rhythm and blues"),
    "Хип-хоп" to listOf("hip hop", "hip-hop", "hiphop", "rap", "trap"),
    "Панк" to listOf("punk"),
    "Метал" to listOf("metal"),
    "Поп" to listOf("pop"),
    "Рок" to listOf("rock", "grunge", "indie", "alternative", "shoegaze"),
    "Джаз" to listOf("jazz"),
    "Блюз" to listOf("blues"),
    "Классика" to listOf("classical", "baroque", "opera", "orchestr", "symphon"),
    "Саундтрек" to listOf("soundtrack", "score", "=ost"),
    "Фолк / Кантри" to listOf("folk", "country", "bluegrass"),
    "Регги / Даб" to listOf("reggae", "ska", "dub"),
    "Латино" to listOf("latin", "salsa", "bossa", "samba", "tango"),
    "Мировая" to listOf("world", "ethnic", "afro"),
    "Электронная" to listOf("electronic", "electronica", "dance", "edm", "breakbeat", "downtempo")
)

private val genreSplit = Regex("[;/,|]")

/** Приводит теги жанра к понятным группам. strict=true — только известные жанры (для тегов из интернета). */
fun normGenres(raw: String, strict: Boolean = false): List<String> {
    val out = LinkedHashSet<String>()
    for (part in raw.split(genreSplit)) {
        val tok = part.trim().lowercase()
        if (tok.isEmpty() || tok.all { it.isDigit() } || tok.startsWith("(")) continue
        var hit: String? = null
        for ((name, keys) in genreRules) {
            if (keys.any { k -> if (k.startsWith("=")) tok == k.substring(1) else if (k == "rap" || k == "dub") tok.split(' ', '-').contains(k) else tok.contains(k) }) {
                hit = name
                break
            }
        }
        if (hit != null) out.add(hit)
        else if (!strict) out.add(tok.replaceFirstChar { it.uppercase() })
    }
    return out.toList()
}

private val yearRe = Regex("""(?<!\d)(19[4-9]\d|20[0-3]\d)(?!\d)""")

fun yearFromPath(folder: String): Int {
    for (seg in folder.trim('/').split('/').reversed()) {
        val m = yearRe.find(seg)
        if (m != null) return m.value.toInt()
    }
    return 0
}

private val losslessExt = setOf("flac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff", "alac")
/** Исполнитель трека: из тега, а если его нет — из папки Music/<Исполнитель>/... */
fun artistOf(t: Track): String {
    val a = primaryArtist(t.artist)
    if (a.isNotEmpty() && a != "Неизвестный исполнитель") return a
    val segs = t.folder.trim('/').split('/').filter { it.isNotEmpty() }
    if (segs.size >= 2 && segs[0].equals("music", ignoreCase = true)) {
        return segs[1]
            .replace(Regex("""\s*[-–]?\s*(full\s+)?discograph(y|ie)\b.*""", RegexOption.IGNORE_CASE), "")
            .trim()
    }
    return ""
}

/** Данные об исполнителе трека: по исполнителю, затем по исполнителю альбома. */
fun metaFor(t: Track, meta: Map<String, ArtistMeta>): ArtistMeta? {
    val a = meta[artistOf(t).lowercase()]
    if (a != null && a.found) return a
    val b = meta[primaryArtist(t.albumArtist).lowercase()]
    return if (b != null && b.found) b else null
}

fun countryName(code: String): String =
    if (code.length == 2 && code !in setOf("XW", "XE", "XU", "XG")) Locale("", code).getDisplayCountry(Locale("ru")) else ""

/** Страна из ввода: русское название или двухбуквенный код. Пустая строка — не распознано. */
fun countryCode(input: String): String {
    val s = input.trim()
    if (s.isEmpty()) return ""
    if (s.length == 2 && s.all { it.isLetter() }) return s.uppercase()
    return Locale.getISOCountries().firstOrNull {
        Locale("", it).getDisplayCountry(Locale("ru")).equals(s, ignoreCase = true)
    } ?: ""
}

object Smart {
    fun build(
        tracks: List<Track>,
        meta: Map<String, ArtistMeta>,
        albums: Map<String, AlbumMeta> = emptyMap()
    ): List<TrackInfo> {
        val out = ArrayList<TrackInfo>(tracks.size)
        for (t in tracks) {
            if (t.isBook) continue
            val m = metaFor(t, meta)
            val am = albums[albumKey(t)]?.takeIf { it.found && t.album != "Неизвестный альбом" }
            val r = t.recording
            val genres = genresOf(t, meta, albums)
            val year = r.original.takeIf { it > 0 } ?: r.edition.takeIf { it > 0 }
                ?: t.year.takeIf { it in 1900..2100 } ?: yearFromPath(t.folder).takeIf { it > 0 }
                ?: am?.year?.takeIf { it in 1900..2100 } ?: 0
            val country = r.country.ifEmpty { m?.country.orEmpty() }.split('+')
                .map { countryName(it) }.filter { it.isNotBlank() }.distinct().joinToString(" / ")
            val lossless = isLossless(t)
            val bucket = when {
                t.durationMs < 180_000 -> 0
                t.durationMs < 360_000 -> 1
                t.durationMs < 1_200_000 -> 2
                else -> 3
            }
            out.add(TrackInfo(t, genres, year, r.voice, country, r.languageName(), lossless, bucket))
        }
        return out
    }

    fun filterGenres(i: TrackInfo, strict: Boolean): List<String> {
        if (!strict) return i.genres
        val r = i.t.recording
        if (r.genre.isNotBlank() && !r.estimated) return r.genre.split('|')
        return if (i.t.genre.isNotBlank()) normGenres(i.t.genre) else emptyList()
    }

    fun matches(i: TrackInfo, f: SmartFilter, favs: Set<Long>, stats: Map<Long, PlayStat>, now: Long): Boolean {
        if (f.genres.isNotEmpty() && filterGenres(i, f.strictGenres).ifEmpty { listOf("Без жанра") }.none { it in f.genres }) return false
        if (f.years.isNotEmpty() && i.year !in f.years) return false
        if (f.decades.isNotEmpty() && (i.year / 10 * 10) !in f.decades) return false
        if (f.vocals.isNotEmpty() && i.vocal.ifEmpty { "none" } !in f.vocals) return false
        if (f.countries.isNotEmpty() && i.country.ifEmpty { "Нет данных" }.split(" / ").none { it in f.countries }) return false
        if (f.langs.isNotEmpty() && i.lang.ifEmpty { "Не определён" } !in f.langs) return false
        if (f.lengths.isNotEmpty() && i.lenBucket !in f.lengths) return false
        if (f.quality == "lossless" && !i.lossless) return false
        if (f.quality == "lossy" && i.lossless) return false
        for (flag in f.flags) {
            val st = stats[i.t.id]
            val ok = when (flag) {
                "fav" -> i.t.id in favs
                "new30" -> i.t.addedSec * 1000 >= now - 30L * 86_400_000
                "unplayed" -> st == null || st.count == 0
                "six" -> st != null && st.last > 0 && st.last < now - 180L * 86_400_000
                "stale" -> st != null && st.last > 0 && st.last < now - 60L * 86_400_000
                "often" -> st != null && st.count >= 3
                else -> true
            }
            if (!ok) return false
        }
        if (f.query.isNotBlank() && !SearchText.loose(f.query).matches(i.t.title, i.t.artist, i.t.album)) return false
        return true
    }
}

/** Без потерь: по расширению или по битрейту m4a (ALAC). */
fun isLossless(t: Track): Boolean =
    t.recording.alac || t.ext in losslessExt || ((t.ext == "m4a" || t.ext == "mp4") && t.bitrate > 500_000)

/** Жанры одного трека: из тегов файла, а если их нет — из тегов исполнителя (MusicBrainz). */
fun genresOf(t: Track, meta: Map<String, ArtistMeta>, albums: Map<String, AlbumMeta> = emptyMap()): List<String> {
    val own = normGenres(t.genre)
    val specific = t.recording.genre.split('|').filter { it.isNotBlank() }
    if (specific.isNotEmpty() && !t.recording.estimated) return specific
    if (own.isNotEmpty()) return own
    if (t.album != "Неизвестный альбом") {
        val am = albums[albumKey(t)]
        if (am != null && am.found && am.genres.isNotEmpty()) return am.genres
    }
    if (specific.isNotEmpty()) return specific
    val m = metaFor(t, meta) ?: return emptyList()
    return m.tags.flatMap { normGenres(it, strict = true) }.distinct().take(2)
}
