package com.example.neuplayer
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import android.graphics.Bitmap
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Paint as AndroidPaint
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ───────────────────────── неоморфизм ─────────────────────────

fun Modifier.neuRaised(
    corner: Dp = 24.dp,
    depth: Dp = 8.dp,
    circle: Boolean = false,
    fill: Color = Neu.surface
): Modifier = this.drawBehind {
    val r = if (circle) size.minDimension / 2f else corner.toPx()
    drawRoundRect(color = fill, cornerRadius = CornerRadius(r, r))
    drawRoundRect(
        color = Neu.line,
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.dp.toPx())
    )
}

fun Modifier.neuInset(corner: Dp = 20.dp, circle: Boolean = false): Modifier = this.drawBehind {
    val r = if (circle) size.minDimension / 2f else corner.toPx()
    drawRoundRect(color = Neu.inset, cornerRadius = CornerRadius(r, r))
    drawRoundRect(
        color = Neu.lineSoft,
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.dp.toPx())
    )
}

fun DrawScope.neuDot(center: Offset, radius: Float, depth: Float, fill: Color) {
    drawCircle(fill, radius, center)
    drawCircle(Neu.lineStrong, radius, center, style = Stroke(1.dp.toPx()))
}

fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

// ───────────────────────── обложки ─────────────────────────

internal var artRevision by mutableIntStateOf(0)
internal fun forgetArt(id: Long) { artCache.remove(id); artRevision++ }
private val artCache = LruCache<Long, Bitmap>(32)

internal suspend fun loadArt(ctx: android.content.Context, t: Track): Bitmap? {
    artCache.get(t.id)?.let { return it }
    val local = withContext(Dispatchers.IO) {
        customArt(ctx,t).takeIf { it.isFile }?.let { android.graphics.BitmapFactory.decodeFile(it.path) } ?:
        try { ctx.contentResolver.loadThumbnail(t.uri, Size(600, 600), null) } catch (e: Exception) { null }
    }
    return (local ?: if (Online.coversEnabled) Online.cover(ctx, t) else null)?.also { artCache.put(t.id, it) }
}

/** «FLAC · 912 кбит/с». Если система не знает битрейт, считает средний по размеру файла. */
private fun qualityOf(ctx: android.content.Context, t: Track): String {
    val bps = if (t.bitrate > 0) t.bitrate.toLong() else try {
        val size = ctx.contentResolver.openAssetFileDescriptor(t.uri, "r")?.use { it.length } ?: 0L
        if (t.durationMs > 0) size * 8000 / t.durationMs else 0L
    } catch (e: Exception) { 0L }
    val name = if (t.ext == "m4a" && bps > 500_000) "ALAC" else t.ext.uppercase()
    return listOf(name, if (bps > 0) "${(bps + 500) / 1000} кбит/с" else "").filter { it.isNotEmpty() }.joinToString(" · ")
}

