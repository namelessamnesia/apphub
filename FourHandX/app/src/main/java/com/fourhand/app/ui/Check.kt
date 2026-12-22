package com.fourhand.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.fourhand.app.AppViewModel
import com.fourhand.app.PhotoPipeline
import com.fourhand.app.Screen
import com.fourhand.app.analysis.Analysis
import com.fourhand.app.analysis.Analyzer
import com.fourhand.app.analysis.Gray
import com.fourhand.app.analysis.Imaging
import com.fourhand.app.analysis.Kind
import com.fourhand.app.analysis.Mark
import com.fourhand.app.analysis.Paper
import com.fourhand.app.analysis.Pt
import com.fourhand.app.analysis.Spec
import com.fourhand.app.data.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.min

private val PAPER_LABELS = listOf("В линейку", "В клетку", "Чистый лист", "Ежедневник", "Блокнот")

private fun paperOf(i: Int) = Paper.values()[i.coerceIn(0, Paper.values().size - 1)]

private enum class Step { SOURCE, LOADING, CROP, WORKING, RESULT, SAVING }

@Composable
fun CheckScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsState()
    val req = vm.checkRequest
    if (req == null) { LaunchedEffect(Unit) { vm.back() }; return }
    val prof = state.snap.profile
    var reference by remember { mutableStateOf(req.text) }
    val content = state.content

    var step by remember { mutableStateOf(Step.SOURCE) }
    var paper by remember { mutableStateOf(prof.paper.coerceIn(0, 4)) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var failMsg by remember { mutableStateOf<String?>(null) }
    var flat by remember { mutableStateOf<Gray?>(null) }
    var reading by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Analysis?>(null) }
    val corners = remember { mutableStateListOf<Offset>() } // в долях изображения 0..1
    var autoNote by remember { mutableStateOf("") }
    val self = remember { mutableStateListOf<Int>().also { l -> repeat(req.selfcheck.size) { l.add(req.initialSelf.getOrNull(it) ?: -1) } } }
    var saved by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val photoFile = remember { File(vm.tmpDir, "camera.jpg") }
    val fullPage = listOf(Offset.Zero, Offset(1f, 0f), Offset(1f, 1f), Offset(0f, 1f))
    fun importImage(uri: Uri, camera: Boolean = false) {
        step = Step.LOADING
        failMsg = null
        bitmap = null
        original = null
        flat = null
        result = null
        reading = ""
        corners.clear()
        scope.launch {
            val b = withContext(Dispatchers.IO) {
                try { PhotoPipeline.load(ctx, uri, if (prof.analysisMode == 0) 1280 else 1800) }
                finally { if (camera) photoFile.delete() }
            }
            if (b == null || min(b.width, b.height) < 64) {
                failMsg = "Не удалось прочитать снимок или он слишком мал. Выберите другой файл."
                step = Step.SOURCE
                return@launch
            }
            val page = if (!prof.autoProcess) null else withContext(Dispatchers.Default) {
                runCatching {
                    val g = PhotoPipeline.toGray(b)
                    Imaging.detectPage(g)?.map { Offset((it.x / g.w).coerceIn(0f,1f), (it.y / g.h).coerceIn(0f,1f)) }
                }.getOrNull()?.takeIf { validCorners(it) }
            }
            bitmap = b
            if (prof.keepOriginals) original = b
            corners.addAll(page ?: fullPage)
            autoNote = if (page != null) "Лист найден автоматически. Проверьте границы."
                else "Выделите область письма, потянув за углы."
            step = if (!prof.manualArea && page != null) Step.WORKING else Step.CROP
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) importImage(Uri.fromFile(photoFile), true) else photoFile.delete()
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importImage(uri)
    }

    // запуск анализа
    LaunchedEffect(step) {
        if (step != Step.WORKING) return@LaunchedEffect
        val b = bitmap ?: run { step = Step.SOURCE; return@LaunchedEffect }
        val cs = corners.toList()
        val kind = Kind.parse(req.kind)
        val tmpl = if (kind == Kind.GLYPH && content != null) {
            val ch = req.text.firstOrNull()
            val id = if (ch != null && ch.isUpperCase()) "ru.upper.$ch" else "ru.lower.${ch ?: ' '}"
            content.glyphs[id]?.polylines(2f)
        } else null
        val spec = Spec(kind, paperOf(paper), req.targetSlant, null, tmpl)
        val out = withContext(Dispatchers.Default) {
            try {
                var g = PhotoPipeline.toGray(b)
                if (cs != fullPage) {
                    val pts = Array(4) { Pt(cs[it].x * (g.w - 1), cs[it].y * (g.h - 1)) }
                    g = requireNotNull(Imaging.warp(g, pts, if (prof.analysisMode == 0) 1100 else 1600))
                }
                if (prof.analysisMode == 0) g = Imaging.limitSide(g, 1000)
                Analyzer.analyze(g, spec)
            } catch (t: Throwable) { null }
        }
        if (out == null) { failMsg = "Внутренняя ошибка анализа. Результат не получен — это не оценка вашего письма."; step = Step.SOURCE }
        else {
            reading = withContext(Dispatchers.Default) {
                com.fourhand.app.Offline.page(ctx,prof.neural,out,kind,reference)
            }
            result = out; flat = out.flat; step = Step.RESULT
        }
    }

    val scroll = rememberScrollState()
    LaunchedEffect(step) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp)) {
        BackHeader("Проверка по фото", onBack = { vm.back() })
        Txt(req.title, 14, C.muted)
        Spacer(Modifier.height(12.dp))

        when (step) {
            Step.SOURCE -> {
                Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Txt("Как снимать", 16, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Bullets(listOf(
                            if (req.kind == "GLYPH") "Оставьте в рамке одну букву целиком, включая точки и выносные элементы."
                            else "Снимайте сверху. Для чтения выберите одну колонку, до 24 строк.",
                            "Ровный свет без бликов и теней от руки и телефона.",
                            "Тёмная ручка на светлой бумаге; пишите крупно (высота строчных 5–8 мм).",
                        ), 13)
                        Txt("Фото обрабатывается только на этом устройстве и никуда не отправляется.", 12, C.muted, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (req.lessonId == "game:page" && prof.neural) {
                    WritingField(reference,"Текст для сверки слов, если есть") { reference = it.take(700) }
                    Spacer(Modifier.height(12.dp))
                }
                Txt("Бумага", 14, C.muted)
                Chips(PAPER_LABELS.take(3), if (paper < 3) paper else -1) { paper = it }
                Spacer(Modifier.height(6.dp))
                Chips(PAPER_LABELS.drop(3), if (paper >= 3) paper - 3 else -1) { paper = it + 3 }
                Txt("Линейка и клетка отфильтровываются от письма; на чистом листе анализ надёжнее всего.", 12, C.muted, modifier = Modifier.padding(top = 4.dp))
                if (failMsg != null) Txt(failMsg!!, 14, C.bad, modifier = Modifier.padding(top = 10.dp))
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Снять на камеру") {
                    photoFile.parentFile?.mkdirs()
                    try { takePicture.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", photoFile)) } catch (e: Exception) { failMsg = "Камера недоступна. Выберите снимок из галереи." }
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Выбрать из галереи") { runCatching { pick.launch("image/*") }.onFailure { failMsg = "Галерея недоступна." } }
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Обойтись без проверки") { vm.back() }
            }

            Step.CROP -> {
                val b = bitmap
                if (b != null) {
                    if (autoNote.isNotEmpty()) Txt(autoNote, 13, C.muted, modifier = Modifier.padding(bottom = 8.dp))
                    CropBox(b, corners)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { SecondaryButton("↻ Повернуть") {
                            val nb = PhotoPipeline.rotate(b, 90f); bitmap = nb
                            val old = corners.toList(); corners.clear()
                            for (o in old) corners.add(Offset(1f - o.y, o.x))
                            // порядок после поворота: ЛВ ← ЛН
                            val r = corners.toList(); corners.clear(); corners.addAll(listOf(r[3], r[0], r[1], r[2]))
                        } }
                        Box(Modifier.weight(1f)) { SecondaryButton("Весь снимок") {
                            corners.clear(); corners.addAll(fullPage)
                        } }
                    }
                    Spacer(Modifier.height(10.dp))
                    val valid = validCorners(corners)
                    if (!valid) Txt("Расправьте рамку. Её края не должны пересекаться.", 14, C.bad)
                    PrimaryButton("Анализировать", enabled = valid) { step = Step.WORKING }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Другой снимок") { step = Step.SOURCE }
                }
            }

            Step.WORKING, Step.LOADING, Step.SAVING -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = C.accent)
                        Spacer(Modifier.height(16.dp))
                        Txt(if (step == Step.LOADING) "Подготовка снимка…" else if (step == Step.SAVING) "Сохранение…" else "Анализ на устройстве…", 15, C.muted)
                    }
                }
            }

            Step.RESULT -> {
                val a = result
                failMsg?.let { Txt(it, 14, C.bad) }
                if (a != null) ResultView(vm, a, req.title, req.selfcheck, self, saved, reading, req.text,
                    onRetake = { saved = false; step = Step.SOURCE },
                    onSave = { complete ->
                        if (step == Step.RESULT && !saved) {
                            step = Step.SAVING
                            val id = UUID.randomUUID().toString().take(12)
                            val scores = a.metrics.mapNotNull { m -> m.score?.let { m.metric.name to it } }.toMap()
                            val confidence = a.metrics.associate { it.metric.name to (it.confidence*100).toInt() }
                            val detail = listOf(a.quality, a.issues.joinToString(" ") { it.text }, reading, a.notes.joinToString(" "))
                                .filter { it.isNotBlank() }.joinToString("\n").take(1300)
                            val fl = flat
                            val keep = original
                            val answers = self.filter { it >= 0 }
                            scope.launch {
                                var photo = ""
                                if (fl != null && !a.blocked) {
                                    val written = withContext(Dispatchers.IO) {
                                        val image = File(vm.photosDir, "$id.jpg")
                                        val source = File(vm.photosDir, "o_$id.jpg")
                                        runCatching {
                                            PhotoPipeline.saveJpeg(PhotoPipeline.toBitmap(fl), image, 80)
                                            if (keep != null) PhotoPipeline.saveJpeg(keep, source, 85)
                                        }.onFailure { image.delete(); source.delete() }.isSuccess
                                    }
                                    if (written) photo = "$id.jpg"
                                    else failMsg = "Сохранены только результаты. Снимок записать не удалось."
                                }
                                vm.addEntry(Entry(id, System.currentTimeMillis(), req.lessonId, req.kind,
                                    if (a.blocked) 0 else 1, req.timeSec, scores, answers, photo, reference.take(700), confidence = confidence, detail = detail, paper = paper), complete)
                                saved = true
                                step = Step.RESULT
                            }
                        }
                    },
                    onDone = { vm.back() },
                )
            }
        }
        Spacer(Modifier.height(100.dp))
    }
}

/** Снимок с четырьмя перетаскиваемыми углами. Углы — в долях изображения. */
@Composable
private fun CropBox(b: Bitmap, corners: MutableList<Offset>) {
    val img: ImageBitmap = remember(b) { b.asImageBitmap() }
    var drag by remember { mutableStateOf(-1) }
    val ratio = b.width.toFloat() / b.height
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).pointerInput(b) {
        detectDragGestures(
            onDragStart = { pos ->
                val sz = size
                var best = -1; var bd = 90f * density
                for (i in corners.indices) {
                    val d = hypot(pos.x - corners[i].x * sz.width, pos.y - corners[i].y * sz.height)
                    if (d < bd) { bd = d; best = i }
                }
                drag = best
            },
            onDragEnd = { drag = -1 }, onDragCancel = { drag = -1 },
        ) { change, amount ->
            change.consume()
            if (drag >= 0) {
                val c = corners[drag]
                corners[drag] = Offset((c.x + amount.x / size.width).coerceIn(0f, 1f), (c.y + amount.y / size.height).coerceIn(0f, 1f))
            }
        }
    }) {
        Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize()) {
            val pts = corners.map { Offset(it.x * size.width, it.y * size.height) }
            if (pts.size == 4) {
                for (i in 0 until 4) drawLine(Color(0xFF5CE1E6), pts[i], pts[(i + 1) % 4], strokeWidth = 3f)
                for (p in pts) { drawCircle(Color(0x665CE1E6), 26f, p); drawCircle(Color.White, 9f, p) }
            }
        }
    }
}

@Composable
private fun ResultView(
    vm: AppViewModel, a: Analysis, title: String, selfQ: List<String>, self: MutableList<Int>, saved: Boolean, reading: String, sample: String,
    onRetake: () -> Unit, onSave: (Boolean) -> Unit, onDone: () -> Unit,
) {
    for (i in a.issues) {
        Glass(Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = RoundedCornerShape(18.dp),
            tint = (if (i.level >= 2) C.bad else C.gold).copy(alpha = 0.18f)) {
            Txt((if (i.level >= 2) "Анализ невозможен. " else "Внимание. ") + i.text, 14, modifier = Modifier.padding(14.dp))
        }
    }
    if (a.blocked) {
        Spacer(Modifier.height(8.dp))
        Txt("Оценка не выставлена — так честнее, чем гадать по плохому снимку.", 14, C.muted)
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Переснять", onClick = onRetake)
        Spacer(Modifier.height(10.dp))
        if (saved) PrimaryButton("Готово", onClick = onDone)
        else {
            selfQ.forEachIndexed { i, q ->
                Txt(q, 14, modifier = Modifier.padding(vertical = 8.dp))
                Chips(listOf("Нет", "Частично", "Да"), self[i]) { self[i] = it }
            }
            SecondaryButton("Засчитать без фото") { onSave(true) }
        }
        return
    }
    val fl = a.flat
    if (fl != null) {
        val bmp = remember(fl) { PhotoPipeline.toBitmap(fl).asImageBitmap() }
        Box(Modifier.fillMaxWidth().aspectRatio(fl.w.toFloat() / fl.h)) {
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Canvas(Modifier.fillMaxSize()) {
                val sx = size.width / fl.w; val sy = size.height / fl.h
                for (m in a.marks) {
                    val col = if (m.warn) Color(0xFFFF8585) else Color(0xFF7BD389)
                    if (m.kind == Mark.LINE) drawLine(col, Offset(m.x1 * sx, m.y1 * sy), Offset(m.x2 * sx, m.y2 * sy), strokeWidth = 3f)
                    else drawRect(col, Offset(m.x1 * sx, m.y1 * sy), Size((m.x2 - m.x1) * sx, (m.y2 - m.y1) * sy), style = Stroke(3f))
                }
            }
        }
        Txt("Красным отмечено то, что заметно выбивается из вашего собственного письма на снимке.", 12, C.muted, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(12.dp))
    Txt(a.quality, 12, C.muted)
    if (reading.isNotEmpty()) {
        Section("Как прочитала нейросеть")
        Glass(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
            Txt(reading, 16)
            Txt("Сверьте со своей записью. Ошибки распознавания не меняют оценки.", 12, C.muted)
        } }
    }
    if (a.metrics.any { it.score != null && it.confidence < .5f }) {
        Txt("Ориентировочные баллы сохранятся отдельно от расчёта прогресса. Для уточнения добавьте строку или переснимите лист.",13,C.gold)
    }
    Section("Что измерено")
    Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp)) {
            if (a.metrics.isEmpty()) Txt("По этому снимку ни один показатель оценить уверенно не удалось.", 14, C.muted)
            for (m in a.metrics) {
                val conf = if (m.score != null && m.confidence < 0.5f) " (мало данных — оценка ориентировочная)" else ""
                MetricBar(m.metric.label, m.score, listOf(m.value, m.comment + conf).filter { it.isNotBlank() && it != "—" }.joinToString(" • "))
            }
        }
    }
    val weakest = a.metrics.filter { (it.score ?: 100) < 75 && it.confidence >= .5f }.minByOrNull { it.score ?: 100 }
    val drill = weakest?.let { m -> com.fourhand.app.drills.firstOrNull { m.metric.name in it.metrics } }
    if (weakest?.metric == com.fourhand.app.analysis.Metric.FORM_MATCH && sample.isNotBlank() && sample.first().uppercaseChar() in com.fourhand.app.analysis.LetterNet.ABC) {
        val ch = sample.first()
        Section("Разберите букву «$ch»")
        Txt(com.fourhand.app.letterTask(ch).tip,15,C.accent)
        SecondaryButton("Показать движение") { vm.go(Screen.INK,com.fourhand.app.glyphId(ch)) }
    }
    if (drill != null) {
        Section("Что изменить в следующей строке")
        Txt(drill.fix, 16, C.accent)
        SampleText(drill.row, drill.font, 26, Modifier.fillMaxWidth())
    }
    if (a.notes.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(14.dp)) { Txt("Оговорки", 13, C.muted); Bullets(a.notes, 12, C.muted) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Txt("Показатели независимы, общего балла нет. Это геометрия, а не «красота»: пороги подобраны на тестовых изображениях, на вашей бумаге и ручке возможны отклонения. Решающее слово — ваш глаз.", 12, C.muted)

    if (selfQ.isNotEmpty()) {
        Section("Ваша оценка")
        Glass(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                selfQ.forEachIndexed { i, q ->
                    Txt(q, 14, modifier = Modifier.padding(top = if (i == 0) 0.dp else 12.dp, bottom = 6.dp))
                    Chips(listOf("Нет", "Частично", "Да"), self[i]) { self[i] = it }
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    if (!saved) {
        PrimaryButton("Сохранить и засчитать задание") { onSave(true) }
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Сохранить без зачёта задания") { onSave(false) }
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Переснять", onClick = onRetake)
    } else {
        Txt("Сохранено в «Мой почерк».", 14, C.good)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Готово", onClick = onDone)
    }
}


private fun validCorners(c: List<Offset>): Boolean {
    if (c.size != 4) return false
    return c.indices.all { i ->
        val a = c[i]
        val b = c[(i + 1) % 4]
        val d = c[(i + 2) % 4]
        (b.x - a.x)*(d.y - b.y) - (b.y - a.y)*(d.x - b.x) > .008f
    }
}
