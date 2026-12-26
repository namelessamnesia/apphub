package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test
import java.util.zip.*

class Reader14Test {
    private fun roles(s:String)=Dialogue.split(s).joinToString("") {it.role.toString()}
    @Test fun interruptionsAndNames() {
        assertEquals("fnfnf",roles("— Тише, — шепнула она. — Жди, — добавила она. — Уже близко."))
        assertEquals("nfnm",roles("Она ответила: «Пора». Он сказал: «Подожди»."))
        assertEquals("fn",roles("— Ещё рано, — говорит мама."))
        assertEquals("mn",roles("— Не спи, — рявкнул капитан."))
        assertEquals("fn",roles("— Рассвет! — восклицает Лиза."))
        assertEquals("nm",roles("Павел: Всё готово."))
        assertEquals("f",roles("— Я опоздала."))
        val scene=Scene()
        assertEquals('f',scene.read("— Дальше, — сказала Эмбер.","").first().role)
        assertEquals('f',scene.read("— Осторожно, — говорит Эмбер.","").first().role)
        assertEquals('n',Scene().read("— Осторожно, — говорит Эмбер.","").first().role)
        assertEquals("n",roles("Понятия «голос» и «эхо» не совпадают."))
        assertEquals("n",roles("Раздел: Основные понятия."))
        assertEquals("n",roles("— Ты сказала правду?"))
    }
    @Test fun optionalContext() {
        val ch=Chapters()
        listOf("— Привет! — сказала она.","— Ты здесь? — спросил он.","— Да.","— Прекрасно! — ответил он.").forEach(ch::paragraph)
        val section=ch.book("Тест","","").sections.single()
        assertEquals("fnmnFmn",section.roles)
        assertEquals(0,Casting(true,10,11,false).voice('F',0))
        assertEquals(10,Casting(true,10,11,true).voice('F',0))
        assertEquals(13,Casting(true,12,13).voice('m',0))
        assertEquals(0,Casting(false,12,13).voice('m',0))
        for(v in Voices.all) {
            val uri=RoleEdits.set(ReadingClock(intArrayOf(5)).uri(43,1),0,RoleEdits.direct[v.id])
            val role=RoleEdits.resolve('n',RoleEdits.assigned(uri,0))
            assertEquals(v.id,Casting(true).voice(role,0))
        }
    }
    @Test fun cleanForSpeechOnly() {
        assertEquals("две тысячи двадцать шесть",SpokenRussian.clean("2026"))
        assertEquals("два часа одна минута",SpokenRussian.clean("02:01"))
        assertEquals("одиннадцать минут",SpokenRussian.clean("11 минут"))
        assertEquals("прочти.",SpokenRussian.clean("Прочти[12]."))
        assertEquals("wh_q",SpokenRussian.type("зач+ем?"))
        assertEquals("general_q",SpokenRussian.type("ты слышишь?"))
        assertEquals("alternative_q",SpokenRussian.type("здесь или там?"))
        assertEquals("exclam",SpokenRussian.type("скорее!"))
        assertTrue(SpokenRussian.parts("7".repeat(148)).all {it.length<=148})
    }
    @Test fun videoUrls() {
        val id="Ab_-defgh12"
        val x=VideoLink(id,3723)
        assertEquals(x,VideoLink.parse("Моя книга https://youtu.be/$id?si=ignored&t=1h2m3s"))
        assertEquals(x,VideoLink.parse("https://m.youtube.com/watch?v=$id&start=3723"))
        assertEquals(x,VideoLink.parse(x.watch()))
        assertEquals(VideoLink(id,0),VideoLink.parse("https://www.youtube.com/live/$id"))
        assertEquals(3723,VideoLink.seconds("1:02:03"))
        assertEquals("1:02:03",videoTime(3723))
        assertNull(VideoLink.seconds("69:79"))
        assertNull(VideoLink.parse("https://youtube.com.example.org/watch?v=$id"))
        assertNull(VideoLink.parse("https://youtube.com@other.net/watch?v=$id"))
        assertNull(VideoLink.parse("javascript:alert(1)"))
        assertNull(VideoLink.parse("https://youtu.be/invalid"))
        assertNull(VideoLink.parse("https://youtu.be/$id/x"))
    }
    @Test fun archivedPdfIgnoresResourceFork() {
        val f=java.io.File.createTempFile("reader",".zip")
        try {
            ZipOutputStream(f.outputStream()).use {
                for(path in listOf("__MACOSX/._doc.pdf","book/doc.pdf")) {
                    it.putNextEntry(ZipEntry(path)); it.write(123);it.closeEntry()
                }
            }
            ZipFile(f).use {assertEquals("book/doc.pdf",BookReader.singlePdf(it)?.name)}
        } finally {f.delete()}
    }
}
