package com.example.neuplayer

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
internal fun JSONArray.strings() = (0 until length()).map { getString(it) }
internal fun JSONObject.array(key: String) = optJSONArray(key) ?: JSONArray()

internal class LibraryTools(private val ctx: Context) {
    var page by mutableStateOf("")
    var localSearch by mutableStateOf("")
    var webSearch by mutableStateOf("")
    var shortcut by mutableIntStateOf(0)
    var marker by mutableStateOf<Pair<Track,Long>?>(null)
    var target by mutableStateOf<Track?>(null)
    var exportList by mutableStateOf<Playlist?>(null)
    private val prefs = ctx.getSharedPreferences("neu_extras", 0)
    private var revision by mutableIntStateOf(0)
    fun str(key: String, fallback: String = ""): String {
        revision
        return prefs.getString(key, fallback) ?: fallback
    }
    private var batch: android.content.SharedPreferences.Editor? = null
    fun put(key: String, value: String) {
        val e = batch ?: prefs.edit()
        if (value.isBlank()) e.remove(key) else e.putString(key, value)
        if (batch == null) {
            e.apply()
            revision++
        }
    }
    fun array(key: String) = runCatching { JSONArray(str(key)) }.getOrDefault(JSONArray())
    fun obj(key: String) = runCatching { JSONObject(str(key)) }.getOrDefault(JSONObject())
    fun notice(message: String) = Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
    fun keys(prefix: String): List<String> {
        revision
        return prefs.all.keys.filter { it.startsWith(prefix) }
    }
    fun export() = JSONObject(prefs.all.filterKeys { !it.startsWith("cache|") && !it.startsWith("today|") })
    fun restore(data: JSONObject, lists: Map<Long,Long>, paths: Map<String,String>, ids: Map<Long,Long>) {
        val edit = prefs.edit()
        batch = edit
        try {
            mergeValues(data,lists,paths,ids)
            edit.apply()
            revision++
        } finally { batch = null }
    }

    private fun mergeValues(data: JSONObject, lists: Map<Long,Long>, paths: Map<String,String>, ids: Map<Long,Long>) {
        for (k in data.keys()) {
            val value = data.opt(k) as? String ?: continue
            val type = k.substringBefore('|')
            if (type == "log" || type == "tape") {
                val mapped = value.split('/').joinToString("/") { section ->
                    section.trackIds().mapNotNull { ids[it] }.joinToString(",")
                }
                if (str(k).isBlank()) put(k,mapped)
                continue
            }
            val key = when (type) {
                "review", "edit", "moments", "prefer", "tempo" -> type + "|" + (paths[k.substringAfter('|')] ?: continue)
                "rules", "themes", "wave", "sound", "network", "later", "quick", "stream" -> k
                else -> continue
            }
            if (key == "themes" && str(key).isBlank()) {
                val theme = runCatching { JSONObject(value) }.getOrNull() ?: continue
                val out = JSONObject()
                for (field in theme.keys()) {
                    val target = if (field.startsWith("pl|")) {
                        val id = lists[field.substringAfter('|').toLongOrNull()] ?: continue
                        "pl|$id"
                    } else field
                    out.put(target,theme.get(field))
                }
                put(key,out.toString())
                continue
            }
            if (key == "rules") {
                val all = array(key).objects().toMutableList()
                for (r in JSONArray(value).objects()) {
                    if (all.any { it.optString("name") == r.optString("name") }) continue
                    for (field in listOf("a","b")) {
                        val old = r.optLong(field)
                        if (old != 0L) r.put(field, lists[old] ?: -1L)
                    }
                    all.add(r)
                }
                put(key, JSONArray(all).toString())
            } else if (str(key).isEmpty()) put(key, value)
        }
    }
}

