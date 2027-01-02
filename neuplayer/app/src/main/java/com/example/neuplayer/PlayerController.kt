package com.example.neuplayer

import android.content.ComponentName
import java.io.File
import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

class PlayerController(private val app: Context) {
    companion object {
        var kept: PlayerController? = null
            private set
        @Synchronized fun obtain(ctx: Context): PlayerController =
            kept ?: PlayerController(ctx.applicationContext).also { kept = it }
    }

    private var preloadedKey: String? = null
    private var preloadJob: kotlinx.coroutines.Job? = null


    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var currentId by mutableStateOf<Long?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set

    /** Играет длинная запись (книга, подкаст, микс от 15 минут): запоминаем место, есть скорость и перемотка. */
    var longNow by mutableStateOf(false)
        private set
    var speed by mutableFloatStateOf(1f)
        private set

    private val prefs = app.getSharedPreferences("neu", Context.MODE_PRIVATE)
    internal val tools = LibraryTools(app)
    internal val sound = SoundTools(this)
    internal val automation = ThemeAutomation(this)
    internal val libraryContext get() = app

    init {
        LongPlay.init(app)
        Online.coversEnabled = prefs.getBoolean("online_covers", true)
        ArtistWeb.enabled = prefs.getBoolean("artist_lookup", true)
        AudioFx.load(app)
    }

    /** Откуда играет текущая очередь (плейлист, альбом, артист, избранное); null — «все треки»/поиск/подборка. */
    var source by mutableStateOf<Detail?>(decodeDetail(prefs.getString("q_src", null)))
        private set

    private fun updateSource(d: Detail?) {
        generationReset()
        source = d
        themeMid = null
        prefs.edit().putString("q_src", d?.encode()).apply()
    }

    /** Играет интернет-радио (null — обычная музыка из библиотеки). */
    var radio by mutableStateOf<RadioNow?>(null)
        private set

    var radioFavs by mutableStateOf(loadRadioFavs())
        private set

    /** Играет онлайн-трек (SoundCloud, YouTube); null — трек из библиотеки или радио. */
    var web by mutableStateOf<WebTrack?>(null)
        private set
    /** Вся очередь по порядку: у локальных треков id — число, у онлайн-треков — `web:…`. Радио сюда не попадает. */
    var queueIds by mutableStateOf<List<String>>(emptyList())
        private set
    /** Данные онлайн-треков из очереди (ключ — id вида `web:…`). */
    var webQueue by mutableStateOf<Map<String, WebTrack>>(emptyMap())
        private set

    /** Ссылка на отрывок, который играет сейчас (30 с из «Что ещё послушать»), и идёт ли его загрузка. */
    var previewUrl by mutableStateOf<String?>(null)
        private set
    var previewLoading by mutableStateOf(false)
        private set
    private var previewPlayer: MediaPlayer? = null
    private var resumeAfterPreview = false
    private var wasPlaying = false

