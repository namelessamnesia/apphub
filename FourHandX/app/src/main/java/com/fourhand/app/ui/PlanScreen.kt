package com.fourhand.app.ui

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fourhand.app.*
import com.fourhand.app.data.Entry
import com.fourhand.app.data.Snapshot
import java.util.UUID

fun pageReview(vm: AppViewModel, text: String = "") {
    vm.requestCheck(CheckRequest("game:page","Разбор страницы","TEXT",text,null,listOf("blank","ruled","grid"),
        listOf("Удалось прочитать слова без подсказок?", "Высота сохраняется до конца страницы?")))
}

@Composable
fun PlanCard(vm: AppViewModel, s: Snapshot, today: Long) {
    val due = remember(s,today) { reviews(s,today).firstOrNull() }
    val p = s.profile
    val done = planDays(s)
    val label = when {
        p.planStart < 0 -> "Личный план"
        done >= p.planDays -> "Программа пройдена"
        else -> "План • занятие ${done+1} из ${p.planDays}"
    }
    ListCard(label, if (due == null) "Письмо по памяти, диктант и контроль" else "«${due.letter}» • ${due.reason}", "→", C.accent) { vm.go(Screen.PLAN) }
}

@Composable
fun PlanScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val s = state.snap
    val today = todayEpoch()
    val p = s.profile
    val done = planDays(s)
    val already = s.entries.any { it.lessonId.startsWith("game:plan:") && dayOf(it.ts) == today }
    val day = (done + if (already) 0 else 1).coerceIn(1,p.planDays)
    val due = remember(s,today) { reviews(s,today) }
    val ch = due.firstOrNull()?.letter ?: planLetter(day)
    val task = letterTask(ch)
    val exam = day%7 == 0 || day == p.planDays
    var rating by rememberSaveable(day) { mutableIntStateOf(-1) }
    var selected by rememberSaveable { mutableIntStateOf(p.planDays) }
    var reveal by rememberSaveable(day) { mutableStateOf(false) }
    val sentence = rememberSaveable(day) { freshText(state.content, today+day*101L, if (exam) 28 else 10) }
    val goal = when {
        day <= p.planDays/3 -> "Форма • проверьте детали каждой буквы и высоту строки."
        day <= 2*p.planDays/3 -> "Связки • проверьте переходы, наклон и пробелы."
        else -> "Свободное письмо • перепишите запись в обычном темпе, не теряя окончаний."
    }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal=16.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        BackHeader("Личный план",{ vm.back() })
        if (p.planStart < 0) {
            Txt("Сколько дней заниматься?",22,weight=FontWeight.SemiBold)
            Chips(listOf("30 дней","60 дней","90 дней"),listOf(30,60,90).indexOf(selected)) {
                selected = listOf(30,60,90)[it]
            }
            Txt("От формы букв к беглому письму. Каждое седьмое занятие и последнее — контроль. Пропущенный день не сдвигает вас вперёд.",15,C.muted)
            PrimaryButton("Начать план • $selected дн.") {
                vm.setProfile { it.copy(planStart = today,planDays = selected) }
            }
        } else {
            Glass(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(if (exam) "Контроль без образца" else "Занятие $day из ${p.planDays}")
                    Txt(if (done >= p.planDays) "Программа пройдена" else if (already) "На сегодня готово" else "Фокус • $ch",23,weight=FontWeight.SemiBold)
                    Txt(goal,15)
                    Txt("Выполнено $done из ${p.planDays} • самопроверка",13,C.muted)
                }
            }
            if (!already && done < p.planDays) {
                if (!exam) {
                    Txt("1   Движение",17,weight=FontWeight.SemiBold)
                    Txt(task.tip,15)
                    SampleText(task.pair+"    "+task.words,"marck",28,color=C.accent)
                    SecondaryButton("Разобрать «$ch» на экране") { vm.go(Screen.INK,glyphId(ch)) }
                    Txt("2   Без образца",17,weight=FontWeight.SemiBold)
                    Txt("Составьте свою фразу со словами «${task.challenge.replace(" ","», «")}». Прикройте образец. Напишите фразу по памяти.",15)
                } else Txt("Запишите диктант на чистом листе. Для зрительного варианта прочитайте отрывок и закройте его до начала письма.",15)
                Dictation(sentence)
                SecondaryButton(if (reveal) "Закрыть образец" else "Открыть текст для сверки") { reveal = !reveal }
                if (reveal) {
                    Txt(sentence,18)
                    if (p.checkMode != 0) SecondaryButton("Сверить по фото") { pageReview(vm,sentence) }
                    Txt("Удалось прочесть сразу, без потерянных букв и слов?",16)
                    Chips(listOf("Пока нет","Частично","Да"),rating) { rating = it }
                    PrimaryButton("Завершить занятие", enabled=rating >= 0) {
                        if (vm.state.value.snap.entries.none { it.lessonId.startsWith("game:plan:") && dayOf(it.ts) == today }) {
                            vm.addEntry(Entry(UUID.randomUUID().toString(),System.currentTimeMillis(),"game:plan:$day","TEXT",
                                0,0,emptyMap(),listOf(rating),"",(if (exam) "Контроль" else "Буква $ch")+"\n"+sentence),false)
                        }
                    }
                }
            }
            if (due.isNotEmpty()) {
                Section("Пора повторить")
                for (row in due.take(5)) ListCard("Буква «${row.letter}»",row.reason +" • успешных дней по памяти: ${row.wins}","→",C.accent) {
                    vm.go(Screen.INK,glyphId(row.letter))
                }
            }
            val languages = s.entries.filter { it.lessonId.startsWith("game:plan:") && dayOf(it.ts)>=p.planStart }
            if (languages.isNotEmpty()) {
                val hits = languages.count { it.self.firstOrNull() == 2 }
                Txt("Без трудностей по вашей отметке • $hits из ${languages.size}. Для подтверждения буквы напишите её по памяти в обводке.",14,C.muted)
            }
            SecondaryButton("Минута письма") { vm.go(Screen.SPEED) }
            Section("Длительность плана")
            Chips(listOf("30 дней","60 дней","90 дней"),listOf(30,60,90).indexOf(p.planDays)) { i ->
                vm.setProfile { it.copy(planDays=listOf(30,60,90)[i]) }
            }
            Txt("При смене длительности выполненные занятия остаются в журнале.",13,C.muted)
        }
    }
}

