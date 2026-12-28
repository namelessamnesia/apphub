package app.nocturne.books

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Test
import org.junit.Assert.*

class BooksTest {
    private fun text(str: String, name: String, encoding: String = "UTF-8"): Publication {
        val tmp = File.createTempFile("read", ".doc")
        return try {
            tmp.writeBytes(str.toByteArray(charset(encoding)))
            BookReader.read(tmp, name)
        } finally { tmp.delete() }
    }
    private fun archive(name: String, vararg entries: Pair<String, String>): Publication {
        val tmp = File.createTempFile("read", ".zip")
        return try {
            ZipOutputStream(tmp.outputStream()).use { z ->
                for ((path, content) in entries) {
                    z.putNextEntry(ZipEntry(path))
                    z.write(content.toByteArray())
                    z.closeEntry()
                }
            }
            BookReader.read(tmp, name)
        } finally { tmp.delete() }
    }
    private val fb = """<?xml version="1.0"?><FictionBook xmlns:l="x"><description><title-info>
        <book-title>Маяк</book-title><author><first-name>Лев</first-name><last-name>Котов</last-name></author>
        </title-info></description><body><section><title><p>Ветер</p></title>
        <p>Тихий <strong>вечер</strong>.<a type="note">[1]</a></p></section>
        <section><title><p>Ночь</p></title><p>Луна.</p></section></body>
        <body name="notes"><section><p>Сноска.</p></section></body><binary>ZZZ</binary></FictionBook>"""
    @Test fun illustratedBook() {
        val f=File.createTempFile("pictures",".fb2")
        try {
            f.outputStream().use { out ->
                out.write(fb.substringBefore("ZZZ").toByteArray())
                val block=ByteArray(65536){65}
                repeat(260){out.write(block)}
                out.write("</binary></FictionBook>".toByteArray())
            }
            assertEquals(2,BookReader.read(f,"pictures.fb2").sections.size)
        } finally { f.delete() }
    }
    @Test fun fb2() {
        listOf(text(fb, "a.fb2"), archive("a.fb2.zip", "b/c.fb2" to fb), text(fb, "a.fb2", "windows-1251")).forEach {
            assertEquals("Маяк", it.title)
            assertEquals("Лев Котов", it.author)
            assertEquals(listOf("Ветер", "Ночь"), it.sections.map { s -> s.title })
            val first = it.sections[0].lines.joinToString(" ")
            assertTrue(first.contains("Тихий вечер."))
            assertFalse(first.contains("[1]"))
            assertFalse(it.sections.toString().contains("Сноска"))
        }
    }
    @Test fun spineOrderAndCleanup() {
        val b = archive("title.epub",
            "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="OPS/item.opf"/></rootfiles></container>""",
            "OPS/item.opf" to """<package><metadata><dc:title>Заря</dc:title><dc:creator>Ася</dc:creator></metadata>
               <manifest><item id="a" href="one.xhtml"/><item id="b" href="../two%20words.xhtml#top"/>
               <item id="n" properties="nav" href="nav"/></manifest>
               <spine><itemref idref="n"/><itemref idref="b"/><itemref idref="a"/></spine></package>""",
            "OPS/one.xhtml" to "<h1>Финал</h1><p>Конец.</p>",
            "two words.xhtml" to "<nav>Служебное</nav><h1>Начало</h1><p>Раз &amp; два.</p><script>скрипт</script>")
        assertEquals("Заря", b.title)
        assertEquals("Ася", b.author)
        assertEquals(listOf("Начало", "Финал"), b.sections.map { it.title })
        assertTrue(b.sections.first().lines.joinToString().contains("Раз & два."))
        assertFalse(b.sections.toString().contains("Служебное"))
        assertFalse(b.sections.toString().contains("скрипт"))
    }
    @Test fun docsAndMarkup() {
        val d = archive("t.docx", "word/document.xml" to
            """<w:document><w:p><w:r><w:t>Све</w:t></w:r><w:r><w:t>тло.</w:t></w:r></w:p></w:document>""")
        assertEquals("Светло.", d.sections.first().lines.first())
        val odt = archive("t.odt", "content.xml" to "<doc><text:h>Залив</text:h><text:p>Море</text:p></doc>")
        assertEquals("Залив", odt.sections.first().title)
        assertEquals("Небо", text("# Небо\nТучи", "f.md").title)
        assertEquals("Ветер", text("<title>Ветер</title><p>Листья</p>", "f.html").title)
        assertEquals(2, text("Глава I\nЗалив.\nГлава II\nПесок.", "t.txt", "UTF-16").sections.size)
    }
    @Test(expected = ReadProblem::class) fun noContent() { text("<html><script>ignore</script></html>", "x.html") }
    @Test(expected = ReadProblem::class) fun ambiguousZip() { archive("x.zip","a.fb2" to fb, "b.fb2" to fb) }
    @Test(expected = ReadProblem::class) fun pathsCannotEscapeArchive() {
        archive("x.epub", "META-INF/container.xml" to """<rootfile full-path="../external.opf"/>""")
    }
    @Test fun longText() {
        val s = "Сильный ветер. ".repeat(6000) + "ю".repeat(800)
        val book = BookReader.plain(s, "Тест")
        assertTrue(book.sections.all { it.lines.size <= 120 })
        val pieces = book.sections.flatMap { it.lines }
        assertTrue(pieces.all { it.length in 1..Phrases.LIMIT })
        assertEquals(s.replace(" ", ""), pieces.joinToString("").replace(" ", ""))
        val dir = java.nio.file.Files.createTempDirectory("speech").toFile()
        try {
            SpeechFiles.save(dir, 154, book)
            assertEquals(book.sections[1].lines, SpeechFiles.read(dir, 154, 1))
        } finally { dir.deleteRecursively() }
    }
    @Test fun clockAndVoiceChanges() {
        val clock = ReadingClock.read(ReadingClock(intArrayOf(2,8,7)).uri(42, 1) + "&v=7")
        assertEquals(17, clock.duration)
        assertEquals(1, clock.part(2))
        assertEquals(2, clock.part(10))
        assertEquals(6, clock.second(1, 5500, 11000))
        assertEquals(5500L, clock.offsetMs(6, 1, 11000))
        assertEquals(15, Voices.all.map { it.id }.distinct().size)
        assertEquals(48, wave(floatArrayOf(0.2f, -0.8f), 44100).size)
    }
}
