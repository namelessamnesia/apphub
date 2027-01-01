package com.example.neuplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Что открыто в редакторе: заготовка темы и её набор вида. [isNew] — тема ещё не сохранена. */
class ThemeDraft(val colors: Colorway, val look: LookSet, val isNew: Boolean)

// ───────────────────────── «на чём основать» ─────────────────────────

@Composable
fun ThemeBasePicker(onDismiss: () -> Unit, onPick: (Colorway?) -> Unit) {
    NeuSheet(onDismiss = onDismiss, title = "На чём основать тему") {
        SheetItem(Icons.Rounded.Add, "Новая тема", sub = "с чистого листа, цвета любые") { onPick(null) }
        SheetSection("Встроенные")
        Colorways.all.forEach { c ->
            ChoiceRow(false, { onPick(c) }) {
                Text(c.label, Modifier.weight(1f), color = Neu.text, fontSize = 15.sp)
                Swatch(c)
            }
        }
        if (ThemeStore.custom.isNotEmpty()) {
            SheetSection("Мои темы")
            ThemeStore.custom.forEach { c ->
                ChoiceRow(false, { onPick(c) }) {
                    Text(c.label, Modifier.weight(1f), color = Neu.text, fontSize = 15.sp)
                    Swatch(c)
                }
            }
        }
    }
}

// ───────────────────────── редактор ─────────────────────────

@Composable
fun ThemeEditor(draft: ThemeDraft, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val start = draft.colors
    val base = Colorways.all.firstOrNull { it.key == start.baseKey }
    // плакатное оформление, которое можно включать и выключать (рамка, печать обложек, картинки)
    val fxOrig = if (start.fx in ThemeStore.fxKeys) start.fx else (base?.fx ?: "")
    var c by remember { mutableStateOf(start) }
    var look by remember { mutableStateOf(draft.look) }
    var name by remember { mutableStateOf(start.label) }
    var pickPalette by remember { mutableStateOf(-1) }
    var pickRole by remember { mutableStateOf<String?>(null) }
    var option by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }

    val doReset = {
        val src = base ?: Colorways.classic
        c = src.copy(key = c.key, label = c.label, custom = true, baseKey = c.baseKey, fx = c.fx)
        look = (if (base != null) ThemeStore.bundleOf(base) else null) ?: draft.look
    }
    val doSave = {
        val saved = ThemeStore.save(ctx, c.copy(label = name), look)
        Look.chooseColors(ctx, saved)
        onClose()
    }
    val resetNote = if (base != null) "Сброс вернёт цвета и вид «${base.label}»" else "Сброс вернёт цвета «Классики»"

    NeuSheet(onDismiss = onClose, title = if (draft.isNew) "Новая тема" else "Изменить тему") {
        ValueRow("Название", name) { renaming = true }
        SheetSection("Образец")
        ThemePreview(c, look, name)

        SheetSection("Палитра")
        PaletteEditor(
            colors = c.palette(),
            onTap = { pickPalette = it },
            onSwap = { a, b -> c = c.swapPalette(a, b) }
        )
        Text(
            "Нажми на цвет, чтобы выбрать другой. Зажми и перетащи на соседний кружок: цвета поменяются местами. $resetNote.",
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            color = Neu.textFaint, fontSize = 11.sp, textAlign = TextAlign.Center
        )
        EditorButtons(onReset = doReset, onCancel = onClose, onSave = doSave)

        SheetSection("Вид темы")
        ValueRow("Волна-перемотка", look.wave.label) { option = "wave" }
        ValueRow("Громкость", look.volume.label) { option = "volume" }
        ValueRow("Текст", look.textFx.label) { option = "text" }
        ValueRow("Шрифт", look.font.label) { option = "font" }
        SheetToggle("Уголки камеры на обложке", checked = look.brackets ?: Look.brackets) {
            look = look.copy(brackets = !(look.brackets ?: Look.brackets))
        }
        if (fxOrig in ThemeStore.fxKeys) {
            val fxLabel = Colorways.all.firstOrNull { it.key == fxOrig }?.label.orEmpty()
            SheetToggle(
                "Плакатное оформление",
                sub = "рамка экрана, печать обложек, свои картинки, как в «$fxLabel»",
                checked = c.fx == fxOrig
            ) { c = c.copy(fx = if (c.fx == fxOrig) "" else fxOrig) }
        }

        SheetSection("Все цвета")
        ThemeStore.rolesOf(c).groupBy { it.group }.forEach { (group, list) ->
            Text(
                group, Modifier.fillMaxWidth().padding(start = 20.dp, top = 10.dp, bottom = 2.dp),
                color = Neu.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
            )
            list.forEach { r -> RoleRow(r.label, ThemeStore.roleColor(c, r.id)) { pickRole = r.id } }
        }
        Spacer(Modifier.height(6.dp))
        EditorButtons(onReset = doReset, onCancel = onClose, onSave = doSave)
    }

    if (renaming) {
        NameDialog("Название темы", name, "Готово", { renaming = false }) { n ->
            name = n.trim().take(40)
            renaming = false
        }
    }
    if (pickPalette >= 0) {
        val i = pickPalette
        val pal = c.palette()
        if (i < pal.size) {
            ColorPickerDialog(paletteLabel(i, pal.size), pal[i], { pickPalette = -1 }) { v ->
                c = c.withPalette(pal.toMutableList().also { it[i] = v })
                pickPalette = -1
            }
        }
    }
    pickRole?.let { id ->
        val label = ThemeStore.rolesOf(c).firstOrNull { it.id == id }?.label ?: "Цвет"
        ColorPickerDialog(label, ThemeStore.roleColor(c, id), { pickRole = null }) { v ->
            c = ThemeStore.withRole(c, id, v)
            pickRole = null
        }
    }
    when (option) {
        "wave" -> OptionPicker(
            "Волна-перемотка", WaveStyle.entries.toList(), look.wave, { it.label }, { it.note },
            onPick = { look = look.copy(wave = it); option = "" }, onDismiss = { option = "" }
        )
        "volume" -> OptionPicker(
            "Громкость на экране плеера", VolStyle.entries.toList(), look.volume, { it.label }, { it.note },
            onPick = { look = look.copy(volume = it); option = "" }, onDismiss = { option = "" }
        )
        "text" -> OptionPicker(
            "Эффект текста", TextFx.entries.toList(), look.textFx, { it.label }, { it.note },
            onPick = { look = look.copy(textFx = it); option = "" }, onDismiss = { option = "" }
        )
        "font" -> OptionPicker(
            "Шрифт", AppFont.entries.toList(), look.font, { it.label }, { it.note },
            onPick = { look = look.copy(font = it); option = "" }, onDismiss = { option = "" },
            family = { Look.familyOf(it) }
        )
        else -> Unit
    }
}

