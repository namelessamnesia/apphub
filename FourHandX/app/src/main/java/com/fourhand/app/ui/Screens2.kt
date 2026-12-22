package com.fourhand.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fourhand.app.AppViewModel
import com.fourhand.app.PhotoPipeline
import com.fourhand.app.Screen
import com.fourhand.app.analysis.Kind
import com.fourhand.app.dayOf
import com.fourhand.app.latestScores
import com.fourhand.app.lessonsFor
import com.fourhand.app.metricLabel
import com.fourhand.app.metricSeries
import com.fourhand.app.secInRange
import com.fourhand.app.selfScore
import com.fourhand.app.streakOf
import com.fourhand.app.todayEpoch
import com.fourhand.app.weakMetrics
import com.fourhand.app.titleFor
import com.fourhand.app.needsReview
import com.fourhand.app.reliable
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

@Composable
fun PracticeScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val snap = state.snap
    val content = state.content ?: return
    val weak = weakMetrics(snap, 3)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Txt("Практика", 26, weight = FontWeight.Light)
        Section("Мастерская")
        PrimaryButton(if (snap.workout == null) "Тренировка дня" else "Продолжить тренировку") { vm.go(Screen.COACH) }
        ListCard("Обводка на экране", "66 букв • ручка, кисть, широкое перо", "→", C.accent) { vm.go(Screen.INK) }
        ListCard("Своя пропись", "Свой текст, образец и лист A4 для печати", "PDF", C.accent) { vm.go(Screen.SHEET) }
        ListCard("Минута письма", "Контроль скорости и разборчивости", "60 с", C.accent) { vm.go(Screen.SPEED) }
        PlanCard(vm,snap,todayEpoch())
        if (snap.profile.checkMode != 0) ListCard("Разбор страницы","Строки, наклон, интервалы и чтение по фото","→",C.accent) { pageReview(vm) }
        Section("Свободная практика")
        SecondaryButton("Генератор упражнений: слова, фразы, тексты") { vm.go(Screen.FREE) }
        if (weak.isNotEmpty() && snap.profile.repeatWeak) {
            Section("Повторить слабое")
            for (m in weak) {
                val l = lessonsFor(m, content, snap).firstOrNull() ?: continue
                ListCard(metricLabel(m), l.title, "${latestScores(snap)[m] ?: ""}") { vm.openLesson(l.id) }
            }
        }
        val letters = remember(snap.entries) {
            snap.entries.filter { it.mode == 2 && it.traceCoverage != null && it.tracePrecision != null }
                .distinctBy { it.lessonId }
        }
        if (letters.isNotEmpty()) {
            Section("Обводка • ${letters.size} из 66")
            val practice = letters.filter { it.needsReview() }
            if (snap.profile.repeatWeak && practice.isNotEmpty()) {
                Txt("Вернитесь к этим буквам. Сначала ведите по контуру, затем повторите по памяти.", 14, C.muted)
                for (letter in practice.take(3)) ListCard(
                    letter.titleFor(content), when (letter.issue) {
                        "part" -> "Пропущена часть буквы"
                        "direction" -> "Направление штриха"
                        "order" -> "Порядок штрихов"
                        "lift" -> "Лишние отрывы"
                        else -> "Покрытие ${letter.traceCoverage}% • в контуре ${letter.tracePrecision}%"
                    }, "→", C.accent
                ) { vm.go(Screen.INK, letter.lessonId.substringAfterLast(':')) }
            }
        }
        Section("Игры на реальные навыки")
        for (g in GAMES) ListCard(g.title, g.skill, null) { vm.go(Screen.GAME, g.id) }
        val favs = snap.favorites.mapNotNull { content.lessons[it] }
        if (favs.isNotEmpty()) {
            Section("Избранное")
            for (l in favs) ListCard(l.title, content.course(l.courseId)?.title, "★", C.gold) { vm.openLesson(l.id) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun FreeScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val content = state.content ?: return
    var type by remember { mutableStateOf(0) }
    var seed by remember { mutableStateOf(System.nanoTime()) }
    var mode by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(Unit) { vm.startTimer(); onDispose { vm.leaveTimed() } }
    val w = content.words
    val r = Random(seed)
    val kinds = listOf(Kind.WORDS, Kind.SENTENCES, Kind.TEXT, Kind.JOINS)
    val text = remember(type, seed) {
        when (type) {
            0 -> { val g = w.groups.keys.toList().ifEmpty { listOf("simple") }; (1..6).joinToString(" ") { w.word(g[r.nextInt(g.size)], r) } }
            1 -> (w.sentences.values.flatten().ifEmpty { listOf("Тише едешь — дальше будешь.") }).let { it[r.nextInt(it.size)] }
            2 -> w.texts.let { if (it.isEmpty()) "Текстов пока нет." else it[r.nextInt(it.size)].let { t -> "${t.title}\n${t.body}" } }
            else -> (1..6).joinToString(" ") { if (w.pairs.isEmpty()) "ол" else w.pairs[r.nextInt(w.pairs.size)] }
        }
    }
    val task = remember(type, seed) {
        com.fourhand.app.data.Task(kinds[type], "Перепишите аккуратно на бумаге.", if (type == 2) "1 абзац" else "2 раза", listOf("ruled", "blank"),
            listOf("Высота букв", "Ровность строки", "Равные пробелы"), "", emptyList(), listOf("Получилось ровно?", "Легко читать?"), if (type == 2) 10 else 5, text, null)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        BackHeader("Свободная практика", { vm.back() })
        Chips(listOf("Слова", "Фразы", "Текст", "Сочетания"), type) { type = it; seed = System.nanoTime() }
        Spacer(Modifier.height(12.dp))
        TaskCard(vm, content, "game:free", "Свободная практика", task, mode ?: state.snap.profile.checkMode, { mode = it }, 0)
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Другое задание") { seed = System.nanoTime() }
        Spacer(Modifier.height(100.dp))
    }
}

// ───────────── Мой почерк ─────────────

@Composable
fun Bars(values: List<Float>, labels: List<String>, modifier: Modifier = Modifier) {
    val mx = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val acc = C.accent; val muted = C.muted
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val n = values.size; if (n == 0) return@Canvas
            val bw = size.width / n
            for (i in 0 until n) {
                val h = size.height * values[i] / mx
                drawRect(if (values[i] > 0) acc else muted.copy(alpha = 0.25f), Offset(i * bw + bw * 0.15f, size.height - maxOf(h, 3f)), androidx.compose.ui.geometry.Size(bw * 0.7f, maxOf(h, 3f)))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            for (l in labels) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Txt(l, 10, C.muted, modifier = Modifier.wrapContentWidth(unbounded = true), align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
fun Spark(values: List<Int>, modifier: Modifier = Modifier) {
    val acc = C.accent
    Canvas(modifier) {
        if (values.size < 2) { if (values.size == 1) drawCircle(acc, 5f, Offset(size.width / 2, size.height * (1 - values[0] / 100f))); return@Canvas }
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1); val y = size.height * (1 - v / 100f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, acc, style = Stroke(4f))
    }
}

@Composable
fun PhotoImage(file: File, modifier: Modifier = Modifier, maxSide: Int = 900) {
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) { PhotoPipeline.decodeFile(file, maxSide)?.asImageBitmap() }
    }
    val b = bmp
    if (b != null) Image(b, null, modifier, contentScale = ContentScale.Fit)
    else Box(modifier.height(120.dp)) { Txt("фото недоступно", 12, C.muted) }
}

private val DF = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru"))

@Composable
fun MyHandScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val snap = state.snap
    val content = state.content ?: return
    var tab by rememberSaveable { mutableStateOf(0) }
    var days by rememberSaveable { mutableStateOf(0) }
    val today = todayEpoch()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Txt("Мой почерк", 26, weight = FontWeight.Light)
        Spacer(Modifier.height(10.dp))
        Chips(listOf("Занятия", "Показатели", "Архив"), tab) { tab = it }
        Spacer(Modifier.height(12.dp))
        when (tab) {
            0 -> {
                val n = if (days == 0) 7 else 30
                val vals = (0 until n).map { secInRange(snap, today - (n - 1 - it), today - (n - 1 - it)) / 60f }
                val labels = (0 until n).map { if (n == 7 || it % 5 == 0) java.time.LocalDate.ofEpochDay(today - (n - 1 - it)).dayOfMonth.toString() else "" }
                StatStrip(
                    Triple("${secInRange(snap, today, today) / 60}", "мин сегодня", secInRange(snap, today, today) / (60f * snap.profile.sessionMin)),
                    Triple("${secInRange(snap, today - 6, today) / 60}", "мин за 7 дней", secInRange(snap, today - 6, today) / (420f * snap.profile.sessionMin)),
                    Triple("${streakOf(snap, today)}", "дней подряд", streakOf(snap, today) / 7f),
                )
                Spacer(Modifier.height(12.dp))
                Chips(listOf("7 дней", "30 дней"), days) { days = it }
                Spacer(Modifier.height(8.dp))
                Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) { Column(Modifier.padding(16.dp)) { Txt("Минут в день", 13, C.muted); Bars(vals, labels) } }
                Txt("Всего за месяц: ${secInRange(snap, today - 29, today) / 60} мин • уроков пройдено ${snap.completed.size}.", 13, C.muted, modifier = Modifier.padding(top = 8.dp))
                val speed = snap.entries.mapNotNull { it.readableWords }
                if (speed.isNotEmpty()) ListCard("Минута письма", "Последний замер • ${speed.first()} слов/мин", "→", C.accent) { vm.go(Screen.SPEED) }
                val self = snap.entries.mapNotNull { selfScore(it) }
                if (self.isNotEmpty()) Txt("Средняя самооценка по записям: ${(self.average() * 100).toInt()} %", 13, C.muted)
            }
            1 -> {
                val ls = latestScores(snap)
                if (ls.isEmpty()) {
                    Txt("Пока нет измерений. Они появятся после проверки по фото. Без фото приложение не выдумывает оценки: ваши упражнения учитываются во времени и самопроверке.", 14, C.muted)
                } else {
                    Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            for ((k, v) in ls) {
                                MetricBar(metricLabel(k), v, "по последним ${minOf(3, metricSeries(snap, k).size)} измерениям")
                                Spark(metricSeries(snap, k).takeLast(12).map { it.second }, Modifier.fillMaxWidth().height(28.dp))
                            }
                        }
                    }
                    Txt("Показатели независимы. Рост на графике — по тем снимкам, что вы загрузили; разные условия съёмки влияют на цифры.", 12, C.muted, modifier = Modifier.padding(top = 8.dp))
                    val weak = weakMetrics(snap, 3)
                    if (weak.isNotEmpty() && snap.profile.repeatWeak) {
                        Section("Рекомендации")
                        for (m in weak) lessonsFor(m, content, snap).firstOrNull()?.let { l -> ListCard(metricLabel(m), l.title, null) { vm.openLesson(l.id) } }
                    }
                }
            }
            else -> {
                val withPhoto = remember(snap.entries) { snap.entries.filter { it.photo.isNotEmpty() && File(vm.photosDir, it.photo).exists() } }
                val pairId = withPhoto.groupBy { it.lessonId }.filter { it.value.size >= 2 }.maxByOrNull { it.value.size }
                if (pairId != null) {
                    val first = pairId.value.last(); val last = pairId.value.first()
                    Section("До и после")
                    Txt(content.lessons[pairId.key]?.title ?: "Практика", 13, C.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((e, cap) in listOf(first to "Первая", last to "Последняя")) Column(Modifier.weight(1f)) {
                            PhotoImage(File(vm.photosDir, e.photo), Modifier.fillMaxWidth().height(160.dp), 600)
                            Txt("$cap · ${DF.format(Date(e.ts))}", 11, C.muted)
                        }
                    }
                    ComparePhotos(File(vm.photosDir,first.photo),File(vm.photosDir,last.photo))
                }
                var filter by rememberSaveable { mutableStateOf(0) }
                var page by rememberSaveable { mutableStateOf(0) }
                val entries = remember(snap.entries, filter) {
                    snap.entries.filter { when (filter) {
                        1 -> it.fav
                        2 -> it.mode == 1
                        3 -> it.mode == 2
                        else -> true
                    } }
                }
                val maxPage = ((entries.size - 1) / 20).coerceAtLeast(0)
                val index = page.coerceIn(0,maxPage)
                Section("Записи • ${entries.size}")
                Chips(listOf("Все", "★", "Фото", "Обводка"), filter) { filter = it; page = 0 }
                if (entries.isEmpty()) Txt("Пока нет записей в этом разделе.", 14, C.muted)
                if (maxPage > 0) {
                    Txt("Страница ${index+1} из ${maxPage+1}", 13, C.muted, modifier = Modifier.padding(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Новее", Modifier.weight(1f), index > 0) { page = index - 1 }
                        SecondaryButton("Старее", Modifier.weight(1f), index < maxPage) { page = index + 1 }
                    }
                }
                for (e in entries.drop(index * 20).take(20)) {
                    val title = GAMES.firstOrNull { "game:" + it.id == e.lessonId }?.title ?: e.titleFor(content)
                    ListCard(title, DF.format(Date(e.ts)) + entrySuffix(e.mode), if (e.fav) "★" else null, C.gold) { vm.go(Screen.ENTRY, e.id) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun EntryScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val id by vm.arg.collectAsState()
    val content = state.content ?: return
    val e = state.snap.entries.firstOrNull { it.id == id }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        BackHeader("Запись", { vm.back() })
        if (e == null) { Txt("Запись удалена.", 14, C.muted); return@Column }
        val title = GAMES.firstOrNull { "game:" + it.id == e.lessonId }?.title ?: e.titleFor(content)
        Txt(title, 18, weight = FontWeight.SemiBold)
        Txt(DF.format(Date(e.ts)) + entrySuffix(e.mode), 13, C.muted)
        if (e.note.isNotBlank()) {
            Section("Разбор")
            Txt(e.note, 16)
        }
        if (e.lessonId.startsWith("game:ink:")) {
            val attempts = state.snap.entries.filter { it.lessonId == e.lessonId && it.memory == e.memory && it.ts <= e.ts && it.traceCoverage != null }.take(12).reversed()
            CompareInk(attempts.firstOrNull { it.path.isNotEmpty() && it.id != e.id }?.path,e.path)
            if (attempts.size >= 2) {
                val before = attempts.first()
                Txt("Покрытие • ${before.traceCoverage}% → ${e.traceCoverage}%", 15, C.accent)
                Spark(attempts.mapNotNull { it.traceCoverage }, Modifier.fillMaxWidth().height(48.dp))
                Txt("В контуре • ${before.tracePrecision}% → ${e.tracePrecision}%", 15, C.accent)
                Spark(attempts.mapNotNull { it.tracePrecision }, Modifier.fillMaxWidth().height(48.dp))
            }
            SecondaryButton("Повторить обводку") { vm.go(Screen.INK, e.lessonId.substringAfterLast(':')) }
        }
        if (e.photo.isNotEmpty()) { Spacer(Modifier.height(10.dp)); PhotoImage(File(vm.photosDir, e.photo), Modifier.fillMaxWidth()) }
        else if (e.mode == 1) Txt("Фото удалено (лимит архива), оценки сохранены.", 12, C.muted)
        if (e.detail.isNotBlank()) {
            Section("Подробности")
            Txt(e.detail,14,C.muted)
        }
        if (e.scores.isNotEmpty()) {
            Section("Измерения")
            Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) { Column(Modifier.padding(16.dp)) { for ((k, v) in e.scores) MetricBar(metricLabel(k),v,if (e.reliable(k)) null else "Мало данных • вне плана") } }
        }
        selfScore(e)?.let { Txt("Самооценка: ${(it * 100).toInt()} %", 14, C.muted, modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(16.dp))
        SecondaryButton(if (e.fav) "Убрать из избранного" else "В избранное") { vm.toggleEntryFav(e.id) }
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Удалить запись") { ask = true }
        if (ask) Confirm("Удалить запись?", "Вместе с ней удалится фото.", "Удалить", onOk = { vm.deleteEntry(e.id); ask = false; vm.back() }, onCancel = { ask = false })
    }
}


private fun entrySuffix(mode: Int) = when (mode) {
    1 -> " · по фото"
    2 -> " · на экране"
    else -> " · самопроверка"
}
