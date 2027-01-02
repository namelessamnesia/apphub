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

import java.io.InputStream

internal data class Moment(val position: Long, val name: String)

/** One recording per import. CUE uses 75 frames per second. */
internal fun parseMarkers(text: String, duration: Long): List<Moment> {
    val index = Regex("""INDEX\s+01\s+(\d{1,5}):(\d{2}):(\d{2})""",RegexOption.IGNORE_CASE)
    val lineTime = Regex("""(?:(\d{1,3}):)?(\d{1,4}):(\d{2})\s*(?:[-–—]\s*)?(.*)""")
    var label = ""
    var files = 0
    var started = false
    val markers = sortedMapOf<Long,String>()
    for (source in text.lineSequence()) {
        val line = source.trim().removePrefix("\uFEFF")
        if (line.startsWith("FILE ",true)) { require(++files <= 1); continue }
        if (line.startsWith("TRACK ",true)) { started = true; label = ""; continue }
        if (line.startsWith("TITLE ",true) && started) {
            label = line.substringAfter(' ').trim().trim('"')
            continue
        }
        val cue = index.matchEntire(line)
        val time = if (cue == null) lineTime.matchEntire(line) else null
        val at: Long
        val title: String
        if (cue != null) {
            val (minutes,seconds,frames) = cue.destructured
            if (seconds.toInt() >= 60 || frames.toInt() >= 75) continue
            at = minutes.toLong()*60000 + seconds.toLong()*1000 + frames.toLong()*1000/75
            title = label
        } else if (time != null) {
            val (hours,minutes,seconds,name) = time.destructured
            if (seconds.toInt() >= 60 || (hours.isNotEmpty() && minutes.toInt() >= 60)) continue
            at = (hours.toLongOrNull() ?: 0L)*3600000 + minutes.toLong()*60000 + seconds.toLong()*1000
            title = name
        } else continue
        if (at in 0 until duration) markers[at] = title.take(200).ifBlank { fmt(at) }
        require(markers.size <= 2000)
    }
    return markers.map { Moment(it.key,it.value) }
}

internal fun InputStream.limitedText(limit: Int): String = bufferedReader().use { reader ->
    val sb = StringBuilder()
    val b = CharArray(2048)
    while (true) {
        val n = reader.read(b)
        if (n < 0) break
        require(sb.length + n <= limit)
        sb.append(b,0,n)
    }
    sb.toString()
}

@Composable
internal fun ImportMoments(c: PlayerController,t: Track) {
    val x = c.tools
    val key = "moments|" + t.pathKey
    val scope = rememberCoroutineScope()
    var parsed by remember(t.id) { mutableStateOf<List<Moment>>(emptyList()) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val rows = withContext(Dispatchers.IO) {
                runCatching {
                    val text = checkNotNull(c.libraryContext.contentResolver.openInputStream(uri)).limitedText(512*1024)
                    parseMarkers(text,t.durationMs)
                }.getOrNull()
            }
            if (rows.isNullOrEmpty()) x.notice("Нужен CUE для одного файла или строки вида 12:34 Название")
            else parsed = rows
        }
    }
    SheetItem(Icons.Rounded.FolderOpen,"Импорт CUE или таймкодов","Один аудиофайл · текст UTF-8") { open.launch(arrayOf("*/*")) }
    if (parsed.isNotEmpty()) ConfirmDialog(
        "Добавить метки (" + parsed.size + ") к «" + t.title + "»? Метки с тем же временем сохранят свои подписи.",
        "Добавить",{ parsed = emptyList() }) {
        val existing = x.obj(key)
        for (row in parsed) if (!existing.has(row.position.toString())) existing.put(row.position.toString(),row.name)
        x.put(key,existing.toString())
        parsed = emptyList()
    }
}

@Composable
internal fun MomentsSheet(c: PlayerController) {
    val x = c.tools
    val keys = x.keys("moments|")
    val tracks = remember(c.tracks) { c.tracks.associateBy { it.pathKey } }
    var q by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(40) }
    val rows = keys.flatMap { k ->
        val t = tracks[k.substringAfter('|')] ?: return@flatMap emptyList<Pair<Track,Moment>>()
        val obj = x.obj(k)
        obj.keys().asSequence().mapNotNull { it.toLongOrNull() }.sorted().map { ms ->
            t to Moment(ms,obj.optString(ms.toString()))
        }.toList()
    }.filter { (t,m) -> t.title.contains(q,true) || t.artist.contains(q,true) || m.name.contains(q,true) }
    NeuSheet({ x.page = "collection" },"Моменты") {
        NeuField(q,"Сет, исполнитель или метка") { q = it; limit = 40 }
        if (rows.isEmpty()) SheetSection("Удерживай волну в плеере или открой меню «Звук и метки»")
        rows.take(limit).forEach { (t,m) ->
            SheetItem(Icons.Rounded.PlayArrow,fmt(m.position)+" · "+m.name,t.artist+" — "+t.title) {
                c.playList(listOf(t),false,fixed=true)
                c.seekTo(m.position)
                x.page = ""
            }
        }
        if (rows.size > limit) SheetItem(Icons.Rounded.Add,"Ещё") { limit += 40 }
    }
}
