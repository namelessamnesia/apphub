package com.example.neuplayer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.text.Normalizer
import kotlin.math.abs

/**
 * Клип к треку: ищем видео на YouTube (NewPipeExtractor, как и остальная онлайн-музыка — без ключей) и играем его
 * прямо в приложении отдельным ExoPlayer'ом. Основная музыка на время клипа ставится на паузу (`ClipScreen`).
 *
 * Поиск не берёт первый попавшийся ролик: результаты оцениваются (совпадение названия и исполнителя, длительность,
 * «official», канал VEVO; штраф за lyrics/live/cover/remix, «Topic»-каналы), лучшие показываются списком —
 * если выбрано не то, можно нажать на другой вариант.
 */
object ClipFinder {
    class Query(val artist: String, val title: String, val durationMs: Long)

    private val tokRe = Regex("[^\\p{L}\\p{N}]+")
    private val markRe = Regex("\\p{Mn}+")
    private val bracketRe = Regex("[(\\[{][^)\\]}]*[)\\]}]")
    private val spaceRe = Regex("\\s+")
    private val idRe = Regex("(?:v=|youtu\\.be/|shorts/)([A-Za-z0-9_-]{11})")

    /** Слова, из-за которых ролик скорее всего не клип. Штраф не применяется, если слово есть в названии самого трека. */
    private val badWords = setOf(
        "lyric", "lyrics", "текст", "audio", "live", "cover", "кавер", "karaoke", "караоке", "reaction", "реакция",
        "instrumental", "remix", "ремикс", "slowed", "nightcore", "8d", "mashup", "tutorial", "перевод"
    )
    private val badPhrases = listOf("sped up", "full album", "bass boosted", "1 hour", "10 hours")
    private val goodWords = setOf("official", "официальный", "клип", "mv")
    private val skipTitle = setOf("feat", "ft", "featuring")
    private val skipArtist = setOf("the", "and", "feat", "ft")

    private fun norm(s: String): String =
        markRe.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD), "")

    private fun tokens(s: String): List<String> = norm(s).split(tokRe).filter { it.isNotEmpty() }

    /** Идентификатор видео из ссылки — чтобы не показывать один и тот же ролик дважды. */
    fun videoId(url: String): String? = idRe.find(url)?.groupValues?.get(1)

    fun queryText(q: Query, suffix: String): String {
        val t = q.title.replace(bracketRe, " ").replace(spaceRe, " ").trim().ifEmpty { q.title.trim() }
        val a = q.artist.trim()
        val base = if (a.isEmpty() || norm(t).contains(norm(a))) t else "$a $t"
        return (base + " " + suffix).trim()
    }

    /** Оценка ролика; null — это точно не тот трек (название не совпадает). */
    private fun score(item: StreamInfoItem, q: Query, titleT: List<String>, artistT: List<String>): Double? {
        val name = norm(item.name.orEmpty())
        val upRaw = item.uploaderName.orEmpty()
        val up = norm(upRaw)
        val nameT = name.split(tokRe).filter { it.isNotEmpty() }.toSet()
        val allT = nameT + up.split(tokRe).filter { it.isNotEmpty() }

        val tHit = if (titleT.isEmpty()) 0.5 else titleT.count { it in nameT }.toDouble() / titleT.size
        if (titleT.isNotEmpty() && tHit < 0.5) return null
        val aHit = if (artistT.isEmpty()) 0.0 else artistT.count { it in allT }.toDouble() / artistT.size

        var s = 4.0 * tHit + 2.0 * aHit

        val ownT = tokens(q.title).toSet()
        for (w in badWords) if (w in nameT && w !in ownT) s -= 3.0
        for (p in badPhrases) if (p in name && p !in norm(q.title)) s -= 3.0
        if (goodWords.any { it in nameT } || "music video" in name) s += 1.0
        if ("vevo" in up) s += 1.0
        if (upRaw.trim().endsWith("- Topic", ignoreCase = true)) s -= 3.0 // «Topic» — это просто аудио с обложкой

        val d = item.duration * 1000L
        if (q.durationMs > 0 && d > 0) {
            val diff = abs(d - q.durationMs)
            s += when {
                diff <= 20_000 -> 1.5
                diff <= 60_000 -> 0.5
                diff > 150_000 -> -1.5
                else -> 0.0
            }
        }
        return s
    }

    /** Лучшие варианты клипа по убыванию оценки (до 6). Блокирует поток поиска — вызывать из корутины. */
    suspend fun find(q: Query): List<WebTrack> = withContext(Dispatchers.IO) {
        LinkDownload.ensureInit()
        val titleT = tokens(q.title.replace(bracketRe, " ")).filter { it !in skipTitle }
            .let { l -> l.filter { it.length >= 2 }.ifEmpty { l } }
        val artistT = tokens(q.artist).filter { it !in skipArtist }

        val out = ArrayList<Pair<WebTrack, Double>>()
        val seen = HashSet<String>()
        var failure: Exception? = null
        for (query in listOf(queryText(q, "official video"), queryText(q, ""))) {
            try {
                val ex = ServiceList.YouTube.getSearchExtractor(query, listOf("videos"), "")
                ex.fetchPage()
                for (item in ex.initialPage.items) {
                    if (item !is StreamInfoItem) continue
                    val dur = item.duration
                    if (dur <= 0 || dur > 25 * 60) continue // прямые эфиры, подборки на часы
                    val tr = WebMusic.toTrack(item) ?: continue
                    val id = videoId(tr.url) ?: tr.url
                    if (!seen.add(id)) continue
                    val sc = score(item, q, titleT, artistT) ?: continue
                    out.add(tr to sc)
                }
                failure = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
            }
            if (out.size >= 4) break
        }
        if (out.isEmpty() && failure != null) {
            val m = (failure.message ?: failure.javaClass.simpleName).take(140)
            throw IOException("Поиск не удался: $m")
        }
        out.sortedByDescending { it.second }.map { it.first }.take(6)
    }
}

