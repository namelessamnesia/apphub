package com.example.neuplayer

import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun artistKindLabel(key: String): String = when (key) {
    "male" -> "Исполнитель"
    "female" -> "Исполнительница"
    "group" -> "Группа"
    else -> "Другое"
}

@Composable
fun NeuField(value: String, hint: String, onChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .neuInset(23.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(hint, color = Neu.textFaint, fontSize = 14.sp, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
            cursorBrush = SolidColor(Neu.text),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ArtistEditDialog(
    name: String,
    cur: ArtistMeta?,
    onDismiss: () -> Unit,
    onSave: (kind: String, country: String, genre: String) -> Unit
) {
    var kind by remember { mutableStateOf(cur?.kind ?: "") }
    var country by remember { mutableStateOf(countryName(cur?.country ?: "")) }
    var genre by remember { mutableStateOf(cur?.tags?.firstOrNull() ?: "") }
    NeuDialog(onDismiss) {
        Text(name, color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        Text("Тип исполнителя · не определяет вокал трека", color = Neu.textFaint, fontSize = 12.sp)
        LazyRow(
            contentPadding = PaddingValues(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(listOf("female", "male", "group", "other"), key = { it }) { k ->
                NeuChip(artistKindLabel(k), kind == k) { kind = if (kind == k) "" else k }
            }
        }
        Spacer(Modifier.height(4.dp))
        NeuField(country, "Страна (Германия или DE)") { country = it }
        Spacer(Modifier.height(10.dp))
        NeuField(genre, "Жанр (например, техно)") { genre = it }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Отмена", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .neuRaised(corner = 16.dp, depth = 5.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSave(kind, country, genre) }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text("Сохранить", color = Neu.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ArtistFixScreen(c: PlayerController, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var onlyMissing by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val counts = remember(c.tracks) {
        c.tracks.filter { !it.isBook }.map { artistOf(it) }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
    }
    val rows = counts.entries
        .filter { !onlyMissing || c.artistMeta[it.key.lowercase()]?.found != true }
        .filter { query.isBlank() || it.key.contains(query.trim(), ignoreCase = true) }
        .sortedByDescending { it.value }
    val known = counts.keys.count { c.artistMeta[it.lowercase()]?.found == true }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopBar(
            "ИСПОЛНИТЕЛИ",
            onClose,
            menu = {
                Text(
                    "Повторить поиск",
                    Modifier
                        .padding(end = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { c.retryMissing() }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    color = Neu.textDim,
                    fontSize = 13.sp
                )
            }
        )
        Text(
            "Данные есть по $known из ${counts.size}" +
                if (c.artistLookup && c.enrichActive)
                    ". Идёт загрузка: ${c.enrichDone} из ${c.enrichTotal}"
                else if (c.enrichError.isNotEmpty()) ". Загрузка остановлена: ${c.enrichError}"
                else "",
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            color = Neu.textFaint,
            fontSize = 12.sp
        )
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeuChip("Без данных", onlyMissing) { onlyMissing = true }
            NeuChip("Все", !onlyMissing) { onlyMissing = false }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            NeuField(query, "Найти исполнителя (например, Daft Punk)") { query = it }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(rows, key = { it.key }) { e ->
                val m = c.artistMeta[e.key.lowercase()]
                val status = if (m == null || !m.found) "нет данных" else
                    listOf(
                        if (m.kind.isEmpty()) "" else artistKindLabel(m.kind),
                        countryName(m.country),
                        m.tags.firstOrNull() ?: ""
                    ).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "данные неполные" }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { editing = e.key }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Text(e.key, color = Neu.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        tracksWord(e.value) + " · " + status,
                        color = Neu.textDim,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    editing?.let { n ->
        ArtistEditDialog(n, c.artistMeta[n.lowercase()], { editing = null }) { kind, country, genre ->
            val code = countryCode(country)
            if (country.isNotBlank() && code.isEmpty()) {
                Toast.makeText(ctx, "Страна не распознана, оставлена пустой", Toast.LENGTH_SHORT).show()
            }
            c.saveArtistManual(n, kind, code, genre)
            editing = null
        }
    }
}
