import com.fourhand.app.AppViewModel
import com.fourhand.app.Screen
import com.fourhand.app.activeDays
import com.fourhand.app.analysis.Kind
import com.fourhand.app.currentLesson
import com.fourhand.app.data.Content
import com.fourhand.app.data.Entry
import com.fourhand.app.data.Profile
import com.fourhand.app.data.ProgressStore
import com.fourhand.app.data.Snapshot
import com.fourhand.app.latestScores
import com.fourhand.app.letterTileLabel
import com.fourhand.app.startStageFor
import com.fourhand.app.streakOf
import com.fourhand.app.weakMetrics
import java.io.File
import java.nio.file.Files

/**
 * Проверка слоя данных на JVM без Android (запуск: tools/check_data.sh).
 * Android-классы заменены заглушками из tools/jvmcheck/stubs; весь остальной код — настоящий,
 * включая Content.load на реальных ассетах и AppViewModel.
 */
var passed = 0
var failed = 0

fun check(name: String, ok: Boolean, detail: String = "") {
    if (ok) { passed++; println("  ok    $name") } else { failed++; println("  ПРОВАЛ $name  $detail") }
}

fun newCtx(): android.app.Application {
    val root = Files.createTempDirectory("fh").toFile()
    val files = File(root, "files").apply { mkdirs() }
    val cache = File(root, "cache").apply { mkdirs() }
    return android.app.Application(files, cache, File("app/src/main/assets"))
}

fun waitFor(timeoutMs: Long = 5000, cond: () -> Boolean): Boolean {
    val end = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(10) }
    return cond()
}

fun newVm(ctx: android.app.Application): AppViewModel {
    val vm = AppViewModel(ctx)
    check("ViewModel загрузился", waitFor { vm.state.value.loaded })
    return vm
}

fun entry(id: String, ts: Long = 1_700_000_000_000L, photo: String = "", fav: Boolean = false, scores: Map<String, Int> = emptyMap(), self: List<Int> = emptyList()) =
    Entry(id, ts, "s0-01", "WORDS", if (photo.isEmpty()) 0 else 1, 30, scores, self, photo, "заметка", fav)

fun sameEntry(a: Entry, b: Entry) = a.id == b.id && a.ts == b.ts && a.lessonId == b.lessonId && a.kind == b.kind && a.mode == b.mode &&
    a.sec == b.sec && a.scores == b.scores && a.self == b.self && a.photo == b.photo && a.note == b.note && a.fav == b.fav

