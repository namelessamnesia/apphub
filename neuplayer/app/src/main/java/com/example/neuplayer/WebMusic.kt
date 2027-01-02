package com.example.neuplayer

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Онлайн-музыка внутри плеера: поиск и воспроизведение SoundCloud, Audius, Bandcamp и YouTube.
 *
 * Всё идёт через NewPipeExtractor (он уже подключён для «Скачать по ссылке»): ни ключей, ни регистрации.
 * Это неофициальный способ — сайты могут поменяться, тогда помогает обновление библиотеки в `build.gradle.kts`.
 *
 * Как играет: в очередь кладётся `MediaItem` с адресом вида `neuweb://t?u=<страница трека>`. Настоящий адрес потока
 * у SoundCloud/YouTube временный, поэтому его получают только в момент загрузки — это делает `WebResolver`
 * (подключается в `PlaybackService` через `ResolvingDataSource`). Так онлайн-треки можно спокойно хранить в очереди,
 * ставить рядом с локальными и восстанавливать после перезапуска.
 */
enum class WebSource(val label: String) {
    SOUNDCLOUD("SoundCloud"),
    YOUTUBE("YouTube"),
    AUDIUS("Audius"),
    BANDCAMP("Bandcamp")
}

/** Онлайн-трек: ссылка на страницу + то, что нужно для показа в списках и уведомлении. */
data class WebTrack(
    val url: String,
    val title: String,
    val artist: String,
    val artUrl: String,
    val durationMs: Long,
    /** Альбом Bandcamp в результатах поиска: сам не играет, по нажатию открывает список треков. В очередь не попадает. */
    val isAlbum: Boolean = false,
    /** Трек из своей библиотеки (id в MediaStore): плейлист, собранный при импорте из файлов на устройстве. Тогда url пустой. */
    val localId: Long = 0L,
    val sourceLabel: String = "",
    val matchPercent: Int = 0,
    val sourceMs: Long = 0
) {
    /** Только файл на устройстве, ссылки в сети нет: скачать и открыть в браузере нечего. */
    val isLocalOnly: Boolean get() = url.isBlank() && localId > 0
    val isSc: Boolean get() = "soundcloud.com" in url
    val sourceName: String
        get() = when {
            Audius.isAudius(url) -> "Audius"
            isSc -> "SoundCloud"
            "youtu" in url -> "YouTube"
            "bandcamp.com" in url -> "Bandcamp"
            else -> "Интернет"
        }

    /** Идентификатор в очереди плеера. Процентное кодирование — чтобы в нём не было запятых (очередь хранится строкой через запятую). */
    val mediaId: String get() = "web:" + Uri.encode(url)

    fun toMediaItem(): MediaItem {
        val md = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(sourceName)
        if (durationMs > 0) md.setDurationMs(durationMs)
        // для уведомления и экрана блокировки берём обложку покрупнее (в списках остаётся миниатюра)
        if (artUrl.startsWith("http")) md.setArtworkUri(Uri.parse(WebArt.forMetadata(artUrl)))
        val b = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(WebMusic.playUri(url))
            .setMediaMetadata(md.build())
        // SoundCloud отдаёт HLS (m3u8); тип нужно сказать заранее, потому что настоящий адрес станет известен только при загрузке
        if (isSc) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        return b.build()
    }

    fun toJson(): JSONObject = JSONObject()
        .put("u", url).put("t", title).put("a", artist).put("p", artUrl).put("d", durationMs)
        .also { if (localId > 0) it.put("l", localId) }
        .also { if (sourceLabel.isNotEmpty()) it.put("source", sourceLabel).put("match",matchPercent).put("srcms",sourceMs) }

    companion object {
        fun fromJson(o: JSONObject): WebTrack =
            WebTrack(
                o.optString("u"), o.optString("t"), o.optString("a"), o.optString("p"), o.optLong("d", 0L),
                localId = o.optLong("l", 0L), sourceLabel=o.optString("source"), matchPercent=o.optInt("match"), sourceMs=o.optLong("srcms")
            )

        /** Из элемента очереди (mediaId вида `web:...`). */
        fun fromItem(item: MediaItem): WebTrack {
            val md = item.mediaMetadata
            return WebTrack(
                Uri.decode(item.mediaId.removePrefix("web:")),
                md.title?.toString().orEmpty(),
                md.artist?.toString().orEmpty(),
                md.artworkUri?.toString().orEmpty(),
                md.durationMs ?: 0L
            )
        }
    }
}

object WebMusic {
    const val SCHEME = "neuweb"

    /** Последняя ошибка получения потока: сервис плеера живёт в том же процессе, поэтому экран может показать причину. */
    @Volatile var lastError: String = ""

