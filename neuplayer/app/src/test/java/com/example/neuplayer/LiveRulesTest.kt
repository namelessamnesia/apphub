package com.example.neuplayer

import org.junit.Assert.*
import org.junit.Test

class LiveRulesTest {
    private val songs = (1L..4L).map {
        TrackInfo(Track(it,"Song","Artist$it","","",1,if (it == 2L) 80000L else 30000L),
            emptyList(),2000,"","","",false,0)
    }
    private val lists = listOf(Playlist(10,"A",listOf(1,2,3)),Playlist(20,"B",listOf(2,4)))
    private fun ids(f: SmartFilter) = f.select(songs,lists,emptySet(),emptyMap(),0,1).map { it.t.id }
    @Test fun listOperationsAndMissingSource() {
        val f = SmartFilter(a=10,b=20,sort="artist")
        assertEquals(listOf(1L,3L),ids(f))
        assertEquals(listOf(2L),ids(f.copy(op="both")))
        assertEquals(listOf(1L,2L,3L,4L),ids(f.copy(op="union")))
        assertTrue(ids(f.copy(a=99)).isEmpty())
    }
    @Test fun portableFiltersAndTimeBudget() {
        val f = SmartFilter(minutes=1,exclude="Artist4",sort="artist",years=setOf(2000))
        assertEquals(f,f.json("Mix").rule())
        assertEquals(listOf(1L,3L),ids(f))
    }
}
