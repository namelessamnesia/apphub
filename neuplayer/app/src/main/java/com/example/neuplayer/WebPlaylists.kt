package com.example.neuplayer
import androidx.compose.material.icons.rounded.*

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Плейлист из онлайн-треков: собран по ссылке на Spotify, Apple Music и т.п. из бесплатных источников (или это плейлист SoundCloud/YouTube как есть). */
data class WebPlaylist(
    val id: Long,
    val name: String,
    /** Откуда список: Spotify, Apple Music, SoundCloud… */
    val service: String,
    val link: String,
    val tracks: List<WebTrack>,
    /** Что не нашлось в бесплатных источниках («Исполнитель — Название»). */
    val skipped: List<String>,
    /**
     * Что из ссылки уже разобрано (строка «Исполнитель — Название» или адрес трека). По нему «Обновить из ссылки» находит только
     * новые треки и не возвращает те, что убрали руками. У плейлистов, созданных раньше, пусто: тогда сверяется по названиям.
     */
    val src: List<String> = emptyList()
)

/** Ход импорта: живёт в хранилище, поэтому окно можно закрыть, а импорт продолжится. */
class ImportJob {
    var running by mutableStateOf(false)
    var phase by mutableStateOf("")
    var done by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)
    var found by mutableIntStateOf(0)
    /** Сколько из найденных нашлось в своей библиотеке (в сети их искать не пришлось). */
    var local by mutableIntStateOf(0)
    var error by mutableStateOf("")
    /** Итог «Обновить из ссылки»: «Добавлено 5 новых» или «Новых треков нет». */
    var note by mutableStateOf("")
    var result by mutableStateOf<WebPlaylist?>(null)
    internal var handle: Job? = null

    /** Убрать итог прошлого импорта (если сейчас ничего не идёт). */
    fun clearFinished() {
        if (running) return
        error = ""
        note = ""
        result = null
        phase = ""
        done = 0
        total = 0
        found = 0
        local = 0
    }
}

