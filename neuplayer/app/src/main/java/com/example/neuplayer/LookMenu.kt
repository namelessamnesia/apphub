package com.example.neuplayer

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

// ───────────────────────── меню «Оформление» ─────────────────────────
//
// Три вкладки вместо одного бесконечного списка:
//   «Темы»  — цвета: поиск, фильтр (тёмные / светлые / мои), семейства тем одной карточкой с кнопками вариантов;
//   «Вид»   — волна, громкость, стихия, текст, шрифт, обложка, эффект экрана: сворачиваемые разделы, в заголовке виден выбор;
//   «Ещё»   — тема по артисту, библиотека, виджет.
// Над вкладками всегда видна полоса «Сейчас»: имя включённой темы и, если она из семейства, кнопки её вариантов —
// варианты (Mayhem Оранж ⇄ Серая, Серебро Сталь ⇄ Завиток …) переключаются с любой вкладки одним нажатием.
// Глазок в заголовке сворачивает шторку до полосы «Сейчас»: видно плеер без затемнения, нажатие разворачивает обратно.

private val TABS = listOf("Темы", "Вид", "Ещё")

@Composable
fun LookSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ThemeStore.ensureLoaded(ctx)
    var tab by remember { mutableStateOf(0) }
    var peek by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    var menuFor by remember { mutableStateOf<Colorway?>(null) }   // меню темы (⋮ или долгое нажатие)
    var pickBase by remember { mutableStateOf(false) }            // «на чём основать новую тему»
    var editing by remember { mutableStateOf<ThemeDraft?>(null) } // открытый редактор
    var deleting by remember { mutableStateOf<Colorway?>(null) }
    var artistsOpen by remember { mutableStateOf(false) }         // список «артист → тема»
    var widgetFor by remember { mutableStateOf<WidgetOpt?>(null) } // выбор значения у настройки виджета

    val builtIn = ThemeFamilies.builtIn
    val mine = ThemeStore.custom.map { ThemeEntry(it.key, it.label, listOf(ThemeVariant(it, it.label))) }

    LaunchedEffect(tab) { scroll.scrollTo(0) }

    LkSheet(onDismiss = onDismiss, collapsed = peek, scroll = scroll, header = {
        LkTitle(peek) { peek = !peek }
        LkNow(builtIn + mine, ctx) { menuFor = it }
        if (!peek) LkTabs(tab) { tab = it }
    }) {
        when (tab) {
            0 -> LkThemesTab(ctx, builtIn, mine, onMenu = { menuFor = it }, onCreate = { pickBase = true })
            1 -> LkLookTab(ctx)
            else -> LkMoreTab(ctx, onArtists = { artistsOpen = true }, onWidget = { widgetFor = it })
        }
    }

    menuFor?.let { c ->
        NeuSheet(onDismiss = { menuFor = null }, title = c.label) {
            if (c.custom) SheetItem(Icons.Rounded.Edit, "Изменить") {
                menuFor = null
                editing = ThemeDraft(c, ThemeStore.bundleOf(c) ?: ThemeStore.currentLook(), false)
            }
            SheetItem(Icons.Rounded.Add, "Создать тему на её основе", sub = if (c.custom) null else "встроенные темы не меняются") {
                menuFor = null
                editing = ThemeDraft(ThemeStore.draftFrom(c), ThemeStore.lookFor(c), true)
            }
            if (c.custom) SheetItem(Icons.Rounded.Delete, "Удалить", danger = true) { menuFor = null; deleting = c }
        }
    }
    if (pickBase) {
        ThemeBasePicker(onDismiss = { pickBase = false }) { base ->
            pickBase = false
            editing = ThemeDraft(ThemeStore.draftFrom(base), ThemeStore.lookFor(base), true)
        }
    }
    deleting?.let { c ->
        ConfirmDialog("Удалить тему «${c.label}»?", "Удалить", { deleting = null }) {
            deleting = null
            val wasActive = Look.colors.key == c.key
            ThemeStore.delete(ctx, c.key)
            if (wasActive) {
                Look.chooseColors(ctx, Colorways.all.firstOrNull { it.key == c.baseKey } ?: Colorways.all.first { it.key == "esfeer" })
            }
        }
    }
    editing?.let { d -> ThemeEditor(d) { editing = null } }
    if (artistsOpen) ArtistThemesSheet { artistsOpen = false }
    widgetFor?.let { o ->
        NeuSheet(onDismiss = { widgetFor = null }, title = o.label) {
            val cur = Look.widget[o.key] ?: o.values.first().first
            o.values.forEach { (value, name) ->
                ChoiceRow(value == cur, { Look.setWidget(ctx, o, value); widgetFor = null }) {
                    Text(name, Modifier.weight(1f), color = Neu.text, fontSize = 15.sp)
                }
            }
        }
    }
}

