package com.example.neuplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───────────────────────── очередь ─────────────────────────

private data class QueueEntry(val key: String, val id: String)

/** Перетаскивание строки очереди: порядок меняется на экране сразу, в плеер уходит одна команда в конце. */
private class QueueDrag(private val state: LazyListState) {
    var key by mutableStateOf<String?>(null)
    var top by mutableFloatStateOf(0f)
    var height = 0
    private var from = -1

    fun start(k: String) {
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k } ?: return
        from = item.index
        top = item.offset.toFloat()
        height = item.size
        key = k
    }

    /** Переставить строку, когда её середина заехала на соседнюю. */
    fun settle(list: MutableList<QueueEntry>) {
        val k = key ?: return
        val now = list.indexOfFirst { it.key == k }
        val mid = top + height / 2f
        val target = state.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key != k && mid >= it.offset && mid < it.offset + it.size } ?: return
        if (now < 0 || target.index !in list.indices || target.index == now) return
        // иначе список «уезжает» вслед за первой видимой строкой
        val first = state.firstVisibleItemIndex
        if (now == first || target.index == first) state.requestScrollToItem(first, state.firstVisibleItemScrollOffset)
        list.add(target.index, list.removeAt(now))
    }

    fun finish(list: List<QueueEntry>, c: PlayerController) {
        val k = key ?: return
        val to = list.indexOfFirst { it.key == k }
        key = null
        if (from >= 0 && to >= 0) c.queueMove(from, to)
    }

    fun cancel() {
        key = null
    }
}

