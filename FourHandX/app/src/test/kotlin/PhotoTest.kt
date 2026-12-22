package com.fourhand.app

import com.fourhand.app.analysis.*
import org.junit.Assert.*
import org.junit.Test

class PhotoTest {
    private fun sheet(value: Float) = Gray(820, 600, FloatArray(820 * 600) { value })

    @Test fun blankOrDarkPagesAreNotScored() {
        for (brightness in listOf(0f, 118f, 255f)) {
            val result = Analyzer.analyze(sheet(brightness), Spec(Kind.TEXT))
            assertTrue(result.blocked)
            assertTrue(result.metrics.none { it.score != null })
        }
    }

    @Test fun parallelStrokesScoreAboveAlternatingAngles() {
        fun score(fan: Boolean): Int {
            val gray = sheet(245f)
            repeat(9) { i ->
                for (y in 185..410) {
                    val offset = if (fan) (y - 298) / (if (i % 2 == 0) 6 else -6) else 0
                    for (x in -3..3) gray.d[gray.w*y + 90 + 80*i + x + offset] = 24f
                }
            }
            val result = Analyzer.analyze(gray, Spec(Kind.LINES_PARALLEL))
            assertFalse(result.blocked)
            return requireNotNull(result.metrics.first { it.metric == Metric.PARALLEL }.score)
        }
        assertTrue(score(false) > score(true))
    }

    @Test fun degeneratePageCannotBeRectified() {
        assertNull(Imaging.warp(sheet(220f), Array(4) { Pt(20f,20f) }))
    }
}
