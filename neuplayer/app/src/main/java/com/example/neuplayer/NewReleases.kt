package com.example.neuplayer

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Release(val albumId: Long, val artist: String, val title: String, val cover: String, val date: String)

/** Релизы артистов из библиотеки за последние 90 дней (Deezer), кэш на 12 часов. */
object NewReleases {
    private const val TTL = 12 * 3_600_000L

    /**
     * Без повторов: один и тот же альбом у Deezer приходит у каждого из соавторов (разные «артисты», тот же albumId),
     * а albumId служит ключом в LazyRow, и два одинаковых ключа роняют приложение.
     */
    internal fun uniqueReleases(list: List<Release>): List<Release> =
        list.filter { it.albumId != 0L }.distinctBy { it.albumId }.distinctBy { it.artist + dzNorm(it.title) }

    private fun get(path: String): JSONArray? =
        Online.httpGetLenient("https://api.deezer.com$path")?.let { JSONObject(it).optJSONArray("data") }

    suspend fun load(ctx: Context, tracks: List<Track>): List<Release> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val f = File(ctx.filesDir, "releases.json")
        if (now - f.lastModified() < TTL) {
            val saved = runCatching {
                val arr = JSONArray(f.readText())
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Release(o.getLong("i"), o.getString("a"), o.getString("t"), o.getString("c"), o.getString("d"))
                }
            }.getOrNull()
            if (saved != null) return@withContext uniqueReleases(saved)
        }
        val artists = tracks.filter { !it.isBook && it.artist != "Неизвестный исполнитель" }
            .groupingBy { primaryArtist(it.artist) }.eachCount()
            .entries.sortedByDescending { it.value }.take(25).map { it.key }
        val since = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now - 90L * 86_400_000L))
        val out = ArrayList<Release>()
        var answered = false
        for (name in artists) {
            try {
                val a = Deezer.findArtist(name) ?: continue
                if (dzNorm(a.name) != dzNorm(name)) continue
                val arr = get("/artist/${a.id}/albums?limit=100") ?: continue
                answered = true
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val date = o.optString("release_date")
                    if (date >= since && o.optLong("id") != 0L) {
                        out.add(Release(o.optLong("id"), a.name, o.optString("title"), o.optString("cover_medium"), date))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // один артист не ответил: остальные всё равно проверяем
            }
            delay(200)
        }
        val list = uniqueReleases(out).sortedByDescending { it.date }.take(20)
        // без сети пустой результат не запоминаем
        if (answered) {
            val arr = JSONArray()
            list.forEach {
                arr.put(JSONObject().put("i", it.albumId).put("a", it.artist).put("t", it.title).put("c", it.cover).put("d", it.date))
            }
            runCatching { f.writeText(arr.toString()) }
        }
        list
    }

    /** Ссылки на отрывки у Deezer временные, поэтому берём свежую в момент нажатия. */
    suspend fun preview(albumId: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            get("/album/$albumId/tracks?limit=5")?.let { arr ->
                (0 until arr.length()).map { arr.getJSONObject(it).optString("preview") }.firstOrNull { it.isNotBlank() }
            }
        }.getOrNull()
    }
}

@Composable
fun NewReleasesShelf(c: PlayerController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf(0L) }
    val list by produceState(emptyList<Release>(), c.tracks) {
        // сбой загрузки (сеть, разбор ответа) не должен ронять главную: просто нет полки
        value = try {
            NewReleases.load(ctx, c.tracks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(
            "ВЫШЛО НОВОЕ",
            Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp),
            color = Neu.textDim, fontFamily = Look.display, fontSize = Look.size(11f, 9.5f),
            fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp
        )
        Text(
            "у твоих артистов · нажми, чтобы услышать отрывок",
            Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp),
            color = Neu.textFaint, fontSize = 11.sp
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(list, key = { it.albumId }) { r ->
                val active = playing == r.albumId && c.previewUrl != null
                Column(
                    Modifier.width(128.dp).clickable {
                        if (active) c.stopPreview(true)
                        else scope.launch {
                            val url = NewReleases.preview(r.albumId)
                            if (url == null) {
                                Toast.makeText(ctx, "Отрывок не загрузился", Toast.LENGTH_SHORT).show()
                            } else {
                                playing = r.albumId
                                if (c.previewUrl != url) c.togglePreview(url)
                            }
                        }
                    }
                ) {
                    Box(Modifier.size(128.dp).neuRaised(corner = 18.dp, depth = 5.dp), contentAlignment = Alignment.Center) {
                        RemoteImage(r.cover, Modifier.padding(4.dp).fillMaxSize().clip(RoundedCornerShape(14.dp)))
                        Icon(
                            if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null,
                            tint = Neu.text, modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        r.title, Modifier.padding(top = 6.dp), color = Neu.text, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${r.date.drop(8)}.${r.date.drop(5).take(2)} · ${r.artist}", color = Neu.textDim, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
