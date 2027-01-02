package com.example.neuplayer

import org.junit.Assert.*
import org.junit.Test

class MomentsTest {
    @Test fun cueAndTimecodes() {
        val cue = """FILE "sample.flac" WAVE
            TRACK 01 AUDIO
            TITLE "Intro"
            INDEX 01 00:01:15
            TRACK 02 AUDIO
            TITLE "Mix"
            INDEX 01 02:10:00"""
        assertEquals(listOf(Moment(1200,"Intro"),Moment(130000,"Mix")),parseMarkers(cue,200000))
        assertEquals(listOf(Moment(3661000,"Encore")),parseMarkers("1:01:01 — Encore\n12:82 Bad\n8:00:00 End",4000000))
    }
    @Test(expected=IllegalArgumentException::class) fun rejectMultipleFiles() {
        parseMarkers("FILE a WAVE\nFILE b WAVE",2100)
    }
}
