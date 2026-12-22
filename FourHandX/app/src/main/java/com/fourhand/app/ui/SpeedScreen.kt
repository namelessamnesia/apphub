package com.fourhand.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fourhand.app.AppViewModel
import com.fourhand.app.data.Entry
import java.util.UUID
import kotlinx.coroutines.delay

private const val COPY = "За окном светлеет небо. Сад ещё хранит ночную тишину. " +
    "На дорожке блестит вода, и маленькая птица ищет зёрна под скамейкой. " +
    "Я открываю тетрадь, ставлю дату и пишу письмо. " +
    "Скоро придёт весна, на ветках появятся листья, а через реку снова пустят лодки. " +
    "Тогда мы выберем ясный день и отправимся на дальний берег."

@Composable
fun KeepAwake(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        val before = view.keepScreenOn
        if (active) view.keepScreenOn = true
        onDispose { if (active) view.keepScreenOn = before }
    }
}

/** The same text and the same minute make repeated measurements comparable. */
@Composable
fun SpeedScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    var fresh by remember { mutableStateOf(false) }
    var seed by remember { mutableLongStateOf(System.nanoTime()) }
    val trial = if (fresh) "game:fresh" else "game:speed"
    val records = remember(state.snap.entries,trial) { state.snap.entries.filter { it.lessonId == trial } }
    val scores = remember(records) { records.mapNotNull { it.readableWords }.take(10).reversed() }
    val passage = remember(seed,fresh) { if (fresh) com.fourhand.app.freshText(state.content,seed,55) else COPY }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var left by remember { mutableIntStateOf(60) }
    var running by remember { mutableStateOf(false) }
    var interrupted by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var last by remember { mutableIntStateOf(0) }
    var errors by remember { mutableIntStateOf(0) }
    var skipped by remember { mutableIntStateOf(0) }
    val words = remember(passage) { passage.split(Regex("\\s+")) }
    val scroll = rememberScrollState()
    val view = LocalView.current
    KeepAwake(running)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && running) {
                running = false
                interrupted = true
                left = 60
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        scroll.scrollTo(0)
        val start = SystemClock.elapsedRealtime()
        while (running && left > 0) {
            delay(100)
            left = (60 - ((SystemClock.elapsedRealtime()-start)/1000).toInt()).coerceAtLeast(0)
        }
        if (left == 0) {
            running = false
            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            scroll.scrollTo(0)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BackHeader("Минута письма", { vm.back() })
        if (left > 0) {
            if (!running) {
                Chips(listOf("Постоянный текст","Новый текст"),if (fresh) 1 else 0) {
                    fresh = it == 1; seed = System.nanoTime()
                }
                Txt("За 60 секунд перепишите на бумагу столько слов, сколько успеете. Пишите по порядку. Засчитывайте только полностью написанные и разборчивые слова.", 15)
                if (interrupted) Txt("Попытка прервана. Для сравнения нужна полная минута.", 14, C.gold)
                PrimaryButton("Старт • 60 секунд") { running = true; interrupted = false }
            } else Txt("Осталось $left с", 26, C.accent, FontWeight.Bold)
            Glass(Modifier.fillMaxWidth()) { Txt(if (fresh && !running) "Новый отрывок откроется при запуске. Результаты разных режимов хранятся отдельно." else passage, 19, modifier = Modifier.padding(18.dp)) }
            if (running) SecondaryButton("Остановить без записи") { running = false; left = 60 }
        } else if (!saved) {
            Txt("Стоп. Отметьте последнее целое слово", 20, weight = FontWeight.SemiBold)
            Txt("Ниже укажите, сколько слов пропущено или не удалось прочитать.", 14, C.muted)
            words.chunked(3).forEachIndexed { group, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEachIndexed { col, word ->
                        val index = group * 3 + col + 1
                        Glass(Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                            tint = if (last >= index) C.accent.copy(alpha = .14f) else C.glass,
                            onClick = { last = index; errors = 0; skipped = 0 }) {
                            Txt(if (last == index) "✓ $word" else word, 14, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }
            if (last > 0) {
                Txt("Не получилось прочесть • ${errors-skipped}", 15)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("−1", Modifier.weight(1f), errors > skipped) { errors-- }
                    SecondaryButton("+1", Modifier.weight(1f), errors < last) { errors++ }
                }
                Txt("Пропущено • $skipped", 15)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Убрать пропуск",Modifier.weight(1f),skipped > 0) { skipped--; errors-- }
                    SecondaryButton("Пропуск",Modifier.weight(1f),errors < last) { skipped++; errors++ }
                }
                PrimaryButton("Сохранить • ${last-errors} слов/мин") {
                    if (!saved) {
                        saved = true
                        val note = "За минуту пройдено слов: $last. Пропущено: $skipped. Не читается: ${errors-skipped}. Итог: ${last-errors} слов/мин."
                        vm.addEntry(Entry(UUID.randomUUID().toString(), System.currentTimeMillis(), trial, "SPEED",
                            0, 60, emptyMap(), emptyList(), "", note, readableWords = last-errors,attempted = last,skipped = skipped,detail = passage.take(700)), false)
                    }
                }
            }
        } else {
            LaunchedEffect(Unit) { scroll.scrollTo(0) }
            Txt("${last-errors} слов/мин", 28, C.accent, FontWeight.Bold)
            Txt(if (errors > 0) "Выпишите трудные слова медленно. При следующем замере сохраните ясные окончания."
                else "Повторите замер через несколько дней на той же бумаге.", 16)
            SecondaryButton("Ещё одна попытка") { left = 60; last = 0; errors = 0; skipped = 0; seed = System.nanoTime(); saved = false }
        }
        if (!running && scores.isNotEmpty()) {
            Section("Разборчивые слова в минуту")
            Txt("Последний замер • ${scores.last()}    Лучший • ${scores.maxOrNull()}", 15)
            Bars(scores.map { it.toFloat() }, scores.map { it.toString() }, Modifier.fillMaxWidth())
            Txt(com.fourhand.app.paceAdvice(records),14,C.accent)
            Txt("Подсчёт по вашей отметке. Повторное чтение одного и того же текста может влиять на скорость.", 13, C.muted)
        }
        Spacer(Modifier.height(20.dp))
    }
}
