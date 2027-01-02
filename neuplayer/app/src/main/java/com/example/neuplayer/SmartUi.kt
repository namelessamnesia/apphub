package com.example.neuplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun <T> Set<T>.toggled(x: T): Set<T> = if (x in this) this - x else this + x

private fun decadeLabel(d: Int): String = if (d == 0) "Нет года" else if (d < 2000) "${d % 100}-е" else "$d-е"

fun vocalLabel(k: String): String = when (k) {
    "inst" -> "Инструментал"
    "other" -> "Вокальные сэмплы / без слов"
    "sample" -> "Речь / сэмплы"
    "sung" -> "Вокал без уточнения"
    "female" -> "Женский вокал"
    "male" -> "Мужской вокал"
    "group" -> "Группа / дуэт"
    "none" -> "Нет данных"
    else -> "Другое"
}

private val lengthLabels = listOf("до 3 мин", "3–6 мин", "6–20 мин", "20+ мин (сеты)")

@Composable
fun NeuChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .then(if (selected) Modifier.neuInset(16.dp) else Modifier.neuRaised(corner = 16.dp, depth = 4.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(
            label,
            color = if (selected) Neu.text else Neu.textDim,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun ChipGroup(
    title: String,
    items: List<Pair<String, String>>,
    isSelected: (String) -> Boolean,
    onToggle: (String) -> Unit
) {
    if (items.isEmpty()) return
    Text(
        title,
        Modifier.padding(horizontal = 24.dp),
        color = Neu.textFaint,
        fontSize = 12.sp,
        letterSpacing = 1.sp,
        fontWeight = FontWeight.Bold
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.first }) { (k, label) ->
            NeuChip(label, isSelected(k)) { onToggle(k) }
        }
    }
    Spacer(Modifier.height(6.dp))
}

private fun autoName(f: SmartFilter): String {
    val parts = ArrayList<String>()
    parts.addAll(f.genres)
    parts.addAll(f.decades.sorted().map { decadeLabel(it) })
    parts.addAll(f.years.sorted().map { if (it == 0) "Нет года" else it.toString() })
    parts.addAll(f.vocals.map { vocalLabel(it) })
    parts.addAll(f.countries)
    parts.addAll(f.langs)
    if (f.query.isNotBlank()) parts.add(f.query.trim())
    val s = parts.joinToString(" · ")
    return if (s.isEmpty()) "Подборка" else s.take(48)
}

@Composable
fun SmartScreen(c: PlayerController, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var f by remember { mutableStateOf(SmartFilter()) }
    var saving by remember { mutableStateOf(false) }
    var seed by remember { mutableIntStateOf(1) }
    var fixing by remember { mutableStateOf(false) }

    if (fixing) {
        BackHandler { fixing = false }
        ArtistFixScreen(c) { fixing = false }
        return
    }

    LaunchedEffect(Unit) {
        if (c.artistLookup) {
            c.enrichArtists()
            c.enrichAlbums()
        }
    }

    val infosState = produceState(
        emptyList<TrackInfo>(), c.tracks, c.artistMeta, c.enrichActive, c.albumMeta, c.albumActive
    ) {
        val tracks = c.tracks
        val meta = c.artistMeta
        val albums = c.albumMeta
        value = withContext(Dispatchers.Default) { Smart.build(tracks, meta, albums) }
    }
    val infos = infosState.value

    val genreCounts = remember(infos, f.strictGenres) {
        infos.flatMap { Smart.filterGenres(it, f.strictGenres).ifEmpty { listOf("Без жанра") } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }
    val countryCounts = remember(infos) {
        infos.flatMap { it.country.ifEmpty { "Нет данных" }.split(" / ") }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
    }
    val langCounts = remember(infos) {
        infos.map { it.lang.ifEmpty { "Не определён" } }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
    }
    val vocalCounts = remember(infos) { infos.groupingBy { it.vocal.ifEmpty { "none" } }.eachCount() }
    val decades = remember(infos) {
        infos.map { it.year }.filter { it > 0 }.map { it / 10 * 10 }.distinct().sorted()
    }

    val now = System.currentTimeMillis()
    var live by remember { mutableStateOf(false) }
    val favs = combinedFavorites(c)
    val tempos = c.tools.tempos(c.tracks)
    val result by produceState(emptyList<TrackInfo>(),infos,f,favs,c.stats,c.playlists,seed,tempos) {
        value = emptyList()
        val stats = c.stats
        val lists = c.playlists
        value = withContext(Dispatchers.Default) { f.select(infos,lists,favs,stats,now,seed.toLong(),tempos) }
    }
    val resultTracks = result.map { it.t }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar(
            "ПОДБОРКА",
            onClose,
            menu = {
                Text(
                    "Сбросить",
                    Modifier
                        .padding(end = 14.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { f = SmartFilter() }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    color = Neu.textDim,
                    fontSize = 13.sp
                )
            }
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            RuleControls(c, f, { f = it }, { live = true })
            Text(
                "Страна относится к исполнителю. Совместные проекты могут входить в несколько стран. ≈ означает оценку жанра. Год ремастера указан перед годом оригинала в скобках.",
                Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = Neu.textFaint, fontSize = 12.sp
            )
            Text(
                (if (c.checkingSongs) "Остановить проверку" else "Уточнить язык по текстам LRCLIB") +
                    if (c.songProgress.isBlank()) "" else " · " + c.songProgress,
                Modifier.fillMaxWidth().clickable { c.toggleSongCheck() }.padding(horizontal = 24.dp, vertical = 8.dp),
                color = Neu.accent, fontSize = 13.sp
            )
            if (!c.checkingSongs) {
                Text(
                    "Уточнить жанры и годы в Apple Music",
                    Modifier.fillMaxWidth().clickable { c.toggleSongCheck(true) }.padding(horizontal = 24.dp, vertical = 8.dp),
                    color = Neu.accent, fontSize = 13.sp
                )
            }
            Text(
                "LRCLIB получает имя исполнителя и название, Apple Music — имя исполнителя. " +
                    "Длительность сверяется на устройстве. Язык определяется приблизительно.",
                Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = Neu.textFaint, fontSize = 12.sp
            )
            // состояние загрузки данных об исполнителях
            val total = c.enrichTotal
            val done = c.enrichDone
            if (!c.artistLookup) {
                Text(
                    "Работают каталог и теги файлов. Включить поиск исполнителей в интернете",
                    Modifier
                        .fillMaxWidth()
                        .clickable { c.changeArtistLookup(true); c.enrichArtists() }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    color = Neu.textFaint,
                    fontSize = 12.sp
                )
            } else if (c.enrichActive) {
                Text(
                    "Загружаю данные об исполнителях (страна, жанры): $done из $total. " +
                        "Фильтры пополняются по ходу, сначала самые крупные исполнители.",
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    color = Neu.textFaint,
                    fontSize = 12.sp
                )
            }

            if (c.artistLookup && c.albumActive) {
                Text(
                    "Дозаполняю жанры и годы альбомов, где в файлах нет тегов: ${c.albumDone} из ${c.albumTotal}. " +
                        "Найденное сразу попадает в фильтры; теги в файлах не меняются.",
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    color = Neu.textFaint,
                    fontSize = 12.sp
                )
            }

            val unknownArtists = infos.asSequence()
                .map { artistOf(it.t) }
                .filter { it.isNotEmpty() }
                .distinct()
                .count { c.artistMeta[it.lowercase()]?.found != true }
            val loading = c.artistLookup && c.enrichActive
            if (c.artistLookup && !c.enrichActive && c.enrichError.isNotEmpty()) {
                Text(
                    "Загрузка остановлена: ${c.enrichError}. Продолжится при следующем запуске.",
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    color = Neu.textFaint,
                    fontSize = 12.sp
                )
            }
            if (unknownArtists > 0 && !loading) {
                Text(
                    "Нет данных по $unknownArtists исполнителям — заполнить вручную",
                    Modifier
                        .fillMaxWidth()
                        .clickable { fixing = true }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    color = Neu.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            ChipGroup(
                "ИСТОЧНИК ЖАНРА",
                listOf("track" to "Запись и теги файла", "all" to "Также оценки по альбому и артисту"),
                { (it == "track") == f.strictGenres },
                { f = f.copy(strictGenres = it == "track", genres = emptySet()) }
            )
            ChipGroup(
                "ЖАНР",
                genreCounts.map { it.key to "${it.key} · ${it.value}" },
                { it in f.genres },
                { k -> f = f.copy(genres = f.genres.toggled(k)) }
            )

            val oldDecades = decades.filter { it < 2000 }
            val newDecades = decades.filter { it >= 2010 }
            val eraItems = ArrayList<Pair<String, String>>()
            if (oldDecades.isNotEmpty()) eraItems.add("old" to "Прошлый век (до 2000)")
            if (newDecades.isNotEmpty()) eraItems.add("new" to "2010 и новее")
            decades.forEach { eraItems.add(it.toString() to decadeLabel(it)) }
            ChipGroup(
                "ЭПОХА · ДЛЯ РЕМАСТЕРА ПО ОРИГИНАЛУ",
                eraItems,
                { k ->
                    when (k) {
                        "old" -> oldDecades.isNotEmpty() && f.decades.containsAll(oldDecades)
                        "new" -> newDecades.isNotEmpty() && f.decades.containsAll(newDecades)
                        else -> (k.toIntOrNull() ?: -1) in f.decades
                    }
                },
                { k ->
                    f = when (k) {
                        "old" -> f.copy(
                            decades = if (f.decades.containsAll(oldDecades)) f.decades - oldDecades.toSet()
                            else f.decades + oldDecades
                        )
                        "new" -> f.copy(
                            decades = if (f.decades.containsAll(newDecades)) f.decades - newDecades.toSet()
                            else f.decades + newDecades
                        )
                        else -> f.copy(decades = f.decades.toggled(k.toInt()))
                    }.copy(years = emptySet())
                }
            )

            val years = remember(infos, f.decades) {
                infos.map { it.year }.filter { f.decades.isEmpty() || it / 10 * 10 in f.decades }
                    .distinct().sortedDescending()
            }
            ChipGroup(
                "ГОД · ДЛЯ РЕМАСТЕРА ПО ОРИГИНАЛУ",
                years.map { it.toString() to if (it == 0) "Нет года" else it.toString() },
                { it.toInt() in f.years },
                { f = f.copy(years = f.years.toggled(it.toInt())) }
            )
            ChipGroup(
                "ВОКАЛ",
                listOf("inst", "female", "male", "group", "sung", "sample", "other", "none")
                    .filter { (vocalCounts[it] ?: 0) > 0 }
                    .map { it to "${vocalLabel(it)} · ${vocalCounts[it]}" },
                { it in f.vocals },
                { k -> f = f.copy(vocals = f.vocals.toggled(k)) }
            )

            ChipGroup(
                "СТРАНА ИСПОЛНИТЕЛЯ",
                countryCounts.map { it.key to "${it.key} · ${it.value}" },
                { it in f.countries },
                { k -> f = f.copy(countries = f.countries.toggled(k)) }
            )

            ChipGroup(
                "ЯЗЫК ВОКАЛА",
                langCounts.map { it.key to "${it.key} · ${it.value}" },
                { it in f.langs },
                { k -> f = f.copy(langs = f.langs.toggled(k)) }
            )

            ChipGroup(
                "ДЛИТЕЛЬНОСТЬ",
                lengthLabels.mapIndexed { i, l -> i.toString() to l },
                { (it.toIntOrNull() ?: -1) in f.lengths },
                { k -> f = f.copy(lengths = f.lengths.toggled(k.toInt())) }
            )

            ChipGroup(
                "КАЧЕСТВО",
                listOf("lossless" to "Без потерь (FLAC, ALAC, WAV)", "lossy" to "MP3 / AAC и др."),
                { f.quality == it },
                { k -> f = f.copy(quality = if (f.quality == k) "" else k) }
            )

            ChipGroup(
                "ИСТОРИЯ (ВСЕ ВЫБРАННЫЕ СРАЗУ)",
                listOf(
                    "fav" to "Избранное",
                    "new30" to "Новые (30 дней)",
                    "unplayed" to "Не слушал",
                    "stale" to "Давно не слушал (60+ дн.)",
                    "six" to "Не слушал полгода",
                    "often" to "Часто слушаю (3+)"
                ),
                { it in f.flags },
                { k -> f = f.copy(flags = f.flags.toggled(k)) }
            )

            Text(
                "ПОИСК ВНУТРИ ПОДБОРКИ",
                Modifier.padding(horizontal = 24.dp),
                color = Neu.textFaint,
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(46.dp)
                    .neuInset(23.dp)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (f.query.isEmpty()) Text("Название, исполнитель, альбом", color = Neu.textFaint, fontSize = 14.sp)
                BasicTextField(
                    value = f.query,
                    onValueChange = { f = f.copy(query = it) },
                    singleLine = true,
                    textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
                    cursorBrush = SolidColor(Neu.text),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(18.dp))

            ChipGroup(
                "РАЗМЕР ПОДБОРКИ",
                listOf("25" to "25", "50" to "50", "100" to "100", "0" to "Все"),
                { f.limit == it.toInt() },
                { k -> f = f.copy(limit = k.toInt()) }
            )
            ChipGroup(
                "ПОРЯДОК",
                listOf("rand" to "Вперемешку", "year" to "По году", "artist" to "По исполнителю", "up" to "Разгон BPM", "down" to "Спад BPM"),
                { f.sort == it },
                { k ->
                    if (k == "rand") seed++
                    f = f.copy(sort = k)
                }
            )

            Text(
                "Аудиокниги исключены. Неизвестный вокал не считается инструменталом. " +
                    "В режиме «Запись и теги файла» оценки жанра по исполнителю и альбому скрыты.",
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                color = Neu.textFaint,
                fontSize = 11.sp
            )

            if (resultTracks.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "ПРЕДПРОСМОТР",
                    Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                    color = Neu.textFaint,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                result.take(20).forEach { info ->
                    val t = info.t
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { c.play(t, resultTracks); onClose() }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = Neu.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val date = t.recordingLabel().ifEmpty { info.year.takeIf { it > 0 }?.toString().orEmpty() }
                            val genre = Smart.filterGenres(info, f.strictGenres).joinToString(" / ")
                            Text(listOf(t.artist, date, info.country, info.lang, vocalLabel(info.vocal.ifEmpty { "none" }),
                                if (genre.isNotEmpty() && Smart.filterGenres(info, true).isEmpty()) "≈ $genre" else genre)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                                color = Neu.textDim, fontSize = 11.sp)
                        }
                    }
                }
                if (resultTracks.size > 20) {
                    Text(
                        "…и ещё ${resultTracks.size - 20}",
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        color = Neu.textFaint,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // нижняя панель
        val totalMs = resultTracks.sumOf { it.durationMs }
        val hours = totalMs / 3_600_000
        val mins = (totalMs / 60_000) % 60
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .neuRaised(corner = 24.dp, depth = 6.dp)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(tracksWord(resultTracks.size), color = Neu.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (resultTracks.isEmpty()) "Измени фильтры"
                    else if (hours > 0) "≈ $hours ч $mins мин" else "≈ $mins мин",
                    color = Neu.textFaint,
                    fontSize = 11.sp
                )
            }
            WheelBtn(Icons.Rounded.PlaylistAdd, Neu.textDim) { if (resultTracks.isNotEmpty()) saving = true }
            WheelBtn(Icons.Rounded.Shuffle, Neu.textDim) {
                if (resultTracks.isNotEmpty()) {
                    c.playList(resultTracks, true,fixed=true)
                    onClose()
                }
            }
            WheelBtn(Icons.Rounded.PlayArrow, Neu.text) {
                if (resultTracks.isNotEmpty()) {
                    c.playList(resultTracks, false,fixed=true)
                    onClose()
                }
            }
        }
    }

    if (live) NameDialog("Живая подборка",autoName(f),"Сохранить",{ live = false }) { name ->
        c.tools.saveRule(name.trim(),f)
        live = false
    }
    if (saving) {
        NameDialog("Сохранить подборку", autoName(f), "Сохранить", { saving = false }) { name ->
            c.createPlaylistWith(name, resultTracks.map { it.id })
            saving = false
            Toast.makeText(ctx, "Плейлист «${name.trim()}» сохранён", Toast.LENGTH_SHORT).show()
        }
    }
}
