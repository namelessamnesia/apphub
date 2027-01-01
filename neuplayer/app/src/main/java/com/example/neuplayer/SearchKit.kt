package com.example.neuplayer

import java.text.Normalizer

/**
 * Умный поиск по библиотеке (без сети, всё считается на телефоне).
 *
 * Что умеет:
 *  - несколько слов в любом порядке («numb linkin» найдёт Linkin Park — Numb): каждое слово должно найтись
 *    в названии, исполнителе или альбоме;
 *  - «ё» = «е», без регистра, без знаков и диакритики (Beyoncé → beyonce, AC/DC → «ac dc» и «acdc»);
 *  - выше стоят совпадения с начала названия и с начала слова, ниже — из середины слова;
 *  - если ничего не нашлось, а запрос набран не в той раскладке — исправляет её (`ghbdtn` → «привет»);
 *  - если и так пусто — чинит опечатку в слове по словарю своей же библиотеки («linkin prak» → «linkin park»);
 *  - в выдаче, кроме треков, ещё исполнители и альбомы, чьё имя совпало с запросом.
 */
class SearchResult(
    val tracks: List<Track>,
    val artists: List<ArtistItem>,
    val albums: List<AlbumItem>,
    /** Если запрос исправили (раскладка или опечатка) — как его поняли. Иначе null. */
    val fixedQuery: String? = null
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && artists.isEmpty() && albums.isEmpty()

    fun withFixed(q: String) = SearchResult(tracks, artists, albums, q)

    companion object {
        val EMPTY = SearchResult(emptyList(), emptyList(), emptyList())
    }
}

/** Общие приёмы: нормализация текста, смена раскладки, расстояние между словами. */
object SearchText {
    private const val EN = "qwertyuiop[]asdfghjkl;'zxcvbnm,./`"
    private const val RU = "йцукенгшщзхъфывапролджэячсмитьбю.ё"
    private val toRu: Map<Char, Char>
    private val toEn: Map<Char, Char>

    init {
        val a = HashMap<Char, Char>()
        val b = HashMap<Char, Char>()
        for (i in EN.indices) {
            a[EN[i]] = RU[i]
            b[RU[i]] = EN[i]
        }
        toRu = a
        toEn = b
    }

    /** Нижний регистр, «ё»→«е», без диакритики, всё кроме букв и цифр — в одиночный пробел. */
    fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        var lastSpace = true
        fun put(ch: Char) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch)
                lastSpace = false
            } else if (!lastSpace) {
                sb.append(' ')
                lastSpace = true
            }
        }
        for (raw in s) {
            var ch = raw.lowercaseChar()
            if (ch == 'ё') ch = 'е'
            if (ch.code < 0x80 || ch.code in 0x400..0x4FF) {
                put(ch)
                continue
            }
            when (ch) {
                'ł' -> put('l')
                'ø' -> put('o')
                'đ' -> put('d')
                'ß' -> { put('s'); put('s') }
                'æ' -> { put('a'); put('e') }
                'œ' -> { put('o'); put('e') }
                else -> {
                    // латиница с диакритикой: é → e (кириллицу не трогаем, чтобы «й» не стала «и»)
                    val d = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)
                    for (x in d) {
                        if (Character.getType(x) != Character.NON_SPACING_MARK.toInt()) put(x)
                    }
                }
            }
        }
        if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1)
        return sb.toString()
    }

    /**
     * Тот же текст, набранный в другой раскладке: `ghbdtn` → «привет», «дштлшт» → `linkin`.
     * Null, если в запросе и латиница и кириллица сразу (или букв нет) — тогда исправлять нечего.
     */
    fun switchLayout(s: String): String? {
        val low = s.lowercase()
        var lat = 0
        var cyr = 0
        for (ch in low) {
            if (ch in 'a'..'z') lat++ else if (ch in 'а'..'я' || ch == 'ё') cyr++
        }
        val map = when {
            lat > 0 && cyr == 0 -> toRu
            cyr > 0 && lat == 0 -> toEn
            else -> return null
        }
        val sb = StringBuilder(low.length)
        for (ch in low) sb.append(map[ch] ?: ch)
        val r = sb.toString()
        return if (r == low) null else r
    }

    /** Расстояние Дамерау—Левенштейна (замена, вставка, удаление, перестановка соседних). Больше [limit] → limit+1. */
    fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev2 = IntArray(b.length + 1)
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > limit) return limit + 1
            val t = prev2
            prev2 = prev
            prev = cur
            cur = t
        }
        return prev[b.length]
    }

    private var cacheKey = ""
    private var cacheVal: Loose? = null

    /** Простой «мягкий» фильтр для одиночных проверок (умная подборка и т.п.); последний запрос запоминается. */
    @Synchronized
    fun loose(query: String): Loose {
        val c = cacheVal
        if (c != null && cacheKey == query) return c
        val l = Loose(query)
        cacheKey = query
        cacheVal = l
        return l
    }
}

