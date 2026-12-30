package app.nocturne.books

import org.junit.Test
import org.junit.Assert.*

class SpeechPaceTest {
    @Test fun slowOnlyAfterWarmSample() {
        SpeechPace.note("testA","0",0,40000,6000,40000)
        assertNull(SpeechPace.ratio("testA","0",40000))
        SpeechPace.note("testA","0",1,16000,6000,56000)
        val slow=SpeechPace.ratio("testA","0",56000)
        assertNotNull(slow)
        assertEquals(24000000L,SpeechWatermarks.familyStartUs(1f,false,slow))
        assertTrue(SpeechWatermarks.familyStartUs(1f,true,slow)>8000000)
        assertEquals(6000000L,SpeechWatermarks.startUs(1f,false))
        SpeechPace.note("testA","0",2,1500,4000,57500)
        SpeechPace.note("testA","0",3,1500,4000,59000)
        SpeechPace.note("testA","0",4,1500,4000,60500)
        assertEquals(12000000L,SpeechWatermarks.familyStartUs(1f,false,SpeechPace.ratio("testA","0",60500)))
        assertNull(SpeechPace.ratio("testA","0",151000))
    }
    @Test fun seekAndChapterIsolation() {
        SpeechPace.note("testB","0",0,4000,5000,4000)
        SpeechPace.note("testB","0",1,6000,4000,10000)
        assertNotNull(SpeechPace.ratio("testB","0",10001))
        assertNull(SpeechPace.ratio("testB","1",10001))
        SpeechPace.note("testB","0",0,1,5000,10002)
        assertNull(SpeechPace.ratio("testB","0",10002))
        assertEquals(18000000L,SpeechWatermarks.familyStartUs(1.5f,false,.4))
    }
}