private fun paletteLabel(i: Int, total: Int): String = when {
    i == 0 -> "Иконки"
    i == 1 -> "Тень иконок и контуры"
    i == total - 1 -> "Основной текст"
    else -> "Полоса ${i - 1}"
}

@Composable
private fun EditorButtons(onReset: () -> Unit, onCancel: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NeuChip(Icons.Rounded.Refresh, "Сброс") { onReset() }
        Spacer(Modifier.weight(1f))
        Text(
            "Отмена", color = Neu.textDim, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onCancel() }.padding(horizontal = 14.dp, vertical = 10.dp)
        )
        NeuPrimaryButton("Сохранить") { onSave() }
    }
}

@Composable
private fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = Neu.text, fontSize = 15.sp)
        Text(value, color = Neu.textDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RoleRow(label: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(color).border(1.dp, Neu.lineStrong, CircleShape))
        Spacer(Modifier.width(14.dp))
        Text(label, Modifier.weight(1f), color = Neu.text, fontSize = 14.sp)
        Text("#" + hexOf(color), color = Neu.textFaint, fontSize = 12.sp)
    }
}

/** Выбор одного значения из списка (волна, громкость, текст, шрифт). */
@Composable
private fun <T> OptionPicker(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    note: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    family: (T) -> FontFamily? = { null }
) {
    NeuSheet(onDismiss = onDismiss, title = title) {
        options.forEach { o ->
            ChoiceRow(o == selected, { onPick(o) }) {
                Column(Modifier.weight(1f)) {
                    Text(label(o), color = Neu.text, fontSize = 16.sp, fontFamily = family(o))
                    val n = note(o)
                    if (n.isNotEmpty()) Text(n, color = Neu.textDim, fontSize = 12.sp)
                }
            }
        }
    }
}

// ───────────────────────── палитра: нажать — цвет, зажать и перетащить — поменять местами ─────────────────────────

