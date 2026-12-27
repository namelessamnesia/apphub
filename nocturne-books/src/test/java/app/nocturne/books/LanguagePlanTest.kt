package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test

class LanguagePlanTest {
    @Test fun keepsEnglish() {
        val p=SpeechPlan.make("""Он ответил: Don't go, Alice!<break time="500ms"/>Я здесь.""")
        assertEquals(listOf(false,true,false),p.map { it.english })
        assertEquals("Don't go, Alice!",p[1].text)
        assertEquals(500,p[1].breakMs)
        assertEquals("я здесь.",p.last().text)
        assertEquals("I can't go.",SpeechPlan.make("I can’t go.").single().text)
        assertEquals("джим здесь",SpeechPlan.make("James здесь",mapOf("james" to "джим")).single().text)
        assertTrue(SpeechPlan.make("This is <emphasis>important</emphasis>!").single().english)
    }
    @Test fun initialPronoun() {
        val line=SpeechPlan.make("Я открыл книгу. Я здесь. Яблоко.").single()
        val marked=ReadingContext.apply(line.text)
        assertEquals("+я открыл книгу. +я здесь. яблоко.",marked)
        assertEquals(.7f,line.controls(marked,Delivery()).rate[2],.001f)
        assertEquals("ты и я",ReadingContext.apply("ты и я"))
    }
    @Test fun distinctContexts() {
        assertEquals("из г+орода видны другие город+а",ReadingContext.apply("из города видны другие города"))
        assertEquals("на берегу рек+и слышен шум вод+ы",ReadingContext.apply("на берегу реки слышен шум воды"))
        assertEquals("пл+ачу от смеха и плач+у за чай",ReadingContext.apply("плачу от смеха и плачу за чай"))
        assertEquals("старинный зам+ок",ReadingContext.apply("старинный зам+ок"))
        assertEquals("дверной замок",ReadingContext.apply("дверной замок",setOf("замок")))
    }
    @Test fun grammaticalEndings() {
        assertEquals("в две тысячи двадцать третьем году.",SpokenRussian.clean("В 2023 году."))
        assertEquals("с две тысячи четвёртого года",SpokenRussian.clean("С 2004 года"))
        assertEquals("один процент, два процента, одиннадцать процентов",SpokenRussian.clean("1%, 2%, 11%"))
        assertEquals("двадцать один километр",SpokenRussian.clean("21 км"))
    }
    @Test fun keepQuietConsonantsAndHeadroom() {
        val x=FloatArray(24000) { if(it in 6000..13000) .06f else 0f }
        x[13800]=.001f
        val y=NarratorPacing.edges(x,24000)
        assertTrue(y.size<19000)
        assertEquals(7001,y.count { it>.01f })
        assertTrue(y.any { it==.001f })
        assertTrue(NarratorPacing.matchLevel(y).maxOrNull()!!>.08f)
        val loud=FloatArray(24000) { .2f }.apply { this[12000]=1.3f }
        assertTrue(NarratorPacing.matchLevel(loud).maxOrNull()!!<.92f)
    }
    @Test fun rateConversion() {
        val signal=FloatArray(44100) { .2f }
        val out=ProfileAudio.atRate(signal,44100,22050)
        assertEquals(22050,out.size)
        assertTrue(out.all { kotlin.math.abs(it-.2f)<.0001f })
    }
}
