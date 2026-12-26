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
        assertEquals(23,RoleEdits.direct.toSet().size)
        for(c in "fmnFM-") assertFalse(c in RoleEdits.direct)
        val cast=Casting(true,female=12,male=11)
        assertEquals(12,cast.voice('f',15))
        assertEquals(11,cast.voice('m',15))
        assertEquals(15,cast.voice('n',15))
        for (id in 15..22) {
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
}
