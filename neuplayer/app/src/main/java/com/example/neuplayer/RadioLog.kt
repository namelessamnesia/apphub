package com.example.neuplayer
import androidx.compose.material.icons.rounded.*

import android.content.ClipData
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class RadioHit(val song: String, val station: String, val at: Long)

/** Что звучало по радио: последние 300 песен, новые сверху. */
object RadioLog {
    var hits by mutableStateOf<List<RadioHit>>(emptyList())
        private set
    private var loaded = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("radio_log", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        hits = runCatching {
            val arr = JSONArray(prefs(ctx).getString("h", "[]"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                RadioHit(o.getString("s"), o.getString("st"), o.getLong("at"))
            }
        }.getOrDefault(emptyList())
    }

    fun add(ctx: Context, song: String, station: String) {
        load(ctx)
        // поток часто присылает одно и то же название повторно
        if (hits.take(3).any { it.song.equals(song, ignoreCase = true) }) return
        hits = (listOf(RadioHit(song, station, System.currentTimeMillis())) + hits).take(300)
        val arr = JSONArray()
        hits.forEach { arr.put(JSONObject().put("s", it.song).put("st", it.station).put("at", it.at)) }
        prefs(ctx).edit().putString("h", arr.toString()).apply()
    }
}

@Composable
fun RadioHistoryList(query: String) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { RadioLog.load(ctx) }
    val fmt = remember { SimpleDateFormat("d MMMM, HH:mm", Locale("ru")) }
    val shown = RadioLog.hits.filter { it.song.contains(query.trim(), ignoreCase = true) }
    if (shown.isEmpty()) {
        Text(
            "Здесь появятся песни, которые звучали по радио.",
            Modifier.fillMaxWidth().padding(32.dp),
            color = Neu.textFaint, fontSize = 13.sp, textAlign = TextAlign.Center
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(shown) { h ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clip.setPrimaryClip(ClipData.newPlainText("song", h.song))
                        Toast.makeText(ctx, "Название скопировано", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Text(h.song, color = Neu.text, fontSize = 14.sp, maxLines = 2)
                Text("${h.station} · ${fmt.format(Date(h.at))}", color = Neu.textDim, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