@Composable
fun ArtImage(track: Track?, modifier: Modifier = Modifier, current: Boolean = false, disc: Boolean = Look.disc, spin: Boolean = false, tape: Shell? = null) {
    var checked by remember(track?.id) { mutableStateOf<Long?>(null) }
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(
        initialValue = track?.let { artCache.get(it.id) },
        track?.id, artRevision,
        Online.coversEnabled
    ) {
        val t = track
        if (t == null) {
            value = null
        } else {
            val cached = artCache.get(t.id)
            if (cached != null) {
                value = cached
            } else {
                val b = loadArt(ctx, t)
                value = b
                if (b == null) checked = t.id
            }
        }
    }
    val mono = Look.colors.fx == "chladni"
    RandomCover.theme = Look.colors.fx
    RandomCover.themeCovers = Look.themeCovers
    val gray = if (mono) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
        androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) else printFilter()
    val raw = bmp
    val look = Look.colors.fx
    val oneBit = look == "knight"
    val b = remember(raw, look) {
        if (raw == null) null else if (oneBit) dither1bit(raw) else if (look == "hermit") screenPrint(raw) else if (look.startsWith("gunslinger")) screenPrint(raw, gunInks) else raw
    }
    val res = if (b != null) 0 else when {
        !current || track == null -> RandomCover.of(track?.id ?: 0L)
        checked == track.id -> remember(track.id, Look.colors.fx, Look.themeCovers) { RandomCover.playing(track.id) }
        else -> RandomCover.peek(track.id)
    }
    val painter = if (b != null) androidx.compose.ui.graphics.painter.BitmapPainter(
        b.asImageBitmap(),
        filterQuality = if (oneBit) androidx.compose.ui.graphics.FilterQuality.None else androidx.compose.ui.graphics.FilterQuality.Low
    ) else painterResource(res)
    // картинки-заглушки «Сущности» и «Бестиария» показываются как есть: у первых они уже напечатаны в цветах темы, у вторых это сами плакаты
    val ownArt = Look.themeCovers && (look == ENT_PAPER || look == ENT_VHS || look == WILD || look in DOTS_FX)
    val filter = if (b != null) gray else if (ownArt) null else printFilter()
    if (tape != null) ShellCover(painter, b ?: resBitmap(res), tape, filter, modifier)
    else if (disc) DiscCover(painter, b ?: resBitmap(res), spin, filter, modifier)
    else if (current && Look.colors.fx == PORTAL) PortalCover(b ?: resBitmap(res), modifier)
    else if (current && Look.colors.fx == "stamp") StampCover(painter, filter, modifier)
    else Box(modifier) {
        Image(painter, null, colorFilter = filter, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

// ───────────────────────── общие элементы ─────────────────────────

@Composable
fun TopBar(
    title: String,
    onBack: () -> Unit,
    menu: (@Composable () -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            if (!pixelIcon(Icons.Rounded.ArrowBackIosNew, 20.dp)) Icon(Icons.Rounded.ArrowBackIosNew, null, tint = Neu.accent, modifier = Modifier.size(18.dp))
        }
        Text(
            title,
            Modifier
                .weight(1f)
                .then(
                    if (onTitleClick != null)
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onTitleClick).padding(vertical = 10.dp)
                    else Modifier
                ),
            color = Neu.textDim,
            fontFamily = Look.display,
            fontSize = Look.size(11f, 10f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (menu != null) menu() else Spacer(Modifier.size(48.dp))
    }
}

@Composable
fun NeuSlider(
    progress: Float,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Canvas(
        modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    change((o.x / size.width).coerceIn(0f, 1f))
                    done()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { done() },
                    onDragCancel = { done() }
                ) { ch, _ ->
                    ch.consume()
                    change((ch.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val cy = size.height / 2f
        val stroke = 3.dp.toPx()
        val r = 8.dp.toPx()
        val x = (r + (size.width - 2 * r) * progress.coerceIn(0f, 1f))
        drawLine(Neu.track, Offset(0f, cy), Offset(size.width, cy), stroke, StrokeCap.Round)
        drawLine(Neu.textDim, Offset(0f, cy), Offset(x, cy), stroke, StrokeCap.Round)
        neuDot(Offset(x, cy), r, 3.dp.toPx(), Neu.knob)
        drawCircle(Neu.track, r, Offset(x, cy), style = Stroke(1.dp.toPx()))
    }
}

// ───────────────────────── волна-перемотка ─────────────────────────

private const val WAVE_SLICES = 34

/** Запасная форма, пока настоящая не готова (или трек не декодируется): стабильная для каждого трека. */
private fun fallbackEnvelope(seed: Long, n: Int): FloatArray {
    val rnd = java.util.Random(seed * 7919L + 13L)
    val knots = FloatArray(n / 5 + 3) { 0.25f + 0.75f * rnd.nextFloat() }
    return FloatArray(n) { i ->
        val f = i / 5f
        val k = f.toInt().coerceIn(0, knots.size - 2)
        val t = f - k
        val s = t * t * (3f - 2f * t)
        knots[k] * (1f - s) + knots[k + 1] * s
    }
}

/** Пик громкости на отрезке [from, to) доли трека. */
internal fun peakOf(a: FloatArray, from: Float, to: Float): Float {
    val i0 = (from * a.size).toInt().coerceIn(0, a.size - 1)
    val i1 = (to * a.size).toInt().coerceIn(i0 + 1, a.size)
    var m = 0f
    for (i in i0 until i1) if (a[i] > m) m = a[i]
    return m
}

/** Позиция 0..1 по касанию: у «Колеса Z» и «Луча» под пальцем центр колеса или звезды, у остальных — вся ширина. */
private fun seekAt(x: Float, w: Float, h: Float, density: Float): Float = when (Look.wave) {
    WaveStyle.ZRING -> zRingSeek(x, w, h, density)
    WaveStyle.GESAMT -> gesamtSeek(x, w, h, density)
    WaveStyle.DREXCIYA -> drexciyaSeek(x, w, h, density)
    WaveStyle.PIXEL3D -> pixelSeek(x, w, h, density)
    WaveStyle.BEAM, WaveStyle.MIST, WaveStyle.SHEEN -> beamSeek(x, w, h, density)
    WaveStyle.MERCURY_BEADS -> mercurySeek(x, w, h)
    else -> (x / w).coerceIn(0f, 1f)
}

/**
 * Перемотка в виде «эха»: ряд размытых полукруглых срезов, высота каждого — настоящая громкость трека
 * в этом месте. Срезы возле текущей позиции пульсируют в такт музыке. Цвета: персиковая сердцевина,
 * бирюзовое и фиолетовое свечение. Пройденная часть яркая, остальная приглушена.
 */
@Composable
fun WaveSeek(
    progress: Float,
    amps: FloatArray?,
    seed: Long,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    dragging: Boolean,
    onMark: ((Float) -> Unit)? = null,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (Look.colors.fx.startsWith("silver")) { SilverSeek(progress, onChange, onDone, modifier); return }
    if (Look.wave == WaveStyle.ORB) { OrbSeek(progress, positionMs, durationMs, playing, onChange, onDone, modifier); return }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val mark by rememberUpdatedState(onMark)
    val prog by rememberUpdatedState(progress)
    val drag by rememberUpdatedState(dragging)
    val isPlaying by rememberUpdatedState(playing)
    val durMs by rememberUpdatedState(durationMs)
    var frame by remember { mutableLongStateOf(0L) }
    var anchor by remember { mutableStateOf(positionMs to System.nanoTime()) } // позиция (мс) и время (нс), когда её получили
    LaunchedEffect(positionMs) { anchor = positionMs to System.nanoTime() }
    LaunchedEffect(playing, dragging) {
        if (playing || dragging) { // и пока тянут на паузе: хвост «Луча» зависит от скорости
            while (true) withFrameNanos { frame = it }
        } else { // после остановки ещё чуть-чуть кадров, чтобы хвост успел погаснуть
            val end = System.nanoTime() + 900_000_000L
            while (System.nanoTime() < end) withFrameNanos { frame = it }
        }
    }
    key(seed, amps) {
        Box(
            modifier
                .height(96.dp)
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTapGestures(onLongPress = if (onMark == null) null else { o ->
                        mark?.invoke(seekAt(o.x, size.width.toFloat(), size.height.toFloat(), density))
                    }) { o ->
                        change(seekAt(o.x, size.width.toFloat(), size.height.toFloat(), density))
                        done()
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { done() },
                        onDragCancel = { done() }
                    ) { ch, _ ->
                        ch.consume()
                        change(seekAt(ch.position.x, size.width.toFloat(), size.height.toFloat(), density))
                    }
                }
                .drawWithCache {
                    val dp = density
                    val w = size.width
                    val h = size.height
                    val cy = h / 2f
                    val half = h / 2f - 5f * dp
                    val step = w / WAVE_SLICES
                    val real = amps != null && amps.size > 8
                    val base = amps ?: fallbackEnvelope(seed, 160)
                    val slice = FloatArray(WAVE_SLICES) { i ->
                        peakOf(base, i / WAVE_SLICES.toFloat(), (i + 1) / WAVE_SLICES.toFloat())
                    }
                    val colors = Look.colors // чтение здесь: при смене темы кисть пересоздаётся
                    val style = Look.wave // и при смене стиля волны
                    val fine = if (style == WaveStyle.ECHO) base else FloatArray(WAVE_FINE) {
                        peakOf(base, it / WAVE_FINE.toFloat(), (it + 1) / WAVE_FINE.toFloat())
                    }
                    val shader = RadialGradient(
                        0f, 0f, 1f,
                        (colors.echo + colors.echoFade).map { it.toArgb() }.toIntArray(),
                        floatArrayOf(0f, 0.3f, 0.58f, 0.84f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    val paint = AndroidPaint().apply { isAntiAlias = true; this.shader = shader }
                    onDrawBehind {
                        val fr = frame // чтение состояния: перерисовка каждый кадр, пока играет
                        val dur = durMs
                        val est = if (drag || dur <= 0) prog.coerceIn(0f, 1f) else {
                            val ms = anchor.first + if (isPlaying) (System.nanoTime() - anchor.second) / 1_000_000L else 0L
                            (ms.toFloat() / dur).coerceIn(0f, 1f)
                        }
                        val x = w * est
                        // текущая громкость в этой точке трека
                        val live = if (real) {
                            val a = amps!!
                            val pos = est * (a.size - 1)
                            val i = pos.toInt().coerceIn(0, a.size - 2)
                            a[i] + (a[i + 1] - a[i]) * (pos - i)
                        } else 0.5f
                        val tSec = fr / 1e9f
                        val cur = est * WAVE_SLICES
                        if (style != WaveStyle.ECHO) {
                            drawWaveFx(style, fine, est, live, tSec, isPlaying && !drag, grab = drag)
                        } else drawIntoCanvas { cv ->
                            val c = cv.nativeCanvas
                            for (i in WAVE_SLICES - 1 downTo 0) { // правые рисуем первыми — левые лежат сверху
                                val d = (i + 0.5f - cur) / 2.6f
                                val near = kotlin.math.exp(-d * d)
                                val pulse = if (isPlaying && !drag)
                                    1f + near * (0.55f * (live - 0.35f) + 0.07f * kotlin.math.sin(tSec * 6f + i * 0.7f))
                                else 1f
                                val a = (slice[i] * pulse).coerceIn(0.06f, 1.15f)
                                val ry = half * (0.14f + 0.86f * a.coerceAtMost(1f))
                                val rx = step * (1.25f + 1.4f * a)
                                for (part in 0..1) {
                                    c.save()
                                    if (part == 0) c.clipRect(0f, 0f, x, h) else c.clipRect(x, 0f, w, h)
                                    paint.alpha = if (part == 0) 255 else 95
                                    c.translate(i * step, cy)
                                    c.scale(rx, ry)
                                    c.clipRect(0f, -1f, 1f, 1f)
                                    c.drawCircle(0f, 0f, 1f, paint)
                                    c.restore()
                                }
                            }
                        }
                        if (style != WaveStyle.PIXEL3D && style != WaveStyle.CIRCUIT && style != WaveStyle.CIRCUIT_RAY && style != WaveStyle.KAIJU && style != WaveStyle.TRAM && style != WaveStyle.MERCURY_BEADS && style != WaveStyle.SHARDS && style != WaveStyle.RELIEF && style != WaveStyle.TYPEWRITER && style != WaveStyle.FLOCK && style != WaveStyle.PIXEL_MOTH && style != WaveStyle.HAZE && style != WaveStyle.HERBARIUM && style != WaveStyle.ELEMENT && style != WaveStyle.SIGNAL && style != WaveStyle.ZRING && style != WaveStyle.GESAMT && style != WaveStyle.DREXCIYA && style != WaveStyle.BRAVA && style != WaveStyle.BEAM && style != WaveStyle.MIST && style != WaveStyle.SHEEN) drawLine( // у «Стихий» позицию показывает рука, у «Сигнала» звезда, у «Колеса Z» само колесо, у «Бравы» горячее ядро, у «Луча» звезда
                            colors.ink,
                            Offset(x, h * 0.03f),
                            Offset(x, h * 0.97f),
                            1.5f * dp
                        )
                    }
                }
        )
    }
}

@Composable
fun WheelBtn(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        DuoIcon(icon, iconSize, alpha = if (tint == Neu.textFaint) 0.45f else 1f)
    }
}

@Composable
fun ClickWheel(c: PlayerController, size: Dp) {
    val pad = size * 0.085f
    Box(
        Modifier
            .size(size)
            .neuRaised(circle = true, depth = 12.dp, fill = Neu.knob)
    ) {
        // центр: повтор (иконка видна только когда повтор включён)
        Box(
            Modifier
                .align(Alignment.Center)
                .size(size * 0.38f)
                .neuInset(circle = true)
                .clip(CircleShape)
                .clickable { c.cycleRepeat() },
            contentAlignment = Alignment.Center
        ) {
            if (c.repeat != Player.REPEAT_MODE_OFF) {
                DuoIcon(if (c.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, 22.dp)
            }
        }
        WheelBtn(
            Icons.Rounded.Shuffle,
            if (c.shuffle) Neu.text else Neu.textFaint,
            Modifier.align(Alignment.TopCenter).padding(top = pad)
        ) { c.toggleShuffle() }
        WheelBtn(
            Icons.Rounded.SkipPrevious, if (c.radio != null) Neu.textFaint else Neu.text,
            Modifier.align(Alignment.CenterStart).padding(start = pad)
        ) { c.prev() }
        WheelBtn(
            Icons.Rounded.SkipNext, if (c.radio != null) Neu.textFaint else Neu.text,
            Modifier.align(Alignment.CenterEnd).padding(end = pad)
        ) { c.next() }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = pad)) {
            WheelBtn(Icons.Rounded.PlayArrow, if (!c.isPlaying) Neu.text else Neu.textFaint, iconSize = 24.dp) { c.resume() }
            WheelBtn(Icons.Rounded.Pause, if (c.isPlaying) Neu.text else Neu.textFaint, iconSize = 24.dp) { c.pause() }
        }
    }
}

// ───────────────────────── тема: иконки, рамка обложки, громкость ─────────────────────────

/** Иконка в два тона: бирюзовая тень со смещением и коралловый верх. */
@Composable
fun DuoIcon(icon: ImageVector, size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f) {
    if (silverIcon(icon, size, modifier, alpha)) return
    if (pixelIcon(icon, size, modifier, alpha)) return
    if (asciiHalfIcon(icon, size, modifier, alpha)) return
    if (isPixel() || isPortal()) { Icon(icon, null, tint = Neu.accent.copy(alpha = alpha), modifier = modifier.size(size)); return }
    val cut = if (Look.colors.fx != "chladni") Modifier else Modifier
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val step = this.size.height / 6f
            for (i in 1..5) drawRect(
                Color.Black, androidx.compose.ui.geometry.Offset(0f, i * step),
                androidx.compose.ui.geometry.Size(this.size.width * 1.2f, step * 0.28f),
                blendMode = androidx.compose.ui.graphics.BlendMode.Clear
            )
        }
    Box(modifier.size(size).then(cut)) {
        Icon(icon, null, tint = Neu.accent2.copy(alpha = 0.85f * alpha), modifier = Modifier.size(size).offset(2.dp, 2.dp))
        Icon(icon, null, tint = Neu.accent.copy(alpha = alpha), modifier = Modifier.size(size))
    }
}

/** Круглая кнопка плеера (иконка «дуо»); так же выглядят кнопки на странице текста. */
@Composable
fun CtlBtn(icon: ImageVector, active: Boolean, toggle: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // выключенный переключатель — не «серый как недоступный», а чуть приглушённый; включённый получает точку
        DuoIcon(icon, 26.dp, alpha = if (active) 1f else if (toggle) 0.62f else 0.4f)
        if (toggle && active) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                    .size(4.dp).clip(if (isPixel()) androidx.compose.ui.graphics.RectangleShape else CircleShape).background(Neu.accent)
            )
        }
    }
}

