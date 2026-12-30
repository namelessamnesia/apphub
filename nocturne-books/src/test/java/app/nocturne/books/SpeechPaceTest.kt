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
    @Test fun startupBudgetBasedOnObservedRenderTimes() {
        assertEquals(24000000L,SpeechWatermarks.familyStartUs(1f,false,2.5,30000))
        assertEquals(20000000L,SpeechWatermarks.familyStartUs(1f,false,2.5,40000))
        assertEquals(18000000L,SpeechWatermarks.familyStartUs(1f,false,2.5,45000))
        assertEquals(12000000L,SpeechWatermarks.familyStartUs(1f,false,.5,60000))
        assertEquals(SpeechWatermarks.familyStartUs(1f,true,2.5),
            SpeechWatermarks.familyStartUs(1f,true,2.5,60000))
        // Reproduce the slow initial renders from the API34 gate; check the
        // budget is derived from actual elapsed time, and that the following
        // recorded fragments would fit the available reserve.
        val arrival=longArrayOf(26400,41400,49400,53500,57050,59500,60500,61500,66700,70000)
        val audio=longArrayOf(6752,6060,4460,1672,1282,3009,1138,1443,6502,4516)
        var first=-1L
        var ready=0L
        var prior=0L
        for(i in arrival.indices) {
            val now=arrival[i]
            val work=now-prior
            if(first>=0) {
                ready-=work
                assertTrue("Recorded runway exhausted at segment "+i,ready>=0)
            }
            SpeechPace.note("slow-record","0",i,work,audio[i],now)
            ready+=audio[i]
            val pace=SpeechPace.snapshot("slow-record","0",now)
            assertEquals(now,pace.waitedMs)
            if(first<0 && ready*1000>=SpeechWatermarks.familyStartUs(1f,false,pace.ratio,pace.waitedMs))first=now
            prior=now
        }
        assertEquals(53500L,first)
        assertTrue(first<=60000L)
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
