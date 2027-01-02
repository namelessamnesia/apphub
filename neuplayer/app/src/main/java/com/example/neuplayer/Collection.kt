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

import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File

internal fun LibraryTools.correct(t: Track): Track {
    val raw = str("edit|" + t.pathKey)
    if (raw.isEmpty()) return t
    val o = runCatching { JSONObject(raw) }.getOrNull() ?: return t
    val r = t.recording
    val voice = o.optString("voice")
    val language = when {
        voice == "inst" -> "zxx"
        o.optString("lang").isNotEmpty() -> o.optString("lang")
        voice.isNotEmpty() && r.language == "zxx" -> ""
        else -> r.language
    }
    return t.copy(recording=r.copy(
        original=o.optInt("year").takeIf { it in 1800..2100 } ?: r.original,
        language=language,
        country=o.optString("country").ifBlank { r.country },
        genre=o.optString("genre").ifBlank { r.genre },
        voice=voice.ifBlank { if (language == "zxx") "inst" else if (r.voice == "inst" && language.isNotEmpty()) "sung" else r.voice },
        estimated=r.estimated && o.optString("genre").isBlank()))
}

internal fun customArt(ctx: Context,t: Track): File {
    val id = java.util.UUID.nameUUIDFromBytes(t.pathKey.toByteArray())
    return File(ctx.filesDir,"cover-$id.jpg")
}

@Composable
internal fun EditSong(c: PlayerController,t: Track) {
    val x = c.tools
    val ctx = c.libraryContext
    val close = { x.page = ""; x.target = null }
    val key = "edit|" + t.pathKey
    val o = remember(key) { x.obj(key) }
    var lang by remember { mutableStateOf(o.optString("lang")) }
    var year by remember { mutableStateOf(o.optString("year")) }
    var country by remember { mutableStateOf(o.optString("country")) }
    var voice by remember { mutableStateOf(o.optString("voice")) }
    var genre by remember { mutableStateOf(o.optString("genre")) }
    val scope = rememberCoroutineScope()
    val cover = remember(t.pathKey) { customArt(ctx,t) }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val source = ImageDecoder.createSource(ctx.contentResolver,uri)
                    val bitmap = ImageDecoder.decodeBitmap(source) { d,i,_ ->
                        val size = maxOf(i.size.width,i.size.height)
                        d.setTargetSampleSize(((size+899)/900).coerceAtLeast(1))
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                    val tmp = File(ctx.cacheDir,"cover-" + cover.name)
                    tmp.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it)) }
                    check(tmp.renameTo(cover))
                }
                forgetArt(t.id)
                x.notice("Обложка обновлена")
            } catch (_: Exception) { x.notice("Не удалось прочитать изображение") }
        }
    }
    NeuSheet(close,t.title) {
        SheetSection("Локальная правка. Исходный файл сохраняется.")
        val reviewKey = "review|" + t.pathKey
        val later = x.str(reviewKey) == "1"
        SheetToggle("Проверить позже","Коллекция → Проверить данные",later) { x.put(reviewKey,if (later) "" else "1") }
        val info = t.recording
        fun origin(k: String,default: String) = if (o.optString(k).isNotBlank()) "вручную" else default
        val fields = listOf(
            "Жанр" to (info.genre.ifBlank { t.genre } to origin("genre", if (info.estimated) "оценка" else if (info.genre.isBlank()) "тег" else "каталог или проверка")),
            "Год" to (info.date(t.year) to origin("year",if (info.original+info.edition == 0) "тег" else "каталог или проверка")),
            "Язык" to (info.languageName() to origin("lang","каталог или проверка")),
            "Вокал" to ((if (info.voice.isBlank()) "" else vocalLabel(info.voice)) to origin("voice","каталог или проверка")),
            "Страна" to (info.country to origin("country","каталог")))
        fields.forEach { (name,pair) ->
            if (pair.first.isNotBlank()) Text(name + " · " + pair.first + " · " + pair.second,
                Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=2.dp),color=Neu.textDim,fontSize=12.sp)
        }
        Column(Modifier.padding(horizontal=22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NeuField(genre,"Жанры через | · " + t.recording.genre) { genre = it }
            NeuField(year,"Год оригинала · " + t.recording.date(t.year)) { year = it.filter(Char::isDigit).take(4) }
            NeuField(lang,"Язык · ru, en, zxx") { lang = it.lowercase().trim().take(3) }
            NeuField(country,"Страна · RU, GB, US") { country = it.uppercase().trim().take(2) }
        }
        ChipGroup("ВОКАЛ",listOf("male","female","group","inst","sung","other","sample","speech").map {
            it to if (it == "speech") "Книга" else vocalLabel(it)
        },{ voice == it }) { voice = if (voice == it) "" else it }
        SheetItem(Icons.Rounded.Save,"Применить данные") {
            if (year.isNotEmpty() && (year.toIntOrNull() ?: 0) !in 1800..2100) x.notice("Проверь год")
            else {
                x.put(key,JSONObject().put("lang",lang).put("country",country).put("voice",voice)
                    .put("year",year).put("genre",genre.trim()).toString())
                x.put(reviewKey,"")
                c.rescan()
                close()
            }
        }
        SheetItem(Icons.Rounded.Image,"Заменить обложку сейчас") { choose.launch("image/*") }
        if (remember(artRevision) { cover.exists() }) SheetItem(Icons.Rounded.Refresh,"Вернуть исходную обложку") {
            cover.delete()
            forgetArt(t.id)
        }
        SheetItem(Icons.Rounded.Refresh,"Сбросить правки данных") { x.put(key,""); c.rescan(); close() }
    }
}

