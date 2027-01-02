package com.example.neuplayer
import androidx.compose.material.icons.rounded.*

// Этап 5, вторая часть: главная вкладка с полками и экран «Моя музыка».
// Данные считает `Brain` (полки и сводка), здесь только показ. Считается не на главном потоке (`PlayerController.homeData`).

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Что показывает главная: полки и подпись под «Моей волной». */
class HomeData(val shelves: List<Shelf>, val vibe: String)

// ───────────────────────── главная ─────────────────────────

@Composable
fun HomeTab(c: PlayerController, onOpenPlayer: () -> Unit, onOpenMyMusic: () -> Unit) {
    var seed by remember { mutableStateOf(System.currentTimeMillis()) }
    // пересчёт при смене библиотеки, статистики, истории, избранного и «не предлагать»; seed — для кнопки «Обновить»
    val data by produceState<HomeData?>(null, seed, c.tracks, c.stats, c.brain, c.favorites) {
        value = c.homeData(seed)
    }
    val d = data
    // отрывок из «Вышло новое» не должен играть после ухода с главной
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { c.stopPreview(true) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
        item(key = "wave") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, Neu.accent2.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                    .clickable { c.startWave(); onOpenPlayer() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DuoIcon(Icons.Rounded.Waves, 26.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        "Моя волна",
                        color = Neu.accent,
                        fontFamily = Look.display,
                        fontSize = Look.size(16f, 13f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    val sub = d?.vibe ?: ""
                    Text(
                        if (sub.isNotEmpty()) sub else "по вкусу и времени суток",
                        color = Neu.textDim,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        item(key = "chips") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeuChip(Icons.Rounded.LibraryMusic, "Моя музыка", Modifier.weight(1f)) { onOpenMyMusic() }
                NeuChip(Icons.Rounded.Refresh, "Обновить", Modifier.weight(1f)) { seed = System.currentTimeMillis() }
            }
        }
        item(key = "tools") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeuChip(Icons.Rounded.LibraryMusic, "Подборки", Modifier.weight(1f)) { c.tools.page = "rules" }
                NeuChip(Icons.Rounded.LibraryMusic, "Коллекция", Modifier.weight(1f)) { c.tools.page = "collection" }
            }
        }
        item(key = "listen") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeuChip(Icons.Rounded.PlayArrow, "Кассета", Modifier.weight(1f)) { c.tools.page = "tape" }
                NeuChip(Icons.Rounded.History, "Дневник", Modifier.weight(1f)) { c.tools.page = "history" }
                NeuChip(Icons.Rounded.Tune, "Волна", Modifier.weight(1f)) { c.tools.page = "wave" }
            }
        }
        item(key = "long_continue") { ContinueShelf(c) }
        // ключ не "fresh": так зовётся полка «Новое в библиотеке» из Brain, и два одинаковых ключа в LazyColumn роняют приложение
        item(key = "releases") { NewReleasesShelf(c) }
        if (d == null) {
            item(key = "loading") { HomeNote("Собираю полки…") }
        } else if (d.shelves.isEmpty()) {
            item(key = "empty") {
                HomeNote("Послушай несколько треков: здесь появятся «Недавно играли», «Часто слушаешь», «Сейчас подходит» и другие полки. А «Моя волна» работает уже сейчас.")
            }
        } else {
            items(d.shelves, key = { it.key }) { sh -> ShelfBlock(sh, c) }
        }
    }
}

@Composable
private fun HomeNote(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
        color = Neu.textFaint,
        fontSize = 13.sp,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun ShelfBlock(sh: Shelf, c: PlayerController) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            sh.title.uppercase(),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp),
            color = Neu.textDim,
            fontFamily = Look.display,
            fontSize = Look.size(11f, 9.5f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (sh.why.isNotEmpty()) {
            Text(
                sh.why,
                Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
                color = Neu.textFaint,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(sh.tracks, key = { it.id }) { t -> ShelfCard(t, c) { c.play(t, sh.tracks) } }
        }
    }
}