    fun playUri(pageUrl: String): Uri =
        Uri.Builder().scheme(SCHEME).authority("t").appendQueryParameter("u", pageUrl).build()

    fun isLink(text: String): Boolean = text.trim().startsWith("http", ignoreCase = true)

    internal fun service(src: WebSource): StreamingService = when (src) {
        WebSource.SOUNDCLOUD -> ServiceList.SoundCloud
        WebSource.YOUTUBE -> ServiceList.YouTube
        WebSource.BANDCAMP -> ServiceList.Bandcamp
        WebSource.AUDIUS -> throw IllegalStateException("Audius идёт через свой API")
    }

    private fun cleanArtist(s: String): String = s.trim().removeSuffix(" - Topic").removeSuffix("VEVO").trim()

    /** Обложка для списка: не самая большая картинка (экономим трафик), но и не крошечная. */
    private fun bestArt(list: List<Image>?): String {
        val l = list.orEmpty().filter { !it.url.isNullOrBlank() }
        // Bandcamp отдаёт одну обложку во многих размерах (120…646 px); плеер показывает до 400 px, берём ~420, а не 120
        val bc = l.filter { "bcbits.com" in it.url && it.height >= 400 }.minByOrNull { it.height }
        if (bc != null) return bc.url
        val pick = l.filter { it.height >= 120 }.minByOrNull { it.height } ?: l.maxByOrNull { it.height }
        val u = pick?.url.orEmpty()
        // у SoundCloud в поиске приходит 100×100 («-large»), такой же файл есть в большем размере
        return if ("sndcdn.com" in u) u.replace("-large.", "-t300x300.") else u
    }

    /** В поиске Bandcamp подпись трека «from Альбом by Исполнитель», у альбома «by Исполнитель». */
    private fun artistOf(url: String, raw: String): String {
        if ("bandcamp.com" !in url) return cleanArtist(raw)
        val t = raw.trim()
        val i = t.lastIndexOf(" by ")
        return when {
            t.startsWith("by ") -> t.removePrefix("by ").trim()
            t.startsWith("from ") && i > 0 -> t.substring(i + 4).trim()
            else -> t
        }
    }

    /** Альбом из поиска Bandcamp (только он отдаёт альбомы). */
    internal fun toAlbum(item: PlaylistInfoItem): WebTrack? {
        val url = item.url ?: return null
        val name = item.name.orEmpty().trim()
        if (name.isEmpty()) return null
        return WebTrack(url, name, artistOf(url, item.uploaderName.orEmpty()), bestArt(item.thumbnails), 0L, isAlbum = true)
    }

    internal fun toTrack(item: StreamInfoItem): WebTrack? {
        // у треков из альбома Bandcamp в адресе бывает лишний «/» перед track
        val url = item.url?.replace("//track/", "/track/") ?: return null
        val name = item.name.orEmpty().trim()
        if (name.isEmpty()) return null
        val dur = item.duration
        return WebTrack(
            url, name, artistOf(url, item.uploaderName.orEmpty()), bestArt(item.thumbnails),
            if (dur > 0) dur * 1000L else 0L
        )
    }

    // ───────────────────────── ссылка → треки ─────────────────────────

    /** Треки по ссылке и название плейлиста (у одиночного трека — его название). */
    class LinkResult(val name: String, val tracks: List<WebTrack>)

    /** Вставленная ссылка на трек или плейлист (SoundCloud, YouTube; Bandcamp и др. — как умеет NewPipe). */
    suspend fun fromLink(raw: String): List<WebTrack> = fromLinkNamed(raw).tracks

