package com.fourhand.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fourhand.app.AppViewModel
import com.fourhand.app.analysis.Pt
import com.fourhand.app.analysis.traceResult
import com.fourhand.app.analysis.traceTemplate
import com.fourhand.app.data.Entry
import java.util.UUID
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun InkScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val arg by vm.arg.collectAsState()
    val content = state.content ?: return
    val p = state.snap.profile
    val keys = remember(content) { content.letters.flatMap { listOf("ru.lower." + it.lower, "ru.upper." + it.upper) }.filter { it in content.glyphs } }
    var index by remember { mutableIntStateOf(keys.indexOf(arg).coerceAtLeast(0)) }
    val id = keys.getOrNull(index)
    if (id == null) { BackHeader("Схемы недоступны", { vm.back() }); return }
    val glyph = content.glyphs.getValue(id)
    val target = remember(id, p.slant) { glyph.traceTemplate(p.slant) }
    val ink = remember(id) { mutableStateListOf<List<Pt>>() }
    val live = remember(id) { mutableStateListOf<Pt>() }
    var guide by remember { mutableStateOf(true) }
    var pen by remember { mutableIntStateOf(0) }
    var saved by remember(id) { mutableStateOf(false) }
    var demo by remember { mutableStateOf(false) }
    val copy = ink.toList()
    val evaluated by produceState<Pair<List<List<Pt>>, com.fourhand.app.analysis.TraceResult?>?>(null, copy, id, p.difficulty) {
        value = null
        if (copy.isNotEmpty()) value = copy to withContext(Dispatchers.Default) { traceResult(target, copy, p.difficulty) }
    }
    DisposableEffect(Unit) { vm.startTimer(); onDispose { vm.leaveTimed() } }
    val scroll = rememberScrollState()
    LaunchedEffect(id) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BackHeader("Обводка • " + id.substringAfterLast('.'), { vm.back() }) {
            Tag("${index + 1} / ${keys.size}")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("← Назад", Modifier.weight(1f)) { index = (index + keys.size - 1) % keys.size }
            SecondaryButton("Далее →", Modifier.weight(1f)) { index = (index + 1) % keys.size }
        }
        Chips(listOf("Ручка", "Кисть", "Перо 45°"), pen) { pen = it }
        Txt(if (guide) "Ведите пальцем или стилусом от цветной точки. Для прокрутки коснитесь края экрана."
            else "Напишите букву по памяти. Включите контур для сравнения.", 13, C.muted)
        Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Canvas(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(22.dp)).background(C.bg1)
                .semantics { contentDescription = "Поле для буквы " + id.substringAfterLast('.') }
                .pointerInput(id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (ink.size >= 20) return@awaitEachGesture
                        down.consume()
                        live.clear()
                        fun point(pos: Offset) = Pt((pos.x * 180 / size.width).coerceIn(0f, 180f),
                            (pos.y * 180 / size.height).coerceIn(0f, 180f))
                        live.add(point(down.position))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            val a = live.last(); val b = point(change.position)
                            if (live.size < 1800 && hypot(b.x-a.x,b.y-a.y) > .35f) live.add(b)
                            change.consume()
                            if (!change.pressed) {
                                ink.add(live.toList())
                                saved = false
                                break
                            }
                        }
                        live.clear()
                    }
                }) {
                val u = size.width / 180f
                fun screen(pt: Pt) = Offset(pt.x*u, pt.y*u)
                for (i in 1..8) drawLine(C.muted.copy(alpha = .16f), Offset(0f,i*20*u), Offset(size.width,i*20*u))
                if (guide) target.forEach { penStroke(it.map(::screen), "fine", C.muted.copy(alpha = .42f), 1.55f*u) }
                (ink.toList() + listOf(live.toList())).forEach { line ->
                    if (line.size == 1) drawCircle(C.accent, 2.5f*u, screen(line[0]))
                    else penStroke(line.map(::screen), listOf("fine","brush","broad45")[pen], C.accent, u)
                }
                if (guide) target.getOrNull(ink.size)?.let { next ->
                    val start = screen(next.first())
                    drawCircle(C.gold, 4.2f*u, start)
                    val end = next.firstOrNull { (screen(it)-start).getDistance() >= 13f*u }
                    if (p.hints && end != null && live.isEmpty()) {
                        val tip = screen(end)
                        val dir = (tip-start) / (tip-start).getDistance()
                        val side = Offset(-dir.y,dir.x) * (2.7f*u)
                        val base = tip - dir * (4f*u)
                        drawLine(C.gold, start, tip, 1.8f*u)
                        drawLine(C.gold, base+side, tip, 1.8f*u)
                        drawLine(C.gold, base-side, tip, 1.8f*u)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Отменить", Modifier.weight(1f), ink.isNotEmpty()) { ink.removeAt(ink.lastIndex); saved = false }
            SecondaryButton("Очистить", Modifier.weight(1f), ink.isNotEmpty()) { ink.clear(); saved = false }
        }
        if (ink.size >= 20) Txt("Достигнут лимит в 20 штрихов. Очистите поле для новой попытки.", 13, C.muted)
        Chips(listOf("По контуру", "По памяти"), if (guide) 0 else 1) { guide = it == 0 }
        evaluated?.takeIf { it.first == copy }?.second?.let { r ->
            MetricBar("Покрыто образца", r.coverage, "Доля контура рядом с вашей линией")
            MetricBar("В пределах контура", r.precision, "Доля вашей линии рядом с образцом")
            val summary = "Штрихов: ${r.count} из ${r.expected}. ${r.advice}"
            Txt(summary, 15, C.accent)
            PrimaryButton(if (saved) "В журнале ✓" else "Записать результат", enabled = !saved) {
                if (!saved) {
                    val note = "Покрытие ${r.coverage}% • в пределах контура ${r.precision}%\n$summary"
                    vm.addEntry(Entry(UUID.randomUUID().toString(), System.currentTimeMillis(),
                        "game:ink:$id", "GLYPH", 2, 0, emptyMap(), emptyList(), "", note,
                        traceCoverage = r.coverage, tracePrecision = r.precision), false)
                    saved = true
                }
            }
        }
        SecondaryButton(if (demo) "Свернуть показ" else "Показать порядок штрихов") { demo = !demo }
        if (demo) GlyphView(glyph, p.slant.toFloat(), p.anim, Modifier.fillMaxWidth().height(180.dp), p.pace)
        Section("Перейти к букве")
        keys.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { key ->
                    SecondaryButton(key.substringAfterLast('.'), Modifier.weight(1f)) { index = keys.indexOf(key) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
