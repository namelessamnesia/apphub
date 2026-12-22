package com.fourhand.app.analysis

import kotlin.math.roundToInt

/** Типы упражнений. Определяют, какие параметры измеряются по фото (см. docs/CONTENT_SCHEMA.md). */
enum class Kind {
    LINES_PARALLEL, LINES_HORIZONTAL, WAVES, ARCS, CIRCLES, LOOPS, SPIRAL, LETTER_ROW, JOINS,
    WORDS, SENTENCES, TEXT, SLANT, SPEED, GLYPH, NONE;

    /** Можно ли проверить это упражнение по фото. */
    val checkable: Boolean get() = this != NONE

    companion object {
        fun parse(s: String?): Kind = values().firstOrNull { it.name == s } ?: NONE
    }
}

/** Независимые параметры качества письма. Единого «общего балла» нет намеренно. */
enum class Metric(val label: String) {
    EVENNESS("Ровность строки"),
    HEIGHT("Высота и размер"),
    SLANT_STAB("Стабильность наклона"),
    SLANT_TARGET("Заданный наклон"),
    SPACING("Интервалы"),
    WORD_SPACING("Интервалы между словами"),
    ROUNDNESS("Форма окружностей"),
    CLOSURE("Замкнутость"),
    SHAPE("Согласованность формы"),
    PARALLEL("Параллельность"),
    STRAIGHT("Прямизна штрихов"),
    RHYTHM("Ритм"),
    LAYOUT("Расположение текста"),
    FORM_MATCH("Структура буквы");

    companion object {
        fun parse(s: String?): Metric? = values().firstOrNull { it.name == s }
    }
}

enum class Paper { RULED, GRID, BLANK, PLANNER, NOTEBOOK }

class Spec(
    val kind: Kind,
    val paper: Paper = Paper.BLANK,
    val targetSlant: Float? = null,
    /** Для окружностей: целевое отношение осей (1.0 — круг); null — оценивается только одинаковость форм. */
    val targetAspect: Float? = null,
    /** Эталон буквы для GLYPH (ломаные в координатах сетки глифов, см. Glyphs.kt). */
    val template: List<List<Pt>>? = null,
)

class MetricResult(
    val metric: Metric,
    /** 0..100 или null, если показатель не удалось оценить уверенно. */
    val score: Int?,
    /** Достоверность 0..1 (зависит от количества измеренных элементов). */
    val confidence: Float,
    /** Измеренная величина человеческим языком, например «разброс 14 %». */
    val value: String,
    /** Пояснение на основе фактических измерений либо причина, почему оценки нет. */
    val comment: String,
)

/** Элемент разметки поверх снимка (координаты в пикселях изображения [Analysis.flat]). */
class Mark(val kind: Int, val x1: Float, val y1: Float, val x2: Float, val y2: Float, val warn: Boolean) {
    companion object { const val LINE = 0; const val BOX = 1 }
}

/** Проблема фотографии: уровень 2 — анализ невозможен, 1 — предупреждение. */
class Issue(val level: Int, val text: String)

class Analysis(
    val issues: List<Issue>,
    val metrics: List<MetricResult>,
    val marks: List<Mark>,
    val notes: List<String>,
    /** Обработанное изображение (выровненный свет): его же сохраняет архив. */
    val flat: Gray?,
    val bands: List<Band> = emptyList(),
    val glyphMask: BooleanArray? = null,
    val quality: String = "",
) {
    val blocked: Boolean get() = issues.any { it.level >= 2 }
}

internal fun score(v: Double, good: Double, bad: Double): Int {
    val t = ((v - good) / (bad - good)).coerceIn(0.0, 1.0)
    return (100.0 * (1.0 - t)).roundToInt()
}

internal fun pct(v: Double): String = "${(v * 100).roundToInt()} %"
