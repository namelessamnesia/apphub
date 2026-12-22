package com.fourhand.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fourhand.app.AppViewModel
import com.fourhand.app.analysis.Kind
import com.fourhand.app.data.Content
import com.fourhand.app.data.Task
import java.util.Random

/** Игра = генератор задания, привязанного к реальному навыку. Очков нет: награда — измеримое улучшение. */
class GameDef(val id: String, val title: String, val skill: String, val desc: String)

val GAMES = listOf(
    GameDef("circles", "Идеальные круги", "форма и замкнутость", "Ряд кругов одного размера: рука учится замыкать линию."),
    GameDef("waves", "Ритм волн", "ритм и амплитуда", "Непрерывная волна без отрыва: равные «горбы»."),
    GameDef("parallel", "Параллельные штрихи", "параллельность и интервалы", "Серия штрихов с одинаковым наклоном и промежутком."),
    GameDef("row", "Ровный ряд", "одинаковая высота и форма", "Одна буква десять раз, не соединяя."),
    GameDef("slant", "Единый наклон", "стабильность наклона", "Строка букв с заданным углом."),
    GameDef("line", "Строка по струнке", "ровность строки", "Короткая фраза строго по линии."),
    GameDef("breath", "Дыхание слов", "интервалы между словами", "Фраза с равными пробелами (ширина буквы «о»)."),
    GameDef("joins", "Мосты", "соединения букв", "Сочетания букв: плавные соединения без рывков."),
    GameDef("glyph", "Буква дня", "форма буквы", "Одна крупная буква в клетке — сравнение со схемой."),
    GameDef("findErr", "Найди ошибку", "глаз на дефекты", "На экране: определите, что не так с написанием."),
)

private fun pick(l: List<String>, r: Random, dflt: String) = if (l.isEmpty()) dflt else l[r.nextInt(l.size)]

fun makeTask(c: Content, id: String, r: Random, sessionMin: Int = 10): Task {
    val letters = c.letters.map { it.lower }.ifEmpty { listOf("а", "о", "и") }
    val letter = letters[r.nextInt(letters.size)]
    val w = c.words
    fun t(kind: Kind, what: String, reps: String, text: String = "", slant: Float? = null, watch: List<String>, self: List<String>, min: Int = 6) =
        Task(kind, what, reps, listOf("ruled", "blank"), watch, "Заметно ровнее, чем в первой попытке; хватит 1–2 удачных строк.",
            emptyList(), self, min, text, slant)
    return when (id) {
        "circles" -> t(Kind.CIRCLES, "Нарисуйте ряд из 8 кругов одного размера, не отрывая руку внутри круга.", "2 ряда по 8", watch = listOf("Круг замкнулся без «хвоста»", "Размер одинаков", "Форма не вытянута"), self = listOf("Все круги замкнуты?", "Размеры похожи?"))
        "waves" -> t(Kind.WAVES, "Волна без отрыва через всю строку: 10 одинаковых «горбов».", "3 строки", watch = listOf("Высота горбов одинакова", "Шаг одинаков", "Рука не напряжена"), self = listOf("Горбы одной высоты?", "Ритм ровный?"))
        "parallel" -> t(Kind.LINES_PARALLEL, "Серия из 15 наклонных штрихов на равном расстоянии друг от друга.", "2 строки", slant = 20f, watch = listOf("Штрихи параллельны", "Промежутки равны", "Нет «дрожи» на линии"), self = listOf("Штрихи параллельны?", "Промежутки равны?"))
        "row" -> t(Kind.LETTER_ROW, "Напишите букву «$letter» 10 раз подряд раздельно, с равными промежутками.", "2–3 строки", watch = listOf("Одинаковая высота", "Одинаковая форма", "Равные промежутки"), self = listOf("Буквы одной высоты?", "Узнаётся ли каждая?"))
        "slant" -> t(Kind.SLANT, "Напишите строку из 'ииии' / 'ллл' с наклоном около 20° вправо.", "3 строки", slant = 20f, watch = listOf("Все стойки наклонены одинаково", "Угол не «плывёт» к концу строки"), self = listOf("Наклон везде одинаков?"))
        "line" -> { val s = pick(w.sentences["short"].orEmpty(), r, "Мама мыла раму."); t(Kind.SENTENCES, "Перепишите: «$s»", "3 раза, каждая в новой строке", s, watch = listOf("Низ букв лежит на линии", "Строка не «плывёт» вверх/вниз"), self = listOf("Строка ровная?", "Читается легко?")) }
        "breath" -> { val s = pick(w.rhythm.ifEmpty { w.sentences["rhythm"].orEmpty() }, r, "Дом стоит у реки."); t(Kind.SENTENCES, "Перепишите, держа между словами пробел шириной в букву «о»: «$s»", "3 раза", s, watch = listOf("Пробелы равны", "Слова не слипаются"), self = listOf("Пробелы одинаковые?")) }
        "joins" -> { val p = (1..4).joinToString(" ") { pick(w.pairs, r, "ол") }; t(Kind.JOINS, "Пропишите сочетания слитно: $p", "2 строки", p, watch = listOf("Соединения плавные", "Нет разрывов внутри сочетания"), self = listOf("Соединения плавные?")) }
        "glyph" -> t(Kind.GLYPH, "Напишите букву «$letter» крупно (в одну клетку 3×3 см), как на схеме.", "3 попытки, возьмите лучшую", letter, watch = listOf("Порядок штрихов", "Пропорции овала/палочки", "Наклон"), self = listOf("Похоже на схему?", "Порядок штрихов соблюдён?"))
        else -> { val g = pick(w.groups.keys.toList(), r, "simple"); val words = (1..5).joinToString(" ") { w.word(g, r) }; t(Kind.WORDS, "Перепишите: $words", "2 раза", words, watch = listOf("Высота букв", "Равномерность"), self = listOf("Слова аккуратные?")) }
    }
}

