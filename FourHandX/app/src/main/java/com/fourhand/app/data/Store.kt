package com.fourhand.app.data

import com.fourhand.app.rounds
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Profile(
    val neural: Boolean = true,
    val personal: Boolean = false,
    val planDays: Int = 30,
    val planStart: Long = -1L,
    val name: String = "",
    val onboarded: Boolean = false,
    val level: Int = 0,               // 0 — с нуля, 1 — пишу, но неаккуратно, 2 — хочу развивать стиль
    val checkMode: Int = 2,           // проверка по фото: 0 — отключена, 1 — включена, 2 — спрашивать перед каждой проверкой
    val analysisMode: Int = 1,        // 0 — быстрый (меньше разрешение), 1 — расширенный
    val manualArea: Boolean = true,   // всегда показывать выбор области перед анализом
    val autoProcess: Boolean = true,  // автоопределение листа и выравнивание света
    val sessionMin: Int = 15,         // желаемая длительность занятия
    val difficulty: Int = 1,          // 0 — мягко, 1 — обычно, 2 — строго (пороги оценок и размер заданий)
    val pace: Int = 1,                // скорость прохождения: 0 — медленно, 1 — обычно, 2 — быстро
    val hints: Boolean = true,
    val repeatWeak: Boolean = true,
    val theme: Int = 7,
    val bg: String = "",
    val bgDim: Int = 1,
    val textScale: Int = 1,           // 0 — мелкий, 1 — обычный, 2 — крупный
    val anim: Boolean = true,
    val keepOriginals: Boolean = false,
    val archiveMb: Int = 300,
    val reminderOn: Boolean = false,
    val reminderHour: Int = 19,
    val paper: Int = 0,               // бумага по умолчанию: индекс в Paper
    val slant: Int = 20,              // наклон направляющих букв на экране, градусы
    val startStage: Int = 0,          // с какого этапа основного курса предлагать «Продолжить» (order курса); 0 — с самого начала
)

/** Запись о выполненной работе: урок или игра, с оценкой по фото и/или самооценкой. */
data class Entry(
    val id: String,
    val ts: Long,
    val lessonId: String,         // id урока либо "game:<id>"
    val kind: String,             // вид упражнения (Kind)
    val mode: Int,                // 0 — самопроверка, 1 — проверка по фото, 2 — обводка
    val sec: Int,
    val scores: Map<String, Int>, // показатель -> оценка 0..100 (только измеренные)
    val self: List<Int>,          // самооценка: 0 нет, 1 частично, 2 да
    val photo: String,            // имя файла в photos/ или ""
    val note: String,
    val fav: Boolean = false,
    val readableWords: Int? = null,
    val traceCoverage: Int? = null,
    val tracePrecision: Int? = null,
    val issue: String = "",
    val memory: Boolean = false,
    val path: String = "",
    val confidence: Map<String, Int> = emptyMap(),
    val detail: String = "",
    val attempted: Int? = null,
    val skipped: Int = 0,
    val paper: Int = -1,

)

data class Workout(
    val topic: String, val minutes: Int, val difficulty: Int,
    val stage: Int = 0, val remaining: Int = minutes * 12, val elapsed: Int = 0,
)

data class Snapshot(
    val profile: Profile = Profile(),
    val completed: Set<String> = emptySet(),
    val entries: List<Entry> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val notes: Map<String, String> = emptyMap(),
    val secLog: Map<Long, Int> = emptyMap(),   // epochDay -> секунд занятий
    val opened: Set<String> = emptySet(),
    val tasksDone: Set<String> = emptySet(),
    val workout: Workout? = null,
    val customText: String = "",
)

class ProgressStore(private val file: File) {

    @Synchronized
    fun load(): Snapshot {
        if (!file.exists()) return Snapshot()
        return try {
            parse(file.readText(), strict = true)
        } catch (e: Exception) {
            try { file.copyTo(File(file.parentFile, file.name + ".bak"), overwrite = true) } catch (e2: Exception) { }
            Snapshot()
        }
    }

