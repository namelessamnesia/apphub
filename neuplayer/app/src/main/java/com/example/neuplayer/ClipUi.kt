package com.example.neuplayer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.delay

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Оверлей 8 — «Клип» (меню плеера ⋮ → «Смотреть клип»).
 * Музыка ставится на паузу, ищется клип к текущему треку (`ClipFinder`), играет `ClipPlayer`.
 * При закрытии музыка возвращается, если играла до клипа. Полноэкранный режим — поворот в альбомную ориентацию.
 */
@Composable
fun ClipScreen(c: PlayerController, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val activity = remember(ctx) { ctx.findActivity() }
    val clip = remember { ClipPlayer(ctx.applicationContext, scope) }
    val wasPlaying = remember { c.isPlaying }
    var fullscreen by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }

    // что играет сейчас: онлайн-трек или файл из библиотеки (запоминаем на момент открытия)
    val web = remember { c.web }
    val local = remember { c.current }
    val artist = web?.artist ?: local?.let { artistOf(it) }.orEmpty()
    val title = web?.title ?: local?.title.orEmpty()
    val noTrack = title.isBlank()
    val searchUrl = "https://www.youtube.com/results?search_query=" + Uri.encode("$artist $title official video".trim())

    LaunchedEffect(Unit) {
        c.pause()
        if (!noTrack) {
            // онлайн-трек с YouTube уже сам по себе ролик: ставим его первым в список
            val own = web?.takeIf { "youtu" in it.url && !it.isAlbum }
            clip.start(ClipFinder.Query(artist, title, web?.durationMs ?: local?.durationMs ?: 0L), own)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            clip.tick()
            delay(250)
        }
    }

    // ушли из приложения — клип на паузу
    DisposableEffect(Unit) {
        val owner = activity as? LifecycleOwner
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) clip.pause() }
        owner?.lifecycle?.addObserver(obs)
        onDispose {
            owner?.lifecycle?.removeObserver(obs)
            clip.release()
            if (activity != null) {
                WindowCompat.getInsetsController(activity.window, view).show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            if (wasPlaying) c.resume()
        }
    }

    // полный экран: альбомная ориентация и скрытые системные панели
    val wasFs = remember { booleanArrayOf(false) }
    LaunchedEffect(fullscreen) {
        val act = activity ?: return@LaunchedEffect
        val ctl = WindowCompat.getInsetsController(act.window, view)
        if (fullscreen) {
            wasFs[0] = true
            controls = true
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        } else if (wasFs[0]) {
            wasFs[0] = false
            ctl.show(WindowInsetsCompat.Type.systemBars())
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    // в полноэкранном режиме панель управления сама прячется через 3 секунды
    LaunchedEffect(controls, clip.playing, fullscreen) {
        if (fullscreen && controls && clip.playing) {
            delay(3000)
            controls = false
        }
    }

    val cur = clip.candidates.getOrNull(clip.index)

    if (fullscreen) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            VideoBox(clip, Modifier.aspectRatio(clip.ratio), showSpinner = !noTrack) { }
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controls = !controls }
            )
            if (controls) {
                Box(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.align(Alignment.TopStart).fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { fullscreen = false }) {
                            Icon(Icons.Rounded.FullscreenExit, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            cur?.title ?: title, Modifier.weight(1f).padding(end = 12.dp),
                            color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 32.dp, vertical = 8.dp)
                    ) {
                        ClipSeek(clip)
                        ClipButtons(clip, fullscreen = true) { fullscreen = false }
                    }
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar(
            title = "КЛИП",
            onBack = onClose,
            menu = {
                IconButton(onClick = { fullscreen = true }) {
                    Icon(Icons.Rounded.Fullscreen, null, tint = Neu.accent, modifier = Modifier.size(22.dp))
                }
            }
        )
        VideoBox(clip, Modifier.fillMaxWidth().aspectRatio(clip.ratio), showSpinner = !noTrack) { clip.togglePlay() }

        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text(
                when {
                    noTrack -> "Сначала включите трек"
                    cur != null -> cur.title
                    clip.searching -> "Ищу клип…"
                    else -> title
                },
                Modifier.fillMaxWidth(),
                color = Neu.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                cur?.artist ?: "",
                Modifier.fillMaxWidth().padding(top = 2.dp),
                color = Neu.textDim,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            ClipSeek(clip)
            Spacer(Modifier.height(4.dp))
            ClipButtons(clip, fullscreen = false) { fullscreen = true }
        }

        if (clip.candidates.size > 1) {
            Text(
                "ДРУГИЕ ВАРИАНТЫ",
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 4.dp),
                color = Neu.textFaint,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(clip.candidates) { i, w ->
                    ClipRow(w, current = i == clip.index) { clip.select(i) }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }

        if (!noTrack) {
            NeuPrimaryButton(
                "Открыть в YouTube",
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp)
            ) { openInBrowser(ctx, cur?.url ?: searchUrl) }
        }
    }
}

