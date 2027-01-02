package com.example.neuplayer

/*
 * Этап 6: длинные записи (аудиокниги, подкасты, миксы от 15 минут).
 * Для них запоминаются место и скорость, есть перемотка −10/+30 с, после долгой паузы плеер
 * возвращается на 10 с назад, а на главной появляется полка «Продолжить».
 *
 * Место пишет сам плеер-сервис (PlaybackService), а не экран: книгу слушают с выключенным экраном,
 * и приложение к этому времени может быть уже закрыто.
 */

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlin.math.abs
import kotlin.math.max

/** С этой длины трек считается длинной записью (книги из папок «audiobook» и «аудиокниги» — всегда). */
const val LONG_MIN_MS = 15 * 60_000L
const val LONG_BACK_MS = 10_000L
const val LONG_FWD_MS = 30_000L

/** Пауза дольше этой считается долгой: после неё запись откатывается назад. */
const val LONG_PAUSE_MS = 60_000L
const val LONG_ROLLBACK_MS = 10_000L

/** Начало (первые секунды) не запоминаем: запись и так начнётся с начала. */
const val LONG_SKIP_START_MS = 10_000L

/** Осталось меньше — считаем, что дослушано, и забываем место. */
const val LONG_TAIL_MS = 15_000L

/** На полку «Продолжить» попадает то, что слушали хотя бы полминуты (книги — всегда). */
const val LONG_SHELF_MIN_MS = 30_000L

data class LongState(val pos: Long, val dur: Long, val at: Long, val speed: Float)

// <store>
/** Места и скорости длинных записей; хранится одной строкой, чтобы не тащить лишнее. */
class LongStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val onChange: () -> Unit = {},
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    private val map = LinkedHashMap<Long, LongState>()

    /** Скорость для записей, у которых своей ещё нет: та, что выбрали в последний раз. */
    var defaultSpeed = 1f
        private set

    init {
        // формат: «скорость по умолчанию», дальше записи «id,позиция,длина,время,скорость» через «;»
        val parts = read().orEmpty().split(';')
        parts.firstOrNull()?.toFloatOrNull()?.let { defaultSpeed = it }
        for (e in parts.drop(1)) {
            val f = e.split(',')
            if (f.size < 5) continue
            val id = f[0].toLongOrNull() ?: continue
            map[id] = LongState(f[1].toLongOrNull() ?: 0L, f[2].toLongOrNull() ?: 0L, f[3].toLongOrNull() ?: 0L, f[4].toFloatOrNull() ?: 0f)
        }
    }

    private fun persist() {
        while (map.size > 200) {
            val oldest = map.entries.minByOrNull { it.value.at }?.key ?: break
            map.remove(oldest)
        }
        write(defaultSpeed.toString() + map.entries.joinToString("") { (id, s) -> ";$id,${s.pos},${s.dur},${s.at},${s.speed}" })
        onChange()
    }

    fun merge(rows: Map<Long, LongState>) {
        for ((id, value) in rows) if ((map[id]?.at ?: 0) < value.at) map[id] = value
        persist()
    }

    fun snapshot() = map.toMap()
    fun get(id: Long): LongState? = map[id]

    /** Запомнить место. Дослушанное почти до конца (меньше 15 с) забывается. */
    fun save(id: Long, pos: Long, dur: Long) {
        val old = map[id]
        val d = if (dur > 0) dur else old?.dur ?: 0L
        if (d > 0 && pos >= d - LONG_TAIL_MS) {
            finish(id)
            return
        }
        map[id] = LongState(pos.coerceAtLeast(0L), d, now(), old?.speed ?: 0f)
        persist()
    }

    /** Дослушали до конца: место больше не нужно. */
    fun finish(id: Long) {
        if (map.remove(id) != null) persist()
    }

    fun setSpeed(id: Long, v: Float) {
        defaultSpeed = v
        map[id] = (map[id] ?: LongState(0L, 0L, now(), v)).copy(speed = v)
        persist()
    }

    fun speedFor(id: Long): Float = map[id]?.speed?.takeIf { it > 0f } ?: defaultSpeed

    /** С какого места начинать. Если запись оставили надолго, отступаем на 10 с, чтобы вспомнить, о чём шла речь. */
    fun resumePos(id: Long): Long {
        val s = map[id] ?: return 0L
        if (s.pos < LONG_SKIP_START_MS) return 0L
        return if (now() - s.at > LONG_PAUSE_MS) max(0L, s.pos - LONG_ROLLBACK_MS) else s.pos
    }

    /** Полка «Продолжить»: недавние сверху, у книги только та глава, на которой остановились. */
    fun shelf(tracks: Map<Long, Track>, limit: Int = 12): List<Pair<Track, LongState>> {
        val seen = HashSet<String>()
        val out = ArrayList<Pair<Track, LongState>>()
        for (e in map.entries.sortedByDescending { it.value.at }) {
            val t = tracks[e.key] ?: continue
            if (e.value.pos < LONG_SHELF_MIN_MS && !t.isBook) continue
            val key = if (t.isBook && t.folder.isNotEmpty()) "b:" + t.folder else "t:" + t.id
            if (!seen.add(key)) continue
            out.add(t to e.value)
            if (out.size >= limit) break
        }
        return out
    }
}
// </store>