@Composable
private fun ShelfCard(t: Track, c: PlayerController, onClick: () -> Unit) {
    val playing = t.id == c.currentId
    Column(
        Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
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
        }
        Spacer(Modifier.height(6.dp))
        Text(
            t.title,
            color = if (playing) Neu.accent else Neu.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(t.artist, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── «Моя музыка» ─────────────────────────

@Composable
fun MyMusicScreen(c: PlayerController, onClose: () -> Unit) {
    val sum by produceState<BrainSummary?>(null, c.stats, c.brain, c.tracks) { value = c.mySummary() }
    val byId = remember(c.tracks) { c.tracks.associateBy { it.id } }
    val hiddenTracks = c.brain.blockedTracks.mapNotNull { byId[it] }.sortedBy { it.title.lowercase() }
    val hiddenArtists = c.brain.blockedArtists.toList().sorted()
    val s = sum

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar(title = "МОЯ МУЗЫКА", onBack = onClose)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 40.dp)) {
            if (s == null) {
                item(key = "loading") { HomeNote("Считаю…") }
            } else if (s.totalPlays == 0) {
                item(key = "none") {
                    HomeNote("Пока нет статистики. Она появится, когда ты прослушаешь несколько треков до конца.")
                }
            } else {
                item(key = "totals") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        BigStat(s.totalPlays.toString(), "прослушиваний", Modifier.weight(1f))
                        BigStat(s.skipsTotal.toString(), "пропусков в начале", Modifier.weight(1f))
                    }
                }
                val bMax = (s.buckets.maxOrNull() ?: 0).coerceAtLeast(1)
                if (s.buckets.sum() > 0) {
                    item(key = "bucketsL") { MyLabel("КОГДА СЛУШАЕШЬ") }
                    items(4, key = { "bucket$it" }) { i ->
                        val v = s.buckets.getOrElse(i) { 0 }
                        StatBar(Brain.bucketLabel(i), v.toString(), v.toFloat() / bMax)
                    }
                }
                if (s.genres.isNotEmpty()) {
                    item(key = "genresL") { MyLabel("ЖАНРЫ") }
                    val gMax = (s.genres.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(0.01f)
                    items(s.genres.size, key = { "genre$it" }) { i ->
                        val g = s.genres[i]
                        StatBar(g.first, (g.second * 100).toInt().toString() + "%", g.second / gMax)
                    }
                }
                if (s.topArtists.isNotEmpty()) {
                    item(key = "artistsL") { MyLabel("ИСПОЛНИТЕЛИ") }
                    val aMax = (s.topArtists.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    items(s.topArtists.size, key = { "artist$it" }) { i ->
                        val a = s.topArtists[i]
                        StatBar(a.first, a.second.toString(), a.second.toFloat() / aMax)
                    }
                }
                if (s.topTracks.isNotEmpty()) {
                    item(key = "tracksL") { MyLabel("ТРЕКИ") }
                    val list = s.topTracks.map { it.first }
                    items(s.topTracks.size, key = { "track" + s.topTracks[it].first.id }) { i ->
                        val tr = s.topTracks[i]
                        ItemRow(
                            art = tr.first,
                            round = false,
                            title = tr.first.title,
                            subtitle = tr.first.artist,
                            onClick = { c.play(tr.first, list) },
                            trailing = {
                                Text(tr.second.toString(), color = Neu.textDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        )
                    }
                }
            }

            // что скрыто из подборок; сами файлы остаются в библиотеке
            item(key = "hiddenL") { MyLabel("НЕ ПРЕДЛАГАТЬ") }
            if (hiddenTracks.isEmpty() && hiddenArtists.isEmpty()) {
                item(key = "hiddenNone") {
                    Text(
                        "Пусто. Трек или исполнителя можно скрыть из меню плеера: «Не предлагать». В «Моей волне», радио и автопродолжении они не появятся.",
                        Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                        color = Neu.textFaint,
                        fontSize = 12.sp
                    )
                }
            }
            items(hiddenArtists.size, key = { "ha" + hiddenArtists[it] }) { i ->
                val key = hiddenArtists[i]
                val shown = c.tracks.firstOrNull { artistOf(it).lowercase() == key }?.let { artistOf(it) } ?: key
                HiddenRow(shown, "исполнитель") { c.toggleArtistBlocked(key) }
            }
            items(hiddenTracks.size, key = { "ht" + hiddenTracks[it].id }) { i ->
                val tr = hiddenTracks[i]
                HiddenRow(tr.title, tr.artist) { c.toggleBlocked(tr) }
            }
        }
    }
}

@Composable
private fun MyLabel(text: String) {
    Text(
        text,
        Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 6.dp),
        color = Neu.textFaint,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

@Composable
private fun BigStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            value,
            color = Neu.accent,
            fontFamily = Look.display,
            fontSize = Look.size(28f, 22f),
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(label, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatBar(label: String, value: String, frac: Float) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = Neu.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = Neu.textDim, fontSize = 12.sp, maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Neu.lineSoft)) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0.03f, 1f)).height(3.dp).background(Echo.brush))
        }
    }
}

@Composable
private fun HiddenRow(title: String, sub: String, onRestore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DuoIcon(Icons.Rounded.Block, 18.dp, alpha = 0.7f)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) {
                Text(sub, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, Neu.lineStrong, RoundedCornerShape(16.dp))
                .clickable(onClick = onRestore)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Вернуть", color = Neu.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
