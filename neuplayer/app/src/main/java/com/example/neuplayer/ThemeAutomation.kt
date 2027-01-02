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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalTime
import kotlin.math.*

private fun artTint(bitmap: android.graphics.Bitmap): Colorway? {
    val img = if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE)
        bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888,false) ?: return null else bitmap
    val groups = FloatArray(24)
    val hsv = FloatArray(3)
    for (x in 0 until img.width step max(1,img.width/40)) {
        for (y in 0 until img.height step max(1,img.height/40)) {
            val p = img.getPixel(x,y)
            if (android.graphics.Color.alpha(p) < 128) continue
            android.graphics.Color.colorToHSV(p,hsv)
            groups[(hsv[0]/15).toInt().coerceIn(0,23)] += hsv[1]*hsv[2]
        }
    }
    val i = groups.indices.maxBy { groups[it] }
    val angle = 15f*i + 7f
    fun tint(bright: Float, sat: Float, shift: Float = 0f) = Color(android.graphics.Color.HSVToColor(
        floatArrayOf((angle+shift+360)%360,if (groups[i] < 2) 0f else sat,bright)))
    val bright = tint(1f,0.42f)
    val alt = tint(0.94f,0.55f,42f)
    return Colorways.classic.copy(key="cover",label="Палитра обложки",fx="",light=false,
        bg=tint(.12f,.4f),surface=tint(.17f,.38f),inset=tint(.08f,.3f),knob=tint(.21f,.4f),
        accent=bright,accent2=alt,text=Color.White,textDim=tint(.85f,.1f),textFaint=tint(.72f,.13f),
        line=tint(.43f,.28f),lineSoft=tint(.25f,.28f),lineStrong=tint(.68f,.3f),
        ink=bright,echo=listOf(bright,alt,tint(.65f,.4f),tint(.46f,.4f)),track=tint(.29f,.42f),
        stripe=Colorways.classic.stripe.mapIndexed { n,_ -> tint(.92f,.5f,n*14f) })
}

internal class ThemeAutomation(private val c: PlayerController) {
    private val job = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var cover: Job? = null
    private var applied: Colorway? = null
    private var time = -1
    fun tick() {
        val h = LocalTime.now().hour
        if (time != h) { time = h; update() }
    }
    fun update() {
        cover?.cancel()
        val ctx = c.libraryContext
        val t = c.current
        val rules = c.tools.obj("themes")
        val src = c.source as? PlaylistDetail
        val genre = t?.let { genresOf(it,c.artistMeta,c.albumMeta) }.orEmpty()
        if (ArtistThemes.activeKey != null) { applied = null; return }
        if (applied != null && Look.colors == applied) Look.restoreSaved(ctx)
        applied = null
        if (t == null && c.web == null && c.radio == null) return
        val h = LocalTime.now().hour
        val candidates = buildList {
            if (src != null) add("pl|" + src.id)
            for (g in genre) add("genre|$g")
            add(if (h in 7..21) "day" else "night")
        }
        fun apply(theme: Colorway) {
            Look.applyTemporary(ctx,theme)
            applied = Look.colors
        }
        val theme = candidates.firstNotNullOfOrNull { key -> ThemeStore.find(ctx,rules.optString(key).takeIf { it.isNotBlank() }) }
        if (theme != null) apply(theme)
        else if (rules.optBoolean("art") && t != null) cover = job.launch {
            val before = Look.colors
            val bitmap = loadArt(ctx,t) ?: return@launch
            val colors = withContext(Dispatchers.Default) { runCatching { artTint(bitmap) }.getOrNull() }
            if (colors != null && c.currentId == t.id && ArtistThemes.activeKey == null && Look.colors == before) apply(colors)
        }
    }
    fun stop() {
        cover?.cancel()
        if (applied == Look.colors) Look.restoreSaved(c.libraryContext)
        applied = null
    }
}