/** Сохранённые онлайн-плейлисты (файл `web_playlists.json`) и запуск импорта. */
class WebPlaylistStore(ctx: Context) {
    private val file = File(ctx.filesDir, "web_playlists.json")
    private val prefs = ctx.getSharedPreferences("web_import", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Ищет трек в своей библиотеке (задаёт плеер): найденное играет файлом, а в сети не ищется. */
    var localLookup: ((ImportItem) -> Track?)? = null

    val allSources = listOf(WebSource.SOUNDCLOUD, WebSource.BANDCAMP, WebSource.YOUTUBE, WebSource.AUDIUS)
    val importJob = ImportJob()

    var lists by mutableStateOf(load())
        private set

    private fun load(): List<WebPlaylist> = try {
        if (!file.exists()) emptyList()
        else {
            decodeLists(JSONArray(file.readText()))
        }
    } catch (_: Exception) { emptyList() }

    internal fun decodeLists(arr: JSONArray): List<WebPlaylist> =
        (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val tr = o.optJSONArray("tracks") ?: JSONArray()
                val sk = o.optJSONArray("skipped") ?: JSONArray()
                val sc = o.optJSONArray("src") ?: JSONArray()
                WebPlaylist(
                    o.optLong("id"), o.optString("name"), o.optString("svc"), o.optString("link"),
                    (0 until tr.length()).mapNotNull { j -> tr.optJSONObject(j)?.let { WebTrack.fromJson(it) } },
                    (0 until sk.length()).map { sk.optString(it) },
                    (0 until sc.length()).map { sc.optString(it) }
                )
        }

    internal fun mergeImported(add: List<WebPlaylist>) {
        val out = lists.toMutableList()
        for (p in add) {
            val i = out.indexOfFirst { cur -> cur.id == p.id && (isSpecial(p.id) || cur.name == p.name) }
            if (i < 0) {
                var key = p.id
                while (out.any { it.id == key }) key++
                out.add(p.copy(id = key))
            } else {
                val prev = out[i]
                val combined = (prev.tracks + p.tracks).distinctBy { it.url.ifBlank { "file:" + it.localId } }
                out[i] = prev.copy(tracks = if (p.id == RECENT_ID) combined.take(RECENT_MAX) else combined)
            }
        }
        commit(out)
    }

    internal fun encodeLists(all: List<WebPlaylist>): JSONArray {
        val arr = JSONArray()
        for (p in all) {
            arr.put(
                JSONObject().put("id", p.id).put("name", p.name).put("svc", p.service).put("link", p.link)
                    .put("tracks", JSONArray().also { a -> p.tracks.forEach { a.put(it.toJson()) } })
                    .put("skipped", JSONArray().also { a -> p.skipped.forEach { a.put(it) } })
                    .put("src", JSONArray().also { a -> p.src.forEach { a.put(it) } })
            )
        }
        return arr
    }

    private fun write(all: List<WebPlaylist>) {
        val arr = encodeLists(all)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString())
            tmp.delete()
        }
    }

    private fun commit(next: List<WebPlaylist>) {
        lists = next
        scope.launch(Dispatchers.IO) {
            try {
                synchronized(this@WebPlaylistStore) { write(lists) }
            } catch (_: Exception) {
            }
        }
    }

    fun rename(id: Long, name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        commit(lists.map { if (it.id == id) it.copy(name = n) else it })
    }

    fun delete(id: Long) = commit(lists.filter { it.id != id })

    fun removeTrack(id: Long, index: Int) = commit(
        lists.map { p ->
            if (p.id == id && index in p.tracks.indices) p.copy(tracks = p.tracks.filterIndexed { i, _ -> i != index }) else p
        }
    )

    // ── избранное и «недавно слушал»: обычные онлайн-плейлисты с постоянными номерами ──

    companion object {
        const val FAV_ID = 1L
        const val RECENT_ID = 2L
        private const val RECENT_MAX = 100
        fun isSpecial(id: Long) = id == FAV_ID || id == RECENT_ID
    }

    fun isFavorite(w: WebTrack): Boolean =
        w.url.isNotBlank() && lists.any { it.id == FAV_ID && it.tracks.any { t -> t.url == w.url } }

    /** Добавить в избранное или убрать; новые сверху. Возвращает, в избранном ли трек теперь. */
    fun toggleFavorite(w: WebTrack): Boolean {
        if (w.url.isBlank()) return false
        val cur = lists.firstOrNull { it.id == FAV_ID }
        val now: Boolean
        if (cur == null) {
            commit(lists + WebPlaylist(FAV_ID, "Избранное онлайн", "Онлайн", "", listOf(w), emptyList()))
            return true
        }
        now = cur.tracks.none { it.url == w.url }
        commit(
            lists.map {
                if (it.id != FAV_ID) it
                else it.copy(tracks = if (now) listOf(w) + it.tracks else it.tracks.filter { t -> t.url != w.url })
            }
        )
        return now
    }

    /** Запомнить, что трек слушали: уходит наверх списка «Недавно слушал онлайн», в списке не больше 100. */
    fun recordPlayed(w: WebTrack) {
        if (w.url.isBlank() || w.isAlbum) return
        val cur = lists.firstOrNull { it.id == RECENT_ID }
        if (cur == null) {
            commit(lists + WebPlaylist(RECENT_ID, "Недавно слушал онлайн", "Онлайн", "", listOf(w), emptyList()))
            return
        }
        commit(
            lists.map {
                if (it.id != RECENT_ID) it
                else it.copy(tracks = (listOf(w) + it.tracks.filter { t -> t.url != w.url }).take(RECENT_MAX))
            }
        )
    }

    /** Убрать все треки из списка (для «Недавно слушал»): сам список остаётся. */
    fun clearTracks(id: Long) = commit(lists.map { if (it.id == id) it.copy(tracks = emptyList()) else it })

    /** Заменить трек плейлиста другим вариантом (выбранным в окне «Другой вариант»). */
    fun replaceTrack(id: Long, index: Int, w: WebTrack) = commit(
        lists.map { p ->
            if (p.id == id && index in p.tracks.indices) {
                p.copy(tracks = p.tracks.mapIndexed { i, t -> if (i == index) w.copy(sourceLabel=t.sourceLabel,sourceMs=t.sourceMs,matchPercent=100) else t })
            } else p
        }
    )

    /** Трек, который не нашёлся при импорте, подобран вручную: уходит из «не нашлось» в плейлист на исходное место. */
    fun resolveSkipped(id: Long, label: String, w: WebTrack) = commit(
        lists.map { p ->
            val at = p.skipped.indexOf(label)
            if (p.id != id || at < 0) p
            else p.copy(
                skipped = p.skipped.filterIndexed { i, _ -> i != at },
                tracks = if (p.tracks.any { sameTrack(it, w) }) p.tracks else insertResolved(p,w,label)
            )
        }
    )

    internal fun rememberChoice(source: String,w: WebTrack) {
        if (source.isNotBlank() && w.url.isNotBlank()) prefs.edit().putString("choice|" + source,w.toJson().toString()).apply()
    }

    private fun chosen(item: ImportItem): WebTrack? = runCatching {
        val raw = prefs.getString("choice|" + item.label,null) ?: return@runCatching null
        WebTrack.fromJson(JSONObject(raw)).takeIf { w ->
            item.durationMs <= 0 || w.durationMs <= 0 || kotlin.math.abs(item.durationMs - w.durationMs) <= 15000
        }?.copy(matchPercent=100)
    }.getOrNull()

    private fun insertResolved(p: WebPlaylist,w: WebTrack,label: String): List<WebTrack> {
        val pos = p.src.indexOf(label)
        val index = if (pos < 0) -1 else p.tracks.indexOfFirst { p.src.indexOf(it.sourceLabel) > pos }
        return p.tracks.toMutableList().apply { add(if (index < 0) size else index,w.copy(sourceLabel=label,matchPercent=100)) }
    }

    // ── источники для подбора ──

    private val defaultSources = setOf(WebSource.SOUNDCLOUD, WebSource.BANDCAMP, WebSource.YOUTUBE)

    fun savedSources(): Set<WebSource> {
        val s = prefs.getString("sources", null) ?: return defaultSources
        val set = s.split(',').mapNotNull { n -> allSources.firstOrNull { it.name == n } }.toSet()
        return if (set.isEmpty()) defaultSources else set
    }

    private fun saveSources(set: Set<WebSource>) {
        prefs.edit().putString("sources", set.joinToString(",") { it.name }).apply()
    }

    // ── импорт ──

    fun cancel() {
        importJob.handle?.cancel()
    }

    private class Resolved(val tracks: List<WebTrack>, val skipped: List<String>, val keys: List<String>)

    /**
     * Подбирает треки списка: готовые онлайн-треки берутся как есть, остальные сначала ищутся в своей библиотеке, потом в сети.
     * Ход пишется в `job`. keys — что разобрано (для «Обновить из ссылки»).
     */
    private suspend fun resolve(list: ImportedList, order: List<WebSource>, job: ImportJob): Resolved {
        val direct = list.direct
        if (direct != null) {
            job.total = direct.size
            job.done = direct.size
            job.found = direct.size
            return Resolved(direct, emptyList(), direct.map { it.url })
        }
        job.total = list.items.size
        job.phase = "Ищу треки: " + order.joinToString(", ") { it.label }
        val gate = Semaphore(3)
        val got = arrayOfNulls<WebTrack>(list.items.size)
        coroutineScope {
            list.items.mapIndexed { i, item ->
                async {
                    gate.withPermit {
                        val saved = chosen(item)
                        if (saved != null) {
                            got[i] = saved
                            job.found++
                            job.done++
                            return@withPermit
                        }
                        val own = try {
                            localLookup?.invoke(item)
                        } catch (_: Exception) {
                            null
                        }
                        if (own != null) {
                            // уже есть на устройстве: в сети не ищем
                            got[i] = WebTrack("", own.title, own.artist.ifBlank { own.albumArtist }, "", own.durationMs, localId = own.id)
                            job.local += 1
                            job.found += 1
                            job.done += 1
                        } else {
                            val m = try {
                                TrackMatcher.find(item, order)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            got[i] = m?.let { it.track.copy(matchPercent=(100 * it.score).toInt().coerceIn(1,100)) }
                            job.done += 1
                            if (m != null) job.found += 1
                        }
                    }
                }
            }.awaitAll()
        }
        val out = ArrayList<WebTrack>()
        val skipped = ArrayList<String>()
        val seen = HashSet<String>()
        list.items.forEachIndexed { i, item ->
            val t = got[i]
            if (t == null) skipped.add(item.label) else if (seen.add(if (t.localId > 0) "L${t.localId}" else t.url)) out.add(t.copy(sourceLabel=item.label,sourceMs=item.durationMs))
        }
        return Resolved(out, skipped, list.items.map { it.label })
    }

    /**
     * Читает ссылку (или список текстом), подбирает каждому треку бесплатный аналог в выбранных источниках
     * (порядок: SoundCloud → Bandcamp → YouTube → Audius) и сохраняет плейлист.
     */
    fun start(raw: String, chosen: Set<WebSource>) {
        val job = importJob
        if (job.running) return
        val order = allSources.filter { it in chosen }
        if (order.isEmpty()) {
            job.error = "Выбери хотя бы один источник"
            return
        }
        saveSources(chosen)
        job.clearFinished()
        job.running = true
        job.phase = "Читаю ссылку…"
        job.handle = scope.launch {
            try {
                val list = PlaylistImport.read(raw)
                val r = resolve(list, order, job)
                if (r.tracks.isEmpty()) {
                    throw IOException("Ничего не нашлось в выбранных источниках. Включи ещё YouTube или Audius и попробуй снова.")
                }
                val pl = WebPlaylist(
                    System.currentTimeMillis(), list.name, list.service,
                    LinkDownload.extractUrl(raw).orEmpty(), r.tracks, r.skipped, r.keys
                )
                commit(listOf(pl) + lists)
                job.result = pl
                job.phase = "Готово"
            } catch (e: CancellationException) {
                job.phase = "Отменено"
                throw e
            } catch (e: Exception) {
                job.error = e.message ?: "Не удалось создать плейлист"
            } finally {
                job.running = false
            }
        }
    }

    /**
     * «Обновить из ссылки»: заново читает исходную ссылку и добавляет в конец только новые треки. Убранное руками не возвращается,
     * выбранные вручную варианты не трогаются. Итог в `importJob.note`.
     */
    fun update(id: Long) {
        val job = importJob
        if (job.running) return
        val pl = lists.firstOrNull { it.id == id } ?: return
        if (isSpecial(id) || pl.link.isBlank()) {
            job.note = "У этого списка нет ссылки, обновлять нечего"
            return
        }
        val order = allSources.filter { it in savedSources() }
        job.clearFinished()
        job.running = true
        job.phase = "Читаю ссылку…"
        job.handle = scope.launch {
            try {
                val list = PlaylistImport.read(pl.link)
                // у старых плейлистов разобранного списка нет: тогда новое — то, чего нет ни среди треков, ни среди «не нашлось»
                val known = pl.src.toHashSet()
                val knownUrls = pl.tracks.mapTo(HashSet()) { it.url }
                val direct = list.direct
                val fresh: ImportedList
                val allKeys: List<String>
                if (direct != null) {
                    fresh = ImportedList(list.name, list.service, emptyList(), direct.filter { it.url !in known && it.url !in knownUrls })
                    allKeys = direct.map { it.url }
                } else {
                    val newItems = list.items.filter { item ->
                        if (pl.src.isNotEmpty()) item.label !in known
                        else item.label !in pl.skipped && pl.tracks.none { TrackMatcher.score(item, it) >= TrackMatcher.ACCEPT }
                    }
                    fresh = ImportedList(list.name, list.service, newItems, null)
                    allKeys = list.items.map { it.label }
                }
                val r = resolve(fresh, order, job)
                val have = pl.tracks.mapTo(HashSet()) { if (it.localId > 0) "L${it.localId}" else it.url }
                val add = r.tracks.filter { have.add(if (it.localId > 0) "L${it.localId}" else it.url) }
                // что и раньше не находилось, второй раз в «не нашлось» не пишем
                val addSkipped = r.skipped.filter { it !in pl.skipped }
                commit(
                    lists.map {
                        if (it.id != id) it
                        else it.copy(tracks = it.tracks + add, skipped = it.skipped + addSkipped, src = (it.src + allKeys).distinct())
                    }
                )
                job.note = when {
                    add.isEmpty() && addSkipped.isEmpty() -> "Новых треков нет"
                    else -> "Добавлено новых: ${add.size}" + if (addSkipped.isNotEmpty()) ", не нашлось: ${addSkipped.size}" else ""
                }
                job.phase = "Готово"
            } catch (e: CancellationException) {
                job.phase = "Отменено"
                throw e
            } catch (e: Exception) {
                job.error = e.message ?: "Не удалось обновить плейлист"
            } finally {
                job.running = false
            }
        }
    }

    /** Новый порядок треков (сортировка и перестановка). */
    fun setTracks(id: Long, tracks: List<WebTrack>) = commit(lists.map { if (it.id == id) it.copy(tracks = tracks) else it })

    /** Передвинуть трек: from → to (оба в пределах списка). */
    fun moveTrack(id: Long, from: Int, to: Int) {
        val p = lists.firstOrNull { it.id == id } ?: return
        if (from !in p.tracks.indices || to !in p.tracks.indices || from == to) return
        val m = p.tracks.toMutableList()
        m.add(to, m.removeAt(from))
        setTracks(id, m)
    }
}