object LongPlay {
    private var store: LongStore? = null

    /** Меняется при каждой записи: по нему обновляется полка «Продолжить». */
    var version by mutableIntStateOf(0)
        private set

    fun init(ctx: Context) {
        if (store != null) return
        val p = ctx.applicationContext.getSharedPreferences("neu", Context.MODE_PRIVATE)
        store = LongStore(
            read = { p.getString("long_state", null) },
            write = { p.edit().putString("long_state", it).apply() },
            onChange = { version++ }
        )
    }

    fun merge(rows: Map<Long, LongState>) { store?.merge(rows) }
    fun snapshot() = store?.snapshot().orEmpty()
    fun get(id: Long): LongState? = store?.get(id)
    fun speedFor(id: Long): Float = store?.speedFor(id) ?: 1f
    fun resumePos(id: Long): Long = store?.resumePos(id) ?: 0L
    fun setSpeed(id: Long, v: Float) { store?.setSpeed(id, v) }
    fun shelf(tracks: Map<Long, Track>): List<Pair<Track, LongState>> = store?.shelf(tracks) ?: emptyList()

    fun isLongItem(item: MediaItem?): Boolean =
        item != null && item.mediaId.toLongOrNull() != null && item.mediaMetadata.extras?.getBoolean("long") == true

    private var handler: Handler? = null
    private var ticker: Runnable? = null
    private var pausedAt = 0L

    private fun durOf(p: Player): Long = p.duration.let { if (it == C.TIME_UNSET || it < 0) 0L else it }

    /** Вызывается из сервиса: следит за плеером и пишет место, скорость и откат после паузы. */
    fun attach(ctx: Context, player: Player) {
        init(ctx)
        val h = Handler(player.applicationLooper)
        handler = h
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                pausedAt = 0L
                // скорость у каждой записи своя, а у обычной музыки всегда обычная
                val want = if (isLongItem(mediaItem)) speedFor(mediaItem!!.mediaId.toLong()) else 1f
                if (abs(player.playbackParameters.speed - want) > 0.001f) player.setPlaybackSpeed(want)
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                val left = oldPosition.mediaItem
                if (left?.mediaId == newPosition.mediaItem?.mediaId) return // та же запись, просто перемотали
                if (isLongItem(left)) {
                    val id = left!!.mediaId.toLong()
                    if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) store?.finish(id)
                    else store?.save(id, oldPosition.positionMs, 0L)
                }
                // следующая глава книги началась сама: запоминаем, что книгу уже начали
                val next = newPosition.mediaItem
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && isLongItem(next)) {
                    store?.save(next!!.mediaId.toLong(), 0L, 0L)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                val item = player.currentMediaItem
                if (!isLongItem(item)) {
                    pausedAt = 0L
                    return
                }
                if (!playWhenReady) {
                    pausedAt = SystemClock.elapsedRealtime()
                    store?.save(item!!.mediaId.toLong(), player.currentPosition, durOf(player))
                } else {
                    val was = pausedAt
                    pausedAt = 0L
                    if (was > 0L && SystemClock.elapsedRealtime() - was > LONG_PAUSE_MS) {
                        player.seekTo(max(0L, player.currentPosition - LONG_ROLLBACK_MS))
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val item = player.currentMediaItem
                if (playbackState == Player.STATE_ENDED && isLongItem(item)) store?.finish(item!!.mediaId.toLong())
            }
        })
        val r = object : Runnable {
            override fun run() {
                val item = player.currentMediaItem
                if (player.isPlaying && isLongItem(item)) store?.save(item!!.mediaId.toLong(), player.currentPosition, durOf(player))
                h.postDelayed(this, 10_000)
            }
        }
        ticker = r
        h.postDelayed(r, 10_000)
    }

    fun detach() {
        ticker?.let { handler?.removeCallbacks(it) }
        ticker = null
    }
}
