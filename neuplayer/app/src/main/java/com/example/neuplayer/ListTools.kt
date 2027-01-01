package com.example.neuplayer

/* Этап 7, удобство списков: сортировка, прокрутка по буквам, «к играющему», мультивыбор, «Отменить». */

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ───────────────────────── сортировка ─────────────────────────

enum class TrackSort(val label: String) {
    ARTIST("По исполнителю"),
    TITLE("По названию"),
    ALBUM("По альбому"),
    ADDED("По дате добавления"),
    DURATION("По длительности"),
    PLAYS("По числу прослушиваний")
}

object TrackSorting {
    var mode by mutableStateOf(TrackSort.ARTIST)
        private set
    var reversed by mutableStateOf(false)
        private set

    /** Порядок поменяли — следующее нажатие на трек пересоберёт очередь в новом порядке. */
    var changed = false
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.getSharedPreferences("neu", Context.MODE_PRIVATE)
        val saved = p.getString("sort", null)
        mode = TrackSort.values().firstOrNull { it.name == saved } ?: TrackSort.ARTIST
        reversed = p.getBoolean("sort_rev", false)
    }

    fun pick(ctx: Context, m: TrackSort) {
        reversed = if (m == mode) !reversed else false
        mode = m
        changed = true
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit()
            .putString("sort", m.name).putBoolean("sort_rev", reversed).apply()
    }
}

/** Ключ для сортировки по алфавиту: без регистра, «ё» как «е», без скобок и кавычек в начале. */
fun sortKey(s: String): String = s.lowercase().replace('ё', 'е').trimStart { !it.isLetterOrDigit() }

fun letterOf(s: String): String {
    val ch = sortKey(s).firstOrNull() ?: return "#"
    return if (ch.isDigit()) "#" else ch.uppercase()
}

fun sortTracks(list: List<Track>, mode: TrackSort, reversed: Boolean, stats: Map<Long, PlayStat>): List<Track> {
    val sorted = when (mode) {
        TrackSort.ARTIST -> list.sortedWith(
            compareBy<Track>({ sortKey(it.artist) }, { sortKey(it.album) }, { it.trackNo }, { sortKey(it.title) })
        )
        TrackSort.TITLE -> list.sortedBy { sortKey(it.title) }
        TrackSort.ALBUM -> list.sortedWith(compareBy<Track>({ sortKey(it.album) }, { it.trackNo }, { sortKey(it.title) }))
        TrackSort.ADDED -> list.sortedByDescending { it.addedSec }
        TrackSort.DURATION -> list.sortedBy { it.durationMs }
        TrackSort.PLAYS -> list.sortedByDescending { stats[it.id]?.count ?: 0 }
    }
    return if (reversed) sorted.asReversed() else sorted
}

/** Что писать в кружке при быстрой прокрутке. */
fun scrollLabel(t: Track, mode: TrackSort, stats: Map<Long, PlayStat>): String = when (mode) {
    TrackSort.ARTIST -> letterOf(t.artist)
    TrackSort.TITLE -> letterOf(t.title)
    TrackSort.ALBUM -> letterOf(t.album)
    TrackSort.ADDED -> SimpleDateFormat("MM.yy", Locale.US).format(Date(t.addedSec * 1000))
    TrackSort.DURATION -> "${t.durationMs / 60000} мин"
    TrackSort.PLAYS -> "${stats[t.id]?.count ?: 0}"
}

@Composable
fun SortRow() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { open = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.SwapVert, null, tint = Neu.textDim, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(TrackSorting.mode.label + if (TrackSorting.reversed) " · обратный порядок" else "", color = Neu.textDim, fontSize = 12.sp)
    }
    if (open) {
        NeuSheet(onDismiss = { open = false }, title = "Сортировка") {
            TrackSort.values().forEach { m ->
                val on = m == TrackSorting.mode
                SheetItem(
                    if (on) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                    m.label,
                    sub = if (on) "нажми ещё раз — в обратном порядке" else null
                ) { TrackSorting.pick(ctx, m); open = false }
            }
        }
    }
}

// ───────────────────────── прокрутка ─────────────────────────