    fun parse(text: String, strict: Boolean = false): Snapshot {
        return try {
            val o = JSONObject(text)
            if (strict && (o.optJSONObject("profile") == null && o.optJSONArray("entries") == null || o.has("entries") && o.optJSONArray("entries") == null || o.has("profile") && o.optJSONObject("profile") == null)) throw IllegalArgumentException("не файл прогресса")
            val p = o.optJSONObject("profile") ?: JSONObject()
            val d = Profile()
            val profile = Profile(
                neural = p.optBoolean("neural",true), personal = p.optBoolean("personal"),
                planDays = p.optInt("planDays").takeIf { it in listOf(30,60,90) } ?: 30,
                planStart = p.optLong("planStart",-1L),
                name = p.optString("name", d.name), onboarded = p.optBoolean("onboarded", d.onboarded), level = p.optInt("level", d.level).coerceIn(0,2),
                checkMode = p.optInt("checkMode", d.checkMode).coerceIn(0,2), analysisMode = p.optInt("analysisMode", d.analysisMode),
                manualArea = p.optBoolean("manualArea", d.manualArea), autoProcess = p.optBoolean("autoProcess", d.autoProcess),
                sessionMin = p.optInt("sessionMin", d.sessionMin).coerceIn(5,25), difficulty = p.optInt("difficulty", d.difficulty).coerceIn(0,2), pace = p.optInt("pace", d.pace),
                hints = p.optBoolean("hints", d.hints), repeatWeak = p.optBoolean("repeatWeak", d.repeatWeak),
                theme = p.optInt("theme", d.theme), bg = p.optString("bg", d.bg).takeIf { '/' !in it && ".." !in it } ?: "", bgDim = p.optInt("bgDim", d.bgDim),
                textScale = p.optInt("textScale", d.textScale), anim = p.optBoolean("anim", d.anim),
                keepOriginals = p.optBoolean("keepOriginals", d.keepOriginals), archiveMb = p.optInt("archiveMb", d.archiveMb).coerceIn(100,1000),
                reminderOn = p.optBoolean("reminderOn", d.reminderOn), reminderHour = p.optInt("reminderHour", d.reminderHour).coerceIn(0,23),
                paper = p.optInt("paper", d.paper).coerceIn(0,4), slant = p.optInt("slant", d.slant).coerceIn(0,30), startStage = p.optInt("startStage", d.startStage),
            )
            fun strSet(k: String): Set<String> { val a = o.optJSONArray(k) ?: return emptySet(); return (0 until a.length()).map { a.getString(it) }.toSet() }
            val entries = ArrayList<Entry>()
            val ea = o.optJSONArray("entries") ?: JSONArray()
            for (i in 0 until ea.length()) {
                val e = ea.getJSONObject(i)
                val sc = HashMap<String, Int>()
                e.optJSONObject("scores")?.let { so -> for (k in so.keys()) sc[k] = so.getInt(k) }
                val certainty = mutableMapOf<String,Int>()
                e.optJSONObject("confidence")?.let { obj ->
                    for (key in obj.keys()) certainty[key] = obj.optInt(key).coerceIn(0,100)
                }
                val sa = e.optJSONArray("self")
                entries.add(Entry(
                    e.getString("id"), e.optLong("ts"), e.optString("lesson"), e.optString("kind"), e.optInt("mode"),
                    e.optInt("sec"), sc, if (sa == null) emptyList() else (0 until sa.length()).map { sa.optInt(it) },
                    e.optString("photo").takeIf { '/' !in it && ".." !in it } ?: "", e.optString("note"), e.optBoolean("fav", false), e.optInt("wpm", -1).takeIf { it in 0..200 },
                    e.optInt("coverage", -1).takeIf { it in 0..100 },
                    e.optInt("precision", -1).takeIf { it in 0..100 },
                    e.optString("issue").take(32), e.optBoolean("memory"), e.optString("path").take(1200),
                    certainty, e.optString("detail").take(1300), e.optInt("attempted",-1).takeIf { it in 0..200 },
                    e.optInt("skipped").coerceIn(0,200), e.optInt("sheet",-1).coerceIn(-1,4),
                ))
            }
            val log = HashMap<Long, Int>()
            o.optJSONObject("log")?.let { lo -> for (k in lo.keys()) log[k.toLong()] = lo.getInt(k) }
            val notes = HashMap<String, String>()
            o.optJSONObject("notes")?.let { no -> for (k in no.keys()) notes[k] = no.getString(k) }
            val workout = o.optJSONObject("workout")?.let { w ->
                val topic = w.optString("topic")
                val minutes = w.optInt("minutes")
                val stage = w.optInt("stage")
                val drill = com.fourhand.app.drills.find { it.id == topic } ?: return@let null
                if (minutes !in 5..25 || stage !in 0..4) return@let null
                val difficulty = w.optInt("difficulty").coerceIn(0, 2)
                val limit = drill.rounds(minutes, difficulty).getOrNull(stage)?.seconds ?: 0
                Workout(topic, minutes, difficulty, stage, w.optInt("left").coerceIn(0, limit),
                    w.optInt("elapsed").coerceIn(0, minutes * 60))
            }
            Snapshot(profile, strSet("completed"), entries, strSet("favorites"), notes, log, strSet("opened"),
                strSet("tasksDone"), workout, o.optString("customText").take(700))
        } catch (e: Exception) {
            if (strict) throw e
            Snapshot()
        }
    }

