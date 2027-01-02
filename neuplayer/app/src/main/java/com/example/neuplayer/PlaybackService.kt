package com.example.neuplayer

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var controller: PlayerController
    private val pulse = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val p = session?.player ?: return
            controller.serviceTick(p)
            pulse.postDelayed(this, if (!p.isPlaying) 1000L else if (controller.sound.fading || controller.sound.b >= 0) 50L else 250L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // MediaCodec для обычных форматов, FFmpeg как запасной декодер (ALAC и др.)
        val renderers: RenderersFactory = NextRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        // Источники данных: файлы, радио и интернет-потоки. Адреса `neuweb://…` (SoundCloud, YouTube) превращаются
        // в настоящие в момент загрузки (см. WebMusic.kt); всё остальное проходит без изменений.
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        val upstream = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http), WebResolver())
        // уже слушанные онлайн-треки играют с диска (кэш только для `neuweb://`, радио и файлы идут мимо него)
        val sources = WebCacheSource.Factory(this, upstream)
        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(sources))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(LONG_BACK_MS)
            .setSeekForwardIncrementMs(LONG_FWD_MS)
            .build()
        // история радио пишется в сервисе, чтобы песни копились и с выключенным экраном
        player.addListener(object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
                val item = player.currentMediaItem ?: return
                if (!item.mediaId.startsWith("radio:")) return
                val station = item.mediaMetadata.title?.toString().orEmpty()
                val song = mediaMetadata.title?.toString()?.trim().orEmpty()
                if (song.isNotEmpty() && song != station) RadioLog.add(applicationContext, song, station)
            }
        })
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioFx.attach(applicationContext, audioSessionId)
            }
        })
        AudioFx.attach(applicationContext, player.audioSessionId)
        LongPlay.attach(applicationContext, player) // место и скорость длинных записей, откат после паузы
        // виджет плеера: обновляется при смене трека, паузе и новых метаданных (название песни в радио)
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED
                    )
                ) PlayerWidget.onPlayerChanged(applicationContext, p)
            }
        })
        PlayerWidget.onPlayerChanged(applicationContext, player)
        val handler = android.os.Handler(player.applicationLooper)
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (session?.player !== player) return
                if (player.isPlaying) PlayerWidget.tick(applicationContext, player)
                handler.postDelayed(this, 2000)
            }
        }, 2000)
        session = MediaSession.Builder(this, player).build()
        controller = PlayerController.obtain(applicationContext)
        controller.attachEngine(player)
        pulse.post(tick)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        pulse.removeCallbacks(tick)
        session?.run {
            controller.detachEngine(player)
            player.release()
            release()
        }
        session = null
        LongPlay.detach()
        AudioFx.release()
        PlayerWidget.onServiceStopped(applicationContext)
        super.onDestroy()
    }
}
