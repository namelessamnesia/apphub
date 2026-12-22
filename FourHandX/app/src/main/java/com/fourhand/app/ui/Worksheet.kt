package com.fourhand.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fourhand.app.AppViewModel
import com.fourhand.app.data.Task
import com.fourhand.app.analysis.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.tan

private val scripts = listOf("marck", "badscript", "caveat", "allura", "fondamento", "unifraktur")

@Composable
fun Worksheet(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val arg by vm.arg.collectAsState()
    val p = state.snap.profile
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(arg) { mutableStateOf(arg.ifBlank { state.snap.customText.ifBlank { "Лёгкое перо оставляет тонкий след." } }) }
    var font by remember { mutableIntStateOf(0) }
    var grid by remember { mutableIntStateOf(1) }
    var large by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(p.checkMode) }
    val script = scripts[font]
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            exporting = true
            val source = text
            val size = if (large) 30f else 23f
            val guide = grid
            status = try {
                val n = withContext(Dispatchers.IO) { writeSheet(ctx, uri, source, script, size, guide, p.slant) }
                "Пропись сохранена • страниц: $n"
            } catch (_: Exception) { "Не удалось записать PDF. Проверьте свободное место и выберите другую папку." }
            exporting = false
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BackHeader("Своя пропись", { vm.back() })
        WritingField(text, "Напишите буквы, слова или фразу") {
            text = it.take(700)
            vm.setCustomText(text)
            status = ""
        }
        Txt("${text.length} / 700 • текст остаётся на устройстве", 12, C.muted)
        Chips(listOf("Курсив", "Дневник", "Скетч"), if (font < 3) font else -1) { font = it }
        if (text.none { it in 'А'..'я' || it == 'ё' || it == 'Ё' }) {
            Chips(listOf("Allura", "Fondamento", "Готика"), font - 3) { font = it + 3 }
        } else LaunchedEffect(text) { if (font >= 3) font = 0 }
        Glass(Modifier.fillMaxWidth()) {
            SampleText(text.take(140), script, if (large) 34 else 26, Modifier.fillMaxWidth().padding(14.dp))
        }
        Chips(listOf("Линии", "Наклон", "Клетка"), grid) { grid = it }
        ToggleRow("Крупная пропись", "Образец, светлая обводка и пустая строка на листе A4", large) { large = it }
        PrimaryButton(if (exporting) "Сохранение…" else "Сохранить PDF", enabled = text.isNotBlank() && !exporting) {
            runCatching { launcher.launch("Fourhand-X.pdf") }.onFailure { status = "Системный выбор файла недоступен." }
        }
        if (status.isNotEmpty()) Txt(status, 14, C.accent)
        if (text.isNotBlank()) {
            Section("Практика на бумаге")
            val task = remember(text) { Task(Kind.TEXT, "Перепишите свой текст по образцу и ещё раз самостоятельно.",
                "2 раза", listOf("ruled","blank"), listOf("Ровная строка", "Понятные пробелы"), "",
                emptyList(), listOf("Легко прочитать без образца?", "Высота строчных одинаковая?"), 5, text, null) }
            TaskCard(vm, state.content ?: return@Column, "game:free", "Своя пропись", task, mode, { mode = it }, 0)
        }
        Spacer(Modifier.height(28.dp))
    }
}

internal fun writeSheet(ctx: Context, uri: Uri, source: String, font: String, size: Float,
                       grid: Int, slant: Int): Int {
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = HandFonts.get(ctx, font) }
    val line = Paint().apply { strokeWidth = .6f }
    val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = Color.rgb(36, 66, 67) }
    val rows = mutableListOf<String>()
    source.lines().forEach { raw ->
        var rest = raw.trim()
        while (rest.isNotEmpty()) {
            val fit = ink.breakText(rest, true, 490f, null).coerceAtLeast(1)
            val cut = if (fit >= rest.length) rest.length else rest.lastIndexOf(' ', fit).takeIf { it > 0 } ?: fit
            rows.add(rest.take(cut))
            rest = rest.drop(cut).trimStart()
        }
    }
    require(rows.isNotEmpty())
    val capacity = if (size > 25) 5 else 6
    val pages = rows.chunked(capacity)
    val pdf = PdfDocument()
    try {
        pages.forEachIndexed { i, group ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            c.drawText("Fourhand X     /     ${i+1} из ${pages.size}", 38f, 34f, title)
            c.drawText("Дата  __________________", 404f, 34f, title)
            val step = 742f / (3 * capacity)
            repeat(capacity) { row ->
                val sample = group[row % group.size]
                for (j in 0..2) {
                    val y = 48f + (row*3+j+.74f)*step
                    val top = y - size*.58f
                    line.color = Color.rgb(219, 227, 228)
                    c.drawLine(38f, top, 557f, top, line)
                    if (grid > 0) {
                        val dx = if (grid == 1) size * tan(Math.toRadians(slant.toDouble())).toFloat() else 0f
                        c.save()
                        c.clipRect(38f, y-size*.82f, 557f, y+size*.18f)
                        var x = 38f - dx
                        while (x < 558f) {
                            c.drawLine(x, y+size*.18f, x+dx, y-size*.82f, line)
                            x += if (grid == 1) size else size*.58f
                        }
                        c.restore()
                    }
                    line.color = Color.rgb(150, 172, 178)
                    c.drawLine(38f, y, 557f, y, line)
                    ink.color = if (j == 0) Color.rgb(38, 55, 71) else Color.rgb(186, 192, 200)
                    if (j < 2) c.drawText(sample, 48f, y, ink)
                }
            }
            pdf.finishPage(page)
        }
        requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { pdf.writeTo(it) }
    } finally {
        pdf.close()
    }
    return pages.size
}