@Composable
internal fun LibraryToolsHost(c: PlayerController) {
    val x = c.tools
    x.marker?.let { (t,at) ->
        val k = "moments|" + t.pathKey
        NameDialog("Метка · " + t.title,fmt(at),"Сохранить",{ x.marker = null }) {
            x.put(k,x.obj(k).put(at.toString(),it).toString())
            x.marker = null
            x.notice("Добавлено в «Моменты»")
        }
    }
    when (x.page) {
        "moments" -> MomentsSheet(c)
        "backup" -> BackupSheet(c)
        "rules" -> RulesSheet(c)
        "sound" -> AudioSheet(c)
        "themes" -> ThemeAutomationSheet(c)
        "quick" -> QuickActions(c,true)
        "later" -> LaterSheet(x)
        "full" -> FullWave(c)
        "wave" -> WaveSheet(c)
        "tape" -> TapeSheet(c)
        "history" -> ListeningSheet(c)
        "collection" -> CollectionSheet(c)
        "edit" -> x.target?.let { EditSong(c,it) }
        "dupes" -> DuplicatesSheet(c)
        "review" -> ReviewSheet(c)
        "favorites" -> UnifiedFavorites(c)
    }
}

internal data class Conflict(val old: Long, val path: String, val choices: List<Track>)
internal data class RestoredLibrary(
    val playlists: List<Playlist>, val favorites: Set<Long>, val stats: Map<Long,PlayStat>,
    val brain: BrainData, val positions: Map<Long,LongState>, val web: List<WebPlaylist>,
    val tools: JSONObject, val paths: Map<String,String>, val themes: List<String>,
    val found: Int, val missing: Int, val conflicts: List<Conflict>, val ids: Map<Long,Long>, val original: JSONObject
)

