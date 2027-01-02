package com.example.neuplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ───────────────────────── модели представления ─────────────────────────

sealed interface Detail
data class AlbumDetail(val name: String, val artist: String) : Detail
data class ArtistDetail(val name: String) : Detail
data class PlaylistDetail(val id: Long) : Detail
data object FavDetail : Detail

/** Строка для хранения «откуда играет очередь» (переживает перезапуск приложения). */
fun Detail.encode(): String = when (this) {
    is AlbumDetail -> "al\u0001$name\u0001$artist"
    is ArtistDetail -> "ar\u0001$name"
    is PlaylistDetail -> "pl\u0001$id"
    is FavDetail -> "fav"
}

fun decodeDetail(s: String?): Detail? {
    if (s.isNullOrEmpty()) return null
    val p = s.split('\u0001')
    return when (p[0]) {
        "al" -> if (p.size >= 3) AlbumDetail(p[1], p[2]) else null
        "ar" -> if (p.size >= 2) ArtistDetail(p[1]) else null
        "pl" -> p.getOrNull(1)?.toLongOrNull()?.let { PlaylistDetail(it) }
        "fav" -> FavDetail
        else -> null
    }
}

/** Название источника для шапки плеера; null — если источника нет или он уже удалён. */
fun sourceTitle(c: PlayerController, d: Detail?): String? = when (d) {
    is PlaylistDetail -> c.playlists.firstOrNull { it.id == d.id }?.name
    is AlbumDetail -> d.name
    is ArtistDetail -> d.name
    is FavDetail -> "Избранное"
    null -> null
}

/** Навигация библиотеки (вкладка, открытый список, поиск). Хранится в App, поэтому не теряется при уходе на экран плеера. */
class LibraryNav {
    var tab by mutableIntStateOf(0)
    var detail by mutableStateOf<Detail?>(null)
    var searchOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    private val positions = LinkedHashMap<String,androidx.compose.foundation.lazy.LazyListState>()
    fun position(key: String) = positions.getOrPut(key) {
        if (positions.size >= 45) positions.remove(positions.keys.first())
        androidx.compose.foundation.lazy.LazyListState()
    }
}

data class AlbumItem(val name: String, val artist: String, val tracks: List<Track>)
data class ArtistItem(val name: String, val tracks: List<Track>)

fun tracksWord(n: Int): String {
    val m100 = n % 100
    val m10 = n % 10
    val w = if (m100 in 11..14) "треков" else when (m10) {
        1 -> "трек"
        2, 3, 4 -> "трека"
        else -> "треков"
    }
    return "$n $w"
}

// ───────────────────────── диалоги ─────────────────────────

@Composable
fun NeuDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .neuRaised(corner = 28.dp, depth = 10.dp)
                .clip(RoundedCornerShape(28.dp))
                .padding(22.dp),
            content = content
        )
    }
}

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(200)
        try { fr.requestFocus() } catch (_: Exception) {}
    }
    NeuDialog(onDismiss) {
        Text(title, color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .neuInset(24.dp)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (text.isEmpty()) Text("Название", color = Neu.textFaint, fontSize = 14.sp)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
                cursorBrush = SolidColor(Neu.text),
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Отмена", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(10.dp))
            NeuPrimaryButton(confirmLabel) { if (text.isNotBlank()) onConfirm(text) }
        }
    }
}

@Composable
fun ConfirmDialog(text: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    NeuDialog(onDismiss) {
        Text(text, color = Neu.text, fontSize = 16.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Отмена", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(10.dp))
            NeuPrimaryButton(confirmLabel) { onConfirm() }
        }
    }
}

@Composable
fun DialogRow(icon: ImageVector?, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            DuoIcon(icon, 20.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(label, color = Neu.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PickPlaylistDialog(track: Track, c: PlayerController, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    NeuDialog(onDismiss) {
        Text("В плейлист", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(track.title, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        DialogRow(Icons.Rounded.Add, "Новый плейлист") { creating = true }
        LazyColumn(Modifier.heightIn(max = 260.dp)) {
            items(c.playlists, key = { it.id }) { pl ->
                DialogRow(null, pl.name + if (track.id in pl.trackIds) "  ✓" else "") {
                    c.addToPlaylist(pl.id, track)
                    onDismiss()
                }
            }
        }
    }
    if (creating) {
        NameDialog("Новый плейлист", "", "Создать", { creating = false }) { name ->
            c.createPlaylist(name, track)
            onDismiss()
        }
    }
}

// ───────────────────────── элементы ─────────────────────────

@Composable
fun Tabs(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (sel) Neu.accent else Neu.textDim,
                    fontFamily = Look.display,
                    fontSize = if (labels.size > 4) Look.size(11f, 8.5f) else Look.size(12f, 9.5f),
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = if (labels.size > 4) 0.sp else 0.4.sp,
                    maxLines = 1
                )
                // подчёркивание активной вкладки — цвета «эха»
                if (sel) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 5.dp)
                            .width(28.dp).height(2.dp)
                            .clip(CircleShape)
                            .background(Echo.brush)
                    )
                }
            }
        }
    }
}

