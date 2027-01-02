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

internal fun SmartFilter.json(name: String) = JSONObject()
    .put("name",name).put("genres",JSONArray(genres)).put("decades",JSONArray(decades))
    .put("years",JSONArray(years)).put("strict",strictGenres).put("vocals",JSONArray(vocals))
    .put("countries",JSONArray(countries)).put("langs",JSONArray(langs)).put("lengths",JSONArray(lengths))
    .put("flags",JSONArray(flags)).put("quality",quality).put("query",query).put("limit",limit)
    .put("sort",sort).put("a",a).put("b",b).put("op",op).put("exclude",exclude)
    .put("minutes",minutes).put("min",bpmMin).put("max",bpmMax)

internal fun JSONObject.rule(): SmartFilter {
    fun names(key: String) = array(key).strings().toSet()
    fun ints(key: String) = array(key).let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
    return SmartFilter(names("genres"),ints("decades"),ints("years"),optBoolean("strict",true),
        names("vocals"),names("countries"),names("langs"),ints("lengths"),names("flags"),
        optString("quality"),optString("query"),optInt("limit"),optString("sort","rand"),optLong("a"),
        optLong("b"),optString("op","minus"),optString("exclude"),optInt("minutes"),optInt("min"),optInt("max"))
}

internal fun SmartFilter.select(infos: List<TrackInfo>, lists: List<Playlist>, favs: Set<Long>,
    stats: Map<Long,PlayStat>, now: Long, seed: Long, tempos: Map<Long,Int> = emptyMap()): List<TrackInfo> {
    fun group(id: Long) = lists.firstOrNull { it.id == id }?.trackIds?.toHashSet()
    val first = if (a == 0L) null else group(a) ?: return emptyList()
    val second = if (b == 0L) null else group(b) ?: return emptyList()
    val banned = exclude.split(';').map { it.trim() }.filter { it.isNotBlank() }
    val list = infos.filter { i ->
        val id = i.t.id
        val inA = first == null || id in first
        val allowed = when {
            second == null -> inA
            op == "union" -> inA || id in second
            op == "both" -> inA && id in second
            else -> inA && id !in second
        }
        val bpm = tempos[id] ?: 0
        allowed && (bpmMin <= 0 || bpm >= bpmMin) && (bpmMax <= 0 || bpm in 1..bpmMax) &&
            banned.none { artistMatches(i.t,it) } && Smart.matches(i,this,favs,stats,now)
    }
    val sorted = when (sort) {
        "year" -> list.sortedWith(compareBy({ if (it.year == 0) 9999 else it.year },{ it.t.artist.lowercase() }))
        "artist" -> list.sortedWith(smartArtistOrder)
        "up", "down" -> list.sortedBy { info -> tempos[info.t.id]?.let { if (sort == "up") it else -it } ?: Int.MAX_VALUE }
        else -> list.shuffled(java.util.Random(seed))
    }
    var left = minutes.toLong() * 60000
    val result = ArrayList<TrackInfo>()
    for (i in sorted) {
        if (minutes > 0 && (i.t.durationMs <= 0 || i.t.durationMs > left)) continue
        result.add(i)
        left -= i.t.durationMs
        if (limit > 0 && result.size >= limit) break
    }
    return result
}

internal fun LibraryTools.rules() = array("rules").objects().mapNotNull { o ->
    runCatching { o.getString("name") to o.rule() }.getOrNull()
}.toMap()

internal fun LibraryTools.saveRule(name: String, f: SmartFilter?) {
    val items = rules().toMutableMap()
    if (f == null) items.remove(name) else items[name] = f
    put("rules",JSONArray(items.map { it.value.json(it.key) }).toString())
    if (f != null) notice("Подборка «$name» на главной")
}

@Composable
internal fun combinedFavorites(c: PlayerController) = remember(c.webLists.lists,c.favorites,c.tracks) {
    c.favorites + c.webLists.lists.firstOrNull { it.id == WebPlaylistStore.FAV_ID }?.tracks.orEmpty()
        .mapNotNull { c.localFor(it)?.id }
}

internal fun LibraryTools.tempoMap(tracks: List<Track>): Map<Long,Int> = buildMap {
    for (t in tracks) {
        val n = str("tempo|" + t.pathKey).substringBefore('|').toIntOrNull() ?: continue
        if (n in 35..300) put(t.id,n)
    }
}