/** Адреса видео и звука для ролика: несколько запасных вариантов на случай, если лучший не заиграет. */
object ClipStreams {
    /** Наше собственное сообщение (не доработанная ошибка сети или разбора). */
    private class NoStream(message: String) : IOException(message)

    /** Один способ воспроизведения: видео+звук раздельно, готовый общий поток или HLS. */
    class Plan(val label: String, val video: String?, val audio: String?, val hls: String?, val ua: String)

    /** Потолок качества: 720p хватает для телефона и не съедает трафик. */
    private const val MAX_H = 720
    private const val UA_DEFAULT = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"

    private fun pickVideo(list: List<VideoStream>): VideoStream? {
        val ok = list.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        val fit = ok.filter { it.height in 1..MAX_H }.ifEmpty { ok }
        // сначала mp4 (H.264 играет на любом телефоне), потом самое большое разрешение в пределах потолка;
        // если всё выше потолка — берём самое маленькое
        return fit.maxWithOrNull(
            compareBy<VideoStream>(
                { if (it.format?.suffix == "mp4") 1 else 0 },
                { if (it.height in 1..MAX_H) it.height else -it.height }
            )
        )
    }

    private fun pickAudio(list: List<AudioStream>): AudioStream? =
        list.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .maxWithOrNull(compareBy<AudioStream>({ if (it.format?.suffix == "m4a") 1 else 0 }, { it.averageBitrate }))

    /** Блокирует поток (сеть) — вызывать с Dispatchers.IO. */
    fun resolve(pageUrl: String): List<Plan> {
        LinkDownload.ensureInit()
        try {
            val ex = NewPipe.getServiceByUrl(pageUrl).getStreamExtractor(pageUrl)
            ex.fetchPage()
            val plans = ArrayList<Plan>()

            val vo = pickVideo(ex.videoOnlyStreams)
            val au = pickAudio(ex.audioStreams)
            if (vo != null && au != null) {
                plans.add(Plan("видео и звук", vo.content, au.content, null, WebMusic.ytHeaders(vo.content)["User-Agent"] ?: UA_DEFAULT))
            }
            val mx = pickVideo(ex.videoStreams)
            if (mx != null) {
                plans.add(Plan("общий поток", mx.content, null, null, WebMusic.ytHeaders(mx.content)["User-Agent"] ?: UA_DEFAULT))
            }
            val hls = runCatching { ex.hlsUrl }.getOrNull().orEmpty()
            if (hls.isNotBlank()) plans.add(Plan("HLS", null, null, hls, WebMusic.ytHeaders(hls)["User-Agent"] ?: UA_DEFAULT))

            if (plans.isEmpty()) throw NoStream("У этого видео нет доступного потока (закрыто, ограничено по возрасту или региону).")
            return plans
        } catch (e: NoStream) {
            throw e
        } catch (e: Exception) {
            val why = (e.message ?: e.javaClass.simpleName).take(140)
            throw IOException("Не удалось получить видео: $why", e)
        }
    }
}

/**
 * Проигрыватель клипа для экрана `ClipScreen`: свой ExoPlayer (не тот, что в сервисе), состояние для Compose.
 * Все методы вызываются из главного потока.
 */
