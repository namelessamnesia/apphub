package com.example.neuplayer

import android.content.Context

// Семейства тем для меню «Оформление».
//
// Темы вроде «Серебро · Сталь», «Серебро · Завиток», «Mayhem · Оранж» и «Mayhem · Серая» — это одна тема в нескольких вариантах.
// В списке они теперь одна карточка с кнопками-вариантами. Сами темы (`Colorways`, ключи, наборы вида, виджет,
// «Тема по артисту», сохранённый выбор) не меняются: семейство — только способ показать их в меню.
//
// Как темы попадают в семейство:
//   1. Явно, по таблице [ThemeFamilies.explicit] (ключ темы → семейство и имя варианта).
//   2. Само, по названию: всё, что до « · », — семейство, остальное — вариант
//      («Mayhem · Оранж» → семейство «Mayhem», вариант «Оранж»; «Серебро · Сталь · Завиток» → «Серебро», «Сталь · Завиток»).
//      Если с таким началом одна тема (как «Brodinski · Brava») — семейства нет, она остаётся одиночной.
//   3. «Стихии» — особое семейство: десять вариантов — десять стихий.
// Чтобы собрать новое семейство, достаточно назвать темы «Имя · Вариант» или добавить строку в [ThemeFamilies.explicit].

/** Вариант в семействе тем (или единственная тема карточки). */
class ThemeVariant(
    val colors: Colorway,
    /** Короткое имя на кнопке варианта: «Оранж», «Серая», «Сталь · Завиток». */
    val short: String,
    /** Только у семейства «Стихии»: какая это стихия. */
    val element: Element? = null
) {
    /** Что запоминаем как «последний выбранный вариант» семейства. */
    val id: String get() = element?.key ?: colors.key
}

/** Одна карточка в списке тем: одиночная тема или семейство из нескольких вариантов. */
class ThemeEntry(val key: String, val label: String, val variants: List<ThemeVariant>) {
    val isFamily: Boolean get() = variants.size > 1
    val dark: Boolean get() = variants.any { !it.colors.light }
    val light: Boolean get() = variants.any { it.colors.light }

    /** Строка для поиска: название карточки и названия всех её тем, без регистра и без «ё». */
    val search: String = (label + " " + variants.joinToString(" ") { it.colors.label + " " + it.short }).normalized()
}

/** Для поиска: нижний регистр и «ё» = «е». */
fun String.normalized(): String = lowercase().replace('ё', 'е')

object ThemeFamilies {
    private const val SEP = " · "
    private const val LAST = "fam_"

    private class Rule(val family: String, val short: String)

    /** Темы, которые не вписываются в правило «Имя · Вариант», но должны стоять в одном семействе. */
    private val explicit: Map<String, Rule> = mapOf(
        "mercury" to Rule("Металл", "Хром"),
        "obsidian" to Rule("Металл", "Обсидиан"),
        "gunslinger" to Rule("Стрелок", "I"),
        "gunslinger2" to Rule("Стрелок", "II")
    )

    /** Встроенные темы одной сборкой: порядок как в [Colorways.all], семейство стоит на месте своей первой темы. */
    val builtIn: List<ThemeEntry> by lazy { build() }

    private fun build(): List<ThemeEntry> {
        val groups = LinkedHashMap<String, MutableList<ThemeVariant>>()
        val names = HashMap<String, String>()
        for (c in Colorways.all) {
            if (c.key == "elements") {
                groups["elements"] = Element.entries.map { ThemeVariant(elementColorway(it), it.label, it) }.toMutableList()
                names["elements"] = "Стихии"
                continue
            }
            val rule = explicit[c.key]
            val family: String
            val short: String
            if (rule != null) {
                family = rule.family
                short = rule.short
            } else if (c.label.contains(SEP)) {
                family = c.label.substringBefore(SEP)
                short = c.label.substringAfter(SEP).replaceFirstChar { it.titlecase() }
            } else {
                family = ""
                short = c.label
            }
            val key = if (family.isEmpty()) c.key else "fam:$family"
            groups.getOrPut(key) { mutableListOf() }.add(ThemeVariant(c, short))
            if (!names.containsKey(key)) names[key] = if (family.isEmpty()) c.label else family
        }
        return groups.map { (key, list) ->
            if (list.size == 1 && list[0].element == null) ThemeEntry(list[0].colors.key, list[0].colors.label, list)
            else ThemeEntry(key, names.getValue(key), list)
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("neu", Context.MODE_PRIVATE)

    fun isSelected(v: ThemeVariant): Boolean =
        if (v.element != null) Look.colors.key == "elements" && Look.element == v.element
        else Look.colors.key == v.colors.key

    /** Карточка, к которой относится включённая сейчас тема. */
    fun current(entries: List<ThemeEntry>): ThemeEntry? = entries.firstOrNull { e -> e.variants.any { isSelected(it) } }

    /** Вариант, который последний раз выбирали в семействе (в первый раз — первый). */
    fun last(ctx: Context, entry: ThemeEntry): ThemeVariant {
        if (!entry.isFamily) return entry.variants.first()
        val id = prefs(ctx).getString(LAST + entry.key, null)
        return entry.variants.firstOrNull { it.id == id } ?: entry.variants.first()
    }

    /** Включённый вариант или, если карточка не включена, тот, что выбирали последним. */
    fun shown(ctx: Context, entry: ThemeEntry): ThemeVariant =
        entry.variants.firstOrNull { isSelected(it) } ?: last(ctx, entry)

    /** Включить вариант: цвета, набор вида и виджет — как при выборе обычной темы. */
    fun apply(ctx: Context, entry: ThemeEntry, v: ThemeVariant) {
        Look.chooseColors(ctx, v.colors) // у «Стихий» цвета перекрасятся следующей строкой
        v.element?.let { Look.chooseElement(ctx, it) }
        if (entry.isFamily) prefs(ctx).edit().putString(LAST + entry.key, v.id).apply()
    }

    /**
     * Нажатие по самой карточке. Не включена — включить последний выбранный вариант.
     * Включена и вариантов два (как у Mayhem) — переключить на другой. Больших семейств
     * (Серебро, Стихии) нажатие не трогает: там варианты выбирают кнопками.
     */
    fun tap(ctx: Context, entry: ThemeEntry) {
        val at = entry.variants.indexOfFirst { isSelected(it) }
        when {
            at < 0 -> apply(ctx, entry, last(ctx, entry))
            entry.variants.size == 2 -> apply(ctx, entry, entry.variants[1 - at])
        }
    }

    /** «2 варианта», «5 вариантов». */
    fun countLabel(n: Int): String {
        val m10 = n % 10
        val m100 = n % 100
        val word = when {
            m10 == 1 && m100 != 11 -> "вариант"
            m10 in 2..4 && m100 !in 12..14 -> "варианта"
            else -> "вариантов"
        }
        return "$n $word"
    }
}