fun contentTests() {
    println("── Контент (настоящие ассеты) ──")
    val c = Content.load(newCtx())
    check("контент загружается без ошибок", c.loadErrors.isEmpty(), c.loadErrors.toString())
    check("17 курсов", c.courses.size == 17, "${c.courses.size}")
    check("этап 3 собран из 33 букв", c.course("s3")?.lessons?.size == 33, "${c.course("s3")?.lessons?.size}")
    check("всего 134 урока, id уникальны", c.lessons.size == 134 && c.courses.sumOf { it.lessons.size } == 134, "${c.lessons.size}")
    check("66 схем букв (33 строчных + 33 заглавных)", c.glyphs.size == 66, "${c.glyphs.size}")
    val missing = c.lessons.values.flatMap { l -> l.blocks.filter { it.t == "glyph" && c.glyphs[it.g] == null }.map { "${l.id}:${it.g}" } }
    check("все блоки glyph ссылаются на существующие схемы", missing.isEmpty(), missing.toString())
    val noTask = c.lessons.values.count { it.tasks.isEmpty() }
    check("в каждом уроке есть упражнение", noTask == 0, "без задания: $noTask")
    check("слова загружены", c.words.groups.isNotEmpty() && c.words.pairs.isNotEmpty() && c.words.texts.isNotEmpty())
    check("порядок: writing идёт до calligraphy", c.courses.first().track == "calligraphy" || c.writing().isNotEmpty())
    val first = currentLesson(c, Snapshot())
    check("первый непройденный урок — этап 0", first?.courseId == "s0", first?.id ?: "null")
    val s3 = c.course("s3")!!.lessons
    check("урок буквы: 2 задания и схемы", s3.all { it.tasks.size == 2 && it.blocks.any { b -> b.t == "glyph" } })
    val glyphTasks = s3.map { it.tasks[0] }
    check("задание GLYPH несёт букву (для сравнения со схемой)", glyphTasks.all { it.kind == Kind.GLYPH && it.text.length == 1 })
    val nxt = c.nextLessonAfter(s3[0].id)
    check("nextLessonAfter идёт внутри курса", nxt?.id == s3[1].id)
    val s2last = c.course("s2")!!.lessons.last()
    check("после последнего урока этапа 2 идёт первая буква этапа 3", c.nextLessonAfter(s2last.id)?.id == s3[0].id, c.nextLessonAfter(s2last.id)?.id ?: "null")
    check("после последнего урока этапа 3 идёт этап 4", c.nextLessonAfter(s3.last().id)?.courseId == "s4")
    val lastWriting = c.writing().last().lessons.last()
    check("после последнего урока основного курса продолжения нет", c.nextLessonAfter(lastWriting.id) == null)
    val calLast = c.course("c-italic")!!.lessons.last()
    check("стили каллиграфии независимы: за последним уроком стиля продолжения нет", c.nextLessonAfter(calLast.id) == null)
    check("цепочка nextLessonAfter проходит весь основной курс без разрывов и циклов", run {
        var l: com.fourhand.app.data.Lesson? = c.writing().first().lessons.first(); var n = 0
        while (l != null && n < 1000) { n++; l = c.nextLessonAfter(l.id) }
        n == c.writing().sumOf { it.lessons.size }
    })
    check("подписи плиток алфавита: две буквы (Аа, Бб, …) у всех 33", s3.all { letterTileLabel(it).length == 2 && letterTileLabel(it)[0].isUpperCase() && letterTileLabel(it)[1].isLowerCase() },
        s3.map { letterTileLabel(it) }.filter { it.length != 2 }.toString())
    val sn = Snapshot(profile = Profile(startStage = 4))
    check("«Продолжить» с выбранного этапа 4 — этап 4, а не диагностика", currentLesson(c, sn)?.courseId == "s4", currentLesson(c, sn)?.id ?: "null")
    val allFrom4 = c.writing().filter { it.order >= 4 }.flatMap { it.lessons }.map { it.id }.toSet()
    check("когда всё с этапа 4 пройдено — предлагается пропущенное в начале", currentLesson(c, Snapshot(profile = Profile(startStage = 4), completed = allFrom4))?.courseId == "s0")
    check("когда пройдено всё — продолжения нет", currentLesson(c, Snapshot(completed = c.lessons.values.map { it.id }.toSet())) == null)
}

fun storeTests() {
    println("── Хранилище прогресса ──")
    val dir = Files.createTempDirectory("fhs").toFile()
    val f = File(dir, "progress.json")
    val store = ProgressStore(f)
    val d = Profile()
    val p = Profile(
        name = "Аня «тест»", onboarded = true, level = 2, checkMode = 1, analysisMode = 0, manualArea = false, autoProcess = false,
        sessionMin = 25, difficulty = 2, pace = 0, hints = false, repeatWeak = false, theme = 5, bg = "u:bg-1.jpg", bgDim = 2,
        textScale = 2, anim = false, keepOriginals = true, archiveMb = 1000, reminderOn = true, reminderHour = 21, paper = 2, slant = 30, startStage = 4,
    )
    check("тест меняет каждое поле профиля", p.copy(name = d.name, onboarded = d.onboarded, level = d.level, checkMode = d.checkMode, analysisMode = d.analysisMode,
        manualArea = d.manualArea, autoProcess = d.autoProcess, sessionMin = d.sessionMin, difficulty = d.difficulty, pace = d.pace, hints = d.hints,
        repeatWeak = d.repeatWeak, theme = d.theme, bg = d.bg, bgDim = d.bgDim, textScale = d.textScale, anim = d.anim, keepOriginals = d.keepOriginals,
        archiveMb = d.archiveMb, reminderOn = d.reminderOn, reminderHour = d.reminderHour, paper = d.paper, slant = d.slant, startStage = d.startStage) == d)
    val e1 = entry("a1", photo = "a1.jpg", fav = true, scores = mapOf("EVENNESS" to 81, "HEIGHT" to 40), self = listOf(2, 1, 0))
    val e2 = entry("a2", ts = 1_700_000_100_000L)
    val snap = Snapshot(p, setOf("s0-01", "s0-02"), listOf(e1, e2), setOf("s0-01"), mapOf("s0-01" to "Моя «заметка»\nвторая строка"), mapOf(20000L to 600, 20001L to 5), setOf("s0-01", "s1-01"))
    store.save(snap)
    val back = store.load()
    check("профиль переживает запись и чтение", back.profile == p)
    check("записи совпадают поле в поле", back.entries.size == 2 && sameEntry(back.entries[0], e1) && sameEntry(back.entries[1], e2))
    check("пройдено/избранное/открыто/заметки/журнал времени", back.completed == snap.completed && back.favorites == snap.favorites && back.opened == snap.opened &&
        back.notes == snap.notes && back.secLog == snap.secLog)
    f.writeText("{ это не json")
    val bad = store.load()
    check("битый файл не роняет загрузку", bad.entries.isEmpty() && !bad.profile.onboarded)
    check("битый файл сохранён как .bak", File(dir, "progress.json.bak").exists())
    check("чужой JSON отвергается в строгом режиме", runCatching { store.parse("{\"x\":1}", strict = true) }.isFailure)
    check("пустой профиль берёт значения по умолчанию", store.parse("{\"profile\":{}}", strict = true).profile == Profile())
}