/** Play/пауза в овальной рамке: размеры по умолчанию как в плеере, на странице текста — поменьше. */
@Composable
fun PlayPill(c: PlayerController, width: Dp = 104.dp, height: Dp = 60.dp, iconSize: Dp = 34.dp) {
    val shape = if (isPixel()) SteppedShape(5.dp) else RoundedCornerShape(height / 2)
    Box(
        Modifier
            .width(width).height(height)
            .clip(shape)
            .background(if (isPixel()) Neu.surface else Color.Transparent)
            .border(1.dp, if (isPortal()) Color.Transparent else if (isPixel()) Neu.lineStrong else Neu.accent2.copy(alpha = 0.75f), shape)
            .clickable { if (c.isPlaying) c.pause() else c.resume() },
        contentAlignment = Alignment.Center
    ) { DuoIcon(if (c.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPortal()) height * 0.85f else iconSize) }
}

/** Нижний ряд: перемешать, назад, пауза/играть в овальной рамке, вперёд, повтор. */
@Composable
fun ControlsRow(c: PlayerController) {
    val noSkip = c.radio != null
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
    ) {
        CtlBtn(Icons.Rounded.Shuffle, c.shuffle, toggle = true) { c.toggleShuffle() }
        CtlBtn(Icons.Rounded.SkipPrevious, !noSkip) { c.prev() }
        PlayPill(c)
        CtlBtn(Icons.Rounded.SkipNext, !noSkip) { c.next() }
        CtlBtn(
            if (c.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            c.repeat != Player.REPEAT_MODE_OFF,
            toggle = true
        ) { c.cycleRepeat() }
    }
}

