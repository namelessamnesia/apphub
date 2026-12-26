package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FamilyRulesTest {
    @Test fun personalProfilesWillNotMaskLegacyRoles() {
        assertEquals(17,RoleEdits.direct.toSet().size)
        for(c in "fmnFM-") assertFalse(c in RoleEdits.direct)
        val cast=Casting(true,female=12,male=11)
        assertEquals(12,cast.voice('f',15))
        assertEquals(11,cast.voice('m',15))
        assertEquals(15,cast.voice('n',15))
        for (id in 15..16) {
            val cue=RoleEdits.direct[id]
            assertEquals(id,cast.voice(cue,0))
            assertEquals(15,cast.copy(enabled=false).voice(cue,15))
            val changed=RoleEdits.set(ReadingClock(intArrayOf(10)).uri(1,1),0,cue)
            assertEquals(cue,RoleEdits.assigned(changed,0))
        }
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
