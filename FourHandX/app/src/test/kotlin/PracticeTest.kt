package com.fourhand.app

import com.fourhand.app.analysis.*
import com.fourhand.app.data.*
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class PracticeTest {
    @Test fun everyRoundFitsAndHasAConcreteGoal() {
        assertEquals(12, drills.distinctBy { it.id }.size)
        for (d in drills) for (minutes in durations) for (difficulty in 0..2) {
            val steps = d.rounds(minutes, difficulty)
            assertEquals(4, steps.size)
            assertEquals(minutes*60, steps.sumOf { it.seconds })
            assertTrue(steps.all { it.seconds > 0 && it.instruction.isNotBlank() })
            assertTrue(d.check.endsWith("?") && d.fix.isNotEmpty())
        }
    }

    private fun score(day: Long, rating: Int) = Entry("$day",
        LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        "game:coach:space", "TEXT", 0, 100, emptyMap(), listOf(rating), "", "")

    @Test fun spacingDependsOnIndependentDaysAndRespectsPreference() {
        val s = Snapshot(entries = listOf(score(10,2), score(10,2)))
        assertNotEquals("space", recommend(s,12).drill.id)
        assertEquals("space", recommend(s,13).drill.id)
        val two = s.copy(entries = s.entries + score(13,2))
        assertNotEquals("space", recommend(two,19).drill.id)
        assertEquals("space", recommend(two,20).drill.id)
        val hard = s.copy(entries = listOf(score(14,0)))
        assertEquals("space", recommend(hard,15).drill.id)
        assertNotEquals("space", recommend(hard.copy(profile = Profile(repeatWeak = false)),15).drill.id)
    }

    @Test fun photoFocusIsOptionalAndConcrete() {
        val photo = score(30,1).copy(mode = 1, lessonId = "s0-01", scores = mapOf("CLOSURE" to 38))
        assertEquals("oval", recommend(Snapshot(entries = listOf(photo)),31).drill.id)
        assertEquals("height", recommend(Snapshot(profile = Profile(repeatWeak = false), entries = listOf(photo)),31).drill.id)
    }

    @Test fun allGlyphsFitAndPerfectTracesMatch() {
        val glyphs = Glyphs.parse(File("src/main/assets/glyphs/ru.txt").readText())
        assertEquals(66, glyphs.size)
        for (glyph in glyphs.values) for (angle in listOf(0,10,20,30)) {
            val lines = glyph.traceTemplate(angle)
            assertTrue(lines.flatten().all { it.x in 0f..180f && it.y in 0f..180f })
            val match = traceResult(lines, lines, 2)!!
            assertEquals(100, match.precision)
            assertEquals(100, match.coverage)
            assertNull(match.backwards)
        }
    }

    @Test fun incompleteReversedAndStrayInkAreDifferent() {
        val ref = listOf(listOf(Pt(0f,0f), Pt(120f,0f)))
        assertNull(traceResult(ref, emptyList(),1))
        assertEquals(1, traceResult(ref, listOf(ref.first().reversed()), 1)!!.backwards)
        assertTrue(traceResult(ref, listOf(listOf(Pt(0f,0f))),1)!!.coverage < 15)
        val stray = traceResult(ref, ref + listOf(listOf(Pt(0f,80f),Pt(120f,80f))), 1)!!
        assertEquals(100, stray.coverage)
        assertTrue(stray.precision in 45..55)
    }

    @Test fun oldAndNewProgress() {
        val store = ProgressStore(File("unused"))
        val s = Snapshot(workout = Workout("space", 5, 2, 2, 35, 150),
            tasksDone = setOf("s3-01:GLYPH"), customText = "Мой текст",
            entries = listOf(score(21, 1).copy(traceCoverage = 85, tracePrecision = 74), score(22, 2).copy(readableWords = 15)))
        assertEquals(s, store.parse(store.toJson(s), true))
        assertNull(store.parse("""{"profile":{"theme":3}}""",true).workout)
        assertNull(store.parse("""{"profile":{},"workout":{"topic":"bad"}}""",true).workout)
        assertTrue(runCatching { store.parse("""{"entries":"wrong"}""",true) }.isFailure)
    }
}