// ───────────────────────── каркас: шторка с неподвижной шапкой ─────────────────────────

/** Как [NeuSheet], но заголовок, полоса «Сейчас» и вкладки стоят на месте, а прокручивается только содержимое. */
@Composable
private fun LkSheet(
    onDismiss: () -> Unit,
    collapsed: Boolean,
    scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val none = remember { MutableInteractionSource() }
        // свёрнутая шторка не затемняет плеер, чтобы цвета были настоящими
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val baseDim = remember(window) { window?.attributes?.dimAmount ?: 0.6f }
        SideEffect { window?.setDimAmount(if (collapsed) 0f else baseDim) }
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = none, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .then(if (collapsed) Modifier else Modifier.fillMaxHeight(0.82f))
                    .clip(RoundedCornerShape(24.dp))
                    .background(Neu.surface)
                    .border(1.dp, Neu.line, RoundedCornerShape(24.dp))
                    .clickable(interactionSource = none, indication = null) { },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(36.dp).height(3.dp).clip(CircleShape).background(Echo.brush))
                header()
                if (!collapsed) {
                    Column(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) { content() }
                }
            }
        }
    }
}

@Composable
private fun LkTitle(peek: Boolean, onPeek: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 2.dp), contentAlignment = Alignment.Center) {
        Text(
            "ОФОРМЛЕНИЕ",
            color = Neu.textDim,
            fontFamily = Look.display,
            fontSize = Look.size(11f, 10f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            maxLines = 1
        )
        IconButton(onClick = onPeek, modifier = Modifier.align(Alignment.CenterEnd).size(44.dp)) {
            Icon(
                if (peek) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.Visibility,
                contentDescription = if (peek) "Развернуть" else "Посмотреть плеер",
                tint = Neu.textDim,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** «Сейчас»: имя включённой темы и, если она из семейства, кнопки вариантов. Видна на любой вкладке. */
@Composable
private fun LkNow(entries: List<ThemeEntry>, ctx: Context, onMenu: (Colorway) -> Unit) {
    val entry = ThemeFamilies.current(entries)
    val cur = Look.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("СЕЙЧАС", color = Neu.textFaint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text(entry?.label ?: cur.label, color = Neu.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Swatch(cur)
        }
        if (entry != null && entry.isFamily) {
            Spacer(Modifier.height(4.dp))
            LkChips(entry, ctx, onMenu)
        }
    }
}

@Composable
private fun LkTabs(tab: Int, onTab: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        TABS.forEachIndexed { i, name ->
            val on = i == tab
            Column(
                Modifier
                    .weight(1f)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTab(i) }
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    name, color = if (on) Neu.text else Neu.textDim, fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.width(28.dp).height(2.dp).clip(CircleShape)
                        .then(if (on) Modifier.background(Echo.brush) else Modifier)
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Neu.lineSoft))
}

// ───────────────────────── вкладка «Темы» ─────────────────────────

@Composable
private fun ColumnScope.LkThemesTab(
    ctx: Context,
    builtIn: List<ThemeEntry>,
    mine: List<ThemeEntry>,
    onMenu: (Colorway) -> Unit,
    onCreate: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 все, 1 тёмные, 2 светлые, 3 мои

    LkSearch(query) { query = it }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("Все", "Тёмные", "Светлые", "Мои").forEachIndexed { i, name -> LkPill(name, filter == i, onClick = { filter = i }) }
        LkPill("+ Создать тему", false, onClick = onCreate)
    }

    val q = query.trim().normalized()
    val fits = { e: ThemeEntry ->
        (q.isEmpty() || e.search.contains(q)) && when (filter) {
            1 -> e.dark
            2 -> e.light
            else -> true
        }
    }
    val myShown = if (filter == 0 || filter == 3) mine.filter { fits(it) } else emptyList()
    val builtShown = if (filter == 3) emptyList() else builtIn.filter { fits(it) }

    if (myShown.isNotEmpty()) {
        SheetSection("Мои темы")
        myShown.forEach { LkCard(it, ctx, onMenu) }
    }
    if (builtShown.isNotEmpty()) {
        SheetSection(if (myShown.isEmpty()) "Темы" else "Встроенные темы")
        builtShown.forEach { LkCard(it, ctx, onMenu) }
    }
    if (myShown.isEmpty() && builtShown.isEmpty()) {
        Text(
            if (filter == 3 && q.isEmpty()) "Своих тем пока нет. Нажми «Создать тему»: с чистого листа или на основе любой."
            else "Ничего не нашлось",
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
            color = Neu.textFaint, fontSize = 13.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LkSearch(value: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(42.dp)
            .neuInset(21.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = Neu.textFaint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Найти тему", color = Neu.textFaint, fontSize = 14.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Neu.text, fontSize = 15.sp, fontFamily = Look.body),
                cursorBrush = SolidColor(Neu.text),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(Icons.Rounded.Close, "Очистить", tint = Neu.textDim, modifier = Modifier.size(18.dp).clickable { onChange("") })
        }
    }
}

/** Карточка темы: имя, образец цветов, меню ⋮ и, у семейства, кнопки вариантов. */
@Composable
private fun LkCard(entry: ThemeEntry, ctx: Context, onMenu: (Colorway) -> Unit) {
    val active = entry.variants.any { ThemeFamilies.isSelected(it) }
    val shown = ThemeFamilies.shown(ctx, entry)
    val shape = RoundedCornerShape(16.dp)
    val tapNow by rememberUpdatedState { ThemeFamilies.tap(ctx, entry) }
    val menuNow by rememberUpdatedState { onMenu(shown.colors) }
    val c = entry.variants.first().colors
    val sub = when {
        entry.key == "elements" -> "${entry.variants.size} стихий: волна, громкость и рука"
        entry.isFamily -> ThemeFamilies.countLabel(entry.variants.size)
        c.custom -> {
            val from = Colorways.all.firstOrNull { it.key == c.baseKey }?.label
            if (from == null) "своя тема" else "своя, на основе «$from»"
        }
        c.light -> "светлая"
        else -> "тёмная"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(shape)
            .border(1.dp, Neu.lineSoft, shape)
            .then(if (active) Modifier.neuBrackets() else Modifier)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .pointerInput(entry.key) { detectTapGestures(onTap = { tapNow() }, onLongPress = { menuNow() }) }
                .padding(start = 14.dp, end = 2.dp, top = 6.dp, bottom = if (entry.isFamily) 2.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.label, color = Neu.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = Neu.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Swatch(shown.colors)
            IconButton(onClick = { menuNow() }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.MoreVert, "Меню темы", tint = Neu.textFaint, modifier = Modifier.size(20.dp))
            }
        }
        if (entry.isFamily) {
            LkChips(entry, ctx, onMenu, Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp))
        }
    }
}

/** Кнопки вариантов семейства. Два-три — делят ширину поровну (как переключатель), больше — прокручиваются. */
@Composable
private fun LkChips(entry: ThemeEntry, ctx: Context, onMenu: (Colorway) -> Unit, modifier: Modifier = Modifier) {
    val fill = entry.variants.size <= 3
    Row(
        modifier.fillMaxWidth().then(if (fill) Modifier else Modifier.horizontalScroll(rememberScrollState())),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        entry.variants.forEach { v ->
            LkPill(
                v.short, ThemeFamilies.isSelected(v),
                dot = v.colors,
                modifier = if (fill) Modifier.weight(1f) else Modifier,
                onClick = { ThemeFamilies.apply(ctx, entry, v) },
                onLong = { onMenu(v.colors) }
            )
        }
    }
}

/** Кнопка-«таблетка»: фильтр или вариант темы (с цветным кружком: фон темы и её главный цвет). */
@Composable
private fun LkPill(
    label: String,
    on: Boolean,
    dot: Colorway? = null,
    modifier: Modifier = Modifier,
    onLong: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    val shape = RoundedCornerShape(17.dp)
    Row(
        modifier
            .height(34.dp)
            .clip(shape)
            .background(if (on) Neu.accent.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.dp, if (on) Neu.accent.copy(alpha = 0.8f) else Neu.lineStrong, shape)
            .pointerInput(label) { detectTapGestures(onTap = { click() }, onLongPress = { long?.invoke() }) }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (dot != null) {
            Box(
                Modifier.size(16.dp).clip(CircleShape).background(dot.bg).border(1.dp, Neu.lineStrong, CircleShape),
                contentAlignment = Alignment.Center
            ) { Box(Modifier.size(7.dp).clip(CircleShape).background(dot.accent)) }
            Spacer(Modifier.width(7.dp))
        }
        Text(
            label, color = if (on) Neu.text else Neu.textDim, fontSize = 13.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

// ───────────────────────── вкладка «Вид» ─────────────────────────

@Composable
private fun ColumnScope.LkLookTab(ctx: Context) {
    var unfolded by remember { mutableStateOf<String?>(null) }

    // набор вида, который идёт с темой; если что-то меняли по отдельности — можно вернуть
    val bundle = ThemeStore.bundleOf(Look.colors)
    val differs = bundle != null &&
        (bundle.wave != Look.wave || bundle.volume != Look.volume || bundle.textFx != Look.textFx || bundle.font != Look.font)
    if (bundle != null && differs) {
        SheetItem(Icons.Rounded.Restore, "Вернуть вид темы", sub = "волна, громкость, текст и шрифт — как в «${Look.colors.label}»") {
            Look.applySet(ctx, bundle)
        }
        LkDivider()
    }

    LkFold("wave", "Волна-перемотка", Look.wave.label, unfolded, { unfolded = it }) {
        LkNote(Look.wave.note)
        LkGrid(WaveStyle.entries, 2, { it == Look.wave }, { it.label }, { Look.chooseWave(ctx, it) }) { w ->
            Canvas(Modifier.width(96.dp).height(40.dp)) {
                if (w == WaveStyle.ECHO) drawEchoPreview(demoWave)
                else drawWaveFx(w, demoWave, 0.5f, 0.65f, 0f, false)
            }
        }
    }
    LkFold("volume", "Громкость на экране плеера", Look.volume.label, unfolded, { unfolded = it }) {
        LkNote(Look.volume.note)
        LkGrid(VolStyle.entries, 3, { it == Look.volume }, { it.label }, { Look.chooseVolume(ctx, it) }) { v ->
            if (v != VolStyle.NONE) Canvas(Modifier.width(34.dp).height(52.dp)) { drawVolume(v, 0.62f) }
            else Box(Modifier.size(34.dp, 52.dp))
        }
    }
    val elementOn = Look.wave == WaveStyle.ELEMENT || Look.volume == VolStyle.ELEMENT
    LkFold("element", "Стихия — волна, громкость и рука", if (elementOn) Look.element.label else "не включена", unfolded, { unfolded = it }) {
        LkNote(Look.element.note)
        LkGrid(Element.entries, 3, { it == Look.element && elementOn }, { it.label }, { Look.chooseElement(ctx, it) }) { e ->
            Canvas(Modifier.width(34.dp).height(60.dp)) { elementPreview(e) }
        }
    }
    LkFold("text", "Текст", Look.textFx.label, unfolded, { unfolded = it }) {
        TextFx.entries.forEach { f ->
            ChoiceRow(f == Look.textFx, { Look.chooseTextFx(ctx, f) }) {
                Column(Modifier.weight(1f)) {
                    // образец рисуется самим эффектом
                    CompositionLocalProvider(LocalTextFx provides f) {
                        Text(f.label, color = Neu.text, fontSize = 22.sp, fontFamily = Look.display)
                    }
                    Text(f.note, color = Neu.textDim, fontSize = 12.sp)
                }
            }
        }
    }
    LkFold("font", "Шрифт", Look.font.label, unfolded, { unfolded = it }) {
        AppFont.entries.forEach { f ->
            ChoiceRow(f == Look.font, { Look.chooseFont(ctx, f) }) {
                Column(Modifier.weight(1f)) {
                    Text(f.label, color = Neu.text, fontSize = 17.sp, fontFamily = Look.familyOf(f))
                    Text(f.note, color = Neu.textDim, fontSize = 12.sp)
                }
            }
        }
    }
    val anyDisc = Look.disc || Look.libAlbums > 0 || Look.libPlaylists > 0 || Look.libArtists > 0
    val coverNow = listOfNotNull(
        "диск".takeIf { Look.disc },
        "уголки".takeIf { Look.brackets },
        "картинки темы".takeIf { Look.themeCovers && RandomCover.hasOwn(Look.colors.fx) }
    ).joinToString(", ").ifEmpty { "без украшений" }
    LkFold("cover", "Обложка", coverNow, unfolded, { unfolded = it }) {
        SheetToggle("Диск в кейсе", checked = Look.disc) { Look.toggleDisc(ctx, "disc") }
        if (Look.disc) SheetToggle("Вращение диска", checked = Look.spin) { Look.toggleDisc(ctx, "disc_spin") }
        if (anyDisc) SheetToggle("Цветной пластик", checked = Look.tinted) { Look.toggleDisc(ctx, "disc_tint") }
        if (RandomCover.hasOwn(Look.colors.fx)) {
            SheetToggle("Картинки темы", sub = "для треков без обложки; выкл — общие", checked = Look.themeCovers) { Look.toggleThemeCovers(ctx) }
        }
        if (Look.colors.fx == BRAVA) {
            SheetToggle("Дым и пузырьки", sub = "поверх экрана, густеют на громких местах трека", checked = Look.bravaSmoke) { Look.toggleBravaSmoke(ctx) }
        }
        SheetToggle("Уголки камеры", checked = Look.brackets) { Look.toggleBrackets(ctx) }
    }
    LkFold("screenfx", "Эффект поверх экрана", Look.screenFx.label, unfolded, { unfolded = it }) {
        LkNote(
            if (android.os.Build.VERSION.SDK_INT >= 33) "Работают поверх всего приложения; окна и шторки не затрагивают, поэтому в самом меню эффект не виден"
            else "На Android ниже 13 — упрощённая версия: без настоящей пикселизации и палитры"
        )
        ScreenFx.entries.forEach { f ->
            ChoiceRow(f == Look.screenFx, { Look.chooseScreenFx(ctx, f) }) {
                Column(Modifier.weight(1f)) {
                    Text(f.label, color = Neu.text, fontSize = 15.sp)
                    Text(f.note, color = Neu.textDim, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Сворачиваемый раздел: в заголовке — что выбрано сейчас; открыт всегда только один. */
@Composable
private fun LkFold(
    id: String,
    title: String,
    value: String,
    unfolded: String?,
    onOpen: (String?) -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    val isOpen = unfolded == id
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpen(if (isOpen) null else id) }.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Neu.text, fontSize = 15.sp)
                Text(value, color = Neu.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Neu.textDim)
        }
        if (isOpen) {
            body()
            Spacer(Modifier.height(6.dp))
        }
        LkDivider()
    }
}

@Composable
private fun LkDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp).background(Neu.lineSoft))
}

@Composable
private fun LkNote(text: String) {
    if (text.isEmpty()) return
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), color = Neu.textFaint, fontSize = 11.sp)
}

/** Сетка образцов в [cols] столбцов: нажать — выбрать; у выбранного угловые скобки. */
@Composable
private fun <T> LkGrid(
    items: List<T>,
    cols: Int,
    selected: (T) -> Boolean,
    label: (T) -> String,
    onPick: (T) -> Unit,
    preview: @Composable (T) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        items.chunked(cols).forEach { rowItems ->
            Row(Modifier.fillMaxWidth()) {
                rowItems.forEach { item ->
                    Box(Modifier.weight(1f)) { LkTile(selected(item), label(item), { onPick(item) }) { preview(item) } }
                }
                repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun LkTile(selected: Boolean, label: String, onClick: () -> Unit, preview: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.neuBrackets() else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        preview()
        Spacer(Modifier.height(4.dp))
        Text(
            label, color = if (selected) Neu.text else Neu.textDim, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

// ───────────────────────── вкладка «Ещё» ─────────────────────────

@Composable
private fun ColumnScope.LkMoreTab(ctx: Context, onArtists: () -> Unit, onWidget: (WidgetOpt) -> Unit) {
    ArtistThemeSection(onArtists)
    SheetSection("Библиотека — нажимай, чтобы менять")
    LibDiscToggles()
    SheetSection("Виджет")
    WidgetOpt.entries.forEach { o ->
        val v = Look.widget[o.key] ?: o.values.first().first
        val many = o.values.size > 6 // с длинным списком (волна) по кругу листать неудобно — открываем список
        ChoiceRow(false, { if (many) onWidget(o) else Look.cycleWidget(ctx, o) }) {
            Text(o.label, Modifier.weight(1f), color = Neu.text, fontSize = 15.sp)
            Text(o.values.firstOrNull { it.first == v }?.second.orEmpty(), color = Neu.textDim, fontSize = 13.sp)
            if (many) Icon(Icons.Rounded.ExpandMore, null, tint = Neu.textFaint, modifier = Modifier.size(18.dp))
        }
    }
}
