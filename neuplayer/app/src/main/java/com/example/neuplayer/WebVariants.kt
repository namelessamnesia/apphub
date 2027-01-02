package com.example.neuplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Для какого трека подбирается другой вариант.
 * index ≥ 0 — трек плейлиста (его заменят); index = -1 — трек, не найденный при импорте (label — его строка в «не нашлось»).
 */
data class VariantTarget(val index: Int, val label: String, val want: ImportItem) {
    companion object {
        /** Из строки «Исполнитель — Название», как её записывает импорт. */
        fun fromSkipped(label: String): VariantTarget {
            val k = label.indexOf(" — ")
            val want = if (k > 0) ImportItem(label.substring(k + 3).trim(), label.substring(0, k).trim()) else ImportItem(label.trim(), "")
            return VariantTarget(-1, label, want)
        }

        fun fromTrack(index: Int, w: WebTrack): VariantTarget {
            val want = if (w.sourceLabel.isBlank()) ImportItem(w.title, w.artist, w.durationMs)
                else fromSkipped(w.sourceLabel).want.copy(durationMs=w.sourceMs)
            return VariantTarget(index,"",want)
        }
    }
}

/** Поиск вариантов одного трека сразу по нескольким источникам. */
object WebVariants {
    private const val PER_SOURCE = 6
    private const val MAX = 12

    fun initialQuery(want: ImportItem): String =
        (TrackMatcher.primaryArtist(want.artist) + " " + TrackMatcher.cleanTitle(want.title)).trim()

    /**
     * Результаты источников вместе: без альбомов и повторов, самые похожие на `want` первыми.
     * Непохожие (ремиксы, другая длина) не отбрасываются, а уходят вниз: выбирает человек, ему виднее.
     */
    suspend fun search(want: ImportItem, query: String, sources: Collection<WebSource>): List<WebTrack> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val all = coroutineScope {
            sources.map { src ->
                async {
                    try {
                        WebSearch(src, q).first().filter { !it.isAlbum && it.url.isNotBlank() }.take(PER_SOURCE)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll()
        }
        return all.flatten().distinctBy { it.url }.sortedByDescending { TrackMatcher.score(want, it) }.take(MAX)
    }
}

/** Окно «Другой вариант»: поиск по источникам, прослушивание и замена трека плейлиста выбранным вариантом. */
@Composable
internal fun VariantDialog(
    c: PlayerController,
    store: WebPlaylistStore,
    playlistId: Long,
    target: VariantTarget,
    onSearchOnline: (String) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.runtime.DisposableEffect(c) {
        onDispose { c.stopVariantPreview() }
    }
    val want = target.want
    var query by remember { mutableStateOf(WebVariants.initialQuery(want)) }
    var results by remember { mutableStateOf<List<WebTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var gen by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val sources = remember { store.savedSources() }

    fun doSearch() {
        gen += 1
        val mine = gen
        loading = true
        scope.launch {
            try {
                val r = WebVariants.search(want, query, sources)
                if (mine == gen) {
                    results = r
                    searched = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (mine == gen) searched = true
            } finally {
                if (mine == gen) loading = false
            }
        }
    }
    LaunchedEffect(Unit) { doSearch() }

    NeuDialog(onDismiss) {
        Text(
            if (target.index >= 0) "Другой вариант" else "Подобрать вручную",
            color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(want.label, color = Neu.textDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().height(48.dp).neuInset(24.dp).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
                cursorBrush = SolidColor(Neu.text),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Ищу в: " + sources.joinToString(", ") { it.label },
                color = Neu.textFaint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Искать", color = Neu.accent, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { doSearch() }.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            when {
                loading -> Text("Ищу…", color = Neu.textDim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                results.isEmpty() && searched -> Text(
                    "Ничего не нашлось. Поменяй запрос: например, убери лишнее из названия.",
                    color = Neu.textFaint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp)
                )
                else -> results.forEach { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                store.rememberChoice(if (target.index >= 0) want.label else target.label,t)
                                if (target.index >= 0) store.replaceTrack(playlistId, target.index, t)
                                else store.resolveSkipped(playlistId, target.label, t)
                                onDismiss()
                            }
                            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = listOf(t.artist, if (t.durationMs > 0) fmt(t.durationMs) else "", t.sourceName)
                                .filter { it.isNotEmpty() }.joinToString(" · ")
                            Text(sub, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { c.previewVariant(t) },
                            contentAlignment = Alignment.Center
                        ) { DuoIcon(if (c.previewUrl == t.url) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 24.dp) }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Искать в «Онлайн»", color = Neu.accent, fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSearchOnline(want.label); onDismiss() }
                    .padding(horizontal = 6.dp, vertical = 8.dp)
            )
            Text(
                "Закрыть", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
