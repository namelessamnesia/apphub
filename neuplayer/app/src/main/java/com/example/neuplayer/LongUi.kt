package com.example.neuplayer

/* Этап 6: экран длинных записей: перемотка −10/+30 с, скорость и полка «Продолжить» на главной. */

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

fun speedLabel(v: Float): String = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.') + "×"

/** «Осталось 3 ч 12 мин». */
fun leftText(ms: Long): String {
    val m = (ms / 60_000).toInt()
    return when {
        m >= 60 -> "осталось ${m / 60} ч ${m % 60} мин"
        m >= 1 -> "осталось $m мин"
        else -> "осталось меньше минуты"
    }
}

/** Ряд под временем в плеере: назад на 10 с, скорость, вперёд на 30 с. Только для длинных записей. */
@Composable
fun LongRow(c: PlayerController) {
    var sheet by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LongBtn(Icons.Rounded.Replay10) { c.skipBack() }
        Spacer(Modifier.width(20.dp))
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier
                .height(36.dp)
                .clip(shape)
                .border(1.dp, Neu.accent2.copy(alpha = 0.75f), shape)
                .clickable { sheet = true }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(speedLabel(c.speed), color = Neu.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.width(20.dp))
        LongBtn(Icons.Rounded.Forward30) { c.skipForward() }
    }
    if (sheet) {
        NeuSheet(onDismiss = { sheet = false }, title = "Скорость") {
            speeds.forEach { v ->
                val on = abs(v - c.speed) < 0.01f
                SheetItem(
                    if (on) Icons.Rounded.Check else Icons.Rounded.Speed,
                    speedLabel(v),
                    sub = if (v == 1f) "обычная" else null
                ) { c.changeSpeed(v); sheet = false }
            }
        }
    }
}

@Composable
private fun LongBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        DuoIcon(icon, 26.dp)
    }
}

/** Полка «Продолжить» на главной: книги и длинные записи с места остановки. Пустая — не занимает места. */
@Composable
fun ContinueShelf(c: PlayerController) {
    val v = LongPlay.version
    val items = remember(v, c.tracks) { LongPlay.shelf(c.tracks.associateBy { it.id }) }
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(
            "ПРОДОЛЖИТЬ",
            Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp),
            color = Neu.textDim,
            fontFamily = Look.display,
            fontSize = Look.size(11f, 9.5f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            maxLines = 1
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.first.id }) { (t, s) -> LongCard(t, s, c) }
        }
    }
}

@Composable
private fun LongCard(t: Track, s: LongState, c: PlayerController) {
    val playing = t.id == c.currentId
    // у книги главное — название книги, а глава идёт второй строкой
    val book = t.isBook && t.album.isNotBlank() && t.album != "Неизвестный альбом"
    Column(
        Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { c.resumeLong(t) }
    ) {
        Box(Modifier.size(128.dp)) {
            val shape = RoundedCornerShape(6.dp)
            ArtImage(
                t,
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .border(1.dp, if (playing) Neu.accent else Neu.line, shape)
            )
            CornerBrackets(Modifier.fillMaxSize().padding(5.dp), length = 10.dp, alpha = 0.75f, stroke = 1.dp)
            if (s.dur > 0) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth((s.pos.toFloat() / s.dur).coerceIn(0.02f, 1f))
                        .height(3.dp)
                        .background(Neu.accent)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (book) t.album else t.title,
            color = if (playing) Neu.accent else Neu.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(if (book) t.title else t.artist, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (s.dur > 0 && s.pos > 0) leftText(s.dur - s.pos) else if (s.pos > 0) "с ${fmt(s.pos)}" else "начать",
            color = Neu.textFaint, fontSize = 10.sp, maxLines = 1
        )
    }
}
