package com.fourhand.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fourhand.app.AppViewModel
import com.fourhand.app.CheckRequest
import com.fourhand.app.Screen
import com.fourhand.app.analysis.Kind
import com.fourhand.app.data.Block
import com.fourhand.app.data.Content
import com.fourhand.app.data.Entry
import com.fourhand.app.data.Task
import com.fourhand.app.entriesOf
import java.util.UUID

@Composable
fun LessonScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val id by vm.arg.collectAsState()
    val content = state.content ?: return
    val snap = state.snap
    val lesson = content.lessons[id]
    DisposableEffect(id) { vm.startTimer(); onDispose { vm.leaveTimed() } }
    if (lesson == null) { BackHeader("Урок не найден", { vm.back() }); return }
    val course = content.course(lesson.courseId)
    val done = id in snap.completed
    var checkOverride by remember(id) { mutableStateOf<Int?>(null) }
    val mode = checkOverride ?: snap.profile.checkMode
    // свой ScrollState на каждый урок: при переходе «Следующий урок» экран не должен оставаться прокрученным вниз
    val scroll = remember(id) { ScrollState(0) }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp)) {
        BackHeader(lesson.title, { vm.back() }) {
            Glass(Modifier, shape = RoundedCornerShape(20.dp), onClick = { vm.toggleFav(id) }) {
                Txt(if (id in snap.favorites) "★" else "☆", 20, C.gold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
        if (course != null) {
            val pos = course.lessons.indexOfFirst { it.id == id } + 1
            Txt(course.title + if (pos > 0) " · урок $pos из ${course.lessons.size}" else "", 13, C.muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag("${lesson.minutes} мин", C.muted)
            if (done) Tag("пройден", C.good)
        }
        if (lesson.subtitle.isNotBlank()) Txt(lesson.subtitle, 14, C.muted, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))

        val glyphId = lesson.blocks.firstOrNull { it.t == "glyph" }?.g
        if (glyphId != null) {
            val count = lesson.tasks.count { "$id:${it.kind.name}" in snap.tasksDone }
            Txt("Задания на бумаге • $count из ${lesson.tasks.size}", 14, C.muted)
            PrimaryButton("Обвести букву на экране") { vm.go(Screen.INK, glyphId) }
        }
        BlocksView(content, lesson.blocks, snap.profile.slant.toFloat(), snap.profile.anim, snap.profile.pace)

        lesson.tasks.forEachIndexed { ti, task ->
            Section(if (lesson.tasks.size > 1) "Задание ${ti + 1}" else "Задание на бумаге")
            TaskCard(vm, content, id, lesson.title, task, mode, onMode = { checkOverride = it }, entriesCount = entriesOf(snap, id).size)
        }

        // заметка к уроку
        Section("Моя заметка")
        var note by remember(id) { mutableStateOf(snap.notes[id] ?: "") }
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Box(Modifier.padding(14.dp).fillMaxWidth()) {
                if (note.isEmpty()) Txt("Что получилось, что нет, что повторить…", 14, C.muted)
                BasicTextField(
                    note, { note = it.take(4000); vm.setNote(id, note) },
                    textStyle = TextStyle(color = C.text, fontSize = (14 * C.scale).sp),
                    cursorBrush = SolidColor(C.accent), modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        SecondaryButton(if (done) "Снять отметку «пройден»" else "Отметить урок пройденным") { vm.toggleComplete(id) }
        val next = content.nextLessonAfter(id)
        Spacer(Modifier.height(10.dp))
        if (next != null) {
            val newStage = next.courseId != lesson.courseId
            PrimaryButton(if (newStage) "Следующий этап: ${content.course(next.courseId)?.title ?: next.title}" else "Следующий: ${next.title}") {
                vm.back(); vm.openLesson(next.id)
            }
        } else {
            SecondaryButton("К списку уроков") { vm.go(Screen.LEARN) }
        }
        Spacer(Modifier.height(100.dp))
    }
}

/** Ячейка задания: что делать, на что смотреть, самопроверка, проверка по фото. */
@Composable
fun TaskCard(vm: AppViewModel, content: Content, lessonId: String, title: String, t: Task, mode: Int, onMode: (Int) -> Unit, entriesCount: Int) {
    val app by vm.state.collectAsState()
    val credited = "$lessonId:${t.kind.name}" in app.snap.tasksDone
    val self = remember(t) { mutableStateListOf<Int>().also { l -> repeat(t.selfcheck.size) { l.add(-1) } } }
    var recorded by remember(t) { mutableStateOf(false) }
    var showMistakes by remember(t) { mutableStateOf(false) }
    Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), tint = C.accent.copy(alpha = 0.14f)) {
        Column(Modifier.padding(16.dp)) {
            if (credited) Tag("Задание выполнено", C.good)
            Txt(t.what, 16, weight = FontWeight.Medium)
            if (t.text.isNotBlank() && t.kind != Kind.GLYPH) {
                Glass(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(14.dp)) {
                    Txt(t.text, 15, modifier = Modifier.padding(12.dp))
                }
                if (lessonId != "game:free" && t.text.length <= 700) {
                    SecondaryButton("В пропись PDF") { vm.go(Screen.SHEET, t.text) }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (t.reps.isNotBlank()) Txt("Сколько: ${t.reps}", 14, C.muted)
            if (t.paper.isNotEmpty()) Txt("Бумага: ${t.paper.joinToString(", ") { paperName(it) }}", 14, C.muted)
            Txt("≈ ${t.timeMin} мин", 14, C.muted)
            if (t.watch.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Txt("На что смотреть", 13, C.gold, FontWeight.Medium); Bullets(t.watch, 14) }
            if (t.mistakes.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Txt(if (showMistakes) "Частые ошибки ▴" else "Частые ошибки ▾", 13, C.gold, FontWeight.Medium,
                    Modifier.clickable { showMistakes = !showMistakes }.padding(vertical = 6.dp))
                if (showMistakes) Bullets(t.mistakes, 14)
            }
            if (t.success.isNotBlank()) { Spacer(Modifier.height(10.dp)); Txt("Когда достаточно", 13, C.gold, FontWeight.Medium); Txt(t.success, 14) }

            if (t.selfcheck.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Txt("Самопроверка", 13, C.gold, FontWeight.Medium)
                t.selfcheck.forEachIndexed { i, q ->
                    Txt(q, 14, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                    Chips(listOf("Нет", "Частично", "Да"), self[i]) { self[i] = it }
                }
            }

            Spacer(Modifier.height(14.dp))
            val checkable = t.kind.checkable
            if (checkable) {
                Txt("Проверка по фото", 13, C.gold, FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Chips(listOf("Выкл", "Вкл", "Спросить"), mode, onMode)
                Spacer(Modifier.height(10.dp))
                if (mode != 0) {
                    PrimaryButton("Проверить по фото") {
                        vm.requestCheck(CheckRequest(lessonId, title, t.kind.name, t.text, t.targetSlant, t.paper, t.selfcheck, self.toList()))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (!checkable || mode != 1) {
                SecondaryButton(if (recorded) "Записано ✓" else if (credited) "Записать повтор" else "Засчитать задание", enabled = !recorded) {
                    if (!recorded) {
                        vm.addEntry(Entry(UUID.randomUUID().toString().take(12), System.currentTimeMillis(), lessonId, t.kind.name, 0, 0, emptyMap(), self.filter { it >= 0 }, "", t.text.take(700), false), true)
                        recorded = true
                    }
                }
            } else {
                Txt("Проверка включена. Чтобы закончить без фото, переключите «Выкл» или «Спросить».", 12, C.muted)
            }
            if (entriesCount > 0) Txt("Записей по этому уроку: $entriesCount", 12, C.muted, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

fun paperName(p: String) = when (p) {
    "ruled" -> "в линейку"; "grid" -> "в клетку"; "blank" -> "чистый лист"; "planner" -> "ежедневник"; "notebook" -> "блокнот"; else -> p
}

/** Отрисовка блоков теории. */
@Composable
fun BlocksView(content: Content, blocks: List<Block>, slant: Float, animate: Boolean, pace: Int) {
    for (b in blocks) {
        when (b.t) {
            "text" -> Column(Modifier.padding(vertical = 6.dp)) {
                if (b.title.isNotBlank()) Txt(b.title, 17, weight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                for (p in b.body.split("\n\n")) Txt(p.trim(), 15, modifier = Modifier.padding(bottom = 8.dp))
            }
            "tip", "warn" -> {
                val col = if (b.t == "tip") C.good else C.bad
                Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(18.dp), tint = col.copy(alpha = 0.14f)) {
                    Column(Modifier.padding(14.dp)) {
                        Txt(if (b.t == "tip") "Совет" else "Осторожно", 12, col, FontWeight.Medium)
                        Txt(b.body, 14, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            "steps" -> Column(Modifier.padding(vertical = 6.dp)) {
                if (b.title.isNotBlank()) Txt(b.title, 16, weight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
                b.items.forEachIndexed { i, s ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Txt("${i + 1}.", 15, C.accent, FontWeight.SemiBold, Modifier.padding(end = 8.dp))
                        Txt(s, 15, modifier = Modifier.weight(1f))
                    }
                }
            }
            "sample" -> Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    SampleText(b.text, b.font.ifBlank { "marck" }, if (b.size > 0) b.size else 34, Modifier.fillMaxWidth())
                    if (b.caption.isNotBlank()) Txt(b.caption, 12, C.muted, modifier = Modifier.padding(top = 6.dp))
                }
            }
            "glyph" -> {
                val g = content.glyphs[b.g]
                Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        if (g != null) GlyphView(g, slant, animate, Modifier.fillMaxWidth().height(200.dp), pace)
                        else Txt("Схема букв для «${b.g}» пока не добавлена.", 13, C.muted)
                        if (b.caption.isNotBlank()) Txt(b.caption, 12, C.muted, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            "drill" -> Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(12.dp)) {
                    DrillView(b.d, b.pen, Modifier.fillMaxWidth().height(120.dp))
                    if (b.caption.isNotBlank()) Txt(b.caption, 12, C.muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
            "compare" -> Column(Modifier.padding(vertical = 6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Glass(Modifier.weight(1f), shape = RoundedCornerShape(18.dp), tint = C.bad.copy(alpha = 0.12f)) {
                        Column(Modifier.padding(8.dp)) { DefectSample(b.text, b.defect, true, Modifier.fillMaxWidth().height(90.dp)); Txt("Неудачно", 12, C.bad) }
                    }
                    Glass(Modifier.weight(1f), shape = RoundedCornerShape(18.dp), tint = C.good.copy(alpha = 0.12f)) {
                        Column(Modifier.padding(8.dp)) { DefectSample(b.text, b.defect, false, Modifier.fillMaxWidth().height(90.dp)); Txt("Правильно", 12, C.good) }
                    }
                }
                if (b.caption.isNotBlank()) Txt(b.caption, 12, C.muted, modifier = Modifier.padding(top = 4.dp))
            }
            "mistakes" -> Column(Modifier.padding(vertical = 6.dp)) {
                Txt("Ошибка → как исправить", 14, C.gold, FontWeight.Medium, Modifier.padding(bottom = 4.dp))
                for ((bad, fix) in b.pairs) Glass(Modifier.fillMaxWidth().padding(vertical = 3.dp), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(12.dp)) { Txt(bad, 14, C.bad); Txt("→ $fix", 14, C.good, modifier = Modifier.padding(top = 2.dp)) }
                }
            }
        }
    }
}