/** Проверка «подходит ли набор строк под запрос»: все слова запроса есть где-то в строках; пробует и другую раскладку. */
class Loose(query: String) {
    private val direct: List<String>
    private val alt: List<String>

    init {
        val n = SearchText.norm(query)
        direct = if (n.isEmpty()) emptyList() else n.split(' ')
        val a = SearchText.switchLayout(query)?.let { SearchText.norm(it) } ?: ""
        alt = if (a.isEmpty()) emptyList() else a.split(' ')
    }

    val isEmpty: Boolean get() = direct.isEmpty()

    fun matches(vararg fields: String): Boolean {
        if (direct.isEmpty()) return true
        val ns = Array(fields.size) { SearchText.norm(fields[it]) }
        return allIn(direct, ns) || (alt.isNotEmpty() && allIn(alt, ns))
    }

    private fun allIn(toks: List<String>, ns: Array<String>): Boolean =
        toks.all { t -> ns.any { it.contains(t) || (t.length >= 3 && it.replace(" ", "").contains(t)) } }
}

/**
 * Индекс по библиотеке: тексты нормализуются один раз, а не на каждую букву запроса.
 * Строится при первом поиске и живёт, пока не поменялся список треков.
 */
class SearchIndex(tracks: List<Track>, artists: List<ArtistItem>, albums: List<AlbumItem>) {
    private class Entry(
        val t: Track,
        val title: String,
        val artist: String,
        val album: String,
        val albumArtist: String,
        val titleC: String,
        val artistC: String,
        val albumC: String
    )

    private class Scored(val e: Entry, val s: Float)

    private val entries: List<Entry>
    private val artistRows: List<ArtistItem>
    private val artistNames: List<String>
    private val artistC: List<String>
    private val albumRows: List<AlbumItem>
    private val albumNames: List<String>
    private val albumC: List<String>
    private val albumOwners: List<String>
    private val albumOwnersC: List<String>

    /** Все слова библиотеки и сколько раз они встречаются — для исправления опечаток. */
    private val vocab = HashMap<String, Int>()

    init {
        val list = ArrayList<Entry>(tracks.size)
        for (t in tracks) {
            val ti = SearchText.norm(t.title)
            val ar = SearchText.norm(t.artist)
            val al = SearchText.norm(t.album)
            val aa = SearchText.norm(t.albumArtist)
            list.add(Entry(t, ti, ar, al, aa, ti.replace(" ", ""), ar.replace(" ", ""), al.replace(" ", "")))
            for (f in arrayOf(ti, ar, al)) addWords(f)
        }
        entries = list

        val ar = ArrayList<ArtistItem>()
        val arN = ArrayList<String>()
        for (a in artists) {
            val n = SearchText.norm(a.name)
            if (n.isEmpty()) continue
            ar.add(a)
            arN.add(n)
        }
        artistRows = ar
        artistNames = arN
        artistC = arN.map { it.replace(" ", "") }

        val alb = ArrayList<AlbumItem>()
        val albN = ArrayList<String>()
        val albO = ArrayList<String>()
        for (a in albums) {
            val n = SearchText.norm(a.name)
            if (n.isEmpty()) continue
            alb.add(a)
            albN.add(n)
            albO.add(SearchText.norm(a.artist))
        }
        albumRows = alb
        albumNames = albN
        albumOwners = albO
        albumOwnersC = albO.map { it.replace(" ", "") }
        albumC = albN.map { it.replace(" ", "") }
    }

    private fun addWords(norm: String) {
        if (norm.isEmpty()) return
        for (w in norm.split(' ')) {
            if (w.length >= 4) vocab[w] = (vocab[w] ?: 0) + 1
        }
    }

    // ── оценка совпадения одного слова запроса с одним текстом ──

    private fun wordStart(text: String, tok: String): Boolean {
        var i = text.indexOf(tok)
        while (i >= 0) {
            if (i == 0 || text[i - 1] == ' ') return true
            i = text.indexOf(tok, i + 1)
        }
        return false
    }