@Composable
private fun PaletteEditor(colors: List<Color>, onTap: (Int) -> Unit, onSwap: (Int, Int) -> Unit) {
    val count by rememberUpdatedState(colors.size)
    val tap by rememberUpdatedState(onTap)
    val swap by rememberUpdatedState(onSwap)
    var from by remember { mutableStateOf(-1) }   // какой кружок несут пальцем
    var dragX by remember { mutableStateOf(0f) }  // где палец в ряду, px

    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        // кружков бывает от 6 до 8: на узком экране ячейка уже, чтобы ряд помещался
        val cell = minOf(44.dp, (maxWidth - 32.dp) / colors.size)
        val dot = minOf(30.dp, cell - 6.dp)
        val cellPx by rememberUpdatedState(with(LocalDensity.current) { cell.toPx() })
        val target = if (from < 0) -1 else (dragX / cellPx).toInt().coerceIn(0, colors.size - 1)

        Row(
            Modifier
                .width(cell * colors.size)
                .height(cell)
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        val i = (o.x / cellPx).toInt()
                        if (i in 0 until count) tap(i)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { o ->
                            val i = (o.x / cellPx).toInt()
                            if (i in 0 until count) {
                                from = i
                                dragX = o.x
                            }
                        },
                        onDragEnd = {
                            val t = (dragX / cellPx).toInt().coerceIn(0, count - 1)
                            if (from >= 0 && t != from) swap(from, t)
                            from = -1
                        },
                        onDragCancel = { from = -1 },
                        onDrag = { change, delta ->
                            change.consume()
                            dragX += delta.x
                        }
                    )
                }
        ) {
            colors.forEachIndexed { i, col ->
                val lifted = i == from
                val aimed = i == target && target != from
                Box(Modifier.size(cell).zIndex(if (lifted) 1f else 0f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .then(
                                if (lifted) Modifier
                                    .offset { IntOffset((dragX - i * cellPx - cellPx / 2f).roundToInt(), -6.dp.roundToPx()) }
                                    .graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }
                                else Modifier
                            )
                            .size(if (aimed) dot + 4.dp else dot)
                            .clip(CircleShape)
                            .background(col)
                            .border(if (aimed) 2.dp else 1.dp, if (aimed) Neu.accent else Neu.lineStrong, CircleShape)
                    )
                }
            }
        }
    }
}

// ───────────────────────── образец ─────────────────────────

/** Упрощённый макет экрана плеера в цветах черновика. Настоящий вид (волна, рамка, картинки) появляется после «Сохранить». */
@Composable
private fun ThemePreview(c: Colorway, look: LookSet, title: String) {
    val shape = RoundedCornerShape(20.dp)
    CompositionLocalProvider(LocalTextFx provides TextFx.PLAIN) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(shape)
                .background(c.bg)
                .border(1.dp, c.lineStrong, shape)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(78.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.verticalGradient(listOf(c.artTop, c.artBottom)))
                        .border(1.dp, c.line, RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title.ifEmpty { "Название" }, color = c.text, fontSize = 20.sp,
                        fontFamily = Look.familyOf(look.font), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text("Исполнитель · Альбом", color = c.textDim, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    Text("Перевод: текущая строка", color = c.trActive, fontSize = 12.sp, maxLines = 1)
                    Text("Перевод: другие строки", color = c.trIdle, fontSize = 12.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Canvas(Modifier.fillMaxWidth().height(40.dp)) { drawPreviewWave(c) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("1:12", color = c.text, fontSize = 11.sp)
                Text("3:48", color = c.textDim, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewIcon(Icons.Rounded.Shuffle, 22.dp, c, 0.62f)
                PreviewIcon(Icons.Rounded.SkipPrevious, 28.dp, c)
                Box(
                    Modifier
                        .size(width = 64.dp, height = 40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, c.accent2.copy(alpha = 0.75f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) { PreviewIcon(Icons.Rounded.PlayArrow, 26.dp, c) }
                PreviewIcon(Icons.Rounded.SkipNext, 28.dp, c)
                PreviewIcon(Icons.Rounded.Repeat, 22.dp, c, 0.62f)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.inset)
                        .border(1.dp, c.lineSoft, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) { Text("Поиск", color = c.textFaint, fontSize = 12.sp) }
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(c.tile))
                Canvas(Modifier.width(64.dp).height(20.dp)) {
                    val y = size.height / 2f
                    val x = size.width * 0.6f
                    drawLine(c.track, Offset(0f, y), Offset(size.width, y), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(c.knob, 8.dp.toPx(), Offset(x, y))
                    drawCircle(c.lineStrong, 8.dp.toPx(), Offset(x, y), style = Stroke(1.dp.toPx()))
                }
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.danger))
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Brush.horizontalGradient(c.stripe)))
        }
    }
}

@Composable
private fun PreviewIcon(icon: ImageVector, size: Dp, c: Colorway, alpha: Float = 1f) {
    Box(Modifier.size(size)) {
        Icon(icon, null, tint = c.accent2.copy(alpha = 0.85f * alpha), modifier = Modifier.size(size).offset(2.dp, 2.dp))
        Icon(icon, null, tint = c.accent.copy(alpha = alpha), modifier = Modifier.size(size))
    }
}

