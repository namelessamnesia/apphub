package com.example.neuplayer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

// ───────────────────────── Deezer (бесплатно, без ключей) ─────────────────────────

data class DzArtist(val id: Long, val name: String, val picture: String)

data class DzTrack(
    val id: Long,
    val title: String,
    val album: String,
    val cover: String,
    /** Ссылка на 30-секундный отрывок; пустая, если Deezer его не дал. */
    val preview: String,
    /** Основной исполнитель трека; заполняется только для «фитов» (когда это не сам артист страницы). */
    val artist: String = ""
)

/** Релиз из дискографии. [kind]: 1 — LP (альбом), 2 — EP, 3 — сингл, 4 — сборник. [year] 0 — дата неизвестна. */
data class DzAlbum(val id: Long, val title: String, val cover: String, val year: Int, val kind: Int)

private fun kindName(k: Int) = when (k) { 2 -> "EP"; 3 -> "Сингл"; 4 -> "Сборник"; else -> "LP" }

private val noteRe = Regex("""\s*[(\[][^)\]]*[)\]]""")
private val editionRe = Regex("""\s+[-–]\s+(?:\d{4}\s+)?(?:remaster|deluxe|expanded|anniversary|special|bonus|reissue|collector).*""", RegexOption.IGNORE_CASE)

/** Название без «(Deluxe Edition)», «[Remastered]», «- 2011 Remaster» — чтобы переиздания считались одним релизом. */
fun dzBaseTitle(t: String): String = dzNorm(editionRe.replace(noteRe.replace(t, ""), "")).ifEmpty { dzNorm(t) }

