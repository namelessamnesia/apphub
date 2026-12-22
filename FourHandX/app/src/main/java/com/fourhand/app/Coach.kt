package com.fourhand.app

import com.fourhand.app.data.Entry
import com.fourhand.app.data.Snapshot

/** A drill progresses from the motion to a short line of actual writing. */
data class Drill(
    val id: String, val title: String, val metrics: Set<String>,
    val warm: String, val row: String, val technique: String,
    val words: String, val line: String, val check: String, val fix: String,
    val font: String = "marck"
)

val drills = listOf(
    Drill("height", "Высота букв", setOf("HEIGHT", "SHAPE"),
        "Поставьте две точки в начале и конце строки на высоте строчной буквы. Соедините их тонкой линией.",
        "и и и   ш ш ш   иш ши", "Ведите стойки между двумя линиями. Через каждые три буквы сверяйте высоту с первой.",
        "тишина   мыши   шины", "Мыши шуршали в тишине.",
        "Верхушки «и» и «ш» касаются одной линии?", "Увеличьте высоту до одной клетки и сначала напишите только три стойки."),
    Drill("line", "Ровная строка", setOf("EVENNESS", "LAYOUT", "STRAIGHT"),
        "Проведите короткие линии между парами точек. Взгляд переводите к следующей точке заранее.",
        "он   но   оно   окно", "Отметьте карандашом середину и конец строки. Сверяйте с ними низ овалов.",
        "окно   полотно   молоко", "На окне тонкая полоска света.",
        "Первая и последняя буквы стоят на одной линии?", "Сократите строку вдвое и передвиньте лист, когда руке станет тесно."),
    Drill("oval", "Чистые овалы", setOf("ROUNDNESS", "CLOSURE", "FORM_MATCH"),
        "Нарисуйте пять крупных овалов против часовой стрелки. Начните каждый чуть правее верхней точки.",
        "о о о   а а а   од до", "Вернитесь в точку входа, прежде чем вести соединение. Следите за зазором сверху.",
        "вода   лодка   облако", "Облако плыло над водой.",
        "Овалы замкнуты без петли в месте стыка?", "Отметьте точку входа карандашом. Замкните три овала, затем добавьте соединение."),
    Drill("joins", "Связное письмо", setOf("RHYTHM"),
        "Нарисуйте ряд пологих дуг. Повторите его с непрерывным выходом вверх из каждой дуги.",
        "ли ил   мя ям   ол ло", "Замедлитесь на выходе из первой буквы. Сохраняйте просвет перед началом второй.",
        "лилия   поляна   земля", "На поляне зацвели лилии.",
        "Каждую букву в паре можно прочесть отдельно?", "Разведите пару на полклетки и добавьте один лёгкий переход между буквами."),
    Drill("space", "Интервалы и ритм", setOf("SPACING", "WORD_SPACING"),
        "Чередуйте по три коротких штриха и один широкий пробел. Повторите четыре группы.",
        "ни   ми   шин   ним", "Оставляйте между словами место под строчную «о». Внутри слова просвет должен быть уже.",
        "синее небо   тихий лес", "В синем небе плывут облака.",
        "Пробелы между словами легко отличить от внутренних?", "Временно впишите в пробелы карандашное «о» и повторите без разметки."),
    Drill("slant", "Устойчивый наклон", setOf("SLANT_STAB", "SLANT_TARGET", "PARALLEL"),
        "Проведите пять параллельных линий в удобном наклоне. Продлите мысленно соседние линии.",
        "ппп   ттт   ии   пти", "Выберите одну стойку как образец. Сравнивайте с ней начало и конец каждой группы.",
        "птица   тени   нити", "Тонкие нити тянутся к окну.",
        "Стойки в конце строки параллельны первым?", "Проведите три направляющие через равные промежутки. Пишите между ними."),
    Drill("contrast", "Похожие буквы", emptySet(),
        "Напишите «и» и «ш» крупно. Посчитайте нижние повороты, затем добавьте «м» с острым входом.",
        "иш ши   им ми   лм мл", "Сохраните разное начало у «л» и «и». После каждого слова закройте образец и прочтите запись.",
        "миша   шина   миля   лилия", "Миша нашёл шишки под елью.",
        "Без контекста различимы «и», «ш», «м» и «л»?", "Обведите только первые штрихи трудной пары. Перепишите её с раздельным входом."),
    Drill("numbers", "Цифры и даты", emptySet(),
        "Разметьте десять клеток. В каждой проведите одну вертикаль или овал с одинаковыми полями.",
        "17 71   36 63   08 80   29 92   45 54", "Сравните открытые участки у 3 и 8, угол у 1 и 7. Выровняйте разряды.",
        "12.04.2027     18:35     1 450,00", "Встреча 21.06 в 16:30, зал 307.",
        "Все числа читаются без сверки с образцом?", "Выпишите только пару, которую путаете. Чередуйте цифры в соседних клетках."),
    Drill("brush", "Брашпен · контраст", emptySet(),
        "Кистью сделайте пять тонких восходящих и пять широких нисходящих линий. Обычной ручкой утолщайте спуск повторным проходом.",
        "u u u   n n n   un nu", "Ослабляйте нажим до начала поворота. Сначала разделяйте подъём и спуск, затем соедините.",
        "luna   minimum   bloom", "Let the moon bloom.",
        "Переход от широкого штриха к тонкому плавный?", "Остановитесь в нижней точке, снимите нажим и начните подъём тонкой линией.", "kaushan"),
    Drill("italic", "Italic · широкое перо", emptySet(),
        "Плоским пером проведите вертикали и горизонтали, сохраняя срез под углом 45° к строке. Можно сложить два карандаша вместе.",
        "i l i   n m n   a d a", "Возьмите высоту строчной в пять ширин пера. Не вращайте срез при выходе из арки.",
        "ink   line   hand   form", "A quiet line of ink.",
        "У одинаковых штрихов совпадают толщина и срезы?", "Вернитесь к коротким вертикалям. Проверяйте угол верхней грани после каждого штриха.", "fondamento"),
    Drill("loop", "Петли и выносные элементы", emptySet(),
        "Отметьте верхнюю и нижнюю границы выносных элементов. Нарисуйте по четыре петли вверх и вниз.",
        "у у у   д д д   ду уд   ву ув", "Ведите длинную часть петли по наклону стоек. Оставьте внутри просвет.",
        "дудка   утро   воздух", "Утром над прудом тихо.",
        "Петли одной глубины и не касаются соседней строки?", "Увеличьте межстрочный интервал и укоротите петлю до одной высоты строчной."),
    Drill("tempo", "Беглость без потери формы", emptySet(),
        "Напишите свою фамилию один раз медленно и один раз в темпе обычной заметки. Найдите первую потерявшую форму букву.",
        "ре ер   те ет   ст тр", "Пишите пару за один спокойный выдох. Повторите чуть быстрее, пока обе буквы остаются различимы.",
        "ветер   встреча   тетрадь", "Ветер листает страницы тетради.",
        "Быстрая строка читается так же легко, как медленная?", "Вернитесь к последнему разборчивому темпу. Ускоряйте только знакомые сочетания.")
)

