package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test

class LanguagePlanTest {
    @Test fun questionFocusAndTiming() {
        val ask=RussianProsody.plan("Ты слышишь шум моря?").single()
        val line="ты сл+ышишь шум м+оря?"
        val c=ask.controls(line,Delivery())
        val mask=requireNotNull(RussianProsody.tune(line,c))
        assertEquals("сл+ышишь",line.filterIndexed { i,_ -> mask[i+1]==3L })
        assertTrue(c.rate[line.lastIndex]<.95f)
        val other=RussianProsody.plan("Ты слышишь шум *моря*?").single()
        val focus=requireNotNull(RussianProsody.tune(line,other.controls(line,Delivery())))
        assertEquals("м+оря",line.filterIndexed { i,_ -> focus[i+1]==3L })
        val wh=RussianProsody.plan("Почему ты здесь?").single()
        assertNull(RussianProsody.tune(wh.text,wh.controls(wh.text,Delivery())))
    }
    @Test fun breaksAndContinuations() {
        val p=RussianProsody.plan("""Она оставила письмо. Из дальней комнаты послышались шаги.<break time="460ms"/>Он сказал Hello!""")
        assertEquals(4,p.size)
        assertNull(p[0].breakMs)
        assertEquals(460,p[1].breakMs)
        assertTrue(p[2].continues)
        assertTrue(p[3].english)
        assertTrue(p.all { it.text.length==it.spans.size })
        assertTrue(RussianProsody.plan("они побежали через",continues=true).single().continues)
    }
    @Test fun contextChangesByOccurrence() {
        val w=WordContext(mapOf("дома" to 15,"и" to 20),mapOf("дома" to ("д+ома" to "дом+а")))
        assertEquals("д+ома и дом+а",w.apply("дома и дома",emptySet()) { rows ->
            FloatArray(rows.size){ if(rows[it].start==1L) -1f else 1f }
        })
        assertEquals("дома д+ома",w.apply("дома д+ома",setOf("дома")){error("manual")})
        assertEquals("дома",w.apply("дома",emptySet()){floatArrayOf(.03f)})
    }
    @Test fun bookTitlesAndForeignAbbreviations() {
        assertEquals("глава четвёртая.",SpeechPlan.make("Глава IV.").single().text)
        assertEquals("книга двадцать третья",SpeechPlan.make("Книга 23").single().text)
        assertEquals("том второй",SpeechPlan.make("Том II").single().text)
        assertEquals("I am here.",SpeechPlan.make("I am here.").single().text)
        val en=RussianProsody.plan("I waited for Mr. Scott. Could you hear the waves?")
        assertEquals(listOf("I waited for Mr. Scott.","Could you hear the waves?"),en.map { it.text })
        assertTrue(en.all { it.english && it.text.length==it.spans.size })
    }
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
    @Test fun englishBoundariesFollowSourceNotDecoderHiss() {
        val rate=22050
        val source=FloatArray(rate*2)
        for(i in 9000..30600)if(i !in 14500..19400)source[i]=.15f
        for(i in 7200..8650)source[i]=.002f
        for(i in 30900..32600)source[i]=.0015f
        val noisy=FloatArray(ceilHops(source.size)) { source.getOrElse(it){0f}+.003f }
        val trimmed=NarratorPacing.englishEdges(source,noisy,rate)
        assertTrue(trimmed.size in 27000..34800)
        assertEquals(0f,trimmed.first(),.000001f)
        assertEquals(0f,trimmed.last(),.000001f)
        val offset=9000-trimmed.indexOfFirst { it>.10f }
        assertArrayEquals(noisy.copyOfRange(7200,32601),
            trimmed.copyOfRange(7200-offset,32601-offset),0f)
        val short=FloatArray(2400){.01f}
        assertSame(short,NarratorPacing.englishEdges(short,short,rate))
        assertTrue(NarratorPacing.englishEdges(FloatArray(rate),noisy,rate).isNotEmpty())
    }
    private fun ceilHops(size:Int)=((size+255)/256)*256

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
