package com.example.neuplayer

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Radio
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.InetAddress

// ───────────────────────── модели ─────────────────────────

data class Station(
    val id: String,
    val name: String,
    val url: String,
    val tags: String,
    val country: String,
    val codec: String,
    val bitrate: Int,
    val favicon: String
) {
    /** Короткая строка о станции: теги · страна · битрейт. */
    val info: String
        get() = listOf(
            tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(", "),
            country,
            if (bitrate > 0) "$bitrate kbps" else ""
        ).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** Что сейчас играет в радио: станция и (если поток присылает) название песни. */
data class RadioNow(
    val stationId: String,
    val station: String,
    val info: String,
    val song: String?,
    val artUrl: String
)

// ───────────────────────── radio-browser.info (бесплатно, без ключей) ─────────────────────────

object RadioApi {
    private val fallback = listOf("de1", "de2", "nl1", "at1", "fi1").map { "https://$it.api.radio-browser.info" }

    @Volatile private var servers: List<String>? = null
    @Volatile private var good: String? = null

    /** Список зеркал: сначала найденные через DNS (так рекомендует сервис), потом запасные. */
    private fun serverList(): List<String> {
        servers?.let { return it }
        val found = try {
            InetAddress.getAllByName("all.api.radio-browser.info")
                .map { it.canonicalHostName }
                .filter { it.endsWith(".radio-browser.info") }
                .distinct()
                .shuffled()
                .map { "https://$it" }
        } catch (_: Exception) {
            emptyList()
        }
        val all = (found + fallback).distinct()
        servers = all
        return all
    }

    private fun get(path: String): String {
        val order = listOfNotNull(good) + serverList().filter { it != good }
        var last: Exception? = null
        for (base in order.take(3)) {
            try {
                val body = Online.httpGet(base + path) ?: continue
                good = base
                return body
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("radio-browser: нет доступных серверов")
    }

    private fun parse(body: String): List<Station> {
        val arr = JSONArray(body)
        val out = ArrayList<Station>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val url = o.jstr("url_resolved").ifBlank { o.jstr("url") }
            val name = o.jstr("name").trim()
            val id = o.jstr("stationuuid")
            if (url.isBlank() || name.isBlank() || id.isBlank() || !url.startsWith("http")) continue
            // в базе много дублей одной станции — оставляем самую популярную (они идут первыми)
            if (!seen.add(name.lowercase())) continue
            out.add(
                Station(
                    id, name, url,
                    o.jstr("tags"), o.jstr("country"), o.jstr("codec"),
                    o.optInt("bitrate", 0), o.jstr("favicon")
                )
            )
        }
        return out
    }

    /** Поиск станций: по названию и/или по тегу (жанру). Пустые параметры — просто популярные. */
    suspend fun search(name: String, tag: String): List<Station> = withContext(Dispatchers.IO) {
        val q = StringBuilder("/json/stations/search?limit=80&hidebroken=true&order=clickcount&reverse=true")
        if (name.isNotBlank()) q.append("&name=").append(urlEnc(name.trim()))
        if (tag.isNotBlank()) q.append("&tag=").append(urlEnc(tag)).append("&tagExact=true")
        parse(get(q.toString()))
    }

    /** Сообщить сервису о прослушивании (так он считает популярность станций). Ошибки не важны. */
    fun registerClick(id: String) {
        try {
            get("/json/url/$id")
        } catch (_: Exception) {
        }
    }
}

// ───────────────────────── экран «Радио» ─────────────────────────

private val radioChips = listOf(
    "Избранные" to "fav",
    "Популярные" to "",
    "techno" to "techno",
    "electronic" to "electronic",
    "house" to "house",
    "ambient" to "ambient",
    "dub" to "dub",
    "jazz" to "jazz",
    "funk" to "funk",
    "soul" to "soul",
    "hip hop" to "hip hop",
    "rock" to "rock",
    "classical" to "classical",
    "lofi" to "lofi"
)

@Composable
private fun RadioChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .then(if (selected) Modifier.neuRaised(corner = 16.dp, depth = 3.dp) else Modifier.neuInset(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Neu.text else Neu.textFaint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun StationRow(s: Station, playing: Boolean, faved: Boolean, onClick: () -> Unit, onFav: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp)
            .then(if (playing) Modifier.neuInset(18.dp) else Modifier)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).neuRaised(corner = 16.dp, depth = 4.dp)) {
            RemoteImage(
                s.favicon,
                Modifier.padding(3.dp).fillMaxSize().clip(RoundedCornerShape(13.dp)),
                Icons.Rounded.Radio,
                radioCover(s.name)
            )
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                s.name,
                color = Neu.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(s.info, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onFav) {
            HeartIcon(faved, 20.dp)
        }
    }
}

@Composable
fun RadioScreen(c: PlayerController, onClose: () -> Unit, onOpenPlayer: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") } // "" — популярные, "fav" — избранные, иначе тег
    var stations by remember { mutableStateOf<List<Station>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(query, key, retry) {
        if (key == "fav" || key == "hist") {
            loading = false
            return@LaunchedEffect
        }
        if (query.isNotEmpty()) delay(450)
        loading = true
        failed = false
        try {
            stations = RadioApi.search(query, key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
            stations = emptyList()
        }
        loading = false
    }

    val shown: List<Station> =
        if (key == "fav") c.radioFavs.filter { query.isEmpty() || it.name.contains(query.trim(), ignoreCase = true) }
        else stations
    val playingId = c.radio?.stationId

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar("РАДИО", onClose)
        SearchField(query, hint = "Название станции", autoFocus = false) { query = it }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { RadioChip("История", key == "hist") { key = "hist" } }
            items(radioChips) { chip ->
                RadioChip(chip.first, key == chip.second) { key = chip.second }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                key == "hist" -> RadioHistoryList(c,query)
                key != "fav" && loading && stations.isEmpty() ->
                    RadioNote("Загрузка…")
                key != "fav" && failed ->
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Не удалось загрузить станции.\nПроверь интернет.",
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
                shown.isEmpty() ->
                    RadioNote(
                        if (key == "fav") "Здесь будут сохранённые станции.\nНажми ♡ рядом со станцией."
                        else "Ничего не найдено"
                    )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(shown, key = { it.id }) { s ->
                        val playing = s.id == playingId
                        StationRow(
                            s = s,
                            playing = playing,
                            faved = c.radioFavs.any { it.id == s.id },
                            onClick = { if (playing) onOpenPlayer() else c.playRadio(s) },
                            onFav = { c.toggleRadioFav(s) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioNote(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Neu.textFaint, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}
