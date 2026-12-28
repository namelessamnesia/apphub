package app.nocturne.ui.ambience

import app.nocturne.books.InkIcon
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nocturne.ambience.Ambience
import app.nocturne.ambience.BgCatalog
import app.nocturne.ambience.BgItem
import app.nocturne.ambience.SynthKinds
import app.nocturne.ambience.Thumbs
import app.nocturne.ambience.UserMedia
import app.nocturne.data.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.roundToInt
import app.nocturne.ambience.BackgroundPack

/** Окно «Фон и звук» (открывается из плеера, кнопка ⋮). */
@Composable
fun AmbienceDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Фон и звук") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { AmbienceControls() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmbienceControls() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ver = UserMedia.version
    val bundled = remember { BgCatalog.bundled(ctx) }
    val mine = remember(ver) { BgCatalog.user(ctx) }
    val sounds = remember(ver) { UserMedia.list(ctx, UserMedia.Kind.Sound) }
    val isVideo = remember(AppState.bgId, ver) { BgCatalog.isVideo(ctx, AppState.bgId) }
    var deleting by remember { mutableStateOf<Pair<UserMedia.Kind, File>?>(null) }

    val pack=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null)scope.launch {
            AppState.importBusy="Добавляю фоны…"
            try {
                val imported=BackgroundPack.load(ctx,uri)
                AppState.bgId="user:"+imported.first().name
                AppState.saveSettings()
                Toast.makeText(ctx,"Фоны в коллекции · "+imported.size,Toast.LENGTH_LONG).show()
            } catch(e:kotlinx.coroutines.CancellationException){ throw e }
            catch(_:Exception) { Toast.makeText(ctx,"Проверьте ZIP с видео и свободное место",Toast.LENGTH_LONG).show() }
            finally { AppState.importBusy=null }
        }
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            AppState.importBusy = "Добавляю ролик…"
            val r = UserMedia.import(ctx, uri, UserMedia.Kind.Video)
            AppState.importBusy = null
            val f = r.file
            if (f != null) {
                AppState.bgId = "user:${f.name}"
                AppState.saveSettings()
                Toast.makeText(ctx, "Ролик добавлен и выбран фоном", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(ctx, r.error ?: "Не удалось добавить", Toast.LENGTH_LONG).show()
        }
    }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            AppState.importBusy = "Добавляю звук…"
            val r = UserMedia.import(ctx, uri, UserMedia.Kind.Sound)
            AppState.importBusy = null
            val f = r.file
            if (f != null) {
                AppState.sfxId = "user:${f.name}"
                AppState.saveSettings()
                Toast.makeText(ctx, "Звук добавлен и включён", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(ctx, r.error ?: "Не удалось добавить", Toast.LENGTH_LONG).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Фон плеера", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                BgTile("Градиент", !isVideo, null) { AppState.bgId = BgCatalog.GRADIENT; AppState.saveSettings() }
            }
            items(mine + bundled, key = { it.id }) { item ->
                BgTile(item.title, AppState.bgId == item.id, rememberThumb(item)) { AppState.bgId = item.id; AppState.saveSettings() }
            }
        }

        OutlinedButton(onClick={pack.launch(arrayOf("*/*"))},modifier=Modifier.fillMaxWidth()) {
            Text("Добавить фоны из ZIP")
        }
        if (isVideo) {
            val id=AppState.bgId
            val current=Ambience.speed(id)
            fun set(value:Int)=Ambience.setSpeed(id,value.coerceIn(5,800))
            Text("Скорость видео · "+String.format(java.util.Locale("ru"),"%.2f×",current/100f),
                style=MaterialTheme.typography.titleMedium)
            Slider(value=ln(current.toFloat()),onValueChange={set(exp(it).roundToInt())},
                valueRange=ln(5f)..ln(800f),colors=sliderColors())
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(onClick={set(current-1)},enabled=current>5){Text("−0,01")}
                TextButton(onClick={set(100)}){Text("1×")}
                TextButton(onClick={set(current+1)},enabled=current<800){Text("+0,01")}
            }
            Text("0,05× – 8× · для этого фона. Звук ролика всегда 1×.",style=MaterialTheme.typography.bodySmall)
            Text("Затемнение: ${AppState.bgDim}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = AppState.bgDim.toFloat(), onValueChange = { AppState.bgDim = it.toInt() },
                onValueChangeFinished = { AppState.saveSettings() }, valueRange = 0f..100f, colors = sliderColors(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Звук ролика", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (Ambience.videoHasAudio) "Собственный звук ролика, слышен пока играет книга" else "В этом ролике нет звука",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = AppState.bgVideoSound, onCheckedChange = { AppState.bgVideoSound = it; AppState.saveSettings() })
            }
            if (AppState.bgVideoSound) {
                Text("Громкость ролика: ${AppState.bgVideoVol}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = AppState.bgVideoVol.toFloat(), onValueChange = { AppState.bgVideoVol = it.toInt() },
                    onValueChangeFinished = { AppState.saveSettings() }, valueRange = 0f..100f, colors = sliderColors(),
                )
            }
        }

        Text("Звук-имитация", style = MaterialTheme.typography.titleMedium)
        val main = buildList {
            add("off" to "Выкл")
            add("auto" to "Как у фона")
            addAll(SynthKinds.sounds)
            sounds.forEach { add("user:${it.name}" to UserMedia.title(it)) }
        }
        val pick = { id: String -> AppState.sfxId = id; AppState.saveSettings() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            main.forEach { (id, label) -> Chip(label, AppState.sfxId == id) { pick(id) } }
        }
        Text("Шумы", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SynthKinds.noises.forEach { (id, label) -> Chip(label, AppState.sfxId == id) { pick(id) } }
        }
        Text("Частоты (бинауральные ритмы работают только в наушниках)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SynthKinds.tones.forEach { (id, label) -> Chip(label, AppState.sfxId == id) { pick(id) } }
        }
        if (AppState.sfxId != "off") {
            Text("Громкость имитации: ${AppState.sfxVol}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = AppState.sfxVol.toFloat(), onValueChange = { AppState.sfxVol = it.toInt() },
                onValueChangeFinished = { AppState.saveSettings() }, valueRange = 0f..100f, colors = sliderColors(),
            )
        }
        Text("Таймер звуков", style = MaterialTheme.typography.titleMedium)
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Ambience.timerEndsAt) {
            while (Ambience.timerEndsAt > 0L) { now = System.currentTimeMillis(); delay(15_000) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 15, 30, 60, 90, 120).forEach { m ->
                Chip(if (m == 0) "Без таймера" else "$m мин", Ambience.timerMinutes == m && !Ambience.silenced) { Ambience.setTimer(m) }
            }
        }
        val leftMin = ((Ambience.timerEndsAt - now) / 60_000L + 1).coerceAtLeast(1)
        Text(
            when {
                Ambience.silenced -> "Звуки выключены по таймеру. Вернутся при следующем запуске книги или если выбрать таймер заново."
                Ambience.timerEndsAt > 0L -> "Звуки плавно затихнут примерно через $leftMin мин. Книга продолжит играть."
                else -> "Таймер выключает только фоновые звуки и звук ролика, а не книгу."
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Звуки слышны, пока играет книга, и не прерывают её. Если у ролика есть свой звук, имитацию лучше выключить " +
                "или сделать тише, иначе треск будет двойным. «Как у фона» подбирает звук под встроенный ролик.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickVideo.launch(arrayOf("video/*")) }) { Text("Свой ролик") }
            OutlinedButton(onClick = { pickSound.launch(arrayOf("audio/*")) }) { Text("Свой звук") }
        }

        if (mine.isNotEmpty() || sounds.isNotEmpty()) {
            Text("Мои файлы", style = MaterialTheme.typography.titleMedium)
            mine.forEach { item ->
                val f = UserMedia.file(ctx, UserMedia.Kind.Video, item.id.removePrefix("user:"))
                FileRow(item.title, f, "ролик") { if (f != null) deleting = UserMedia.Kind.Video to f }
            }
            sounds.forEach { f -> FileRow(UserMedia.title(f), f, "звук") { deleting = UserMedia.Kind.Sound to f } }
            Text(
                "Свои файлы входят в резервную копию (можно отключить в настройках копии).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    deleting?.let { (kind, f) ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить файл?") },
            text = { Text("«${UserMedia.title(f)}» будет удалён из приложения. Если он есть в резервной копии, его можно вернуть оттуда.") },
            confirmButton = {
                TextButton(onClick = {
                    if (kind == UserMedia.Kind.Video && AppState.bgId == "user:${f.name}") AppState.bgId = BgCatalog.GRADIENT
                    if (kind == UserMedia.Kind.Sound && AppState.sfxId == "user:${f.name}") AppState.sfxId = "off"
                    AppState.saveSettings()
                    UserMedia.delete(ctx, kind, f.name)
                    deleting = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun rememberThumb(item: BgItem): ImageBitmap? {
    val ctx = LocalContext.current
    var bmp by remember(item.id) { mutableStateOf(Thumbs.get(item.id)) }
    LaunchedEffect(item.id) {
        if (bmp == null) bmp = withContext(Dispatchers.IO) { Thumbs.load(ctx, item) }
    }
    return bmp
}

@Composable
private fun BgTile(title: String, selected: Boolean, thumb: ImageBitmap?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(86.dp).clip(shape).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(86.dp, 120.dp).clip(shape)
                .background(
                    if (thumb == null && title == "Градиент") Brush.verticalGradient(listOf(Color(0xFF1F3A2E), Color(0xFF111214)))
                    else Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant))
                )
                .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) Image(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else if (title != "Градиент") InkIcon(Icons.Outlined.Movie, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            title, maxLines = 2, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun FileRow(title: String, file: File?, kind: String, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            val mb = (file?.length() ?: 0L) / 1024.0 / 1024.0
            Text("$kind · ${"%.1f".format(mb)} МБ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onDelete) { InkIcon(Icons.Outlined.Delete, "Удалить") }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primary,
    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
)
