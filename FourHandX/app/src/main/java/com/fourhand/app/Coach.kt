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
    Drill("oval", "Чистые овалы", setOf("ROUNDNESS", "CLOSURE"),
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
            val photo = s.entries.filter { it.reliable(metric) }.maxOfOrNull { it.ts } ?: continue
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
    lessonId == "game:page" -> "Разбор страницы"
    lessonId.startsWith("game:plan:") -> "План • " + lessonId.substringAfterLast(':')
    lessonId.startsWith("game:dictation") -> "Диктант"
    lessonId == "game:fresh" -> "Новый текст • ${readableWords ?: 0} слов/мин"
    lessonId == "game:speed" -> "Минута письма • ${readableWords ?: 0} слов/мин"
    lessonId == "game:free" -> "Свободная практика"
    else -> content.lessons[lessonId]?.title ?: "Практика"
}

data class LetterTask(val pair: String, val words: String, val challenge: String, val tip: String)

// Three separate sets: comparison, guided practice, transfer to new words.
private val tasksByLetter = listOf(
    "а о|рама лампа карман|трава стакан|Замкните овал и добавьте правую стойку.",
    "б в|бок обед бант|рыба берег|Вытяните верхний штрих вправо над овалом.",
    "в б|вода сова веко|ветер гавань|Сохраните два просвета разной высоты.",
    "г ч|гора уголь круг|гараж луг|Сделайте верхний поворот мягким.",
    "д а|дом вода дым|сад дорога|Опустите петлю под строку и вернитесь к основанию.",
    "е с|ель река лес|дело берег|Оставьте просвет внутри входной петли.",
    "ё е|ёлка мёд тёплый|лёд звёзды|Поставьте две раздельные точки над серединой буквы.",
    "ж х|жук нож ужин|жара лужа|Сведите боковые дуги к середине стойки.",
    "з э|зима ваза газ|зонт гроза|Разделите верхний и нижний повороты.",
    "и ш|мир лиса нити|тихий книга|Проверьте число стоек и нижних поворотов.",
    "й и|май чай край|лёгкий тёплый|Проведите короткую дужку над серединой, оставив просвет.",
    "к н|кот окно лук|книга сумка|Соедините обе ветви в середине стойки.",
    "л м|лес полка зал|липа мел|Начните с низкого входа и поднимитесь к вершине.",
    "м ш|мир мама дом|мыло зима|Оставьте заметными обе вершины и впадину.",
    "н п|нос окно сон|нота весна|Проверьте высоту перекладины.",
    "о а|око окно слово|озеро море|Замкните овал в точке входа без узла.",
    "п т|пол липа суп|песня тропа|Оставьте один верхний поворот.",
    "р п|рис гора сыр|ручей парк|Продлите стойку ниже строки.",
    "с е|сон коса лес|снег весна|Сохраните открытый просвет справа.",
    "т п|тень лето кот|трава мост|Сверьте число стоек с выбранной прописью.",
    "у и|утро луна лук|угол друг|Опустите петлю под строку без резкого излома.",
    "ф р|фото кафе шарф|форма график|Сравните ширину двух овалов у стойки.",
    "х ж|ход ухо мох|холод орех|Поместите встречу дуг в середину буквы.",
    "ц и|цвет лицо огурец|цена дворец|Добавьте короткий хвостик под строкой справа.",
    "ч г|чай ручей мяч|часы дочь|Оставьте открытый верх и прямую правую стойку.",
    "ш и|шум каша мышь|шина малыш|Отсчитайте три стойки и два внутренних просвета.",
    "щ ш|щука роща плащ|щётка овощ|Проверьте хвостик справа после третьей стойки.",
    "ъ ь|съезд объём подъём|объект разъезд|Сохраните короткую верхнюю полку слева.",
    "ы ь|сыр рыба дым|лыжи мысль|Не потеряйте вторую стойку после петли.",
    "ь ъ|день соль конь|тень дверь|Держите полукруг в нижней половине буквы.",
    "э з|эхо поэт экран|этюд этаж|Проверьте средний штрих и открытый левый край.",
    "ю о|юла ключ юг|юмор уют|Оставьте просвет между стойкой и овалом.",
    "я а|яма маяк моя|яблоко семья|Сохраните просвет петли и наклон левой ножки."
).associate { s ->
    val (pair,words,new,tip) = s.split('|')
    pair.first() to LetterTask(pair,words,new,tip)
}

