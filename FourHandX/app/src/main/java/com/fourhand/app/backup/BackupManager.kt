package com.fourhand.app.backup

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Полная резервная копия приложения в одном файле `.fhbackup` (обычный ZIP).
 *
 * Состав:
 *  - manifest.json            — версия формата, дата, SHA-256 каждого файла (проверка целостности)
 *  - data/progress.json       — прогресс, карточки, профиль, достижения
 *  - data/tracker_stats.json  — время занятий по дням
 *  - files/…                  — фотографии работ и свои фоны из filesDir
 *
 * Модуль не знает о предметной области: чтобы перенести его в другое приложение (например, заметки),
 * достаточно заменить два места, помеченные «ПРИЛОЖЕНИЕ» — что считать основными данными и как их применить.
 * Из файлов в копию входят только фотографии и пользовательские фоны.
 */
object BackupManager {
    const val FORMAT = 2
    const val EXT = "fhbackup"
    const val MIME = "application/octet-stream" // чтобы Диск и др. не дописывали «.zip» к имени

    private const val APP_ID = "com.fourhand.app"
    private const val MANIFEST = "manifest.json"
    private const val PROGRESS = "data/progress.json"
    private const val STATS = "data/tracker_stats.json"
    private const val FILES = "files/"

    /** Папки медиа, переносимые между установками. */
    private val media = setOf("photos", "user")
    private const val MAX_JSON = 16 * 1024 * 1024
    private fun InputStream.readJsonBytes(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = read(buf)
            if (n < 0) return out.toByteArray()
            require(out.size() + n <= MAX_JSON) { "Слишком большой файл данных" }
            out.write(buf, 0, n)
        }
    }

    fun fileName(epochDay: Long): String = "4hand-backup-${java.time.LocalDate.ofEpochDay(epochDay)}.$EXT"

    /** Данные, которые вернул разбор копии. */
    class Restored(
        val progressJson: String,
        val stats: Map<Long, Int>,
        val files: Int,
    )

    /** Краткие сведения о копии для окна подтверждения. */
    class Info(val createdAt: Long, val cards: Int, val files: Int, val legacy: Boolean)

    // ───────────────────────── создание ─────────────────────────

    /** Пишет копию в [out]. Поток не закрывается. */
    fun create(ctx: Context, progressJson: String, stats: Map<Long, Int>, out: OutputStream) {
        val sums = LinkedHashMap<String, String>()
        val extra = ArrayList<Pair<String, File>>()
        collect(ctx.filesDir, ctx.filesDir, extra)

        val statsJson = JSONObject().apply { for ((d, s) in stats) put(d.toString(), s) }.toString()
        val progressBytes = progressJson.toByteArray(Charsets.UTF_8)
        require(progressBytes.size <= MAX_JSON) { "Слишком большой файл прогресса" }
        val statsBytes = statsJson.toByteArray(Charsets.UTF_8)
        sums[PROGRESS] = sha256(progressBytes)
        sums[STATS] = sha256(statsBytes)
        for ((name, f) in extra) sums[FILES + name] = sha256(f)

        val versionName = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        val manifest = JSONObject().apply {
            put("format", FORMAT)
            put("app", APP_ID)
            put("appVersion", versionName)
            put("createdAt", System.currentTimeMillis())
            put("files", JSONObject().apply { for ((k, v) in sums) put(k, v) })
        }.toString().toByteArray(Charsets.UTF_8)

        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST)); zip.write(manifest); zip.closeEntry()
            zip.putNextEntry(ZipEntry(PROGRESS)); zip.write(progressBytes); zip.closeEntry()
            zip.putNextEntry(ZipEntry(STATS)); zip.write(statsBytes); zip.closeEntry()
            for ((name, f) in extra) {
                zip.putNextEntry(ZipEntry(FILES + name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    private fun collect(root: File, dir: File, out: MutableList<Pair<String, File>>) {
        val list = dir.listFiles() ?: return
        for (f in list.sortedBy { it.name }) {
            val rel = f.relativeTo(root).invariantSeparatorsPath
            if (dir == root && f.name !in media) continue
            if (f.isDirectory) collect(root, f, out)
            else if (!f.name.endsWith(".tmp")) out += rel to f
        }
    }

    // ───────────────────────── чтение ─────────────────────────

    private fun isZip(inp: BufferedInputStream): Boolean {
        inp.mark(8)
        val a = inp.read(); val b = inp.read()
        inp.reset()
        return a == 'P'.code && b == 'K'.code
    }

    /**
     * Быстрая проверка файла и сведения о нём, ничего не меняя.
     * Возвращает null, если файл не является копией.
     */
    fun inspect(input: InputStream): Info? {
        return try {
            val inp = BufferedInputStream(input)
            if (!isZip(inp)) {
                val o = JSONObject(inp.readJsonBytes().toString(Charsets.UTF_8))
                if (!o.has("entries") && !o.has("profile")) return null
                return Info(0L, o.optJSONArray("entries")?.length() ?: 0, 0, true)
            }
            var created = 0L
            var cards = 0
            var files = 0
            ZipInputStream(inp).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    when {
                        e.name == MANIFEST -> created = JSONObject(zip.readJsonBytes().toString(Charsets.UTF_8)).optLong("createdAt", 0L)
                        e.name == PROGRESS -> cards = JSONObject(zip.readJsonBytes().toString(Charsets.UTF_8)).optJSONArray("entries")?.length() ?: 0
                        e.name.startsWith(FILES) && !e.isDirectory -> files++
                    }
                }
            }
            Info(created, cards, files, false)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Читает копию во временную папку, проверяет контрольные суммы и только потом возвращает данные.
     * Файлы медиа применяются отдельным вызовом [applyFiles], когда основные данные уже разобраны успешно —
     * так при любой ошибке текущие данные остаются нетронутыми.
     * Бросает исключение, если файл повреждён.
     */
    fun read(ctx: Context, input: InputStream): Pair<Restored, File?> {
        val inp = BufferedInputStream(input)
        if (!isZip(inp)) {
            // старый формат: просто progress.json
            val text = inp.readJsonBytes().toString(Charsets.UTF_8)
            val o = JSONObject(text)
            require(o.has("entries") || o.has("profile")) { "не файл прогресса" }
            return Restored(text, emptyMap(), 0) to null
        }
        val tmp = File(ctx.cacheDir, "restore-${java.util.UUID.randomUUID()}")
        check(tmp.mkdirs()) { "Не удалось создать временную папку" }
        try {
            var manifest: JSONObject? = null
            var progress: String? = null
            var stats: Map<Long, Int> = emptyMap()
            val got = HashMap<String, String>()
            val seen = HashSet<String>()
            var total = 0L
            var files = 0
            ZipInputStream(inp).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name
                    require(seen.add(name) && seen.size <= 12000) { "Повтор файла или слишком много файлов" }
                    require(!name.startsWith("/") && !name.split('/').contains("..")) { "небезопасный путь в архиве" }
                    when {
                        name == MANIFEST -> manifest = JSONObject(zip.readJsonBytes().toString(Charsets.UTF_8))
                        name == PROGRESS -> {
                            val b = zip.readJsonBytes(); progress = b.toString(Charsets.UTF_8); got[name] = sha256(b)
                        }
                        name == STATS -> {
                            val b = zip.readJsonBytes(); got[name] = sha256(b)
                            val so = JSONObject(b.toString(Charsets.UTF_8))
                            stats = so.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to so.optInt(k, 0) } }.toMap()
                        }
                        name.startsWith(FILES) -> {
                            val path = name.removePrefix(FILES).split('/')
                            require(path.size == 2 && path.first() in media && path.last().isNotBlank() &&
                                path.last() != "." && '\\' !in path.last()) { "Недопустимое имя фотографии" }
                            val dst = File(File(tmp, path.first()), path.last())
                            dst.parentFile?.mkdirs()
                            val md = MessageDigest.getInstance("SHA-256")
                            dst.outputStream().use { o ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = zip.read(buf); if (n < 0) break
                                    total += n
                                    require(total <= 3L * 1024 * 1024 * 1024) { "Медиа больше 3 ГБ" }
                                    md.update(buf, 0, n); o.write(buf, 0, n)
                                }
                            }
                            got[name] = hex(md.digest()); files++
                        }
                        else -> error("Неизвестный файл в копии")
                    }
                }
            }
            val m = requireNotNull(manifest) { "нет манифеста" }
            require(m.optString("app") == APP_ID) { "копия от другого приложения" }
            require(m.optInt("format", 0) <= FORMAT) { "копия создана более новой версией приложения" }
            val expect = m.getJSONObject("files")
            for (k in expect.keys()) require(got[k] == expect.getString(k)) { "файл повреждён: $k" }
            require(got.keys.all { expect.has(it) }) { "лишние файлы в архиве" }
            val p = requireNotNull(progress) { "нет прогресса" }
            return Restored(p, stats, files) to tmp
        } catch (e: Exception) {
            tmp.deleteRecursively()
            throw e
        }
    }

    /** Install media and commit parsed progress last. Roll back moved directories on failure. */
    fun applyFiles(ctx: Context, unpacked: File?, commit: () -> Unit) {
        if (unpacked == null) { commit(); return }
        val root = ctx.filesDir
        val old = File(root, ".restore-${java.util.UUID.randomUUID()}")
        val installed = mutableListOf<String>()
        check(old.mkdir()) { "Не удалось подготовить восстановление" }
        try {
            for (name in media) {
                val dst = File(root, name)
                if (dst.exists()) check(dst.renameTo(File(old, name))) { "Не удалось перенести прежние файлы" }
                val src = File(unpacked, name)
                if (src.exists()) check(src.renameTo(dst)) { "Не удалось установить файлы копии" }
                installed.add(name)
            }
            commit()
        } catch (failure: Exception) {
            for (name in installed) File(root, name).deleteRecursively()
            for (name in media) {
                val src = File(old, name)
                if (src.exists()) check(src.renameTo(File(root, name))) { "Ошибка отката. Прежние файлы в ${old.name}" }
            }
            old.delete()
            throw failure
        } finally {
            unpacked.deleteRecursively()
        }
        old.deleteRecursively()
    }

    // ───────────────────────── утилиты ─────────────────────────

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun sha256(b: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(b))
    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return hex(md.digest())
    }
}