@Composable
private fun QueueRow(
    index: Int,
    title: String,
    artist: String,
    current: Boolean,
    lifted: Boolean,
    handle: Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    var dx by remember { mutableFloatStateOf(0f) }
    val remove by rememberUpdatedState(onRemove)
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)) {
        if (dx != 0f) {
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(18.dp))
                    .background(Neu.danger.copy(alpha = 0.18f)).padding(horizontal = 18.dp),
                contentAlignment = if (dx > 0) Alignment.CenterStart else Alignment.CenterEnd
            ) { Icon(Icons.Rounded.Delete, null, tint = Neu.danger, modifier = Modifier.size(20.dp)) }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val far = abs(dx) > size.width * 0.35f
                            dx = 0f
                            if (far) remove()
                        },
                        onDragCancel = { dx = 0f }
                    ) { change, amount ->
                        change.consume()
                        dx += amount
                    }
                }
                .offset { IntOffset(dx.roundToInt(), 0) }
                .then(if (lifted) Modifier.neuRaised(corner = 18.dp) else if (current) Modifier.neuInset(18.dp) else Modifier)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .padding(start = 12.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${index + 1}",
                Modifier.width(34.dp),
                color = if (current) Neu.text else Neu.textFaint,
                fontSize = 17.sp,
                fontWeight = FontWeight.Light
            )
            Column(Modifier.weight(1f)) {
                Text(title, color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(48.dp).pointerInput(Unit) { detectTapGestures { } }.then(handle),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.DragHandle, "Перетащить", tint = Neu.textFaint, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
fun QueueScreen(c: PlayerController, onClose: () -> Unit) {
    val byId = remember(c.tracks) { c.tracks.associateBy { it.id } }
    val ids = c.queueIds
    val web = c.webQueue
    // ключ «id#номер повтора» не меняется при перестановке
    val entries = remember(ids) {
        val seen = HashMap<String, Int>()
        ids.map { id ->
            val n = seen[id] ?: 0
            seen[id] = n + 1
            QueueEntry("$id#$n", id)
        }
    }
    val list = remember(entries) { entries.toMutableStateList() }
    val state = rememberLazyListState()
    val drag = remember { QueueDrag(state) }
    val currentKey = entries.getOrNull(c.queueIndex)?.key
    LaunchedEffect(Unit) {
        if (c.queueIndex in ids.indices) state.scrollToItem(c.queueIndex)
    }
    LaunchedEffect(list) { drag.cancel() }
    // автопрокрутка, когда строку тянут за край списка
    LaunchedEffect(drag.key, list) {
        while (drag.key != null) {
            val info = state.layoutInfo
            val bottom = info.viewportEndOffset - info.afterContentPadding
            val over = when {
                drag.top < 0f -> drag.top
                drag.top + drag.height > bottom -> drag.top + drag.height - bottom
                else -> 0f
            }
            if (over != 0f) {
                state.scrollBy(over.coerceIn(-90f, 90f) * 0.25f)
                drag.settle(list)
            }
            withFrameNanos { }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar("ОЧЕРЕДЬ", onClose)
        Text(
            if (ids.isEmpty()) "Очередь пуста" else tracksWord(ids.size) + " · ≡ порядок, смахни — убрать",
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            color = Neu.textFaint,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(list, key = { _, e -> e.key }) { i, e ->
                    val w = web[e.id]
                    val t = e.id.toLongOrNull()?.let { byId[it] }
                    val lifted = drag.key == e.key
                    val moving = if (lifted) Modifier.zIndex(1f).graphicsLayer {
                        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == e.key }
                        translationY = if (item != null) drag.top - item.offset else 0f
                    } else Modifier.animateItem()
                    Box(moving) {
                        QueueRow(
                            index = i,
                            title = t?.title ?: w?.title ?: "—",
                            artist = t?.artistWithEdition() ?: w?.let { "${it.artist} · ${it.sourceName}" } ?: "",
                            current = e.key == currentKey,
                            lifted = lifted,
                            handle = Modifier.pointerInput(e.key, list) {
                                detectDragGestures(
                                    onDragStart = { drag.start(e.key) },
                                    onDragEnd = { drag.finish(list, c) },
                                    onDragCancel = {
                                        drag.cancel()
                                        list.clear()
                                        list.addAll(entries)
                                    }
                                ) { change, amount ->
                                    change.consume()
                                    drag.top += amount.y
                                    drag.settle(list)
                                }
                            },
                            onClick = { c.queueJump(list.indexOfFirst { it.key == e.key }) },
                            onRemove = {
                                Undo.show("Убрано из очереди", c.queueRemoveUndoable(list.indexOfFirst { it.key == e.key }))
                            }
                        )
                    }
                }
            }
            JumpToPlaying(state, c.queueIndex.takeIf { it in ids.indices } ?: -1)
        }
    }
}

// ───────────────────────── таймер сна ─────────────────────────

@Composable
fun SleepDialog(c: PlayerController, onDismiss: () -> Unit) {
    NeuDialog(onDismiss) {
        Text("Таймер сна", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        val remaining = ((c.sleepEndsAt - System.currentTimeMillis()) / 60000).toInt() + 1
        val status = when {
            c.sleepEndsAt > 0 -> "Выключится через $remaining мин"
            c.sleepAfterTrack -> "Выключится после этого трека"
            else -> null
        }
        if (status != null) {
            Spacer(Modifier.height(4.dp))
            Text(status, color = Neu.textDim, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        DialogRow(null, "15 минут") { c.startSleep(15); onDismiss() }
        DialogRow(null, "30 минут") { c.startSleep(30); onDismiss() }
        DialogRow(null, "60 минут") { c.startSleep(60); onDismiss() }
        DialogRow(null, "90 минут") { c.startSleep(90); onDismiss() }
        DialogRow(null, "После этого трека") { c.sleepAfterCurrent(); onDismiss() }
        if (status != null) {
            DialogRow(null, "Выключить таймер") { c.cancelSleep(); onDismiss() }
        }
    }
}

// ───────────────────────── эквалайзер ─────────────────────────

@Composable
fun NeuToggle(on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 12.dp)
            .size(width = 52.dp, height = 28.dp)
            .neuInset(14.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(3.dp)
                .size(22.dp)
                .neuRaised(circle = true, depth = 3.dp, fill = if (on) Neu.text else Neu.knob)
        )
    }
}

@Composable
fun VSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier
            .width(36.dp)
            .pointerInput(Unit) {
                val r = 9.dp.toPx()
                detectTapGestures { o ->
                    change(((size.height - o.y - r) / (size.height - 2 * r)).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                val r = 9.dp.toPx()
                detectVerticalDragGestures { ch, _ ->
                    ch.consume()
                    change(((size.height - ch.position.y - r) / (size.height - 2 * r)).coerceIn(0f, 1f))
                }
            }
    ) {
        val cx = size.width / 2f
        val r = 9.dp.toPx()
        val sw = 3.dp.toPx()
        val y = r + (size.height - 2 * r) * (1f - value.coerceIn(0f, 1f))
        drawLine(Neu.track, Offset(cx, 0f), Offset(cx, size.height), sw, StrokeCap.Round)
        drawLine(Neu.textDim, Offset(cx, size.height), Offset(cx, y), sw, StrokeCap.Round)
        neuDot(Offset(cx, y), r, 3.dp.toPx(), Neu.knob)
        drawCircle(Neu.track, r, Offset(cx, y), style = Stroke(1.dp.toPx()))
    }
}

private fun freqLabel(hz: Int): String = if (hz >= 1000) {
    val k = hz / 1000.0
    (if (k == Math.floor(k)) k.toInt().toString() else "%.1f".format(k)) + " кГц"
} else "$hz Гц"

@Composable
fun EqScreen(onClose: () -> Unit) {
    val fx = AudioFx
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar("ЭКВАЛАЙЗЕР", onClose, menu = { NeuToggle(fx.fxOn) { fx.toggle() } })
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
            ) {
                items(fx.presets, key = { it.first }) { p ->
                    val sel = fx.preset == p.first
                    Box(
                        Modifier
                            .then(if (sel) Modifier.neuInset(16.dp) else Modifier.neuRaised(corner = 16.dp, depth = 4.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { fx.applyPreset(p.first) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(p.first, color = if (sel) Neu.text else Neu.textDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Авто по жанру", color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Сам подбирает пресет под каждый трек. Тронешь ползунок — выключится.",
                        color = Neu.textFaint, fontSize = 11.sp
                    )
                }
                NeuToggle(fx.auto) { fx.setAuto(!fx.auto) }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                val span = (fx.maxLevel - fx.minLevel).coerceAtLeast(1)
                fx.levels.forEachIndexed { i, l ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("%+.0f".format(l / 100f), color = Neu.textDim, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        VSlider(
                            value = (l - fx.minLevel).toFloat() / span,
                            onChange = { v -> fx.updateLevel(i, fx.minLevel + (v * span).toInt()) },
                            modifier = Modifier.height(220.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(freqLabel(fx.freqs.getOrElse(i) { 0 }), color = Neu.textFaint, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Text("Усиление баса", Modifier.padding(horizontal = 28.dp), color = Neu.textDim, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            NeuSlider(
                progress = fx.bass / 1000f,
                onChange = { fx.updateBass((it * 1000).toInt()) },
                onDone = {},
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)
            )
            if (!fx.fxOn) {
                Spacer(Modifier.height(20.dp))
                Text(
                    "Эквалайзер выключен — включи переключатель вверху",
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                    color = Neu.textFaint,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
