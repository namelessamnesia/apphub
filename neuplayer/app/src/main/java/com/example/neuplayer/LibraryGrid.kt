package com.example.neuplayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class DiscItem(val key: String, val art: Track?, val title: String, val subtitle: String, val photoOf: String? = null, val onClick: () -> Unit)

/* Раздел библиотеки сеткой: по три неподвижных диска в ряд. */
@Composable
fun DiscGrid(
    list: List<DiscItem>,
    style: Int,
    letters: ((Int) -> String)? = null,
    header: (@Composable () -> Unit)? = null
) {
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (header != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(list, key = { it.key }) { i ->
            Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = i.onClick)) {
                val tape = if (style >= 2) Shell(i.title, style) else null
                val square = Modifier.fillMaxWidth().aspectRatio(when (style) { 2 -> 0.64f; 4 -> 0.71f; else -> 1f })
                if (i.photoOf != null) ArtistThumb(i.photoOf, i.art, square, disc = true, tape = tape)
                else ArtImage(i.art, square, disc = true, tape = tape)
                Spacer(Modifier.height(6.dp))
                Text(i.title, color = Neu.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(i.subtitle, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (letters != null) {
        FastScroller(
            list.size, { state.firstVisibleItemIndex }, letters,
            { i -> scope.launch { state.scrollToItem(i) } },
            Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 100.dp)
        )
    }
    }
}

@Composable
fun LibDiscToggles() {
    val ctx = LocalContext.current
    val names = listOf("Выкл — обычный список", "Диски", "Кассеты", "Дискеты", "Карточки")
    listOf(
        Triple("Альбомы", "lib_albums", Look.libAlbums),
        Triple("Плейлисты и «Избранное»", "lib_playlists", Look.libPlaylists),
        Triple("Артисты", "lib_artists", Look.libArtists)
    ).forEach { (label, key, style) ->
        SheetToggle(label, sub = names[style], checked = style > 0) { Look.cycleLib(ctx, key) }
    }
}