/** Имя без регистра, диакритики, знаков и артикля «the» — для сравнения названий. */
fun dzNorm(s: String): String {
    val d = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    return d.replace("&", " and ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .removePrefix("the ")
        .trim()
}

object Deezer {
    /** null — ничего не найдено или сервис вернул ошибку в теле ответа; IOException — нет сети / ошибка HTTP. */
    private fun get(path: String): JSONObject? {
        val body = Online.httpGetLenient("https://api.deezer.com$path") ?: return null
        val o = JSONObject(body)
        return if (o.has("error")) null else o
    }

    private fun artists(arr: JSONArray?): List<DzArtist> {
        if (arr == null) return emptyList()
        val out = ArrayList<DzArtist>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.jstr("name")
            if (name.isBlank()) continue
            out.add(DzArtist(o.optLong("id"), name, o.jstr("picture_big").ifBlank { o.jstr("picture_medium") }))
        }
        return out
    }

    /** Ищет артиста по имени. Берём только похожее по названию — иначе лучше честно сказать «не нашёл». */
    suspend fun findArtist(name: String): DzArtist? = withContext(Dispatchers.IO) {
        val o = get("/search/artist?q=${urlEnc(name)}&limit=5") ?: return@withContext null
        val list = artists(o.optJSONArray("data"))
        val n = dzNorm(name)
        list.firstOrNull { dzNorm(it.name) == n }
            ?: list.firstOrNull { val m = dzNorm(it.name); m.isNotEmpty() && n.isNotEmpty() && (m.contains(n) || n.contains(m)) }
    }

    suspend fun related(id: Long): List<DzArtist> = withContext(Dispatchers.IO) {
        val o = get("/artist/$id/related?limit=30") ?: return@withContext emptyList()
        artists(o.optJSONArray("data"))
    }

    suspend fun top(id: Long): List<DzTrack> = withContext(Dispatchers.IO) {
        val o = get("/artist/$id/top?limit=6") ?: return@withContext emptyList()
        val arr = o.optJSONArray("data") ?: return@withContext emptyList()
        val out = ArrayList<DzTrack>()
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val title = t.jstr("title")
            if (title.isBlank()) continue
            val al = t.optJSONObject("album")
            out.add(
                DzTrack(
                    t.optLong("id"), title,
                    al?.jstr("title") ?: "",
                    al?.jstr("cover_medium") ?: "",
                    t.jstr("preview")
                )
            )
        }
        out
    }

    /**
     * Вся дискография артиста (до 300 релизов). Переиздания схлопываются в один релиз с самым ранним годом.
     * Сортировка: год от нового к старому, внутри года LP → EP → сингл → сборник; без даты — в конце.
     */
    suspend fun albums(id: Long): List<DzAlbum> = withContext(Dispatchers.IO) {
        val all = ArrayList<DzAlbum>()
        var index = 0
        while (index < 300) {
            val o = get("/artist/$id/albums?limit=100&index=$index") ?: break
            val arr = o.optJSONArray("data") ?: break
            for (i in 0 until arr.length()) {
                val a = arr.getJSONObject(i)
                val title = a.jstr("title")
                val aid = a.optLong("id")
                if (title.isBlank() || aid <= 0) continue
                val y = a.jstr("release_date").take(4).toIntOrNull() ?: 0
                val kind = when (a.jstr("record_type").lowercase()) { "ep" -> 2; "single" -> 3; "compile" -> 4; else -> 1 }
                all.add(DzAlbum(aid, title, a.jstr("cover_medium").ifBlank { a.jstr("cover") }, if (y in 1900..2100) y else 0, kind))
            }
            if (arr.length() < 100 || !o.has("next")) break
            index += 100
        }
        val best = LinkedHashMap<String, DzAlbum>()
        for (al in all) {
            val key = dzBaseTitle(al.title) + "|" + al.kind
            val old = best[key]
            if (old == null || (al.year > 0 && (old.year == 0 || al.year < old.year))) best[key] = al
        }
        best.values.sortedWith(
            compareBy<DzAlbum> { if (it.year == 0) 1 else 0 }.thenByDescending { it.year }.thenBy { it.kind }.thenBy { it.title.lowercase() }
        )
    }

    /** Треки релиза с 30-секундными отрывками (у части треков отрывка нет). */
    suspend fun albumTracks(id: Long, cover: String): List<DzTrack> = withContext(Dispatchers.IO) {
        val o = get("/album/$id/tracks?limit=100") ?: return@withContext emptyList()
        val arr = o.optJSONArray("data") ?: return@withContext emptyList()
        val out = ArrayList<DzTrack>()
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val title = t.jstr("title")
            if (title.isBlank()) continue
            out.add(DzTrack(t.optLong("id"), title, "", cover, t.jstr("preview")))
        }
        out
    }

    /** «Фиты»: популярные треки, где артист участвует, а основной исполнитель другой (по списку популярных, не по всей истории). */
    suspend fun features(id: Long): List<DzTrack> = withContext(Dispatchers.IO) {
        val o = get("/artist/$id/top?limit=100") ?: return@withContext emptyList()
        val arr = o.optJSONArray("data") ?: return@withContext emptyList()
        val out = ArrayList<DzTrack>()
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val main = t.optJSONObject("artist") ?: continue
            if (main.optLong("id") == id) continue
            val title = t.jstr("title")
            if (title.isBlank()) continue
            val al = t.optJSONObject("album")
            out.add(DzTrack(t.optLong("id"), title, al?.jstr("title") ?: "", al?.jstr("cover_medium") ?: "", t.jstr("preview"), main.jstr("name")))
        }
        out
    }
}

// ───────────────────────── экран «Что ещё послушать» ─────────────────────────

/** Исполнитель из твоей библиотеки: как он записан в тегах (для перехода) и сколько у него треков. */
private class LibArtist(var raw: String, var count: Int)

private fun libraryIndex(tracks: List<Track>): Map<String, LibArtist> {
    val m = HashMap<String, LibArtist>()
    for (t in tracks) {
        if (t.isBook) continue
        val a = artistOf(t)
        if (a.isEmpty()) continue
        val e = m.getOrPut(dzNorm(a)) { LibArtist("", 0) }
        e.count++
        if (t.artist != "Неизвестный исполнитель" && (e.raw.isEmpty() || t.artist == a)) e.raw = t.artist
    }
    return m
}

private fun libraryTitles(tracks: List<Track>): Set<String> {
    val out = HashSet<String>()
    for (t in tracks) {
        if (t.isBook) continue
        val a = artistOf(t)
        if (a.isNotEmpty()) out.add(dzNorm(a) + "|" + dzNorm(t.title))
    }
    return out
}

private fun libraryAlbums(tracks: List<Track>): Set<String> {
    val out = HashSet<String>()
    for (t in tracks) {
        if (t.isBook || t.album.isBlank()) continue
        val a = artistOf(t)
        if (a.isNotEmpty()) out.add(dzNorm(a) + "|" + dzBaseTitle(t.album))
    }
    return out
}

