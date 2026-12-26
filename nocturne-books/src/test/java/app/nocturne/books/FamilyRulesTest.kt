package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FamilyRulesTest {
    @Test fun aQuestionKeepsItsContourWhenQuotedOrStressed() {
        assertEquals("wh_q",SpokenRussian.type("— «Почему ты здесь?»"))
        assertEquals("tag_q",SpokenRussian.type("Уже пора, пр+авда?"))
        assertEquals("что? вот это да! тише…",SpokenRussian.clean("Что?! Вот это да!!! Тише..."))
    }

    @Test fun speechExpandsEditorialAbbreviations() {
        val phrase = SpokenRussian.parts("И т.д. И т.п. Т.е. Стр. 12.")
            .joinToString(" ")
        assertTrue(phrase.contains("и так далее"))
        assertTrue(phrase.contains("и тому подобное"))
        assertTrue(phrase.contains("то есть"))
        assertTrue(phrase.contains("страница двенадцать"))
    }

    @Test fun personalProfilesWillNotMaskLegacyRoles() {
        assertEquals(27,RoleEdits.direct.toSet().size)
        for(c in "fmnFM-") assertFalse(c in RoleEdits.direct)
        val cast=Casting(true,female=12,male=11)
        assertEquals(12,cast.voice('f',15))
        assertEquals(11,cast.voice('m',15))
        assertEquals(15,cast.voice('n',15))
        for (id in 15..26) {
            val cue=RoleEdits.direct[id]
            assertEquals(id,cast.voice(cue,0))
            assertEquals(15,cast.copy(enabled=false).voice(cue,15))
            val changed=RoleEdits.set(ReadingClock(intArrayOf(10)).uri(1,1),0,cue)
            assertEquals(cue,RoleEdits.assigned(changed,0))
        }
    }
    @Test fun pacingRespectsExistingSilenceAndMakesRoomForReplies() {
        val sample=FloatArray(22050){.1f}
        assertSame(sample,NarratorPacing.apply(sample,"Тихо.",0))
        val normal=NarratorPacing.apply(sample,"Тихо.",1)
        val question=NarratorPacing.apply(sample,"«Тихо?»",1)
        val night=NarratorPacing.apply(sample,"«Тихо?»",2)
        assertTrue(normal.size>sample.size && question.size>normal.size && night.size>question.size)
        val paused=sample+FloatArray(16000)
        assertArrayEquals(paused,NarratorPacing.apply(paused,"Как дела?",1),0f)
        val gap=sample+FloatArray(3300)+sample
        val longer=NarratorPacing.apply(gap,"Тише. Тише.",1)
        assertTrue(longer.size>gap.size+8000)
        assertEquals(sample.count { it!=0f }*2,longer.count { it!=0f })
    }

    @Test fun androidAnalyzerMatchesKnownHannSpectrum() {
        val n=16
        val signal=FloatArray(4096) { sin(2*PI*it*n/1024).toFloat() }
        val spectrum=ProfileAudio.spectrum(signal)
        assertEquals(16*513,spectrum.size)
        assertEquals(256f,spectrum[n*16+5],.0005f)
        assertEquals(128f,spectrum[(n-1)*16+5],.0005f)
        assertEquals(.001f,spectrum[10*16+5],.0001f)
        assertTrue(spectrum.all { it.isFinite() })
        val resampled=ProfileAudio.resample(wave(FloatArray(24000){.22f},24000))
        assertEquals(22050,resampled.size)
        assertEquals(.22f,resampled.last(),.0001f)
    }

    @Test fun explicitStressIsNeverReassigned() {
        val text=SpokenRussian.clean("З+амок, зам+ок и за́мок. John Smith. 2 + 2")
        assertEquals("з+амок, зам+ок и з+амок. джон смит. два два",text)
        assertFalse(SpokenRussian.words(text).contains("замок"))
        assertEquals(text,SpokenRussian.stressed(text,mapOf("замок" to "зам+ок")))
        assertEquals("джим",SpokenRussian.clean("James",mapOf("james" to "джим")))
        assertEquals("в тысяча восемьсот пятнадцатом году.",SpokenRussian.clean("В 1815 г."))
        assertEquals("город москва, страница семь",SpokenRussian.clean("г. Москва, стр. 7"))
    }

    @Test fun markupPreservesOneContourAndExactBreak() {
        val plan=SpeechPlan.make("""Он <prosody rate="90%" pitch="-5%"><emphasis level="strong">сказал</emphasis> мне</prosody>.<break time="500ms"/>Тише!""")
        assertEquals(listOf("он сказал мне.","тише!"),plan.map {it.text})
        val c=plan.first().controls("он сказ+ал мне.",Delivery(rate=1f,expression=0f))
        assertEquals(.9f,c.rate[12],.001f)
        assertEquals(.95f,c.pitch[12],.001f)
        assertEquals(1L,c.emphasis[8])
        assertEquals(0L,c.emphasis[12])
        val audio=NarratorPacing.compose(plan,22050,1,1f) { FloatArray(4000){.2f}+FloatArray(2000) }
        assertTrue(audio[3999]>0 && audio[4000+11025]>0)
        assertTrue((4000 until 4000+11025).all { audio[it]==0f })
        assertEquals(5000,SpeechPlan.make("""<break time="99s"/>А""").first().breakMs)
        assertTrue(SpeechPlan.make("Раз.\n\nДва.").first().paragraph)
        assertTrue(SpeechPlan.make("Раз.\u2029Два.").first().paragraph)
    }

    @Test fun roomToneIsQuietAndOptional() {
        val s=FloatArray(22050) { if(it<11025) .12f else 0f }
        val dry=ProfileAudio.normalize(s.copyOf())
        val wet=ProfileAudio.normalize(s.copyOf(),room=true)
        assertTrue(dry.takeLast(10000).all {it.toInt()==0})
        assertTrue(wet.takeLast(10000).any {it.toInt()!=0})
        val d=java.nio.ByteBuffer.wrap(dry).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val w=java.nio.ByteBuffer.wrap(wet).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var signal=0.0
        var diff=0.0
        for(i in 44 until dry.size step 2){
            val x=d.getShort(i).toDouble()
            signal+=x*x
            diff+=(w.getShort(i)-x).pow(2)
        }
        assertEquals(-35.0,10*log10(diff/signal),.1)
    }
}
