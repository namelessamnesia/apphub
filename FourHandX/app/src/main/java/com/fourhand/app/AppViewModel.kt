package com.fourhand.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fourhand.app.data.Content
import com.fourhand.app.data.Entry
import com.fourhand.app.data.Profile
import com.fourhand.app.data.ProgressStore
import com.fourhand.app.data.Snapshot
import com.fourhand.app.data.Workout
import com.fourhand.app.notify.Reminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class Screen { ONBOARD, HOME, LEARN, PRACTICE, MYHAND, SETTINGS, COURSE, LESSON, CHECK, GAME, ENTRY, FREE, COACH, INK, SHEET, SPEED, PLAN }

val TABS = setOf(Screen.HOME, Screen.LEARN, Screen.PRACTICE, Screen.MYHAND, Screen.SETTINGS)

data class AppState(val loaded: Boolean = false, val snap: Snapshot = Snapshot(), val content: Content? = null, val saveFailed: Boolean = false)

/** Запрос на проверку по фото: что проверяем и куда вернуться. */
class CheckRequest(
    val lessonId: String,          // id урока или "game:<id>"
    val title: String,
    val kind: String,              // имя Kind
    val text: String,              // эталонный текст/буква (для GLYPH)
    val targetSlant: Float?,
    val paper: List<String>,
    val selfcheck: List<String>,
    val initialSelf: List<Int> = emptyList(),
    val timeSec: Int = 0,              // сколько времени заняло упражнение (0 — неизвестно)
)