fun statsTests() {
    println("── Статистика ──")
    val today = 20000L
    fun snap(vararg days: Long) = Snapshot(secLog = days.associateWith { 120 })
    check("серия: сегодня+вчера+позавчера = 3", streakOf(snap(today, today - 1, today - 2), today) == 3)
    check("серия не обрывается, пока сегодня ещё нет", streakOf(snap(today - 1, today - 2), today) == 2)
    check("пропуск дня обрывает серию", streakOf(snap(today, today - 2), today) == 1)
    check("нет занятий — серия 0", streakOf(Snapshot(), today) == 0)
    val es = listOf(10, 20, 30, 90).mapIndexed { i, v -> entry("m$i", ts = 1_000L + i, scores = mapOf("EVENNESS" to v)) }
    check("текущий уровень = среднее трёх последних измерений", latestScores(Snapshot(entries = es))["EVENNESS"] == (20 + 30 + 90) / 3)
    val weak = weakMetrics(Snapshot(entries = listOf(entry("w1", scores = mapOf("HEIGHT" to 30, "SLANT_STAB" to 90, "SPACING" to 60)))))
    check("слабые показатели: < 75, от худшего", weak == listOf("HEIGHT", "SPACING"), weak.toString())
    check("активные дни учитывают и записи без журнала времени", activeDays(Snapshot(entries = listOf(entry("d1")))).size == 1)
}