class ClipPlayer(ctx: Context, private val scope: CoroutineScope) {
    val player: ExoPlayer = ExoPlayer.Builder(ctx)
        // звук клипа забирает аудиофокус: музыка из сервиса при этом сама уступает
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    var candidates by mutableStateOf<List<WebTrack>>(emptyList())
        private set
    var index by mutableIntStateOf(-1)
        private set
    /** Идёт поиск роликов. */
    var searching by mutableStateOf(true)
        private set
    /** Ищем, получаем адрес или буферизуем: показываем крутилку. */
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf("")
        private set
    var playing by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var ratio by mutableFloatStateOf(16f / 9f)
        private set

    private var plans: List<ClipStreams.Plan> = emptyList()
    private var planIdx = 0
    private var searchJob: Job? = null
    private var loadJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    loading = false
                    error = ""
                    durationMs = player.duration.coerceAtLeast(0L)
                }
                Player.STATE_BUFFERING -> loading = true
                Player.STATE_ENDED -> loading = false
                else -> {}
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing = isPlaying
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                ratio = (videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height).coerceIn(0.5f, 2.4f)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // не заиграло — пробуем следующий способ с того же места
            planIdx++
            playPlan(player.currentPosition.coerceAtLeast(0L), error.errorCodeName)
        }
    }

    init {
        player.addListener(listener)
    }

    /** Найти клипы и начать с лучшего. `own` — сам трек, если он и так с YouTube (ставится первым). */
    fun start(q: ClipFinder.Query, own: WebTrack?) {
        searchJob?.cancel()
        searchJob = scope.launch {
            searching = true
            loading = true
            error = ""
            var failure = ""
            val found = try {
                ClipFinder.find(q)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "Поиск не удался"
                emptyList()
            }
            val ownId = own?.let { ClipFinder.videoId(it.url) }
            val list = ArrayList<WebTrack>()
            if (own != null) list.add(own)
            for (t in found) if (ownId == null || ClipFinder.videoId(t.url) != ownId) list.add(t)
            candidates = list
            searching = false
            if (list.isEmpty()) {
                loading = false
                error = failure.ifEmpty { "Клип не найден. Попробуйте открыть поиск на YouTube." }
            } else {
                select(0)
            }
        }
    }

    fun select(i: Int) {
        if (i !in candidates.indices) return
        index = i
        loadJob?.cancel()
        player.stop()
        player.clearMediaItems()
        error = ""
        loading = true
        positionMs = 0L
        durationMs = 0L
        val url = candidates[i].url
        loadJob = scope.launch {
            try {
                plans = withContext(Dispatchers.IO) { ClipStreams.resolve(url) }
                planIdx = 0
                playPlan(0L, "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loading = false
                error = e.message ?: "Не удалось получить видео"
            }
        }
    }

    private fun playPlan(startMs: Long, why: String) {
        val p = plans.getOrNull(planIdx)
        if (p == null) {
            loading = false
            error = "Не удалось воспроизвести клип" + (if (why.isNotEmpty()) " ($why)" else "") +
                ". Выберите другой вариант или откройте ролик в YouTube."
            return
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(p.ua)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val hls = p.hls
        val video = p.video
        val audio = p.audio
        val source: MediaSource = when {
            hls != null -> HlsMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(hls))
            video != null && audio != null -> MergingMediaSource(
                ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(video)),
                ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(audio))
            )
            video != null -> ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(video))
            else -> {
                planIdx++
                playPlan(startMs, why)
                return
            }
        }
        loading = true
        player.setMediaSource(source, startMs)
        player.prepare()
        player.playWhenReady = true
    }

    fun togglePlay() {
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            player.play()
        } else if (player.isPlaying) player.pause() else player.play()
    }

    fun pause() {
        player.pause()
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceAtLeast(0L))
        positionMs = ms.coerceAtLeast(0L)
    }

    fun seekBy(deltaMs: Long) {
        val end = if (durationMs > 0) durationMs else Long.MAX_VALUE
        seekTo((player.currentPosition + deltaMs).coerceIn(0L, end))
    }

    /** Обновить позицию (экран зовёт раз в 250 мс). */
    fun tick() {
        positionMs = player.currentPosition.coerceAtLeast(0L)
        if (durationMs <= 0L) durationMs = player.duration.coerceAtLeast(0L)
    }

    fun release() {
        searchJob?.cancel()
        loadJob?.cancel()
        player.removeListener(listener)
        player.release()
    }
}
