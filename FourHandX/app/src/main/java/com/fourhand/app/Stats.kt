package com.fourhand.app

import com.fourhand.app.analysis.Kind
import com.fourhand.app.analysis.Metric
import com.fourhand.app.data.Content
import com.fourhand.app.data.Course
import com.fourhand.app.data.Entry
import com.fourhand.app.data.Lesson
import com.fourhand.app.data.Snapshot
import java.time.Instant
import java.time.ZoneId

fun dayOf(ts: Long): Long = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

fun activeDays(s: Snapshot): Set<Long> {
    val d = HashSet<Long>()
    for ((k, v) in s.secLog) if (v > 0) d.add(k)
    for (e in s.entries) d.add(dayOf(e.ts))
    return d
}

/** Серия занятых дней подряд; сегодняшний пропуск не обрывает серию до конца дня. */
fun streakOf(s: Snapshot, today: Long): Int {
    val d = activeDays(s)
    var day = if (today in d) today else today - 1
    var n = 0
    while (day in d) { n++; day-- }
    return n
}

fun secInRange(s: Snapshot, fromDay: Long, toDay: Long): Int {
    var t = 0
    for ((k, v) in s.secLog) if (k in fromDay..toDay) t += v
    return t
}

fun courseProgress(c: Course, s: Snapshot): Float =
    if (c.lessons.isEmpty()) 0f else c.lessons.count { it.id in s.completed }.toFloat() / c.lessons.size

/** Этап основного курса, с которого предлагаем начать: «хочу развивать стиль» уже умеет писать — начнём с соединений. */
fun startStageFor(level: Int): Int = if (level >= 2) 4 else 0

/**
 * Урок для кнопки «Продолжить»: первый непройденный начиная с выбранного этапа. Пропущенное в начале
 * не теряется: когда всё дальше пройдено, предлагаем вернуться к нему.
 */
fun currentLesson(content: Content, s: Snapshot): Lesson? {
    val path = content.writing()
    for (c in path) if (c.order >= s.profile.startStage) for (l in c.lessons) if (l.id !in s.completed) return l
    for (c in path) for (l in c.lessons) if (l.id !in s.completed) return l
    return null
}

/** Подпись плитки буквы в сетке алфавита: «Буква «Аа»» -> «Аа». */
fun letterTileLabel(l: Lesson): String = l.title.substringAfter('«').substringBefore('»')

/** Какие виды упражнений тренируют каждый показатель (для рекомендаций). */
val METRIC_KINDS: Map<String, List<Kind>> = mapOf(
    "EVENNESS" to listOf(Kind.LINES_HORIZONTAL, Kind.WAVES, Kind.SENTENCES, Kind.TEXT),
    "HEIGHT" to listOf(Kind.LETTER_ROW, Kind.WORDS, Kind.CIRCLES),
    "SLANT_STAB" to listOf(Kind.SLANT, Kind.LINES_PARALLEL, Kind.LETTER_ROW),
    "SLANT_TARGET" to listOf(Kind.SLANT),
    "SPACING" to listOf(Kind.LETTER_ROW, Kind.JOINS, Kind.LINES_PARALLEL),
    "WORD_SPACING" to listOf(Kind.SENTENCES, Kind.WORDS),
    "ROUNDNESS" to listOf(Kind.CIRCLES, Kind.LOOPS),
    "CLOSURE" to listOf(Kind.CIRCLES),
    "SHAPE" to listOf(Kind.LETTER_ROW, Kind.ARCS),
    "PARALLEL" to listOf(Kind.LINES_PARALLEL),
    "STRAIGHT" to listOf(Kind.LINES_PARALLEL, Kind.LINES_HORIZONTAL),
    "RHYTHM" to listOf(Kind.WAVES, Kind.LOOPS),
    "LAYOUT" to listOf(Kind.TEXT, Kind.SENTENCES),
    "FORM_MATCH" to listOf(Kind.GLYPH),
)

/** Ряд значений показателя по времени (только измеренные по фото). */
fun Entry.reliable(metric: String) = metric in scores && (confidence[metric] ?: 100) >= 50

fun metricSeries(s: Snapshot, metric: String): List<Pair<Long, Int>> =
    s.entries.filter { it.reliable(metric) }.sortedBy { it.ts }.map { it.ts to it.scores[metric]!! }

/** Текущий уровень показателя: среднее по последним трём измерениям. */
fun latestScores(s: Snapshot): Map<String, Int> {
    val res = LinkedHashMap<String, Int>()
    val keys = s.entries.flatMap { it.scores.keys }.toSet()
    for (k in keys) {
        val last = metricSeries(s, k).takeLast(3).map { it.second }
        if (last.isNotEmpty()) res[k] = last.average().toInt()
    }
    return res
}

fun metricLabel(key: String): String = Metric.parse(key)?.label ?: key

/** Слабые показатели (по возрастанию оценки), для которых уже есть измерения. */
fun weakMetrics(s: Snapshot, limit: Int = 3): List<String> =
    latestScores(s).entries.filter { it.value < 75 }.sortedBy { it.value }.take(limit).map { it.key }

/** Уроки, подходящие для тренировки показателя; сначала невыполненные. */
fun lessonsFor(metric: String, content: Content, s: Snapshot): List<Lesson> {
    val kinds = METRIC_KINDS[metric] ?: return emptyList()
    val all = content.lessons.values.filter { l -> l.tasks.any { it.kind in kinds } }
    return all.sortedBy { if (it.id in s.completed) 1 else 0 }
}

/** Самооценка по записи: доля ответов «да» (1.0 — всё получается). */
fun selfScore(e: Entry): Float? = if (e.self.isEmpty()) null else e.self.sum().toFloat() / (2f * e.self.size)

fun entriesOf(s: Snapshot, lessonId: String): List<Entry> = s.entries.filter { it.lessonId == lessonId }
