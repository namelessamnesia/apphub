package com.example.neuplayer

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class AudioMathTest {
    @Test fun attenuationAndPeak() {
        val tags = "REPLAYGAIN_TRACK_GAIN=-6.02 dB\u0000REPLAYGAIN_ALBUM_GAIN=+3.0 dB\u0000REPLAYGAIN_ALBUM_PEAK=1.25"
        assertEquals(0.5f,replayLevel(tags,false),0.002f)
        assertEquals(0.8f,replayLevel(tags,true),0.002f)
        assertEquals(1f,replayLevel("",true),0f)
    }
    @Test fun loopOnlyWhenValid() {
        assertNull(loopPoint(-1,5000,6000))
        assertNull(loopPoint(2000,2500,6000))
        assertEquals(2000L,loopPoint(2000,5000,5100))
    }
    @Test fun majorChord() {
        val detector = Tonality()
        repeat(16000) { n ->
            val t = n/16000.0
            detector.push((7000*sin(2*PI*261.63*t) + 5000*sin(2*PI*329.63*t) + 5000*sin(2*PI*392*t)).toInt(),16000,1)
        }
        assertEquals("C мажор",detector.key())
    }
}
