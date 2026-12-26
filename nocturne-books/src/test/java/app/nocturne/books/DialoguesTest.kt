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
    @Test fun preserveParagraphBreaks() {
        val ch=Chapters()
        ch.begin("День");ch.paragraph("Город проснулся.");ch.paragraph("Трамваи зазвенели.")
        val s=ch.book("День","С.","").sections.single()
        assertEquals("День.\u2029Город проснулся.\u2029Трамваи зазвенели.",s.lines.first())
    }
}
