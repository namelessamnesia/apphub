package com.fourhand.app.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fourhand.app.AppViewModel
import com.fourhand.app.backup.BackupManager
import com.fourhand.app.notify.Reminder
import com.fourhand.app.todayEpoch
import com.fourhand.app.durations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsState()
    val p = state.snap.profile
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmPhotos by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var storage by remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(state.snap.entries, busy) {
        if (!busy) storage = withContext(Dispatchers.IO) { vm.archiveBytes() }
    }
    if (busy) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
        androidx.compose.material3.Surface(shape = RoundedCornerShape(20.dp)) {
            Txt("Перенос данных…", 16, modifier = Modifier.padding(24.dp))
        }
    }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            vm.setProfile { it.copy(reminderOn = false) }
            msg = "Разрешите уведомления в настройках Android, чтобы получать напоминания."
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = try {
                withContext(Dispatchers.IO) { val json = vm.snapshotJson()
                    requireNotNull(ctx.contentResolver.openOutputStream(uri)) { "Файл недоступен" }.use { BackupManager.create(ctx, json, state.snap.secLog, it) } }
                "Копия сохранена."
            } catch (e: Exception) { "Не удалось сохранить копию: ${e.message}" } finally { busy = false }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) pendingRestore = uri }
    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val id = withContext(Dispatchers.IO) { BgStore.addCustom(ctx, uri) }
            if (id != null) vm.setProfile { it.copy(bg = id) } else msg = "Не удалось добавить фон."
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Txt("Настройки", 26, weight = FontWeight.Light)

        Section("Внешний вид")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                Txt("Тема • " + C.palette.name, 16, weight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                Palettes.all.indices.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in row) {
                            val pal = Palettes.all[i]
                            val selected = p.theme == i
                            val shape = RoundedCornerShape(15.dp)
                            Column(Modifier.weight(1f).clip(shape).background(pal.bg1)
                                .border(if (selected) 2.dp else 1.dp, if (selected) C.accent else C.text.copy(alpha=.12f), shape)
                                .clickable { vm.setProfile { it.copy(theme = i) } }.padding(12.dp)) {
                                SampleText("Аа  Бб", "marck", 23, color = pal.accent)
                                Txt((if (selected) "✓ " else "") + pal.name, 13, pal.text)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                ChoiceRow("Затемнение фона", null, listOf("Слабое", "Среднее", "Сильное"), p.bgDim) { v -> vm.setProfile { it.copy(bgDim = v) } }
                ChoiceRow("Размер текста", null, listOf("Мелкий", "Обычный", "Крупный"), p.textScale) { v -> vm.setProfile { it.copy(textScale = v) } }
                ToggleRow("Анимация порядка штрихов", null, p.anim) { v -> vm.setProfile { it.copy(anim = v) } }
                if (p.anim) ChoiceRow("Скорость показа", null, listOf("Медленно", "Обычно", "Быстро"), p.pace) { v -> vm.setProfile { it.copy(pace = v) } }
                ToggleRow("Стрелка направления", "Показывать начало движения в обводке", p.hints) { v -> vm.setProfile { it.copy(hints = v) } }
                Txt("Фон", 15, modifier = Modifier.padding(top = 8.dp))
                val items = listOf("" to "Без картинки") + BgStore.builtins(ctx).map { it.id to it.name } + BgStore.customs(ctx).mapIndexed { i, id -> id to "Моё фото ${i + 1}" }
                for ((id, name) in items) {
                    Glass(Modifier.fillMaxWidth().padding(vertical = 3.dp), shape = RoundedCornerShape(14.dp), tint = if (p.bg == id) C.accent.copy(alpha = 0.4f) else C.glass,
                        onClick = { vm.setProfile { it.copy(bg = id) } }) { Txt(name, 14, modifier = Modifier.padding(12.dp)) }
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Добавить своё фото как фон") { bgLauncher.launch("image/*") }
                if (p.bg.startsWith("u:")) { Spacer(Modifier.height(8.dp)); SecondaryButton("Удалить выбранный фон") { BgStore.deleteCustom(ctx, p.bg); vm.setProfile { it.copy(bg = "") } } }
            }
        }

        Section("Распознавание на устройстве")
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                ToggleRow("Локальные нейросети", "Буквы на экране и на фото, текст со страницы. При выключении останутся геометрия и самопроверка.", p.neural) { v -> vm.setProfile { it.copy(neural = v) } }
                ToggleRow("Свой стиль", "Допускайте свой порядок и направление движений. Форма и пропуски проверяются всегда.", p.personal) { v -> vm.setProfile { it.copy(personal = v) } }
            }
        }
        Section("Проверка по фото")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                ChoiceRow("Режим", "Без проверки приложение работает как обычный учебник", listOf("Выкл", "Вкл", "Спрашивать"), p.checkMode) { v -> vm.setProfile { it.copy(checkMode = v) } }
                ChoiceRow("Анализ", "Быстрый — меньше разрешение, расширенный точнее", listOf("Быстрый", "Расширенный"), p.analysisMode) { v -> vm.setProfile { it.copy(analysisMode = v) } }
                ChoiceRow("Бумага по умолчанию", null, listOf("Линейка", "Клетка", "Чистая"), p.paper.coerceAtMost(2)) { v -> vm.setProfile { it.copy(paper = v) } }
                ToggleRow("Всегда показывать выбор области", "Рамка по краям листа перед анализом", p.manualArea) { v -> vm.setProfile { it.copy(manualArea = v) } }
                ToggleRow("Автоопределение листа", "Угадывает границы и выравнивает перспективу", p.autoProcess) { v -> vm.setProfile { it.copy(autoProcess = v) } }
                ToggleRow("Хранить оригиналы фото", "Увеличивает объём архива", p.keepOriginals) { v -> vm.setProfile { it.copy(keepOriginals = v) } }
            }
        }

        Section("Обучение")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                ChoiceRow("Цель в день", "Продолжительность новой тренировки", durations.map { "$it мин" }, durations.indexOf(p.sessionMin)) { v -> vm.setProfile { it.copy(sessionMin = durations[v]) } }
                ChoiceRow("Сложность", "Влияет на последнее задание и допуск при обводке", listOf("Легче", "Обычно", "Строже"), p.difficulty) { v -> vm.setProfile { it.copy(difficulty = v) } }
                ToggleRow("Повторять слабое", "Учитывать самопроверки и показатели по фото в плане дня", p.repeatWeak) { v -> vm.setProfile { it.copy(repeatWeak = v) } }
                ChoiceRow("Наклон схем букв", "Угол при показе порядка штрихов", listOf("0°", "10°", "20°", "30°"), listOf(0, 10, 20, 30).indexOf(p.slant).coerceAtLeast(0)) { v -> vm.setProfile { it.copy(slant = listOf(0, 10, 20, 30)[v]) } }
            }
        }

        Section("Напоминания")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                ToggleRow("Ежедневное напоминание", "Одно уведомление в день, если вы ещё не занимались", p.reminderOn) { v ->
                    if (v && Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.setProfile { it.copy(reminderOn = v) }
                }
                if (p.reminderOn) {
                    ChoiceRow("Время", null, listOf("9:00", "13:00", "19:00", "21:00"), listOf(9, 13, 19, 21).indexOf(p.reminderHour)) { v -> vm.setProfile { it.copy(reminderHour = listOf(9, 13, 19, 21)[v]) } }
                    SecondaryButton("Показать пробное уведомление") { Reminder.show(ctx, state.snap, true) }
                }
            }
        }

        Section("Хранилище")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                Txt("Фото работ: ${storage / 1024 / 1024} МБ из ${p.archiveMb} МБ", 14)
                Spacer(Modifier.height(8.dp))
                ChoiceRow("Лимит архива", "При превышении удаляются старые фото, не избранные", listOf("100", "300", "1000"), listOf(100, 300, 1000).indexOf(p.archiveMb)) { v -> vm.setProfile { it.copy(archiveMb = listOf(100, 300, 1000)[v]) }; vm.trimArchive() }
                SecondaryButton("Очистить временные файлы") { vm.clearTemp(); storage = vm.archiveBytes(); msg = "Временные файлы удалены." }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Удалить все фото (оценки останутся)") { confirmPhotos = true }
            }
        }

        Section("Резервная копия")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                Txt("Один файл: прогресс, записи, фото и ваши фоны. Без облака — сохраните куда угодно (память телефона, Диск, почта).", 13, C.muted)
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Создать копию") { exportLauncher.launch(BackupManager.fileName(todayEpoch())) }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Восстановить из копии") { importLauncher.launch(arrayOf("*/*")) }
            }
        }
        if (msg.isNotEmpty()) Txt(msg, 13, C.gold, modifier = Modifier.padding(top = 10.dp))

        Section("Приватность")
        Txt("Приложение не требует интернета и не отправляет данные. Нет аккаунтов, аналитики и рекламы. Фото хранятся только в памяти приложения; доступ к камере идёт через системное приложение «Камера», а не напрямую.", 13, C.muted)

        Section("О приложении")
        val ver = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { "" }
        Txt("Fourhand X $ver", 14)
        Txt("Геометрия работает независимо от распознавания. Нейросеть подсказывает возможное прочтение, в том числе ошибочное. В журнале сохраняются эскизы обводки.\nБуквы • Fourhand X, адаптация CoMNIST, Gregory Vial и участники, CC BY-SA 4.0.\nСтроки • PP-OCRv6, PaddlePaddle, Metrika Labs, vladlinv, Apache 2.0.", 12, C.muted, modifier = Modifier.padding(top = 4.dp))
        state.content?.loadErrors?.takeIf { it.isNotEmpty() }?.let { Txt("Ошибки контента: " + it.joinToString("; "), 12, C.bad, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(12.dp))
        SecondaryButton("Сбросить весь прогресс") { confirmReset = true }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmReset) Confirm("Сбросить прогресс?", "Уроки, записи и фото будут удалены. Настройки сохранятся.", "Сбросить", onOk = { vm.resetAll(); confirmReset = false }, onCancel = { confirmReset = false })
    if (confirmPhotos) Confirm("Удалить все фото?", "Записи и оценки останутся, снимки пропадут.", "Удалить", onOk = { vm.clearPhotos(); storage = 0; confirmPhotos = false }, onCancel = { confirmPhotos = false })
    pendingRestore?.let { uri ->
        Confirm("Заменить данные копией?", "Текущий прогресс, фото и фоны будут заменены содержимым файла.", "Заменить", onOk = {
            pendingRestore = null
            scope.launch {
                busy = true
                msg = try {
                    withContext(Dispatchers.IO) {
                        val (r, tmp) = ctx.contentResolver.openInputStream(uri)!!.use { BackupManager.read(ctx, it) }
                        BackupManager.applyFiles(ctx, tmp) { vm.restore(r.progressJson) }
                        BgStore.clearCache()
                    }
                    "Данные восстановлены."
                } catch (e: Exception) { "Не удалось восстановить: ${e.message}" } finally { busy = false }
            }
        }, onCancel = { pendingRestore = null })
    }
}