/** Ползунок у правого края: тянешь — список летит, в кружке буква. Для коротких списков не показывается. */
@Composable
fun FastScroller(count: Int, first: () -> Int, label: (Int) -> String, onScroll: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (count < 30) return
    var height by remember { mutableIntStateOf(0) }
    var dragY by remember { mutableStateOf<Float?>(null) }
    val thumb = with(LocalDensity.current) { 44.dp.toPx() }

    fun range(): Float = (height - thumb).coerceAtLeast(1f)
    fun indexAt(y: Float): Int = (((y - thumb / 2f) / range()).coerceIn(0f, 1f) * (count - 1)).roundToInt()
    fun thumbTop(): Int {
        val y = dragY
        val top = if (y != null) y - thumb / 2f else first().toFloat() / (count - 1) * range()
        return top.coerceIn(0f, range()).roundToInt()
    }

    Box(
        modifier
            .width(22.dp)
            .fillMaxHeight()
            .onSizeChanged { height = it.height }
            .pointerInput(count) {
                detectVerticalDragGestures(
                    onDragStart = { dragY = it.y; onScroll(indexAt(it.y)) },
                    onDragEnd = { dragY = null },
                    onDragCancel = { dragY = null }
                ) { change, _ ->
                    change.consume()
                    dragY = change.position.y
                    onScroll(indexAt(change.position.y))
                }
            }
    ) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, thumbTop()) }
                .width(4.dp).height(44.dp)
                .clip(CircleShape)
                .background(if (dragY != null) Neu.accent else Neu.textFaint.copy(alpha = 0.5f))
        )
        val y = dragY
        if (y != null) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(-60.dp.roundToPx(), thumbTop()) }
                    .requiredSize(76.dp, 46.dp)
                    .neuRaised(corner = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(indexAt(y)), color = Neu.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** Кнопка «к играющему треку»: видна, только когда он ушёл с экрана. */
@Composable
fun BoxScope.JumpToPlaying(state: LazyListState, index: Int) {
    if (index < 0) return
    val visible by remember(state, index) {
        derivedStateOf {
            val info = state.layoutInfo
            val limit = info.viewportEndOffset - info.afterContentPadding
            info.visibleItemsInfo.any { it.index == index && it.offset < limit }
        }
    }
    if (visible) return
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 28.dp, bottom = 104.dp)
            .size(46.dp)
            .neuRaised(circle = true)
            .clip(CircleShape)
            .clickable { scope.launch { state.animateScrollToItem((index - 2).coerceAtLeast(0)) } },
        contentAlignment = Alignment.Center
    ) { DuoIcon(Icons.Rounded.MyLocation, 22.dp) }
}

// ───────────────────────── мультивыбор ─────────────────────────

class Selection {
    var ids by mutableStateOf<Set<Long>>(emptySet())
        private set
    val active: Boolean get() = ids.isNotEmpty()

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun setAll(list: List<Track>) {
        ids = list.map { it.id }.toSet()
    }

    fun clear() {
        ids = emptySet()
    }
}

/** Панель действий над выбранными треками (встаёт на место мини-плеера). */
@Composable
fun SelectionBar(
    count: Int,
    onAll: () -> Unit,
    onClose: () -> Unit,
    onNext: () -> Unit,
    onQueue: () -> Unit,
    onPlaylist: () -> Unit,
    onFav: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .neuRaised(corner = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Выбрано: $count",
                Modifier.weight(1f).padding(start = 12.dp),
                color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
            )
            IconButton(onClick = onAll) { Icon(Icons.Rounded.DoneAll, "Выбрать всё", tint = Neu.textDim) }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Отмена", tint = Neu.textDim) }
        }
        Row(Modifier.fillMaxWidth()) {
            SelAction(Icons.Rounded.SkipNext, "Далее", Modifier.weight(1f), onNext)
            SelAction(Icons.Rounded.AddToQueue, "В очередь", Modifier.weight(1f), onQueue)
            SelAction(Icons.Rounded.PlaylistAdd, "В плейлист", Modifier.weight(1f), onPlaylist)
            SelAction(Icons.Rounded.FavoriteBorder, "Избранное", Modifier.weight(1f), onFav)
            if (onRemove != null) SelAction(Icons.Rounded.Delete, "Убрать", Modifier.weight(1f), onRemove)
        }
    }
}

@Composable
private fun SelAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DuoIcon(icon, 22.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Neu.textDim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PickPlaylistManyDialog(list: List<Track>, c: PlayerController, onDone: () -> Unit, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    NeuDialog(onDismiss) {
        Text("В плейлист", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(tracksWord(list.size), color = Neu.textDim, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        DialogRow(Icons.Rounded.Add, "Новый плейлист") { creating = true }
        LazyColumn(Modifier.heightIn(max = 260.dp)) {
            items(c.playlists, key = { it.id }) { pl ->
                DialogRow(null, pl.name) {
                    c.addManyToPlaylist(pl.id, list.map { it.id })
                    onDone()
                }
            }
        }
    }
    if (creating) {
        NameDialog("Новый плейлист", "", "Создать", { creating = false }) { name ->
            c.createPlaylistWith(name, list.map { it.id })
            onDone()
        }
    }
}

// ───────────────────────── «Отменить» ─────────────────────────

object Undo {
    var message by mutableStateOf<String?>(null)
        private set
    var stamp by mutableIntStateOf(0)
        private set
    private var action: (() -> Unit)? = null

    /** undo == null — отменять нечего, плашка не показывается. */
    fun show(text: String, undo: (() -> Unit)?) {
        if (undo == null) return
        action = undo
        message = text
        stamp++
    }

    fun run() {
        val a = action
        dismiss()
        a?.invoke()
    }

    fun dismiss() {
        message = null
        action = null
    }
}

@Composable
fun UndoBar(modifier: Modifier = Modifier) {
    val msg = Undo.message ?: return
    LaunchedEffect(Undo.stamp) {
        delay(5000)
        Undo.dismiss()
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .neuRaised(corner = 18.dp)
            .clip(RoundedCornerShape(18.dp))
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(msg, Modifier.weight(1f), color = Neu.text, fontSize = 14.sp, maxLines = 2)
        Text(
            "ОТМЕНИТЬ",
            Modifier.clip(RoundedCornerShape(12.dp)).clickable { Undo.run() }.padding(horizontal = 12.dp, vertical = 14.dp),
            color = Neu.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold
        )
    }
}