    suspend fun fromLinkNamed(raw: String): LinkResult = withContext(Dispatchers.IO) {
        if (Audius.isAudius(raw)) return@withContext LinkResult("Audius", Audius.fromLink(LinkDownload.extractUrl(raw) ?: raw.trim()))
        LinkDownload.ensureInit()
        val found = LinkDownload.extractUrl(raw) ?: throw IOException("В тексте нет ссылки")
        val link = LinkDownload.resolveShort(found)
        val service = try {
            NewPipe.getServiceByUrl(link)
        } catch (e: Exception) {
            throw IOException("Ссылка не распознана. Здесь открываются SoundCloud, YouTube, Bandcamp и Audius. Плейлисты Spotify, Apple Music и др.: Библиотека → Плейлисты → «Онлайн-плейлисты».")
        }
        try {
            when (service.getLinkTypeByUrl(link)) {
                StreamingService.LinkType.PLAYLIST -> {
                    val ex = service.getPlaylistExtractor(link)
                    ex.fetchPage()
                    var page = ex.initialPage
                    val out = ArrayList<WebTrack>()
                    out.addAll(page.items.filterIsInstance<StreamInfoItem>().mapNotNull { toTrack(it) })
                    while (page.hasNextPage() && out.size < 100) {
                        page = ex.getPage(page.nextPage)
                        out.addAll(page.items.filterIsInstance<StreamInfoItem>().mapNotNull { toTrack(it) })
                    }
                    // у треков альбома Bandcamp нет имени исполнителя (а у больших альбомов и своей обложки) — берём от альбома
                    val albumArtist = runCatching { cleanArtist(ex.uploaderName.orEmpty()) }.getOrDefault("")
                    val albumArt = runCatching { bestArt(ex.thumbnails) }.getOrDefault("")
                    LinkResult(
                        runCatching { ex.name.orEmpty().trim() }.getOrDefault(""),
                        out.map { it.copy(artist = it.artist.ifBlank { albumArtist }, artUrl = it.artUrl.ifBlank { albumArt }) }
                            .distinctBy { it.url }.take(100)
                    )
                }
                StreamingService.LinkType.STREAM -> {
                    val ex = service.getStreamExtractor(link)
                    ex.fetchPage()
                    val len = ex.length
                    LinkResult(
                        ex.name.orEmpty().trim(),
                        listOf(
                            WebTrack(
                                link, ex.name.orEmpty().trim(), cleanArtist(ex.uploaderName.orEmpty()),
                                bestArt(ex.thumbnails), if (len > 0) len * 1000L else 0L
                            )
                        )
                    )
                }
                else -> throw IOException("Это ссылка не на трек и не на плейлист.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Не удалось открыть ссылку (закрыта или удалена?). ${(e.message ?: e.javaClass.simpleName).take(120)}")
        }
    }

    // ───────────────────────── адрес потока (в момент воспроизведения) ─────────────────────────

    class Resolved(val url: String, val headers: Map<String, String>, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Resolved>()
    private const val CACHE_MS = 20 * 60 * 1000L

    /** Забыть найденный адрес потока (например, если он перестал работать). */
    fun forget(pageUrl: String) {
        cache.remove(pageUrl)
    }

    private const val UA_FIREFOX = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"

    /** YouTube отдаёт потоки, рассчитанные на конкретного «клиента» (параметр c=): представляемся им же. */
    internal fun ytHeaders(streamUrl: String): Map<String, String> {
        val ua = when (Uri.parse(streamUrl).getQueryParameter("c")) {
            "ANDROID" -> "com.google.android.youtube/19.28.35 (Linux; U; Android 14; en_US) gzip"
            "IOS" -> "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"
            else -> UA_FIREFOX
        }
        return mapOf("User-Agent" to ua)
    }

    /**
     * Настоящий адрес аудио для страницы трека. Блокирует поток (вызывается из загрузчика ExoPlayer, не из интерфейса).
     * SoundCloud: только HLS (mp3 или AAC; Opus-HLS ExoPlayer не читает). Остальные: обычный (progressive) поток, лучший по битрейту.
     */
    fun resolveStream(pageUrl: String): Resolved {
        val now = System.currentTimeMillis()
        if (Audius.isAudius(pageUrl)) return Resolved(Audius.streamUrl(pageUrl), emptyMap(), 0L)
        cache[pageUrl]?.let { if (it.expiresAt > now) return it }
        LinkDownload.ensureInit()
        val isSc = "soundcloud.com" in pageUrl
        try {
            val service = NewPipe.getServiceByUrl(pageUrl)
            val ex = service.getStreamExtractor(pageUrl)
            ex.fetchPage()
            val all = ex.audioStreams.filter { it.isUrl }
            val best: AudioStream? = if (isSc) {
                all.filter {
                    val sfx = it.format?.suffix ?: ""
                    it.deliveryMethod == DeliveryMethod.HLS && (sfx == "mp3" || sfx == "m4a")
                }.maxWithOrNull(
                    compareBy<AudioStream>({ it.averageBitrate }, { if (it.format?.suffix == "mp3") 1 else 0 })
                )
            } else {
                all.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }.maxWithOrNull(
                    compareBy<AudioStream>({ if (it.format?.suffix == "m4a") 1 else 0 }, { it.averageBitrate })
                )
            }
            if (best == null) {
                throw IOException(
                    if (isSc) "У трека нет доступного потока (закрыт, только для подписчиков или недоступен в регионе)."
                    else "Для этой ссылки нет доступного аудиопотока."
                )
            }
            val url = best.content
            val r = Resolved(url, if (isSc) emptyMap() else ytHeaders(url), now + CACHE_MS)
            cache[pageUrl] = r
            if (cache.size > 60) cache.entries.removeIf { it.value.expiresAt <= now }
            lastError = ""   // прежний сбой другого трека к этому уже не относится
            return r
        } catch (e: Exception) {
            when {
                // Загрузку оборвал сам плеер (трек пропустили или перемотали). Это не ошибка трека:
                // текст не запоминаем, иначе он всплывёт позже у другого трека («thread interrupted»).
                isInterrupt(e) -> throw java.io.InterruptedIOException("Загрузка отменена")
                e is IOException -> {
                    lastError = e.message.orEmpty()
                    throw e
                }
                e is PaidContentException -> {
                    lastError = "Этот трек доступен только после покупки или по подписке."
                    throw IOException(lastError, e)
                }
                else -> {
                    val why = (e.message ?: e.javaClass.simpleName).take(140)
                    lastError = "Не удалось получить поток: $why"
                    throw IOException(lastError, e)
                }
            }
        }
    }

    /**
     * Поток прервали: ExoPlayer так отменяет загрузку при пропуске трека, а HttpURLConnection отвечает
     * `InterruptedIOException("thread interrupted")`. NewPipe нередко заворачивает её в свою ошибку, поэтому смотрим всю цепочку причин.
     */
    private fun isInterrupt(e: Throwable): Boolean {
        var t: Throwable? = e
        var depth = 0
        while (t != null && depth++ < 8) {
            if (t is java.io.InterruptedIOException || t is InterruptedException || t is java.nio.channels.ClosedByInterruptException) return true
            if (t.message?.contains("thread interrupted", ignoreCase = true) == true) return true
            t = t.cause
        }
        return false
    }
}

/** Подменяет адрес `neuweb://…` на настоящий в момент загрузки; всё остальное (файлы, радио) пропускает как есть. */
class WebResolver : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme != WebMusic.SCHEME) return dataSpec
        val page = uri.getQueryParameter("u") ?: throw IOException("Нет ссылки на трек")
        val r = WebMusic.resolveStream(page)
        var spec = dataSpec.withUri(Uri.parse(r.url))
        if (r.headers.isNotEmpty()) spec = spec.withAdditionalHeaders(r.headers)
        return spec
    }
}

