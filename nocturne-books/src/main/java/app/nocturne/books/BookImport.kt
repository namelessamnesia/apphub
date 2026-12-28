package app.nocturne.books

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import app.nocturne.data.Book
import app.nocturne.data.Chapter
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import java.io.File
import java.io.Writer
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BookImport {
    private fun pdf(ctx: Context, f: File, name: String): Publication {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val memory = MemoryUsageSetting.setupMixed(12L shl 20, 128L shl 20).setTempDir(ctx.cacheDir)
        try {
            PDDocument.load(f, memory).use { doc ->
                ensure(!doc.isEncrypted && doc.currentAccessPermission.canExtractContent(),
                    "PDF защищён от извлечения текста.")
                ensure(doc.numberOfPages <= 3000, TOO_BIG)
                val text = StringBuilder()
                PDFTextStripper().writeText(doc, object : Writer() {
                    override fun write(c: CharArray, off: Int, len: Int) {
                        ensure(len <= MAX_CHARS - text.length, TOO_BIG)
                        text.append(c, off, len)
                    }
                    override fun flush() = Unit
                    override fun close() = Unit
                })
                val meta = doc.documentInformation
                return BookReader.plain(text.toString().replace(Regex("(?<=\\p{L})-\\r?\\n(?=\\p{Ll})"), ""),
                    meta.title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.'), author = meta.author.orEmpty())
            }
        } catch (_: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
            throw ReadProblem("Для чтения нужен PDF без пароля.")
        }
    }

    // Use a random private path. Never materialise archive paths or sibling entries.
    private suspend fun fromZip(file:File,temp:File,choose:suspend (List<String>)->String):String? =
        ZipFile(file).use { zip ->
            val names=BookReader.booksIn(zip)
            if(names.isEmpty())return@use null
            val path=names.singleOrNull() ?: choose(names)
            ensure(path in names,"Книга не найдена в ZIP.")
            val entry=requireNotNull(zip.getEntry(path))
            ensure(entry.size in 1..(64L shl 20),TOO_BIG)
            val crc=java.util.zip.CRC32()
            zip.getInputStream(entry).use { src ->
                temp.outputStream().buffered().use { out ->
                    val buf=ByteArray(32768)
                    var total=0L
                    while(true) {
                        val n=src.read(buf)
                        if(n<0)break
                        total+=n
                        ensure(total<=entry.size,TOO_BIG)
                        crc.update(buf,0,n)
                        out.write(buf,0,n)
                    }
                    ensure(total==entry.size && crc.value==entry.crc,"Книга в ZIP повреждена.")
                }
            }
            path.substringAfterLast('/')
        }

    private fun cover(ctx: Context, file: File, ext: String, id: Long): String? = runCatching {
        val data = when (ext) {
            "epub" -> ZipFile(file).use { z ->
                val images = z.entries().asSequence().filter {
                    it.name.substringAfterLast('.').lowercase() in listOf("jpg", "jpeg", "png", "webp") &&
                        it.size in 1024..(6L shl 20)
                }.toList()
                val pick = images.firstOrNull { "cover" in it.name.lowercase() } ?: images.singleOrNull() ?: return null
                z.getInputStream(pick).use { it.limited(6 shl 20) }
            }
            "fb2", "zip", "fbz" -> {
                if(ext=="fb2" && file.length()>(16L shl 20))return null
                val bytes = if (ext == "fb2") file.inputStream().use { it.limited(16 shl 20) }
                    else ZipFile(file).use { z ->
                        val entry = z.entries().asSequence().first { it.name.endsWith(".fb2", true) }
                        z.getInputStream(entry).use { it.limited(16 shl 20) }
                    }
                val raw = bytes.toString(Charsets.ISO_8859_1)
                val ref = Regex("""(?is)<coverpage\b[^>]*>\s*<image\b[^>]*href=["']#([^"']+)""")
                    .find(raw)?.groupValues?.get(1) ?: return null
                val tag = Regex("""(?i)<binary\b[^>]*\bid=["']${Regex.escape(ref)}["'][^>]*>""").find(raw) ?: return null
                val start = tag.range.last + 1
                val end = raw.indexOf('<', start)
                if (end - start !in 1..(8 shl 20)) return null
                Base64.decode(raw.substring(start, end), Base64.DEFAULT)
            }
            else -> return null
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0 || maxOf(opts.outWidth, opts.outHeight) > 24000) return null
        opts.inJustDecodeBounds = false; opts.inSampleSize = 1
        while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 950) opts.inSampleSize *= 2
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return null
        val out = File(ctx.filesDir, "covers/$id.jpg")
        out.parentFile?.mkdirs()
        try { out.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.JPEG, 89, it)) } }
        finally { bmp.recycle() }
        out.absolutePath
    }.getOrNull()

    suspend fun load(ctx: Context, uri: Uri, voice: Int,
        choose:suspend (List<String>)->String={ throw ReadProblem("Выберите одну книгу в ZIP.") }): Book = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        val ext = name.substringAfterLast('.').lowercase()
        val input = File.createTempFile("book-", ".part", ctx.cacheDir)
        var nested:File?=null
        try {
            cr.openInputStream(uri)?.buffered()?.use { src ->
                input.outputStream().buffered().use { dest ->
                    val bytes = ByteArray(32768)
                    var size = 0L
                    while (true) {
                        val n = src.read(bytes)
                        if (n < 0) break
                        size += n
                        ensure(size <= (64L shl 20), TOO_BIG)
                        dest.write(bytes, 0, n)
                    }
                }
            } ?: throw ReadProblem("Нет доступа к файлу")
            val selected=if(ext=="zip") {
                val temp=File.createTempFile("entry-", ".part",ctx.cacheDir)
                nested=temp
                fromZip(input,temp,choose)
            } else null
            val source=if(selected==null)input else requireNotNull(nested)
            val filename=selected ?: name
            val type=filename.substringAfterLast('.').lowercase()
            val loadedFormat=type.uppercase()
            val parsed=if(type=="pdf")pdf(ctx,source,filename) else BookReader.read(source,filename)
            var id = System.currentTimeMillis()
            while (SpeechFiles.folder(ctx.filesDir, id).exists()) id++
            val chapters = parsed.sections.mapIndexed { i, section ->
                val clock = ReadingClock(section.lines.map { Phrases.seconds(it) }.toIntArray())
                Chapter(section.title, clock.duration, clock.uri(id, i) + "&r=" + section.roles + "&j=" + section.joins + "&rev=14" + RoleEdits.names(section.people))
            }
            SpeechFiles.save(ctx.filesDir, id, parsed)
            Book(id, parsed.title, parsed.author, hue = Math.floorMod(parsed.title.hashCode(), 360).toFloat(),
                chapters = chapters, positionSec = 0, addedDaysAgo = 0, addedAt = id,
                coverPath = if(loadedFormat=="PDF") null else cover(ctx, source, type, id), voice = voice,
                format = if (loadedFormat in setOf("ZIP","FBZ")) "FB2" else loadedFormat)
        } finally { nested?.delete(); input.delete() }
    }
}