/** Одна открытая «страница»: артист и то, что про него подгрузили. */
private class DzPage(val artist: DzArtist) {
    var related by mutableStateOf<List<DzArtist>?>(null)
    var top by mutableStateOf<List<DzTrack>?>(null)
    var failed by mutableStateOf(false)

    // дискография: null — ещё грузим
    var albums by mutableStateOf<List<DzAlbum>?>(null)
    var feats by mutableStateOf<List<DzTrack>>(emptyList())
    var discoFailed by mutableStateOf(false)
    var filter by mutableIntStateOf(0) // 0 — все, 1..4 — вид релиза (LP/EP/сингл/сборник), 5 — фиты
    var openAlbum by mutableStateOf<Long?>(null)
    val albumTracks = mutableStateMapOf<Long, List<DzTrack>>() // нет записи — грузим
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 6.dp),
        color = Neu.textFaint,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

@Composable
private fun DiscoverNote(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun DiscoverScreen(
    c: PlayerController,
    startName: String,
    onClose: () -> Unit,
    onOpenLibrary: (Detail) -> Unit
) {
    val stack = remember { mutableStateListOf<DzPage>() }
    var startState by remember { mutableIntStateOf(0) } // 0 — ищем, 1 — не нашли, 2 — нет связи, 3 — готово
    var retry by remember { mutableIntStateOf(0) }

    val lib = remember(c.tracks) { libraryIndex(c.tracks) }
    val owned = remember(c.tracks) { libraryTitles(c.tracks) }
    val ownedAlbums = remember(c.tracks) { libraryAlbums(c.tracks) }

    LaunchedEffect(startName) {
        startState = 0
        try {
            val a = Deezer.findArtist(startName)
            if (a == null) {
                startState = 1
            } else {
                stack.clear()
                stack.add(DzPage(a))
                startState = 3
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            startState = 2
        }
    }

    val page = stack.lastOrNull()

    // при переходе на другого артиста отрывок выключаем (и возвращаем музыку, если она играла)
    LaunchedEffect(page) { c.stopPreview(true) }

    LaunchedEffect(page, retry) {
        val p = page ?: return@LaunchedEffect
        if (p.related != null && p.top != null && p.albums != null) return@LaunchedEffect
        p.failed = false
        try {
            if (p.top == null) p.top = Deezer.top(p.artist.id)
            if (p.related == null) p.related = Deezer.related(p.artist.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            p.failed = true
        }
        // дискография грузится отдельно: если она не пришла, популярные треки и похожие артисты всё равно показываются
        if (p.albums == null) {
            try {
                p.albums = Deezer.albums(p.artist.id)
                p.feats = Deezer.features(p.artist.id)
                p.discoFailed = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                p.discoFailed = true
            }
        }
    }

    // раскрытый релиз: подгружаем его треки с отрывками
    val openId = page?.openAlbum
    LaunchedEffect(page, openId) {
        val p = page ?: return@LaunchedEffect
        val id = p.openAlbum ?: return@LaunchedEffect
        if (p.albumTracks.containsKey(id)) return@LaunchedEffect
        val cover = p.albums?.firstOrNull { it.id == id }?.cover ?: ""
        try {
            p.albumTracks[id] = Deezer.albumTracks(id, cover)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            p.albumTracks[id] = emptyList()
        }
    }

    val back = {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else onClose()
    }
    BackHandler { back() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar("ЧТО ЕЩЁ ПОСЛУШАТЬ", { back() })

        when {
            startState == 0 -> DiscoverNote("Ищу «$startName»…")
            startState == 1 -> DiscoverNote("Не нашёл «$startName» на Deezer")
            startState == 2 -> DiscoverNote("Нет связи с Deezer.\nПроверь интернет.")
            page == null -> DiscoverNote("")
            else -> {
                val a = page.artist
                val inLib = lib[dzNorm(a.name)]
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                    // шапка: фото, имя, есть ли в библиотеке
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.size(116.dp).neuRaised(circle = true, depth = 8.dp)) {
                                RemoteImage(a.picture, Modifier.padding(6.dp).fillMaxSize().clip(CircleShape), disc = false)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                a.name,
                                Modifier.padding(horizontal = 32.dp),
                                color = Neu.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            if (inLib != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "В твоей библиотеке: " + tracksWord(inLib.count),
                                    color = Neu.textDim, fontSize = 12.sp
                                )
                                if (inLib.raw.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    Box(
                                        Modifier
                                            .neuRaised(corner = 18.dp, depth = 5.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { onOpenLibrary(ArtistDetail(inLib.raw)) }
                                            .padding(horizontal = 20.dp, vertical = 11.dp)
                                    ) {
                                        Text(
                                            "Открыть в библиотеке",
                                            color = Neu.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            ArtistBioCard(a.name, Modifier.padding(top = 8.dp))
                        }
                    }

                    if (page.failed) {
                        item {
                            Column(
                                Modifier.fillMaxWidth().padding(top = 32.dp, start = 40.dp, end = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "Не удалось загрузить.\nПроверь интернет.",
                                    color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(16.dp))
                                Box(
                                    Modifier
                                        .neuRaised(corner = 18.dp, depth = 5.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { retry++ }
                                        .padding(horizontal = 22.dp, vertical = 12.dp)
                                ) {
                                    Text("Повторить", color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        // популярные треки с отрывками
                        item { SectionLabel("ПОПУЛЯРНЫЕ ТРЕКИ · ОТРЫВКИ ПО 30 С") }
                        val top = page.top
                        if (top == null) {
                            item { SoftLine("Загрузка…") }
                        } else if (top.isEmpty()) {
                            item { SoftLine("Нет данных") }
                        } else {
                            items(top.size) { i ->
                                val tr = top[i]
                                val have = (dzNorm(a.name) + "|" + dzNorm(tr.title)) in owned
                                PreviewRow(
                                    tr = tr,
                                    have = have,
                                    active = tr.preview.isNotEmpty() && c.previewUrl == tr.preview,
                                    loading = c.previewLoading,
                                    onToggle = { if (tr.preview.isNotEmpty()) c.togglePreview(tr.preview) }
                                )
                            }
                        }

                        // дискография по годам: LP / EP / синглы / сборники / фиты, релиз раскрывается в список треков с отрывками
                        discography(page, a.name, owned, ownedAlbums, c) { retry++ }

                        // похожие артисты
                        item { SectionLabel("ПОХОЖИЕ АРТИСТЫ") }
                        val rel = page.related
                        if (rel == null) {
                            item { SoftLine("Загрузка…") }
                        } else if (rel.isEmpty()) {
                            item { SoftLine("Deezer не знает похожих") }
                        } else {
                            items(rel.size) { i ->
                                val r = rel[i]
                                RelatedRow(
                                    r = r,
                                    inLib = lib[dzNorm(r.name)],
                                    onClick = { stack.add(DzPage(r)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Блок «Дискография»: фильтр по виду релиза, релизы по годам, раскрытие релиза в список треков с отрывками. */
private fun LazyListScope.discography(
    page: DzPage,
    artistName: String,
    owned: Set<String>,
    ownedAlbums: Set<String>,
    c: PlayerController,
    onRetry: () -> Unit
) {
    item { SectionLabel("ДИСКОГРАФИЯ · ОТРЫВКИ ПО 30 С") }
    val albums = page.albums
    if (albums == null) {
        item {
            if (page.discoFailed) {
                Text(
                    "Не удалось загрузить дискографию. Нажми, чтобы повторить.",
                    Modifier.fillMaxWidth().clickable { page.discoFailed = false; onRetry() }.padding(horizontal = 28.dp, vertical = 10.dp),
                    color = Neu.textDim, fontSize = 13.sp
                )
            } else SoftLine("Загрузка…")
        }
        return
    }
    val feats = page.feats
    if (albums.isEmpty() && feats.isEmpty()) {
        item { SoftLine("Deezer не показал релизов") }
        return
    }

    val counts = IntArray(5)
    for (al in albums) counts[al.kind]++
    item {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip("Все " + albums.size, page.filter == 0) { page.filter = 0 }
            for (k in 1..4) if (counts[k] > 0) FilterChip(kindName(k) + " " + counts[k], page.filter == k) { page.filter = k }
            if (feats.isNotEmpty()) FilterChip("Фиты " + feats.size, page.filter == 5) { page.filter = 5 }
        }
    }

    if (page.filter == 5) {
        feats.forEach { tr ->
            item {
                val sub = tr.artist + if (tr.album.isNotEmpty()) " · " + tr.album else ""
                PreviewRow(
                    tr = tr.copy(album = sub),
                    have = (dzNorm(tr.artist) + "|" + dzNorm(tr.title)) in owned,
                    active = tr.preview.isNotEmpty() && c.previewUrl == tr.preview,
                    loading = c.previewLoading,
                    onToggle = { if (tr.preview.isNotEmpty()) c.togglePreview(tr.preview) }
                )
            }
        }
        item { SoftLine("Фиты взяты из популярных треков, не из всей истории: старые и редкие участия могут не попасть.") }
        return
    }

    val shown = if (page.filter == 0) albums else albums.filter { it.kind == page.filter }
    var lastYear = -1
    shown.forEach { al ->
        if (al.year != lastYear) {
            lastYear = al.year
            item {
                Text(
                    if (al.year == 0) "БЕЗ ДАТЫ" else al.year.toString(),
                    Modifier.padding(start = 28.dp, end = 28.dp, top = 14.dp, bottom = 2.dp),
                    color = Neu.textDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                )
            }
        }
        val open = page.openAlbum == al.id
        item {
            AlbumRow(
                al = al,
                have = (dzNorm(artistName) + "|" + dzBaseTitle(al.title)) in ownedAlbums,
                open = open,
                onClick = {
                    // пустой (неудавшийся) ответ не кэшируем: при следующем раскрытии загрузим заново
                    if (page.albumTracks[al.id]?.isEmpty() == true) page.albumTracks.remove(al.id)
                    page.openAlbum = if (open) null else al.id
                }
            )
        }
        if (open) {
            val tl = page.albumTracks[al.id]
            if (tl == null) {
                item { SoftLine("Загрузка…") }
            } else if (tl.isEmpty()) {
                item { SoftLine("Нет данных. Проверь интернет и раскрой релиз ещё раз.") }
            } else {
                tl.forEach { tr ->
                    item {
                        PreviewRow(
                            tr = tr,
                            have = (dzNorm(artistName) + "|" + dzNorm(tr.title)) in owned,
                            active = tr.preview.isNotEmpty() && c.previewUrl == tr.preview,
                            loading = c.previewLoading,
                            onToggle = { if (tr.preview.isNotEmpty()) c.togglePreview(tr.preview) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .then(if (on) Modifier.neuInset(16.dp) else Modifier.neuRaised(corner = 16.dp, depth = 4.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = if (on) Neu.text else Neu.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun AlbumRow(al: DzAlbum, have: Boolean, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp)
            .then(if (open) Modifier.neuInset(18.dp) else Modifier)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).neuRaised(corner = 14.dp, depth = 4.dp)) {
            RemoteImage(al.cover, Modifier.padding(3.dp).fillMaxSize().clip(RoundedCornerShape(11.dp)))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                al.title, color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                kindName(al.kind) + (if (al.year > 0) " · " + al.year else "") + (if (have) " · есть в библиотеке" else ""),
                color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null,
            tint = Neu.textDim, modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun SoftLine(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 10.dp),
        color = Neu.textFaint, fontSize = 13.sp
    )
}

@Composable
private fun PreviewRow(tr: DzTrack, have: Boolean, active: Boolean, loading: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp)
            .then(if (active) Modifier.neuInset(18.dp) else Modifier)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).neuRaised(corner = 14.dp, depth = 4.dp)) {
            RemoteImage(tr.cover, Modifier.padding(3.dp).fillMaxSize().clip(RoundedCornerShape(11.dp)))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                tr.title, color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                tr.album + if (have) (if (tr.album.isEmpty()) "" else " · ") + "есть у тебя" else "",
                color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (tr.preview.isNotEmpty()) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (active && loading) {
                    Text("…", color = Neu.textDim, fontSize = 18.sp)
                } else {
                    Icon(
                        if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null,
                        tint = if (active) Neu.text else Neu.textDim,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RelatedRow(r: DzArtist, inLib: LibArtist?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).neuRaised(circle = true, depth = 4.dp)) {
            RemoteImage(r.picture, Modifier.padding(3.dp).fillMaxSize().clip(CircleShape), disc = false)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                r.name, color = Neu.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                if (inLib != null) "в библиотеке · " + tracksWord(inLib.count) else "новый для тебя",
                color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (inLib != null) {
            Icon(Icons.Rounded.LibraryMusic, null, tint = Neu.textDim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
    }
}