@Composable
internal fun LibraryTools.tempos(tracks: List<Track>): Map<Long,Int> {
    val v = str("tempoRevision")
    return remember(tracks,v) { tempoMap(tracks) }
}

@Composable
internal fun RuleControls(c: PlayerController, f: SmartFilter, edit: (SmartFilter) -> Unit, save: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    var choose by remember { mutableIntStateOf(0) }
    val saved = c.tools.rules()
    SheetItem(Icons.Rounded.PlaylistAdd,"Сохранить как живую подборку","Состав обновится при запуске. Имя существующего правила заменит его.") { save() }
    if (saved.isNotEmpty()) ChipGroup("ЗАГРУЗИТЬ ПРАВИЛО",saved.keys.map { it to it },{ saved[it] == f }) { edit(saved.getValue(it)) }
    SheetItem(Icons.Rounded.Tune,"Плейлисты, исключения, время и BPM", if (show) "Свернуть" else "Настроить") { show = !show }
    if (!show) return
    fun label(id: Long, default: String) = if (id == 0L) default else c.playlists.find { it.id == id }?.name ?: "Список удалён"
    SheetItem(Icons.Rounded.LibraryMusic,"А · " + label(f.a,"Вся музыка")) { choose = 1 }
    SheetItem(Icons.Rounded.LibraryMusic,"Б · " + label(f.b,"Не выбран")) { choose = 2 }
    if (choose > 0) NeuSheet({ choose = 0 },"Источник") {
        fun pick(id: Long) { edit(if (choose == 1) f.copy(a=id) else f.copy(b=id)); choose = 0 }
        SheetItem(Icons.Rounded.Close,"Сбросить выбор") { pick(0) }
        c.playlists.forEach { pl -> SheetItem(Icons.Rounded.LibraryMusic,pl.name) { pick(pl.id) } }
    }
    if (f.b != 0L) ChipGroup("СРАВНЕНИЕ",listOf("minus" to "А без Б","both" to "Общее","union" to "А и Б"),
        { f.op == it }) { edit(f.copy(op=it)) }
    Column(Modifier.padding(horizontal=22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NeuField(f.exclude,"Исключить артистов через ;") { edit(f.copy(exclude=it)) }
        fun digits(value: String) = value.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
        fun shown(n: Int) = if (n > 0) n.toString() else ""
        NeuField(shown(f.minutes),"Максимум минут") { edit(f.copy(minutes=digits(it))) }
        NeuField(shown(f.bpmMin),"BPM от") { edit(f.copy(bpmMin=digits(it))) }
        NeuField(shown(f.bpmMax),"BPM до") { edit(f.copy(bpmMax=digits(it))) }
    }
}

@Composable
internal fun RulesSheet(c: PlayerController) {
    val x = c.tools
    val rules = x.rules()
    val scope = rememberCoroutineScope()
    val fav = combinedFavorites(c)
    var selected by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val close = { x.page = "" }
    NeuSheet(close,"Живые подборки") {
        SheetItem(Icons.Rounded.Tune,"Создать или изменить правило","Выбери фильтры и нажми «Сохранить как живую подборку»") { close(); x.shortcut = 3 }
        for ((name,f) in rules) {
            SheetItem(Icons.Rounded.PlaylistPlay,name,if (f.minutes > 0) "До ${f.minutes} мин" else "Правила и запуск") {
                selected = if (selected == name) "" else name
            }
            if (name != selected) continue
            if (loading) SheetSection("Подбираю музыку…")
            SheetItem(Icons.Rounded.PlayArrow,"Играть подборку") {
                if (!loading) scope.launch {
                    loading = true
                    val tracks = withContext(Dispatchers.Default) {
                        val input = c.tracks
                        f.select(Smart.build(input,c.artistMeta,c.albumMeta),c.playlists,fav,c.stats,
                            System.currentTimeMillis(),System.nanoTime(),x.tempoMap(input)).map { it.t }
                    }
                    loading = false
                    if (tracks.isEmpty()) x.notice("Нет совпадений. Проверь фильтры и исходные плейлисты.")
                    else { c.playList(tracks,false,fixed=true); close() }
                }
            }
            SheetItem(Icons.Rounded.Waves,"Волна по правилу","Фильтр действует при каждом продолжении") { c.waveFrom(f); close() }
            SheetItem(Icons.Rounded.Delete,"Убрать правило") { x.saveRule(name,null); selected = "" }
        }
        SheetItem(Icons.Rounded.LibraryMusic,"Коллекция") { x.page = "collection" }
    }
}
