package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test

class DialoguesTest {
    private fun roles(text:String)=Dialogue.split(text).map {it.role}.joinToString("")
    @Test fun explicitSpeakers() {
        assertEquals("fn",roles("— Сад открыт? — спросила она."))
        assertEquals("mn",roles("– Очень рад, – ответил Сергей."))
        assertEquals("nf",roles("Хранительница прошептала: «Входи»." ))
        assertEquals("mn",roles("«Где дом?» — спросил он."))
        assertEquals("fnf",roles("— Привет, — улыбнулась она. — Как твои дела?"))
        assertEquals("n",roles("Вера спросила его о поездке."))
        assertEquals("n",roles("— Кто это?"))
        assertEquals("n",roles("— Я ответа не знаю, — послышалось из темноты."))
    }
    @Test fun nearbyEvidence() {
        assertEquals("f",roles("— Я ещё не успела."))
        assertEquals("m",roles("– Я не мог уснуть."))
        assertEquals("fn",roles("— Забудь, — произнесла она."))
        assertEquals("mn",roles("— Согласен, — говорит он."))
        assertEquals("n",roles("— Она обещала."))
        assertEquals("n",roles("— Ты сказал правду?"))
        assertEquals("n",roles("Мастерская «Я вернулась»"))
        assertEquals("n",roles("— Я не знаю."))
        val ch=Chapters()
        ch.paragraph("Девушка тихо ответила:")
        ch.paragraph("— До завтра!")
        ch.paragraph("— Пока.")
        assertEquals("nfn",ch.book("Бухта","","").sections.single().roles)
    }
    @Test fun acrossPhraseBoundaries() {
        val ch=Chapters()
        ch.begin("Вечер")
        ch.paragraph("— "+"Дорога была длинной. ".repeat(23)+"— рассказала она.")
        ch.paragraph("— Устал, — сказал он.")
        val s=ch.book("Звезда","Л.","").sections.single()
        assertEquals(s.lines.size,s.roles.length)
        assertTrue(s.roles.count {it=='f'}>2)
        assertTrue(s.roles.endsWith("nmn"))
        val cast=Casting(true,4,8)
        assertEquals(4,cast.voice('f',7))
        assertEquals(8,cast.voice('m',7))
        assertEquals(7,cast.voice('n',7))
        assertEquals(7,Casting().voice('m',7))
    }
    @Test fun keepRoleChangesInTheSamePrintedParagraph() {
        val ch=Chapters()
        ch.paragraph("— Светает, — сказала она. — Пора.")
        ch.paragraph("— Да, — сказал он.")
        val s=ch.book("Берег","","").sections.single()
        assertEquals("fnfmn",s.roles)
        assertEquals("01101",s.joins)
        assertEquals(listOf(0..2,3..4),printRanges(s.lines,s.joins))
        assertEquals(5,printRanges(s.lines,"").size)
    }
    @Test fun correctionsAreReversibleAndKeepTheClock() {
        val uri=ReadingClock(intArrayOf(2,9,5)).uri(24,1)+"&r=nnf&j=010"
        val changed=RoleEdits.set(RoleEdits.set(uri,2,'n'),1,'m')
        assertEquals('m',RoleEdits.resolve('n',RoleEdits.assigned(changed,1)))
        assertEquals('n',RoleEdits.resolve('f',RoleEdits.assigned(changed,2)))
        assertEquals(16,ReadingClock.read(changed).duration)
        assertEquals(uri,RoleEdits.set(RoleEdits.set(changed,2,'-'),1,'-'))
        assertEquals('f',RoleEdits.resolve('f',null))
    }
    @Test fun preserveParagraphBreaks() {
        val ch=Chapters()
        ch.begin("День");ch.paragraph("Город проснулся.");ch.paragraph("Трамваи зазвенели.")
        val s=ch.book("День","С.","").sections.single()
        assertEquals("День.\u2029Город проснулся.\u2029Трамваи зазвенели.",s.lines.first())
    }
}