fun todayEpoch(): Long = java.time.LocalDate.now().toEpochDay()

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private companion object {
        const val MAX_ENTRIES = 2000      // больше записей не храним (вместе с ними удаляются и фото)
        const val SAVE_DELAY_MS = 400L    // пауза перед записью на диск: серия правок = одна запись
        const val MAX_TIMED_SEC = 1800    // дольше 30 минут подряд на одном экране не засчитываем
        const val MIN_TIMED_SEC = 5       // короче 5 секунд — случайный заход
    }

    private val ctx get() = getApplication<Application>()
    private val store = ProgressStore(File(app.filesDir, "progress.json"))

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state

    private val _screen = MutableStateFlow(Screen.HOME)
    val screen: StateFlow<Screen> = _screen
    private val stack = ArrayList<Pair<Screen, String>>()
    private val _arg = MutableStateFlow("")
    val arg: StateFlow<String> = _arg

    var checkRequest: CheckRequest? = null
        private set

    val photosDir: File get() = File(ctx.filesDir, "photos").apply { mkdirs() }
    val tmpDir: File get() = File(ctx.filesDir, "tmp").apply { mkdirs() }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = store.load()
            val content = Content.load(ctx)
            _screen.value = if (snap.profile.onboarded) Screen.HOME else Screen.ONBOARD
            _state.value = AppState(true, snap, content)
            Reminder.apply(ctx, snap.profile.reminderOn, snap.profile.reminderHour)
        }
    }

    // ───────────── навигация ─────────────

    fun go(s: Screen, a: String = "") {
        if (s in TABS) stack.clear() else stack.add(_screen.value to _arg.value)
        _screen.value = s
        _arg.value = a
    }

    fun back() {
        val prev = stack.removeLastOrNull()
        if (prev == null) { _screen.value = Screen.HOME; _arg.value = "" }
        else { _screen.value = prev.first; _arg.value = prev.second }
    }

    /** «Назад» работает везде, кроме «Главной» (отсюда система закрывает приложение) и онбординга; с другой вкладки он ведёт на «Главную». */
    fun canGoBack() = _screen.value != Screen.HOME && _screen.value != Screen.ONBOARD

    // ───────────── сохранение ─────────────

    private var saveJob: Job? = null

    /**
     * Запись откладывается на [SAVE_DELAY_MS] и всегда берёт самое свежее состояние. Так серия быстрых правок
     * (набор заметки по буквам) даёт одну запись, а порядок записей не может перепутаться: раньше каждая правка
     * запускала свою запись со «своим» снимком, и более старый снимок мог лечь на диск последним.
     */
    @Synchronized
    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(SAVE_DELAY_MS)
            persist()
        }
    }

    /** Атомарно меняет снимок (безопасно из любого потока) и планирует запись. */
    private fun update(f: (Snapshot) -> Snapshot) {
        _state.update { it.copy(snap = f(it.snap)) }
        scheduleSave()
    }

    /** Немедленная синхронная запись (при остановке активности: поток корутин к этому моменту может быть отменён). */
    @Synchronized
    fun flush() {
        saveJob?.cancel()
        persist()
    }

    @Synchronized
    private fun persist() {
        if (!_state.value.loaded) return
        val success = store.save(_state.value.snap)
        _state.update { it.copy(saveFailed = !success) }
    }

    fun setCustomText(text: String) = update { it.copy(customText = text.take(700)) }

    fun newWorkout(id: String) {
        if (drills.none { it.id == id }) return
        update { it.copy(workout = Workout(id, it.profile.sessionMin, it.profile.difficulty)) }
    }

    // Account only for real foreground ticks. Saving and crediting use the same snapshot.
    fun checkpoint(previous: Workout, next: Workout?) {
        val day = todayEpoch()
        update { s ->
            if (s.workout != previous) return@update s
            val delta = ((next?.elapsed ?: previous.elapsed) - previous.elapsed).coerceAtLeast(0)
            s.copy(workout = next, secLog = if (delta == 0) s.secLog
                else s.secLog + (day to ((s.secLog[day] ?: 0) + delta)))
        }
    }

    fun finishWorkout(rating: Int, note: String) {
        val w = _state.value.snap.workout ?: return
        if (w.stage != 4 || rating !in 0..2) return
        val drill = drills.firstOrNull { it.id == w.topic } ?: return
        val feedback = if (rating < 2) drill.fix else "Повторите фразу позже без образца."
        addEntry(Entry(java.util.UUID.randomUUID().toString(), System.currentTimeMillis(),
            "game:coach:" + w.topic, "TEXT", 0, w.elapsed, emptyMap(), listOf(rating), "",
            listOf(drill.line, drill.check, feedback, note.trim()).filter { it.isNotEmpty() }.joinToString("\n")), false,
            finishWorkout = true)
    }

    fun setProfile(f: (Profile) -> Profile) {
        val before = _state.value.snap.profile
        update { it.copy(profile = f(it.profile)) }
        val p = _state.value.snap.profile
        if (p.reminderOn != before.reminderOn || p.reminderHour != before.reminderHour) Reminder.apply(ctx, p.reminderOn, p.reminderHour)
    }

    fun finishOnboarding(name: String, level: Int, checkMode: Int) {
        setProfile { it.copy(name = name.trim(), level = level, checkMode = checkMode, startStage = startStageFor(level), onboarded = true) }
        _screen.value = Screen.HOME
    }

    // ───────────── время занятий ─────────────
    //
    // Экран урока/игры вызывает startTimer() при появлении и leaveTimed() при уходе. Пока приложение свёрнуто,
    // время не идёт (pauseTimer/resumeTimer из MainActivity): иначе открытый и забытый урок «наматывал» бы минуты.

    private var timerStart = 0L          // 0 — секундомер не идёт
    private var timerAccumMs = 0L        // накоплено за заход, но ещё не записано (меньше MIN_TIMED_SEC)
    private var timerWanted = false      // открыт экран с секундомером (идёт или приостановлен в фоне)

    fun startTimer() { timerWanted = true; timerAccumMs = 0L; timerStart = System.nanoTime() / 1_000_000L }

    /** Уход с экрана урока/игры: дозаписывает время. Заход короче [MIN_TIMED_SEC] с в сумме — случайный, не считается. */
    fun leaveTimed() { timerWanted = false; pauseTimer(); timerAccumMs = 0L }

    /**
     * Останавливает секундомер и записывает накопленное. Вызывается и при сворачивании приложения: в фоне процесс
     * могут убить, и несохранённые минуты пропали бы.
     */
    fun pauseTimer() {
        if (timerStart == 0L) return
        timerAccumMs += System.nanoTime() / 1_000_000L - timerStart
        timerStart = 0L
        val sec = (timerAccumMs / 1000).toInt()
        if (sec >= MIN_TIMED_SEC) { timerAccumMs = 0L; addSeconds(sec.coerceAtMost(MAX_TIMED_SEC)) }
    }

    fun resumeTimer() { if (timerWanted && timerStart == 0L) timerStart = System.nanoTime() / 1_000_000L }

    // ───────────── уроки ─────────────

    fun openLesson(id: String) {
        update { it.copy(opened = it.opened + id) }
        go(Screen.LESSON, id)
    }

    fun addSeconds(sec: Int) {
        val d = todayEpoch()
        update { it.copy(secLog = it.secLog + (d to ((it.secLog[d] ?: 0) + sec))) }
    }

    fun toggleComplete(id: String) {
        update { s ->
            if (id in s.completed) s.copy(completed = s.completed - id,
                tasksDone = s.tasksDone.filterNot { it.startsWith("$id:") }.toSet())
            else s.copy(completed = s.completed + id)
        }
    }

    fun markComplete(id: String) { update { it.copy(completed = it.completed + id) } }

    fun toggleFav(id: String) { update { it.copy(favorites = if (id in it.favorites) it.favorites - id else it.favorites + id) } }

    fun setNote(id: String, text: String) { update { it.copy(notes = if (text.isBlank()) it.notes - id else it.notes + (id to text.take(4000))) } }

    // ───────────── проверка и архив ─────────────

    fun requestCheck(r: CheckRequest) {
        checkRequest = r
        go(Screen.CHECK)
    }

    /** Удаляет файлы фото записи (обработанное и оригинал). Имя берётся без путей: файл копии не должен уметь выйти из каталога фото. */
    private fun deletePhotoFiles(photo: String) {
        if (photo.isEmpty()) return
        val n = File(photo).name
        File(photosDir, n).delete(); File(photosDir, "o_$n").delete()
    }

    fun addEntry(e: Entry, completeLesson: Boolean, finishWorkout: Boolean = false) {
        // записи сверх лимита вытесняются; их фото удаляем сразу, иначе они остались бы в хранилище навсегда
        (listOf(e) + _state.value.snap.entries).drop(MAX_ENTRIES).forEach { deletePhotoFiles(it.photo) }
        update { s ->
            var next = s.copy(entries = (listOf(e) + s.entries).take(MAX_ENTRIES))
            if (finishWorkout) next = next.copy(workout = null)
            val lesson = _state.value.content?.lessons?.get(e.lessonId)
            if (completeLesson && lesson != null && lesson.tasks.any { it.kind.name == e.kind }) {
                val done = next.tasksDone + "${e.lessonId}:${e.kind}"
                val all = lesson.tasks.all { "${e.lessonId}:${it.kind.name}" in done }
                next = next.copy(tasksDone = done, completed = if (all) next.completed + e.lessonId else next.completed)
            }
            next
        }
        if (e.sec > 0 && !finishWorkout) addSeconds(e.sec)
        if (e.photo.isNotEmpty()) trimArchive()
    }

    fun toggleEntryFav(id: String) {
        update { s -> s.copy(entries = s.entries.map { if (it.id == id) it.copy(fav = !it.fav) else it }) }
    }

    fun deleteEntry(id: String) {
        val e = _state.value.snap.entries.firstOrNull { it.id == id }
        if (e != null) deletePhotoFiles(e.photo)
        update { s -> s.copy(entries = s.entries.filter { it.id != id }) }
    }

    /** Удаляет фотографии записей (оценки остаются), если архив превышает лимит; избранные не трогаем. */
    private var trimJob: Job? = null
    fun trimArchive() {
        trimJob?.cancel()
        trimJob = viewModelScope.launch(Dispatchers.IO) {
            delay(200)
            val limit = _state.value.snap.profile.archiveMb * 1024L * 1024L
            val files = (photosDir.listFiles() ?: emptyArray()).toList()
            var total = files.sumOf { it.length() }
            if (total <= limit) return@launch
            val oldest = _state.value.snap.entries.reversed()
            val removed = HashSet<String>()
            for (e in oldest) {
                if (total <= limit) break
                if (e.photo.isEmpty() || e.fav) continue
                val f = File(photosDir, File(e.photo).name); val o = File(photosDir, "o_" + File(e.photo).name)
                total -= f.length() + o.length()
                f.delete(); o.delete(); removed.add(e.id)
            }
            if (removed.isNotEmpty()) update { s -> s.copy(entries = s.entries.map { if (it.id in removed) it.copy(photo = "") else it }) }
        }
    }

    fun archiveBytes(): Long = (photosDir.listFiles() ?: emptyArray()).sumOf { it.length() }

    fun clearTemp() {
        (tmpDir.listFiles() ?: emptyArray()).forEach { it.delete() }
        File(ctx.cacheDir, "backups").listFiles()?.forEach { it.delete() }
        ctx.cacheDir.listFiles()?.filter { it.name.startsWith("restore-") }?.forEach { it.deleteRecursively() }
    }

    fun clearPhotos() {
        (photosDir.listFiles() ?: emptyArray()).forEach { it.delete() }
        update { s -> s.copy(entries = s.entries.map { it.copy(photo = "") }) }
    }

    // ───────────── резервная копия ─────────────

    fun snapshotJson(): String = store.toJson(_state.value.snap)

    @Synchronized
    fun restore(json: String) {
        val restored = store.parse(json, strict = true)
        saveJob?.cancel()
        trimJob?.cancel()
        check(store.save(restored)) { "Не удалось записать прогресс" }
        _state.update { it.copy(snap = restored, saveFailed = false) }
        runCatching { Reminder.apply(ctx, restored.profile.reminderOn, restored.profile.reminderHour) }
    }

    fun resetAll() {
        photosDir.listFiles()?.forEach { it.delete() }
        val keep = _state.value.snap.profile.copy(onboarded = false)
        update { Snapshot(profile = keep) }
        stack.clear()
        _screen.value = Screen.ONBOARD
    }
}
