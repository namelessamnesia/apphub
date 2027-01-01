package com.example.neuplayer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException

sealed interface LyricsUi
data object LyrLoading : LyricsUi
data object LyrError : LyricsUi
data class LyrReady(val lyrics: Lyrics?) : LyricsUi

private val TrActive: Color get() = Neu.trActive
private val TrIdle: Color get() = Neu.trIdle

@Composable
fun SyncedLyrics(lines: List<LyricLine>, tr: List<String>?, c: PlayerController) {
    val state = rememberLazyListState()
    val pos = c.positionMs
    val idx = lines.indexOfLast { it.timeMs <= pos + 300 }
    LaunchedEffect(lines) { state.scrollToItem(0) }
    LaunchedEffect(idx) { if (idx >= 0) state.animateScrollToItem(idx) }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 100.dp, bottom = 320.dp)
    ) {
        itemsIndexed(lines) { i, ln ->
            val active = i == idx
            val orig = ln.text.ifBlank { "♪" }
            val tt = tr?.getOrNull(i)
            // доля пропетой строки для эффекта «Прогрев»; длинные проигрыши ограничены 8 с
            val progress = if (active) {
                val len = ((lines.getOrNull(i + 1)?.timeMs ?: (ln.timeMs + 5000)) - ln.timeMs).coerceIn(500L, 8000L)
                animateFloatAsState(((pos - ln.timeMs) / len.toFloat()).coerceIn(0f, 1f), tween(500, easing = LinearEasing), label = "line")
            } else null
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { c.seekTo(ln.timeMs) }
                    .padding(vertical = 10.dp)
            ) {
                if (!active && isAnsi()) AnsiLine(orig, seed = i)
                else CompositionLocalProvider(LocalLineProgress provides progress?.let { s -> { s.value } }) { Text(
                    orig,
                    color = if (active) Neu.text else Neu.textFaint,
                    fontFamily = if (active) Look.display else null,
                    fontSize = if (active) Look.size(22f, 19f) else 18.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                ) }
                if (!tt.isNullOrBlank() && tt != ln.text) {
                    Text(
                        tt,
                        Modifier.padding(top = 3.dp),
                        color = if (active) TrActive else TrIdle,
                        fontSize = if (active) 16.sp else 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun PlainLyrics(texts: List<String>, tr: List<String>?) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 140.dp)
    ) {
        texts.forEachIndexed { i, line ->
            if (line.isBlank()) {
                Spacer(Modifier.height(16.dp))
            } else {
                Text(line, color = Neu.text, fontSize = 16.sp, lineHeight = 24.sp)
                val tt = tr?.getOrNull(i)
                if (!tt.isNullOrBlank() && tt != line) {
                    Text(
                        tt,
                        Modifier.padding(top = 2.dp),
                        color = TrActive,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun LyricsBody(t: Track, l: Lyrics, c: PlayerController) {
    androidx.compose.foundation.layout.Column(Modifier.silverShine()) { LyricsContent(t, l, c) }
}

@Composable
private fun LyricsContent(t: Track, l: Lyrics, c: PlayerController) {
    val ctx = LocalContext.current
    val texts = remember(l) {
        if (l.synced.isNotEmpty()) l.synced.map { it.text } else (l.plain ?: "").lines()
    }
    var failed by remember(t.id) { mutableStateOf(false) }
    val tr by produceState<List<String>?>(null, t.id, l, c.showTranslation) {
        value = null
        failed = false
        if (c.showTranslation && texts.any { it.isNotBlank() }) {
            value = try {
                Translate.toRussian(ctx, t.id, texts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
                null
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (failed) {
            Text(
                "Перевод недоступен: нужен интернет, чтобы скачать языковую модель",
                Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 6.dp),
                color = Neu.textFaint,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (l.synced.isNotEmpty()) SyncedLyrics(l.synced, tr, c) else PlainLyrics(texts, tr)
        }
    }
}

@Composable
fun CenterNote(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Neu.textFaint, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun LyricsPage(c: PlayerController, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val t = c.lyricsTrack // для онлайн-трека — слепок по ссылке
    var retry by remember { mutableIntStateOf(0) }
    val ui by produceState<LyricsUi>(LyrLoading, t?.id, retry) {
        val tr = t
        if (tr == null) {
            value = LyrReady(null)
        } else {
            value = LyrLoading
            value = try {
                LyrReady(Online.lyrics(ctx, tr))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LyrError
            }
        }
    }

    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                title = t?.title?.uppercase() ?: "ТЕКСТ",
                onBack = onBack,
                menu = {
                    CtlBtn(Icons.Rounded.Translate, c.showTranslation, toggle = true) {
                        c.changeShowTranslation(!c.showTranslation)
                    }
                }
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val s = ui) {
                    is LyrLoading -> CenterNote("Загрузка…")
                    is LyrError -> Column(
                        Modifier.fillMaxSize().padding(horizontal = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Не удалось загрузить текст. Проверь интернет.",
                            color = Neu.textFaint, fontSize = 15.sp, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Box(
                            Modifier
                                .neuRaised(corner = 18.dp, depth = 5.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { retry++ }
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Text("Повторить", color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    is LyrReady -> {
                        val l = s.lyrics
                        when {
                            t == null -> CenterNote("Ничего не играет")
                            l == null -> CenterNote("Текст не найден")
                            l.instrumental -> CenterNote("Инструментал")
                            l.synced.isNotEmpty() || l.plain != null -> LyricsBody(t, l, c)
                            else -> CenterNote("Текст не найден")
                        }
                    }
                }
            }
        }

        // те же кнопки, что на экране плеера: иконки «дуо» и play в овальной рамке
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
                .neuRaised(corner = 32.dp, depth = 6.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CtlBtn(Icons.Rounded.SkipPrevious, c.radio == null) { c.prev() }
            PlayPill(c, width = 88.dp, height = 52.dp, iconSize = 30.dp)
            CtlBtn(Icons.Rounded.SkipNext, c.radio == null) { c.next() }
        }
    }
}
