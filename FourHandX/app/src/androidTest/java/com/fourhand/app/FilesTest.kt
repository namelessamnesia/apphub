package com.fourhand.app

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fourhand.app.backup.BackupManager
import com.fourhand.app.ui.writeSheet
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class FilesTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun printableA4() {
        val file = File(ctx.cacheDir, "practice.pdf")
        val n = writeSheet(ctx, Uri.fromFile(file), "Лёгкое перо. ".repeat(45), "marck", 30f, 1, 20)
        assertTrue(n >= 2)
        val pdf = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
        assertEquals(n, pdf.pageCount)
        val page = pdf.openPage(0)
        assertEquals(595, page.width)
        assertEquals(842, page.height)
        page.close()
        pdf.close()
        file.delete()
    }

    @Test fun mediaRollbackAndRestore() {
        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val photo = File(dir, "backup-check.jpg").apply { writeText("first") }
        val bytes = ByteArrayOutputStream()
        BackupManager.create(ctx, """{"profile":{}}""", emptyMap(), bytes)
        photo.writeText("second")
        fun install(fail: Boolean) {
            val (_, tmp) = BackupManager.read(ctx, bytes.toByteArray().inputStream())
            BackupManager.applyFiles(ctx, tmp) { check(!fail) }
        }
        assertTrue(runCatching { install(true) }.isFailure)
        assertEquals("second", photo.readText())
        install(false)
        assertEquals("first", photo.readText())
        photo.delete()
    }
}