@Composable
private fun Dictation(sentence: String) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var speech by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }
    var visual by remember { mutableStateOf(false) }
    var slow by rememberSaveable { mutableStateOf(true) }
    var requested by remember { mutableStateOf(false) }
    DisposableEffect(requested,lifecycle) {
        var alive = true
        val engine = if (requested) runCatching {
            TextToSpeech(context) { status ->
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (alive) {
                        ready = runCatching {
                            val tts = requireNotNull(speech)
                            val voice = tts.voices.orEmpty().firstOrNull {
                                it.locale.language == "ru" && !it.isNetworkConnectionRequired && "notInstalled" !in it.features.orEmpty()
                            }
                            status == TextToSpeech.SUCCESS && voice != null && tts.setVoice(voice)==TextToSpeech.SUCCESS
                        }.getOrDefault(false)
                        visual = !ready
                    }
                }
            }
        }.getOrNull() else null
        speech = engine
        if (requested && engine == null) visual = true
        val observer = LifecycleEventObserver { _,event ->
            if (event == Lifecycle.Event.ON_STOP) runCatching { engine?.stop() }
        }
        lifecycle.addObserver(observer)
        onDispose {
            alive = false
            lifecycle.removeObserver(observer)
            runCatching { engine?.stop(); engine?.shutdown() }
        }
    }
    Section("Диктант")
    if (!requested) SecondaryButton("Включить офлайн-диктант") { requested = true }
    else if (ready) {
        Chips(listOf("Медленно","Обычно"),if (slow) 0 else 1) { slow = it == 0 }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Слушать",Modifier.weight(1f)) {
                val ok = runCatching {
                    val tts = requireNotNull(speech)
                    tts.setSpeechRate(if (slow) .60f else .88f)
                    !tts.voice.isNetworkConnectionRequired && tts.speak(sentence,TextToSpeech.QUEUE_FLUSH,null,"plan")==TextToSpeech.SUCCESS
                }.getOrDefault(false)
                if (!ok) visual = true
            }
            SecondaryButton("Стоп",Modifier.weight(1f)) { runCatching { speech?.stop() } }
        }
    } else if (!visual) Txt("Проверяю доступность русского голоса…",13,C.muted)
    if (visual) Txt("Локальный русский голос недоступен. Откройте текст ниже, запомните фразу и закройте образец.",14,C.gold)
    else Txt("Используется установленный русский голос Android. Можно заниматься и по зрительной памяти.",13,C.muted)
}