fun glyphId(c: Char) = if (c.isUpperCase()) "ru.upper.$c" else "ru.lower.$c"
fun letterTask(c: Char) = tasksByLetter.getValue(c.lowercaseChar()).let {
    if (c.isUpperCase()) it.copy(pair = it.pair.uppercase(), words = it.words.uppercase(),
        challenge = it.challenge.uppercase(), tip = if (c == 'А') "Соедините наклонные стойки перекладиной."
        else "Сверьте начало, высоту и окончание заглавной буквы с анимацией.") else it
}

fun Entry.needsReview() = issue.isNotEmpty() || (traceCoverage ?: 100) < 75 || (tracePrecision ?: 100) < 75

data class Review(val letter: Char, val date: Long, val wins: Int, val reason: String)
fun reviews(s: Snapshot, today: Long): List<Review> {
    if (!s.profile.repeatWeak) return emptyList()
    val records = s.entries.filter { it.mode == 2 && it.lessonId.startsWith("game:ink:") ||
        (it.kind == "GLYPH" && it.reliable("FORM_MATCH") && it.note.length == 1) }
    return records.groupBy { if (it.mode == 2) it.lessonId.last() else it.note.first() }.mapNotNull { (ch,list) ->
        if (ch.lowercaseChar() !in tasksByLetter) return@mapNotNull null
        val attempts = list.sortedByDescending { it.ts }
        val relevant = attempts.filter { it.needsReview() || it.memory || (it.scores["FORM_MATCH"] ?: 100) < 75 }
        val first = relevant.firstOrNull() ?: attempts.first()
        val wins = relevant.takeWhile { it.memory && !it.needsReview() }.distinctBy { dayOf(it.ts) }.size
        val delay = listOf(1,3,7,14)[wins.coerceAtMost(3)]
        val reason = when {
            wins > 0 -> "Закрепите без подсказок"
            first.mode == 1 -> "Форма по фото"
            first.issue == "part" -> "Проверить детали"
            first.issue in listOf("order","direction","lift") -> "Повторить движение"
            first.needsReview() -> "Уточнить форму"
            else -> "Попробовать по памяти"
        }
        Review(ch,dayOf(first.ts)+delay,wins,reason)
    }.filter { it.date <= today }.sortedBy { it.date }
}

fun paceAdvice(records: List<Entry>): String {
    val trials = records.filter { it.attempted != null && it.readableWords != null && it.attempted-it.skipped >= 5 }.take(12)
    val clear = trials.filter { it.readableWords!! >= .9*(it.attempted!!-it.skipped) }
    val best = clear.maxOfOrNull { it.readableWords!! }
    if (trials.size < 3 || best == null) return "Сравните три замера при разном темпе. Цель — прочитать с первого раза хотя бы 9 слов из 10."
    val loss = trials.filter { it !in clear && it.attempted!!-it.skipped > best }.minOfOrNull { it.attempted!!-it.skipped }
    return "Лучший результат при читаемости от 90% • $best слов/мин." +
        if (loss != null) " При $loss написанных словах за минуту читаемость снижалась. Попробуйте чуть замедлиться." else ""
}

fun planDays(s: Snapshot): Int = if (s.profile.planStart < 0) 0 else
    s.entries.filter { it.lessonId.startsWith("game:plan:") }
        .map { dayOf(it.ts) }.distinct().count { it >= s.profile.planStart }

fun planLetter(day: Int): Char {
    val lower = "оаиейлмптшщжхцчгвбдруфкнзэсёяюьыъ"
    return lower[(day-1)%lower.length].let { if (day in 34..66) it.uppercaseChar() else it }
}

fun freshText(content: com.fourhand.app.data.Content?, seed: Long, words: Int): String {
    val corpus = content?.words?.sentences?.values?.flatten().orEmpty().filter { it.length in 16..120 }
        .ifEmpty { listOf("Дорога ведёт через лес к тихой реке.", "В саду тихо шелестят листья.") }
    val lines = corpus.distinct().shuffled(kotlin.random.Random(seed))
    val result = mutableListOf<String>()
    var n = 0
    while (n < words) {
        val next = lines[result.size%lines.size].trim()
        result.add(next); n += next.split(' ').size
    }
    return result.joinToString(" ")
}