internal class FileMatcher(tracks: List<Track>) {
    private val byPath = tracks.groupBy { it.pathKey }
    private val byFolder = tracks.groupBy { it.pathKey.substringAfter('|') }
    private val bySong = tracks.groupBy { identity(it.artist,it.title) }
    private fun identity(a: String,t: String) = a.trim().lowercase() to t.trim().lowercase()
    fun candidates(path: String, artist: String, title: String, ms: Long): List<Track> {
        fun List<Track>?.near() = orEmpty().filter { ms <= 0 || kotlin.math.abs(it.durationMs - ms) <= 2000 }
        if (path.isNotBlank()) {
            byPath[path].near().takeIf { it.isNotEmpty() }?.let { return it }
            byFolder[path.substringAfter('|')].near().takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (title.isBlank() || artist.isBlank() || ms <= 0) return emptyList()
        return bySong[identity(artist,title)].near()
    }
}

private const val FORMAT = "neuplayer-1"
private const val MAX_BYTES = 32 * 1024 * 1024

internal fun backup(c: PlayerController,positions: Map<Long,LongState>): String {
    val brain = c.brain
    val rows = JSONArray()
    val stats = c.stats
    val fav = c.favorites
    for (t in c.tracks) {
        val id = t.id
        val row = JSONObject().put("id",id).put("p",t.pathKey).put("t",t.title).put("a",t.artist).put("d",t.durationMs)
        if (id in fav) row.put("fav",true)
        if (id in brain.blockedTracks) row.put("block",true)
        stats[id]?.let { row.put("count",it.count).put("last",it.last) }
        brain.skips[id]?.let { row.put("skip",it) }
        brain.buckets[id]?.let { row.put("hours",JSONArray(it)) }
        positions[id]?.let { row.put("pos",it.pos).put("at",it.at).put("speed",it.speed.toDouble()) }
        rows.put(row)
    }
    return JSONObject().put("format",FORMAT).put("files",rows)
        .put("history",JSONArray(brain.history)).put("blockedArtists",JSONArray(brain.blockedArtists))
        .put("lists", JSONArray(c.playlists.map { JSONObject().put("id",it.id).put("name",it.name).put("ids",JSONArray(it.trackIds)) }))
        .put("web",c.webLists.encodeLists(c.webLists.lists)).put("extras",c.tools.export())
        .put("themes",JSONArray(ThemeStore.custom.map { ThemeStore.toJson(it,ThemeStore.bundleOf(it)) })).toString()
}

internal fun readBackup(tracks: List<Track>, o: JSONObject, selected: Map<Long,Long> = emptyMap(),
    decodeWeb: (JSONArray) -> List<WebPlaylist>): RestoredLibrary {
    require(o.getString("format") == FORMAT)
    val matcher = FileMatcher(tracks)
    val ids = mutableMapOf<Long, Long>()
    val paths = mutableMapOf<String,String>()
    val fav = mutableSetOf<Long>()
    val blocked = mutableSetOf<Long>()
    val stats = mutableMapOf<Long,PlayStat>()
    val skips = mutableMapOf<Long,Int>()
    val buckets = mutableMapOf<Long,List<Int>>()
    val resume = mutableMapOf<Long,LongState>()
    var missing = 0
    val conflicts = mutableListOf<Conflict>()
    for (r in o.getJSONArray("files").objects()) {
        val p = r.getString("p")
        val matches = matcher.candidates(p, r.getString("a"), r.getString("t"), r.getLong("d"))
        val ref = r.getLong("id")
        val tr = matches.singleOrNull() ?: matches.find { it.id == selected[ref] }
        if (tr == null) {
            if (matches.isEmpty()) missing++ else conflicts.add(Conflict(ref,p,matches))
            continue
        }
        val id = tr.id
        ids[r.getLong("id")] = id
        if (p.isNotEmpty()) paths[p] = tr.pathKey
        if (r.optBoolean("fav")) fav.add(id)
        if (r.optBoolean("block")) blocked.add(id)
        if (r.has("count")) stats[id] = PlayStat(r.getInt("count").coerceAtLeast(0),r.getLong("last"))
        if (r.has("skip")) skips[id] = r.getInt("skip").coerceAtLeast(0)
        if (r.array("hours").length() == 4) buckets[id] = List(4) { r.array("hours").getInt(it).coerceAtLeast(0) }
        if (r.optLong("pos") in 1 until tr.durationMs) resume[id] = LongState(r.getLong("pos"),tr.durationMs,
            r.getLong("at"),r.getDouble("speed").toFloat().takeIf { it in 0.5f..3f } ?: 0f)
    }
    fun mapped(a: JSONArray) = (0 until a.length()).mapNotNull { ids[a.getLong(it)] }
    val lists = o.getJSONArray("lists").objects().map { Playlist(it.getLong("id"),it.getString("name"),mapped(it.getJSONArray("ids"))) }
    val web = decodeWeb(o.getJSONArray("web")).map { w -> w.copy(tracks = w.tracks.mapNotNull { t ->
        if (t.isLocalOnly) ids[t.localId]?.let { t.copy(localId = it) }
        else t.takeIf { it.url.startsWith("https://") || it.url.startsWith("http://") }?.copy(localId = 0)
    }) }
    val extras = o.getJSONObject("extras")
    if (extras.has("rules")) JSONArray(extras.getString("rules")).objects().forEach { it.rule() }
    if (extras.has("themes")) JSONObject(extras.getString("themes")).array("fav").strings()
    if (extras.has("later")) JSONArray(extras.getString("later")).strings()
    require(lists.distinctBy { it.id }.size == lists.size && web.distinctBy { it.id }.size == web.size)
    return RestoredLibrary(lists,fav,stats,BrainData(skips,buckets,mapped(o.array("history")),blocked,
        o.array("blockedArtists").strings().toSet()),resume,web,extras,paths,o.array("themes").strings(),ids.size,missing,conflicts,ids,o)
}

internal fun m3u(c: PlayerController, pl: Playlist): String {
    val byId = c.tracks.associateBy { it.id }
    fun line(s: String) = s.replace('\n',' ').replace('\r',' ')
    return buildString {
        appendLine("#EXTM3U")
        for (id in pl.trackIds) {
            val t = byId[id] ?: continue
            appendLine("#EXTINF:" + (t.durationMs / 1000) + "," + line(t.artist + " - " + t.title))
            appendLine(line(t.relativeFile.ifBlank { t.pathKey.substringAfter('|') }))
        }
    }
}

@Composable
private fun BackupSheet(c: PlayerController) {
    val x = c.tools
    val resolver = c.libraryContext.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<RestoredLibrary?>(null) }
    var selected by remember(preview) { mutableStateOf(emptyMap<Long,Long>()) }
    var conflict by remember(preview) { mutableIntStateOf(0) }
    val close = { if (!busy) { x.exportList = null; x.page = "" } }
    fun work(block: suspend () -> Unit) {
        busy = true
        scope.launch {
            try { block() } catch (e: Exception) { x.notice("Не удалось обработать файл. Проверь формат и права доступа.") }
            finally { busy = false }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) work {
            val positions = LongPlay.snapshot()
            withContext(Dispatchers.IO) {
                val bytes = (x.exportList?.let { m3u(c,it) } ?: backup(c,positions)).toByteArray()
                require(bytes.size <= MAX_BYTES)
                checkNotNull(resolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
            }
            x.notice("Файл сохранён")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            preview = withContext(Dispatchers.IO) {
                val buf = java.io.ByteArrayOutputStream()
                checkNotNull(resolver.openInputStream(uri)).use { stream ->
                    val b = ByteArray(8192)
                    while (true) {
                        val n = stream.read(b)
                        if (n < 0) break
                        require(buf.size() + n <= MAX_BYTES)
                        buf.write(b,0,n)
                    }
                }
                readBackup(c.tracks,JSONObject(buf.toString("UTF-8")),decodeWeb=c.webLists::decodeLists)
            }
        }
    }
    NeuSheet(close,"Перенос библиотеки") {
        val pl = x.exportList
        val b = preview
        when {
            busy -> SheetSection("Обработка файла…")
            b != null -> {
                SheetSection("Совпало ${b.found} · нет файла ${b.missing} · спорных ${b.conflicts.size} · выбрано ${selected.size}")
                b.conflicts.getOrNull(conflict)?.let { row ->
                    SheetSection("Уточнить файл ${conflict+1} · " + row.path)
                    for (choice in row.choices.take(30)) {
                        val active = selected[row.old] == choice.id
                        SheetItem(if (active) Icons.Rounded.CheckCircle else Icons.Rounded.MusicNote,choice.title,
                            choice.pathKey + " · " + fmt(choice.durationMs)) {
                            selected = if (active) selected-row.old else selected+(row.old to choice.id)
                        }
                    }
                    if (conflict > 0) SheetItem(Icons.Rounded.SkipPrevious,"Предыдущий файл") { conflict-- }
                    if (conflict < b.conflicts.lastIndex) SheetItem(Icons.Rounded.SkipNext,"Дальше") { conflict++ }
                }
                SheetSection("Плейлистов ${b.playlists.size} · избранных ${b.favorites.size} · тем ${b.themes.size}")
                SheetItem(Icons.Rounded.LibraryMusic,"Объединить","Неоднозначные записи пропускаются. Текущие списки и исправления сохраняются.") {
                    work {
                        val accepted = withContext(Dispatchers.Default) { readBackup(c.tracks,b.original,selected,c.webLists::decodeLists) }
                        c.mergeBackup(accepted)
                        val failed = accepted.themes.count { runCatching { ThemeStore.importText(c.libraryContext,it,true) }.isFailure }
                        c.sound.settings()
                        c.automation.update()
                        x.notice(if (failed == 0) "Готово" else "Пропущено тем — $failed")
                        x.page = ""
                    }
                }
                SheetItem(Icons.Rounded.Close,"Отмена") { preview = null }
            }
            pl != null -> SheetItem(Icons.Rounded.Save,"Сохранить M3U8","Пути от корня накопителя · UTF-8") { save.launch(pl.name + ".m3u8") }
            else -> {
                SheetItem(Icons.Rounded.Save,"Сохранить JSON","Избранное, списки, статистика, позиции, правила и темы. Без музыки и картинок. В файле есть пути и ссылки.") { save.launch("NeuPlayer.json") }
                SheetItem(Icons.Rounded.FolderOpen,"Проверить копию","Сначала перенеси музыку и дождись сканирования. Максимум 32 МБ.") { open.launch(arrayOf("*/*")) }
            }
        }
    }
}
