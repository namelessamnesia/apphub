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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.Normalizer

// ───────────────────────── модели ─────────────────────────

/** Короткая биография из Википедии. lang — «ru» или «en». */
data class Bio(val title: String, val text: String, val lang: String, val url: String)

/** Жанры и год альбома, найденные в интернете для треков, у которых эти теги пустые. at — когда искали. */
data class AlbumMeta(val genres: List<String>, val year: Int, val found: Boolean, val at: Long)

fun albumKey(artist: String, album: String): String = artist.lowercase() + "|" + album.lowercase()

fun albumKey(t: Track): String = albumKey(t.albumArtist, t.album)

// ───────────────────────── фото и биографии артистов ─────────────────────────

object ArtistWeb {
    /** Общий переключатель «данные об исполнителях из интернета» (фото, биографии, жанры и годы). */
    var enabled by mutableStateOf(true)

    private const val DAY = 86_400_000L
    private val marks = Regex("\\p{M}+")
    private val junk = Regex("[^\\p{L}\\p{N}]+")

    /** Deezer разрешает ~50 запросов за 5 секунд — держимся с запасом. */
    internal val dzPacer = Pacer(250)
    private val wikiPacer = Pacer(200)
    private val gate = Semaphore(2)
    private val photoMem = LruCache<String, Bitmap>(48)

    @Volatile private var backoffUntil = 0L