internal fun duplicateGroups(input: List<Track>): List<List<Track>> {
    val groups = input.filter { !it.isLong && it.durationMs > 0 && it.artist.isNotBlank() &&
        it.artist != "Неизвестный исполнитель" && it.title !in listOf("","—") }
        .groupBy { it.artist.trim().lowercase() to it.title.trim().lowercase() }
    val result = mutableListOf<List<Track>>()
    for (g in groups.values) {
        if (g.size < 2) continue
        val list = g.sortedBy { it.durationMs }
        var start = 0
        while (start < list.size) {
            var end = start+1
            while (end < list.size && list[end].durationMs - list[start].durationMs <= 2000) end++
            if (end > start+1) result.add(list.subList(start,end))
            start = end
        }
    }
    return result
}

internal fun LibraryTools.preferredFirst(input: List<Track>): List<Track> {
    val (first,rest) = input.partition { str("prefer|" + it.pathKey) == "1" }
    return if (first.isEmpty()) input else first + rest
}

@Composable
internal fun DuplicatesSheet(c: PlayerController) {
    val x = c.tools
    DisposableEffect(c) { onDispose { c.stopVariantPreview() } }
    val groups by produceState<List<List<Track>>?>(null,c.tracks) {
        value = withContext(Dispatchers.Default) { duplicateGroups(c.tracks) }
    }
    var index by remember { mutableIntStateOf(0) }
    NeuSheet({ x.page = "collection" },"Возможные дубли") {
        val list = groups
        if (list == null) SheetSection("Сравниваю записи…")
        else if (list.isEmpty()) SheetSection("Совпадений нет")
        else {
            val group = list[index.coerceIn(list.indices)]
            SheetSection("${index+1} / ${list.size} · Приоритет при поиске онлайн-версии на телефоне")
            for (t in group) {
                val picked = x.str("prefer|" + t.pathKey) == "1"
                SheetItem(if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.MusicNote,t.artist + " — " + t.title,
                    t.pathKey + " · " + fmt(t.durationMs) + " · " + t.bitrate/1000 + " кбит/с") {
                    for (entry in group) x.put("prefer|" + entry.pathKey,if (!picked && t == entry) "1" else "")
                    c.resetLocalMatches()
                }
                val active = c.previewUrl == "file:" + t.id
                SheetItem(if (active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (active) "Остановить" else "Послушать " + t.ext.uppercase(),"Фрагмент до 30 секунд") {
                    c.previewVariant(WebTrack("",t.title,t.artist,"",t.durationMs,localId=t.id))
                }
            }
            if (index > 0) SheetItem(Icons.Rounded.SkipPrevious,"Предыдущая группа") { c.stopVariantPreview(); index-- }
            if (index < list.lastIndex) SheetItem(Icons.Rounded.SkipNext,"Следующая группа") { c.stopVariantPreview(); index++ }
        }
    }
}

@Composable
internal fun UnifiedFavorites(c: PlayerController) {
    val x = c.tools
    var offline by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(40) }
    val links = remember(c.tracks,c.webLists.lists,c.matchVersion) {
        c.webLists.lists.firstOrNull { it.id == WebPlaylistStore.FAV_ID }?.tracks.orEmpty().groupBy { c.localFor(it)?.id }
    }
    val items = remember(c.tracks,c.favorites,c.webLists.lists,offline,c.matchVersion) {
        val map = c.tracks.associateBy { it.id }
        val library = c.favorites.mapNotNull { map[it] }.map { WebTrack("",it.title,it.artist,"",it.durationMs,localId=it.id) }
        val web = c.webLists.lists.firstOrNull { it.id == WebPlaylistStore.FAV_ID }?.tracks.orEmpty()
        (library+web).filter { (!offline && !it.isLocalOnly) || c.localFor(it) != null }.distinctBy { w ->
            c.localFor(w)?.let { "file:" + it.id } ?: w.url
        }.sortedBy { it.artist.lowercase() }
    }
    val found = remember(items,q) { items.filter { it.title.contains(q,true) || it.artist.contains(q,true) } }
    NeuSheet({ x.page = "collection" },"Избранное · ${found.size}") {
        NeuField(q,"Название или артист") { q = it; limit = 40 }
        SheetToggle("Только на устройстве",checked=offline) { offline = !offline }
        var expanded by remember { mutableStateOf<WebTrack?>(null) }
        found.take(limit).forEachIndexed { i,w ->
            val t = c.localFor(w)
            val versions = (if (t != null) links[t.id].orEmpty() else listOf(w)).filter { it.url.isNotBlank() }
            SheetItem(Icons.Rounded.PlayArrow,w.title,w.artist + " · " + (if (t != null) "На устройстве" else w.sourceName)) {
                c.playWeb(found,i)
                x.page = ""
            }
            if (versions.isNotEmpty()) SheetItem(Icons.Rounded.Cloud,"Источники · " + versions.joinToString { it.sourceName }) {
                expanded = if (expanded == w) null else w
            }
            if (expanded == w) for (ref in versions) {
                val remote = x.str("stream|" + ref.url) == "1"
                SheetItem(Icons.Rounded.Cloud,ref.sourceName,ref.title) { openInBrowser(c.libraryContext,ref.url) }
                if (remote || t != null) SheetToggle("Всегда из сети","Отключить подстановку файла",remote) {
                    c.preferStream(ref,!remote)
                    expanded = null
                }
                if (t == null && !remote) SheetItem(Icons.Rounded.Download,"Скачать") { c.downloadWeb(ref) }
            }
        }
        if (limit < found.size) SheetItem(Icons.Rounded.Add,"Ещё") { limit += 40 }
    }
}