private val DEFECTS = listOf(
    "slant" to "Наклон «гуляет»", "height" to "Прыгает высота букв", "baseline" to "Строка «пляшет»",
    "spacing" to "Неравные промежутки", "size" to "Размер растёт или уменьшается",
)

@Composable
fun GameScreen(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val id by vm.arg.collectAsState()
    val content = state.content ?: return
    val g = GAMES.firstOrNull { it.id == id }
    var seed by remember(id) { mutableStateOf(System.nanoTime()) }
    var mode by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(id) { vm.startTimer(); onDispose { vm.leaveTimed() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        BackHeader(g?.title ?: "Игра", { vm.back() })
        if (g == null) return@Column
        Txt("Навык: ${g.skill}", 13, C.gold)
        Txt(g.desc, 14, C.muted, modifier = Modifier.padding(bottom = 12.dp))
        if (g.id == "findErr") { FindError(vm); return@Column }
        val task = remember(id, seed) { makeTask(content, id, Random(seed), state.snap.profile.sessionMin) }
        TaskCard(vm, content, "game:$id", g.title, task, mode ?: state.snap.profile.checkMode, { mode = it }, 0)
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Другое задание") { seed = System.nanoTime() }
        Spacer(Modifier.height(100.dp))
    }
}

@Composable
private fun FindError(vm: AppViewModel) {
    val words = listOf("малина", "радость", "море", "письмо", "зимний", "ветер", "цветок", "школа")
    var round by remember { mutableStateOf(0) }
    var correct by remember { mutableStateOf(0) }
    var rnd by remember { mutableStateOf(Random(System.nanoTime())) }
    val total = 8
    val defect = remember(round) { DEFECTS[rnd.nextInt(DEFECTS.size)] }
    val word = remember(round) { words[rnd.nextInt(words.size)] }
    var answer by remember(round) { mutableStateOf<String?>(null) }
    if (round >= total) {
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp)) {
                Txt("Верно $correct из $total", 22, weight = FontWeight.SemiBold)
                Txt("Чем лучше вы видите дефекты в чужом письме, тем быстрее исправляете их в своём. Очков здесь нет — важно только узнавать типичные ошибки.", 14, C.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Ещё раз") { round = 0; correct = 0; rnd = Random(System.nanoTime()) }
        return
    }
    Txt("Вопрос ${round + 1} из $total", 13, C.muted)
    Glass(Modifier.fillMaxWidth().padding(vertical = 10.dp), shape = RoundedCornerShape(22.dp)) {
        DefectSample(word, defect.first, true, Modifier.fillMaxWidth().height(130.dp).padding(8.dp))
    }
    Txt("Что здесь не так?", 16, weight = FontWeight.Medium)
    Spacer(Modifier.height(8.dp))
    for ((k, label) in DEFECTS) {
        val a = answer
        val tint = when { a == null -> C.glass; k == defect.first -> C.good.copy(alpha = 0.3f); k == a -> C.bad.copy(alpha = 0.3f); else -> C.glass }
        Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(18.dp), tint = tint,
            onClick = if (a == null) ({ answer = k; if (k == defect.first) correct++ }) else null) {
            Txt(label, 15, modifier = Modifier.padding(14.dp))
        }
    }
    if (answer != null) {
        Spacer(Modifier.height(10.dp))
        Txt(if (answer == defect.first) "Верно." else "Здесь: ${defect.second.lowercase()}.", 14, if (answer == defect.first) C.good else C.bad)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Дальше") { round++ }
    }
}
