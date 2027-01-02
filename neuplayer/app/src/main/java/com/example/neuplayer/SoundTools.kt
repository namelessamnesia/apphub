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

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs
import kotlin.math.roundToInt

internal class SoundTools(private val c: PlayerController) {
    private val tools get() = c.tools
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var scan: Job? = null
    private var tagJob: Job? = null
    private var main: Player? = null
    private var overlap: ExoPlayer? = null
    private var target: String? = null
    private var failed = false
    private var gain = 1f
    private var fade = 1f
    private var seconds = 0
    private var mode = ""
    var progress by mutableStateOf("")
        private set
    var a by mutableLongStateOf(-1L)
    var b by mutableLongStateOf(-1L)
    var gainLabel by mutableStateOf("")
        private set
    val fading get() = overlap != null

    fun settings() {
        val o = tools.obj("sound")
        seconds = o.optInt("fade").coerceIn(0,10)
        mode = o.optString("gain")
        main?.let { cancelOverlap(); applyTags(it) }
    }

    fun attach(p: Player) {
        main = p
        settings()
    }

    fun release() {
        tagJob?.cancel()
        scan?.cancel()
        cancelOverlap()
        main = null
        a = -1
        b = -1
    }

    fun sleep(v: Float) {
        fade = v
        cancelOverlap()
    }

    fun saveTempo(t: Track,bpm: Int,key: String) {
        tools.put("tempo|" + t.pathKey,if (bpm > 0) "$bpm|$key" else "")
        tools.put("tempoRevision",System.nanoTime().toString())
    }

    fun analyze(list: List<Track>) {
        if (scan?.isActive == true) { scan?.cancel(); return }
        scan = scope.launch {
            var n = 0
            try {
                for ((i,t) in list.withIndex()) {
                    if (list.size > 1 && (t.isBook || tools.str("tempo|" + t.pathKey).isNotBlank())) continue
                    progress = "${i+1}/${list.size} · " + t.title
                    val probe = Tonality()
                    val data = withContext(Dispatchers.Default) { BeatDetect.analyze(c.libraryContext,t,probe) }
                    if (data != null) {
                        saveTempo(t,data.first.roundToInt(),probe.key())
                        n++
                    }
                }
                tools.notice("Новых оценок BPM · $n")
            } finally { progress = "" }
        }
    }

    private fun applyTags(p: Player) {
        tagJob?.cancel()
        gainLabel = ""
        gain = 1f
        p.volume = fade
        val id = p.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val track = c.tracks.firstOrNull { it.id == id } ?: return
        if (mode.isBlank() || mode == "off" || track.isBook) return
        val album = mode == "album" || (mode == "auto" && c.source is AlbumDetail)
        tagJob = scope.launch {
            val value = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ByteArray(192*1024)
                    val count = c.libraryContext.contentResolver.openInputStream(track.uri)?.use { stream ->
                        var n = 0
                        while (n < bytes.size) {
                            val got = stream.read(bytes,n,bytes.size-n)
                            if (got <= 0) break
                            n += got
                        }
                        n
                    } ?: 0
                    replayLevel(String(bytes,0,count,Charsets.ISO_8859_1),album)
                }.getOrDefault(1f)
            }
            if (main === p && p.currentMediaItem?.mediaId == id.toString()) {
                gain = value
                gainLabel = "Уровень " + (100*gain).roundToInt() + "%"
                if (overlap == null) p.volume = gain * fade
            }
        }
    }

    fun cancelOverlap() {
        val extra = overlap
        overlap = null
        target = null
        extra?.release()
        main?.let { if (it.volume != gain*fade) it.volume = gain*fade }
    }

    fun transition(p: Player,reason: Int) {
        val pos = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && target == p.currentMediaItem?.mediaId)
            overlap?.currentPosition ?: 0L else 0L
        cancelOverlap()
        failed = false
        a = -1L
        b = -1L
        if (pos > 0) p.seekTo(pos)
        applyTags(p)
    }

    fun tick(p: Player) {
        if (!p.isPlaying) { if (overlap != null) cancelOverlap(); return }
        loopPoint(a,b,p.currentPosition)?.let { p.seekTo(it); return }
        if (seconds == 0 || failed || a >= 0 || c.sleepAfterTrack || c.sleepEndsAt != 0L || fade < 1f ||
            p.repeatMode == Player.REPEAT_MODE_ONE || p.playbackParameters.speed != 1f ||
            p.duration < 30000L || p.duration >= LONG_MIN_MS || p.nextMediaItemIndex < 0 ||
            p.currentMediaItem?.mediaId?.toLongOrNull() == null) {
            if (overlap != null) cancelOverlap()
            return
        }
        val left = p.duration - p.currentPosition
        val window = seconds * 1000L
        if (left > window + 1400) { if (overlap != null) cancelOverlap(); return }
        val item = p.getMediaItemAt(p.nextMediaItemIndex)
        val id = item.mediaId.toLongOrNull()
        val next = if (id == null) null else c.localIndex().byId(id)
        if (next == null || next.isLong || next.durationMs < 30000 || c.current?.isBook != false) {
            if (overlap != null) cancelOverlap()
            return
        }
        if (target != item.mediaId) {
            cancelOverlap()
            target = item.mediaId
            try {
                val second = ExoPlayer.Builder(c.libraryContext).build()
                overlap = second
                second.volume = 0f
                second.setMediaItem(item)
                second.prepare()
            } catch (_: Exception) { failed = true; cancelOverlap() }
        }
        val second = overlap ?: return
        if (second.playerError != null) { failed = true; cancelOverlap(); return }
        if (left <= window && second.playbackState == Player.STATE_READY) {
            if (!second.playWhenReady) second.play()
            val mix = (1f - left.toFloat()/window).coerceIn(0f,1f)
            second.volume = mix * gain
            p.volume = (1f-mix) * gain
        }
    }
}