/** Угловые скобки «видоискателя» поверх обложки. */
@Composable
fun CornerBrackets(
    modifier: Modifier = Modifier,
    length: Dp = 18.dp,
    alpha: Float = 0.7f,
    stroke: Dp = 1.5.dp
) {
    if (Look.disc) return
    Canvas(modifier) {
        val l = length.toPx()
        val sw = stroke.toPx()
        val col = Color.White.copy(alpha = alpha)
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(col, Offset(x, y), Offset(x + dx * l, y), sw)
            drawLine(col, Offset(x, y), Offset(x, y + dy * l), sw)
        }
        corner(0f, 0f, 1f, 1f)
        corner(size.width, 0f, -1f, 1f)
        corner(0f, size.height, 1f, -1f)
        corner(size.width, size.height, -1f, -1f)
    }
}

// ───────────────────────── экран плеера ─────────────────────────

@Composable
fun PlayerPage(
    c: PlayerController,
    onBack: () -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onEq: () -> Unit,
    onSleep: () -> Unit,
    onOpenSource: (Detail) -> Unit,
    onDiscover: (String) -> Unit,
    onClip: () -> Unit
) {
    val t = c.current
    val radio = c.radio
    val web = c.web
    val ctx = LocalContext.current
    val amps by produceState<FloatArray?>(null, t?.id) {
        value = null
        value = t?.let { WaveData.get(ctx, it) }
    }
    // что открыть по тапу на заголовок: источник очереди (плейлист/альбом/…), а если его нет — альбом трека
    val srcTitle = sourceTitle(c, c.source)
    val sourceTarget: Detail? =
        if (radio != null || web != null) null
        else if (srcTitle != null) c.source
        else t?.let { AlbumDetail(it.album, it.albumArtist) }
    val artistName = t?.let { artistOf(it) } ?: ""
    var menu by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragP by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (Look.colors.fx == CUBE_THEME) Color.Black else Neu.flat).then(if (Look.colors.fx == TECHNO_LAB) Modifier.background(Color(0xFFC48850)) else if (Look.colors.fx == GLASS_BOX) Modifier.background(Color(0xFF747474)) else if (Look.colors.fx == ASCII_RUN) Modifier.background(Color.Black) else if (Look.colors.fx == ASCII_TENNIS) Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color(0xFF2B1FD8), 0.5f to Color(0xFF6B7A45))) else if (Look.colors.fx == ASCII_MOUNT) Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color(0xFFE4DEC6), 0.5f to Color(0xFF1E3A2F))) else Modifier).statusBarsPadding().navigationBarsPadding()) {
        val showVol = Look.volume != VolStyle.NONE
        val volWidth = when (Look.volume) { VolStyle.WHEEL -> 34.dp; VolStyle.CUBES -> 76.dp; else -> 30.dp } // колесу с рисками нужно чуть больше места
        val artSize = minOf(maxWidth - 22.dp * 2 - (if (showVol) volWidth + 10.dp else 0.dp), maxHeight * 0.40f)

        // тема «Кубик»: вместо всего экрана чёрный фон и кубик с кнопками
        if (Look.colors.fx == CUBE_THEME) CubeStage(c, Modifier.fillMaxSize().background(Color.Black)) { fn ->
            when (fn) {
                CubeFn.MENU -> menu = true
                CubeFn.LIBRARY -> onBack()
                CubeFn.LYRICS -> if (radio == null) onLyrics()
                CubeFn.QUEUE -> onQueue()
                CubeFn.EQ -> onEq()
                CubeFn.SLEEP -> onSleep()
                CubeFn.ADD -> t?.let { onAddToPlaylist(it) }
                else -> {}
            }
        } else if (isAsciiStage(Look.colors.fx)) AsciiMountStage(c, Modifier.fillMaxSize()) { a ->
            when (a) {
                "toggle" -> if (c.isPlaying) c.pause() else c.resume()
                "prev" -> if (radio == null) c.prev()
                "next" -> if (radio == null) c.next()
                "shuffle" -> c.toggleShuffle()
                "repeat" -> c.cycleRepeat()
                "fav" -> t?.let { c.toggleFav(it) }
                "menu" -> menu = true
                "back" -> onBack()
                "lyrics" -> if (radio == null) onLyrics()
                "queue" -> onQueue()
                "artist" -> if (radio == null && web == null && artistName.isNotBlank()) onOpenSource(ArtistDetail(artistName))
            }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar(
                title = if (radio != null) "РАДИО" else if (web != null) web.sourceName.uppercase() else (srcTitle ?: t?.album)?.uppercase() ?: "ПЛЕЕР",
                onBack = onBack,
                onTitleClick = sourceTarget?.let { target -> { onOpenSource(target) } },
                menu = {
                    IconButton(onClick = { menu = true }) {
                        if (!pixelIcon(Icons.Rounded.MoreVert, 22.dp)) Icon(Icons.Rounded.MoreVert, null, tint = Neu.accent, modifier = Modifier.size(20.dp))
                    }
                }
            )
            Spacer(Modifier.weight(0.6f))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                verticalAlignment = Alignment.Top
            ) {
                var skipped by remember { mutableStateOf<Pair<String, Long>?>(null) }
                LaunchedEffect(skipped) { if (skipped != null) { kotlinx.coroutines.delay(600); skipped = null } }
                Box(
                    Modifier.size(artSize)
                        .then(if (isPixel()) Modifier.clip(SteppedShape(9.dp)) else Modifier)
                        .pointerInput(radio == null) {
                        if (radio == null) detectTapGestures(onDoubleTap = { o ->
                            val back = o.x < size.width / 2
                            c.skipBy(if (back) -10_000L else 10_000L)
                            skipped = (if (back) "−10 с" else "+10 с") to System.nanoTime()
                        })
                    }
                ) {
                    if (radio != null) {
                        RemoteImage(radio.artUrl, Modifier.fillMaxSize(), Icons.Rounded.Radio, radioCover(radio.station), spin = c.isPlaying && Look.spin)
                    } else if (web != null) {
                        RemoteImage(web.artUrl, Modifier.fillMaxSize(), Icons.Rounded.MusicNote, if (web.artUrl.isBlank()) radioCover(web.title) else null, spin = c.isPlaying && Look.spin, hq = true)
                    } else {
                        ArtImage(t, Modifier.fillMaxSize(), current = true, spin = c.isPlaying && Look.spin)
                    }
                    if (Look.brackets) CornerBrackets(Modifier.fillMaxSize().padding(10.dp))
                    skipped?.let {
                        Text(it.first, Modifier.align(Alignment.Center)
                            .background(Neu.flat.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp), color = Neu.text, fontSize = 18.sp)
                    }
                }
                if (showVol) {
                    Spacer(Modifier.width(12.dp))
                    VolumeBar(Modifier.width(volWidth).height(artSize))
                }
            }

            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    (radio?.let { it.song ?: it.station } ?: web?.title ?: t?.title ?: "—").let { if (Look.colors.fx == "hermit") it.uppercase() else it },
                    Modifier.weight(1f),
                    color = if (Look.colors.fx == "hermit") Neu.textDim else Neu.text,
                    fontFamily = Look.display,
                    fontSize = Look.size(30f, 23f),
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (radio == null && t != null) {
                    val fav = t.id in c.allFavorites
                    IconButton(onClick = { c.toggleFav(t) }) { HeartIcon(fav, 26.dp) }
                } else if (web != null) {
                    // онлайн-трек: избранное хранится в плейлисте «Избранное онлайн»
                    val fav = c.webLists.isFavorite(web)
                    IconButton(onClick = { c.webLists.toggleFavorite(web) }) { HeartIcon(fav, 26.dp) }
                }
            }
            Spacer(Modifier.height(4.dp))
            // тап по имени исполнителя открывает в библиотеке все его треки (радио и веб-треки без этого)
            val artistTarget: Detail? =
                if (radio == null && web == null && artistName.isNotBlank() && artistName != "Неизвестный исполнитель") ArtistDetail(artistName) else null
            Text(
                radio?.let { if (it.song != null) it.station else it.info } ?: web?.artist ?: t?.artistWithEdition() ?: "",
                Modifier.fillMaxWidth()
                    .let { m -> artistTarget?.let { tg -> m.clickable { onOpenSource(tg) } } ?: m }
                    .padding(horizontal = 28.dp, vertical = 4.dp),
                color = Neu.textDim,
                fontSize = 14.sp,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (radio == null && web == null && t != null) {
                val quality by produceState("", t.id) { value = withContext(Dispatchers.IO) { qualityOf(ctx, t) } }
                Text(quality, Modifier.fillMaxWidth().padding(horizontal = 28.dp), color = Neu.textFaint, fontSize = 11.sp)
            }
            // «Далее: …» — следующий трек очереди, когда он известен
            val upNext = remember(c.queueIds, c.queueIndex, c.shuffle, c.repeat, c.radio, c.tracks, c.webQueue) { c.upNextLabel() }
            if (upNext != null) {
                Text(
                    "Далее: $upNext",
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 2.dp),
                    color = Neu.textFaint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            // ночью: «Уже поздно, включить таймер сна?» (раз за ночь)
            if (c.lateSleepHintVisible()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Уже поздно. Включить таймер сна?", Modifier.weight(1f), color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "ТАЙМЕР",
                        Modifier.clickable { c.dismissLateSleepHint(); onSleep() }.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = Neu.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                    )
                    Text(
                        "НЕ НАДО",
                        Modifier.clickable { c.dismissLateSleepHint() }.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = Neu.textFaint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            if (radio != null) {
                Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "В ЭФИРЕ", color = Neu.textFaint, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp
                    )
                }
            } else {
            val dur = c.durationMs
            val progress = if (dragging) dragP else if (dur > 0) c.positionMs.toFloat() / dur else 0f
            val shownPos = if (dragging) (dragP * dur).toLong() else c.positionMs
            Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                WaveSeek(
                    progress = progress,
                    amps = amps,
                    seed = t?.id ?: web?.url?.hashCode()?.toLong() ?: 0L,
                    positionMs = c.positionMs,
                    durationMs = dur,
                    playing = c.isPlaying,
                    dragging = dragging,
                    onMark = if (t == null || dur <= 0) null else { fraction ->
                        c.tools.marker = t to (fraction * dur).toLong().coerceIn(0L,dur-1)
                    },
                    onChange = { dragging = true; dragP = it },
                    onDone = {
                        if (dragging) {
                            c.seekTo((dragP * c.durationMs).toLong())
                            dragging = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                    Text(fmt(shownPos), color = Neu.text, fontSize = 11.sp)
                    Text(fmt(dur), color = Neu.textDim, fontSize = 11.sp)
                }
            }
            }

            if (c.longNow) {
                Spacer(Modifier.height(8.dp))
                LongRow(c) // книга или запись от 15 минут: −10 с, скорость, +30 с
                Spacer(Modifier.height(4.dp))
            } else Spacer(Modifier.height(16.dp))
            ControlsRow(c)
            Spacer(Modifier.height(10.dp))
            // подсказка свайпов: слева текст песни, справа библиотека
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(40.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (radio == null) PageHint("ТЕКСТ", leading = true, onClick = onLyrics)
                else Spacer(Modifier.width(90.dp))
                PageDots(active = 1)
                PageHint("БИБЛИОТЕКА", leading = false, onClick = onBack)
            }
            Spacer(Modifier.height(6.dp))
        }

        if (menu) {
            NeuSheet(onDismiss = { menu = false }, title = t?.title ?: radio?.station ?: web?.title) {
                if (radio == null) SheetItem(Icons.Rounded.MusicNote, "Текст песни") { menu = false; onLyrics() }
                if (radio == null) SheetItem(Icons.Rounded.OndemandVideo, "Смотреть клип", sub = "найти на YouTube и открыть здесь") { menu = false; onClip() }
                SheetItem(Icons.Rounded.QueueMusic, "Очередь") { menu = false; onQueue() }
                SheetItem(Icons.Rounded.GraphicEq, "Звук, BPM и метки A–B") { menu = false; c.tools.page = "sound" }
                SheetItem(Icons.Rounded.Equalizer, "Эквалайзер") { menu = false; onEq() }
                SheetItem(
                    Icons.Rounded.Timer, "Таймер сна",
                    sub = if (c.sleepEndsAt > 0 || c.sleepAfterTrack) "активен" else null
                ) { menu = false; onSleep() }
                if (t != null) {
                    SheetItem(Icons.Rounded.Edit, "Уточнить данные и обложку") { menu = false; c.tools.target = t; c.tools.page = "edit" }
                    c.reason(t.id)?.let { SheetItem(Icons.Rounded.Waves,"Почему этот трек?",it) { menu = false; c.tools.page = "wave" } }
                    SheetItem(Icons.Rounded.SkipNext,"Пропустить сегодня") { menu = false; c.skipToday(t) }
                    SheetItem(Icons.Rounded.Radio, "Радио по треку") { menu = false; c.radioFrom(t) }
                    SheetItem(Icons.Rounded.Block, if (t.id in c.brain.blockedTracks) "Снова предлагать" else "Не предлагать") { menu = false; c.toggleBlocked(t) }
                    val blockName = artistOf(t)
                    if (blockName.isNotEmpty() && blockName != "Неизвестный исполнитель") {
                        SheetItem(
                            Icons.Rounded.Block,
                            if (c.isArtistBlocked(t)) "Снова предлагать исполнителя" else "Не предлагать исполнителя",
                            sub = blockName
                        ) { menu = false; c.toggleArtistBlocked(blockName) }
                    }
                }
                if (artistName.isNotEmpty()) {
                    SheetItem(Icons.Rounded.Explore, "Дискография и похожие") { menu = false; onDiscover(artistName) }
                }
                if (web != null) {
                    SheetItem(Icons.Rounded.MusicNote, "Открыть в ${web.sourceName}", sub = "страница трека и автор") { menu = false; openInBrowser(ctx, web.url) }
                    val webFav = c.webLists.isFavorite(web)
                    SheetItem(
                        if (webFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (webFav) "Убрать из избранного" else "В избранное",
                        sub = "плейлист «Избранное онлайн»"
                    ) { menu = false; c.webLists.toggleFavorite(web) }
                }
                if (t != null) {
                    SheetItem(Icons.Rounded.PlaylistAdd, "В плейлист…") { menu = false; onAddToPlaylist(t) }
                    SheetItem(
                        if (t.id in c.allFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (t.id in c.allFavorites) "Убрать из избранного" else "В избранное"
                    ) { menu = false; c.toggleFav(t) }
                }
                SheetItem(Icons.Rounded.Palette,"Правила и обмен темами") { menu = false; c.tools.page = "themes" }
                if (t != null) SheetItem(Icons.Rounded.Waves,"Полноэкранная волна") { menu = false; c.tools.page = "full" }
                SheetItem(Icons.Rounded.Palette, "Оформление", sub = "Цвета и шрифт") { menu = false; Look.sheetOpen = true }
                if (t != null) SheetItem(Icons.Rounded.Share, "Поделиться", sub = "отправить файл") { menu = false; shareTrack(ctx, t) }
                if (web != null) {
                    SheetItem(
                        Icons.Rounded.Download, "Скачать",
                        sub = if (c.dlBusy) "идёт скачивание: ${(c.dlProgress * 100).toInt()}%" else "в папку Download, как «Скачать по ссылке»"
                    ) { menu = false; c.downloadWeb(web) }
                }
                SheetItem(Icons.Rounded.Refresh, "Обновить библиотеку") { menu = false; c.rescan() }
            }
        }
    }
}

/** Подпись-подсказка к соседней странице (свайп влево/вправо). */
@Composable
private fun PageHint(label: String, leading: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading) Icon(Icons.Rounded.ChevronLeft, null, tint = Neu.textFaint, modifier = Modifier.size(16.dp))
        Text(label, color = Neu.textDim, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        if (!leading) Icon(Icons.Rounded.ChevronRight, null, tint = Neu.textFaint, modifier = Modifier.size(16.dp))
    }
}