/**
 * Ход скачивания, общий для всего приложения: идёт серия (с «Отменить»), после перезапуска осталась очередь («Продолжить»),
 * часть не скачалась («Повторить»). Когда показывать нечего, ничего не рисуется.
 */
@Composable
private fun DownloadLine(c: PlayerController) {
    @Composable
    fun line(text: String, vararg actions: Pair<String, () -> Unit>) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, color = Neu.textDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            for ((label, run) in actions) {
                Text(
                    label, color = Neu.accent, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { run() }.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
    when {
        c.dlBusy && (c.dlTotal > 1 || c.dlQueue.isNotEmpty()) ->
            line("Скачиваю: ${c.dlDone} из ${c.dlTotal} · ${c.dlStatus}", "Отменить" to { c.cancelLinkDownload() })
        !c.dlBusy && c.dlQueue.isNotEmpty() ->
            line("Не докачано: ${c.dlQueue.size}", "Продолжить" to { c.resumeDownloads() }, "Очистить" to { c.clearDownloadQueue() })
        !c.dlBusy && c.dlFailed.isNotEmpty() ->
            line("Не скачалось: ${c.dlFailed.size}", "Повторить" to { c.retryFailedDownloads() })
    }
}

/** Строка текстовых действий под шапкой плейлиста: (подпись, выделено ли, действие). */
@Composable
private fun ActionLine(vararg actions: Triple<String, Boolean, () -> Unit>) {
    if (actions.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        for ((label, accent, run) in actions) {
            Text(
                label, color = if (accent) Neu.accent else Neu.textDim, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { run() }.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

private fun importStatus(job: ImportJob): String =
    if (job.total > 0) {
        "Ищу треки: ${job.done} из ${job.total}, найдено ${job.found}" + if (job.local > 0) " (у тебя ${job.local})" else ""
    } else job.phase

/** Один и тот же трек: та же ссылка или тот же файл. */
private fun sameTrack(a: WebTrack, b: WebTrack): Boolean =
    if (a.localId > 0 || b.localId > 0) a.localId == b.localId else a.url == b.url

// ───────────────────────── экран ─────────────────────────

/** Экран «Онлайн-плейлисты»: плейлисты, собранные по ссылкам (Spotify, Apple Music, Deezer, Яндекс Музыка, SoundCloud, YouTube…). */
@Composable
fun WebPlaylistsScreen(c: PlayerController, onClose: () -> Unit, onOpenPlayer: () -> Unit, onSearch: (String) -> Unit) {
    val store = c.webLists
    val ctx = LocalContext.current
    var openId by remember { mutableStateOf<Long?>(null) }
    var importOpen by remember { mutableStateOf(false) }
    var pickShots by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var downloadAll by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var variant by remember { mutableStateOf<VariantTarget?>(null) }

    // ссылка пришла из «Поделиться»: сразу открываем окно с ней
    LaunchedEffect(c.incomingImport) {
        val t = c.incomingImport
        if (t != null) {
            draft = t
            store.importJob.clearFinished()
            importOpen = true
            c.incomingImport = null
        }
    }

    val cur = openId?.let { id -> store.lists.firstOrNull { it.id == id } }
    BackHandler(enabled = cur != null) { openId = null }
    // сколько треков открытого плейлиста ещё можно скачать: не альбомы, не Audius и те, чего нет на устройстве
    val toDownload = cur?.tracks?.count {
        !it.isAlbum && it.url.isNotBlank() && !Audius.isAudius(it.url) && c.localFor(it) == null
    } ?: 0

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar(cur?.name ?: "ОНЛАЙН-ПЛЕЙЛИСТЫ", { if (cur != null) openId = null else onClose() })
        if (cur == null) {
            val job = store.importJob
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeuChip(Icons.Rounded.Add, "Плейлист по ссылке", Modifier.weight(1f)) {
                    job.clearFinished()
                    draft = ""
                    pickShots = false
                    importOpen = true
                }
                NeuChip(Icons.Rounded.Image, "По скриншотам", Modifier.weight(1f)) {
                    job.clearFinished()
                    draft = ""
                    pickShots = true
                    importOpen = true
                }
            }
            if (job.running) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .neuInset(18.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { importOpen = true }
                        .padding(14.dp)
                ) {
                    Text(importStatus(job), color = Neu.text, fontSize = 13.sp)
                }
            }
            DownloadLine(c)
            if (store.lists.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Вставь ссылку на плейлист или альбом из Spotify, Apple Music, Deezer или Яндекс Музыки: я подберу эти треки в SoundCloud, Bandcamp и YouTube и соберу плейлист, который играет прямо здесь.\n\nТакже работают ссылки на плейлисты SoundCloud, YouTube и Bandcamp, список текстом (по строке «Исполнитель - Название») и скриншоты плейлиста: выбери снимки, я прочитаю названия с экрана.",
                        color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    // «Избранное онлайн» и «Недавно слушал онлайн» всегда сверху
                    items(store.lists.sortedBy { if (it.id == WebPlaylistStore.FAV_ID) 0 else if (it.id == WebPlaylistStore.RECENT_ID) 1 else 2 }, key = { it.id }) { pl ->
                        val art = pl.tracks.firstOrNull()?.artUrl.orEmpty()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 3.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { openId = pl.id }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(54.dp).neuRaised(corner = 16.dp, depth = 4.dp)) {
                                RemoteImage(
                                    art,
                                    Modifier.padding(3.dp).fillMaxSize().clip(RoundedCornerShape(13.dp)),
                                    Icons.Rounded.MusicNote,
                                    if (art.isBlank()) radioCover(pl.name) else null
                                )
                            }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(pl.name, color = Neu.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    tracksWord(pl.tracks.size) + " · " + pl.service,
                                    color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val playingUrl = c.web?.url
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "head") {
                    val art = cur.tracks.firstOrNull()?.artUrl.orEmpty()
                    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SquareBtn(Icons.Rounded.Shuffle, Neu.textDim) { c.playWeb(cur.tracks.shuffled(), 0) }
                            RemoteImage(
                                art,
                                Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, Neu.line, RoundedCornerShape(8.dp)),
                                Icons.Rounded.MusicNote,
                                if (art.isBlank()) radioCover(cur.name) else null
                            )
                            Box(
                                Modifier
                                    .width(74.dp).height(54.dp)
                                    .clip(RoundedCornerShape(27.dp))
                                    .border(1.dp, Neu.accent2.copy(alpha = 0.75f), RoundedCornerShape(27.dp))
                                    .clickable { c.playWeb(cur.tracks, 0) },
                                contentAlignment = Alignment.Center
                            ) { DuoIcon(Icons.Rounded.PlayArrow, 30.dp) }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            tracksWord(cur.tracks.size) + " · " + cur.service,
                            color = Neu.textDim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        val special = WebPlaylistStore.isSpecial(cur.id)
                        if (!special) {
                            ActionLine(
                                Triple("Переименовать", true, { renaming = true }),
                                Triple("Удалить", false, { deleting = true })
                            )
                        } else if (cur.id == WebPlaylistStore.RECENT_ID && cur.tracks.isNotEmpty()) {
                            ActionLine(Triple("Очистить", false, { clearing = true }))
                        }
                        ActionLine(
                            *listOfNotNull<Triple<String, Boolean, () -> Unit>>(
                                if (toDownload > 0) Triple("Скачать всё", true, { downloadAll = true }) else null,
                                if (cur.tracks.size > 1) Triple("Порядок…", true, { sorting = true }) else null
                            ).toTypedArray()
                        )
                        if (!special && cur.link.isNotBlank()) {
                            ActionLine(Triple("Обновить из ссылки", true, { store.update(cur.id) }))
                        }
                    }
                }
                item(key = "upd") {
                    // обновление плейлиста по ссылке: ход и итог
                    val job = store.importJob
                    if (job.running) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(importStatus(job), color = Neu.textDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(
                                "Отменить", color = Neu.accent, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { store.cancel() }.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    } else if (job.note.isNotEmpty() || job.error.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(job.note.ifEmpty { job.error }, color = Neu.textDim, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(
                                "Ок", color = Neu.accent, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { job.clearFinished() }.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                item(key = "dl") { DownloadLine(c) }
                item(key = "availability") {
                    val files = remember(cur,c.tracks,c.matchVersion) { cur.tracks.filter { c.localFor(it) != null } }
                    val review = cur.tracks.withIndex().filter { it.value.matchPercent in 1..89 }
                    if (cur.tracks.isNotEmpty()) SheetItem(Icons.Rounded.LibraryMusic,
                        "Офлайн · ${files.size}  /  В сети · ${cur.tracks.count { it.url.isNotEmpty() && c.localFor(it) == null }}",
                        "Играть только доступное · нет файлов ${cur.tracks.count { it.isLocalOnly && c.localFor(it) == null } + cur.skipped.size}") {
                        if (files.isEmpty()) c.tools.notice("Сначала скачай музыку") else c.playWeb(files,0)
                    }
                    if (review.isNotEmpty()) SheetItem(Icons.Rounded.Tune, "Проверить совпадения · ${review.size}",
                        "Сначала наименее похожее. Выбери подходящую версию.") {
                        val r = review.minBy { it.value.matchPercent }
                        variant = VariantTarget.fromTrack(r.index,r.value)
                    }
                }
                itemsIndexed(cur.tracks, key = { i, w -> "t$i" + w.url }) { i, w ->
                    val loc = c.localFor(w)
                    if (w.matchPercent in 1..89) Text("Проверить · " + w.sourceLabel +
                        if (w.sourceMs > 0 && w.durationMs > 0) " · разница " + fmt(kotlin.math.abs(w.sourceMs-w.durationMs))
                        else " · проверь название и исполнителя",
                        modifier=Modifier.fillMaxWidth().clickable { variant = VariantTarget.fromTrack(i,w) }.padding(horizontal=24.dp,vertical=6.dp),
                        color=Neu.accent,fontSize=12.sp)
                    val move: (String) -> Unit = { how ->
                        val to = when (how) {
                            "top" -> 0
                            "up" -> i - 1
                            "down" -> i + 1
                            else -> cur.tracks.lastIndex
                        }
                        store.moveTrack(cur.id, i, to)
                    }
                    // играет файл из библиотеки — подсвечиваем и онлайн-запись этого трека
                    val playing = (w.url.isNotEmpty() && w.url == playingUrl) || (loc != null && loc.id == c.currentId)
                    WebRow(
                        w = w,
                        playing = playing,
                        local = loc != null,
                        onClick = { if (playing) onOpenPlayer() else c.playWeb(cur.tracks, i) },
                        onNext = { c.enqueueWeb(w, true) },
                        onLast = { c.enqueueWeb(w, false) },
                        onOpen = { openInBrowser(ctx, w.url) },
                        onTracks = {},
                        onRemove = { store.removeTrack(cur.id, i) },
                        onDownload = { c.downloadWeb(w) },
                        onVariant = { variant = VariantTarget.fromTrack(i, w) },
                        fav = store.isFavorite(w),
                        onFav = { store.toggleFavorite(w) },
                        onMove = if (cur.tracks.size > 1) move else null
                    )
                }
                if (cur.skipped.isNotEmpty()) {
                    item(key = "skipped_head") {
                        Text(
                            "Не нашлось в бесплатных источниках: ${cur.skipped.size}. Нажми на трек, чтобы подобрать вариант вручную.",
                            color = Neu.textFaint, fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 12.dp)
                        )
                    }
                    itemsIndexed(cur.skipped, key = { i, s -> "s$i$s" }) { _, s ->
                        Text(
                            s, color = Neu.textDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable { variant = VariantTarget.fromSkipped(s) }.padding(horizontal = 28.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    if (importOpen) {
        ImportDialog(store, draft, pickShots, onDismiss = { importOpen = false; pickShots = false }) { id ->
            importOpen = false
            store.importJob.clearFinished()
            openId = id
        }
    }
    if (renaming && cur != null) {
        NameDialog("Переименовать", cur.name, "Сохранить", { renaming = false }) { n ->
            store.rename(cur.id, n)
            renaming = false
        }
    }
    if (downloadAll && cur != null) {
        val owned = cur.tracks.count { !it.isAlbum && c.localFor(it) != null }
        val audius = cur.tracks.count { Audius.isAudius(it.url) && c.localFor(it) == null }
        NeuDialog({ downloadAll = false }) {
            Text("Скачать плейлист «${cur.name}»?", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Скачаю ${tracksWord(toDownload)} в Music/NeuPlayer, по одному, с обложками. Идёт в фоне, в шторке есть отмена." +
                    (if (owned > 0) "\nУже есть на устройстве: $owned, их пропущу." else "") +
                    (if (audius > 0) "\nИз Audius скачать нельзя: $audius." else ""),
                color = Neu.textDim, fontSize = 12.sp
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Отмена", color = Neu.textDim, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { downloadAll = false }.padding(horizontal = 14.dp, vertical = 10.dp)
                )
                Spacer(Modifier.width(10.dp))
                NeuPrimaryButton("Скачать") {
                    c.downloadWebAll(cur.tracks)
                    downloadAll = false
                }
            }
        }
    }
    if (sorting && cur != null) {
        NeuDialog({ sorting = false }) {
            Text("Порядок треков", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Прежний порядок вернуть нельзя. Один трек можно передвинуть через его меню ⋮.", color = Neu.textDim, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            val options = listOf<Pair<String, (List<WebTrack>) -> List<WebTrack>>>(
                "По исполнителю" to { l: List<WebTrack> -> l.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() })) },
                "По названию" to { l: List<WebTrack> -> l.sortedBy { it.title.lowercase() } },
                "Перевернуть" to { l: List<WebTrack> -> l.reversed() },
                "Перемешать" to { l: List<WebTrack> -> l.shuffled() }
            )
            for ((label, f) in options) {
                Text(
                    label, color = Neu.text, fontSize = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { store.setTracks(cur.id, f(cur.tracks)); sorting = false }
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Отмена", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(14.dp)).clickable { sorting = false }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
    if (clearing && cur != null) {
        NeuDialog({ clearing = false }) {
            Text("Очистить «${cur.name}»?", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Отмена", color = Neu.textDim, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { clearing = false }.padding(horizontal = 14.dp, vertical = 10.dp)
                )
                Spacer(Modifier.width(10.dp))
                NeuPrimaryButton("Очистить") {
                    store.clearTracks(cur.id)
                    clearing = false
                }
            }
        }
    }
    val vt = variant
    if (vt != null && cur != null) {
        VariantDialog(c, store, cur.id, vt, onSearchOnline = { onSearch(it) }, onDismiss = { variant = null })
    }
    if (deleting && cur != null) {
        NeuDialog({ deleting = false }) {
            Text("Удалить плейлист «${cur.name}»?", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("Сами треки в интернете не пострадают: удалится только этот список в плеере.", color = Neu.textDim, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Отмена", color = Neu.textDim, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { deleting = false }.padding(horizontal = 14.dp, vertical = 10.dp)
                )
                Spacer(Modifier.width(10.dp))
                NeuPrimaryButton("Удалить") {
                    store.delete(cur.id)
                    deleting = false
                    openId = null
                }
            }
        }
    }
}

// ───────────────────────── окно импорта ─────────────────────────

@Composable
private fun ImportDialog(store: WebPlaylistStore, initial: String, autoPick: Boolean, onDismiss: () -> Unit, onOpenResult: (Long) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    var chosen by remember { mutableStateOf(store.savedSources()) }
    val clipboard = LocalClipboardManager.current
    val job = store.importJob
    val res = job.result
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var shotBusy by remember { mutableStateOf(false) }
    var shotStatus by remember { mutableStateOf("") }
    var shotNote by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty() || shotBusy) return@rememberLauncherForActivityResult
        shotBusy = true
        shotNote = ""
        shotStatus = "Читаю снимки…"
        scope.launch {
            try {
                val items = ScreenshotOcr.read(ctx, uris) { done, total -> shotStatus = "Читаю снимки: $done из $total" }
                if (items.isEmpty()) {
                    shotNote = "На снимках не нашёл треков. Нужен сам список: названия и исполнители, лучше крупно и без наложенных окон."
                } else {
                    val found = ScreenshotParser.toText(items)
                    text = if (text.isBlank() || text.contains("http")) found else text.trimEnd() + "\n" + found
                    shotNote = "Распознано треков: ${items.size}. Проверь список: на мелком шрифте бывают ошибки, строки можно править. Если не хватает, добавь ещё снимки."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                shotNote = "Не вышло прочитать снимки: ${(e.message ?: e.javaClass.simpleName).take(120)}"
            } finally {
                shotBusy = false
            }
        }
    }
    LaunchedEffect(Unit) { if (autoPick && res == null && !job.running) picker.launch("image/*") }

    NeuDialog(onDismiss) {
        Text("Плейлист по ссылке или скриншотам", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Spotify, Apple Music, Deezer, Яндекс Музыка, SoundCloud, YouTube, Bandcamp. Треки подберу в бесплатных источниках. Можно вставить список текстом или выбрать скриншоты плейлиста.",
            color = Neu.textDim, fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))
        if (res == null) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).neuInset(24.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (text.isEmpty()) Text("Ссылка или список треков", color = Neu.textFaint, fontSize = 14.sp)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    maxLines = if (text.count { it == '\n' } >= 3) 9 else 4,
                    enabled = !job.running && !shotBusy,
                    textStyle = TextStyle(color = Neu.text, fontSize = 14.sp, fontFamily = Look.body),
                    cursorBrush = SolidColor(Neu.text),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Вставить из буфера",
                    color = Neu.accent,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !job.running && !shotBusy) { clipboard.getText()?.text?.let { text = it } }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
                Text(
                    "Из скриншотов",
                    color = Neu.accent,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !job.running && !shotBusy) { picker.launch("image/*") }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
            if (shotBusy) {
                Spacer(Modifier.height(4.dp))
                Text(shotStatus, color = Neu.text, fontSize = 13.sp)
            } else if (shotNote.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(shotNote, color = Neu.textDim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("Искать треки в:", color = Neu.textDim, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in store.allSources) {
                    NeuChip(s.label, s in chosen) {
                        if (!job.running) {
                            chosen = if (s in chosen) {
                                if (chosen.size > 1) chosen - s else chosen
                            } else chosen + s
                        }
                    }
                }
            }
        }
        if (job.running) {
            Spacer(Modifier.height(12.dp))
            Text(importStatus(job), color = Neu.text, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            val frac = if (job.total > 0) job.done.toFloat() / job.total else 0f
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Neu.surface)) {
                Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().background(Echo.brush))
            }
        }
        if (job.error.isNotEmpty() && !job.running) {
            Spacer(Modifier.height(10.dp))
            Text(job.error, color = Neu.accent, fontSize = 13.sp)
        }
        if (res != null) {
            Text("Готово: «${res.name}»", color = Neu.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                tracksWord(res.tracks.size) +
                    (res.tracks.count { it.localId > 0 }.let { if (it > 0) ", из них у тебя уже есть: $it" else "" }) +
                    (if (res.skipped.isNotEmpty()) ", не нашлось: ${res.skipped.size}" else ""),
                color = Neu.textDim, fontSize = 13.sp
            )
            if (res.skipped.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                for (s in res.skipped.take(4)) {
                    Text(s, color = Neu.textFaint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (res.skipped.size > 4) Text("и ещё ${res.skipped.size - 4}…", color = Neu.textFaint, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (job.running) "Свернуть" else "Закрыть",
                color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(6.dp))
            if (job.running) {
                Text(
                    "Отменить", color = Neu.accent, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { store.cancel() }.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            } else if (res != null) {
                NeuPrimaryButton("Открыть") { onOpenResult(res.id) }
            } else {
                NeuPrimaryButton("Создать") { if (text.isNotBlank() && !shotBusy) store.start(text, chosen) }
            }
        }
    }
}
