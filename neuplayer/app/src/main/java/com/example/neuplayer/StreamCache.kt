package com.example.neuplayer

import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Дисковый кэш онлайн-треков: то, что уже слушали, второй раз играет с диска и без трафика (и без сети, если дослушано до конца).
 * Кэшируются только треки из интернета (`neuweb://`); радио, локальные файлы и всё остальное идут мимо кэша.
 * Размер ограничен, старое вытесняется. Папка лежит в `cacheDir`, так что «Очистить кэш» в настройках Android её тоже чистит.
 */
object StreamCache {
    /** Лимит по умолчанию, МБ. 0 в prefs `stream_cache_mb` выключает кэш. */
    const val DEFAULT_MB = 512

    private var cache: SimpleCache? = null

    fun sizeMb(ctx: Context): Int =
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).getInt("stream_cache_mb", DEFAULT_MB)

    /** Один кэш на процесс: два SimpleCache на одну папку не бывает. null — выключен или папку открыть не вышло. */
    @Synchronized
    fun get(ctx: Context): SimpleCache? {
        cache?.let { return it }
        val mb = sizeMb(ctx)
        if (mb <= 0) return null
        return try {
            SimpleCache(
                File(ctx.cacheDir, "stream"),
                LeastRecentlyUsedCacheEvictor(mb * 1024L * 1024L),
                StandaloneDatabaseProvider(ctx)
            ).also { cache = it }
        } catch (_: Exception) {
            null
        }
    }

    /** Сколько места занимает кэш сейчас, байт. */
    fun usedBytes(): Long = try { cache?.cacheSpace ?: 0L } catch (_: Exception) { 0L }

    private val segmentExt = listOf(".mp3", ".aac", ".m4s", ".m4a", ".mp4", ".ts")

    /**
     * Нужно ли кэшировать этот запрос; возвращает запрос с постоянным ключом или null («мимо кэша»).
     * - `neuweb://` (YouTube, Bandcamp, Audius): ключ — адрес страницы трека. Настоящая ссылка на поток каждый раз новая
     *   (подписи, сроки), поэтому по ней ключ строить нельзя.
     * - SoundCloud отдаёт HLS: сам список (m3u8) не кэшируем, в нём ссылки с подписью, которая протухает; кусочки звука кэшируем по пути
     *   без подписи. Кусочки отличаем по расширению, а не по хосту, чтобы случайно не закэшировать плейлист.
     */
    internal fun route(spec: DataSpec): DataSpec? {
        val uri: Uri = spec.uri
        if (uri.scheme == WebMusic.SCHEME) {
            val page = uri.getQueryParameter("u").orEmpty()
            return if ("soundcloud.com" in page) null else spec
        }
        if (uri.scheme != "https" && uri.scheme != "http") return null
        val host = uri.host.orEmpty()
        val sc = host.endsWith("sndcdn.com") || host.endsWith("soundcloud.cloud")
        if (!sc) return null
        val path = uri.path.orEmpty().lowercase()
        if (path.contains("m3u8") || segmentExt.none { path.endsWith(it) }) return null
        return spec.buildUpon().setKey(uri.buildUpon().clearQuery().build().toString()).build()
    }
}

/** Источник данных, который по запросу решает: идти через кэш или напрямую (см. [StreamCache.route]). */
class WebCacheSource(private val plain: DataSource, private val cached: DataSource) : DataSource {
    private var active: DataSource = plain

    override fun addTransferListener(transferListener: TransferListener) {
        plain.addTransferListener(transferListener)
        cached.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val routed = StreamCache.route(dataSpec)
        active = if (routed != null) cached else plain
        return active.open(routed ?: dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = active.read(buffer, offset, length)

    override fun getUri(): Uri? = active.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

    override fun close() {
        try {
            active.close()
        } finally {
            active = plain
        }
    }

    /** Фабрика для ExoPlayer: `upstream` — обычная цепочка (с подменой `neuweb://` на настоящий адрес), поверх неё кэш. */
    class Factory(private val ctx: Context, private val upstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            val cache = StreamCache.get(ctx) ?: return upstream.createDataSource()
            val cached = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSource()
            return WebCacheSource(upstream.createDataSource(), cached)
        }
    }
}