    /** Имя без регистра, диакритики, знаков и артикля «the» (то же, что dzNorm, но без пересоздания регулярок). */
    internal fun nrm(s: String): String {
        val d = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "")
        return d.replace("&", " and ").replace(junk, " ").trim().removePrefix("the ").trim()
    }

    private val noArtist = setOf(
        "various artists", "various", "va", "разные исполнители", "сборник",
        "неизвестный исполнитель", "unknown artist", "unknown"
    )

    private fun skip(name: String): Boolean = name.isBlank() || nrm(name) in noArtist

    private fun key(name: String): String = Integer.toHexString(nrm(name).hashCode())

    private fun isFresh(f: File): Boolean = System.currentTimeMillis() - f.lastModified() < 30 * DAY

    private fun decode(bytes: ByteArray, maxPx: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    // ── фото (Deezer) ──

    /** Фото уже в памяти — без ожидания (чтобы список не мигал при прокрутке). */
    fun cached(name: String): Bitmap? {
        val n = primaryArtist(name)
        return if (skip(n)) null else photoMem.get(key(n))
    }

    /** Ищет исполнителя на Deezer. Ошибки сервиса в теле ответа (лимит запросов) — IOException, чтобы не запомнить их как «не найден». */
    private fun dzFind(name: String): DzArtist? {
        val body = Online.httpGetLenient("https://api.deezer.com/search/artist?q=${urlEnc(name)}&limit=5") ?: return null
        val o = JSONObject(body)
        if (o.has("error")) throw IOException("Deezer: " + (o.optJSONObject("error")?.jstr("message") ?: "ошибка"))
        val arr = o.optJSONArray("data") ?: return null
        val list = ArrayList<DzArtist>()
        for (i in 0 until arr.length()) {
            val a = arr.getJSONObject(i)
            val n = a.jstr("name")
            if (n.isBlank()) continue
            list.add(DzArtist(a.optLong("id"), n, a.jstr("picture_big").ifBlank { a.jstr("picture_medium") }))
        }
        val want = nrm(name)
        if (want.isEmpty()) return null
        return list.firstOrNull { nrm(it.name) == want }
            ?: list.firstOrNull { val m = nrm(it.name); m.length >= 3 && want.length >= 3 && (m.contains(want) || want.contains(m)) }
    }

    /** Фото артиста: кэш на диске, при отсутствии — Deezer. null — не нашли или нет сети. */
    suspend fun photo(ctx: Context, name: String): Bitmap? = withContext(Dispatchers.IO) {
        val nm = primaryArtist(name)
        if (skip(nm)) return@withContext null
        val k = key(nm)
        photoMem.get(k)?.let { return@withContext it }
        val dir = File(ctx.filesDir, "artist_photos").apply { mkdirs() }
        val f = File(dir, "$k.jpg")
        val none = File(dir, "$k.none")
        if (f.exists()) {
            val b = BitmapFactory.decodeFile(f.path)
            if (b != null) {
                photoMem.put(k, b)
                return@withContext b
            }
            f.delete()
        }
        if (none.exists()) {
            if (isFresh(none)) return@withContext null
            none.delete()
        }
        if (System.currentTimeMillis() < backoffUntil) return@withContext null
        gate.withPermit {
            try {
                val a = dzPacer.paced { dzFind(nm) }
                if (a == null || !a.picture.startsWith("http")) {
                    none.writeText("")
                    null
                } else {
                    val bytes = Online.httpBytes(a.picture)
                    f.writeBytes(bytes)
                    val b = decode(bytes, 400)
                    if (b != null) photoMem.put(k, b)
                    b
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // лимит или нет сети: ничего не запоминаем, чуть позже попробуем снова
                backoffUntil = System.currentTimeMillis() + 15_000L
                null
            }
        }
    }

    // ── биография (Википедия: ru, затем en) ──

    private val musicWords = listOf(
        "музык", "групп", "певец", "певиц", "исполнител", "рэпер", "репер", "композитор", "диджей",
        "продюсер", "дуэт", "ансамбл", "оркестр", "вокалист", "коллектив",
        "band", "singer", "musician", "rapper", "composer", "dj", "producer", "duo", "orchestra",
        "vocalist", "songwriter", "music"
    )

    private fun shorten(text: String, max: Int): String {
        val t = text.replace(Regex("\\s+"), " ").trim()
        if (t.length <= max) return t
        val cut = t.substring(0, max)
        val dot = cut.lastIndexOf(". ")
        if (dot >= max / 2) return cut.substring(0, dot + 1)
        val sp = cut.lastIndexOf(' ')
        return (if (sp > 0) cut.substring(0, sp) else cut) + "…"
    }

    private suspend fun wikiTry(lang: String, name: String): Bio? {
        val base = "https://$lang.wikipedia.org"
        val found = wikiPacer.paced {
            Online.httpGetLenient(
                "$base/w/api.php?action=query&list=search&srsearch=${urlEnc(name)}" +
                    "&srlimit=5&srnamespace=0&format=json&utf8=1"
            )
        } ?: return null
        val arr = JSONObject(found).optJSONObject("query")?.optJSONArray("search") ?: return null
        val want = nrm(name)
        if (want.isEmpty()) return null
        var tried = 0
        for (i in 0 until arr.length()) {
            val title = arr.getJSONObject(i).jstr("title")
            // «Aphex Twin», «Кино (группа)»: название без скобок должно совпасть с именем
            if (nrm(title.substringBefore(" (")) != want) continue
            if (++tried > 3) break
            val path = urlEnc(title).replace("+", "%20")
            val s = wikiPacer.paced { Online.httpGetLenient("$base/api/rest_v1/page/summary/$path") } ?: continue
            val o = JSONObject(s)
            if (o.jstr("type") != "standard") continue
            val extract = o.jstr("extract").trim()
            if (extract.isEmpty()) continue
            val probe = (o.jstr("description") + " " + extract.take(300)).lowercase()
            if (musicWords.none { probe.contains(it) }) continue
            val page = o.optJSONObject("content_urls")?.optJSONObject("desktop")?.jstr("page").orEmpty()
            return Bio(
                o.jstr("title").ifEmpty { title },
                shorten(extract, 650),
                lang,
                page.ifEmpty { "$base/wiki/$path" }
            )
        }
        return null
    }

    /** Биография артиста: кэш на диске (ответ «нет статьи» помним 30 дней). null — нет статьи или нет сети. */
    suspend fun bio(ctx: Context, name: String): Bio? = withContext(Dispatchers.IO) {
        val nm = primaryArtist(name)
        if (skip(nm)) return@withContext null
        val dir = File(ctx.filesDir, "artist_bio").apply { mkdirs() }
        val f = File(dir, key(nm) + ".json")
        if (f.exists()) {
            try {
                val o = JSONObject(f.readText())
                if (!o.optBoolean("none")) {
                    return@withContext Bio(o.getString("t"), o.getString("x"), o.getString("l"), o.getString("u"))
                }
                if (isFresh(f)) return@withContext null
            } catch (e: Exception) {
                // битый кэш — ищем заново
            }
        }
        try {
            val b = wikiTry("ru", nm) ?: wikiTry("en", nm)
            if (b == null) {
                f.writeText(JSONObject().put("none", true).toString())
            } else {
                f.writeText(JSONObject().put("t", b.title).put("x", b.text).put("l", b.lang).put("u", b.url).toString())
            }
            b
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}

// ───────────────────────── дозаполнение жанра и года по альбому ─────────────────────────

object AlbumWeb {
    private fun dzGet(path: String): JSONObject? {
        val body = Online.httpGetLenient("https://api.deezer.com$path") ?: return null
        val o = JSONObject(body)
        if (o.has("error")) throw IOException("Deezer: " + (o.optJSONObject("error")?.jstr("message") ?: "ошибка"))
        return o
    }

    private fun titleMatches(a: String, b: String): Boolean =
        a == b || (a.length >= 3 && b.length >= 3 && (a.contains(b) || b.contains(a)))

    private fun artistMatches(a: String, b: String): Boolean =
        a.isNotEmpty() && b.isNotEmpty() && (a == b || a.contains(b) || b.contains(a))

    private fun validYear(y: Int?): Int = if (y != null && y in 1900..2100) y else 0

    private suspend fun fromDeezer(artist: String, album: String): AlbumMeta? {
        val wa = ArtistWeb.nrm(artist)
        val wb = ArtistWeb.nrm(album)
        if (wa.isEmpty() || wb.isEmpty()) return null
        val q = "artist:\"$artist\" album:\"$album\""
        val o = ArtistWeb.dzPacer.paced { dzGet("/search/album?q=${urlEnc(q)}&limit=5") } ?: return null
        val arr = o.optJSONArray("data") ?: return null
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val an = ArtistWeb.nrm(r.optJSONObject("artist")?.jstr("name") ?: "")
            if (!artistMatches(an, wa) || !titleMatches(ArtistWeb.nrm(r.jstr("title")), wb)) continue
            val id = r.optLong("id")
            if (id <= 0) continue
            val d = ArtistWeb.dzPacer.paced { dzGet("/album/$id") } ?: continue
            val year = validYear(d.jstr("release_date").take(4).toIntOrNull())
            val names = ArrayList<String>()
            val data = d.optJSONObject("genres")?.optJSONArray("data")
            if (data != null) for (k in 0 until data.length()) names.add(data.getJSONObject(k).jstr("name"))
            val genres = normGenres(names.joinToString(";"), strict = true)
            if (genres.isEmpty() && year == 0) continue
            return AlbumMeta(genres, year, true, System.currentTimeMillis())
        }
        return null
    }

    /** Запасной источник для редких релизов: MusicBrainz (год первого выпуска и теги). */
    private suspend fun fromMusicBrainz(artist: String, album: String): AlbumMeta? {
        val wa = ArtistWeb.nrm(artist)
        val wb = ArtistWeb.nrm(album)
        if (wa.isEmpty() || wb.isEmpty()) return null
        val q = "releasegroup:\"$album\" AND artist:\"$artist\""
        val body = Online.mbPacer.paced {
            Online.httpGetLenient("https://musicbrainz.org/ws/2/release-group/?query=${urlEnc(q)}&fmt=json&limit=5")
        } ?: return null
        val arr = JSONObject(body).optJSONArray("release-groups") ?: return null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optInt("score", 0) < 80) continue
            if (!titleMatches(ArtistWeb.nrm(o.jstr("title")), wb)) continue
            val credit = o.optJSONArray("artist-credit")
            var artistOk = false
            if (credit != null) {
                for (j in 0 until credit.length()) {
                    val c = credit.getJSONObject(j)
                    val n = ArtistWeb.nrm(c.optJSONObject("artist")?.jstr("name") ?: c.jstr("name"))
                    if (artistMatches(n, wa)) artistOk = true
                }
            }
            if (!artistOk) continue
            val year = validYear(o.jstr("first-release-date").take(4).toIntOrNull())
            val tags = ArrayList<Pair<String, Int>>()
            val ta = o.optJSONArray("tags")
            if (ta != null) for (k in 0 until ta.length()) {
                val t = ta.getJSONObject(k)
                tags.add(t.jstr("name") to t.optInt("count", 0))
            }
            val genres = normGenres(tags.sortedByDescending { it.second }.take(5).joinToString(";") { it.first }, strict = true)
            if (genres.isEmpty() && year == 0) continue
            return AlbumMeta(genres, year, true, System.currentTimeMillis())
        }
        return null
    }

    /** Ищет жанры и год альбома: сначала Deezer, затем MusicBrainz. Ошибки сети — IOException. */
    suspend fun lookup(artist: String, album: String): AlbumMeta = withContext(Dispatchers.IO) {
        val a = artist.replace('"', ' ').trim()
        val b = album.replace('"', ' ').trim()
        fromDeezer(a, b) ?: fromMusicBrainz(a, b) ?: AlbumMeta(emptyList(), 0, false, System.currentTimeMillis())
    }

    // ── хранение ──

    private fun file(ctx: Context) = File(ctx.filesDir, "albums.json")

    fun load(ctx: Context): Map<String, AlbumMeta> = try {
        val f = file(ctx)
        if (!f.exists()) {
            emptyMap()
        } else {
            val o = JSONObject(f.readText())
            val m = HashMap<String, AlbumMeta>()
            for (k in o.keys()) {
                if (k == "__v") continue
                val e = o.getJSONObject(k)
                val ga = e.getJSONArray("g")
                m[k] = AlbumMeta(
                    (0 until ga.length()).map { ga.getString(it) },
                    e.getInt("y"), e.getBoolean("f"), e.optLong("a", 0L)
                )
            }
            m
        }
    } catch (e: Exception) {
        emptyMap()
    }

    fun save(ctx: Context, m: Map<String, AlbumMeta>) {
        try {
            val o = JSONObject()
            o.put("__v", 1)
            m.forEach { (k, v) ->
                val g = JSONArray()
                v.genres.forEach { g.put(it) }
                o.put(k, JSONObject().put("g", g).put("y", v.year).put("f", v.found).put("a", v.at))
            }
            file(ctx).writeText(o.toString())
        } catch (_: Exception) {
        }
    }
}