/** Три точки: текст · плеер · библиотека. */
@Composable
fun PageDots(active: Int) {
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..2) {
            Box(
                Modifier
                    .size(if (i == active) 6.dp else 5.dp)
                    .clip(CircleShape)
                    .background(if (i == active) Neu.accent else Neu.textFaint)
            )
        }
    }
}

// ───────────────────────── общие кнопки и корень ─────────────────────────

@Composable
fun SquareBtn(icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(54.dp)
            .neuRaised(corner = 18.dp, depth = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        DuoIcon(icon, 22.dp, alpha = if (tint == Neu.textFaint) 0.45f else 1f)
    }
}

@Composable
fun App(c: PlayerController, hasPerm: Boolean, requestPerm: () -> Unit) {
    androidx.compose.runtime.DisposableEffect(c,requestPerm) {
        c.requestLibrary = requestPerm
        onDispose { c.requestLibrary = null }
    }
    var pickFor by remember { mutableStateOf<Track?>(null) }
    var overlay by remember { mutableStateOf(0) } // 0 — нет, 1 — очередь, 2 — эквалайзер, 3 — подборка, 4 — радио, 5 — «Что ещё послушать», 6 — «Моя музыка», 7 — «Онлайн», 8 — «Клип», 9 — «Онлайн-плейлисты»
    val webNav = remember { WebNav() }
    var sleepOpen by remember { mutableStateOf(false) }
    var linkOpen by remember { mutableStateOf(false) }
    LaunchedEffect(c.incomingLink) { if (c.incomingLink != null) linkOpen = true }
    LaunchedEffect(c.incomingImport) { if (c.incomingImport != null) overlay = 9 }
    var pendingDetail by remember { mutableStateOf<Detail?>(null) } // что открыть в библиотеке после перехода из плеера
    val libraryNav = remember { LibraryNav() }
    var discoverArtist by remember { mutableStateOf("") }
    Box(
        Modifier
            .fillMaxSize()
            .background(Neu.bg)
            .then(materialBackdrop(Look.colors.fx))
            .gunSky(gunSkyFor(Look.colors.fx))
            .gunSky(gun2SkyFor(Look.colors.fx))
            .posterDust()
            .spellFrame()
            .zodiacFrame()
            .gothicFrame()
            .mayhemFrame()
            .gesamtFrame()
            .ornamentFrame()
            .entityFrame()
            .bravaFrame()
            .moodFrame()
            .dotsFrame()
            .deerFrame()
    ) {
        if (!hasPerm && !c.onlineOnly) {
            Column(
                Modifier.fillMaxSize().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Text(
                    "Нужен доступ к музыке на устройстве",
                    color = Neu.text, fontSize = 16.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                NeuPrimaryButton("Разрешить") { requestPerm() }
                Spacer(Modifier.height(16.dp))
                NeuPrimaryButton("Только онлайн") { c.useOnlineOnly() }
            }
        } else {
            // страницы: 0 — текст песни, 1 — плеер, 2 — библиотека
            val pager = rememberPagerState(initialPage = 2, pageCount = { 3 })
            val scope = rememberCoroutineScope()
            val go: (Int) -> Unit = { p -> scope.launch { pager.animateScrollToPage(p) } }
            LaunchedEffect(c.tools.shortcut,c.tools.localSearch,c.tools.webSearch) {
                val x = c.tools
                when {
                    x.localSearch.isNotBlank() -> {
                        libraryNav.detail = null
                        libraryNav.searchOpen = true
                        libraryNav.query = x.localSearch
                        overlay = 0
                        go(2)
                        x.localSearch = ""
                    }
                    x.webSearch.isNotBlank() -> { webNav.query = x.webSearch; overlay = 7; x.webSearch = "" }
                    x.shortcut > 0 -> { overlay = x.shortcut; x.shortcut = 0 }
                }
            }
            BackHandler(enabled = pager.currentPage != 2) {
                go(if (pager.currentPage == 0) 1 else 2)
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                when (page) {
                    0 -> LyricsPage(c, onBack = { go(1) })
                    1 -> if (Look.colors.fx == "dailypict" || Look.colors.fx == "keys3d" || Look.colors.fx == "tape3d" || Look.colors.fx == "runner3d" || Look.colors.fx == "tama" || Look.colors.fx == "pc95" || Look.colors.fx == "backrooms" || Look.colors.fx == "smilemaze" || Look.colors.fx == "penalty" || Look.colors.fx == "hotel" || Look.colors.fx == "dinoball" || Look.colors.fx == "hebrewball" || Look.colors.fx == "dogrun" || Look.colors.fx == "asciibird") DailyPictPage(c, Look.colors.fx, { a ->
                        when (a) {
                            "queue" -> overlay = 1
                            "eq" -> overlay = 2
                            "sleep" -> sleepOpen = true
                            "lyrics" -> go(0)
                            "add" -> c.current?.let { pickFor = it }
                        }
                    }) { go(2) } else PlayerPage(
                        c,
                        onBack = { go(2) },
                        onAddToPlaylist = { pickFor = it },
                        onLyrics = { go(0) },
                        onQueue = { overlay = 1 },
                        onEq = { overlay = 2 },
                        onSleep = { sleepOpen = true },
                        onOpenSource = { pendingDetail = it; go(2) },
                        onDiscover = { discoverArtist = it; overlay = 5 },
                        onClip = { overlay = 8 }
                    )
                    else -> LibraryPage(
                        c,
                        onBack = { go(1) },
                        onOpenPlayer = { go(1) },
                        onAddToPlaylist = { pickFor = it },
                        onOpenSmart = { overlay = 3 },
                        onOpenRadio = { overlay = 4 },
                        onOpenWeb = { overlay = 7 },
                        onOpenWebLists = { overlay = 9 },
                        onOpenDiscover = { discoverArtist = it; overlay = 5 },
                        onOpenDownload = { linkOpen = true },
                        onOpenMyMusic = { overlay = 6 },
                        pendingDetail = pendingDetail,
                        onPendingConsumed = { pendingDetail = null },
                        nav = libraryNav
                    )
                }
            }
            if (overlay != 0) {
                BackHandler(enabled = overlay != 5) { overlay = 0 } // экран «Что ещё послушать» сам обрабатывает «назад»
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Neu.bg)
                        .pointerInput(Unit) { detectTapGestures { } }
                ) {
                    when (overlay) {
                        1 -> QueueScreen(c) { overlay = 0 }
                        2 -> EqScreen { overlay = 0 }
                        4 -> RadioScreen(c, onClose = { overlay = 0 }, onOpenPlayer = { overlay = 0; go(1) })
                        5 -> DiscoverScreen(
                            c, discoverArtist,
                            onClose = { overlay = 0 },
                            onOpenLibrary = { d -> overlay = 0; pendingDetail = d; go(2) }
                        )
                        6 -> MyMusicScreen(c) { overlay = 0 }
                        7 -> WebScreen(c, webNav, onClose = { overlay = 0 }, onOpenPlayer = { overlay = 0; go(1) })
                        8 -> ClipScreen(c) { overlay = 0 }
                        9 -> WebPlaylistsScreen(
                            c,
                            onClose = { overlay = 0 },
                            onOpenPlayer = { overlay = 0; go(1) },
                            onSearch = { q -> webNav.query = q; overlay = 7 }
                        )
                        else -> SmartScreen(c) { overlay = 0 }
                    }
                }
            }
        }
        // Brava: дым и пузырьки поверх основных страниц (касания не перехватывает; на подэкранах не рисуется)
        if (hasPerm && overlay == 0 && Look.colors.fx == BRAVA && Look.bravaSmoke) BravaSmoke(c)
        pickFor?.let { tr ->
            PickPlaylistDialog(tr, c) { pickFor = null }
        }
        LibraryToolsHost(c)
        if (sleepOpen) SleepDialog(c) { sleepOpen = false }
        if (Look.sheetOpen) LookSheet { Look.sheetOpen = false }
        UndoBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp))
        if (linkOpen) LinkDownloadDialog(c, c.incomingLink ?: "") { linkOpen = false; c.incomingLink = null }
    }
    LaunchedEffect(c) {
        while (true) {
            c.tick()
            delay(250)
        }
    }
}
