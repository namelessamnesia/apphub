package com.example.neuplayer

import kotlin.math.abs

/**
 * Поиск трека в своей библиотеке по исполнителю, названию и длительности.
 *
 * Нужен в двух местах: онлайн-трек, который уже есть на устройстве (скачан или был раньше), играет файлом, а не потоком,
 * и при импорте плейлиста треки сначала ищутся здесь, потом в сети.
 *
 * Осторожность важнее полноты: лучше не найти, чем подсунуть другую версию. Поэтому ремиксы, лайвы и вообще
 * треки с заметно другой длительностью (больше 8 с, при том же исполнителе — 15 с) не принимаются.
 */
class LocalIndex(tracks: List<Track>) {
    private val ids = HashMap<Long, Track>(tracks.size * 2)
    private val byTitle = HashMap<String, MutableList<Track>>()

    init {
        for (t in tracks) {
            ids[t.id] = t
            if (t.isLong) continue // книги и длинные записи — не песни
            val k = key(t.title)
            if (k.isNotEmpty()) byTitle.getOrPut(k) { ArrayList(2) }.add(t)
        }
    }

    fun byId(id: Long): Track? = ids[id]

    /** Трек из библиотеки или null. Без исполнителя не ищем: «Home» бывает у сотни авторов. */
    fun find(title: String, artist: String, durationMs: Long): Track? {
        if (artist.isBlank() || title.isBlank()) return null
        var best: Track? = null
        var bestScore = 0.0
        for ((v, a) in variants(title, artist)) {
            val cands = byTitle[key(v)] ?: continue
            for (t in cands) {
                val s = judge(v, a, durationMs, t)
                if (s > bestScore) {
                    bestScore = s
                    best = t
                }
            }
        }
        return best
    }

    private fun judge(title: String, artist: String, dur: Long, t: Track): Double {
        val tArtist = t.artist.ifBlank { t.albumArtist }
        val na = TrackMatcher.norm(artist)
        val sameArtist = na.isNotEmpty() && na == TrackMatcher.norm(tArtist)
        val both = dur > 0 && t.durationMs > 0
        if (both && abs(dur - t.durationMs) > (if (sameArtist) 15_000L else 8_000L)) return 0.0
        if (sameArtist) return 1.0
        // исполнитель записан иначе («The Weeknd» и «Weeknd, Ariana Grande»): сверяем словами тем же способом, что и подбор в сети
        val s = TrackMatcher.score(ImportItem(title, artist, dur), WebTrack("", t.title, tArtist, "", t.durationMs))
        if (s < 0.85) return 0.0
        if (!both && s < 0.95) return 0.0
        return s
    }

    companion object {
        private val junkBr = Regex(
            """\s*[(\[][^)\]]*\b(?:official|video|audio|lyrics?|clip|hd|hq|4k|visuali[sz]er|explicit|клип|текст|премьера)\b[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE
        )
        private val spaces = Regex("\\s+")
        private val dashSplit = Regex("""\s[-–—]\s""")

        /** Автоматические каналы YouTube: «Artist - Topic», «ArtistVEVO». */
        private val topicRe = Regex("""\s*[-–—]\s*Topic\s*$|\s*VEVO\s*$""", RegexOption.IGNORE_CASE)

        /**
         * Название и исполнитель для поиска текста песни у онлайн-трека: «Artist - Song (Official Video)» → (Song, Artist);
         * «- Topic» и VEVO у канала отбрасываются. Если разбора не вышло, берётся как есть.
         */
        internal fun lyricsNames(title: String, artist: String): Pair<String, String> {
            val v = variants(title, artist)
            return when {
                v.size >= 3 -> v[1]          // «Исполнитель - Название»: второй вариант — разобранный
                v.isNotEmpty() -> v[0]
                else -> title to artist
            }
        }

        /** Ключ для сравнения названий: без feat/Remastered, регистра, знаков и диакритики. */
        internal fun key(title: String): String = TrackMatcher.norm(TrackMatcher.cleanTitle(title))

        /**
         * Варианты (название, исполнитель) для поиска. У роликов YouTube название часто «Исполнитель - Песня (Official Video)»,
         * а в библиотеке лежит просто «Песня»: приписки отбрасываются, «Исполнитель - » отделяется.
         */
        internal fun variants(title: String, artist0: String): List<Pair<String, String>> {
            val artist = artist0.replace(topicRe, "").trim().ifEmpty { artist0 }
            val out = LinkedHashMap<String, String>()
            val t0 = TrackMatcher.cleanTitle(title).replace(junkBr, " ").replace(spaces, " ").trim()
            if (t0.isNotEmpty()) out.putIfAbsent(t0, artist)
            val p = t0.split(dashSplit, limit = 2)
            if (p.size == 2) {
                val left = p[0].trim()
                val right = p[1].trim()
                if (right.isNotEmpty() && left.isNotEmpty()) out.putIfAbsent(right, left) // «Исполнитель - Название»
                if (left.isNotEmpty() && right.isNotEmpty()) out.putIfAbsent(left, right) // «Название - Исполнитель»
            }
            return out.map { it.key to it.value }
        }
    }
}