internal fun PlayerController.canDownload(): Boolean {
    if (tools.str("network") != "wifi") return true
    val cm = libraryContext.getSystemService(ConnectivityManager::class.java) ?: return false
    return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}

@Composable
internal fun CollectionSheet(c: PlayerController) {
    val x = c.tools
    val ctx = c.libraryContext
    val scope = rememberCoroutineScope()
    var size by remember { mutableIntStateOf(StreamCache.sizeMb(ctx)) }
    var used by remember { mutableLongStateOf(StreamCache.usedBytes()) }
    val wifi = x.str("network") == "wifi"
    NeuSheet({ x.page = "" },"Коллекция") {
        SheetItem(Icons.Rounded.Palette,"Темы и палитра обложки") { x.page = "themes" }
        SheetItem(Icons.Rounded.Waves,"Полноэкранная волна") { x.page = "full" }
        SheetItem(Icons.Rounded.Bookmark,"Моменты") { x.page = "moments" }
        SheetItem(Icons.Rounded.GraphicEq,"Звук, BPM и метки A–B") { x.page = "sound" }
        SheetItem(Icons.Rounded.Waves,"Параметры волны") { x.page = "wave" }
        SheetItem(Icons.Rounded.Favorite,"Общее избранное","На телефоне и онлайн") { x.page = "favorites" }
        SheetItem(Icons.Rounded.LibraryMusic,"Живые подборки") { x.page = "rules" }
        SheetItem(Icons.Rounded.Edit,"Проверить данные","Отложенные треки и избранное без языка") { x.page = "review" }
        SheetItem(Icons.Rounded.QueueMusic,"Проверить дубли","Выбор основной версии без удаления") { x.page = "dupes" }
        SheetItem(Icons.Rounded.Tune,"Быстрые действия на главной") { x.page = "quick" }
        SheetItem(Icons.Rounded.Radio,"С радио · послушать позже") { x.page = "later" }
        SheetItem(Icons.Rounded.Save,"Перенос библиотеки") { x.exportList = null; x.page = "backup" }
        SheetToggle("Загрузки плейлистов по Wi-Fi","Проверять сеть перед каждым файлом",wifi) {
            x.put("network",if (wifi) "" else "wifi")
        }
        SheetItem(Icons.Rounded.Download,"Продолжить очередь загрузок") { c.continueWebQueue() }
        ChipGroup("КЭШ ПОТОКА · МБ · ПОСЛЕ ПЕРЕЗАПУСКА",listOf(0,128,256,512,1024,2048).map { "$it" to "$it" },
            { it == "$size" }) {
            size = it.toInt()
            ctx.getSharedPreferences("neu",0).edit().putInt("stream_cache_mb",size).apply()
        }
        SheetItem(Icons.Rounded.Delete,"Очистить кэш · ${used/1048576} МБ","Скачанные файлы сохранятся") {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { StreamCache.get(ctx)?.let { s -> s.keys.toList().forEach { s.removeResource(it) } } }
                }
                used = StreamCache.usedBytes()
                if (result.isFailure) x.notice("Не удалось очистить кэш")
            }
        }
    }
}

@Composable
internal fun ReviewSheet(c: PlayerController) {
    val x = c.tools
    val paths = x.keys("review|").map { it.substringAfter('|') }.toSet()
    val favorites = combinedFavorites(c)
    val deferred = c.tracks.filter { it.pathKey in paths }
    val list = deferred + c.tracks.filter { it.id in favorites && it.recording.language.isBlank() && it.pathKey !in paths && !it.isBook }
    var n by remember { mutableIntStateOf(30) }
    NeuSheet({ x.page = "collection" },"Проверить данные") {
        SheetSection("Отложено ${deferred.size} · избранных без языка ${list.size-deferred.size}")
        list.take(n).forEach { t ->
            SheetItem(Icons.Rounded.Edit,t.title,t.artist + if (t.pathKey in paths) " · отложено" else "") { x.target = t; x.page = "edit" }
        }
        if (n < list.size) SheetItem(Icons.Rounded.Add,"Ещё") { n += 30 }
    }
}
