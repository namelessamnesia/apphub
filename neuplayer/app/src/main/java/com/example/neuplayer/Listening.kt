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

import java.time.LocalDate

internal class InfoCache(val tracks: List<Track>, val artists: Map<String,ArtistMeta>,
    val albums: Map<String,AlbumMeta>, val infos: List<TrackInfo>)

data class WaveTuning(val discovery: Int = 0, val energy: Int = 0, val diverse: Boolean = false,
    val skip: Set<Long> = emptySet(), val bpm: Map<Long,Int> = emptyMap(), val seed: Long? = null)

internal fun LibraryTools.tuning(input: List<Track>): WaveTuning {
    val o = obj("wave")
    val skip = str("today|" + LocalDate.now()).split(',').mapNotNull { it.toLongOrNull() }.toSet()
    return WaveTuning(o.optInt("discovery").coerceIn(-1,1),o.optInt("energy").coerceIn(-1,1),
        o.optBoolean("diverse"),skip,tempoMap(input))
}

internal fun PlayerController.skipToday(t: Track) {
    val k = "today|" + LocalDate.now()
    tools.put(k,tools.str(k) + "," + t.id)
    tools.notice("До завтра в новых рекомендациях не появится")
    if (t.id == currentId) next()
}

@Composable
internal fun WaveSheet(c: PlayerController) {
    val x = c.tools
    val opts = x.obj("wave")
    val close = { x.page = "" }
    NeuSheet(close,"Моя волна") {
        ChipGroup("ЗНАКОМОЕ И НОВОЕ",listOf("-1" to "Знакомое","0" to "Баланс","1" to "Открытия"),
            { opts.optInt("discovery") == it.toInt() }) { x.put("wave",opts.put("discovery",it.toInt()).toString()) }
        ChipGroup("ЭНЕРГИЯ ПО ИЗМЕРЕННОМУ BPM",listOf("-1" to "Спокойно","0" to "Любая","1" to "Бодро"),
            { opts.optInt("energy") == it.toInt() }) { x.put("wave",opts.put("energy",it.toInt()).toString()) }
        val diverse = opts.optBoolean("diverse")
        SheetToggle("Больше разных артистов","Один трек артиста в каждой новой порции",diverse) {
            x.put("wave",opts.put("diverse",!diverse).toString())
        }
        SheetItem(Icons.Rounded.Waves,"Запустить волну") { c.startWave(); close() }
        SheetItem(Icons.Rounded.Tune,"Выбрать живую подборку") { x.page = "rules" }
        SheetItem(Icons.Rounded.Refresh,"Вернуть пропущенное сегодня") { x.put("today|" + LocalDate.now(),""); x.notice("Готово") }
    }
}

internal fun LibraryTools.logPlay(id: Long) {
    val key = "log|" + LocalDate.now()
    val old = str(key)
    put(key, if (old.isEmpty()) id.toString() else "$old,$id")
}

internal fun String.trackIds() = split(',').mapNotNull { it.toLongOrNull() }

private fun makeSides(c: PlayerController, day: LocalDate): List<List<Long>> {
    val infos = Smart.build(c.tracks,c.artistMeta,c.albumMeta)
    val opts = c.tools.tuning(c.tracks).copy(seed=day.toEpochDay())
    val ctx = Brain.Ctx(infos,c.stats,c.favorites,c.brain,System.currentTimeMillis())
    val a = Brain.pick(ctx,emptyList(),emptySet(),10,true,opts.copy(discovery=-1)).map { it.t.id }
    val b = Brain.pick(ctx,emptyList(),a.toSet(),10,true,opts.copy(discovery=1)).map { it.t.id }
    return listOf(a,b)
}