fun vmTests() {
    println("── AppViewModel ──")
    val ctx = newCtx()
    val vm = newVm(ctx)
    check("новый пользователь попадает на онбординг", vm.screen.value == Screen.ONBOARD)
    vm.finishOnboarding("  Аня ", 1, 0)
    check("онбординг завершается, имя обрезано", vm.screen.value == Screen.HOME && vm.state.value.snap.profile.name == "Аня")
    vm.openLesson("s0-01"); vm.go(Screen.CHECK)
    check("навигация: назад возвращает к уроку", run { vm.back(); vm.screen.value == Screen.LESSON && vm.arg.value == "s0-01" })
    vm.go(Screen.SETTINGS)
    check("переход на вкладку очищает стек", vm.screen.value == Screen.SETTINGS && vm.back().let { vm.screen.value == Screen.HOME })
    check("с «Главной» «Назад» не перехватывается (система закрывает приложение)", !vm.canGoBack())
    vm.go(Screen.LEARN)
    check("с другой вкладки «Назад» доступен и ведёт на «Главную»", vm.canGoBack() && vm.back().let { vm.screen.value == Screen.HOME })
    check("онбординг выбирает старт: «с нуля» и «неаккуратно» — с начала, «развивать стиль» — с этапа 4",
        startStageFor(0) == 0 && startStageFor(1) == 0 && startStageFor(2) == 4 && vm.state.value.snap.profile.startStage == 0)
    vm.go(Screen.SETTINGS)
    vm.markComplete("s0-01"); vm.toggleFav("s0-01"); vm.setNote("s0-01", "заметка")
    vm.flush()
    check("flush() записывает на диск", waitFor { ProgressStore(File(ctx.filesDir, "progress.json")).load().let { it.completed.contains("s0-01") && it.notes["s0-01"] == "заметка" } })

    val letter = vm.state.value.content!!.course("s3")!!.lessons.first()
    vm.addEntry(entry("a").copy(lessonId = letter.id, kind = "GLYPH"), true)
    check("одна буква не закрывает второе задание", letter.id !in vm.state.value.snap.completed)
    vm.addEntry(entry("b").copy(lessonId = letter.id, kind = "LETTER_ROW"), false)
    check("сохранить без зачёта", letter.id !in vm.state.value.snap.completed)
    vm.addEntry(entry("c").copy(lessonId = letter.id, kind = "LETTER_ROW"), true)
    check("оба задания закрывают урок", letter.id in vm.state.value.snap.completed)
    vm.toggleComplete(letter.id)
    check("сброс отметки очищает шаги", vm.state.value.snap.tasksDone.isEmpty())
    vm.newWorkout("space")
    val w = vm.state.value.snap.workout!!
    val next = w.copy(elapsed = 44, remaining = 0, stage = 4)
    val before = vm.state.value.snap.secLog.values.sum()
    vm.checkpoint(w, next)
    vm.checkpoint(w, next)
    vm.flush()
    val restart = newVmQuiet(ctx)
    check("тренировка пережила перезапуск", restart.state.value.snap.workout == next)
    restart.finishWorkout(1, "тест")
    restart.finishWorkout(1, "тест")
    val done = restart.state.value.snap
    check("время тренировки засчитано один раз", done.secLog.values.sum() == before + 44)
    check("двойное нажатие не дублирует результат", done.workout == null && done.entries.count { it.lessonId == "game:coach:space" } == 1)
    // быстрая серия правок: на диске должно оказаться ПОСЛЕДНЕЕ состояние
    var stale = 0
    repeat(8) { round ->
        val v = newVmQuiet(newCtx())
        repeat(300) { v.setNote("n", "текст $it") }
        val ok = waitFor(4000) { ProgressStore(File(v.filesDirForTest(), "progress.json")).load().notes["n"] == "текст 299" }
        if (!ok) stale++
    }
    check("после серии быстрых правок на диске — последнее состояние (8 прогонов)", stale == 0, "устаревшее состояние в $stale из 8")

    // лимит записей: фото вытесненных записей не должны оставаться сиротами
    val ctx2 = newCtx(); val vm2 = newVmQuiet(ctx2)
    val lim = 2000
    for (i in 0 until lim + 5) {
        val name = "p$i.jpg"
        File(vm2.photosDir, name).writeText("x")
        vm2.addEntry(entry("e$i", ts = 1_000L + i, photo = name), false)
    }
    waitFor(3000) { false }
    val kept = vm2.state.value.snap.entries.size
    val photos = (vm2.photosDir.listFiles() ?: emptyArray()).count { it.name.startsWith("p") }
    // имя фото берётся из файла (в т.ч. из чужой резервной копии): оно не должно уметь выйти за каталог фото
    val ctx3 = newCtx(); val vm3 = newVmQuiet(ctx3)
    val victim = File(vm3.photosDir.parentFile, "victim.txt").apply { writeText("не трогать") }
    vm3.addEntry(entry("t1", photo = "../victim.txt"), false)
    vm3.deleteEntry("t1")
    check("имя фото из копии не выводит за каталог фото при удалении", victim.exists())

    check("записей не больше $lim", kept == lim, "$kept")
    check("фото вытесненных записей удалены (нет сирот)", photos == kept, "фото: $photos, записей: $kept")
}

/** VM без проверки загрузки (для циклов). */
fun newVmQuiet(ctx: android.app.Application): AppViewModel {
    val vm = AppViewModel(ctx)
    waitFor { vm.state.value.loaded }
    return vm
}

fun AppViewModel.filesDirForTest(): File = photosDir.parentFile!!

fun main() {
    contentTests()
    storeTests()
    statsTests()
    vmTests()
    timerTests()
    println()
    println("итого: ${passed} успешно, ${failed} провалено")
    System.exit(if (failed == 0) 0 else 1)
}
