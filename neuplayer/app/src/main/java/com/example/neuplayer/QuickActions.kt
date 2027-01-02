package com.example.neuplayer

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

private val actions = mapOf("moments" to "Моменты","tape" to "Кассета","history" to "Дневник","wave" to "Волна",
    "3" to "Фильтры","4" to "Радио","7" to "Онлайн","9" to "Импорт",
    "themes" to "Темы","sound" to "Звук","favorites" to "Любимое","later" to "С радио","backup" to "Перенос")

@Composable
internal fun QuickActions(c: PlayerController,edit: Boolean = false) {
    val x = c.tools
    val slots = x.str("quick","tape,history,wave").split(',').filter { it in actions }.distinct().take(3)
    if (edit) NeuSheet({ x.page = "collection" },"Действия на главной") {
        ChipGroup("ДО ТРЁХ КНОПОК", actions.toList(),{ it in slots }) {
            val next = if (it in slots) slots-it else slots+it
            if (next.size > 3) x.notice("Сними одну из трёх отметок")
            else x.put("quick",next.joinToString(",").ifBlank { "-" })
        }
        SheetItem(Icons.Rounded.Refresh,"Вернуть исходные") { x.put("quick","") }
    } else if (slots.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        slots.forEach { k ->
            val icon = when (k) {
                "4","later" -> Icons.Rounded.Radio
                "tape" -> Icons.Rounded.PlayArrow
                "history" -> Icons.Rounded.History
                "favorites" -> Icons.Rounded.Favorite
                "themes" -> Icons.Rounded.Palette
                else -> Icons.Rounded.Tune
            }
            NeuChip(icon,actions.getValue(k),Modifier.weight(1f)) {
                if (k.toIntOrNull() != null) x.shortcut = k.toInt() else x.page = k
            }
        }
    }
}

@Composable
internal fun LaterSheet(x: LibraryTools) {
    val songs = x.array("later").strings()
    var limit by remember { mutableIntStateOf(30) }
    NeuSheet({ x.page = "collection" },"С радио") {
        if (songs.isEmpty()) SheetSection("Радио → История → песня → Послушать позже")
        for (song in songs.take(limit)) {
            SheetItem(Icons.Rounded.Search,song,"Найти онлайн") { x.webSearch = song; x.page = "" }
            SheetItem(Icons.Rounded.LibraryMusic,"В библиотеке") { x.localSearch = song; x.page = "" }
            SheetItem(Icons.Rounded.Close,"Убрать") { x.put("later",JSONArray(songs-song).toString()) }
        }
        if (songs.size > limit) SheetItem(Icons.Rounded.Add,"Ещё") { limit += 30 }
    }
}
