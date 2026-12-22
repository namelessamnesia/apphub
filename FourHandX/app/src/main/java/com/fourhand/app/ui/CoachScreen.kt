package com.fourhand.app.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fourhand.app.*
import com.fourhand.app.data.Workout
import kotlinx.coroutines.delay

private fun clock(seconds: Int) = "%02d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun WritingField(value: String, prompt: String, single: Boolean = false, onEdit: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().background(C.text.copy(alpha = .06f), RoundedCornerShape(14.dp)).padding(14.dp)) {
        if (value.isEmpty()) Txt(prompt, 15, C.muted)
        BasicTextField(value, onEdit, Modifier.fillMaxWidth(), singleLine = single,
            textStyle = TextStyle(color = C.text, fontSize = (16 * C.scale).sp),
            cursorBrush = SolidColor(C.accent))
    }
}

@Composable
fun CoachScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val snapshot = state.snap
    val workout = snapshot.workout
    var confirm by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val suggestion = remember(snapshot) { recommend(snapshot, todayEpoch()) }
    val p = snapshot.profile
    var choice by remember { mutableStateOf(suggestion.drill) }
    val scroll = rememberScrollState()
    LaunchedEffect(workout?.stage, finished) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BackHeader("Тренировка", { vm.back() })
        if (finished) {
            val e = snapshot.entries.firstOrNull { it.lessonId.startsWith("game:coach:") }
            Txt("Готово!", 30, weight = FontWeight.Bold)
            if (e != null) {
                Txt("Активное время • " + clock(e.sec), 15, C.accent)
                Txt(e.note, 16)
            }
            PrimaryButton("На главную") { vm.go(Screen.HOME) }
            SecondaryButton("Открыть журнал") { vm.go(Screen.MYHAND) }
        } else if (workout == null) {
            Txt(choice.title, 27, weight = FontWeight.SemiBold)
            SampleText(choice.line, choice.font, 30, Modifier.fillMaxWidth(), C.accent)
            Txt(if (choice == suggestion.drill) suggestion.reason else "Ваш выбор", 14, C.muted)
            Chips(durations.map { "$it мин" }, durations.indexOf(p.sessionMin)) { i ->
                vm.setProfile { it.copy(sessionMin = durations[i]) }
            }
            Chips(listOf("С опорой", "Обычно", "По памяти"), p.difficulty) { i -> vm.setProfile { it.copy(difficulty = i) } }
            Txt("Приготовьте лист и ручку. В каждом из четырёх этапов можно поставить таймер на паузу или закончить раньше.", 14, C.muted)
            PrimaryButton("Начать • ${p.sessionMin} мин") { vm.newWorkout(choice.id) }
            SecondaryButton("Сделать пропись PDF") { vm.go(Screen.SHEET, choice.words + "\n" + choice.line) }
            Section("Выбрать тему")
            drills.forEach { drill ->
                ChoiceCard(drill.title, drill == choice) { choice = drill }
            }
            PrimaryButton("Начать • ${choice.title}") { vm.newWorkout(choice.id) }
        } else {
            val drill = drills.first { it.id == workout.topic }
            if (workout.stage < 4) {
                TimedRound(vm, drill, workout, confirm)
            } else {
                var rating by remember { mutableStateOf(-1) }
                var note by remember { mutableStateOf("") }
                Txt("Сравните две строки", 24, weight = FontWeight.SemiBold)
                SampleText(drill.line, drill.font, 28, Modifier.fillMaxWidth())
                Txt(drill.check, 17)
                Chips(listOf("Пока нет", "Частично", "Да"), rating) { rating = it }
                if (rating >= 0) {
                    Txt(if (rating < 2) drill.fix else "Вернитесь к этой строке через несколько дней и напишите её без образца.", 16, C.accent)
                }
                WritingField(note, "Что стоит запомнить?") { note = it.take(400) }
                PrimaryButton("Записать в журнал", enabled = rating >= 0) {
                    vm.finishWorkout(rating, note)
                    finished = true
                }
            }
            SecondaryButton("Сменить тренировку") { confirm = true }
            if (confirm) Confirm("Завершить без записи?", "Время учтётся. Этапы начнутся заново.",
                "Сменить", onOk = {
                    vm.state.value.snap.workout?.let { vm.checkpoint(it, null) }
                    confirm = false
                }, onCancel = { confirm = false })
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TimedRound(vm: AppViewModel, drill: Drill, saved: Workout, stop: Boolean) {
    val rounds = remember(drill, saved.minutes, saved.difficulty) { drill.rounds(saved.minutes, saved.difficulty) }
    val step = rounds[saved.stage]
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var running by remember(saved.stage) { mutableStateOf(false) }
    var current by remember(saved.stage) { mutableStateOf(saved) }
    var stored by remember(saved.stage) { mutableStateOf(saved) }
    fun checkpoint(value: Workout) {
        if (stored != value) {
            vm.checkpoint(stored, value)
            stored = value
        }
    }
    KeepAwake(running)
    DisposableEffect(lifecycle, saved.stage) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) { running = false; checkpoint(current) }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (stored.stage == current.stage) checkpoint(current)
        }
    }
    LaunchedEffect(stop) { if (stop) { running = false; checkpoint(current) } }
    LaunchedEffect(running, saved.stage) {
        if (!running) return@LaunchedEffect
        val start = SystemClock.elapsedRealtime()
        val base = current
        while (running) {
            delay(200)
            val elapsed = ((SystemClock.elapsedRealtime() - start) / 1000).toInt().coerceIn(0, base.remaining)
            current = base.copy(remaining = base.remaining - elapsed, elapsed = base.elapsed + elapsed)
            if (current.remaining % 5 == 0) checkpoint(current)
            if (current.remaining == 0) running = false
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(rounds.size) { i ->
            Box(Modifier.weight(1f).height(5.dp).background(if (i <= saved.stage) C.accent else C.glass, RoundedCornerShape(4.dp)))
        }
    }
    Txt("${drill.title}  /  ${saved.stage + 1} из 4", 14, C.muted)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(step.name, 25, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Txt(clock(current.remaining), 26, C.accent, FontWeight.Medium)
    }
    var showSample by remember(saved.stage) { mutableStateOf(true) }
    if (saved.stage == 3 && saved.difficulty == 2) {
        SecondaryButton(if (showSample) "Спрятать образец" else "Сверить с образцом") { showSample = !showSample }
    }
    if (showSample && step.sample.isNotBlank()) Glass(Modifier.fillMaxWidth()) {
        SampleText(step.sample, drill.font, 32, Modifier.fillMaxWidth().padding(18.dp))
    }
    Txt(step.instruction, 17)
    if (current.remaining > 0) {
        PrimaryButton(if (running) "Пауза" else if (current.remaining == step.seconds) "Запустить таймер" else "Продолжить") {
            running = !running
            if (!running) checkpoint(current)
        }
    } else Txt("Время вышло. Закончите строку и переходите дальше.", 15, C.good)
    SecondaryButton(if (saved.stage == 3) "К самопроверке" else "Дальше • " + rounds[saved.stage + 1].name) {
        running = false
        val next = saved.stage + 1
        checkpoint(current.copy(stage = next, remaining = rounds.getOrNull(next)?.seconds ?: 0))
    }
}
