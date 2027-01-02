package com.example.neuplayer
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ListeningTest {
    @Test fun rollingWeekAndNewYear() {
        val today = LocalDate.of(2027,1,2)
        assertTrue(periodFilter(today.minusDays(6),today,"week"))
        assertFalse(periodFilter(today.minusDays(7),today,"week"))
        assertFalse(periodFilter(today.minusDays(2),today,"year"))
        assertTrue(periodFilter(today.minusDays(1),today,"month"))
    }
    @Test fun recommendationsRespectHiddenAndDiversity() {
        val songs = (1L..8L).map { Track(it,"Song$it","Same","","",1,100000) }
        val ctx = Brain.Ctx(Smart.build(songs,emptyMap()),emptyMap(),emptySet(),BrainData(blockedTracks=setOf(1L)),1234L)
        val options = WaveTuning(skip=setOf(2L),diverse=true,seed=1L)
        val picks = Brain.pick(ctx,emptyList(),setOf(3L),8,true,options)
        assertEquals(1,picks.size)
        assertTrue(picks.first().t.id > 3L)
    }
    @Test fun keepVersionsApart() {
        val a = Track(1,"Song","Artist","","",1,200000)
        val groups = duplicateGroups(listOf(a,a.copy(id=2,durationMs=201990),a.copy(id=3,title="Song (Live)"),a.copy(id=4,durationMs=204500)))
        assertEquals(listOf(1L,2L),groups.single().map { it.id })
    }
}
