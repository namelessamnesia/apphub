package com.fourhand.app.data

import android.content.Context
import com.fourhand.app.analysis.Glyph
import com.fourhand.app.analysis.Glyphs
import com.fourhand.app.analysis.Kind
import org.json.JSONArray
import org.json.JSONObject

/** Блок урока. Поля используются по типу `t` (см. docs/CONTENT_SCHEMA.md). */
class Block(
    val t: String,
    val title: String = "",
    val body: String = "",
    val items: List<String> = emptyList(),
    val text: String = "",
    val font: String = "",
    val g: String = "",
    val d: String = "",
    val pen: String = "fine",
    val defect: String = "",
    val caption: String = "",
    val size: Int = 0,
    val pairs: List<Pair<String, String>> = emptyList(),
)

class Task(
    val kind: Kind,
    val what: String,
    val reps: String,
    val paper: List<String>,
    val watch: List<String>,
    val success: String,
    val mistakes: List<String>,
    val selfcheck: List<String>,
    val timeMin: Int,
    val text: String,
    val targetSlant: Float?,
)

class Lesson(
    val id: String, val courseId: String, val title: String, val subtitle: String, val minutes: Int,
    val blocks: List<Block>, val tasks: List<Task>,
)

class Course(
    val id: String, val track: String, val order: Int, val title: String, val subtitle: String,
    val summary: String, val style: String, val lessons: List<Lesson>,
)

class LetterInfo(
    val id: String, val lower: String, val upper: String, val order: Int, val group: String,
    val printDiff: String, val proportions: String, val elements: String, val strokes: String,
    val mistakes: List<String>, val joins: String, val drill: String, val tip: String,
)

class Words(
    val groups: Map<String, List<String>>,
    val pairs: List<String>,
    val sentences: Map<String, List<String>>,
    val texts: List<TextItem>,
    val prompts: Map<String, List<String>>,
    val rhythm: List<String>,
) {
    class TextItem(val id: String, val title: String, val author: String, val kind: String, val body: String)
    fun word(group: String, r: java.util.Random): String = groups[group]?.takeIf { it.isNotEmpty() }?.let { it[r.nextInt(it.size)] } ?: "слово"
}