@Composable
internal fun AudioSheet(c: PlayerController) {
    val x = c.tools
    val s = c.sound
    val o = x.obj("sound")
    val t = c.current
    val close = { x.page = "" }
    var name by remember { mutableStateOf<Long?>(null) }
    fun set(key: String,v: Any) {
        x.put("sound",o.put(key,v).toString())
        s.settings()
    }
    NeuSheet(close,"Звук и метки") {
        ChipGroup("REPLAYGAIN · ТЕГИ",listOf("off" to "Выкл","auto" to "Авто","track" to "Трек","album" to "Альбом"),
            { o.optString("gain","off") == it }) { set("gain",it) }
        SheetSection("Только ослабление · ${s.gainLabel}")
        ChipGroup("ПЕРЕХОД МЕЖДУ ПЕСНЯМИ · СЕК",listOf(0,2,4,6,8).map { "$it" to "$it" },
            { o.optInt("fade") == it.toInt() }) { set("fade",it.toInt()) }
        SheetSection("Плавное сведение · экспериментально, локальные песни от 30 секунд до 15 минут")
        if (s.progress.isNotBlank()) SheetItem(Icons.Rounded.Close,"Остановить анализ",s.progress) { s.analyze(emptyList()) }
        else {
            if (t != null) SheetItem(Icons.Rounded.GraphicEq,"Оценить BPM и тональность",t.title) { s.analyze(listOf(t)) }
            val queue = remember(c.queue,c.tracks) { c.queue.distinct().mapNotNull { c.localIndex().byId(it) } }
            if (queue.size > 1) SheetItem(Icons.Rounded.QueueMusic,"Анализ очереди","По одной песне, уже проверенные пропускаются") { s.analyze(queue) }
        }
        if (t != null) {
            val raw = x.str("tempo|" + t.pathKey)
            val key = raw.substringAfter('|',"")
            var manual by remember(t.id,raw) { mutableStateOf(raw.substringBefore('|')) }
            SheetSection("Темп и примерная тональность · $key")
            NeuField(manual,"BPM вручную · 35–300") { manual = it.filter(Char::isDigit).take(3) }
            ChipGroup("КОРРЕКЦИЯ BPM",listOf("half" to "÷ 2","double" to "× 2"),{ false }) {
                manual.toDoubleOrNull()?.let { bpm ->
                    val n = (if (it == "half") bpm / 2 else bpm * 2).roundToInt()
                    if (n in 35..300) manual = n.toString() else x.notice("Допустимый диапазон 35–300 BPM")
                }
            }
            SheetItem(Icons.Rounded.Save,"Сохранить темп") {
                val n = manual.toIntOrNull() ?: 0
                if (n in 35..300 || manual.isEmpty()) s.saveTempo(t,n,key) else x.notice("Проверь темп")
            }
            val tempos = x.tempos(c.tracks)
            val from = tempos[t.id]
            if (from != null) SheetItem(Icons.Rounded.SkipNext,"Следующим по темпу · $from BPM") {
                val best = c.tracks.filter { it.id != t.id && !it.isBook && it.id in tempos && it.id !in c.brain.blockedTracks && !c.isArtistBlocked(it) }
                    .minByOrNull { abs(tempos.getValue(it.id)-from) }
                if (best == null) x.notice("Сначала проанализируй ещё треки")
                else { c.playNext(best); x.notice(best.title + " · " + tempos[best.id] + " BPM") }
            }
            SheetSection("Фрагмент · " + (if (s.a < 0) "—" else fmt(s.a)) + " / " + (if (s.b < 0) "—" else fmt(s.b)))
            SheetItem(Icons.Rounded.PlayArrow,"A · Начало здесь") { s.a = c.positionMs; s.b = -1; s.cancelOverlap() }
            SheetItem(Icons.Rounded.Repeat,"B · Повторять до этой позиции") {
                if (s.a < 0 || c.positionMs < s.a+1000) x.notice("Поставь A хотя бы за секунду до B")
                else { s.b = c.positionMs; c.seekTo(s.a); close() }
            }
            if (s.a >= 0) SheetItem(Icons.Rounded.Close,"Снять повтор") { s.a = -1; s.b = -1 }
            SheetItem(Icons.Rounded.Bookmark,"Все моменты") { x.page = "moments" }
            ImportMoments(c,t)
            val markKey = "moments|" + t.pathKey
            val marks = x.obj(markKey)
            SheetItem(Icons.Rounded.Bookmark,"Метка · " + fmt(c.positionMs)) { name = c.positionMs }
            var limit by remember(t.id) { mutableIntStateOf(25) }
            if (marks.length() > limit) SheetItem(Icons.Rounded.Add,"Показать ещё 25 меток") { limit += 25 }
            for (ms in marks.keys().asSequence().mapNotNull { it.toLongOrNull() }.sorted().take(limit)) {
                val label = fmt(ms) + " · " + marks.optString("$ms")
                SheetItem(Icons.Rounded.PlayArrow,label) { s.a = -1; s.b = -1; c.seekTo(ms); close() }
                SheetItem(Icons.Rounded.Delete,"Удалить метку") { marks.remove("$ms"); x.put(markKey,marks.toString()) }
            }
            name?.let { at -> NameDialog("Метка",fmt(at),"Сохранить",{ name = null }) {
                x.put(markKey,marks.put("$at",it).toString())
                name = null
            } }
        }
    }
}
