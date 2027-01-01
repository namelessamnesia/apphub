package com.example.neuplayer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * Виджет плеера: обложка, название, исполнитель и кнопки как на экране плеера:
 * перемешать, назад, пауза/play, вперёд, повтор.
 *
 * Состояние пишет сервис ([PlaybackService] зовёт [onPlayerChanged]), поэтому виджет живёт и при закрытом
 * приложении. Показывается последний трек и после остановки сервиса, но тогда кнопки открывают приложение:
 * очередь восстанавливается там. Цвета берутся из выбранной темы («Оформление»).
 */
class PlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context)

    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.action
        if (a == ACT_PREV || a == ACT_PLAY || a == ACT_NEXT || a == ACT_SHUFFLE || a == ACT_REPEAT) control(context.applicationContext, a) else super.onReceive(context, intent)
    }

    /** Кнопка виджета: подключаемся к сессии, шлём команду, через долю секунды отпускаем. */
    private fun control(app: Context, action: String) {
        val pending = goAsync()
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                if (c.mediaItemCount > 0) when (action) {
                    ACT_PLAY -> if (c.isPlaying) c.pause() else c.play()
                    ACT_NEXT -> if (c.hasNextMediaItem()) c.seekToNextMediaItem()
                    ACT_PREV -> c.seekToPrevious()
                    ACT_SHUFFLE -> c.shuffleModeEnabled = !c.shuffleModeEnabled
                    ACT_REPEAT -> c.repeatMode = when (c.repeatMode) { // тот же круг, что в плеере
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            } catch (_: Exception) {
            }
            // команда уходит в сервис не мгновенно — освобождаем контроллер чуть позже
            Handler(Looper.getMainLooper()).postDelayed({
                try { MediaController.releaseFuture(future) } catch (_: Exception) { }
                pending.finish()
            }, 600)
        }, ContextCompat.getMainExecutor(app))
    }

    companion object {
        const val ACT_PREV = "com.example.neuplayer.widget.PREV"
        const val ACT_PLAY = "com.example.neuplayer.widget.PLAY"
        const val ACT_NEXT = "com.example.neuplayer.widget.NEXT"
        const val ACT_SHUFFLE = "com.example.neuplayer.widget.SHUFFLE"
        const val ACT_REPEAT = "com.example.neuplayer.widget.REPEAT"
        private const val PREFS = "neu_widget"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var coverJob: Job? = null

        /** Сервис сообщает: сменился трек, пауза/play, метаданные или очередь. */
        fun onPlayerChanged(ctx: Context, p: Player) {
            val app = ctx.applicationContext
            val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val item = p.currentMediaItem
            val e = sp.edit()
            e.putBoolean("live", item != null)
            e.putBoolean("playing", p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING))
            var loadFor: MediaItem? = null
            if (item != null) {
                e.putBoolean("shuffle", p.shuffleModeEnabled)
                e.putInt("repeat", p.repeatMode)
                val md = p.mediaMetadata // для радио здесь уже название песни из потока
                e.putString("title", md.title?.toString() ?: item.mediaMetadata.title?.toString().orEmpty())
                e.putString("artist", md.artist?.toString() ?: item.mediaMetadata.artist?.toString().orEmpty())
                if (sp.getString("id", null) != item.mediaId) {
                    e.putString("id", item.mediaId)
                    e.putBoolean("cover", false)
                    loadFor = item
                }
            }
            e.putLong("pos", p.currentPosition)
            e.putLong("dur", p.duration.coerceAtLeast(0L))
            e.apply()
            render(app)
            if (loadFor != null) loadCover(app, loadFor)
        }

        /** Раз в пару секунд во время игры: двигаем волну. */
        fun tick(ctx: Context, p: Player) {
            val app = ctx.applicationContext
            if (AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, PlayerWidget::class.java)).isEmpty()) return
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("pos", p.currentPosition).putLong("dur", p.duration.coerceAtLeast(0L)).apply()
            render(app)
        }

        @Volatile private var amps: Pair<String, FloatArray?>? = null

        private fun ampsFor(app: Context, id: String, dur: Long): FloatArray? {
            amps?.let { if (it.first == id) return it.second }
            val n = id.toLongOrNull() ?: return null
            if (dur <= 0) return null
            amps = id to null // пока считается — чтобы не запускать повторно
            scope.launch {
                val a = try { WaveData.get(app, Track(n, "", "", "", "", 0, dur)) } catch (_: Exception) { null }
                if (amps?.first == id) {
                    amps = id to a
                    render(app)
                }
            }
            return null
        }

        /** Сервис остановлен: оставляем последний трек, кнопки теперь открывают приложение. */
        fun onServiceStopped(ctx: Context) {
            val app = ctx.applicationContext
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("live", false).putBoolean("playing", false).apply()
            render(app)
        }

        /** Обложка: сначала из файла/MediaStore, затем из интернета (тот же кэш, что в приложении). */
        private fun loadCover(app: Context, item: MediaItem) {
            coverJob?.cancel()
            coverJob = scope.launch {
                val id = item.mediaId.toLongOrNull() ?: return@launch
                var b: Bitmap? = try {
                    app.contentResolver.loadThumbnail(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), Size(320, 320), null)
                } catch (_: Exception) { null }
                if (b == null && app.getSharedPreferences("neu", Context.MODE_PRIVATE).getBoolean("online_covers", true)) {
                    val md = item.mediaMetadata
                    val artist = md.artist?.toString().orEmpty()
                    val t = Track(
                        id, md.title?.toString().orEmpty(), artist, md.albumTitle?.toString().orEmpty(),
                        md.albumArtist?.toString() ?: artist, 0, 0L
                    )
                    b = Online.cover(app, t)
                }
                val src = b ?: run {
                    RandomCover.playing(id)
                    render(app)
                    return@launch
                }
                try {
                    FileOutputStream(File(app.filesDir, "widget_cover.jpg")).use { square(src, 240).compress(Bitmap.CompressFormat.JPEG, 90, it) }
                } catch (_: Exception) { return@launch }
                val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (sp.getString("id", null) == item.mediaId) { // за время загрузки трек мог смениться
                    sp.edit().putBoolean("cover", true).apply()
                    render(app)
                }
            }
        }

        private fun square(b: Bitmap, px: Int): Bitmap {
            val s = minOf(b.width, b.height)
            val sq = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
            return Bitmap.createScaledBitmap(sq, px, px, true)
        }

        private fun action(app: Context, code: Int, act: String): PendingIntent =
            PendingIntent.getBroadcast(
                app, code, Intent(app, PlayerWidget::class.java).setAction(act),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        /** Перерисовать все виджеты плеера по сохранённому состоянию. */
        fun render(ctx: Context) {
            val app = ctx.applicationContext
            WaveTex.init(app)
            MayhemArt.init(app)
            BravaArt.init(app)
            val mgr = AppWidgetManager.getInstance(app)
            val cn = ComponentName(app, PlayerWidget::class.java)
            if (mgr.getAppWidgetIds(cn).isEmpty()) return
            val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val themeKey = ArtistThemes.activeKey ?: app.getSharedPreferences("neu", Context.MODE_PRIVATE).getString("theme", null)
            val c = ThemeStore.find(app, themeKey) ?: Colorways.all.first { it.key == "esfeer" }
            RandomCover.theme = c.fx
            RandomCover.themeCovers = app.getSharedPreferences("neu", Context.MODE_PRIVATE).getBoolean("theme_covers", true)
            val live = sp.getBoolean("live", false)
            val playing = sp.getBoolean("playing", false)
            val title = sp.getString("title", null)
            val cover = File(app.filesDir, "widget_cover.jpg")
            val bmp = if (title != null && sp.getBoolean("cover", false) && cover.exists()) BitmapFactory.decodeFile(cover.path) else null

            val v = RemoteViews(app.packageName, R.layout.widget_player)
            v.setTextViewText(R.id.pw_title, title ?: "Ничего не играет")
            v.setTextViewText(R.id.pw_artist, if (title == null) "Нажми, чтобы открыть" else sp.getString("artist", "").orEmpty())
            v.setTextColor(R.id.pw_title, c.text.toArgb())
            v.setTextColor(R.id.pw_artist, c.textDim.toArgb())
            val id = sp.getString("id", null).orEmpty()
            val seed = id.toLongOrNull() ?: 0L
            val art = bmp ?: BitmapFactory.decodeResource(app.resources, RandomCover.peek(seed),
                BitmapFactory.Options().apply { inSampleSize = 2; inScaled = false })
            val shown = if (c.fx != "chladni" && c.fx != MAYHEM_BW && c.fx != ALEPH_THEME) art else
                android.graphics.Bitmap.createBitmap(art.width, art.height, Bitmap.Config.ARGB_8888).also { g ->
                    val p = android.graphics.Paint()
                    p.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
                    android.graphics.Canvas(g).drawBitmap(art, 0f, 0f, p)
                }
            val side = WidgetOpt.COVER.read(app)
            val look = app.getSharedPreferences("neu", Context.MODE_PRIVATE)
            val face = if (!look.getBoolean("disc", false)) shown
                else discBitmap(app, shown, look.getBoolean("disc_tint", false) && c.fx != "chladni")
            for ((view, name) in listOf(R.id.pw_cover to "left", R.id.pw_cover_r to "right")) {
                v.setImageViewBitmap(view, face)
                v.setViewVisibility(view, if (side == name) View.VISIBLE else View.GONE)
            }
            val bg = WidgetOpt.BG.read(app)
            when (bg) {
                "logo", "cover" -> {
                    val src = if (bg == "cover") shown else BitmapFactory.decodeResource(app.resources, R.drawable.logo_full,
                        BitmapFactory.Options().apply { inSampleSize = 2; inScaled = false })
                    v.setImageViewBitmap(R.id.pw_bg, widgetBackdrop(src))
                    v.setInt(R.id.pw_bg, "setColorFilter", 0)
                }
                else -> {
                    v.setImageViewResource(R.id.pw_bg, R.drawable.widget_player_bg)
                    v.setInt(R.id.pw_bg, "setColorFilter", c.bg.toArgb())
                }
            }
            v.setViewVisibility(R.id.pw_bg, if (bg == "clear") View.INVISIBLE else View.VISIBLE)
            val text = WidgetOpt.TEXT.read(app)
            v.setViewVisibility(R.id.pw_title, if (text == "none") View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.pw_artist, if (text == "both") View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.pw_buttons, if (WidgetOpt.BUTTONS.read(app) == "on") View.VISIBLE else View.GONE)
            val style = WidgetOpt.WAVE.read(app)
            val slot = if (WidgetOpt.POS.read(app) == "bottom") R.id.pw_wave_low else R.id.pw_wave
            for (view in intArrayOf(R.id.pw_wave, R.id.pw_wave_low)) v.setViewVisibility(view, View.GONE)
            if (style != "none" && title != null) {
                val dur = sp.getLong("dur", 0L)
                val progress = if (dur > 0) sp.getLong("pos", 0L).toFloat() / dur else 0f
                v.setImageViewBitmap(slot, widgetWave(style, ampsFor(app, id, dur), seed, progress, c))
                v.setViewVisibility(slot, View.VISIBLE)
            }
            // кнопки те же, что `ControlsRow` на экране: выключенные перемешивание/повтор приглушены,
            // включённые — с точкой; в радио «назад/вперёд» приглушены
            val shuffle = sp.getBoolean("shuffle", false)
            val repeat = sp.getInt("repeat", Player.REPEAT_MODE_OFF)
            val repeating = repeat != Player.REPEAT_MODE_OFF
            val skip = if (id.startsWith("radio:")) 0.4f else 1f
            v.setImageViewBitmap(R.id.pw_shuffle_icon, widgetButton("shuffle", c, if (shuffle) 1f else 0.62f, shuffle))
            v.setImageViewBitmap(R.id.pw_prev_icon, widgetButton("prev", c, skip))
            v.setImageViewBitmap(R.id.pw_play_icon, widgetButton(if (playing) "pause" else "play", c))
            v.setImageViewBitmap(R.id.pw_next_icon, widgetButton("next", c, skip))
            v.setImageViewBitmap(R.id.pw_repeat_icon, widgetButton(
                if (repeat == Player.REPEAT_MODE_ONE) "repeat_one" else "repeat", c, if (repeating) 1f else 0.62f, repeating))

            val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
            val open = launch?.let { PendingIntent.getActivity(app, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
            if (open != null) {
                for (id in intArrayOf(R.id.pw_cover, R.id.pw_cover_r, R.id.pw_wave, R.id.pw_wave_low, R.id.pw_bg, R.id.pw_title, R.id.pw_artist)) v.setOnClickPendingIntent(id, open)
            }
            // пока сервис не играет и очереди нет, кнопки открывают приложение (там восстанавливается очередь)
            fun button(code: Int, act: String): PendingIntent = if (!live && open != null) open else action(app, code, act)
            v.setOnClickPendingIntent(R.id.pw_prev, button(1, ACT_PREV))
            v.setOnClickPendingIntent(R.id.pw_play, button(2, ACT_PLAY))
            v.setOnClickPendingIntent(R.id.pw_next, button(3, ACT_NEXT))
            v.setOnClickPendingIntent(R.id.pw_shuffle, button(4, ACT_SHUFFLE))
            v.setOnClickPendingIntent(R.id.pw_repeat, button(5, ACT_REPEAT))
            mgr.updateAppWidget(cn, v)
        }
    }
}
