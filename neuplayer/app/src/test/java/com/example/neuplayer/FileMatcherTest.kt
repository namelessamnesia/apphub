package com.example.neuplayer

import org.junit.Assert.*
import org.junit.Test

class FileMatcherTest {
    @Test fun movedFilesAndAmbiguity() {
        val a = Track(101,"Title","Artist","","",1,200000,"sd|rock/song.flac")
        val b = a.copy(id=42,pathKey="sd|pop/song.mp3")
        val matcher = FileMatcher(listOf(a,b))
        assertEquals(a,matcher.candidates("old|rock/song.flac","Artist","Title",201000).single())
        assertNull(matcher.candidates("old|song","Artist","Title",201000).singleOrNull())
        assertTrue(matcher.candidates("old|song","Artist","Title",150000).isEmpty())
    }
}