    var favorites by mutableStateOf(
        (prefs.getStringSet("fav", emptySet()) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()
    )
        private set

    var playlists by mutableStateOf(loadPlaylists())
        private set

    var showTranslation by mutableStateOf(prefs.getBoolean("show_tr", true))
        private set

    var queue by mutableStateOf<List<Long>>(emptyList())
        private set
    var queueIndex by mutableIntStateOf(0)
        private set

    var sleepEndsAt by mutableLongStateOf(0L)
        private set
    var sleepAfterTrack by mutableStateOf(false)
        private set
    private var sleepJob: Job? = null
    /** Ночь, за которую подсказку про таймер сна уже показали или закрыли (ГГГГММДД). */
    private var lateHintNight by mutableStateOf(prefs.getString("late_hint_night", "") ?: "")
    private var restored = false
    private var lastSave = 0L

    var artistMeta by mutableStateOf<Map<String, ArtistMeta>>(loadArtistMeta())
        private set
    var enrichDone by mutableIntStateOf(0)
        private set
    var enrichTotal by mutableIntStateOf(0)
        private set
    var enrichActive by mutableStateOf(false)
        private set
    var enrichError by mutableStateOf("")
        private set
    var artistLookup by mutableStateOf(prefs.getBoolean("artist_lookup", true))
        private set
    var stats by mutableStateOf<Map<Long, PlayStat>>(loadStats())
        private set

    /** Жанры и годы альбомов, найденные в интернете для треков с пустыми тегами. */
    var albumMeta by mutableStateOf<Map<String, AlbumMeta>>(AlbumWeb.load(app))
        private set
    var albumDone by mutableIntStateOf(0)
        private set
    var albumTotal by mutableIntStateOf(0)
        private set
    var albumActive by mutableStateOf(false)
        private set

    /** Разбирать имя файла на «исполнитель — название», если в тегах исполнителя нет. */
    var parseNames by mutableStateOf(prefs.getBoolean("parse_names", true))
        private set
    private var albumJob: Job? = null
    private var enrichJob: Job? = null
    private val clock = ListenClock()
    private var playingItem: MediaItem? = null
    private var playingDuration = 0L
    private var savedQueue: List<String>? = null
    private var variantPlayer: androidx.media3.exoplayer.ExoPlayer? = null

    // ── «умный» режим: всё считается на телефоне ──
    var brain by mutableStateOf(Brain.load(app))
        private set
    var autoMore by mutableStateOf(prefs.getBoolean("auto_more", true))
        private set

    fun changeAutoMore(on: Boolean) {
        autoMore = on
        prefs.edit().putBoolean("auto_more", on).apply()
        if (on) extendQueue()
    }

    private fun remember(d: BrainData) { brain = d; Brain.save(app, d) }

    @Volatile private var infoCache: InfoCache? = null
    private fun brainCtx(): Brain.Ctx {
        val input = tracks
        val artists = artistMeta
        val albums = albumMeta
        val infos = infoCache?.takeIf { it.tracks === input && it.artists === artists && it.albums === albums }?.infos
            ?: Smart.build(input,artists,albums).also { infoCache = InfoCache(input,artists,albums,it) }
        return Brain.Ctx(infos,stats,favorites,brain,System.currentTimeMillis())
    }

    private var waveJob: Job? = null
    private var refillJob: Job? = null
    private var waveRule: SmartFilter? = runCatching { JSONObject(prefs.getString("wave_rule","")!!).rule() }.getOrNull()
    private var explanations = emptyMap<Long,String>()
    private var fixedQueue = prefs.getBoolean("fixed_queue",false)
    internal fun reason(id: Long) = explanations[id]
    private fun generationReset() {
        waveJob?.cancel()
        refillJob?.cancel()
        explanations = emptyMap()
        waveRule = null
        fixedQueue = false
        prefs.edit().remove("wave_rule").remove("fixed_queue").apply()
    }

    private fun pick(seeds: List<Long>, exclude: Set<Long>, n: Int, mood: Boolean, rule: SmartFilter?,
                     favs: Set<Long>): Pair<List<Track>,Map<Long,String>> {
        val all = brainCtx()
        val tuning = tools.tuning(tracks)
        val infos = rule?.select(all.infos,playlists,favs,all.stats,all.now,System.nanoTime(),tuning.bpm) ?: all.infos
        val ctx = Brain.Ctx(infos,all.stats,favs,all.brain,all.now)
        val input = seeds.mapNotNull { id -> all.infos.firstOrNull { it.t.id == id } }
        val why = mutableMapOf<Long,String>()
        val batch = Brain.pick(ctx,input,exclude,n,mood,tuning,why)
        return batch.map { it.t } to why
    }

    private fun waveFavorites() = favorites + webLists.lists.firstOrNull { it.id == WebPlaylistStore.FAV_ID }
        ?.tracks.orEmpty().mapNotNull { localFor(it)?.id }

    fun startWave() = generate(null,null)
    internal fun waveFrom(f: SmartFilter) = generate(null,f)
    fun radioFrom(t: Track) = generate(t,null)

    private fun generate(seed: Track?,rule: SmartFilter?) {
        val p = controller ?: return
        waveJob?.cancel()
        val favs = waveFavorites()
        waveJob = scope.launch {
            val ids = listOfNotNull(seed?.id)
            val (batch,why) = withContext(Dispatchers.Default) { pick(ids,ids.toSet(),if (seed == null) 30 else 29,seed == null,rule,favs) }
            if (p !== controller) return@launch
            if (batch.isEmpty()) { tools.notice("Нет кандидатов для волны. Попробуй убрать один фильтр."); return@launch }
            waveJob = null
            if (seed != null && currentId == seed.id) {
                generationReset()
                p.shuffleModeEnabled = false
                val i = p.currentMediaItemIndex
                p.removeMediaItems(i+1,p.mediaItemCount)
                p.removeMediaItems(0,i)
                p.addMediaItems(batch.map { it.toMediaItem() })
            } else playList(listOfNotNull(seed)+batch,false,rule=rule)
            explanations = why
        }
    }

    fun toggleBlocked(t: Track) {
        val was = t.id in brain.blockedTracks
        remember(brain.copy(blockedTracks = if (was) brain.blockedTracks - t.id else brain.blockedTracks + t.id))
    }

    /** «Не предлагать» для исполнителя. Ключ — имя в нижнем регистре, как в `Brain.artistKey`. */
    fun isArtistBlocked(t: Track): Boolean = artistOf(t).lowercase() in brain.blockedArtists

    fun toggleArtistBlocked(name: String) {
        val k = name.trim().lowercase()
        if (k.isEmpty()) return
        val was = k in brain.blockedArtists
        remember(brain.copy(blockedArtists = if (was) brain.blockedArtists - k else brain.blockedArtists + k))
    }

    /** Данные главной: полки и подпись для «Моей волны». На большой библиотеке считается заметно, поэтому не на главном потоке. */
    suspend fun homeData(seed: Long): HomeData = withContext(Dispatchers.Default) {
        val ctx = brainCtx()
        HomeData(Brain.shelves(ctx, seed), Brain.waveVibe(ctx))
    }

    /** Сводка для экрана «Моя музыка». */
    suspend fun mySummary(): BrainSummary = withContext(Dispatchers.Default) { Brain.summary(brainCtx()) }

    /** Очередь на последнем треке — добавляем похожие. Книги и радио не трогаем. */
    private fun extendQueue() {
        val c = controller ?: return
        if (!autoMore || radio != null || fixedQueue || c.repeatMode != Player.REPEAT_MODE_OFF || refillJob?.isActive == true) return
        if (c.mediaItemCount == 0 || c.hasNextMediaItem()) return
        val cur = currentId ?: return
        if (current?.isLong != false) return
        val snapshot = queue
        val rule = waveRule
        val favs = waveFavorites()
        refillJob = scope.launch {
            val seeds = (listOf(cur)+snapshot.asReversed()).distinct().take(3)
            val (more,why) = withContext(Dispatchers.Default) { pick(seeds,snapshot.toSet(),10,false,rule,favs) }
            if (controller !== c || c.hasNextMediaItem() || queue != snapshot || currentId != cur ||
                !autoMore || c.repeatMode != Player.REPEAT_MODE_OFF) return@launch
            if (more.isNotEmpty()) {
                explanations = explanations + why
                c.addMediaItems(more.map { it.toMediaItem() })
            } else if (rule != null) tools.notice("В этой подборке закончились подходящие треки")
        }
    }

    /** mediaId трека, для которого уже проверяли тему артиста (см. [ArtistThemes]). */
    private var themeMid: String? = null

    /** Сообщить [ArtistThemes], чей трек играет: библиотечный, онлайн-трек; радио и пустой плеер — без артиста. */
    private fun refreshArtistTheme() {
        val w = web
        val names = when {
            radio != null -> emptyList()
            w != null -> listOf(w.artist)
            else -> current?.let { listOf(it.artist, artistOf(it)) } ?: emptyList()
        }
        ArtistThemes.onTrack(app, names)
        automation.update()
    }

    val current: Track?
        get() {
            val id = currentId ?: return null
            return tracks.firstOrNull { it.id == id }
        }

    /**
     * Для какого трека показывать текст песни: играющий файл или, если играет онлайн-трек, его «слепок» с отрицательным id
     * (по ссылке, одинаковый при каждом запуске, чтобы текст и перевод кэшировались).
     */
    val lyricsTrack: Track?
        get() = current ?: web?.let { webAsTrack(it) }

    fun webAsTrack(w: WebTrack): Track {
        val (title, artist) = LocalIndex.lyricsNames(w.title, w.artist)
        return Track(
            id = -1L - (w.url.hashCode().toLong() and 0x7FFFFFFFL),
            title = title.ifBlank { w.title },
            artist = artist.ifBlank { "Неизвестный исполнитель" },
            album = "Неизвестный альбом",
            albumArtist = "",
            trackNo = 0,
            durationMs = w.durationMs
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var future: ListenableFuture<MediaController>? = null
    // The service owns the actual player. A screen only holds a binding to that service.
    private var controller: Player? = null
    private var clients = 0
    private var restoreReady = false
    private var scanJob: Job? = null
    var onlineOnly by mutableStateOf(prefs.getBoolean("online_only", false))
        private set
    var requestLibrary: (() -> Unit)? = null
    fun useOnlineOnly() {
        onlineOnly = true
        prefs.edit().putBoolean("online_only", true).apply()
        withoutLibrary()
    }

    fun withoutLibrary() {
        scanJob?.cancel()
        tracks = emptyList()
        restoreReady = true
        tryRestore()
    }

    // ── скачивание по ссылке (YouTube, SoundCloud) ──
    var dlBusy by mutableStateOf(false)
    var dlStatus by mutableStateOf("")
    var dlProgress by mutableStateOf(0f)
    /** Ссылка, пришедшая через «Поделиться»: открывает окно скачивания. */
    var incomingLink by mutableStateOf<String?>(null)
    /** Ссылка на плейлист Spotify, Apple Music и т.п. из «Поделиться»: открывает «Онлайн-плейлисты» с окном импорта. */
    var incomingImport by mutableStateOf<String?>(null)
    /** Онлайн-плейлисты: собранные по ссылкам из Spotify, Apple Music и др., и сам импорт. */
    val webLists = WebPlaylistStore(app).also { st ->
        // при импорте плейлиста сначала смотрим свою библиотеку: что есть на устройстве, в сети не ищется
        st.localLookup = { item -> localIndex().find(item.title, item.artist, item.durationMs) }
    }
    private var dlJob: kotlinx.coroutines.Job? = null

    fun startLinkDownload(text: String) {
        if (dlBusy) return
        val link = LinkDownload.extractUrl(text)
        if (link == null) { dlStatus = "В тексте нет ссылки"; return }
        dlBusy = true
        dlProgress = 0f
        dlStatus = "Подключаюсь…"
        DownloadService.start(app)
        dlJob = scope.launch {
            try {
                val list = LinkDownload.playlist(link)
                if (list != null) downloadPlaylist(list) else {
                    val r = LinkDownload.download(app, link, { dlStatus = it }, { dlProgress = it })
                    dlStatus = "Готово: ${r.fileName}"
                    Toast.makeText(app, "Скачано: ${r.fileName}", Toast.LENGTH_LONG).show()
                    rescan()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                dlStatus = "Отменено"
                throw e
            } catch (e: Exception) {
                dlStatus = e.message ?: "Не удалось скачать"
            } finally {
                dlBusy = false
                pumpWebQueue() // пока шла загрузка по ссылке, в очередь могли добавить онлайн-треки
            }
        }
    }

    /** Остановить скачивание; ожидающие в очереди тоже снимаются. */
    fun cancelLinkDownload() {
        dlQueue.clear()
        saveDlQueue()
        dlJob?.cancel()
    }

    // ── очередь скачивания онлайн-треков ──

    /** Ждут скачивания; тот, что качается сейчас, в списке уже не числится (см. dlCurrent). */
    val dlQueue = mutableStateListOf<WebTrack>()
    var dlCurrent by mutableStateOf<WebTrack?>(null)
    /** Всего в текущей серии и сколько уже обработано (скачано, пропущено или не вышло). */
    var dlTotal by mutableIntStateOf(0)
    var dlDone by mutableIntStateOf(0)
    /** Не скачавшиеся в этой серии; «Повторить» ставит их в очередь снова. */
    val dlFailed = mutableStateListOf<WebTrack>()
    private var dlNew = 0
    private var dlHad = 0
    private var dlDirty = false

    /** Очередь переживает перезапуск приложения: хранится в prefs (то, что качается сейчас, идёт первым). */
    private fun saveDlQueue() {
        val arr = JSONArray()
        (listOfNotNull(dlCurrent) + dlQueue).forEach { arr.put(it.toJson()) }
        prefs.edit().putString("web_dl_queue", arr.toString()).apply()
    }

    private fun loadDlQueue() {
        try {
            val arr = JSONArray(prefs.getString("web_dl_queue", null) ?: return)
            val list = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { WebTrack.fromJson(it) } }
                .filter { it.url.isNotBlank() }
            if (list.isNotEmpty()) {
                dlQueue.addAll(list)
                dlTotal = list.size
                dlStatus = "Не докачано: ${list.size}"
            }
        } catch (_: Exception) {
        }
    }

    init { loadDlQueue() }

    /** «Продолжить» после перезапуска: качает то, что осталось в очереди. */
    fun resumeDownloads() = pumpWebQueue()

    /** Бросить оставшуюся очередь. */
    fun clearDownloadQueue() {
        dlQueue.clear()
        dlTotal = 0
        dlDone = 0
        saveDlQueue()
    }

    /** Ссылка трека → id скачанного файла: по ней онлайн-трек играет файлом и после перезапуска приложения. */
    private val dlMap: MutableMap<String, Long> = try {
        val o = JSONObject(prefs.getString("web_dl_map", null) ?: "{}")
        HashMap<String, Long>().also { m -> o.keys().forEach { k -> m[k] = o.getLong(k) } }
    } catch (_: Exception) { HashMap() }

    private fun rememberDownload(url: String, id: Long?) {
        if (id == null || url.isBlank()) return
        dlMap[url] = id
        matchVersion++
        localMemo.clear()
        prefs.edit().putString("web_dl_map", JSONObject(dlMap as Map<*, *>).toString()).apply()
    }

    // ── свои файлы вместо потока ──

    private var ixFor: List<Track>? = null
    private var ix: LocalIndex? = null

    /** Индекс библиотеки для поиска по названию; пересобирается, когда список треков заменился. */
    @Synchronized
    internal fun resetLocalMatches() { ix = null; localMemo.clear(); matchVersion++ }
    internal var matchVersion by mutableIntStateOf(0)
        private set
    internal fun preferStream(w: WebTrack, enabled: Boolean) {
        if (w.url.isEmpty()) return
        tools.put("stream|" + w.url,if (enabled) "1" else "")
        localMemo.remove(w)
        matchVersion++
    }
    @Synchronized
    fun localIndex(): LocalIndex {
        val cur = tracks
        ix?.let { if (ixFor === cur) return it }
        return LocalIndex(tools.preferredFirst(cur)).also { ix = it; ixFor = cur }
    }

    private var memoIx: LocalIndex? = null
    private val localMemo = HashMap<WebTrack, Track?>()

    /**
     * Файл из библиотеки для онлайн-трека, если он уже есть на устройстве: сначала по сохранённому id (запись из своей
     * библиотеки или скачанное раньше), потом по исполнителю, названию и длительности. Вызывать с главного потока.
     */
    fun localFor(w: WebTrack): Track? {
        if (w.isAlbum) return null
        if (w.url.isNotEmpty() && tools.str("stream|" + w.url) == "1") return null
        val index = localIndex()
        if (index !== memoIx) { localMemo.clear(); memoIx = index }
        if (localMemo.containsKey(w)) return localMemo[w]
        val found = (if (w.localId > 0) index.byId(w.localId) else null)
            ?: (if (w.url.isNotBlank()) dlMap[w.url]?.let { index.byId(it) } else null)
            ?: index.find(w.title, w.artist, w.durationMs)
        localMemo[w] = found
        return found
    }

    /**
     * Скачать онлайн-трек (меню строки, меню плеера). Если что-то уже качается — встаёт в очередь.
     * Файл ложится в Music/NeuPlayer и после пересканирования сам попадает в плейлист «Download».
     */
    fun downloadWeb(w: WebTrack) = downloadWebAll(listOf(w), skipOwned = false)

    /**
     * Поставить треки в очередь скачивания. skipOwned — не качать то, что уже есть в библиотеке (для «Скачать всё»);
     * одиночное «Скачать» делается по явной просьбе, поэтому качает, даже если похожий трек уже есть.
     */
    fun downloadWebAll(list: List<WebTrack>, skipOwned: Boolean = true) {
        var audius = 0
        var had = 0
        val fresh = ArrayList<WebTrack>()
        for (w in list) {
            if (w.url.isBlank() || w.isAlbum) continue
            if (Audius.isAudius(w.url)) { audius++; continue }
            if (skipOwned && localFor(w) != null) { had++; continue }
            if (dlCurrent?.url == w.url || dlQueue.any { it.url == w.url } || fresh.any { it.url == w.url }) continue
            fresh.add(w)
        }
        if (fresh.isEmpty()) {
            val msg = when {
                had > 0 -> if (had == 1) "Этот трек уже есть на устройстве" else "Все $had уже есть на устройстве"
                audius > 0 -> "Из Audius пока можно только слушать"
                else -> "Этот трек уже в очереди скачивания"
            }
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            return
        }
        val idle = dlQueue.isEmpty() && dlCurrent == null
        if (idle) {
            dlTotal = 0
            dlDone = 0
            dlNew = 0
            dlHad = 0
            dlFailed.clear()
        }
        dlHad += had
        dlTotal += fresh.size
        dlQueue.addAll(fresh)
        saveDlQueue()
        val running = dlBusy
        val msg = when {
            running -> "В очереди скачивания: ${fresh.size}"
            fresh.size == 1 -> "Скачиваю: ${fresh[0].title.ifBlank { fresh[0].sourceName }}"
            else -> "Скачиваю: ${fresh.size}" + if (had > 0) ", уже есть: $had" else ""
        }
        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
        pumpWebQueue()
    }

    /** Поставить в очередь заново то, что не скачалось. */
    fun retryFailedDownloads() {
        val l = dlFailed.toList()
        dlFailed.clear()
        if (l.isNotEmpty()) downloadWebAll(l, skipOwned = false)
    }

    internal fun continueWebQueue() {
        if (dlQueue.isEmpty()) tools.notice("Очередь пуста") else pumpWebQueue()
    }

    private fun pumpWebQueue() {
        if (dlBusy || dlQueue.isEmpty()) return
        if (!canDownload()) { dlStatus = "Ожидает Wi-Fi"; tools.notice(dlStatus); return }
        dlBusy = true
        dlProgress = 0f
        dlStatus = "Подключаюсь…"
        DownloadService.start(app)
        dlJob = scope.launch {
            var inRow = 0
            try {
                while (dlQueue.isNotEmpty()) {
                    if (!canDownload()) return@launch
                    val w = dlQueue.removeAt(0)
                    dlCurrent = w
                    saveDlQueue()
                    val n = dlTotal.coerceAtLeast(1)
                    val prefix = if (n > 1) "${dlDone + 1}/$n · " else ""
                    dlProgress = dlDone.toFloat() / n
                    dlStatus = prefix + "Подключаюсь…"
                    try {
                        val r = LinkDownload.download(
                            app, w.url, { dlStatus = prefix + it }, { dlProgress = (dlDone + it) / n }, skipExisting = true
                        )
                        rememberDownload(w.url, r.id)
                        if (r.skipped) dlHad++ else {
                            dlNew++
                            dlDirty = true
                            // чтобы скачанное появлялось в библиотеке и во время долгой серии
                            if (dlNew % 10 == 0) { dlDirty = false; rescan() }
                        }
                        inRow = 0
                        dlStatus = prefix + (if (r.skipped) "Уже скачано: " else "Готово: ") + r.fileName
                        if (n == 1) {
                            Toast.makeText(app, if (r.skipped) "Уже скачано: ${r.fileName}" else "Скачано: ${r.fileName}", Toast.LENGTH_LONG).show()
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        ensureActive() // прерывание при отмене приходит обычным исключением: это не «не вышло»
                        dlFailed.add(w)
                        inRow++
                        val why = e.message ?: "Не удалось скачать"
                        dlStatus = prefix + why
                        if (n == 1) Toast.makeText(app, why, Toast.LENGTH_LONG).show()
                        if (inRow >= 5 && dlQueue.isNotEmpty()) {
                            // сеть или сайт, скорее всего, недоступны: остальное не мучаем, оно останется для «Повторить»
                            dlFailed.addAll(dlQueue)
                            dlDone += dlQueue.size
                            dlQueue.clear()
                            dlStatus = "Остановлено после 5 ошибок подряд: $why"
                        }
                    }
                    dlDone++
                    dlCurrent = null
                    saveDlQueue()
                }
                if (dlTotal > 1) {
                    dlStatus = "Скачано $dlNew, уже было $dlHad, не вышло ${dlFailed.size}"
                    Toast.makeText(app, dlStatus, Toast.LENGTH_LONG).show()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                dlQueue.clear()
                dlStatus = "Отменено"
                throw e
            } finally {
                dlCurrent = null
                dlBusy = false
                saveDlQueue()
                if (dlDirty) { dlDirty = false; rescan() }
                pumpWebQueue()
            }
        }
    }

    /** Треки плейлиста по очереди; плейлист в приложении пополняется сразу, поэтому отмена не теряет скачанное. */
    private suspend fun downloadPlaylist(info: LinkDownload.PlaylistInfo) {
        val n = info.urls.size
        if (n == 0) { dlStatus = "Плейлист пуст или закрыт"; return }
        val name = info.name.ifBlank { "Плейлист по ссылке" }
        var plId = playlists.firstOrNull { it.name == name }?.id
        var fresh = 0
        var old = 0
        var failed = 0
        var inRow = 0
        var lastError = ""
        try {
            for ((i, url) in info.urls.withIndex()) {
                if (!canDownload()) { dlStatus = "Остановлено без Wi-Fi"; tools.notice(dlStatus); return }
                try {
                    val r = LinkDownload.download(
                        app, url, { dlStatus = "${i + 1}/$n · $it" }, { dlProgress = (i + it) / n }, skipExisting = true
                    )
                    if (r.skipped) old++ else fresh++
                    inRow = 0
                    val track = r.id
                    if (track != null) {
                        val target = plId?.takeIf { p -> playlists.any { it.id == p } } ?: createPlaylistWith(name, listOf(track))
                        plId = target
                        playlists = playlists.map {
                            if (it.id == target && track !in it.trackIds) it.copy(trackIds = it.trackIds + track) else it
                        }
                        savePlaylists()
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                    inRow++
                    lastError = e.message.orEmpty()
                    if (inRow >= 5) break
                }
            }
            dlStatus = "«$name»: скачано $fresh, уже было $old, не вышло $failed" +
                if (inRow >= 5) ". Остановлено после 5 ошибок подряд: $lastError" else ""
            Toast.makeText(app, "Плейлист «$name» готов", Toast.LENGTH_LONG).show()
        } finally {
            rescan()
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            account(player)
            if (!player.isPlaying && sound.fading) sound.cancelOverlap()
            sync(player)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) refreshQueue(player)
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED
                )
            ) saveState()
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) extendQueue()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (radio != null) Toast.makeText(app, "Станция не отвечает", Toast.LENGTH_SHORT).show()
            else if (web != null) {
                // причину знает WebResolver (сервис в том же процессе); сама ошибка плеера приходит без неё
                // если резолвер ничего не записал, ошибка случилась уже при чтении потока: показываем её настоящий код, а не общую фразу
                val detail = error.cause?.message?.take(80)?.let { ": $it" }.orEmpty()
                val why = WebMusic.lastError.ifBlank { "Не удалось воспроизвести онлайн-трек (${error.errorCodeName}$detail)." }
                WebMusic.lastError = ""
                web?.let { WebMusic.forget(it.url) } // возможно, адрес потока протух — в следующий раз получим новый
                val c = controller
                val more = c != null && c.hasNextMediaItem()
                Toast.makeText(app, if (more) "$why Перехожу к следующему." else why, Toast.LENGTH_LONG).show()
                // один недоступный трек не должен останавливать очередь
                if (c != null && more) {
                    c.seekToNextMediaItem()
                    c.prepare()
                    c.play()
                }
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION && sound.fading) sound.cancelOverlap()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = controller ?: return
            account(player, stop = true)
            val prev = playingItem?.mediaId?.toLongOrNull()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && prev != null && clock.heard in 1L..15_000L) {
                remember(Brain.skipped(brain, prev))
            }
            clock.reset()
            playingItem = mediaItem
            sound.transition(player,reason)
            playingDuration = 0L
            if (sleepAfterTrack) {
                sleepAfterTrack = false
                player.pause()
            }
            // авто-эквалайзер: пресет по жанру нового трека (радио — id не число — пропускаем)
            if (AudioFx.auto) {
                val id = mediaItem?.mediaId?.toLongOrNull()
                val t = if (id == null) null else tracks.firstOrNull { it.id == id }
                if (t != null) AudioFx.autoFor(genresOf(t, artistMeta, albumMeta))
            }
        }
    }

    private fun refreshQueue(p: Player) {
        val ids = ArrayList<String>(p.mediaItemCount)
        val wq = HashMap<String, WebTrack>()
        for (i in 0 until p.mediaItemCount) {
            val item = p.getMediaItemAt(i)
            val id = item.mediaId
            if (id.startsWith("radio:")) continue // радио всегда одно в очереди, показывать нечего
            ids.add(id)
            if (id.startsWith("web:")) wq[id] = WebTrack.fromItem(item)
        }
        queueIds = ids
        webQueue = wq
        queue = ids.mapNotNull { it.toLongOrNull() }
    }

    /** Заранее кладёт в кэш обложку и текст следующего трека (с учётом перемешивания и повтора). */
    private fun preloadNext(p: Player) {
        val i = p.nextMediaItemIndex
        if (i == C.INDEX_UNSET || i == p.currentMediaItemIndex) return
        val item = p.getMediaItemAt(i)
        val t = item.mediaId.toLongOrNull()?.let { id -> tracks.firstOrNull { it.id == id } }
        val art = if (item.mediaId.startsWith("web:")) item.mediaMetadata.artworkUri?.toString() else null
        if (t == null && art.isNullOrBlank()) return
        if (item.mediaId == preloadedKey) return
        preloadedKey = item.mediaId
        preloadJob?.cancel()
        preloadJob = scope.launch {
            try {
                if (t != null) {
                    loadArt(app, t)
                    Online.lyrics(app, t)
                } else if (art != null) Online.imageHq(art)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                preloadedKey = null // нет сети — попробуем при следующем событии
            }
        }
    }

    /** Двойной тап по обложке. */
    fun skipBy(deltaMs: Long) {
        val c = controller ?: return
        val end = if (c.duration > 0) c.duration else Long.MAX_VALUE
        seekTo((c.currentPosition + deltaMs).coerceIn(0L, end))
    }

    private fun sync(p: Player) {
        val playingNow = p.isPlaying
        // если пока играл отрывок запустили основной плеер (наушники, уведомление) — отрывок выключаем
        if (playingNow && !wasPlaying && previewUrl != null) stopPreview(false)
        wasPlaying = playingNow
        isPlaying = playingNow
        val item = p.currentMediaItem
        val mid = item?.mediaId ?: ""
        currentId = mid.toLongOrNull()
        preloadNext(p)
        radio = if (item != null && mid.startsWith("radio:")) {
            val stName = item.mediaMetadata.title?.toString() ?: ""
            // название песни приходит из потока (ICY) и подменяет заголовок станции
            val live = p.mediaMetadata.title?.toString()?.trim().orEmpty()
            RadioNow(
                mid.removePrefix("radio:"),
                stName,
                item.mediaMetadata.artist?.toString() ?: "",
                if (live.isNotEmpty() && live != stName) live else null,
                item.mediaMetadata.artworkUri?.toString() ?: ""
            )
        } else null
        web = if (item != null && mid.startsWith("web:")) WebTrack.fromItem(item) else null
        longNow = LongPlay.isLongItem(item)
        speed = p.playbackParameters.speed
        if (mid != themeMid) { // трек сменился — смотрим, не включить ли тему артиста (или вернуть прежнюю)
            themeMid = mid
            refreshArtistTheme()
        }
        val d = p.duration
        durationMs = if (d == C.TIME_UNSET || d < 0) 0L else d
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
        positionMs = p.currentPosition
        queueIndex = p.currentMediaItemIndex
    }

    fun attachEngine(p: Player) {
        controller = p
        restored = false
        savedQueue = null
        p.addListener(listener)
        sound.attach(p)
        playingItem = p.currentMediaItem
        sync(p)
        refreshQueue(p)
        tryRestore()
    }

    fun detachEngine(p: Player) {
        if (p !== controller) return
        account(p, stop = true)
        clock.reset()
        playingItem = null
        saveState()
        cancelSleep()
        sound.release()
        automation.stop()
        p.removeListener(listener)
        controller = null
        isPlaying = false
        preloadJob?.cancel()
        waveJob?.cancel()
        refillJob?.cancel()
    }

    fun connect() {
        clients++
        if (future != null) return
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            if (future === f) runCatching { f.get() }.onFailure {
                future = null
                Toast.makeText(app, "Не удалось подключить плеер", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(app))
    }

    fun release() {
        clients = (clients - 1).coerceAtLeast(0)
        if (clients > 0) return
        stopPreview(true)
        val old = future
        future = null
        if (old != null) MediaController.releaseFuture(old)
    }

    /** Всё скачанное приложением (папка Music/NeuPlayer) само попадает в плейлист «Download». */
    private fun syncDownloads(list: List<Track>) {
        val done = prefs.getStringSet("dl_added", emptySet()).orEmpty()
        val fresh = list.filter { "|music/neuplayer/" in it.pathKey && it.id.toString() !in done }
            .sortedBy { it.addedSec }.map { it.id }
        if (fresh.isEmpty()) return
        val pl = playlists.firstOrNull { it.name == "Download" }
        if (pl == null) createPlaylistWith("Download", fresh)
        else {
            playlists = playlists.map { if (it.id == pl.id) it.copy(trackIds = (it.trackIds + fresh).distinct()) else it }
            savePlaylists()
        }
        // убранное из плейлиста руками обратно не возвращаем
        prefs.edit().putStringSet("dl_added", done + fresh.map { it.toString() }).apply()
    }

    private val songCache = app.getSharedPreferences("recording_language_v1", Context.MODE_PRIVATE)
    private val releaseCache = app.getSharedPreferences("recording_release_v1", Context.MODE_PRIVATE)
    private var lookupJob: Job? = null
    var checkingSongs by mutableStateOf(false)
        private set
    var songProgress by mutableStateOf("")
        private set

    private fun cachedSongs(input: List<Track>) = input.map { t ->
        val key = RecordingLookup.cacheKey(t)
        val song = RecordingLookup.apply(t, songCache.getString(key, null))
        tools.correct(ReleaseLookup.apply(song, releaseCache.getString(key, null)))
    }

    fun toggleSongCheck(releases: Boolean = false) {
        if (checkingSongs) {
            lookupJob?.cancel()
            return
        }
        val cache = if (releases) releaseCache else songCache
        checkingSongs = true
        lookupJob = scope.launch {
            var found = 0
            var failed = 0
            var checked = 0
            var total = 0
            try {
                val candidates = tracks
                val batches = withContext(Dispatchers.Default) {
                    val todo = candidates.filter {
                        val r = it.recording
                        val missing = if (releases) {
                            (it.genre.isBlank() && (r.genre.isBlank() || r.estimated)) ||
                                (it.year == 0 && r.edition == 0 && r.original == 0)
                        } else r.language.isBlank()
                        missing && !it.isBook && it.artist.isNotBlank() &&
                            it.artist != "Неизвестный исполнитель" && it.durationMs > 0 && it.title.isNotBlank() &&
                            !cache.contains(RecordingLookup.cacheKey(it))
                    }
                    if (releases) todo.groupBy { it.artist.lowercase() }.values.sortedByDescending { it.size }
                    else todo.map { listOf(it) }
                }
                total = batches.sumOf { it.size }
                var pending = 0
                for (batch in batches) {
                    ensureActive()
                    songProgress = "Проверено $checked из $total · найдено $found"
                    val values = try {
                        withContext(Dispatchers.IO) {
                            if (releases) ReleaseLookup.find(batch).mapValues { (_, hit) -> "${hit.year};${hit.genre}" }
                            else mapOf(batch.first().id to RecordingLookup.find(batch.first()))
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        if (++failed >= 3) break
                        continue
                    }
                    failed = 0
                    val edit = cache.edit()
                    for (t in batch) {
                        val value = values[t.id].orEmpty()
                        if (value.isNotEmpty()) found++
                        edit.putString(RecordingLookup.cacheKey(t), value)
                    }
                    edit.apply()
                    checked += batch.size
                    pending += batch.size
                    if (pending >= 50) {
                        tracks = cachedSongs(tracks)
                        pending = 0
                    }
                }
            } finally {
                tracks = cachedSongs(tracks)
                checkingSongs = false
                songProgress = "Проверено $checked из $total · найдено $found" +
                    if (failed >= 3) " · ошибка запроса" else ""
            }
        }
    }

    fun rescan() {
        scanJob?.cancel()
        scanJob = scope.launch {
            val scanned = withContext(Dispatchers.IO) {
                try { Library.scan(app) } catch (_: Exception) { null }
            }
            if (scanned == null) {
                Toast.makeText(app, "Не удалось обновить библиотеку. Проверь доступ к музыке", Toast.LENGTH_LONG).show()
                restoreReady = true
                tryRestore()
                return@launch
            }
            if (onlineOnly) {
                onlineOnly = false
                prefs.edit().putBoolean("online_only", false).apply()
            }
            val parsedSongs = if (parseNames && scanned.isNotEmpty()) {
                withContext(Dispatchers.Default) {
                    try { FileNames.fixAll(scanned) } catch (_: Exception) { scanned }
                }
            } else scanned
            val list = withContext(Dispatchers.Default) { cachedSongs(parsedSongs) }
            val index = withContext(Dispatchers.Default) { LocalIndex(tools.preferredFirst(list)) }
            tracks = list
            restoreReady = true
            ixFor = tracks
            ix = index
            refreshArtistTheme() // библиотека загрузилась позже, чем стал известен играющий трек
            syncDownloads(list)
            tryRestore()
            enrichArtists()
            enrichAlbums()
            if (list.isNotEmpty() && !prefs.getBoolean("aimp_imported", false)) importAimp()
        }
    }

    fun tick() {
        controller?.let { if (it.isPlaying) positionMs = it.currentPosition }
    }

    private fun account(p: Player, stop: Boolean = false) {
        val item = playingItem ?: return
        val id = item.mediaId
        if (!stop) playingDuration = p.duration
        if (!clock.update(android.os.SystemClock.elapsedRealtime(), !stop && p.isPlaying,
                playingDuration, id.startsWith("web:"))) return
        val local = id.toLongOrNull()
        if (local != null) {
            bumpPlay(local)
            tools.logPlay(local)
            remember(Brain.played(brain, local, Brain.bucketNow()))
        } else if (id.startsWith("web:")) webLists.recordPlayed(WebTrack.fromItem(item))
    }

    fun serviceTick(p: Player) {
        if (p !== controller) return
        account(p)
        sound.tick(p)
        automation.tick()
        if (p.playbackState == Player.STATE_ENDED && sleepAfterTrack) {
            sleepAfterTrack = false
            p.pause()
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (p.isPlaying && now - lastSave >= 15_000) {
            lastSave = now
            saveState()
        }
    }

    // ── сохранение и восстановление очереди ──

    fun saveState() {
        val c = controller ?: return
        if (radio != null) return // очередь библиотеки не затираем радиостанцией
        val e = prefs.edit()
        if (c.mediaItemCount == 0) {
            if (savedQueue != null) e.remove("q_ids").remove("q_web").remove("q_idx").remove("q_pos").apply()
            savedQueue = null
            return
        }
        if (savedQueue !== queueIds) {
            val webJson = JSONObject()
            webQueue.forEach { (key, value) -> webJson.put(key, value.toJson()) }
            e.putString("q_ids", queueIds.joinToString(",")).putString("q_web", webJson.toString())
            savedQueue = queueIds
        }
        e
            .putInt("q_idx", c.currentMediaItemIndex)
            .putLong("q_pos", c.currentPosition)
            .putBoolean("q_shuf", c.shuffleModeEnabled)
            .putInt("q_rep", c.repeatMode)
            .apply()
    }

    private fun tryRestore() {
        if (restored) return
        val c = controller ?: return
        if (!restoreReady) return
        restored = true
        if (c.mediaItemCount > 0) return
        val s = prefs.getString("q_ids", null) ?: return
        val byId = tracks.associateBy { it.id }
        val webJson = try { JSONObject(prefs.getString("q_web", null) ?: "{}") } catch (_: Exception) { JSONObject() }
        // в очереди могут быть и локальные треки (число), и онлайн (`web:…`); неизвестное пропускаем
        val ids = s.split(',').filter { it.isNotEmpty() }
        val savedIdx = prefs.getInt("q_idx", 0)
        val items = ArrayList<MediaItem>()
        val available = ArrayList<Int>()
        ids.forEachIndexed { i, key ->
            val item: MediaItem? =
                if (key.startsWith("web:")) {
                    webJson.optJSONObject(key)?.let { WebTrack.fromJson(it) }?.takeIf { it.url.isNotEmpty() }?.toMediaItem()
                } else {
                    key.toLongOrNull()?.let { byId[it] }?.toMediaItem()
                }
            if (item != null) {
                available.add(i)
                items.add(item)
            }
        }
        if (items.isEmpty()) {
            restored = false
            return
        }
        c.shuffleModeEnabled = prefs.getBoolean("q_shuf", false)
        c.repeatMode = prefs.getInt("q_rep", Player.REPEAT_MODE_OFF)
        // у длинной записи место знает сервис (он пишет его и когда приложение закрыто)
        val newIdx = restoreIndex(available, savedIdx)
        val startItem = items[newIdx]
        val startId = startItem.mediaId.toLongOrNull()
        val longPos = if (startId != null && LongPlay.isLongItem(startItem) && LongPlay.get(startId) != null) LongPlay.resumePos(startId) else null
        c.setMediaItems(items, newIdx, longPos ?: if (available[newIdx] == savedIdx) prefs.getLong("q_pos", 0L) else 0L)
        c.prepare()
    }

    // ── очередь ──

    fun queueJump(i: Int) {
        val c = controller ?: return
        if (i !in 0 until c.mediaItemCount) return
        val item = c.getMediaItemAt(i)
        val id = item.mediaId.toLongOrNull()
        c.seekTo(i, if (id != null && LongPlay.isLongItem(item)) LongPlay.resumePos(id) else 0L)
        c.prepare()
        c.play()
    }

    fun queueRemove(i: Int) {
        val c = controller ?: return
        if (i in 0 until c.mediaItemCount) c.removeMediaItem(i)
    }

    /** Убрать из очереди и вернуть действие «Отменить» (null — вернуть будет нечего). */
    fun queueRemoveUndoable(i: Int): (() -> Unit)? {
        val c = controller ?: return null
        if (i !in 0 until c.mediaItemCount) return null
        val id = c.getMediaItemAt(i).mediaId
        // контроллер отдаёт элементы без адреса потока, поэтому для возврата собираем их заново
        val item = webQueue[id]?.toMediaItem()
            ?: id.toLongOrNull()?.let { n -> tracks.firstOrNull { it.id == n } }?.toMediaItem()
        val wasCurrent = i == c.currentMediaItemIndex
        val pos = c.currentPosition
        c.removeMediaItem(i)
        if (item == null) return null
        return {
            controller?.let {
                val at = i.coerceAtMost(it.mediaItemCount)
                it.addMediaItem(at, item)
                if (wasCurrent) {
                    it.seekTo(at, pos)
                    it.prepare()
                }
            }
        }
    }

    fun queueMove(from: Int, to: Int) {
        val c = controller ?: return
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount && from != to) {
            c.moveMediaItem(from, to)
        }
    }

    // ── таймер сна ──

    fun startSleep(minutes: Int) {
        cancelSleep()
        val ms = minutes * 60_000L
        sleepEndsAt = System.currentTimeMillis() + ms
        sleepJob = scope.launch {
            delay(ms)
            sleepEndsAt = 0L
            val c = controller
            if (c != null) {
                for (i in 1..15) {
                    sound.sleep(1f - i / 15f)
                    delay(200)
                }
                c.pause()
                sound.sleep(1f)
            }
        }
    }

    /** Дата «ночи»: с 23:00 до 05:00, после полуночи это ещё вчерашняя дата. Днём пусто. */
    private fun nightKey(): String {
        val cal = java.util.Calendar.getInstance()
        val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
        if (h in 5..22) return ""
        if (h < 5) cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        return "%04d%02d%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }

    /** Показывать ли «Уже поздно, включить таймер сна?»: ночью, музыка играет, таймера нет, за эту ночь ещё не предлагали. */
    fun lateSleepHintVisible(): Boolean {
        val key = nightKey()
        return key.isNotEmpty() && isPlaying && sleepEndsAt == 0L && !sleepAfterTrack && key != lateHintNight
    }

    /** Подсказку приняли или закрыли: до следующей ночи не показываем. */
    fun dismissLateSleepHint() {
        val key = nightKey()
        if (key.isEmpty()) return
        lateHintNight = key
        prefs.edit().putString("late_hint_night", key).apply()
    }

    /** «Исполнитель — Название» следующего трека очереди. null: следующего нет или он заранее неизвестен (радио, перемешивание, повтор одного). */
    fun upNextLabel(): String? {
        if (radio != null || shuffle || repeat == Player.REPEAT_MODE_ONE) return null
        val ids = queueIds
        val i = queueIndex
        val next = when {
            i + 1 in ids.indices -> i + 1
            repeat == Player.REPEAT_MODE_ALL && ids.size > 1 -> 0
            else -> return null
        }
        val id = ids[next]
        val artist: String
        val title: String
        if (id.startsWith("web:")) {
            val w = webQueue[id] ?: return null
            artist = w.artist
            title = w.title
        } else {
            val n = id.toLongOrNull() ?: return null
            val t = tracks.firstOrNull { it.id == n } ?: return null
            artist = t.artist
            title = t.title
        }
        return if (artist.isBlank() || artist == "Неизвестный исполнитель") title else "$artist — $title"
    }

    fun sleepAfterCurrent() {
        cancelSleep()
        sleepAfterTrack = true
    }

    fun cancelSleep() {
        sleepJob?.cancel()
        sleepJob = null
        sleepEndsAt = 0L
        sleepAfterTrack = false
        sound.sleep(1f)
    }

    // ── воспроизведение ──

    /** Играть трек t; очередью становится list (если очередь уже такая же — просто переход к треку). */
    fun play(t: Track, list: List<Track>, src: Detail? = null, exact: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        stopPreview(false)
        updateSource(src)
        val q = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        val ids = list.map { it.id.toString() }
        // exact — нужен именно этот порядок (после смены сортировки)
        val same = q == ids
        if (exact) c.shuffleModeEnabled = false
        if (same) {
            val idx = q.indexOf(t.id.toString())
            if (idx >= 0) {
                // длинную запись, которая уже играет, не перематываем: нажатие на неё просто продолжает
                if (!(idx == c.currentMediaItemIndex && t.isLong)) c.seekTo(idx, startAt(t))
                c.prepare()
                c.play()
                return
            }
        }
        val start = list.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
        c.setMediaItems(list.map { it.toMediaItem() }, start, startAt(list[start]))
        c.prepare()
        c.play()
    }

    fun playList(list: List<Track>, shuffleOn: Boolean, src: Detail? = null, fixed: Boolean = false, rule: SmartFilter? = null) {
        val c = controller ?: return
        if (list.isEmpty()) return
        stopPreview(false)
        updateSource(src)
        fixedQueue = fixed
        waveRule = rule
        prefs.edit().putString("wave_rule",rule?.json("")?.toString()).putBoolean("fixed_queue",fixed).apply()
        c.shuffleModeEnabled = shuffleOn
        val start = if (shuffleOn) list.indices.random() else 0
        c.setMediaItems(list.map { it.toMediaItem() }, start, startAt(list[start]))
        c.prepare()
        c.play()
    }

    // ── интернет-радио ──

    fun playRadio(s: Station) {
        val c = controller ?: return
        stopPreview(false)
        val md = MediaMetadata.Builder().setTitle(s.name).setArtist(s.info)
        if (s.favicon.startsWith("http")) md.setArtworkUri(Uri.parse(s.favicon))
        val item = MediaItem.Builder()
            .setMediaId("radio:" + s.id)
            .setUri(s.url)
            .setMediaMetadata(md.build())
            .build()
        c.setMediaItem(item)
        c.prepare()
        c.play()
        updateSource(null)
        scope.launch(Dispatchers.IO) { RadioApi.registerClick(s.id) }
    }

    // ── онлайн-музыка (SoundCloud, YouTube) ──

    /**
     * Играть онлайн-трек номер start; очередью становится весь переданный список (например, результаты поиска).
     * Треки, которые уже есть на устройстве, играют своим файлом, а не из сети; записи без ссылки и без файла пропускаются.
     */
    fun playWeb(list: List<WebTrack>, start: Int) {
        val c = controller ?: return
        if (list.isEmpty()) return
        val from = start.coerceIn(0, list.lastIndex)
        val items = ArrayList<MediaItem>(list.size)
        val locs = ArrayList<Track?>(list.size)
        var at = -1
        for ((i, w) in list.withIndex()) {
            val loc = localFor(w)
            val item = when {
                loc != null -> loc.toMediaItem()
                w.url.isNotBlank() -> w.toMediaItem()
                else -> continue
            }
            if (at < 0 && i >= from) at = items.size
            items.add(item)
            locs.add(loc)
        }
        if (items.isEmpty()) {
            Toast.makeText(app, "Этот трек не найден на устройстве", Toast.LENGTH_SHORT).show()
            return
        }
        if (at < 0) at = items.lastIndex // выбранный и все после него играть нечем: берём последний из того, что есть
        stopPreview(false)
        updateSource(null)
        c.shuffleModeEnabled = false
        c.setMediaItems(items, at, locs[at]?.let { startAt(it) } ?: 0L)
        c.prepare()
        c.play()
    }

    /** Добавить онлайн-трек в очередь: next = true — сразу после играющего, иначе в конец. Если ничего не играет, просто запускает. */
    fun enqueueWeb(w: WebTrack, next: Boolean) {
        val c = controller ?: return
        val item = localFor(w)?.toMediaItem() ?: w.takeIf { it.url.isNotBlank() }?.toMediaItem()
        if (item == null) {
            Toast.makeText(app, "Этот трек не найден на устройстве", Toast.LENGTH_SHORT).show()
            return
        }
        if (c.mediaItemCount == 0 || radio != null) {
            playWeb(listOf(w), 0)
            return
        }
        val at = if (next) c.currentMediaItemIndex + 1 else c.mediaItemCount
        c.addMediaItem(at.coerceAtMost(c.mediaItemCount), item)
        Toast.makeText(app, if (next) "Сыграет следующим" else "Добавлено в очередь", Toast.LENGTH_SHORT).show()
    }

    private fun loadRadioFavs(): List<Station> {
        val s = prefs.getString("radio_fav", null) ?: return emptyList()
        return try {
            val arr = JSONArray(s)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Station(
                    o.getString("id"), o.getString("n"), o.getString("u"),
                    o.optString("t"), o.optString("c"), o.optString("k"),
                    o.optInt("b"), o.optString("f")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleRadioFav(s: Station) {
        radioFavs = if (radioFavs.any { it.id == s.id }) radioFavs.filter { it.id != s.id } else radioFavs + s
        val arr = JSONArray()
        radioFavs.forEach { st ->
            arr.put(
                JSONObject()
                    .put("id", st.id).put("n", st.name).put("u", st.url)
                    .put("t", st.tags).put("c", st.country).put("k", st.codec)
                    .put("b", st.bitrate).put("f", st.favicon)
            )
        }
        prefs.edit().putString("radio_fav", arr.toString()).apply()
    }

    // ── 30-секундные отрывки (отдельный проигрыватель, очередь основного плеера не трогаем) ──

    fun previewVariant(track: WebTrack) {
        val local = if (track.isLocalOnly) localIndex().byId(track.localId) ?: return else null
        val sourceKey = if (local == null) track.url else "file:" + local.id
        if (sourceKey.isBlank()) return
        if (previewUrl == sourceKey) { stopPreview(true); return }
        if (previewUrl != null) releasePreviewPlayer() else resumeAfterPreview = controller?.isPlaying == true
        controller?.pause()
        previewUrl = sourceKey
        previewLoading = true
        try {
            val http = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            val upstream = androidx.media3.datasource.ResolvingDataSource.Factory(
                androidx.media3.datasource.DefaultDataSource.Factory(app, http), WebResolver())
            val player = androidx.media3.exoplayer.ExoPlayer.Builder(app)
                .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(WebCacheSource.Factory(app, upstream)))
                .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
                .setHandleAudioBecomingNoisy(true).build()
            variantPlayer = player
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (variantPlayer !== player) return
                    previewLoading = state == Player.STATE_BUFFERING
                    if (state == Player.STATE_ENDED) stopPreview(true)
                }
                override fun onPlayerError(error: PlaybackException) {
                    if (variantPlayer !== player) return
                    Toast.makeText(app, "Не удалось прослушать вариант", Toast.LENGTH_SHORT).show()
                    stopPreview(true)
                }
            })
            player.setMediaItem((local?.toMediaItem() ?: track.toMediaItem()).buildUpon()
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(30_000).build()).build())
            player.prepare()
            player.play()
        } catch (_: Exception) { stopPreview(true) }
    }

    fun stopVariantPreview() {
        if (variantPlayer != null) stopPreview(true)
    }

    fun togglePreview(url: String) {
        if (previewUrl == url) {
            stopPreview(true)
            return
        }
        if (previewUrl != null) releasePreviewPlayer() else resumeAfterPreview = controller?.isPlaying == true
        controller?.pause()
        previewUrl = url
        previewLoading = true
        val m = MediaPlayer()
        previewPlayer = m
        try {
            m.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            m.setDataSource(url)
            m.setOnPreparedListener { pl ->
                if (previewPlayer === pl) {
                    previewLoading = false
                    pl.start()
                }
            }
            m.setOnCompletionListener { pl ->
                if (previewPlayer === pl) stopPreview(true)
            }
            m.setOnErrorListener { _, _, _ ->
                if (previewPlayer === m) {
                    Toast.makeText(app, "Не удалось воспроизвести отрывок", Toast.LENGTH_SHORT).show()
                    stopPreview(true)
                }
                true
            }
            m.prepareAsync()
        } catch (e: Exception) {
            stopPreview(true)
        }
    }

    /** Выключить отрывок. resume = true — вернуть основную музыку, если она играла до отрывка. */
    fun stopPreview(resume: Boolean) {
        val had = previewUrl != null
        releasePreviewPlayer()
        previewUrl = null
        previewLoading = false
        if (had && resume && resumeAfterPreview) controller?.play()
        resumeAfterPreview = false
    }

    private fun releasePreviewPlayer() {
        val variant = variantPlayer
        variantPlayer = null
        variant?.release()
        val m = previewPlayer
        previewPlayer = null
        if (m != null) {
            try { m.release() } catch (_: Exception) {}
        }
    }

    fun resume() {
        val c = controller ?: return
        stopPreview(false)
        if (c.mediaItemCount == 0) playList(tracks, false) else c.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun next() {
        val c = controller ?: return
        if (radio != null) return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem()
    }

    fun prev() {
        if (radio != null) return
        controller?.seekToPrevious()
    }

    /** С какого места начинать трек: длинная запись продолжается с остановки, остальное с начала. */
    private fun startAt(t: Track): Long = if (t.isLong) LongPlay.resumePos(t.id) else 0L

    fun skipBack() {
        controller?.seekBack()
    }

    fun skipForward() {
        controller?.seekForward()
    }

    /** Скорость длинной записи (0.5–3×); запоминается для неё и становится скоростью по умолчанию. */
    fun changeSpeed(v: Float) {
        val c = controller ?: return
        val id = currentId ?: return
        if (!longNow) return
        val s = v.coerceIn(0.5f, 3f)
        LongPlay.setSpeed(id, s)
        c.setPlaybackSpeed(s)
    }

    /** «Продолжить»: у книги в очередь встают все её главы по порядку, играет та, на которой остановились. */
    fun resumeLong(t: Track) {
        val chapters = if (t.isBook && t.folder.isNotEmpty()) {
            tracks.filter { it.folder == t.folder }
                .sortedWith(compareBy<Track>({ it.trackNo }, { naturalKey(it.title) }))
        } else emptyList()
        play(t, chapters.ifEmpty { listOf(t) })
    }

    /** «Глава 2» раньше «Глава 10»: числа в названии сравниваются как числа. */
    private fun naturalKey(s: String): String =
        Regex("\\d+").replace(s.lowercase()) { it.value.padStart(8, '0') }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        positionMs = ms
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Поставить трек следующим в очереди (если его там нет — добавить). */
    fun playNext(t: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        val cur = c.currentMediaItemIndex
        val from = (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == t.id.toString() }
        if (from == null) {
            c.addMediaItem(cur + 1, t.toMediaItem())
            return
        }
        if (from == cur) return
        val to = if (from < cur) cur else cur + 1
        if (from != to) c.moveMediaItem(from, to)
    }

    /**
     * Выбранные треки: сразу после текущего (next) или в конец очереди. Уже стоящие в очереди переезжают.
     * Если очереди нет или играет радио, выбранное просто начинает играть.
     */
    fun queueMany(list: List<Track>, next: Boolean) {
        val c = controller ?: return
        if (list.isEmpty()) return
        if (radio != null || c.mediaItemCount == 0) {
            playList(list, false)
            return
        }
        val curId = c.currentMediaItem?.mediaId
        val add = list.filter { it.id.toString() != curId }
        if (add.isEmpty()) return
        val ids = add.map { it.id.toString() }.toHashSet()
        // идём с конца и убираем непрерывными кусками, чтобы не слать плееру тысячи команд
        val cur = c.currentMediaItemIndex
        var i = c.mediaItemCount - 1
        var end = -1
        while (i >= -1) {
            val hit = i >= 0 && i != cur && c.getMediaItemAt(i).mediaId in ids
            if (hit && end < 0) end = i + 1
            if (!hit && end >= 0) {
                c.removeMediaItems(i + 1, end)
                end = -1
            }
            i--
        }
        val items = add.map { it.toMediaItem() }
        if (next) c.addMediaItems(c.currentMediaItemIndex + 1, items) else c.addMediaItems(items)
    }

    fun changeShowTranslation(on: Boolean) {
        showTranslation = on
        prefs.edit().putBoolean("show_tr", on).apply()
    }

    // ── импорт плейлистов из AIMP ──

    private class ImpList(val name: String, val ids: List<Long>)
    private class ImpResult(val lists: List<ImpList>, val fav: Set<Long>, val matched: Int, val total: Int)

    private fun readAimp(ts: List<Track>): ImpResult {
        val root = JSONObject(app.assets.open("aimp_playlists.json").bufferedReader().use { it.readText() })
        val volsArr = root.getJSONArray("vols")
        val vols = (0 until volsArr.length()).map { volsArr.getString(it).lowercase() }
        val files = root.getJSONArray("files")
        val byKey = HashMap<String, Long>(ts.size * 2)
        val byRel = HashMap<String, Long>(ts.size * 2)
        for (t in ts) {
            byKey[t.pathKey] = t.id
            byRel[t.pathKey.substringAfter('|')] = t.id
        }
        val resolved = LongArray(files.length()) { -1L }
        for (i in resolved.indices) {
            val s = files.getString(i)
            val vol = vols[s.substringBefore('|').toInt()]
            val rel = Normalizer.normalize(s.substringAfter('|'), Normalizer.Form.NFC).lowercase()
            resolved[i] = byKey["$vol|$rel"] ?: byRel[rel] ?: -1L
        }
        fun ids(arr: JSONArray): List<Long> =
            (0 until arr.length()).map { resolved[arr.getInt(it)] }.filter { it >= 0 }.distinct()

        val listsArr = root.getJSONArray("lists")
        val lists = (0 until listsArr.length()).map { i ->
            val o = listsArr.getJSONObject(i)
            ImpList(o.getString("n"), ids(o.getJSONArray("t")))
        }
        return ImpResult(lists, ids(root.getJSONArray("fav")).toSet(), resolved.count { it >= 0 }, resolved.size)
    }

    /** Создаёт плейлисты из экспорта AIMP (файл aimp_playlists.json в приложении). Книги туда не входят. */
    internal var aimpReview by mutableStateOf<String?>(null)
        private set
    private var applyImport: (() -> Unit)? = null
    internal fun finishImport(apply: Boolean) {
        val commit = applyImport
        applyImport = null
        aimpReview = null
        if (apply) commit?.invoke()
    }

    fun importAimp(review: Boolean = false) {
        val ts = tracks
        if (ts.isEmpty()) return
        scope.launch {
            val res = try {
                withContext(Dispatchers.Default) { readAimp(ts) }
            } catch (e: Exception) {
                Toast.makeText(app, "Не удалось прочитать плейлисты AIMP", Toast.LENGTH_LONG).show()
                return@launch
            }
            if (res.matched == 0) {
                Toast.makeText(app, "Плейлисты AIMP: треки на телефоне не найдены", Toast.LENGTH_LONG).show()
                return@launch
            }
            if (ts !== tracks) { tools.notice("Библиотека изменилась. Обнови проверку."); return@launch }
            val before = playlists
            val stars = favorites
            val existing = before.map { it.name.lowercase() }.toSet()
            var mergedLists = before
            var additions = 0
            val old = prefs.getStringSet("aimp_seen", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
            if (prefs.getBoolean("aimp_imported", false)) {
                val source = res.lists.associateBy { it.name.lowercase() }
                mergedLists = before.map { pl ->
                    val raw = source[pl.name.lowercase()] ?: return@map pl
                    val merged = newAimpIds(pl.trackIds, old, raw.ids)
                    additions += merged.size - pl.trackIds.size
                    pl.copy(trackIds = merged)
                }
            }
            val base = System.currentTimeMillis()
            val add = res.lists
                .filter { it.ids.isNotEmpty() && it.name.lowercase() !in existing }
                .mapIndexed { i, l -> Playlist(base + i, l.name, l.ids) }
            val freshFav = res.fav - old - stars
            val note = "Найдено ${res.matched} из ${res.total}. Новых списков ${add.size}, дополнений $additions, новых избранных ${freshFav.size}."
            fun applyChanges() {
                if (before !== playlists || stars != favorites || ts !== tracks) {
                    tools.notice("Списки изменились. Проверь импорт ещё раз.")
                    return
                }
                playlists = mergedLists + add
                savePlaylists()
                saveFavorites(stars + freshFav)
                prefs.edit().putStringSet("aimp_seen", (old + res.lists.flatMap { it.ids } + res.fav).map { it.toString() }.toSet())
                    .putBoolean("aimp_imported", true).apply()
                tools.notice(note)
            }
            if (review) {
                applyImport = { applyChanges() }
                aimpReview = note + if (old.isEmpty()) " При первом обновлении могут вернуться удалённые вручную треки." else ""
            } else applyChanges()
        }
    }

    fun setOnlineCovers(on: Boolean) {
        Online.coversEnabled = on
        prefs.edit().putBoolean("online_covers", on).apply()
    }

    // ── статистика прослушиваний ──

    private fun bumpPlay(id: Long) {
        val old = stats[id]
        stats = stats + (id to PlayStat((old?.count ?: 0) + 1, System.currentTimeMillis()))
        saveStats()
    }

    internal fun mergeBackup(b: RestoredLibrary) {
        val combined = playlists.toMutableList()
        val listMap = mutableMapOf<Long, Long>()
        for (pl in b.playlists) {
            val index = combined.indexOfFirst { it.name.equals(pl.name, true) }
            if (index < 0) {
                var key = pl.id
                while (combined.any { it.id == key }) key++
                combined.add(pl.copy(id = key))
                listMap[pl.id] = key
            } else {
                val old = combined[index]
                combined[index] = old.copy(trackIds = (old.trackIds + pl.trackIds).distinct())
                listMap[pl.id] = old.id
            }
        }
        playlists = combined
        savePlaylists()
        saveFavorites(favorites + b.favorites)
        stats = stats + b.stats.mapValues { (id, item) ->
            val old = stats[id]
            PlayStat(maxOf(old?.count ?: 0, item.count), maxOf(old?.last ?: 0, item.last))
        }
        saveStats()
        val past = b.brain
        remember(brain.copy(
            history = (brain.history + past.history.filterNot { it in brain.history }).take(Brain.HISTORY_MAX),
            blockedTracks = brain.blockedTracks + past.blockedTracks,
            blockedArtists = brain.blockedArtists + past.blockedArtists,
            skips = past.skips + brain.skips, buckets = past.buckets + brain.buckets
        ))
        LongPlay.merge(b.positions)
        webLists.mergeImported(b.web)
        tools.restore(b.tools, listMap, b.paths,b.ids)
        if (!onlineOnly) rescan()
    }

    private fun saveStats() {
        val o = JSONObject()
        stats.forEach { (k, v) -> o.put(k.toString(), JSONArray().put(v.count).put(v.last)) }
        prefs.edit().putString("stats", o.toString()).apply()
    }

    private fun loadStats(): Map<Long, PlayStat> = try {
        val s = prefs.getString("stats", null)
        if (s == null) {
            emptyMap()
        } else {
            val o = JSONObject(s)
            val m = HashMap<Long, PlayStat>()
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                m[k.toLong()] = PlayStat(a.getInt(0), a.getLong(1))
            }
            m
        }
    } catch (e: Exception) {
        emptyMap()
    }

    // ── данные об исполнителях (MusicBrainz) ──

    private fun loadArtistMeta(): Map<String, ArtistMeta> = try {
        val f = File(app.filesDir, "artists.json")
        if (!f.exists()) {
            emptyMap()
        } else {
            val o = JSONObject(f.readText())
            val ver = o.optInt("__v", 1)
            val m = HashMap<String, ArtistMeta>()
            for (k in o.keys()) {
                if (k == "__v") continue
                val e = o.getJSONObject(k)
                val tags = e.getJSONArray("t")
                val meta = ArtistMeta(
                    e.getString("c"), e.getString("k"),
                    (0 until tags.length()).map { tags.getString(it) },
                    e.getInt("b"), e.getBoolean("f")
                )
                // старый поиск был строже: ненайденных ищем заново
                if (ver < 2 && !meta.found) continue
                m[k] = meta
            }
            m
        }
    } catch (e: Exception) {
        emptyMap()
    }

    private fun saveArtistMeta() {
        try {
            val o = JSONObject()
            o.put("__v", 2)
            artistMeta.forEach { (k, v) ->
                val tags = JSONArray()
                v.tags.forEach { tags.put(it) }
                o.put(k, JSONObject().put("c", v.country).put("k", v.kind).put("t", tags).put("b", v.begin).put("f", v.found))
            }
            File(app.filesDir, "artists.json").writeText(o.toString())
        } catch (_: Exception) {
        }
    }

    /** Ручное заполнение данных об исполнителе. */
    fun saveArtistManual(name: String, kind: String, countryCode: String, genre: String) {
        val tags = if (genre.isBlank()) emptyList() else listOf(genre.trim())
        artistMeta = artistMeta + (name.lowercase() to ArtistMeta(countryCode, kind, tags, 0, true))
        saveArtistMeta()
    }

    /** Повторить поиск для исполнителей, по которым ничего не нашлось. */
    fun retryMissing() {
        artistMeta = artistMeta.filter { it.value.found }
        saveArtistMeta()
        enrichArtists()
    }

    fun changeArtistLookup(on: Boolean) {
        artistLookup = on
        ArtistWeb.enabled = on
        prefs.edit().putBoolean("artist_lookup", on).apply()
        if (!on) {
            enrichJob?.cancel()
            albumJob?.cancel()
        } else {
            enrichArtists()
            enrichAlbums()
        }
    }

    fun changeParseNames(on: Boolean) {
        parseNames = on
        prefs.edit().putBoolean("parse_names", on).apply()
        rescan()
    }

    /**
     * Дозаполнение пустых тегов «жанр» и «год»: для альбомов, где в файлах их нет, ищет в Deezer и MusicBrainz.
     * Теги в файлах не меняются — найденное хранится в приложении и учитывается в «Подборке по фильтрам».
     */
    fun enrichAlbums() {
        if (!artistLookup || albumJob?.isActive == true) return
        val now = System.currentTimeMillis()
        val need = LinkedHashMap<String, Track>()
        for (t in tracks) {
            if (t.isBook || t.album == "Неизвестный альбом" || t.albumArtist == "Неизвестный исполнитель") continue
            val noGenre = normGenres(t.genre).isEmpty()
            val noYear = t.year !in 1900..2100 && yearFromPath(t.folder) == 0
            if (!noGenre && !noYear) continue
            need.putIfAbsent(albumKey(t), t)
        }
        // ранее не найденные пробуем снова не чаще раза в 30 дней
        val todo: List<Pair<String, Track>> = need.entries
            .filter { e ->
                val m = albumMeta[e.key]
                m == null || (!m.found && now - m.at > 30L * 86_400_000L)
            }
            .map { it.key to it.value }
        albumTotal = need.size
        albumDone = need.size - todo.size
        if (todo.isEmpty()) return
        albumActive = true
        albumJob = scope.launch {
            var fails = 0
            try {
                for ((key, t) in todo) {
                    try {
                        val m = AlbumWeb.lookup(t.albumArtist, t.album)
                        albumMeta = albumMeta + (key to m)
                        albumDone++
                        fails = 0
                        if (albumDone % 10 == 0) AlbumWeb.save(app, albumMeta)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: java.io.IOException) {
                        fails++
                        if (fails >= 6) break
                        delay(5000)
                        continue
                    } catch (e: Exception) {
                        albumMeta = albumMeta + (key to AlbumMeta(emptyList(), 0, false, System.currentTimeMillis()))
                        albumDone++
                    }
                    delay(200)
                }
            } finally {
                albumActive = false
                AlbumWeb.save(app, albumMeta)
            }
        }
    }

    /** Фоновая загрузка данных об исполнителях (не чаще 1 запроса в секунду). */
    fun enrichArtists() {
        if (!artistLookup || enrichJob?.isActive == true) return
        val counts = HashMap<String, Int>()
        for (t in tracks) {
            if (t.isBook) continue
            for (nm in listOf(artistOf(t), primaryArtist(t.albumArtist))) {
                if (nm.isNotEmpty() && nm != "Неизвестный исполнитель") counts[nm] = (counts[nm] ?: 0) + 1
            }
        }
        val all = counts.keys.toList()
        // сначала исполнители с наибольшим числом треков
        val todo = all.filter { it.lowercase() !in artistMeta }.sortedByDescending { counts[it] ?: 0 }
        enrichTotal = all.size
        enrichDone = all.size - todo.size
        if (todo.isEmpty()) return
        enrichError = ""
        enrichActive = true
        enrichJob = scope.launch {
            var fails = 0
            try {
                for (n in todo) {
                    try {
                        val m = Online.artistInfo(n)
                        artistMeta = artistMeta + (n.lowercase() to m)
                        enrichDone++
                        fails = 0
                        enrichError = ""
                        if (enrichDone % 5 == 0) saveArtistMeta()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: java.io.IOException) {
                        fails++
                        enrichError = e.message ?: "нет сети"
                        if (fails >= 6) break
                        delay(5000)
                        continue
                    } catch (e: Exception) {
                        artistMeta = artistMeta + (n.lowercase() to ArtistMeta("", "", emptyList(), 0, false))
                        enrichDone++
                    }
                    delay(1100)
                }
            } finally {
                enrichActive = false
                saveArtistMeta()
            }
        }
    }

    // ── избранное ──

    internal val allFavorites by androidx.compose.runtime.derivedStateOf {
        matchVersion
        waveFavorites()
    }

    fun toggleFav(t: Track) {
        if (t.id !in allFavorites) {
            saveFavorites(favorites + t.id)
            return
        }
        val fav = webLists.lists.firstOrNull { it.id == WebPlaylistStore.FAV_ID }
        val web = fav?.tracks.orEmpty()
        val kept = web.filterNot { localFor(it)?.id == t.id }
        if (kept.size != web.size) webLists.setTracks(WebPlaylistStore.FAV_ID,kept)
        saveFavorites(favorites - t.id)
    }

    /** Всех выбранных в избранное; если все уже там — убрать (тогда возвращается «Отменить»). */
    fun toggleFavMany(ids: Set<Long>): (() -> Unit)? {
        val remove = ids.all { it in allFavorites }
        if (!remove) {
            saveFavorites(favorites + ids)
            return null
        }
        val local = favorites.intersect(ids)
        val favId = WebPlaylistStore.FAV_ID
        val before = webLists.lists.firstOrNull { it.id == favId }?.tracks.orEmpty()
        val kept = before.filterNot { localFor(it)?.id in ids }
        if (before.size != kept.size) webLists.setTracks(favId,kept)
        saveFavorites(favorites - ids)
        return {
            saveFavorites(favorites + local)
            val cur = webLists.lists.firstOrNull { it.id == favId }?.tracks.orEmpty()
            if (before.size != kept.size) webLists.setTracks(favId,(before+cur).distinctBy { it.url })
        }
    }

    private fun saveFavorites(set: Set<Long>) {
        favorites = set
        prefs.edit().putStringSet("fav", set.map { it.toString() }.toSet()).apply()
    }

    // ── плейлисты ──

    private fun loadPlaylists(): List<Playlist> {
        val s = prefs.getString("playlists", null) ?: return emptyList()
        return try {
            val arr = JSONArray(s)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ids = o.getJSONArray("t")
                Playlist(o.getLong("id"), o.getString("n"), (0 until ids.length()).map { ids.getLong(it) })
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun savePlaylists() {
        val arr = JSONArray()
        playlists.forEach { p ->
            val ids = JSONArray()
            p.trackIds.forEach { ids.put(it) }
            arr.put(JSONObject().put("id", p.id).put("n", p.name).put("t", ids))
        }
        prefs.edit().putString("playlists", arr.toString()).apply()
    }

    fun createPlaylist(name: String, first: Track? = null): Long {
        val id = System.currentTimeMillis()
        val n = name.trim().ifEmpty { "Плейлист" }
        playlists = playlists + Playlist(id, n, listOfNotNull(first?.id))
        savePlaylists()
        return id
    }

    fun createPlaylistWith(name: String, ids: List<Long>): Long {
        val id = System.currentTimeMillis()
        playlists = playlists + Playlist(id, name.trim().ifEmpty { "Подборка" }, ids.distinct())
        savePlaylists()
        return id
    }

    fun renamePlaylist(id: Long, name: String) {
        playlists = playlists.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }
        savePlaylists()
    }

    fun deletePlaylist(id: Long) {
        playlists = playlists.filter { it.id != id }
        savePlaylists()
    }

    fun addToPlaylist(id: Long, t: Track) {
        playlists = playlists.map {
            if (it.id == id && t.id !in it.trackIds) it.copy(trackIds = it.trackIds + t.id) else it
        }
        savePlaylists()
    }

    fun movePlaylistTrack(id: Long, t: Track, delta: Int) {
        playlists = playlists.map { p ->
            if (p.id != id) {
                p
            } else {
                val l = p.trackIds.toMutableList()
                val i = l.indexOf(t.id)
                val j = i + delta
                if (i < 0 || j !in l.indices) {
                    p
                } else {
                    l.removeAt(i)
                    l.add(j, t.id)
                    p.copy(trackIds = l)
                }
            }
        }
        savePlaylists()
    }

    fun removeFromPlaylist(id: Long, t: Track) {
        playlists = playlists.map {
            if (it.id == id) it.copy(trackIds = it.trackIds.filter { x -> x != t.id }) else it
        }
        savePlaylists()
    }

    fun addManyToPlaylist(id: Long, ids: List<Long>) {
        playlists = playlists.map { p ->
            if (p.id != id) p else {
                val have = p.trackIds.toHashSet()
                p.copy(trackIds = p.trackIds + ids.filter { it !in have })
            }
        }
        savePlaylists()
    }

    private fun setPlaylistTracks(id: Long, list: List<Long>) {
        playlists = playlists.map { if (it.id == id) it.copy(trackIds = list) else it }
        savePlaylists()
    }

    fun removeFromPlaylistUndoable(id: Long, ids: Set<Long>): (() -> Unit)? {
        val old = playlists.firstOrNull { it.id == id }?.trackIds ?: return null
        val gone = old.withIndex().filter { it.value in ids }
        if (gone.isEmpty()) return null
        setPlaylistTracks(id, old.filter { it !in ids })
        return {
            val now = playlists.firstOrNull { it.id == id }?.trackIds?.toMutableList()
            if (now != null) {
                val present = now.toHashSet()
                gone.forEach { (i, t) -> if (t !in present) now.add(i.coerceAtMost(now.size), t) }
                setPlaylistTracks(id, now)
            }
        }
    }

    fun deletePlaylistUndoable(id: Long): (() -> Unit)? {
        val i = playlists.indexOfFirst { it.id == id }
        if (i < 0) return null
        val p = playlists[i]
        deletePlaylist(id)
        return {
            playlists = playlists.toMutableList().also { it.add(i.coerceAtMost(it.size), p) }
            savePlaylists()
        }
    }
}