    private fun hit(text: String, compact: String?, tok: String): Float {
        if (text.isEmpty()) return 0f
        if (text.startsWith(tok)) return 4f
        if (wordStart(text, tok)) return 3f
        // одну букву ищем только с начала слова, иначе выдача превращается в «всё подряд»
        if (tok.length >= 2 && text.contains(tok)) return 1.5f
        // слитно: «acdc» → «ac dc»
        if (tok.length >= 3 && compact != null && compact.contains(tok)) return 0.8f
        return 0f
    }

    private fun trackScore(e: Entry, toks: List<String>, phrase: String): Float {
        var total = 0f
        for (tok in toks) {
            val s = maxOf(
                hit(e.title, e.titleC, tok) * 3f,
                hit(e.artist, e.artistC, tok) * 2.5f,
                hit(e.album, e.albumC, tok) * 1.5f,
                hit(e.albumArtist, null, tok) * 1f
            )
            if (s <= 0f) return 0f
            total += s
        }
        if (e.title == phrase) total += 10f else if (e.title.startsWith(phrase)) total += 3f
        if (e.artist == phrase) total += 6f
        return total
    }

    private fun nameScore(name: String, compact: String, owner: String, ownerC: String, toks: List<String>, phrase: String): Float {
        var total = 0f
        for (tok in toks) {
            val s = maxOf(hit(name, compact, tok) * 3f, if (owner.isEmpty()) 0f else hit(owner, ownerC, tok) * 1.2f)
            if (s <= 0f) return 0f
            total += s
        }
        if (name == phrase) total += 10f
        return total
    }

    private fun run(toks: List<String>): SearchResult {
        val phrase = toks.joinToString(" ")

        val scored = ArrayList<Scored>()
        for (e in entries) {
            val s = trackScore(e, toks, phrase)
            if (s > 0f) scored.add(Scored(e, s))
        }
        scored.sortWith(
            compareByDescending<Scored> { it.s }
                .thenBy { it.e.artist }
                .thenBy { it.e.album }
                .thenBy { it.e.t.trackNo }
                .thenBy { it.e.title }
        )

        val ar = ArrayList<Pair<ArtistItem, Float>>()
        for (i in artistNames.indices) {
            val s = nameScore(artistNames[i], artistC[i], "", "", toks, phrase)
            if (s > 0f) ar.add(artistRows[i] to s)
        }
        val al = ArrayList<Pair<AlbumItem, Float>>()
        for (i in albumNames.indices) {
            val s = nameScore(albumNames[i], albumC[i], albumOwners[i], albumOwnersC[i], toks, phrase)
            if (s > 0f) al.add(albumRows[i] to s)
        }

        return SearchResult(
            tracks = scored.map { it.e.t },
            artists = ar.sortedByDescending { it.second }.take(4).map { it.first },
            albums = al.sortedByDescending { it.second }.take(6).map { it.first }
        )
    }

    /** Слова запроса, которых нет нигде в библиотеке, заменяет ближайшими словами из неё. Null — исправлять нечего. */
    private fun correct(toks: List<String>): List<String>? {
        var changed = false
        val out = ArrayList<String>(toks.size)
        for (tok in toks) {
            if (tok.length < 4 || vocab.keys.any { it.contains(tok) }) {
                out.add(tok)
                continue
            }
            val limit = if (tok.length >= 7) 2 else 1
            var best: String? = null
            var bestD = limit + 1
            var bestN = 0
            for ((w, n) in vocab) {
                val d = SearchText.distance(tok, w, limit)
                if (d < bestD || (d == bestD && best != null && n > bestN)) {
                    best = w
                    bestD = d
                    bestN = n
                }
            }
            if (best != null && bestD <= limit) {
                out.add(best)
                changed = true
            } else {
                out.add(tok)
            }
        }
        return if (changed) out else null
    }

    fun search(raw: String): SearchResult {
        val q = SearchText.norm(raw)
        if (q.isEmpty()) return SearchResult.EMPTY
        val direct = run(q.split(' '))
        if (!direct.isEmpty) return direct

        val alt = SearchText.switchLayout(raw)
        if (alt != null) {
            val n = SearchText.norm(alt)
            if (n.isNotEmpty()) {
                val r = run(n.split(' '))
                if (!r.isEmpty) return r.withFixed(n)
            }
        }

        val fixed = correct(q.split(' '))
        if (fixed != null) {
            val r = run(fixed)
            if (!r.isEmpty) return r.withFixed(fixed.joinToString(" "))
        }
        return direct
    }
}
