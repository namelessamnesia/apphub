import com.fourhand.app.data.ProgressStore
import java.io.File

/** Проверки, которым нужен новый API (секундомер, copy у Entry). Подмешиваются в check_data.sh, если файл есть. */
fun timerTests() {
    println("── Время занятий и записи ──")
    val ctx = newCtx(); val vm = newVm(ctx)
    fun sec() = vm.state.value.snap.secLog.values.sum()

    vm.startTimer(); Thread.sleep(5300); vm.pauseTimer()
    check("секундомер: 5 с в уроке засчитаны при сворачивании", sec() in 5..6, "${sec()}")
    Thread.sleep(2500)                       // приложение в фоне — время не идёт
    vm.leaveTimed()
    check("время в фоне не засчитывается", sec() in 5..6, "${sec()}")
    val after = sec()

    vm.startTimer(); Thread.sleep(3000); vm.pauseTimer(); Thread.sleep(300); vm.resumeTimer(); Thread.sleep(3000); vm.leaveTimed()
    check("короткие отрезки одного захода складываются (3 + 3 с)", sec() - after in 5..7, "${sec() - after}")
    val after2 = sec()

    vm.startTimer(); Thread.sleep(1200); vm.leaveTimed()
    check("случайный заход короче 5 с не засчитывается", sec() == after2, "${sec() - after2}")

    // сохранение: свёрнутое приложение не теряет минуты
    vm.flush()
    val onDisk = ProgressStore(File(ctx.filesDir, "progress.json")).load().secLog.values.sum()
    check("минуты занятий попадают на диск", onDisk == sec(), "диск $onDisk, память ${sec()}")

    // записи
    val e = entry("c1", photo = "c1.jpg").copy(kind = "TEXT")
    check("Entry.copy меняет только нужное поле", e.copy(fav = true).let { it.fav && it.id == e.id && it.photo == e.photo })
    File(vm.photosDir, "c1.jpg").writeText("x"); File(vm.photosDir, "o_c1.jpg").writeText("x")
    vm.addEntry(e, true)
    check("запись добавлена, урок засчитан", vm.state.value.snap.entries.size == 1 && "s0-01" in vm.state.value.snap.completed)
    vm.toggleEntryFav("c1")
    check("избранное переключается", vm.state.value.snap.entries[0].fav)
    vm.deleteEntry("c1")
    check("удаление записи убирает фото и оригинал", !File(vm.photosDir, "c1.jpg").exists() && !File(vm.photosDir, "o_c1.jpg").exists())
}
