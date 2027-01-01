package com.example.neuplayer

import kotlinx.coroutines.CancellationException
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

/**
 * Подбор бесплатного аналога для трека из чужого плейлиста (Spotify, Apple Music…).
 * Ищет «исполнитель + название» по очереди в выбранных источниках (SoundCloud, Bandcamp, YouTube, Audius),
 * оценивает каждый найденный вариант и берёт лучший. Ремиксы, лайвы, каверы, караоке и «замедленные» версии
 * отбрасываются, если их не было в оригинальном названии; длительность сверяется, когда она известна.
 */
object TrackMatcher {
    class Match(val track: WebTrack, val score: Double)

    /** Минимальная оценка, с которой вариант считается тем самым треком. */
    const val ACCEPT = 0.75

    /** Оценка, после которой остальные источники можно не опрашивать. */
    private const val GREAT = 0.95

    private val diacritics = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val spaces = Regex("\\s+")
    private val featRe = Regex("""[(\[]\s*(?:feat|ft|featuring|with|prod)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val dashFeatRe = Regex("""\s[-–—]\s*(?:feat|ft|featuring)\b.*$""", RegexOption.IGNORE_CASE)
    private val versionWords = "remaster(?:ed)?|mono|stereo|single version|album version|radio edit|explicit|bonus track|deluxe"
    private val versionBrRe = Regex("""[(\[]\s*(?:\d{4}\s+)?(?:$versionWords)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val versionDashRe = Regex("""\s[-–—]\s*(?:\d{4}\s+)?(?:$versionWords)[^\-–—]*$""", RegexOption.IGNORE_CASE)
    private val artistSplit = Regex(
        """\s*(?:,|&|;|/|\+|\bfeat\.?(?=\s)|\bft\.?(?=\s)|\bfeaturing\b|\bvs\.?(?=\s)|\bx\b|\band\b|\bи\b)\s*""",
        RegexOption.IGNORE_CASE
    )

    private val stop = setOf(
        "official", "video", "audio", "lyrics", "lyric", "hd", "hq", "music", "topic", "new", "full", "version", "original",
        "the", "a", "an", "of", "and", "feat", "ft", "prod", "vevo", "clip", "visualizer", "explicit", "remastered",
        "remaster", "song", "single", "album", "track", "free", "download", "клип", "текст", "премьера"
    )

    /** Приметы «не той» версии: если они есть у найденного, но не было у оригинала, вариант штрафуется. */
    private val markers = listOf(
        "remix", "live", "cover", "karaoke", "instrumental", "slowed", "sped up", "speed up", "nightcore", "reverb",
        "8d", "mashup", "bootleg", "tribute", "reaction", "tutorial", "lesson", "type beat", "minus", "ringtone",
        "acapella", "a cappella", "bass boosted", "bassboosted", "1 hour", "10 hours", "loop", "ремикс", "караоке", "минус", "кавер"
    )

    /** Название без «(feat. …)», «- Remastered 2011», «- Radio Edit» и подобного: оно только мешает сравнению. */
    fun cleanTitle(s: String): String = s
        .replace(featRe, " ")
        .replace(dashFeatRe, "")
        .replace(versionBrRe, " ")
        .replace(versionDashRe, "")
        .trim()

    /** Строчные буквы и цифры через пробел, без диакритики и знаков. */
    fun norm(s: String): String {
        val d = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(diacritics, "")
        val sb = StringBuilder(d.length)
        for (ch in d) sb.append(if (ch.isLetterOrDigit()) ch else ' ')
        return sb.toString().replace(spaces, " ").trim()
    }

    private fun tokens(s: String): List<String> = norm(s).split(' ').filter { it.isNotEmpty() }

    private val queryArtistSplit = Regex("""\s*(?:,|;|\bfeat\.?(?=\s)|\bft\.?(?=\s)|\bfeaturing\b)\s*""", RegexOption.IGNORE_CASE)

    /** Основной исполнитель для поискового запроса: первый из «A, B feat. C» («AC/DC» и «Simon & Garfunkel» не режем). */
    fun primaryArtist(artist: String): String = artist.split(queryArtistSplit).firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    /** Оценка варианта `c` для записи `want`; отрицательная — точно не то. */
    fun score(want: ImportItem, c: WebTrack): Double {
        if (c.isAlbum) return -1.0
        val wTitle = tokens(cleanTitle(want.title)).filter { it !in stop }
        if (wTitle.isEmpty()) return -1.0
        val wArtists = want.artist.split(artistSplit).map { tokens(it) }.filter { it.isNotEmpty() }
        val cTitle = tokens(c.title).toSet()
        val cArtist = tokens(c.artist).toSet()
        val pool = cTitle + cArtist

        val titleRatio = wTitle.count { it in cTitle }.toDouble() / wTitle.size
        val artistRatio = if (wArtists.isEmpty()) 1.0
        else wArtists.maxOf { toks -> toks.count { it in pool }.toDouble() / toks.size }

        // коротким названиям («Home», «Run») прощать пропущенные слова нельзя
        val needTitle = if (wTitle.size <= 2) 1.0 else 0.8
        if (titleRatio < needTitle || artistRatio < 0.5) return -1.0

        var s = 0.6 * titleRatio + 0.4 * artistRatio

        // лишние слова в названии («Part 2», «Extended», имя другого исполнителя)
        val known = wTitle.toSet() + wArtists.flatten().toSet()
        val extra = cTitle.count { it !in known && it !in stop && !it.all { ch -> ch.isDigit() } }
        s -= min(0.25, 0.05 * extra)

        // ремиксы, лайвы, каверы и прочее, чего не было в оригинале
        val cAll = " ${norm(c.title)} ${norm(c.artist)} "
        val wAll = " ${norm(want.title)} ${norm(want.artist)} "
        var pen = 0.0
        for (m in markers) {
            val key = " ${norm(m)} "
            if (key in cAll && key !in wAll) pen += 0.35
        }
        s -= min(pen, 0.7)

        // длительность
        if (want.durationMs > 0 && c.durationMs > 0) {
            val d = abs(want.durationMs - c.durationMs)
            s += when {
                d <= 3_000 -> 0.12
                d <= 8_000 -> 0.06
                d > 20_000 && d > want.durationMs / 4 -> -0.35
                else -> 0.0
            }
        } else if (want.durationMs == 0L && c.durationMs > 15 * 60_000L) {
            s -= 0.3 // длинный микс вместо песни
        }
        return s
    }

    /** Лучший вариант из первого непустого набора источников; null — ничего подходящего. */
    suspend fun find(item: ImportItem, sources: List<WebSource>): Match? {
        val query = (primaryArtist(item.artist) + " " + cleanTitle(item.title)).trim()
        if (query.isEmpty()) return null
        var best: Match? = null
        for (src in sources) {
            val list = try {
                WebSearch(src, query).first()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            for (t in list) {
                val sc = score(item, t)
                if (sc >= ACCEPT && (best == null || sc > best.score)) best = Match(t, sc)
            }
            if (best != null && best.score >= GREAT) break
        }
        return best
    }
}
