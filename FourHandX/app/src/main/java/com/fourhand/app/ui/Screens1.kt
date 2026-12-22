package com.fourhand.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fourhand.app.AppViewModel
import com.fourhand.app.Screen
import com.fourhand.app.courseProgress
import com.fourhand.app.currentLesson
import com.fourhand.app.lessonsFor
import com.fourhand.app.letterTileLabel
import com.fourhand.app.metricLabel
import com.fourhand.app.secInRange
import com.fourhand.app.streakOf
import com.fourhand.app.todayEpoch
import com.fourhand.app.weakMetrics

@Composable
fun OnboardScreen(vm: AppViewModel) {
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    BackHandler(enabled = step > 0) { step-- }
    var level by remember { mutableStateOf(0) }
    var check by remember { mutableStateOf(2) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        PenLogo(68.dp)
        if (step == 0) SampleText("Искусство письма", "marck", 32, color = C.accent)
        Spacer(Modifier.height(16.dp))
        Txt("Fourhand X", 32, weight = FontWeight.Light)
        Txt("Почерк и каллиграфия • офлайн", 14, C.muted, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Txt("Шаг ${step + 1} из 3", 12, C.muted, modifier = Modifier.padding(bottom = 8.dp))
        when (step) {
            0 -> Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Txt("Первая тренировка", 18, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Bullets(listOf(
                        "Начните с 5 минут на бумаге. Пройдите путь от разминки до целой строки.",
                        "Обводите буквы пальцем или стилусом. Свой текст можно распечатать как пропись.",
                        "Для проверки на бумаге можно добавить фото или оценить работу самостоятельно.",
                        "Фотографии анализируются на устройстве.",
                    ), 14)
                }
            }
            1 -> Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Txt("Как вас зовут? (необязательно)", 15)
                    Box(Modifier.padding(top = 8.dp, bottom = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(C.text.copy(alpha = 0.07f)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                        if (name.isEmpty()) Txt("Например, Анна", 18, C.muted)
                        BasicTextField(name, { name = it.take(30) }, singleLine = true,
                            textStyle = TextStyle(color = C.text, fontSize = 18.sp), cursorBrush = SolidColor(C.accent), modifier = Modifier.fillMaxWidth())
                    }
                    Txt("Ваш уровень", 15)
                    Spacer(Modifier.height(8.dp))
                    for ((i, t) in listOf("Начинаю с нуля", "Пишу, но неаккуратно", "Хочу развивать свой стиль").withIndex())
                        ChoiceCard(t, i == level) { level = i }
                    Txt(listOf(
                        "Начнём с самого начала: диагностика, постановка руки, базовые движения.",
                        "Начнём с короткой диагностики — она покажет, что подтянуть в первую очередь.",
                        "Начнём с этапа «Соединения». Пропущенное (этапы 0–3) останется в разделе «Уроки».",
                    )[level.coerceIn(0, 2)], 13, C.muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
            else -> Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Txt("Проверка по фото", 18, weight = FontWeight.SemiBold)
                    Txt("Это можно изменить в настройках и прямо внутри урока.", 13, C.muted, modifier = Modifier.padding(bottom = 10.dp))
                    for ((i, t) in listOf("Выключена — только самопроверка", "Включена — предлагать фото всегда", "Спрашивать перед каждым упражнением").withIndex())
                        ChoiceCard(t, i == check) { check = i }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(if (step < 2) "Дальше" else "Начать") { if (step < 2) step++ else vm.finishOnboarding(name, level, check) }
        if (step > 0) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Назад") { step-- }
        }
    }
}

@Composable
fun ChoiceCard(text: String, selected: Boolean, onClick: () -> Unit) {
    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(18.dp),
        tint = if (selected) C.accent.copy(alpha = 0.15f) else C.glass, onClick = onClick) {
        Txt(if (selected) "✓  $text" else text, 15, if (selected) C.accent else C.text, modifier = Modifier.padding(14.dp))
    }
}

@Composable
fun HomeScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val snap = state.snap
    val content = state.content ?: return
    val today = todayEpoch()
    val week = secInRange(snap, today - 6, today) / 60
    val total = content.lessons.size
    val cur = currentLesson(content, snap)
    val weak = if (snap.profile.repeatWeak) weakMetrics(snap, 2) else emptyList()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        PracticeHeader(vm, snap, today)
        if (cur != null) {
            Section("Курс • ${snap.completed.size} из $total уроков")
            Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tint = C.accent.copy(alpha = 0.25f), onClick = { vm.openLesson(cur.id) }) {
                Column(Modifier.padding(20.dp)) {
                    val curCourse = content.course(cur.courseId)
                    val curPos = (curCourse?.lessons?.indexOfFirst { it.id == cur.id } ?: -1) + 1
                    Txt((curCourse?.title ?: "") + (if (curPos > 0) " · урок $curPos из ${curCourse?.lessons?.size ?: 0}" else ""), 12, C.muted)
                    Txt(cur.title, 20, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    if (cur.subtitle.isNotBlank()) Txt(cur.subtitle, 14, C.muted)
                    Txt("${cur.minutes} мин →", 13, C.gold, modifier = Modifier.padding(top = 8.dp))
                }
            }
        } else if (total > 0) {
            Txt("Основной путь пройден. Продолжайте в «Практике» и каллиграфии.", 15, C.good)
        }
        val startStage = snap.profile.startStage
        val skipped = startStage > 0 && content.writing().any { c -> c.order < startStage && c.lessons.any { it.id !in snap.completed } }
        if (skipped) {
            val startTitle = content.writing().firstOrNull { it.order == startStage }?.title ?: ""
            Txt("Вы начали с этапа «$startTitle». Пропущенные этапы — в разделе «Уроки»; диагностику (этап 0) полезно пройти позже.", 12, C.muted, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            SecondaryButton("Вернуться к началу курса") { vm.setProfile { it.copy(startStage = 0) } }
        }
        if (weak.isNotEmpty()) {
            Section("Что подтянуть (по вашим фото)")
            for (m in weak) {
                val l = lessonsFor(m, content, snap).firstOrNull()
                ListCard(metricLabel(m), if (l != null) "Тренирует: ${l.title}" else null, null) { if (l != null) vm.openLesson(l.id) }
            }
            Txt("Это ориентир по геометрии письма, а не приговор: проверьте глазами.", 12, C.muted)
        }
        Section("Ещё в мастерской")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { SecondaryButton("Свободная практика") { vm.go(Screen.FREE) } }
            Box(Modifier.weight(1f)) { SecondaryButton("Игры") { vm.go(Screen.PRACTICE) } }
        }
        if (week > 0) Txt("За 7 дней: $week мин", 12, C.muted, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun LearnScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val snap = state.snap
    val content = state.content ?: return
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val list = if (tab == 0) content.writing() else content.calligraphy()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Txt("Уроки", 26, weight = FontWeight.Light)
        Spacer(Modifier.height(10.dp))
        WritingField(query, "Найти букву, урок или стиль", true) { query = it.take(70) }
        Spacer(Modifier.height(8.dp))
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            val hits = content.lessons.values.filter { l ->
                if (q.length == 1) l.courseId == "s3" && q in letterTileLabel(l).lowercase()
                else listOf(l.title, l.subtitle, content.course(l.courseId)?.title.orEmpty()).any { q in it.lowercase() }
            }
            SecondaryButton("Очистить поиск • найдено ${hits.size}") { query = "" }
            for (lesson in hits) ListCard(lesson.title, content.course(lesson.courseId)?.title, if (lesson.id in snap.completed) "✓" else "→") { vm.openLesson(lesson.id) }
            return@Column
        }
        Chips(listOf("Письмо", "Каллиграфия"), tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        if (tab == 1) Txt("Каллиграфия — отдельный путь: свои перья и приёмы. Лучше после этапов 1–3 основного курса.", 12, C.muted)
        if (content.loadErrors.isNotEmpty()) Txt("Часть контента не загрузилась (${content.loadErrors.size}). См. Настройки → О приложении.", 12, C.bad)
        for (c in list) {
            val pr = courseProgress(c, snap)
            Glass(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(24.dp), onClick = { vm.go(Screen.COURSE, c.id) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(pr, 52.dp, 5.dp) { Txt("${(pr * 100).toInt()}", 13) }
                    Spacer(Modifier.padding(8.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(c.title, 17, weight = FontWeight.Medium)
                        Txt(c.subtitle, 13, C.muted)
                        Txt("${c.lessons.count { it.id in snap.completed }} из ${c.lessons.size} уроков", 12, C.muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private const val LETTERS_PER_ROW = 5

@Composable
fun CourseScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val id by vm.arg.collectAsState()
    val content = state.content ?: return
    val snap = state.snap
    val c = content.course(id)
    if (c == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) { BackHeader("Курс", { vm.back() }) }
        return
    }
    val grid = c.id == "s3"                                          // алфавит — сеткой букв, а не списком из 33 строк
    val cur = c.lessons.indexOfFirst { it.id !in snap.completed }    // отмечается «Далее»; -1 — всё пройдено
    // список открывается там, где вы остановились (на строку выше, чтобы был виден контекст); до него — шапка и описание
    val firstItem = if (cur <= 0) 0 else 2 + (if (grid) cur / LETTERS_PER_ROW else cur) - 1
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = firstItem.coerceAtLeast(0))
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
        item { BackHeader(c.title, { vm.back() }) }
        item {
            Column(Modifier.padding(bottom = 10.dp)) {
                Txt(c.summary, 14, C.muted)
                if (grid) Txt("Нажмите на букву. Зелёные — пройденные, подсвеченная — следующая.", 12, C.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (c.lessons.isEmpty()) item { Txt("Уроки этого курса пока не добавлены.", 14, C.muted) }
        if (grid) {
            itemsIndexed(c.lessons.withIndex().chunked(LETTERS_PER_ROW)) { _, rowItems ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, l) in rowItems) {
                        LetterTile(letterTileLabel(l), l.id in snap.completed, i == cur) { vm.openLesson(l.id) }
                    }
                    repeat(LETTERS_PER_ROW - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else {
            itemsIndexed(c.lessons) { i, l ->
                val done = l.id in snap.completed
                ListCard(
                    "${i + 1}. ${l.title}", "${l.subtitle.ifBlank { "" }}${if (l.subtitle.isBlank()) "" else " · "}${l.minutes} мин",
                    if (done) "✓" else if (i == cur) "Далее" else null, if (done) C.good else C.accent,
                ) { vm.openLesson(l.id) }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** Плитка буквы в сетке алфавита: пройдена — зелёная, следующая — подсвечена акцентом. */
@Composable
private fun RowScope.LetterTile(label: String, done: Boolean, current: Boolean, onClick: () -> Unit) {
    Glass(
        Modifier.weight(1f).aspectRatio(1f), shape = RoundedCornerShape(16.dp),
        tint = if (done) C.good.copy(alpha = 0.22f) else if (current) C.accent.copy(alpha = 0.40f) else C.glass,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SampleText(label, "marck", 24) }
    }
}