@Composable
fun SearchField(
    query: String,
    hint: String = "Трек, исполнитель, альбом",
    autoFocus: Boolean = true,
    onChange: (String) -> Unit
) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!autoFocus) return@LaunchedEffect
        delay(200)
        try { fr.requestFocus() } catch (_: Exception) {}
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(48.dp)
            .neuInset(24.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = Neu.textFaint, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(hint, color = Neu.textFaint, fontSize = 14.sp)
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
                cursorBrush = SolidColor(Neu.text),
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).clickable { onChange("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, null, tint = Neu.textDim, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    index: Int,
    t: Track,
    selected: Boolean,
    c: PlayerController,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (() -> Unit)?,
    onMove: ((Int) -> Unit)? = null,
    selecting: Boolean = false,
    checked: Boolean = false,
    onSelect: (() -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp)
            .then(if (selected) Modifier.neuInset(18.dp).neuBrackets() else if (checked) Modifier.neuInset(18.dp) else Modifier)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onPlay, onLongClick = onSelect)
            .padding(start = 12.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            Box(Modifier.width(34.dp)) {
                Icon(
                    if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                    tint = if (checked) Neu.accent else Neu.textFaint, modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Text(
                "${index + 1}",
                Modifier.width(34.dp),
                color = if (selected) Neu.accent else Neu.textFaint,
                fontSize = 17.sp,
                fontWeight = FontWeight.Light
            )
        }
        Column(Modifier.weight(1f)) {
            Text(t.title, color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artistWithEdition(),
                color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selecting) Spacer(Modifier.size(48.dp)) else Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, null, tint = Neu.textFaint, modifier = Modifier.size(18.dp))
            }
            if (menu) {
                NeuSheet(onDismiss = { menu = false }, title = t.title) {
                    val inLists = c.playlists.filter { t.id in it.trackIds }.joinToString(" · ") { it.name }
                    if (inLists.isNotEmpty()) SheetItem(Icons.Rounded.LibraryMusic,"В каких плейлистах",inLists) { c.tools.notice(inLists) }
                    SheetItem(Icons.Rounded.Edit, "Уточнить данные и обложку") { menu = false; c.tools.target = t; c.tools.page = "edit" }
                    SheetItem(Icons.Rounded.SkipNext, "Играть следующим") { menu = false; c.playNext(t) }
                    SheetItem(Icons.Rounded.PlaylistAdd, "В плейлист…") { menu = false; onAdd() }
                    SheetItem(
                        if (t.id in c.favorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (t.id in c.favorites) "Убрать из избранного" else "В избранное"
                    ) { menu = false; c.toggleFav(t) }
                    if (onSelect != null) {
                        SheetItem(Icons.Rounded.CheckCircle, "Выбрать несколько") { menu = false; onSelect() }
                    }
                    if (onRemove != null) {
                        SheetItem(Icons.Rounded.Close, "Убрать из плейлиста", danger = true) { menu = false; onRemove() }
                    }
                    if (onMove != null) {
                        SheetItem(Icons.Rounded.ArrowUpward, "Выше") { menu = false; onMove(-1) }
                        SheetItem(Icons.Rounded.ArrowDownward, "Ниже") { menu = false; onMove(1) }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackList(
    list: List<Track>,
    c: PlayerController,
    empty: String,
    onPlay: (Track) -> Unit,
    onAdd: (Track) -> Unit,
    onRemove: ((Track) -> Unit)? = null,
    onMove: ((Track, Int) -> Unit)? = null,
    selection: Selection? = null,
    letters: ((Int) -> String)? = null,
    /** Строки над треками (в поиске: исполнители и альбомы) и сколько их — чтобы «к играющему» попадал точно. */
    header: (LazyListScope.() -> Unit)? = null,
    headerCount: Int = 0,
    scroll: androidx.compose.foundation.lazy.LazyListState? = null
) {
    if (list.isEmpty() && headerCount == 0) {
        Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
            Text(empty, color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        return
    }
    val state = scroll ?: rememberLazyListState()
    val scope = rememberCoroutineScope()
    val selecting = selection?.active == true
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 110.dp)) {
            header?.invoke(this)
            itemsIndexed(list, key = { _, tr -> tr.id }) { i, tr ->
                TrackRow(
                    index = i,
                    t = tr,
                    selected = tr.id == c.currentId,
                    c = c,
                    onPlay = { if (selecting) selection?.toggle(tr.id) else onPlay(tr) },
                    onAdd = { onAdd(tr) },
                    onRemove = if (onRemove != null) ({ onRemove(tr) }) else null,
                    onMove = if (onMove != null) ({ delta -> onMove(tr, delta) }) else null,
                    selecting = selecting,
                    checked = selection != null && tr.id in selection.ids,
                    onSelect = if (selection != null) ({ selection.toggle(tr.id) }) else null
                )
            }
        }
        if (letters != null) {
            FastScroller(
                list.size, { state.firstVisibleItemIndex }, letters,
                { i -> scope.launch { state.scrollToItem(i) } },
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 100.dp)
            )
        }
        JumpToPlaying(state, list.indexOfFirst { it.id == c.currentId }.let { if (it >= 0) it + headerCount else it })
    }
}

/** Список альбомов или артистов с прокруткой по буквам. */
@Composable
fun LetterList(count: Int, letters: (Int) -> String, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 110.dp), content = content)
        FastScroller(
            count, { state.firstVisibleItemIndex }, letters,
            { i -> scope.launch { state.scrollToItem(i) } },
            Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 100.dp)
        )
    }
}