/**
 * Поиск по одному сервису. `first()` — первая страница, `more()` — следующие.
 * YouTube: сначала «музыкальный» поиск (песни), если он пуст или не сработал — обычный по видео.
 */
class WebSearch(private val src: WebSource, private val query: String) {
    private var extractor: SearchExtractor? = null
    private var next: Page? = null
    private val seen = HashSet<String>()

    private var offset = 0
    private var audiusMore = false

    val hasMore: Boolean get() = next != null || audiusMore

    private suspend fun audiusPage(): List<WebTrack> {
        val fresh = Audius.tracks(query, offset).filter { seen.add(it.url) }
        offset += Audius.PAGE
        audiusMore = fresh.isNotEmpty() && offset < 200
        return fresh
    }

    private fun collect(items: List<InfoItem>): List<WebTrack> =
        items.mapNotNull {
            when (it) {
                is StreamInfoItem -> WebMusic.toTrack(it)
                is PlaylistInfoItem -> if (src == WebSource.BANDCAMP) WebMusic.toAlbum(it) else null
                else -> null
            }
        }.filter { seen.add(it.url) }

    suspend fun first(): List<WebTrack> = withContext(Dispatchers.IO) {
        if (src == WebSource.AUDIUS) return@withContext audiusPage()
        LinkDownload.ensureInit()
        val service = WebMusic.service(src)
        val filters: List<List<String>> = when (src) {
            WebSource.SOUNDCLOUD -> listOf(listOf("tracks"))
            WebSource.BANDCAMP -> listOf(emptyList()) // у Bandcamp фильтров нет: в выдаче треки и альбомы вместе
            else -> listOf(listOf("music_songs"), listOf("videos"))
        }
        var last: Exception? = null
        for ((i, f) in filters.withIndex()) {
            try {
                val ex = service.getSearchExtractor(query, f, "")
                ex.fetchPage()
                val page = ex.initialPage
                val list = collect(page.items)
                if (list.isEmpty() && i < filters.lastIndex) continue
                extractor = ex
                next = if (page.hasNextPage()) page.nextPage else null
                return@withContext list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        val m = (last?.message ?: last?.javaClass?.simpleName ?: "нет ответа").take(140)
        throw IOException("Поиск не удался: $m")
    }

    suspend fun more(): List<WebTrack> = withContext(Dispatchers.IO) {
        if (src == WebSource.AUDIUS) return@withContext audiusPage()
        val ex = extractor ?: return@withContext emptyList<WebTrack>()
        val n = next ?: return@withContext emptyList<WebTrack>()
        try {
            val page = ex.getPage(n)
            next = if (page.hasNextPage()) page.nextPage else null
            collect(page.items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            next = null
            throw IOException("Не удалось загрузить продолжение: ${(e.message ?: e.javaClass.simpleName).take(120)}")
        }
    }
}
