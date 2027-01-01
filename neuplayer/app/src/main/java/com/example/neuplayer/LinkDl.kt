package com.example.neuplayer

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import org.schabi.newpipe.extractor.StreamingService
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val UA = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"

/** HTTP для библиотеки NewPipeExtractor (она сама ничего не качает, только просит нас сделать запрос). */
private object NpDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val url = request.url()
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = request.httpMethod()
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", UA)
        for ((name, values) in request.headers()) {
            if (values.isEmpty()) continue
            conn.setRequestProperty(name, values[0])
            for (i in 1 until values.size) conn.addRequestProperty(name, values[i])
        }
        val body = request.dataToSend()
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body) }
        }
        val code = conn.responseCode
        if (code == 429) throw ReCaptchaException("reCaptcha Challenge requested", url)
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        val headers = HashMap<String, List<String>>()
        for ((k, v) in conn.headerFields) if (k != null) headers[k] = v
        return Response(code, conn.responseMessage ?: "", headers, text, conn.url.toString())
    }
}

/**
 * Скачивание аудио по ссылке (YouTube, SoundCloud и другие, которые знает NewPipeExtractor).
 * Файл попадает в Music/NeuPlayer и появляется в библиотеке после обновления.
 */
object LinkDownload {
    class Result(val fileName: String, val id: Long?, val skipped: Boolean = false)
    class PlaylistInfo(val name: String, val urls: List<String>)

    private const val MAX_TRACKS = 200

    private var inited = false
    private val urlRe = Regex("https?://[^\\s]+")

    /** Общая настройка NewPipeExtractor: ею же пользуется онлайн-поиск (`WebMusic.kt`). */
    @Synchronized
    internal fun ensureInit() {
        if (!inited) {
            NewPipe.init(NpDownloader, Localization("en", "US"))
            inited = true
        }
    }

    /** Первая ссылка из текста (из «Поделиться» приходит «название + ссылка»). */
    fun extractUrl(text: String): String? =
        urlRe.find(text)?.value?.trimEnd(')', ',', '.', ';', '>')

    /** Название и ссылки треков, если это плейлист; для одиночного трека — null. */
    suspend fun playlist(rawLink: String): PlaylistInfo? = withContext(Dispatchers.IO) {
        ensureInit()
        val link = resolveShort(rawLink)
        try {
            val service = NewPipe.getServiceByUrl(link)
            if (service.getLinkTypeByUrl(link) != StreamingService.LinkType.PLAYLIST) return@withContext null
            val ex = service.getPlaylistExtractor(link)
            ex.fetchPage()
            var page = ex.initialPage
            val urls = ArrayList<String>()
            urls.addAll(page.items.map { it.url })
            while (page.hasNextPage() && urls.size < MAX_TRACKS) {
                ensureActive()
                page = ex.getPage(page.nextPage)
                urls.addAll(page.items.map { it.url })
            }
            PlaylistInfo(ex.name.trim(), urls.distinct().take(MAX_TRACKS))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Не удалось открыть ссылку (плейлист закрыт или удалён?). ${(e.message ?: e.javaClass.simpleName).take(120)}")
        }
    }