    @Synchronized
    fun save(s: Snapshot): Boolean {
        val json = toJson(s)
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(file)) { tmp.delete(); return false }
            return true
        } catch (e: Exception) { return false }
    }

    fun toJson(s: Snapshot): String {
        val p = s.profile
        val o = JSONObject()
        o.put("profile", JSONObject().apply {
            if (!p.neural) put("neural",false)
            if (p.personal) put("personal",true)
            if (p.planDays != 30) put("planDays",p.planDays)
            if (p.planStart >= 0) put("planStart",p.planStart)
            put("name", p.name); put("onboarded", p.onboarded); put("level", p.level)
            put("checkMode", p.checkMode); put("analysisMode", p.analysisMode); put("manualArea", p.manualArea); put("autoProcess", p.autoProcess)
            put("sessionMin", p.sessionMin); put("difficulty", p.difficulty); put("pace", p.pace)
            put("hints", p.hints); put("repeatWeak", p.repeatWeak)
            put("theme", p.theme); put("bg", p.bg); put("bgDim", p.bgDim); put("textScale", p.textScale); put("anim", p.anim)
            put("keepOriginals", p.keepOriginals); put("archiveMb", p.archiveMb)
            put("reminderOn", p.reminderOn); put("reminderHour", p.reminderHour); put("paper", p.paper); put("slant", p.slant); put("startStage", p.startStage)
        })
        o.put("tasksDone", JSONArray(s.tasksDone.toList()))
        o.put("customText", s.customText)
        s.workout?.let { w ->
            o.put("workout", JSONObject().apply {
                put("topic", w.topic); put("minutes", w.minutes); put("difficulty", w.difficulty)
                put("stage", w.stage); put("left", w.remaining); put("elapsed", w.elapsed)
            })
        }
        o.put("completed", JSONArray(s.completed.toList()))
        o.put("favorites", JSONArray(s.favorites.toList()))
        o.put("opened", JSONArray(s.opened.toList()))
        val ea = JSONArray()
        for (e in s.entries) {
            ea.put(JSONObject().apply {
                put("id", e.id); put("ts", e.ts); put("lesson", e.lessonId); put("kind", e.kind); put("mode", e.mode); put("sec", e.sec)
                put("scores", JSONObject().apply { for ((k, v) in e.scores) put(k, v) })
                put("self", JSONArray(e.self)); e.readableWords?.let { put("wpm", it) }
                e.traceCoverage?.let { put("coverage", it) }
                e.tracePrecision?.let { put("precision", it) }
                if (e.issue.isNotEmpty()) put("issue",e.issue)
                if (e.memory) put("memory",true)
                if (e.path.isNotEmpty()) put("path",e.path)
                if (e.confidence.isNotEmpty()) put("confidence", JSONObject(e.confidence))
                if (e.detail.isNotEmpty()) put("detail",e.detail)
                e.attempted?.let { put("attempted",it); put("skipped",e.skipped) }
                if (e.paper >= 0) put("sheet",e.paper)
                put("photo", e.photo); put("note", e.note); put("fav", e.fav)
            })
        }
        o.put("entries", ea)
        o.put("log", JSONObject().apply { for ((d, n) in s.secLog) put(d.toString(), n) })
        o.put("notes", JSONObject().apply { for ((k, v) in s.notes) put(k, v) })
        return o.toString()
    }
}