private fun echoAt(list: List<Color>, t: Float): Color {
    val x = t.coerceIn(0f, 1f) * (list.size - 1)
    val i = x.toInt().coerceAtMost(list.size - 2)
    return lerp(list[i], list[i + 1], x - i)
}

private fun DrawScope.drawPreviewWave(c: Colorway) {
    val n = 52
    val step = size.width / n
    val cy = size.height / 2f
    val head = 0.36f
    for (i in 0 until n) {
        val f = (i + 0.5f) / n
        val amp = 0.2f + 0.8f * abs(sin(i * 0.55f) * cos(i * 0.17f + 0.6f))
        val h = size.height * 0.9f * amp
        val col = if (f < head) c.ink else echoAt(c.echo, (f - head) / (1f - head))
        val x = i * step + step / 2f
        drawLine(col.copy(alpha = 0.92f), Offset(x, cy - h / 2f), Offset(x, cy + h / 2f), strokeWidth = step * 0.55f, cap = StrokeCap.Round)
    }
    drawLine(c.ink, Offset(size.width * head, 0f), Offset(size.width * head, size.height), strokeWidth = 2.dp.toPx())
}

// ───────────────────────── выбор цвета ─────────────────────────

private fun hexOf(c: Color): String = "%06X".format(c.toArgb() and 0xFFFFFF)

private fun hsv(h: Float, s: Float, v: Float): Color = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

/** Квадрат «насыщенность и яркость», полоса оттенка и поле для кода (#RRGGBB). */
@Composable
private fun ColorPickerDialog(title: String, initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableStateOf(start[0]) }
    var sat by remember { mutableStateOf(start[1]) }
    var bri by remember { mutableStateOf(start[2]) }
    var changed by remember { mutableStateOf(false) }
    var hex by remember { mutableStateOf(hexOf(initial)) }
    val now = hsv(hue, sat, bri)

    fun touched() {
        changed = true
        hex = hexOf(hsv(hue, sat, bri))
    }
    fun setSv(fx: Float, fy: Float) {
        sat = fx.coerceIn(0f, 1f)
        bri = 1f - fy.coerceIn(0f, 1f)
        touched()
    }
    fun setHue(fx: Float) {
        hue = (fx.coerceIn(0f, 1f) * 360f).coerceIn(0f, 359.9f)
        touched()
    }

    NeuDialog(onDismiss) {
        Text(title, color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Neu.line, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTapGestures { o -> setSv(o.x / size.width, o.y / size.height) }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        setSv(change.position.x / size.width, change.position.y / size.height)
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, hsv(hue, 1f, 1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val p = Offset(sat * size.width, (1f - bri) * size.height)
                drawCircle(Color.Black.copy(alpha = 0.5f), 10.dp.toPx(), p, style = Stroke(1.dp.toPx()))
                drawCircle(Color.White, 9.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .pointerInput(Unit) {
                    detectTapGestures { o -> setHue(o.x / size.width) }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        setHue(change.position.x / size.width)
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.horizontalGradient((0..6).map { hsv(it * 60f, 1f, 1f) }))
                val r = 11.dp.toPx()
                val x = (hue / 360f * size.width).coerceIn(r, size.width - r)
                drawCircle(Color.White, r, Offset(x, size.height / 2f), style = Stroke(2.dp.toPx()))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(now).border(1.dp, Neu.lineStrong, CircleShape))
            Spacer(Modifier.width(8.dp))
            // прежний цвет: нажми, чтобы вернуть
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(initial)
                    .border(1.dp, Neu.lineStrong, CircleShape)
                    .clickable {
                        val a = FloatArray(3)
                        android.graphics.Color.colorToHSV(initial.toArgb(), a)
                        hue = a[0]
                        sat = a[1]
                        bri = a[2]
                        changed = false
                        hex = hexOf(initial)
                    }
            )
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.weight(1f).height(44.dp).neuInset(22.dp).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("#", color = Neu.textFaint, fontSize = 15.sp)
                    BasicTextField(
                        value = hex,
                        onValueChange = { t ->
                            val v = t.filter { ch -> ch in "0123456789abcdefABCDEF" }.take(6).uppercase()
                            hex = v
                            if (v.length == 6) {
                                val a = FloatArray(3)
                                android.graphics.Color.colorToHSV((0xFF000000L or v.toLong(16)).toInt(), a)
                                hue = a[0]
                                sat = a[1]
                                bri = a[2]
                                changed = true
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = FontFamily.Monospace),
                        cursorBrush = SolidColor(Neu.text),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Отмена", color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(10.dp))
            NeuPrimaryButton("Готово") { onPick(if (changed) now else initial) }
        }
    }
}
