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
        assertEquals("fn",roles("— Я первая, — представилась она."))
        assertEquals("mn",roles("— Куда? — полюбопытствовал он."))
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
    @Test fun keepDistinctActorsAndPreserveOverrides() {
        val ch=Chapters()
        ch.paragraph("— Стой, — сказала Эмбер. — Послушай.")
        ch.paragraph("— Да, — ответила Элиза.")
        ch.paragraph("— Ветер, — шепчет Эмбер.")
        val b=ch.book("Диалог","","").sections.single()
        assertEquals(listOf("Эмбер","","Эмбер","Элиза","","Эмбер",""),b.people)
        val original=ReadingClock(IntArray(b.lines.size){4}).uri(2,3)+"&r="+b.roles+"&j="+b.joins+RoleEdits.names(b.people)
        val local=RoleEdits.set(original,2,'n')
        val uri=RoleEdits.setActor(local,"Эмбер",'b')
        assertEquals("Эмбер",RoleEdits.person(uri,5))
        assertEquals('b',RoleEdits.effective(uri,0,'f'))
        assertEquals('n',RoleEdits.effective(uri,2,'f'))
        assertEquals('f',RoleEdits.effective(uri,3,'f'))
        assertEquals('b',RoleEdits.effective(uri,5,'f'))
        assertEquals(local,RoleEdits.setActor(uri,"Эмбер",'-'))
        assertEquals(28,ReadingClock.read(uri).duration)
    }
    @Test fun recastPreservesOldPositions() {
        val uri=ReadingClock(intArrayOf(2,5,3)).uri(9,2)+"&r=nnn&j=010&o=--m"
        val lines=listOf("— Вперёд!","— рявкнул Борис.","— Согласна.")
        val new=Recast.chapter(uri,lines)
        assertTrue(new.contains("&r=mnn"))
        assertEquals("Борис",RoleEdits.person(new,0))
        assertEquals('m',RoleEdits.assigned(new,2))
        assertEquals(10,ReadingClock.read(new).duration)
        assertEquals(new,Recast.chapter(new,lines))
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
                for(path in listOf("__MACOSX/._doc.pdf","book/doc.pdf","book/Глава.TXT","novel.epub","cover.jpg","nested.zip")) {
                    it.putNextEntry(ZipEntry(path)); it.write(123);it.closeEntry()
                }
            }
            ZipFile(f).use {assertEquals(listOf("book/doc.pdf","book/Глава.TXT","novel.epub"),BookReader.booksIn(it))}
        } finally {f.delete()}
    }
}
