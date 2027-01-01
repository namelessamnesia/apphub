package com.example.neuplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Одна запись списка чужого сервиса: что искать и сколько длится трек (для проверки совпадения). */
data class ImportItem(val title: String, val artist: String, val durationMs: Long = 0L) {
    val label: String get() = if (artist.isBlank()) title else "$artist — $title"
}

/**
 * Прочитанный плейлист или альбом. `items` — список из Spotify, Apple Music и т.п., к нему подбираются бесплатные треки.
 * `direct` — готовые онлайн-треки (ссылка была на SoundCloud, YouTube, Bandcamp, Audius): подбирать нечего.
 */
class ImportedList(
    val name: String,
    val service: String,
    val items: List<ImportItem>,
    val direct: List<WebTrack>? = null
)

/**
 * Чтение списка треков по ссылке на чужой сервис. Без ключей и входа: берётся то, что сервис отдаёт публично
 * (встраиваемый плеер Spotify, разметка страниц Apple Music, открытый API Deezer, веб-версия Яндекс Музыки).
 * Это неофициальный способ: если сервис поменяет страницу, остаётся запасной путь — вставить список текстом.
 */
object PlaylistImport {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    enum class Kind { SPOTIFY, APPLE, DEEZER, YANDEX, DIRECT, OTHER }

    private fun hostOf(url: String): String = try { URL(url).host.lowercase() } catch (_: Exception) { "" }

    fun kindOf(url: String): Kind {
        if (url.startsWith("spotify:", ignoreCase = true)) return Kind.SPOTIFY
        val h = hostOf(url)
        return when {
            h.endsWith("spotify.com") || h == "spotify.link" || h == "spoti.fi" -> Kind.SPOTIFY
            h == "music.apple.com" || h == "itunes.apple.com" || h == "geo.music.apple.com" -> Kind.APPLE
            h.endsWith("deezer.com") || h.endsWith("deezer.page.link") || h.endsWith("dzr.page.link") -> Kind.DEEZER
            h.startsWith("music.yandex.") -> Kind.YANDEX
            h.endsWith("soundcloud.com") || h.endsWith("youtube.com") || h == "youtu.be" ||
                h.endsWith("bandcamp.com") || Audius.isAudius(url) -> Kind.DIRECT
            else -> Kind.OTHER
        }
    }

    /** Ссылка на Spotify, Apple Music, Deezer или Яндекс Музыку: такие плейлисты не скачать, их подбирают по названиям. */
    fun isForeign(text: String): Boolean {
        val t = text.trim()
        val url = if (t.startsWith("spotify:", ignoreCase = true)) t else LinkDownload.extractUrl(t) ?: return false
        return when (kindOf(url)) {
            Kind.SPOTIFY, Kind.APPLE, Kind.DEEZER, Kind.YANDEX -> true
            else -> false
        }
    }

    suspend fun read(raw: String): ImportedList = withContext(Dispatchers.IO) {
        val text = raw.trim()
        if (text.isEmpty()) throw IOException("Вставь ссылку на плейлист или альбом")
        val url = if (text.startsWith("spotify:", ignoreCase = true)) text else LinkDownload.extractUrl(text)
        if (url == null) return@withContext fromText(text)
        try {
            when (kindOf(url)) {
                Kind.SPOTIFY -> spotify(url)
                Kind.APPLE -> apple(url)
                Kind.DEEZER -> deezer(url)
                Kind.YANDEX -> yandex(url)
                Kind.DIRECT -> direct(url)
                Kind.OTHER -> generic(url)
            }
        } catch (e: IOException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Не удалось прочитать список: ${(e.message ?: e.javaClass.simpleName).take(120)}")
        }
    }

    // ───────────────────────── список текстом ─────────────────────────

    private val sepRe = Regex("""\s+[-–—]\s+""")
    private val numRe = Regex("""^\s*\d{1,3}\s*[.)]\s+""")

    /** Строки вида «Исполнитель - Название» (нумерация в начале строки отбрасывается). */
    internal fun fromText(text: String): ImportedList {
        val items = text.lines()
            .map { numRe.replace(it, "").trim() }
            .filter { it.isNotEmpty() }
            .take(300)
            .map { line ->
                val parts = sepRe.split(line, 2)
                if (parts.size == 2) ImportItem(parts[1].trim(), parts[0].trim()) else ImportItem(line, "")
            }
        if (items.isEmpty()) throw IOException("Не нашёл ни ссылки, ни списка треков")
        return ImportedList("Мой плейлист", "Список", items)
    }

    // ───────────────────────── общее ─────────────────────────

    private fun open(url: String, extra: Map<String, String> = emptyMap()): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 12_000
        conn.readTimeout = 20_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        conn.setRequestProperty("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
        for ((k, v) in extra) conn.setRequestProperty(k, v)
        return conn
    }

