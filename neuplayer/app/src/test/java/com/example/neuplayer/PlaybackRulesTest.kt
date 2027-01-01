package com.example.neuplayer

import org.junit.Assert.*
import org.junit.Test

class PlaybackRulesTest {
    @Test fun elapsedTimeSurvivesPausesButDoesNotIncludeThem() {
        val c = ListenClock()
        assertFalse(c.update(0, true, 100000, false))
        assertFalse(c.update(10000, false, 100000, false))
        assertFalse(c.update(100000, true, 100000, false))
        assertFalse(c.update(119999, true, 100000, false))
        assertTrue(c.update(120000, true, 100000, false))
        assertFalse(c.update(152000, true, 100000, false))
    }

    @Test fun shortAndRepeatedTracksCountOncePerTransition() {
        val c = ListenClock()
        repeat(2) {
            c.reset()
            assertFalse(c.update(0,true,15000,false))
            assertTrue(c.update(7500,true,15000,false))
            assertFalse(c.update(15000,false,15000,false))
        }
        c.reset()
        c.update(0,true,0,true)
        assertFalse(c.update(19999,true,0,true))
        assertTrue(c.update(20000,true,0,true))
    }

    @Test fun missingCurrentSelectsNextThenPrevious() {
        assertEquals(1,restoreIndex(listOf(0,3,4),2))
        assertEquals(2,restoreIndex(listOf(0,3,4),5))
        assertEquals(0,restoreIndex(listOf(2,3),2))
    }

    @Test fun aimpAddsNewFilesWithoutReorderingOrUndoingRemovals() {
        assertEquals(listOf(5L,3L,7L),newAimpIds(listOf(5L,3L),setOf(1L,3L,5L),listOf(1L,3L,5L,7L)))
    }
}