data class Round(val name: String, val seconds: Int, val sample: String, val instruction: String)
val durations = listOf(5, 10, 15, 25)

fun Drill.rounds(minutes: Int, difficulty: Int): List<Round> {
    val total = minutes.coerceIn(5, 25) * 60
    val challenge = when (difficulty) {
        0 -> "Разделите строку на короткие части и сверяйте каждую с образцом."
        2 -> "Прочтите строку, закройте образец и напишите по памяти. Затем повторите в обычном темпе."
        else -> "Перепишите строку медленно, затем в привычном темпе."
    }
    return listOf(
        Round("Разминка", total / 5, "", warm),
        Round("Элемент", total * 3 / 10, row, technique),
        Round("В словах", total / 5, words, "Сначала напишите каждое слово отдельно. Подчеркните самый удачный фрагмент и повторите его в следующей строке."),
        Round("В строке", total * 3 / 10, line, challenge)
    )
}

data class Recommendation(val drill: Drill, val reason: String)

fun recommend(s: Snapshot, today: Long): Recommendation {
    val history = s.entries.filter { it.lessonId.startsWith("game:coach:") }
        .sortedByDescending { it.ts }.groupBy { it.lessonId.substringAfterLast(':') }
    val recent = history.mapValues { dayOf(it.value.first().ts) }
    val available = drills.filter { recent[it.id] != today }.ifEmpty { drills }
    if (s.profile.repeatWeak) {
        // An independently successful day extends the interval to 3, 7, then 14 days.
        val due = available.mapNotNull { d ->
            val attempts = history[d.id] ?: return@mapNotNull null
            val wins = attempts.distinctBy { dayOf(it.ts) }.takeWhile { it.self.firstOrNull() == 2 }.size
            val deadline = dayOf(attempts.first().ts) + listOf(1,3,7,14)[wins.coerceAtMost(3)]
            if (deadline <= today) d to deadline else null
        }.minByOrNull { it.second }
        if (due != null) return Recommendation(due.first, "Пора повторить • по вашей последней самопроверке")
        for (metric in weakMetrics(s, 14)) {
            val d = available.firstOrNull { metric in it.metrics } ?: continue
            val photo = s.entries.filter { metric in it.scores }.maxOfOrNull { it.ts } ?: continue
            if ((history[d.id]?.firstOrNull()?.ts ?: 0L) < photo)
                return Recommendation(d, "По фото • " + metricLabel(metric).lowercase())
        }
    }
    val start = listOf(0, 3, 8)[s.profile.level.coerceIn(0, 2)]
    val rotation = drills.drop(start) + drills.take(start)
    return Recommendation(rotation.filter { it in available }.minBy { recent[it.id] ?: Long.MIN_VALUE },
        if (history.isEmpty()) "По вашему уровню" else "Следующая тема")
}

fun Entry.titleFor(content: com.fourhand.app.data.Content): String = when {
    lessonId.startsWith("game:coach:") -> drills.find { it.id == lessonId.substringAfterLast(':') }?.title ?: "Тренировка"
    lessonId.startsWith("game:ink:") -> "Обводка • " + lessonId.substringAfterLast('.')
    lessonId == "game:speed" -> "Минута письма • ${readableWords ?: 0} слов/мин"
    lessonId == "game:free" -> "Свободная практика"
    else -> content.lessons[lessonId]?.title ?: "Практика"
}