@Composable
private fun SearchLabel(text: String) {
    Text(
        text,
        Modifier.padding(start = 28.dp, end = 28.dp, top = 14.dp, bottom = 4.dp),
        color = Neu.textFaint,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

/** Сколько строк добавляет [searchHeader]; нужно списку треков, чтобы считать позиции. */
private fun searchHeaderCount(f: SearchResult): Int {
    var n = 0
    if (f.fixedQuery != null) n++
    if (f.artists.isNotEmpty()) n += 1 + f.artists.size
    if (f.albums.isNotEmpty()) n += 1 + f.albums.size
    if ((f.artists.isNotEmpty() || f.albums.isNotEmpty()) && f.tracks.isNotEmpty()) n++
    return n
}

/** Шапка выдачи поиска: как поняли запрос (если исправляли), исполнители и альбомы, затем подпись «Треки». */
private fun LazyListScope.searchHeader(f: SearchResult, onArtist: (ArtistItem) -> Unit, onAlbum: (AlbumItem) -> Unit) {
    val fq = f.fixedQuery
    if (fq != null) item(key = "sr_fixed") { SearchLabel("ПОКАЗАНО ПО ЗАПРОСУ: " + fq.uppercase()) }
    if (f.artists.isNotEmpty()) {
        item(key = "sr_artists") { SearchLabel("ИСПОЛНИТЕЛИ") }
        items(f.artists, key = { "sra_" + it.name }) { a ->
            ItemRow(
                art = a.tracks.firstOrNull(),
                round = true,
                title = a.name,
                subtitle = tracksWord(a.tracks.size),
                onClick = { onArtist(a) },
                photoOf = a.name
            )
        }
    }
    if (f.albums.isNotEmpty()) {
        item(key = "sr_albums") { SearchLabel("АЛЬБОМЫ") }
        items(f.albums, key = { "srb_" + it.name + "\u0000" + it.artist }) { a ->
            ItemRow(
                art = a.tracks.firstOrNull(),
                round = false,
                title = a.name,
                subtitle = a.artist + " • " + tracksWord(a.tracks.size),
                onClick = { onAlbum(a) }
            )
        }
    }
    if ((f.artists.isNotEmpty() || f.albums.isNotEmpty()) && f.tracks.isNotEmpty()) {
        item(key = "sr_tracks") { SearchLabel("ТРЕКИ") }
    }
}

@Composable
fun ItemRow(
    art: Track?,
    round: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    /** Если задано — вместо обложки трека показываем фото этого артиста (когда оно есть). */
    photoOf: String? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (round) {
            // артисты — круглые фото
            Box(Modifier.size(54.dp).neuRaised(circle = true)) {
                val artMod = Modifier.padding(3.dp).fillMaxSize().clip(CircleShape)
                if (photoOf != null) ArtistThumb(photoOf, art, artMod) else ArtImage(art, artMod, disc = false)
            }
        } else {
            // альбомы и плейлисты — квадратные, как обложка в плеере, с маленькими угловыми скобками
            Box(Modifier.size(54.dp)) {
                val shape = RoundedCornerShape(6.dp)
                val artMod = Modifier.fillMaxSize().clip(shape).border(1.dp, Neu.line, shape)
                if (photoOf != null) ArtistThumb(photoOf, art, artMod) else ArtImage(art, artMod, disc = false)
                CornerBrackets(Modifier.fillMaxSize().padding(3.dp), length = 7.dp, alpha = 0.75f, stroke = 1.dp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = Neu.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing()
    }
}

// ───────────────────────── библиотека ─────────────────────────

@Composable
fun LibraryPage(
    c: PlayerController,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenSmart: () -> Unit,
    onOpenRadio: () -> Unit,
    onOpenDiscover: (String) -> Unit,
    onOpenWeb: () -> Unit = {},
    onOpenWebLists: () -> Unit = {},
    onOpenDownload: () -> Unit = {},
    onOpenMyMusic: () -> Unit = {},
    pendingDetail: Detail? = null,
    onPendingConsumed: () -> Unit = {},
    nav: LibraryNav = remember { LibraryNav() }
) {
    val t = c.current
    var tab by nav::tab
    var detailState by nav::detail
    var searchOpen by nav::searchOpen
    var query by nav::query
    var menu by remember { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    var renameFor by remember { mutableStateOf<Playlist?>(null) }
    var deleteFor by remember { mutableStateOf<Playlist?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    if (confirmImport) ConfirmDialog("Дополнить одноимённые списки и избранное из AIMP? При первом обновлении могут вернуться удалённые вручную записи.", "Дополнить", { confirmImport = false }) {
        confirmImport = false
        c.importAimp()
    }

    // переход «из плеера в плейлист/альбом»: открываем нужный список и нужную вкладку
    LaunchedEffect(pendingDetail) {
        val target = pendingDetail
        if (target != null) {
            searchOpen = false
            query = ""
            tab = when (target) {
                is AlbumDetail -> 2
                is ArtistDetail -> 3
                is PlaylistDetail, is FavDetail -> 4
            }
            detailState = target
            onPendingConsumed()
        }
    }

    val d = detailState
    val tracks = c.tracks
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val albums = remember(tracks) {
        tracks.groupBy { it.album to it.albumArtist }
            .map { (k, v) -> AlbumItem(k.first, k.second, v.sortedWith(compareBy<Track>({ it.trackNo }, { it.title }))) }
            .sortedBy { sortKey(it.name) }
    }
    val artists = remember(tracks) {
        tracks.groupBy { it.artist }
            .map { (k, v) -> ArtistItem(k, v) }
            .sortedBy { sortKey(it.name) }
    }
    val q = query.trim()
    // индекс собирается при первом поиске и живёт, пока не поменялась библиотека; ищем не в основном потоке, с короткой паузой после ввода
    val searchIndex = remember(tracks) { lazy { SearchIndex(tracks, artists, albums) } }
    var found by remember { mutableStateOf(SearchResult.EMPTY) }
    var foundFor by remember { mutableStateOf("") }
    LaunchedEffect(tracks, q) {
        if (q.isEmpty()) {
            found = SearchResult.EMPTY
            foundFor = ""
            return@LaunchedEffect
        }
        delay(120)
        val r = withContext(Dispatchers.Default) { searchIndex.value.search(q) }
        found = r
        foundFor = q
    }
    val results: List<Track> = if (q.isEmpty()) emptyList() else found.tracks
    val showHead = q.isNotEmpty() && (found.artists.isNotEmpty() || found.albums.isNotEmpty() || found.fixedQuery != null)
    val headBlock: LazyListScope.() -> Unit = {
        searchHeader(
            found,
            { a -> detailState = ArtistDetail(a.name) },
            { a -> detailState = AlbumDetail(a.name, a.artist) }
        )
    }

    val detailTracks: List<Track> = when (d) {
        is AlbumDetail -> albums.firstOrNull { it.name == d.name && it.artist == d.artist }?.tracks ?: emptyList()
        is ArtistDetail -> remember(tracks, d) { tracks.filter { it.artist == d.name || artistMatches(it, d.name) } }
        is PlaylistDetail -> c.playlists.firstOrNull { it.id == d.id }?.trackIds?.mapNotNull { byId[it] } ?: emptyList()
        is FavDetail -> c.favorites.mapNotNull { byId[it] }.sortedBy { it.title.lowercase() }
        null -> emptyList()
    }
    val openPlaylist: Playlist? = if (d is PlaylistDetail) c.playlists.firstOrNull { it.id == d.id } else null

    val discoverName: String? = when (d) {
        is ArtistDetail -> d.name
        is AlbumDetail -> primaryArtist(d.artist)
        else -> null
    }?.takeIf { it.isNotBlank() && it != "Неизвестный исполнитель" }

    val title = when (d) {
        is AlbumDetail -> d.name
        is ArtistDetail -> d.name
        is PlaylistDetail -> openPlaylist?.name ?: ""
        is FavDetail -> "Избранное"
        null -> if (searchOpen) "ПОИСК" else "БИБЛИОТЕКА"
    }.uppercase()

    val ctx = LocalContext.current
    remember { TrackSorting.load(ctx); true }
    val sortedTracks = remember(tracks, TrackSorting.mode, TrackSorting.reversed, if (TrackSorting.mode == TrackSort.PLAYS) c.stats else null) {
        sortTracks(tracks, TrackSorting.mode, TrackSorting.reversed, c.stats)
    }
    val selection = remember { Selection() }
    var pickMany by remember { mutableStateOf<List<Track>?>(null) }
    LaunchedEffect(d, tab, searchOpen, query) { selection.clear() }
    // то, что сейчас на экране: из этого берутся выбранные и «выбрать всё»
    val shown: List<Track> = when {
        d != null -> detailTracks
        searchOpen -> results
        tab == 1 -> sortedTracks
        else -> emptyList()
    }
    fun chosen(): List<Track> = shown.filter { it.id in selection.ids }
    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

    BackHandler(enabled = searchOpen || d != null) {
        if (d != null) detailState = null
        else {
            searchOpen = false
            query = ""
        }
    }

    BackHandler(enabled = selection.active) { selection.clear() }

    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                title = title,
                onBack = {
                    if (d != null) detailState = null
                    else if (searchOpen) {
                        searchOpen = false
                        query = ""
                    } else onBack()
                },
                menu = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (d == null) {
                            IconButton(onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) query = ""
                            }) {
                                Icon(Icons.Rounded.Search, null, tint = if (searchOpen) Neu.accent else Neu.textDim, modifier = Modifier.size(20.dp))
                            }
                        }
                        IconButton(onClick = { menu = true }) {
                            if (!pixelIcon(Icons.Rounded.MoreVert, 22.dp)) Icon(Icons.Rounded.MoreVert, null, tint = Neu.textDim, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            )

            if (d == null) {
                if (searchOpen) {
                    SearchField(query, autoFocus = query.isEmpty()) { query = it }
                } else {
                    Tabs(tab, listOf("Главная", "Треки", "Альбомы", "Артисты", "Плейлисты")) { tab = it }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (searchOpen) {
                        TrackList(
                            list = results,
                            scroll = nav.position("q:$q"),
                            c = c,
                            empty = if (q.isEmpty()) "Начни вводить название" else if (foundFor != q) "" else "Ничего не найдено",
                            onPlay = { c.play(it, results) },
                            onAdd = onAddToPlaylist,
                            selection = selection,
                            header = if (showHead) headBlock else null,
                            headerCount = if (showHead) searchHeaderCount(found) else 0
                        )
                    } else when (tab) {
                        0 -> HomeTab(c, onOpenPlayer = onOpenPlayer, onOpenMyMusic = onOpenMyMusic)
                        1 -> Column(Modifier.fillMaxSize()) {
                            if (sortedTracks.isNotEmpty()) SortRow()
                            Box(Modifier.weight(1f)) {
                                TrackList(
                                    list = sortedTracks,
                                    scroll = nav.position("tracks"),
                                    c = c,
                                    empty = "Музыка не найдена",
                                    onPlay = {
                                        c.play(it, sortedTracks, exact = TrackSorting.changed)
                                        TrackSorting.changed = false
                                    },
                                    onAdd = onAddToPlaylist,
                                    selection = selection,
                                    letters = { i -> sortedTracks.getOrNull(i)?.let { scrollLabel(it, TrackSorting.mode, c.stats) } ?: "" }
                                )
                            }
                        }
                        2 -> {
                            if (albums.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Музыка не найдена", color = Neu.textFaint, fontSize = 14.sp)
                                }
                            } else if (Look.libAlbums > 0) {
                                DiscGrid(
                                    albums.map { a -> DiscItem(a.name + "\u0000" + a.artist, a.tracks.firstOrNull(), a.name, a.artist) { detailState = AlbumDetail(a.name, a.artist) } },
                                    Look.libAlbums,
                                    letters = { i -> albums.getOrNull(i)?.let { letterOf(it.name) } ?: "" }
                                )
                            } else {
                                LetterList(albums.size, { i -> albums.getOrNull(i)?.let { letterOf(it.name) } ?: "" }) {
                                    items(albums, key = { it.name + "\u0000" + it.artist }) { a ->
                                        ItemRow(
                                            art = a.tracks.firstOrNull(),
                                            round = false,
                                            title = a.name,
                                            subtitle = a.artist + " • " + tracksWord(a.tracks.size),
                                            onClick = { detailState = AlbumDetail(a.name, a.artist) }
                                        )
                                    }
                                }
                            }
                        }
                        3 -> {
                            if (artists.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Музыка не найдена", color = Neu.textFaint, fontSize = 14.sp)
                                }
                            } else if (Look.libArtists > 0) {
                                DiscGrid(
                                    artists.map { a -> DiscItem(a.name, a.tracks.firstOrNull(), a.name, tracksWord(a.tracks.size), a.name) { detailState = ArtistDetail(a.name) } },
                                    Look.libArtists,
                                    letters = { i -> artists.getOrNull(i)?.let { letterOf(it.name) } ?: "" }
                                )
                            } else {
                                LetterList(artists.size, { i -> artists.getOrNull(i)?.let { letterOf(it.name) } ?: "" }) {
                                    items(artists, key = { it.name }) { a ->
                                        ItemRow(
                                            art = a.tracks.firstOrNull(),
                                            round = true,
                                            title = a.name,
                                            subtitle = tracksWord(a.tracks.size),
                                            onClick = { detailState = ArtistDetail(a.name) },
                                            photoOf = a.name
                                        )
                                    }
                                }
                            }
                        }
                        else -> if (Look.libPlaylists > 0) {
                            val favs = c.favorites.mapNotNull { byId[it] }
                            val cells = listOf(DiscItem("fav", favs.firstOrNull(), "Избранное", tracksWord(favs.size)) { detailState = FavDetail }) +
                                c.playlists.map { pl -> DiscItem("pl" + pl.id, pl.trackIds.firstOrNull()?.let { byId[it] }, pl.name, tracksWord(pl.trackIds.size)) { detailState = PlaylistDetail(pl.id) } } +
                                DiscItem("weblists", null, "Онлайн-плейлисты", if (c.webLists.lists.isEmpty()) "из ссылок" else "${c.webLists.lists.size} шт.") { onOpenWebLists() }
                            DiscGrid(cells, Look.libPlaylists) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeuChip(Icons.Rounded.Add, "Новый", Modifier.weight(1f)) { newPlaylist = true }
                                    NeuChip(Icons.Rounded.Tune, "Подборка", Modifier.weight(1f)) { onOpenSmart() }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
                                item(key = "actions") {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        NeuChip(Icons.Rounded.Add, "Новый", Modifier.weight(1f)) { newPlaylist = true }
                                        NeuChip(Icons.Rounded.Tune, "Подборка", Modifier.weight(1f)) { onOpenSmart() }
                                    }
                                }
                                item(key = "fav") {
                                    val favTracks = c.favorites.mapNotNull { byId[it] }
                                    ItemRow(
                                        art = favTracks.firstOrNull(),
                                        round = false,
                                        title = "Избранное",
                                        subtitle = tracksWord(favTracks.size),
                                        onClick = { detailState = FavDetail }
                                    )
                                }
                                item(key = "weblists") {
                                    ItemRow(
                                        art = null,
                                        round = false,
                                        title = "Онлайн-плейлисты",
                                        subtitle = if (c.webLists.lists.isEmpty()) "по ссылке из Spotify, Apple Music…" else "${c.webLists.lists.size} шт.",
                                        onClick = onOpenWebLists
                                    )
                                }
                                items(c.playlists, key = { it.id }) { pl ->
                                    ItemRow(
                                        art = pl.trackIds.firstOrNull()?.let { byId[it] },
                                        round = false,
                                        title = pl.name,
                                        subtitle = tracksWord(pl.trackIds.size),
                                        onClick = { detailState = PlaylistDetail(pl.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SquareBtn(Icons.Rounded.Shuffle, Neu.textDim) { c.playList(detailTracks, true, d) }
                    val headStyle = when (d) { is AlbumDetail -> Look.libAlbums; is ArtistDetail -> Look.libArtists; else -> Look.libPlaylists }
                    Box(if (headStyle == 2 || headStyle == 4) Modifier.size(88.dp, 125.dp) else Modifier.size(96.dp)) {
                        val headDisc = headStyle == 1
                        val tape = if (headStyle >= 2) Shell(title, headStyle) else null
                        val shape = if (d is ArtistDetail && headStyle == 0) CircleShape else RoundedCornerShape(8.dp)
                        val headMod = Modifier.fillMaxSize().clip(shape).border(1.dp, Neu.line, shape)
                        if (d is ArtistDetail) ArtistThumb(d.name, detailTracks.firstOrNull(), headMod, disc = headDisc, tape = tape)
                        else {
                            ArtImage(detailTracks.firstOrNull(), headMod, disc = headDisc, tape = tape)
                            if (headStyle == 0) CornerBrackets(Modifier.fillMaxSize().padding(5.dp), length = 12.dp, alpha = 0.75f, stroke = 1.2.dp)
                        }
                    }
                    Box(
                        Modifier
                            .width(74.dp).height(54.dp)
                            .clip(RoundedCornerShape(27.dp))
                            .border(1.dp, Neu.accent2.copy(alpha = 0.75f), RoundedCornerShape(27.dp))
                            .clickable { c.playList(detailTracks, false, d) },
                        contentAlignment = Alignment.Center
                    ) { DuoIcon(Icons.Rounded.PlayArrow, 30.dp) }
                }
                Text(
                    tracksWord(detailTracks.size).uppercase(),
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    color = Neu.textFaint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    textAlign = TextAlign.Center
                )
                if (d is ArtistDetail) ArtistBioCard(d.name)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    TrackList(
                        list = detailTracks,
                        scroll = nav.position(d.encode()),
                        c = c,
                        empty = if (d is PlaylistDetail) "Плейлист пуст. Добавляй треки через ⋮ → «В плейлист…»" else "Пусто",
                        onPlay = { c.play(it, detailTracks, d) },
                        onAdd = onAddToPlaylist,
                        selection = selection,
                        onRemove = if (d is PlaylistDetail) ({ tr ->
                            Undo.show("Убрано из плейлиста", c.removeFromPlaylistUndoable(d.id, setOf(tr.id)))
                        }) else null,
                        onMove = if (d is PlaylistDetail) ({ tr, delta -> c.movePlaylistTrack(d.id, tr, delta) }) else null
                    )
                }
            }
        }

        // затухание списка внизу
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(170.dp)
                .background(Brush.verticalGradient(listOf(Neu.bg.copy(alpha = 0f), Neu.bg)))
        )

        if (selection.active) {
            SelectionBar(
                count = chosen().size,
                onAll = { selection.setAll(shown) },
                onClose = { selection.clear() },
                onNext = { val l = chosen(); c.queueMany(l, true); toast("Сыграют следующими: ${l.size}"); selection.clear() },
                onQueue = { val l = chosen(); c.queueMany(l, false); toast("Добавлено в очередь: ${l.size}"); selection.clear() },
                onPlaylist = { pickMany = chosen() },
                onFav = {
                    val ids = chosen().map { it.id }.toSet()
                    val undo = c.toggleFavMany(ids)
                    if (undo != null) Undo.show("Убрано из избранного: ${ids.size}", undo) else toast("В избранном: ${ids.size}")
                    selection.clear()
                },
                onRemove = if (d is PlaylistDetail) ({
                    val ids = chosen().map { it.id }.toSet()
                    Undo.show("Убрано из плейлиста: ${ids.size}", c.removeFromPlaylistUndoable(d.id, ids))
                    selection.clear()
                }) else null,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // мини-плеер: та же палитра, что и в плеере; снизу тонкая линия прогресса цветами «эха»
        if (!selection.active) Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .height(66.dp)
                .neuRaised(corner = 20.dp, fill = Neu.surface)
                .clip(RoundedCornerShape(20.dp))
                .clickable { onOpenPlayer() }
        ) {
            Row(
                Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp)) {
                    val w = c.web
                    if (c.radio != null && t == null) {
                        c.radio?.let { r -> RemoteImage(r.artUrl, Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)), Icons.Rounded.Radio, radioCover(r.station)) }
                    } else if (w != null && t == null) {
                        RemoteImage(w.artUrl, Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)), Icons.Rounded.MusicNote, if (w.artUrl.isBlank()) radioCover(w.title) else null)
                    } else {
                        ArtImage(t, Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)))
                    }
                    CornerBrackets(Modifier.fillMaxSize().padding(3.dp), length = 6.dp, alpha = 0.7f, stroke = 1.dp)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        t?.title ?: c.radio?.let { it.song ?: it.station } ?: c.web?.title ?: "Ничего не играет",
                        color = Neu.text,
                        fontFamily = Look.display,
                        fontSize = Look.size(13f, 11f),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = t?.artistWithEdition() ?: c.radio?.let { if (it.song != null) it.station else it.info } ?: c.web?.artist ?: ""
                    if (sub.isNotEmpty()) {
                        Text(sub, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (t != null) {
                    val fav = t.id in c.favorites
                    IconButton(onClick = { c.toggleFav(t) }) { HeartIcon(fav, 20.dp) }
                }
                Box(
                    Modifier
                        .width(48.dp).height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .border(1.dp, Neu.accent2.copy(alpha = 0.75f), RoundedCornerShape(17.dp))
                        .clickable { if (c.isPlaying) c.pause() else c.resume() },
                    contentAlignment = Alignment.Center
                ) {
                    DuoIcon(if (c.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 22.dp)
                }
            }
            val frac = if (c.radio == null && c.durationMs > 0) (c.positionMs.toFloat() / c.durationMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).background(Neu.lineSoft))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(2.dp).background(Echo.brush))
        }
    }

    if (menu) {
        NeuSheet(onDismiss = { menu = false }, title = if (openPlaylist != null) openPlaylist.name else "Меню") {
            if (openPlaylist != null) {
                SheetItem(Icons.Rounded.PlaylistAdd, "Экспорт M3U8") {
                    menu = false
                    c.tools.exportList = openPlaylist
                    c.tools.page = "backup"
                }
                SheetItem(Icons.Rounded.Edit, "Переименовать") { menu = false; renameFor = openPlaylist }
                SheetItem(Icons.Rounded.Delete, "Удалить плейлист", danger = true) { menu = false; deleteFor = openPlaylist }
            } else {
                if (discoverName != null) {
                    SheetItem(Icons.Rounded.Explore, "Дискография и похожие") { menu = false; onOpenDiscover(discoverName) }
                }
                SheetItem(Icons.Rounded.Waves, "Моя волна", sub = "по вкусу и времени суток") { menu = false; c.startWave(); onOpenPlayer() }
                SheetItem(Icons.Rounded.LibraryMusic, "Моя музыка", sub = "статистика и скрытое") { menu = false; onOpenMyMusic() }
                SheetToggle("Автопродолжение", sub = "похожие треки, когда очередь кончается", checked = c.autoMore) { c.changeAutoMore(!c.autoMore) }
                SheetSection("Добавить")
                SheetItem(Icons.Rounded.Radio, "Интернет-радио") { menu = false; onOpenRadio() }
                SheetItem(Icons.Rounded.Cloud, "Онлайн-музыка", sub = "SoundCloud, Audius, Bandcamp, YouTube: поиск и прослушивание") { menu = false; onOpenWeb() }
                SheetItem(Icons.Rounded.Cloud, "Плейлист по ссылке", sub = "Spotify, Apple Music, Deezer, Яндекс Музыка → бесплатные источники") { menu = false; onOpenWebLists() }
                SheetItem(Icons.Rounded.Download, "Скачать по ссылке", sub = "YouTube, SoundCloud") { menu = false; onOpenDownload() }
                SheetItem(Icons.Rounded.Add, "Новый плейлист") { menu = false; newPlaylist = true }
                SheetItem(Icons.Rounded.LibraryMusic, "Импорт плейлистов из AIMP") { menu = false; confirmImport = true }
                SheetSection("Библиотека")
                SheetItem(Icons.Rounded.LibraryMusic, "Резервная копия и перенос") { menu = false; c.tools.page = "backup" }
                SheetItem(Icons.Rounded.LibraryMusic,"Коллекция и дубли") { menu = false; c.tools.page = "collection" }
                SheetItem(Icons.Rounded.Tune, "Подборка по фильтрам") { menu = false; onOpenSmart() }
                if (c.onlineOnly) SheetItem(Icons.Rounded.LibraryMusic, "Подключить музыку телефона") {
                    menu = false
                    c.requestLibrary?.invoke()
                } else SheetItem(Icons.Rounded.Refresh, "Обновить библиотеку") { menu = false; c.rescan() }
                SheetSection("Вид")
                SheetItem(Icons.Rounded.Palette, "Оформление", sub = "Цвета и шрифт") { menu = false; Look.sheetOpen = true }
                LibDiscToggles()
                SheetSection("Данные из сети")
                SheetToggle("Обложки из интернета", checked = Online.coversEnabled) { c.setOnlineCovers(!Online.coversEnabled) }
                SheetToggle("Фото, биографии, жанры", checked = c.artistLookup) { c.changeArtistLookup(!c.artistLookup) }
                SheetToggle("Имя файла → исполнитель", sub = "для треков без тегов", checked = c.parseNames) { c.changeParseNames(!c.parseNames) }
            }
        }
    }

    pickMany?.let { list ->
        PickPlaylistManyDialog(list, c, onDone = { pickMany = null; selection.clear() }, onDismiss = { pickMany = null })
    }

    if (newPlaylist) {
        NameDialog("Новый плейлист", "", "Создать", { newPlaylist = false }) { name ->
            val id = c.createPlaylist(name)
            newPlaylist = false
            searchOpen = false
            query = ""
            tab = 4
            detailState = PlaylistDetail(id)
        }
    }
    renameFor?.let { pl ->
        NameDialog("Переименовать", pl.name, "Сохранить", { renameFor = null }) { name ->
            c.renamePlaylist(pl.id, name)
            renameFor = null
        }
    }
    deleteFor?.let { pl ->
        ConfirmDialog("Удалить плейлист «${pl.name}»? Треки на телефоне останутся.", "Удалить", { deleteFor = null }) {
            Undo.show("Плейлист «${pl.name}» удалён", c.deletePlaylistUndoable(pl.id))
            deleteFor = null
            detailState = null
        }
    }
}
