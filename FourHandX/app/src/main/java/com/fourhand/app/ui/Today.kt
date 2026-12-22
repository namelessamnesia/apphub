package com.fourhand.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fourhand.app.*
import com.fourhand.app.data.Snapshot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PracticeHeader(vm: AppViewModel, snap: Snapshot, today: Long) {
    val day = LocalDate.ofEpochDay(today)
    val plan = remember(snap, today) { recommend(snap, today) }
    val workout = snap.workout
    val topic = drills.firstOrNull { it.id == workout?.topic } ?: plan.drill
    val goal = snap.profile.sessionMin
    val seconds = snap.secLog[today] ?: 0
    val active = remember(snap) { activeDays(snap) }
    val name = snap.profile.name
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("ru"))).replaceFirstChar { it.uppercase() }, 13, C.muted)
            Txt(if (name.isBlank()) "Fourhand X" else "Привет, $name", 27, weight = FontWeight.SemiBold)
        }
        PenLogo(48.dp)
    }
    Spacer(Modifier.height(18.dp))
    Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(25.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag(if (workout == null) "Тренировка дня" else "В процессе")
                Spacer(Modifier.weight(1f))
                Txt("${workout?.minutes ?: goal} мин", 14, C.muted)
            }
            Txt(topic.title, 24, weight = FontWeight.SemiBold)
            Box(Modifier.fillMaxWidth().background(C.accent.copy(alpha = .055f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val dy = 22.dp.toPx()
                    var y = size.height / 2 + dy * .55f
                    while (y > 0) y -= dy
                    while (y < size.height) {
                        if (y > 0) drawLine(C.accent.copy(alpha = .13f), Offset(0f,y), Offset(size.width,y), 1.dp.toPx())
                        y += dy
                    }
                }
                SampleText(topic.words, topic.font, 31, Modifier.padding(vertical = 18.dp, horizontal = 12.dp), C.accent)
            }
            Txt(if (workout == null) plan.reason else if (workout.stage == 4) "Осталась самопроверка"
                else "Этап ${workout.stage + 1} из 4 • осталось ${workout.remaining} с", 13, C.muted)
            PrimaryButton(if (workout == null) "Выбрать и начать" else "Продолжить тренировку") { vm.go(Screen.COACH) }
        }
    }
    Spacer(Modifier.height(12.dp))
    Glass(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.MYHAND) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Сегодня  ${seconds/60} / $goal мин", 15, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Txt("Серия • ${streakOf(snap,today)} дн.", 13, C.muted)
            }
            Row(Modifier.fillMaxWidth()) {
                for (i in 6 downTo 0) {
                    val d = day.minusDays(i.toLong())
                    val n = today - i
                    val sec = snap.secLog[n] ?: 0
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ProgressRing(sec / (goal * 60f), 30.dp, 3.dp, if (i == 0) C.accent else C.good) {
                            Txt(if (n in active && sec < 60) "•" else if (sec > 0) "${sec/60}" else "–", 11, if (i == 0) C.accent else C.text)
                        }
                        Txt(listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[d.dayOfWeek.value-1], 12, if (i == 0) C.accent else C.muted)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    PlanCard(vm,snap,today)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((route,label) in listOf(Screen.INK to "Обводка", Screen.SHEET to "Пропись PDF")) {
            Glass(Modifier.weight(1f), onClick = { vm.go(route) }) {
                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    SampleText(if (route == Screen.INK) "Аа" else "Линия", "marck", 28, color = C.accent)
                    Txt(label, 14, weight = FontWeight.Medium, align = TextAlign.Center)
                }
            }
        }
    }
}