@Composable
internal fun TapeSheet(c: PlayerController) {
    val x = c.tools
    val now = remember { LocalDate.now() }
    var day by remember { mutableStateOf(now) }
    val key = "tape|$day"
    val raw = x.str(key)
    val map = remember(c.tracks) { c.tracks.associateBy { it.id } }
    val close = { x.page = "" }
    LaunchedEffect(key,c.tracks) {
        if (raw.isEmpty() && day == now && c.tracks.isNotEmpty()) {
            val result = withContext(Dispatchers.Default) { makeSides(c,day) }
            if (result.any { it.isNotEmpty() }) x.put(key,result.joinToString("/") { it.joinToString(",") })
        }
    }
    NeuSheet(close,"Кассета · $day") {
        if (raw.isEmpty()) SheetSection("Для кассеты нужны подходящие треки в библиотеке")
        else raw.split('/').forEachIndexed { index,side ->
            val list = side.trackIds().mapNotNull { map[it] }
            val label = if (index == 0) "А · Знакомое" else "Б · Открытия"
            if (list.isNotEmpty()) {
                SheetItem(Icons.Rounded.PlayArrow,label,"Играть · " + fmt(list.sumOf { it.durationMs })) {
                    c.playList(list,false,fixed=true)
                    close()
                }
                SheetItem(Icons.Rounded.PlaylistAdd,"Сохранить сторону в плейлисты") {
                    c.createPlaylistWith("$day · $label",list.map { it.id })
                    x.notice("Плейлист добавлен")
                }
                list.forEach { t -> Text(t.artist + " — " + t.title,Modifier.padding(horizontal=24.dp,vertical=3.dp),
                    fontSize=13.sp,color=Neu.textDim) }
            }
        }
        val archive = x.keys("tape|").mapNotNull { runCatching { LocalDate.parse(it.substringAfter('|')) }.getOrNull() }
        ChipGroup("АРХИВ",(archive + now).distinct().sortedDescending().take(31).map { it.toString() to it.toString() },
            { it == day.toString() }) { day = LocalDate.parse(it) }
    }
}

internal fun periodFilter(day: LocalDate, now: LocalDate, period: String): Boolean {
    if (day > now) return false
    return when (period) {
        "week" -> day >= now.minusDays(6)
        "month" -> day.year == now.year && day.month == now.month
        "year" -> day.year == now.year
        else -> day.toString() == period
    }
}

@Composable
internal fun ListeningSheet(c: PlayerController) {
    val x = c.tools
    val now = remember { LocalDate.now() }
    var period by remember { mutableStateOf("month") }
    var month by remember { mutableStateOf(now.withDayOfMonth(1)) }
    val days = x.keys("log|").mapNotNull { runCatching { LocalDate.parse(it.substringAfter('|')) }.getOrNull() }
        .sortedDescending().associateWith { x.str("log|$it").trackIds() }
    val ids = days.filterKeys { periodFilter(it,now,period) }.values.flatten()
    val infos by produceState<Map<Long,TrackInfo>>(emptyMap(),c.tracks,c.artistMeta,c.albumMeta) {
        value = withContext(Dispatchers.Default) { Smart.build(c.tracks,c.artistMeta,c.albumMeta).associateBy { it.t.id } }
    }
    val list = ids.mapNotNull { infos[it] }
    val top = list.groupingBy { it.t.id }.eachCount().entries.sortedByDescending { it.value }.take(30)
    val countries = list.flatMap { it.country.split(" / ") }.filter { it.isNotBlank() }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    val close = { x.page = "" }
    NeuSheet(close,"Дневник прослушиваний") {
        SheetSection("Музыка на устройстве · с установки этой версии")
        ChipGroup("ПЕРИОД",listOf("week" to "7 дней","month" to "Месяц","year" to "Год"),{ period == it }) { period = it }
        ChipGroup("КАЛЕНДАРЬ · " + month.toString().take(7),
            listOf("<" to "‹") + (1..month.lengthOfMonth()).map { n ->
                val d = month.withDayOfMonth(n)
                d.toString() to if (days[d].isNullOrEmpty()) "$n" else "$n •"
            } + listOf(">" to "›"), { it == period }) {
            when (it) {
                "<" -> month = month.minusMonths(1)
                ">" -> if (month.plusMonths(1) <= now) month = month.plusMonths(1)
                else -> period = it
            }
        }
        SheetSection("Прослушиваний ${list.size} · разных треков ${list.distinctBy { it.t.id }.size}")
        if (countries.isNotEmpty()) Text(countries.take(10).joinToString(" · ") { it.key + " " + it.value },
            Modifier.padding(horizontal=24.dp),color=Neu.textDim,fontSize=13.sp)
        if (top.isNotEmpty()) SheetItem(Icons.Rounded.PlayArrow,"Играть топ периода") {
            c.playList(top.mapNotNull { infos[it.key]?.t },false,fixed=true)
            close()
        }
        top.forEach { (id,count) -> infos[id]?.t?.let { t ->
            SheetItem(Icons.Rounded.MusicNote,t.title,"$count × " + t.artist) { c.playList(listOf(t),false,fixed=true); close() }
        } }
    }
}