    /** Уже скачанный файл с таким именем в Music/NeuPlayer. */
    private fun findExisting(ctx: Context, fileName: String): Long? {
        val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA)
        ctx.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ?", arrayOf(fileName), null
        )?.use { c ->
            while (c.moveToNext()) if (c.getString(1)?.contains("/Music/NeuPlayer/", true) == true) return c.getLong(0)
        }
        return null
    }

    suspend fun download(
        ctx: Context,
        rawLink: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
        skipExisting: Boolean = false
    ): Result = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()[Job]
        val alive = { job?.isActive != false }
        ensureInit()
        onStatus("Ищу трек…")
        val link = resolveShort(rawLink)
        val service = try {
            NewPipe.getServiceByUrl(link)
        } catch (e: Exception) {
            throw IOException("Ссылка не распознана. Поддерживаются YouTube и SoundCloud.")
        }
        val ex = try {
            service.getStreamExtractor(link).also { it.fetchPage() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val why = (e.message ?: e.javaClass.simpleName).take(120)
            throw IOException("Не удалось открыть ссылку. $why")
        }
        val all = try { ex.audioStreams } catch (e: Exception) {
            throw IOException("Не удалось получить аудиопоток: ${(e.message ?: e.javaClass.simpleName).take(120)}")
        }
        // SoundCloud почти всегда отдаёт только HLS (m3u8), YouTube — прямые потоки
        val streams = all.filter {
            it.isUrl && (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP || it.deliveryMethod == DeliveryMethod.HLS)
        }
        val best = streams.maxWithOrNull(
            compareBy<org.schabi.newpipe.extractor.stream.AudioStream>(
                { if (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP) 1 else 0 },
                {
                    val sfx = it.format?.suffix
                    if (it.deliveryMethod == DeliveryMethod.HLS)
                        when (sfx) { "mp3" -> 2; "m4a" -> 1; else -> 0 }   // mp3-сегменты склеиваются без потерь
                    else if (sfx == "webm") 1 else 2
                },
                { it.averageBitrate }
            )
        ) ?: throw IOException("Для этой ссылки нет доступного аудиопотока (трек может быть закрыт или только для подписчиков).")
        val isHls = best.deliveryMethod == DeliveryMethod.HLS
        val ext = best.format?.suffix ?: "m4a"
        val mime0 = best.format?.mimeType ?: "audio/mp4"

        val rawTitle = ex.name.trim()
        val uploader = (ex.uploaderName ?: "").trim().removeSuffix(" - Topic").removeSuffix("VEVO").trim()
        // имя файла «Исполнитель - Название»: библиотека умеет разбирать такие имена
        val base = if (" - " in rawTitle || uploader.isEmpty()) rawTitle else "$uploader - $rawTitle"
        val safe = base.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120).trim().ifBlank { "track" }
        val artist = if (" - " in base) base.substringBefore(" - ").trim() else uploader
        val title = if (" - " in base) base.substringAfter(" - ").trim() else rawTitle
        val fileName0 = "$safe.$ext"

        if (skipExisting) {
            // WebM после перепаковки лежит под именем .ogg, поэтому ищем оба
            val names = if (ext.equals("webm", true)) listOf(fileName0, "$safe.ogg") else listOf(fileName0)
            for (n in names) findExisting(ctx, n)?.let { return@withContext Result(n, it, true) }
        }

        onStatus("Скачиваю: $safe")
        var id: Long? = null
        val url = best.content

        // сначала во временный файл, потом теги и обложка, потом в Music
        // File.createTempFile требует префикс не короче трёх символов: с «dl» скачивание падало с «Prefix string too short»
        val raw = File.createTempFile("neu-dl-", ".$ext", ctx.cacheDir)
        val tagged = File.createTempFile("neu-tag-", ".$ext", ctx.cacheDir)
        try {
        raw.outputStream().use { if (isHls) fetchHls(url, it, alive, onStatus, onProgress) else fetchTo(url, it, alive, onProgress) }
        onStatus("Записываю теги…")
        val cover = coverJpeg(ex.thumbnails.maxByOrNull { it.width * it.height }?.url)
        val ok = try { Tagger.write(raw, tagged, title, artist, cover) } catch (e: Exception) { false }
        // MP3, M4A/MP4 и Ogg пишутся на месте; WebM с Opus перепаковывается в Ogg (звук тот же, но файл уже .ogg)
        val ogg = Tagger.becomesOgg(ext, ok)
        val fileName = if (ogg) "$safe.ogg" else fileName0
        val mime = if (ogg) "audio/ogg" else mime0
        if (!ok) onStatus("Формат .$ext: теги и обложку внутрь файла записать не вышло")
        val ready = if (ok) tagged else raw
        val resolver = ctx.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/NeuPlayer")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), cv)
                ?: throw IOException("Не удалось создать файл в папке Music.")
            try {
                val out = resolver.openOutputStream(uri) ?: throw IOException("Не удалось открыть файл для записи.")
                out.use { o -> ready.inputStream().use { it.copyTo(o) } }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
                id = ContentUris.parseId(uri)
            } catch (e: Throwable) {
                try { resolver.delete(uri, null, null) } catch (_: Exception) { }
                throw e
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "NeuPlayer")
            dir.mkdirs()
            val f = File(dir, fileName)
            try {
                ready.copyTo(f, overwrite = true)
            } catch (e: Throwable) {
                f.delete()
                throw e
            }
            id = suspendCancellableCoroutine<Long?> { cont ->
                MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), null) { _, u -> cont.resume(u?.let { ContentUris.parseId(it) }) }
            }
        }
        Result(fileName, id)
        } finally {
            raw.delete()
            tagged.delete()
        }
    }

    private fun fetchBitmap(u: String): Bitmap? {
        val conn = URL(u).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", UA)
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Обложка трека: квадрат по центру, JPEG, не крупнее 1000 px. null — без обложки.
     * Сначала пробуются крупные варианты того же адреса (`WebArt.candidates`: у SoundCloud 500 px, у YouTube maxres, у Bandcamp 700 px),
     * потому что поиск и NewPipe отдают миниатюры 100–300 px.
     */
    private fun coverJpeg(url: String?): ByteArray? {
        if (url.isNullOrBlank()) return null
        var best: Bitmap? = null
        for (u in WebArt.candidates(url)) {
            val b = try { fetchBitmap(u) } catch (_: Exception) { null } ?: continue
            if (best == null || b.width * b.height > best.width * best.height) best = b
            if (minOf(b.width, b.height) >= 300) break
        }
        val b = best ?: return null
        return try {
            val s = minOf(b.width, b.height)
            var sq = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
            if (s > 1000) sq = Bitmap.createScaledBitmap(sq, 1000, 1000, true)
            val out = java.io.ByteArrayOutputStream()
            sq.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        } catch (_: Exception) { null }
    }


    /** Короткая ссылка on.soundcloud.com -> обычная (идём по редиректам сами, ответ 403 на странице нам не мешает). */
    internal fun resolveShort(link: String): String {
        val host = try { URL(link).host.lowercase() } catch (_: Exception) { return link }
        if (host != "on.soundcloud.com") return link
        return try {
            val conn = URL(link).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", UA)
            conn.responseCode
            val resolved = conn.url.toString().substringBefore('?')
            conn.disconnect()
            if (resolved.contains("soundcloud.com/") && !resolved.contains("on.soundcloud.com")) resolved else link
        } catch (_: Exception) { link }
    }

    private fun httpText(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", UA)
        val code = conn.responseCode
        if (code != 200) throw IOException("Сервер ответил кодом $code.")
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    /** HLS (m3u8): скачивает сегменты по очереди и склеивает в один файл. */
    private fun fetchHls(
        playlistUrl: String,
        out: OutputStream,
        alive: () -> Boolean,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ) {
        var base = playlistUrl
        var text = httpText(base)
        // главный плейлист -> берём первый вариант
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            val i = lines.indexOfFirst { it.startsWith("#EXT-X-STREAM-INF") }
            val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                ?: throw IOException("Пустой HLS-плейлист.")
            base = URL(URL(base), uri.trim()).toString()
            text = httpText(base)
        }
        val keyLine = text.lines().firstOrNull { it.startsWith("#EXT-X-KEY") }
        if (keyLine != null && !keyLine.contains("METHOD=NONE")) throw IOException("Трек защищён (DRM), скачать нельзя.")
        val init = Regex("#EXT-X-MAP:.*URI=\"([^\"]+)\"").find(text)?.groupValues?.get(1)
        val segs = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        if (segs.isEmpty()) throw IOException("В HLS-плейлисте нет сегментов.")
        val buf = ByteArray(32 * 1024)
        fun pull(u: String) {
            var last: Exception? = null
            repeat(3) { attempt ->
                if (!alive()) throw CancellationException("Отменено")
                try {
                    val conn = URL(URL(base), u).openConnection() as HttpURLConnection
                    conn.connectTimeout = 20000
                    conn.readTimeout = 30000
                    conn.setRequestProperty("User-Agent", UA)
                    if (conn.responseCode != 200) throw IOException("Сегмент: код ${conn.responseCode}")
                    conn.inputStream.use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                    }
                    return
                } catch (e: CancellationException) { throw e
                } catch (e: Exception) { last = e; Thread.sleep(400L * (attempt + 1)) }
            }
            throw IOException("Обрыв при скачивании: ${last?.message}")
        }
        if (init != null) pull(init)
        for ((i, seg) in segs.withIndex()) {
            pull(seg)
            onProgress((i + 1).toFloat() / segs.size)
            if (i % 10 == 0) onStatus("Скачиваю… ${i + 1}/${segs.size}")
        }
        onProgress(1f)
    }

    /** Качает кусками по 2 МБ (так YouTube не режет скорость); если сервер отдал всё сразу — читает целиком. */
    private fun fetchTo(url: String, out: OutputStream, alive: () -> Boolean, onProgress: (Float) -> Unit) {
        var start = 0L
        val chunk = 2L * 1024 * 1024
        val buf = ByteArray(32 * 1024)
        while (true) {
            if (!alive()) throw CancellationException("Отменено")
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Range", "bytes=$start-${start + chunk - 1}")
            val code = conn.responseCode
            if (code != 200 && code != 206) throw IOException("Сервер ответил кодом $code. Попробуй позже.")
            val total = if (code == 206)
                conn.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
            else conn.contentLengthLong
            var got = 0L
            conn.inputStream.use { ins ->
                while (true) {
                    if (!alive()) throw CancellationException("Отменено")
                    val n = ins.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    got += n
                    if (total > 0) onProgress(((start + got).toFloat() / total).coerceIn(0f, 1f))
                }
            }
            start += got
            if (code == 200 || got == 0L || (total in 1..start)) break
        }
        onProgress(1f)
    }
}