@Composable
internal fun ThemeAutomationSheet(c: PlayerController) {
    val x = c.tools
    val ctx = c.libraryContext
    val scope = rememberCoroutineScope()
    val rules = x.obj("themes")
    val active = Look.colors
    val current = c.current
    val favorites = rules.array("fav").strings()
    val keys = rules.keys().asSequence().filter { it.startsWith("pl|") || it.startsWith("genre|") || it == "day" || it == "night" }.toList()
    val close = { x.page = "" }
    fun save(refresh: Boolean = true) {
        x.put("themes",rules.toString())
        if (refresh) c.automation.update()
    }
    fun choose(theme: Colorway) {
        c.automation.stop()
        Look.chooseColors(ctx,theme)
    }
    val out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = ThemeStore.toJson(active,ThemeStore.currentLook())
            val result = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(text) } }
            }
            x.notice(if (result.isSuccess) "Тема сохранена" else "Ошибка записи")
        }
    }
    val input = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    checkNotNull(ctx.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val sb = StringBuilder()
                        val b = CharArray(2048)
                        while (true) {
                            val n = reader.read(b)
                            if (n < 0) break
                            require(sb.length + n <= 256 * 1024)
                            sb.append(b,0,n)
                        }
                        sb.toString()
                    }
                }
                choose(ThemeStore.importText(ctx,text))
            } catch (_: Exception) { x.notice("Нужен файл .neutheme до 256 КБ") }
        }
    }
    NeuSheet(close,"Мои темы") {
        SheetItem(Icons.Rounded.Palette,active.label,"Открыть оформление") { close(); Look.sheetOpen = true }
        val fav = active.key in favorites
        SheetItem(Icons.Rounded.Favorite,if (fav) "Убрать из любимых" else "Добавить в любимые") {
            val key = if (active.key == "cover") ThemeStore.save(ctx,active.copy(key=ThemeStore.newId()),ThemeStore.currentLook()).key else active.key
            rules.put("fav",JSONArray(if (fav) favorites-key else (favorites+key).distinct()))
            save(false)
        }
        val items = favorites.mapNotNull { ThemeStore.find(ctx,it) }
        if (items.isNotEmpty()) ChipGroup("ЛЮБИМЫЕ",items.map { it.key to it.label },{ it == active.key }) { k ->
            items.firstOrNull { it.key == k }?.let { choose(it) }
        }
        SheetItem(Icons.Rounded.Shuffle,"Случайная тема",if (items.isEmpty()) "Из всех тем" else "Из любимых") {
            val pool = items.ifEmpty { ThemeStore.every() }
            choose(pool.filter { it.key != active.key }.ifEmpty { pool }.random())
        }
        val art = rules.optBoolean("art")
        SheetToggle("Палитра обложки","Приоритет у артиста, плейлиста, жанра, времени, затем обложки",art) {
            rules.put("art",!art)
            save()
        }
        fun bind(key: String) {
            val id = if (active.key == "cover") ThemeStore.save(ctx,active.copy(key=ThemeStore.newId()),ThemeStore.currentLook()).key else active.key
            rules.put(key,id)
            save()
        }
        SheetSection("Назначить текущую тему")
        val src = c.source as? PlaylistDetail
        if (src != null) SheetItem(Icons.Rounded.QueueMusic,"Текущий плейлист") { bind("pl|" + src.id) }
        if (current != null) genresOf(current,c.artistMeta,c.albumMeta).take(4).forEach { g ->
            SheetItem(Icons.Rounded.MusicNote,"Жанр · $g") { bind("genre|$g") }
        }
        SheetItem(Icons.Rounded.Schedule,"День · 07–22") { bind("day") }
        SheetItem(Icons.Rounded.Schedule,"Ночь · 22–07") { bind("night") }
        keys.forEach { k ->
            val title = when {
                k.startsWith("pl|") -> c.playlists.find { it.id == k.substringAfter('|').toLongOrNull() }?.name ?: "Плейлист удалён"
                k.startsWith("genre|") -> k.substringAfter('|')
                k == "day" -> "День"
                else -> "Ночь"
            }
            SheetItem(Icons.Rounded.Close,"Отвязать · $title",ThemeStore.find(ctx,rules.optString(k))?.label) { rules.remove(k); save() }
        }
        SheetItem(Icons.Rounded.Save,"Экспорт .neutheme") { out.launch("NeuPlayer.neutheme") }
        SheetItem(Icons.Rounded.FolderOpen,"Импорт .neutheme") { input.launch(arrayOf("*/*")) }
    }
}

@Composable
internal fun FullWave(c: PlayerController) {
    val t = c.current
    val close = { c.tools.page = "" }
    val samples by produceState<FloatArray?>(null,t?.id) {
        value = null
        if (t != null) value = WaveData.get(c.libraryContext,t)
    }
    val colors = Look.colors
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        Column(Modifier.fillMaxSize().background(colors.bg).systemBarsPadding().padding(20.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            TopBar("ВОЛНА",close)
            Text(t?.title ?: "Выбери песню на устройстве",color=colors.text,fontSize=20.sp,maxLines=2)
            Text(t?.artist.orEmpty(),color=colors.textDim,fontSize=14.sp,maxLines=1)
            val data = samples
            if (data == null) {
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                    if (t != null) ArtImage(t,Modifier.size(200.dp))
                }
            } else {
                val fraction = (c.positionMs.toFloat() / c.durationMs.coerceAtLeast(1)).coerceIn(0f,1f)
                val playhead by androidx.compose.animation.core.animateFloatAsState(fraction,
                    animationSpec=androidx.compose.animation.core.tween(if (c.isPlaying) 210 else 0),label="playhead")
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    val n = 120
                    val radius = size.minDimension * 0.25f
                    val cursor = (data.lastIndex * playhead).toInt()
                    for (i in 0 until n) {
                        val rad = (2 * PI * i / n - PI/2)
                        val dir = Offset(cos(rad).toFloat(),sin(rad).toFloat())
                        val peak = data.getOrNull(cursor+i-n/2)?.coerceIn(0f,1f) ?: 0f
                        val color = if (i <= n/2) colors.accent else colors.accent2
                        drawLine(color,center+dir*(radius*(1f-peak*0.28f)),center+dir*(radius*(1.04f+peak*0.82f)),
                            size.minDimension/145,StrokeCap.Round)
                    }
                    drawCircle(colors.lineSoft,radius*.61f)
                    drawCircle(colors.bg,radius*.14f)
                    drawArc(colors.ink,-90f,360*playhead,false,topLeft=center-Offset(radius,radius)*.64f,
                        size=androidx.compose.ui.geometry.Size(radius*1.28f,radius*1.28f),
                        style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
            }
            if (t != null) Text(fmt(c.positionMs) + " / " + fmt(c.durationMs),color=colors.textDim,fontSize=13.sp)
            ControlsRow(c)
        }
    }
}
