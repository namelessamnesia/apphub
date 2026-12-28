package app.nocturne.ambience

import android.content.Context
import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import app.nocturne.data.AppLog
import app.nocturne.data.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Фон плеера (ролик) и фоновые звуки. Живёт на уровне процесса, поэтому звук продолжается
 * при погашенном экране, пока идёт книга. Всё делается на главном потоке.
 *
 *  - ролик: отдельный ExoPlayer; звук ролика включается/выключается и имеет свою громкость;
 *  - синтез: SynthPlayer (магнитофон, кассета, винил, костёр, камин);
 *  - свой звук: ещё один ExoPlayer, играет файл по кругу.
 * Ни один из них не просит аудиофокус, поэтому аудиокнига не прерывается.
 * Звуки слышны только пока играет книга и плавно затихают на паузе.
 */
object Ambience {
    private lateinit var app: Context
    private var started = false
    private var scope: CoroutineScope? = null

    private var video: ExoPlayer? = null
    private var fx: ExoPlayer? = null
    private val synth = SynthPlayer()

    private var attached: TextureView? = null
    private var loadedVideoId: String? = null
    private var loadedFxId: String? = null
    private var soundtrack:ExoPlayer?=null
    private var soundId:String?=null
    private var tempoRevision by mutableIntStateOf(0)
    private val speeds by lazy { app.getSharedPreferences("background-speed",0) }
    fun speed(id:String):Int {
        @Suppress("UNUSED_VARIABLE") val revision=tempoRevision
        return speeds.getInt(id,100).coerceIn(5,800)
    }
    fun setSpeed(id:String,value:Int) {
        if(speed(id)==value)return
        speeds.edit().putInt(id,value.coerceIn(5,800)).apply()
        tempoRevision++
    }
    internal fun rates()=video?.playbackParameters?.speed to soundtrack?.playbackParameters?.speed

    var viewAttached by mutableStateOf(false)
        private set

    /** Размер кадра ролика (для «заполнить экран с обрезкой»). 0 — пока неизвестен. */
    var videoWidth by mutableIntStateOf(0)
        private set
    var videoHeight by mutableIntStateOf(0)
        private set

    /** Есть ли у текущего ролика звуковая дорожка. */
    var videoHasAudio by mutableStateOf(true)
        private set

    // ---------------------------------------------------------------- таймер звуков

    /** Когда таймер выключит звуки (мс с эпохи), 0 — таймера нет. */
    var timerEndsAt by mutableLongStateOf(0L)
        private set

    /** Выбранная длительность таймера, мин (для подсветки в настройках). */
    var timerMinutes by mutableIntStateOf(0)
        private set

    /** Таймер сработал: звуки выключены до следующего запуска книги. Картинка остаётся. */
    var silenced by mutableStateOf(false)
        private set

    private var timerJob: Job? = null
    private var fade = 1f

    /** «Костёр ещё 30 минут и затихнуть». 0 — отключить таймер. Последние 6 секунд звук плавно уходит. */
    fun setTimer(minutes: Int) {
        timerJob?.cancel()
        timerJob = null
        silenced = false
        fade = 1f
        timerMinutes = minutes
        if (minutes <= 0) {
            timerEndsAt = 0L
            runCatching { sync() }
            return
        }
        val total = minutes * 60_000L
        timerEndsAt = System.currentTimeMillis() + total
        timerJob = scope?.launch {
            delay((total - 6_000L).coerceAtLeast(0L))
            for (step in 1..30) {
                fade = 1f - step / 30f
                runCatching { sync() }
                delay(200)
            }
            silenced = true
            timerEndsAt = 0L
            timerMinutes = 0
            fade = 1f
            runCatching { sync() }
        }
        runCatching { sync() }
    }

    fun init(c: Context) {
        if (started) return
        started = true
        app = c.applicationContext
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s
        s.launch {
            snapshotFlow {
                listOf<Any>(
                    AppState.playing, AppState.bgId, AppState.bgVideoSound, AppState.bgVideoVol,
                    AppState.sfxId, AppState.sfxVol, viewAttached, UserMedia.version, silenced, tempoRevision,
                )
            }.collect { runCatching { sync() }.onFailure { AppLog.add("E", "ambience", "Сбой фона", it) } }
        }
    }

    // ---------------------------------------------------------------- экран

    fun attach(tv: TextureView) {
        attached = tv
        viewAttached = true
        video?.setVideoTextureView(tv)
    }

    fun detach(tv: TextureView) {
        if (attached !== tv) return
        video?.clearVideoTextureView(tv)
        attached = null
        viewAttached = false
    }