class Content(
    val courses: List<Course>,
    val lessons: Map<String, Lesson>,
    val glyphs: Map<String, Glyph>,
    val letters: List<LetterInfo>,
    val words: Words,
    val loadErrors: List<String>,
) {
    fun course(id: String) = courses.firstOrNull { it.id == id }
    fun writing() = courses.filter { it.track == "writing" }.sortedBy { it.order }
    fun calligraphy() = courses.filter { it.track == "calligraphy" }.sortedBy { it.order }
    /**
     * Следующий урок после [id]. В конце этапа основного курса письма — первый урок следующего этапа.
     * Стили каллиграфии независимы друг от друга, поэтому за последним уроком стиля продолжения нет.
     */
    fun nextLessonAfter(id: String): Lesson? {
        val l = lessons[id] ?: return null
        val c = course(l.courseId) ?: return null
        val i = c.lessons.indexOfFirst { it.id == id }
        c.lessons.getOrNull(i + 1)?.let { return it }
        if (c.track != "writing") return null
        val path = writing()
        val j = path.indexOfFirst { it.id == c.id }
        return path.drop(j + 1).firstOrNull { it.lessons.isNotEmpty() }?.lessons?.first()
    }

    companion object {
        fun load(ctx: Context): Content {
            val errs = ArrayList<String>()
            val am = ctx.assets
            fun read(path: String): String? = try { am.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() } } catch (e: Exception) { null }

            val glyphs = try { Glyphs.parse(read("glyphs/ru.txt") ?: "") } catch (e: Exception) { errs.add("glyphs: ${e.message}"); emptyMap() }
            val letters = ArrayList<LetterInfo>()
            read("content/letters.json")?.let { txt ->
                try {
                    val a = JSONObject(txt).getJSONArray("letters")
                    for (i in 0 until a.length()) {
                        val o = a.getJSONObject(i)
                        letters.add(LetterInfo(
                            o.optString("id"), o.optString("lower"), o.optString("upper"), o.optInt("order", 99), o.optString("group"),
                            o.optString("printDiff"), o.optString("proportions"), o.optString("elements"), o.optString("strokes"),
                            strs(o.optJSONArray("mistakes")), o.optString("joins"), o.optString("drill"), o.optString("tip"),
                        ))
                    }
                } catch (e: Exception) { errs.add("letters.json: ${e.message}") }
            }
            letters.sortBy { it.order }

            val courses = ArrayList<Course>()
            val files = try { am.list("content/courses")?.filter { it.endsWith(".json") }?.sorted() ?: emptyList() } catch (e: Exception) { emptyList() }
            for (f in files) {
                val txt = read("content/courses/$f") ?: continue
                try {
                    val o = JSONObject(txt)
                    val cid = o.getString("id")
                    val ls = ArrayList<Lesson>()
                    val arr = o.optJSONArray("lessons") ?: JSONArray()
                    for (i in 0 until arr.length()) ls.add(parseLesson(arr.getJSONObject(i), cid))
                    courses.add(Course(cid, o.optString("track", "writing"), o.optInt("order", 99), o.optString("title"),
                        o.optString("subtitle"), o.optString("summary"), o.optString("style"), ls))
                } catch (e: Exception) { errs.add("$f: ${e.message}") }
            }
            // этап 3 собирается из данных по буквам
            val idx = courses.indexOfFirst { it.id == "s3" }
            if (letters.isNotEmpty()) {
                val gen = letters.map { letterLesson(it) }
                if (idx >= 0) { val c = courses[idx]; courses[idx] = Course(c.id, c.track, c.order, c.title, c.subtitle, c.summary, c.style, gen) }
                else courses.add(Course("s3", "writing", 3, "Русский алфавит", "Каждая буква отдельно", "Строчные и заглавные буквы прописи.", "", gen))
            }
            val lessons = LinkedHashMap<String, Lesson>()
            for (c in courses) for (l in c.lessons) lessons[l.id] = l

            val words = parseWords(read("content/words.json"), errs)
            return Content(courses.sortedWith(compareBy({ it.track }, { it.order })), lessons, glyphs, letters, words, errs)
        }

        private fun strs(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

        private fun parseTask(o: JSONObject): Task = Task(
            Kind.parse(o.optString("kind")), o.optString("what"), o.optString("reps"), strs(o.optJSONArray("paper")),
            strs(o.optJSONArray("watch")), o.optString("success"), strs(o.optJSONArray("mistakes")), strs(o.optJSONArray("selfcheck")),
            o.optInt("timeMin", 0), o.optString("text"), if (o.has("targetSlant")) o.optDouble("targetSlant").toFloat() else null,
        )

        private fun parseLesson(o: JSONObject, cid: String): Lesson {
            val blocks = ArrayList<Block>()
            val a = o.optJSONArray("blocks") ?: JSONArray()
            for (i in 0 until a.length()) {
                val b = a.getJSONObject(i)
                val pairs = ArrayList<Pair<String, String>>()
                if (b.optString("t") == "mistakes") {
                    val it = b.optJSONArray("items") ?: JSONArray()
                    for (k in 0 until it.length()) { val p = it.optJSONObject(k); if (p != null) pairs.add(p.optString("bad") to p.optString("fix")) }
                }
                blocks.add(Block(
                    t = b.optString("t"), title = b.optString("title"), body = b.optString("body"),
                    items = if (b.optString("t") == "mistakes") emptyList() else strs(b.optJSONArray("items")),
                    text = b.optString("text"), font = b.optString("font"), g = b.optString("g"), d = b.optString("d"),
                    pen = b.optString("pen", "fine").ifEmpty { "fine" }, defect = b.optString("defect"),
                    caption = b.optString("caption"), size = b.optInt("size", 0), pairs = pairs,
                ))
            }
            val tasks = ArrayList<Task>()
            o.optJSONObject("task")?.let { tasks.add(parseTask(it)) }
            return Lesson(o.getString("id"), cid, o.optString("title"), o.optString("subtitle"), o.optInt("minutes", 8), blocks, tasks)
        }

        private fun letterLesson(l: LetterInfo): Lesson {
            val id = "s3-%02d".format(java.util.Locale.ROOT, l.order)
            val b = ArrayList<Block>()
            b.add(Block("glyph", g = "ru.lower.${l.lower}", caption = "Строчная «${l.lower}»: порядок и направление штрихов"))
            b.add(Block("glyph", g = "ru.upper.${l.upper}", caption = "Заглавная «${l.upper}»"))
            if (l.printDiff.isNotBlank()) b.add(Block("warn", body = "Отличие от печатной формы: ${l.printDiff}"))
            b.add(Block("text", title = "Пропорции", body = l.proportions))
            b.add(Block("text", title = "Основные элементы", body = l.elements))
            b.add(Block("text", title = "Порядок написания", body = l.strokes))
            if (l.mistakes.isNotEmpty()) b.add(Block("warn", body = "Типичные ошибки:\n" + l.mistakes.joinToString("\n") { "• $it" }))
            b.add(Block("text", title = "Соединения", body = l.joins))
            if (l.tip.isNotBlank()) b.add(Block("tip", body = l.tip))
            val tasks = listOf(
                Task(Kind.GLYPH, "Напишите крупно одну строчную «${l.lower}» в клетке примерно 3×3 см и сравните с эталоном.",
                    "3–5 букв, каждая отдельно", listOf("blank", "grid", "ruled"),
                    listOf("Пропорции и высота", "Положение элементов", "Наклон"), "Структура буквы близка к эталону; допустима своя манера.",
                    l.mistakes.take(3), listOf("Буква узнаётся при чтении?", "Высота соответствует строчной?", "Элементы написаны в нужном порядке?"),
                    3, l.lower, null),
                Task(Kind.LETTER_ROW, "Пропишите «${l.lower}» отдельными буквами, не соединяя: ${l.drill}",
                    "3 строки по 8 букв", listOf("ruled", "grid", "notebook"),
                    listOf("Одинаковая высота", "Равные промежутки", "Один наклон"),
                    "Разброс высоты не более 1/4 средней высоты; промежутки заметно равны.",
                    l.mistakes.take(3), listOf("Буквы одной высоты?", "Промежутки равны?", "Наклон одинаковый?"), 6, "", null),
            )
            return Lesson(id, "s3", "Буква «${l.upper}${l.lower}»", l.group, 10, b, tasks)
        }

        private fun parseWords(txt: String?, errs: MutableList<String>): Words {
            if (txt == null) return Words(emptyMap(), emptyList(), emptyMap(), emptyList(), emptyMap(), emptyList())
            return try {
                val o = JSONObject(txt)
                fun map(k: String): Map<String, List<String>> {
                    val m = o.optJSONObject(k) ?: return emptyMap()
                    return m.keys().asSequence().associateWith { strs(m.optJSONArray(it)) }
                }
                val texts = ArrayList<Words.TextItem>()
                val ta = o.optJSONArray("texts") ?: JSONArray()
                for (i in 0 until ta.length()) { val t = ta.getJSONObject(i); texts.add(Words.TextItem(t.optString("id"), t.optString("title"), t.optString("author"), t.optString("kind"), t.optString("body"))) }
                Words(map("words"), strs(o.optJSONArray("pairs")), map("sentences"), texts, map("prompts"), strs(o.optJSONArray("rhythm")))
            } catch (e: Exception) {
                errs.add("words.json: ${e.message}")
                Words(emptyMap(), emptyList(), emptyMap(), emptyList(), emptyMap(), emptyList())
            }
        }
    }
}
