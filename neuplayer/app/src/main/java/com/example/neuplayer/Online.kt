package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricLine(val timeMs: Long, val text: String)

/** synced — строки с таймкодами (может быть пустым), plain — обычный текст, instrumental — без слов. */
data class Lyrics(val synced: List<LyricLine>, val plain: String?, val instrumental: Boolean)

private fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k, "")

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

/** Для радио и Deezer: строка из JSON, null и отсутствие поля дают "". */
internal fun JSONObject.jstr(k: String): String = if (isNull(k)) "" else optString(k, "")

internal fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")

/** Пускает запросы по одному и не чаще, чем раз в gapMs (MusicBrainz просит не больше 1 запроса в секунду). */
internal class Pacer(private val gapMs: Long) {
    private val mutex = Mutex()
    private var last = 0L

    suspend fun <T> paced(block: suspend () -> T): T = mutex.withLock {
        val wait = last + gapMs - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        try {
            block()
        } finally {
            last = System.currentTimeMillis()
        }
    }
}

/** Данные об исполнителе из MusicBrainz. kind: female / male / group / other / "" (неизвестно). */
data class ArtistMeta(val country: String, val kind: String, val tags: List<String>, val begin: Int, val found: Boolean)

object Online {
    /** Подтягивать обложки из интернета, если в файле их нет. */
    var coversEnabled by mutableStateOf(true)

    private val gate = Semaphore(3)

    /** Все запросы к MusicBrainz (артисты, обложки) идут через одну очередь. */
    internal val mbPacer = Pacer(1100)

