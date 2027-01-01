package com.example.neuplayer

/**
 * Для треков без тегов исполнителя пробует понять «исполнитель — название» по имени файла.
 * В MediaStore у таких файлов название = имя файла без расширения.
 *
 * Правила (по убыванию надёжности):
 * 1. «Artist - Title», «01 - Artist - Title», «Artist_-_Title» — делим по « - ».
 * 2. «The_Hacker_The_Lot_Radio_09-2» — нет разделителя, но начало совпадает с исполнителем,
 *    который уже есть в библиотеке (самое длинное совпадение из 1–5 слов).
 * Если не уверены — трек остаётся как был.
 */
object FileNames {
    private const val UNKNOWN = "Неизвестный исполнитель"
    private val spaces = Regex("\\s+")

    // «01 - », «01. », «(01) », «01) », а также «01 » с нулём в начале; «50 Cent - …» и «2Pac - …» не трогаем
    private val lead = Regex("""^(?:\(?\d{1,3}\)?\s*[.\-–)]\s*|0\d\s+)""")
    private val dash = Regex("""\s+[-–—]\s+""")

    private fun clean(raw: String): String = raw.replace('_', ' ').replace(spaces, " ").trim()

    private val ext = Regex("""\.(mp3|m4a|flac|wav|ogg|opus|aac)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
    private val brackets = Regex("""[(\[\{][^()\[\]\{\}]*[)\]\}]""")
    private val site = Regex("""(?:https?://|www\.)\S+|[\p{L}\p{N}-]+\.(?:com|net|ru|org|fm|me|cc|su|kz|ua|by|info|top|pro|club|online|site|uz|xyz)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
    private val noise = Regex(
        """(?<![\p{L}\p{N}])(?:скачать|бесплатн\p{L}*|слушать|онлайн|free\s+(?:download|mp3)|download|mp3|official(?:\s+(?:music|lyrics?))?(?:\s+(?:video|audio))?|lyrics?(?:\s+video)?|клип|премьера(?:\s+(?:песни|клипа|трека))?|новинк\p{L}*|хит|bass\s*boost(?:ed)?(?:\s+by\s.*$)?|бас\s*буст\p{L}*|\d{3}\s*(?:kbps|кбит)|hq|hd|4k|tik\s*tok|тик\s*ток)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val version = Regex(
        """(?<![\p{L}\p{N}])(?:remix|rmx|ремикс|slowed|sped\s*up|speed\s*up|reverb|nightcore|8d|edit|remaster(?:ed|ing)?|ремастер(?:инг)?|extended|version|версия)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val retimed = Regex(
        """(?<![\p{L}\p{N}])(?:remix|rmx|ремикс|slowed|sped\s*up|speed\s*up|reverb|nightcore|edit|extended)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val year = Regex("""(?<![\p{L}\p{N}])(?:19[5-9]\d|20[0-4]\d)(?:\s*(?:года|год|г\.?))?\s*$""")
    private val feat = Regex("""\s+(?:feat\.?|ft\.?|prod\.?(?:\s+by)?)\s.*$""", RegexOption.IGNORE_CASE)

    private fun strip(s: String): String = s.replace('_', ' ').replace(ext, " ").replace(brackets, " ")
        .replace(site, " ").replace(noise, " ").replace(spaces, " ").trim().replace(lead, "")
        .trim(' ', '-', '–', '—', '|', '·', ',')

    /** Варианты «исполнитель, название» для поиска: как есть, без приписок, без пометок о версии. */
    fun variants(artist: String, title: String): List<Pair<String, String>> {
        var a = strip(primaryArtist(artist))
        var n = strip(title)
        if (a.isEmpty()) split(n)?.let { a = it.first; n = it.second }
        if (a.isEmpty()) a = artist
        val parts = n.split(dash).map { it.replace(year, "").replace(feat, "").trim() }
            .filter { it.isNotEmpty() && ArtistWeb.nrm(it) != ArtistWeb.nrm(a) }
        val clean = parts.joinToString(" - ")
        val core = (parts.filterNot { version.containsMatchIn(it) }.ifEmpty { parts })
            .joinToString(" - ").replace(version, " ").replace(spaces, " ").trim().replace(year, "").trim()
        return listOf(artist to title, a to clean, a to core, a to parts.firstOrNull().orEmpty())
            .filter { it.second.isNotBlank() }.distinct()
    }

    fun sameName(found: String, want: String): Boolean {
        val f = ArtistWeb.nrm(found)
        val w = ArtistWeb.nrm(want)
        return f.isNotEmpty() && w.isNotEmpty() && (f == w || f.startsWith("$w ") || w.startsWith("$f "))
    }

    fun sameArtist(found: String, want: String): Boolean {
        val f = ArtistWeb.nrm(found)
        val w = ArtistWeb.nrm(want)
        return f.isNotEmpty() && w.isNotEmpty() && (f.contains(w) || w.contains(f))
    }

    /** Ремикс, slowed и т.п.: тайминги текста оригинала не подойдут. */
    fun altered(title: String): Boolean = retimed.containsMatchIn(title)

    /** «Artist - Title» → (Artist, Title); null — разделителя нет или результат сомнительный. */
    fun split(title: String): Pair<String, String>? {
        val s = clean(title).replace(lead, "").trim()
        val parts = s.split(dash).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val artist = parts.first()
        // «Artist - Song - Remix»: остаток целиком в названии, чтобы ничего не потерять
        val name = parts.drop(1).joinToString(" - ")
        if (artist.length > 60 || artist.all { it.isDigit() }) return null
        return artist to name
    }

    fun fixAll(tracks: List<Track>): List<Track> {
        // исполнители, которые уже известны по тегам: нормализованное имя → как записано
        val known = HashMap<String, String>()
        val counts = HashMap<String, Int>()
        for (t in tracks) {
            if (t.isBook || t.artist == UNKNOWN) continue
            val a = primaryArtist(t.artist)
            val k = ArtistWeb.nrm(a)
            if (k.length < 3) continue
            known.putIfAbsent(k, a)
            counts[k] = (counts[k] ?: 0) + 1
        }
        var changed = false
        val out = ArrayList<Track>(tracks.size)
        for (t in tracks) {
            if (t.isBook || t.artist != UNKNOWN) {
                out.add(t)
                continue
            }
            val fixed = guess(t, known, counts)
            if (fixed != null) changed = true
            out.add(fixed ?: t)
        }
        if (!changed) return tracks
        // исполнители поменялись — возвращаем порядок «исполнитель, альбом, номер, название»
        return out.sortedWith(
            compareBy<Track>({ it.artist.lowercase() }, { it.album.lowercase() }, { it.trackNo }, { it.title.lowercase() })
        )
    }

    private fun guess(t: Track, known: Map<String, String>, counts: Map<String, Int>): Track? {
        split(t.title)?.let { (a, n) ->
            return t.copy(artist = a, title = n, albumArtist = a, guessed = true)
        }
        // без разделителя: ищем в начале имени уже известного исполнителя
        val words = clean(t.title).replace(lead, "").trim().split(' ').filter { it.isNotEmpty() }
        if (words.size < 2) return null
        for (n in minOf(5, words.size - 1) downTo 1) {
            val key = ArtistWeb.nrm(words.take(n).joinToString(" "))
            val display = known[key] ?: continue
            val rest = words.drop(n).joinToString(" ").trimStart('-', '–', '—', ' ').trim()
            if (rest.isEmpty()) continue
            // исполнитель из одного слова легко совпадает с началом названия («Air Conditioning»):
            // верим только длинным именам, у которых в библиотеке уже не меньше трёх треков
            if (n < 2 && (key.length < 5 || (counts[key] ?: 0) < 3)) continue
            return t.copy(artist = display, title = rest, albumArtist = display, guessed = true)
        }
        return null
    }
}