/** Видео (TextureView под ExoPlayer) с крутилкой загрузки и текстом ошибки. Тап по видео — `onTap`. */
@Composable
private fun VideoBox(clip: ClipPlayer, modifier: Modifier, showSpinner: Boolean, onTap: () -> Unit) {
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { context -> TextureView(context).also { clip.player.setVideoTextureView(it) } },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap
            )
        )
        if (clip.loading && showSpinner && clip.error.isEmpty()) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(34.dp), color = Neu.accent, strokeWidth = 3.dp)
        }
        if (clip.error.isNotEmpty()) {
            Text(
                clip.error,
                Modifier.align(Alignment.Center).padding(20.dp),
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Полоса перемотки и время. */
@Composable
private fun ClipSeek(clip: ClipPlayer) {
    var dragging by remember { mutableStateOf(false) }
    var dragP by remember { mutableFloatStateOf(0f) }
    val dur = clip.durationMs
    val progress = if (dragging) dragP else if (dur > 0) (clip.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val shown = if (dragging) (dragP * dur).toLong() else clip.positionMs
    Column(Modifier.fillMaxWidth()) {
        NeuSlider(
            progress = progress,
            onChange = { dragging = true; dragP = it },
            onDone = {
                if (dragging) {
                    clip.seekTo((dragP * clip.durationMs).toLong())
                    dragging = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(shown), color = Neu.text, fontSize = 11.sp)
            Text(fmt(dur), color = Neu.textDim, fontSize = 11.sp)
        }
    }
}

/** −10 с · пауза/играть · +10 с · полный экран. */
@Composable
private fun ClipButtons(clip: ClipPlayer, fullscreen: Boolean, onFullscreen: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { clip.seekBy(-10_000L) }) {
            Icon(Icons.Rounded.Replay10, null, tint = Neu.accent, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        SquareBtn(if (clip.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, Neu.accent) { clip.togglePlay() }
        Spacer(Modifier.width(14.dp))
        IconButton(onClick = { clip.seekBy(10_000L) }) {
            Icon(Icons.Rounded.Forward10, null, tint = Neu.accent, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        IconButton(onClick = onFullscreen) {
            Icon(
                if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                null, tint = Neu.accent, modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** Строка списка вариантов: превью 16:9, название, канал и длительность. Выбранный — «вдавлен». */
@Composable
private fun ClipRow(w: WebTrack, current: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .then(if (current) Modifier.neuInset(16.dp) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteImage(
            w.artUrl,
            Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(10.dp)),
            Icons.Rounded.OndemandVideo,
            null,
            disc = false
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                w.title,
                color = Neu.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val sub = listOf(w.artist, if (w.durationMs > 0) fmt(w.durationMs) else "")
                .filter { it.isNotEmpty() }.joinToString(" · ")
            Text(sub, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