    // ── HTTP ──

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 10000
        conn.setRequestProperty("User-Agent", "NeuPlayer/1.0 (personal Android app)")
        return conn
    }

    /** Текст ответа, null при 404. Сетевые проблемы и прочие коды — IOException. */
    internal fun httpGet(url: String): String? {
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code == 404) return null
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Как httpGet, но 400 (неподходящий запрос) тоже считается «ничего не найдено». */
    internal fun httpGetLenient(url: String): String? {
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code == 404 || code == 400) return null
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun httpBytes(url: String): ByteArray {
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    // ── картинки по ссылке (логотипы станций, фото артистов, обложки Deezer) ──

    // по размеру, а не по числу: крупные обложки (до 1000 px) весят по несколько МБ
    private val remoteCache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 10).coerceIn(8L shl 20, 48L shl 20).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val remoteFailed = HashSet<String>()

    private fun decodeScaled(bytes: ByteArray, maxPx: Int): Bitmap? {
        if (bytes.size > 4_000_000) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** Картинка по ссылке с кэшем в памяти. null — не загрузилась (повторно не пробуем до перезапуска). */
    suspend fun image(url: String, maxPx: Int = 400): Bitmap? = withContext(Dispatchers.IO) {
        val key = if (maxPx == 400) url else "$url@$maxPx"
        remoteCache.get(key)?.let { return@withContext it }
        if (synchronized(remoteFailed) { key in remoteFailed }) return@withContext null
        gate.withPermit {
            try {
                val bmp = decodeScaled(httpBytes(url), maxPx)
                if (bmp != null) remoteCache.put(key, bmp)
                else synchronized(remoteFailed) { remoteFailed.add(key) }
                bmp
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                synchronized(remoteFailed) { remoteFailed.add(key) }
                null
            }
        }
    }

    /**
     * Обложка в хорошем качестве (экран плеера): пробует крупные варианты адреса (`WebArt.candidates`) и берёт первый,
     * который открылся. Слишком мелкие варианты (заглушки) пропускаются, пока есть из чего выбирать.
     */
    suspend fun imageHq(url: String, maxPx: Int = 1000): Bitmap? {
        val list = WebArt.candidates(url)
        for ((i, u) in list.withIndex()) {
            val b = image(u, maxPx) ?: continue
            if (b.width >= 300 || i == list.lastIndex) return b
        }
        return null
    }

    // ── тексты (LRCLIB) ──

    private val tsRe = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parseLrc(s: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        for (line in s.lines()) {
            val ms = tsRe.findAll(line).toList()
            if (ms.isEmpty()) continue
            val text = line.substring(ms.last().range.last + 1).trim()
            for (m in ms) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val fr = m.groupValues[3]
                val msPart = when (fr.length) {
                    0 -> 0L
                    1 -> fr.toLong() * 100
                    2 -> fr.toLong() * 10
                    else -> fr.take(3).toLong()
                }
                out.add(LyricLine(min * 60000 + sec * 1000 + msPart, text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun fetchLyricsJson(t: Track): JSONObject? {
        val hasAlbum = t.album != "Неизвестный альбом"
        val hasArtist = t.artist != "Неизвестный исполнитель"
        val dur = (t.durationMs / 1000).toInt()
        fun ok(o: JSONObject) =
            o.str("syncedLyrics").isNotBlank() || o.str("plainLyrics").isNotBlank() || o.optBoolean("instrumental")

        if (hasAlbum && hasArtist) {
            val b = httpGet(
                "https://lrclib.net/api/get?artist_name=${enc(t.artist)}&track_name=${enc(t.title)}" +
                    "&album_name=${enc(t.album)}&duration=$dur"
            )
            if (b != null) {
                val o = JSONObject(b)
                if (ok(o)) return o
            }
        }
        var fallback: JSONObject? = null
        for ((a, n) in FileNames.variants(t.artist, t.title)) {
            val artistQ = if (hasArtist) "&artist_name=${enc(a)}" else ""
            val urls = listOf(
                "https://lrclib.net/api/search?track_name=${enc(n)}$artistQ",
                "https://lrclib.net/api/search?q=${enc(if (hasArtist) "$a $n" else n)}"
            )
            for (url in urls) {
                val arr = JSONArray(httpGet(url) ?: continue)
                for (k in 0 until arr.length()) {
                    val o = arr.getJSONObject(k)
                    if (!ok(o) || !FileNames.sameName(o.str("trackName"), n)) continue
                    if (hasArtist && !FileNames.sameArtist(o.str("artistName"), a)) continue
                    if (Math.abs(o.optDouble("duration", -100.0) - dur) <= 4.0) return o
                    if (fallback == null) fallback = o
                }
                if (fallback != null) break
            }
            if (fallback != null) break
        }
        // другая версия трека: оставляем только обычный текст, без таймингов
        fallback?.let { if (FileNames.altered(t.title) && it.str("plainLyrics").isNotBlank()) it.remove("syncedLyrics") }
        return fallback
    }

    /** null — текст не найден. IOException — нет сети (результат не кэшируется). */
    suspend fun lyrics(ctx: Context, t: Track): Lyrics? = withContext(Dispatchers.IO) {
        val dir = File(ctx.filesDir, "lyrics").apply { mkdirs() }
        val f = File(dir, "${t.id}.json")
        if (f.exists()) {
            try {
                val o = JSONObject(f.readText())
                // старое «не найдено» ("none") перепроверяем: поиск стал умнее
                if (o.optBoolean("none2")) return@withContext null
                if (!o.optBoolean("none")) {
                    return@withContext Lyrics(parseLrc(o.str("s")), o.str("p").ifEmpty { null }, o.optBoolean("i"))
                }
            } catch (e: Exception) {
                // битый кэш — грузим заново
            }
        }
        val cand = fetchLyricsJson(t)
        if (cand == null) {
            f.writeText(JSONObject().put("none2", true).toString())
            null
        } else {
            val s = cand.str("syncedLyrics")
            val p = cand.str("plainLyrics")
            val i = cand.optBoolean("instrumental")
            f.writeText(JSONObject().put("s", s).put("p", p).put("i", i).toString())
            Lyrics(parseLrc(s), p.ifEmpty { null }, i)
        }
    }

    // ── данные об исполнителях (MusicBrainz, запасной вариант — TheAudioDB) ──

    private fun normName(s: String): String {
        val d = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return d.replace("&", " and ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .removePrefix("the ")
            .trim()
    }

    private fun mbSearch(query: String, name: String): JSONObject? {
        val body = httpGetLenient("https://musicbrainz.org/ws/2/artist/?query=${enc(query)}&fmt=json&limit=5")
            ?: return null
        val arr = JSONObject(body).optJSONArray("artists") ?: return null
        val n = normName(name)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optInt("score", 0) < 80) continue
            if (normName(o.str("name")) == n) return o
            val al = o.optJSONArray("aliases")
            if (al != null) {
                for (j in 0 until al.length()) {
                    if (normName(al.getJSONObject(j).str("name")) == n) return o
                }
            }
        }
        return null
    }

    private fun fromMb(b: JSONObject): ArtistMeta {
        val type = b.str("type")
        val gender = b.str("gender").lowercase()
        val kind = when {
            gender == "female" -> "female"
            gender == "male" -> "male"
            type == "Group" || type == "Orchestra" || type == "Choir" -> "group"
            type == "Person" -> "other"
            else -> ""
        }
        var country = b.str("country")
        if (country.isEmpty()) {
            country = b.optJSONObject("area")?.optJSONArray("iso-3166-1-codes")?.optString(0) ?: ""
        }
        val tagArr = b.optJSONArray("tags")
        val tags = ArrayList<Pair<String, Int>>()
        if (tagArr != null) {
            for (i in 0 until tagArr.length()) {
                val t = tagArr.getJSONObject(i)
                tags.add(t.str("name") to t.optInt("count", 0))
            }
        }
        val begin = b.optJSONObject("life-span")?.str("begin")?.take(4)?.toIntOrNull() ?: 0
        return ArtistMeta(country, kind, tags.sortedByDescending { it.second }.map { it.first }.take(5), begin, true)
    }

    private fun audioDb(name: String): ArtistMeta? {
        val body = httpGetLenient("https://www.theaudiodb.com/api/v1/json/2/search.php?s=${enc(name)}") ?: return null
        val arr = JSONObject(body).optJSONArray("artists") ?: return null
        val n = normName(name)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (normName(o.str("strArtist")) != n) continue
            val g = o.str("strGender").lowercase()
            val members = o.str("intMembers").toIntOrNull() ?: 0
            val kind = when {
                g == "female" -> "female"
                g == "male" -> "male"
                members > 1 -> "group"
                else -> ""
            }
            val code = o.str("strCountryCode").take(2).uppercase()
            val tags = listOf(o.str("strGenre"), o.str("strStyle")).filter { it.isNotBlank() }
            return ArtistMeta(
                if (code.length == 2) code else "", kind, tags,
                o.str("intFormedYear").toIntOrNull() ?: 0, true
            )
        }
        return null
    }

    suspend fun artistInfo(name: String): ArtistMeta = withContext(Dispatchers.IO) {
        val clean = name.replace('"', ' ').trim()
        var hit = mbPacer.paced { mbSearch("artist:\"$clean\"", name) }
        if (hit == null) {
            val loose = clean.replace(Regex("""[+\-&|!(){}\[\]^"~*?:\\/]"""), " ").trim()
            hit = if (loose.isEmpty()) null else mbPacer.paced { mbSearch(loose, name) }
        }
        if (hit != null) return@withContext fromMb(hit)
        audioDb(clean) ?: ArtistMeta("", "", emptyList(), 0, false)
    }

    // ── обложки (iTunes → Deezer → Cover Art Archive) ──

    private suspend fun findCoverUrl(t: Track, unknownAlbum: Boolean): String? {
        if (unknownAlbum) return songCoverUrl(t)
        val want = (if (unknownAlbum) t.artist else t.albumArtist).lowercase()
        fun artistOk(name: String): Boolean {
            val n = name.lowercase()
            return n.isNotEmpty() && (n.contains(want) || want.contains(n))
        }

        val term = if (unknownAlbum) "${t.artist} ${t.title}" else "${t.albumArtist} ${t.album}"
        val entity = if (unknownAlbum) "song" else "album"
        val body = httpGet("https://itunes.apple.com/search?term=${enc(term)}&entity=$entity&limit=6")
        if (body != null) {
            val arr = JSONObject(body).optJSONArray("results")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    if (artistOk(r.str("artistName"))) {
                        val u = r.str("artworkUrl100")
                        if (u.isNotEmpty()) return u.replace("100x100bb", "600x600bb")
                    }
                }
            }
        }

        val dq = if (unknownAlbum) "artist:\"${t.artist}\" track:\"${t.title}\""
        else "artist:\"${t.albumArtist}\" album:\"${t.album}\""
        val endpoint = if (unknownAlbum) "search" else "search/album"
        val db = httpGet("https://api.deezer.com/$endpoint?q=${enc(dq)}&limit=5")
        if (db != null) {
            val arr = JSONObject(db).optJSONArray("data")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val artistName = r.optJSONObject("artist")?.str("name") ?: ""
                    if (!artistOk(artistName)) continue
                    val u = if (unknownAlbum) (r.optJSONObject("album")?.str("cover_xl") ?: "") else r.str("cover_xl")
                    if (u.isNotEmpty()) return u
                }
            }
        }
        // редкие релизы, которых нет в iTunes и Deezer: Cover Art Archive (через MusicBrainz)
        return caaCoverUrl(t) ?: songCoverUrl(t)
    }

    /** Обложка по самой песне: пробуем название всё более очищенным от приписок. */
    private fun songCoverUrl(t: Track): String? {
        for ((a, n) in FileNames.variants(t.artist, t.title)) {
            val q = enc("$a $n")
            httpGet("https://itunes.apple.com/search?term=$q&entity=song&limit=6")?.let { body ->
                val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val u = r.str("artworkUrl100")
                    if (u.isNotEmpty() && FileNames.sameArtist(r.str("artistName"), a) &&
                        FileNames.sameName(r.str("trackName"), n)
                    ) return u.replace("100x100bb", "600x600bb")
                }
            }
            httpGet("https://api.deezer.com/search?q=$q&limit=5")?.let { body ->
                val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val u = r.optJSONObject("album")?.str("cover_xl") ?: ""
                    if (u.isNotEmpty() && FileNames.sameArtist(r.optJSONObject("artist")?.str("name") ?: "", a) &&
                        FileNames.sameName(r.str("title"), n)
                    ) return u
                }
            }
        }
        return null
    }

    /** Есть ли по ссылке картинка: читаем только код ответа (редиректы Cover Art Archive → archive.org идут сами). */
    private fun urlExists(url: String): Boolean {
        val conn = open(url)
        return try {
            conn.responseCode in 200..299
        } catch (e: IOException) {
            false
        } finally {
            conn.disconnect()
        }
    }

    /** Ищет альбом в MusicBrainz и берёт его лицевую обложку из Cover Art Archive. */
    private suspend fun caaCoverUrl(t: Track): String? {
        val artist = t.albumArtist.replace('"', ' ').trim()
        val album = t.album.replace('"', ' ').trim()
        if (artist.isEmpty() || album.isEmpty() || artist == "Неизвестный исполнитель") return null
        val q = "releasegroup:\"$album\" AND artist:\"$artist\""
        val body = mbPacer.paced {
            httpGetLenient("https://musicbrainz.org/ws/2/release-group/?query=${enc(q)}&fmt=json&limit=5")
        } ?: return null
        val arr = JSONObject(body).optJSONArray("release-groups") ?: return null
        val wantAlbum = normName(album)
        val wantArtist = normName(artist)
        if (wantAlbum.isEmpty() || wantArtist.isEmpty()) return null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optInt("score", 0) < 80) continue
            val title = normName(o.str("title"))
            val titleOk = title == wantAlbum ||
                (title.length >= 3 && wantAlbum.length >= 3 && (title.contains(wantAlbum) || wantAlbum.contains(title)))
            if (!titleOk) continue
            val credit = o.optJSONArray("artist-credit")
            var artistOk = false
            if (credit != null) {
                for (j in 0 until credit.length()) {
                    val c = credit.getJSONObject(j)
                    val n = normName(c.optJSONObject("artist")?.str("name") ?: c.str("name"))
                    if (n.isNotEmpty() && (n == wantArtist || n.contains(wantArtist) || wantArtist.contains(n))) artistOk = true
                }
            }
            if (!artistOk) continue
            val id = o.str("id")
            if (id.isEmpty()) continue
            val url = "https://coverartarchive.org/release-group/$id/front-500"
            if (urlExists(url)) return url
        }
        return null
    }

    /** Обложка из интернета, с кэшем на диске (по альбому). null — не найдена или нет сети. */
    suspend fun cover(ctx: Context, t: Track): Bitmap? = withContext(Dispatchers.IO) {
        if (t.artist == "Неизвестный исполнитель") return@withContext null
        val unknownAlbum = t.album == "Неизвестный альбом"
        val keySrc = if (unknownAlbum) "${t.artist}|${t.title}" else "${t.albumArtist}|${t.album}"
        val key = Integer.toHexString(keySrc.hashCode())
        val dir = File(ctx.filesDir, "covers").apply { mkdirs() }
        val f = File(dir, "$key.jpg")
        val none = File(dir, "$key.no3")
        if (f.exists()) return@withContext BitmapFactory.decodeFile(f.path)
        if (none.exists()) {
            // «не найдено» помним 30 дней: релиз могли добавить в базы позже
            if (System.currentTimeMillis() - none.lastModified() < 30L * 86_400_000L) return@withContext null
            none.delete()
        }
        gate.withPermit {
            if (f.exists()) {
                BitmapFactory.decodeFile(f.path)
            } else {
                try {
                    val url = findCoverUrl(t, unknownAlbum)
                    if (url == null) {
                        none.createNewFile()
                        null
                    } else {
                        val bytes = httpBytes(url)
                        f.writeBytes(bytes)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        }
    }
}