    private fun get(url: String, extra: Map<String, String> = emptyMap()): String {
        val conn = open(url, extra)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Окончательный адрес после переходов (короткие ссылки) и тело страницы. */
    private fun resolve(url: String): Pair<String, String> {
        val conn = open(url)
        try {
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
            return conn.url.toString() to body
        } finally {
            conn.disconnect()
        }
    }

    /** Обходит все объекты JSON; если visit вернул true, внутрь этого объекта не заходит. */
    private fun walk(node: Any?, visit: (JSONObject) -> Boolean) {
        when (node) {
            is JSONObject -> {
                if (visit(node)) return
                val keys = node.keys()
                while (keys.hasNext()) walk(node.opt(keys.next()), visit)
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), visit)
        }
    }

    private fun unescape(s: String): String = s
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
        .replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")

    private fun metaContent(html: String, prop: String): String {
        val m = Regex("""<meta[^>]+(?:property|name)="$prop"[^>]+content="([^"]*)"""").find(html)
        return unescape(m?.groupValues?.get(1).orEmpty()).trim()
    }

    private fun fixSpaces(s: String): String = s.replace('\u00a0', ' ').replace(Regex("\\s+"), " ").trim()

    private fun serviceOf(url: String): String = WebTrack(url, "", "", "", 0L).sourceName

    // ───────────────────────── SoundCloud, YouTube, Bandcamp, Audius ─────────────────────────

    private suspend fun direct(url: String): ImportedList {
        val r = WebMusic.fromLinkNamed(url)
        if (r.tracks.isEmpty()) throw IOException("В плейлисте нет доступных треков")
        return ImportedList(r.name.ifBlank { "Онлайн-плейлист" }, serviceOf(url), emptyList(), r.tracks)
    }

    // ───────────────────────── Spotify ─────────────────────────

    private val spIdRe = Regex("""(?:open\.spotify\.com/(?:embed/)?(?:intl-[a-z-]+/)?|spotify:)(playlist|album|track)[/:]([A-Za-z0-9]{22})""")
    private val nextRe = Regex("""<script[^>]*id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

    private fun spotify(url: String): ImportedList {
        var m = spIdRe.find(url)
        if (m == null) { // короткая ссылка spotify.link / spoti.fi
            val (fin, body) = resolve(url)
            m = spIdRe.find(fin) ?: spIdRe.find(body) ?: throw IOException("Не удалось раскрыть короткую ссылку Spotify")
        }
        val type = m.groupValues[1]
        val id = m.groupValues[2]
        val html = get("https://open.spotify.com/embed/$type/$id")
        val data = nextRe.find(html)?.groupValues?.get(1)
            ?: throw IOException("Spotify не отдал список (страница изменилась). Вставь список текстом: по строке «Исполнитель - Название».")
        val root = try { JSONObject(data) } catch (_: Exception) { throw IOException("Не удалось прочитать ответ Spotify") }

        var name = ""
        val items = ArrayList<ImportItem>()
        walk(root) { o ->
            val list = o.optJSONArray("trackList")
            if (list != null && items.isEmpty()) {
                name = o.optString("name").ifBlank { o.optString("title") }
                for (i in 0 until list.length()) {
                    val t = list.optJSONObject(i) ?: continue
                    val title = t.optString("title").trim()
                    if (title.isEmpty()) continue
                    items.add(ImportItem(title, fixSpaces(t.optString("subtitle")), t.optLong("duration", 0L)))
                }
                true
            } else false
        }
        if (items.isEmpty() && type == "track") {
            walk(root) { o ->
                val artists = o.optJSONArray("artists")
                val title = o.optString("name").trim()
                if (items.isEmpty() && artists != null && title.isNotEmpty() && o.optString("type") == "track") {
                    val who = (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
                        .filter { it.isNotBlank() }.joinToString(", ")
                    items.add(ImportItem(title, who, o.optLong("duration", 0L)))
                    name = title
                    true
                } else false
            }
        }
        if (items.isEmpty()) throw IOException("Spotify вернул пустой список (плейлист закрыт или пуст)")
        return ImportedList(name.ifBlank { "Плейлист Spotify" }, "Spotify", items.take(300))
    }

    // ───────────────────────── Apple Music и общий разбор JSON-LD ─────────────────────────

    private val ldRe = Regex("""<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val ssdRe = Regex("""<script[^>]*id="serialized-server-data"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val isoRe = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?""")

    private fun isoDuration(s: String): Long {
        val m = isoRe.matchEntire(s.trim()) ?: return 0L
        val h = m.groupValues[1].toLongOrNull() ?: 0L
        val mi = m.groupValues[2].toLongOrNull() ?: 0L
        val sec = m.groupValues[3].toDoubleOrNull() ?: 0.0
        return ((h * 3600 + mi * 60) * 1000 + sec * 1000).toLong()
    }

    private fun artistsOf(v: Any?): String = when (v) {
        is JSONArray -> (0 until v.length()).mapNotNull { artistsOf(v.opt(it)).ifBlank { null } }.joinToString(", ")
        is JSONObject -> v.optString("name")
        is String -> v
        else -> ""
    }

    private class Ld(val name: String, val items: List<ImportItem>, val urls: List<String>)

    /** Плейлист или альбом из разметки schema.org (`track` или `itemListElement`) на странице. */
    private fun parseLd(html: String): Ld? {
        for (m in ldRe.findAll(html)) {
            val root = try { JSONTokener(m.groupValues[1].trim()).nextValue() } catch (_: Exception) { continue }
            var found: Ld? = null
            walk(root) { o ->
                val arr = o.optJSONArray("track") ?: o.optJSONArray("itemListElement")
                if (found == null && arr != null && arr.length() > 0) {
                    val owner = artistsOf(o.opt("byArtist")).ifBlank { artistsOf(o.opt("author")) }
                    val items = ArrayList<ImportItem>()
                    val urls = ArrayList<String>()
                    for (i in 0 until arr.length()) {
                        val el = arr.optJSONObject(i) ?: continue
                        val t = el.optJSONObject("item") ?: el
                        val title = t.optString("name").trim()
                        if (title.isEmpty()) continue
                        val artist = artistsOf(t.opt("byArtist")).ifBlank { owner }
                        items.add(ImportItem(title, artist, isoDuration(t.optString("duration"))))
                        urls.add(t.optString("url"))
                    }
                    if (items.isNotEmpty()) found = Ld(o.optString("name").trim(), items, urls)
                    found != null
                } else false
            }
            if (found != null) return found
        }
        return null
    }

    private fun normTitle(s: String): String = TrackMatcher.norm(TrackMatcher.cleanTitle(s))

    private fun apple(url: String): ImportedList {
        val html = get(url)
        val ld = parseLd(html)
        val oneId = Regex("""[?&]i=(\d+)""").find(url)?.groupValues?.get(1)

        // запасной источник и для исполнителей, если в разметке их нет: данные самой страницы
        val songs = ArrayList<ImportItem>()
        ssdRe.find(html)?.groupValues?.get(1)?.let { s ->
            val root = try { JSONTokener(s.trim()).nextValue() } catch (_: Exception) { null }
            walk(root) { o ->
                val artist = o.optString("artistName").trim()
                val title = o.optString("title").ifBlank { o.optString("name") }.trim()
                val kind = o.optJSONObject("contentDescriptor")?.optString("kind").orEmpty()
                if (artist.isNotEmpty() && title.isNotEmpty() && (kind.isEmpty() || kind == "song")) {
                    songs.add(ImportItem(title, artist, o.optLong("duration", 0L)))
                    true
                } else false
            }
        }

        var name = ld?.name.orEmpty()
        if (name.isBlank()) {
            name = metaContent(html, "og:title").replace("\u200e", "")
                .replace(Regex("""\s+(?:on|-|by)\s+Apple Music.*$""", RegexOption.IGNORE_CASE), "").trim()
        }
        val items: List<ImportItem> = if (ld != null) {
            val filled = ld.items.map { item ->
                if (item.artist.isNotBlank()) item
                else item.copy(artist = songs.firstOrNull { s -> normTitle(s.title) == normTitle(item.title) }?.artist.orEmpty())
            }
            if (oneId != null) {
                val i = ld.urls.indexOfFirst { it.contains("i=$oneId") }
                if (i >= 0) listOf(filled[i]) else filled
            } else filled
        } else {
            songs.distinctBy { it.label.lowercase() }.take(100)
        }
        if (items.isEmpty()) {
            throw IOException("Apple Music не отдал список треков. Вставь список текстом: по строке «Исполнитель - Название».")
        }
        return ImportedList(name.ifBlank { "Плейлист Apple Music" }, "Apple Music", items.take(300))
    }

    // ───────────────────────── Deezer ─────────────────────────

    private val dzRe = Regex("""deezer\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?(playlist|album|track)/(\d+)""")

    private fun deezer(url: String): ImportedList {
        var m = dzRe.find(url)
        if (m == null) {
            val (fin, body) = resolve(url)
            m = dzRe.find(fin) ?: dzRe.find(body) ?: throw IOException("Не удалось раскрыть ссылку Deezer")
        }
        val type = m.groupValues[1]
        val id = m.groupValues[2]
        val head = JSONObject(get("https://api.deezer.com/$type/$id"))
        if (head.has("error")) throw IOException("Deezer: плейлист закрыт или удалён")
        val headArtist = head.optJSONObject("artist")?.optString("name").orEmpty()
        if (type == "track") {
            val title = head.optString("title").trim()
            return ImportedList(title.ifBlank { "Трек Deezer" }, "Deezer", listOf(ImportItem(title, headArtist, head.optLong("duration") * 1000L)))
        }
        val items = ArrayList<ImportItem>()
        var next: String? = "https://api.deezer.com/$type/$id/tracks?limit=100"
        var pages = 0
        while (next != null && items.size < 300 && pages < 5) {
            val page = JSONObject(get(next))
            val data = page.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                val t = data.optJSONObject(i) ?: continue
                val title = t.optString("title").trim()
                if (title.isEmpty()) continue
                val artist = t.optJSONObject("artist")?.optString("name").orEmpty().ifBlank { headArtist }
                items.add(ImportItem(title, artist, t.optLong("duration") * 1000L))
            }
            next = page.optString("next").ifBlank { null }
            pages++
        }
        if (items.isEmpty()) throw IOException("Deezer вернул пустой список")
        return ImportedList(head.optString("title").ifBlank { "Плейлист Deezer" }, "Deezer", items.take(300))
    }

    // ───────────────────────── Яндекс Музыка ─────────────────────────

    private fun yandexTrack(t: JSONObject, fallbackArtist: String): ImportItem? {
        val title = t.optString("title").trim()
        if (title.isEmpty()) return null
        val arr = t.optJSONArray("artists")
        val who = if (arr != null) (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }
            .filter { it.isNotBlank() }.joinToString(", ") else ""
        return ImportItem(title, who.ifBlank { fallbackArtist }, t.optLong("durationMs", 0L))
    }

    private fun yandex(url: String): ImportedList {
        val pl = Regex("""users/([^/?#]+)/playlists/(\d+)""").find(url)
        val al = Regex("""/album/(\d+)""").find(url)
        val hdr = mapOf("X-Requested-With" to "XMLHttpRequest", "Accept" to "application/json")
        var name = ""
        val items = ArrayList<ImportItem>()
        try {
            if (pl != null) {
                val q = "owner=${pl.groupValues[1]}&kinds=${pl.groupValues[2]}&light=false&madeFor=&withLikesCount=false&forceLogin=false&lang=ru&external-domain=music.yandex.ru&overembed=false"
                val p = JSONObject(get("https://music.yandex.ru/handlers/playlist.jsx?$q", hdr)).optJSONObject("playlist")
                if (p != null) {
                    name = p.optString("title")
                    val arr = p.optJSONArray("tracks")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val t = arr.optJSONObject(i) ?: continue
                            yandexTrack(t, "")?.let { items.add(it) }
                        }
                    }
                }
            } else if (al != null) {
                val q = "album=${al.groupValues[1]}&lang=ru&external-domain=music.yandex.ru&overembed=false"
                val j = JSONObject(get("https://music.yandex.ru/handlers/album.jsx?$q", hdr))
                name = j.optString("title")
                val owner = artistsOf(j.optJSONArray("artists"))
                val vols = j.optJSONArray("volumes")
                if (vols != null) {
                    for (v in 0 until vols.length()) {
                        val arr = vols.optJSONArray(v) ?: continue
                        for (i in 0 until arr.length()) {
                            val t = arr.optJSONObject(i) ?: continue
                            yandexTrack(t, owner)?.let { items.add(it) }
                        }
                    }
                }
            }
        } catch (e: IOException) {
            throw IOException("Яндекс Музыка не отдала список (${e.message}). Вставь список текстом: по строке «Исполнитель - Название».")
        } catch (_: Exception) {
            // ответ пришёл в другом виде (например, проверка «я не робот»): ниже скажем об этом
        }
        if (items.isEmpty()) {
            throw IOException("Яндекс Музыка не отдала список (плейлист закрыт или нужна проверка «я не робот»). Вставь список текстом: по строке «Исполнитель - Название».")
        }
        return ImportedList(name.ifBlank { "Плейлист Яндекс Музыки" }, "Яндекс Музыка", items.take(300))
    }

    // ───────────────────────── прочие сайты ─────────────────────────

    private fun generic(url: String): ImportedList {
        val html = try { get(url) } catch (e: IOException) {
            throw IOException("Не удалось открыть ссылку (${e.message}). Вставь список текстом: по строке «Исполнитель - Название».")
        }
        val ld = parseLd(html)
        if (ld == null || ld.items.isEmpty()) {
            throw IOException(
                "Эту ссылку я пока не умею читать. Работают Spotify, Apple Music, Deezer, Яндекс Музыка, SoundCloud, YouTube и Bandcamp, " +
                    "а любой список можно вставить текстом: по строке «Исполнитель - Название»."
            )
        }
        val host = hostOf(url).removePrefix("www.")
        return ImportedList(ld.name.ifBlank { "Плейлист $host" }, host, ld.items.take(300))
    }
}