    // ---------------------------------------------------------------- расчёт состояния

    private fun resolvedSfx(): String = when (val id = AppState.sfxId) {
        "auto" -> BgCatalog.find(app, AppState.bgId)?.sfx ?: "off"
        else -> id
    }

    private fun videoUri(): Uri? {
        val id = AppState.bgId
        return when {
            id.startsWith("asset:") && BgCatalog.find(app, id) != null ->
                Uri.parse("asset:///backgrounds/" + id.removePrefix("asset:"))
            id.startsWith("user:") ->
                UserMedia.file(app, UserMedia.Kind.Video, id.removePrefix("user:"))?.let { Uri.fromFile(it) }
            else -> null
        }
    }

    private fun sync() {
        // книга остановлена — сработавший таймер «забывается»: в следующий раз звуки вернутся
        if (!AppState.playing && silenced && timerEndsAt == 0L) { silenced = false; fade = 1f }
        val audible = AppState.playing && !silenced
        val fadeNow = fade

        // ---- ролик
        val uri = videoUri()
        // Independent clocks: changing the picture must not touch any audio renderer.
        if(uri==null || attached==null) {
            video?.let { it.playWhenReady=false; it.clearMediaItems() }
            loadedVideoId=null
        } else {
            val p=ensureVideo()
            if(loadedVideoId!=AppState.bgId) {
                videoWidth=0
                videoHeight=0
                videoHasAudio=true
                p.setMediaItem(MediaItem.fromUri(uri))
                p.prepare()
                loadedVideoId=AppState.bgId
            }
            val desired=speed(AppState.bgId)/100f
            if(p.playbackParameters.speed!=desired)p.setPlaybackSpeed(desired)
            p.playWhenReady=true
        }
        if(uri==null || !AppState.bgVideoSound || soundId!=AppState.bgId) {
            soundtrack?.release()
            soundtrack=null
            soundId=null
        }
        if(uri!=null && AppState.bgVideoSound && audible) {
            val audio=soundtrack ?: newPlayer().also {
                it.trackSelectionParameters=it.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO,true).build()
                it.setMediaItem(MediaItem.fromUri(uri))
                it.prepare()
                soundtrack=it
                soundId=AppState.bgId
            }
            audio.volume=(AppState.bgVideoVol/100f).let { it*it }*fadeNow
            audio.playWhenReady=true
        } else soundtrack?.playWhenReady=false

        // ---- синтез и свой звук
        val sfx = resolvedSfx()
        val vol = AppState.sfxVol / 100f
        synth.update(sfx.takeIf { it in SynthKinds.ids }, vol * fadeNow, audible)

        if (sfx.startsWith("user:")) {
            val f = UserMedia.file(app, UserMedia.Kind.Sound, sfx.removePrefix("user:"))
            if (f == null) {
                fx?.let { it.playWhenReady = false; it.clearMediaItems() }
                loadedFxId = null
            } else {
                val p = ensureFx()
                if (loadedFxId != sfx) {
                    p.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
                    p.prepare()
                    loadedFxId = sfx
                }
                p.volume = vol * vol * fadeNow
                p.playWhenReady = audible
            }
        } else {
            fx?.let { if (it.playWhenReady) it.playWhenReady = false }
            if (loadedFxId != null) { fx?.clearMediaItems(); loadedFxId = null }
        }
    }

    // ---------------------------------------------------------------- плееры

    private fun newPlayer(): ExoPlayer = ExoPlayer.Builder(app)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            false, // без аудиофокуса: книга не должна ставиться на паузу
        )
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
        .also { it.repeatMode = Player.REPEAT_MODE_ONE }

    private fun ensureVideo(): ExoPlayer {
        video?.let { return it }
        val p = newPlayer()
        p.trackSelectionParameters=p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,true).build()
        p.volume=0f
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width <= 0 || videoSize.height <= 0) return
                var w = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt()
                var h = videoSize.height
                if (videoSize.unappliedRotationDegrees % 180 != 0) { val t = w; w = h; h = t }
                videoWidth = w; videoHeight = h
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (tracks.groups.isNotEmpty()) videoHasAudio = tracks.containsType(C.TRACK_TYPE_AUDIO)
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLog.add("E", "ambience", "Ролик не воспроизводится: ${error.errorCodeName}", error)
            }
        })
        attached?.let { p.setVideoTextureView(it) }
        video = p
        return p
    }

    private fun ensureFx(): ExoPlayer {
        fx?.let { return it }
        val p = newPlayer()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                AppLog.add("E", "ambience", "Свой звук не воспроизводится: ${error.errorCodeName}", error)
            }
        })
        fx = p
        return p
    }
}
