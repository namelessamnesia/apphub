package com.fourhand.app

import com.fourhand.app.analysis.*
import com.fourhand.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class PrecisionTest {
    private val glyphs = Glyphs.parse(File("src/main/assets/glyphs/ru.txt").readText())
    private fun glyph(ch: Char) = glyphs.getValue(glyphId(ch)).traceTemplate(20)
    private fun record(day: Long) = Entry("$day",LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        "game:ink:ru.lower.й","GLYPH",2,0,emptyMap(),emptyList(),"","",tracePrecision=100, traceCoverage=100)

    @Test fun allMissingStrokesAndStrokeSwapsAreReviewed() {
        val multi = glyphs.values.filter { it.strokes.size > 1 }
        assertEquals(26,multi.size)
        for (g in multi) for (difficulty in 0..2) {
            val ref = g.traceTemplate(20)
            for (k in ref.indices) {
                val actual = ref.filterIndexed { i,_ -> i!=k }
                assertEquals(g.id,"part",traceResult(ref,actual,difficulty)!!.issue)
            }
            val swapped = listOf(ref[1],ref[0])+ref.drop(2)
            val result = traceResult(ref,swapped,difficulty)!!
            assertTrue(g.id,result.order)
            assertEquals("order",result.issue)
            assertEquals("",traceResult(ref,swapped,difficulty,personal=true)!!.issue)
        }
        assertTrue(traceResult(glyph('ё'),glyph('ё').dropLast(1),1)!!.advice('ё').contains("точку"))
        assertTrue(traceResult(glyph('й'),glyph('й').dropLast(1),1)!!.advice('й').contains("дужку"))
        assertTrue(traceResult(glyph('А'),glyph('А').dropLast(1),1)!!.advice('А').contains("перекладину"))
    }

    @Test fun exactCopiesShiftedRightRetainTheirShapeInMemoryOnly() {
        var reviewed = 0
        for (g in glyphs.values) {
            val ref = g.traceTemplate(20)
            val shifted = ref.map { path -> path.map { Pt(it.x+10f,it.y) } }
            val guided = traceResult(ref,shifted,1)!!
            val mem = traceResult(ref,shifted,1,true)!!
            assertEquals(10,mem.offset)
            assertEquals(100,mem.coverage)
            assertEquals(100,mem.precision)
            assertEquals("",mem.issue)
            if (guided.issue.isNotBlank()) reviewed++
            assertTrue(unpackInk(packInk(shifted)).size == ref.size)
        }
        assertTrue(reviewed>=64)
        assertTrue(unpackInk("bad input").isEmpty())
    }

    @Test fun realDrawingsThroughShippingKotlinPipeline() {
        val model = requireNotNull(LetterNet.load(File("src/main/assets/letters.fhn").readBytes()))
        val bytes = java.util.zip.GZIPInputStream(File("src/test/resources/CoMNIST-holdout.bits.gz").inputStream()).use { it.readBytes() }
        var i = 0
        fun byte() = bytes[i++].toInt() and 255
        var count = 0; var hits = 0; var strong = 0; var right = 0
        while (i < bytes.size) {
            val label = LetterNet.ABC[byte()]
            val w = byte(); val h = byte()
            val ink = BooleanArray(w*h) { bytes[i+it/8].toInt() and (128 shr (it%8)) != 0 }
            i += (ink.size+7)/8
            val guess = model.mask(w,h,ink)
            count++
            if (guess?.letter == label) hits++
            if (guess?.confident == true) {
                strong++
                if (guess.letter == label) right++
            }
        }
        println("CoMNIST holdout total=$count hits=$hits strong=$strong correct=$right")
        assertEquals(2379,count)
        assertTrue(hits > .90*count)
        assertTrue(strong > .75*count)
        assertTrue(right > .94*strong)
    }

    @Test fun inferenceAndBrokenAssetAreIndependentOfGeometry() {
        val bytes = File("src/main/assets/letters.fhn").readBytes()
        val net = requireNotNull(LetterNet.load(bytes))
        val matches = glyphs.values.count { net.read(it.traceTemplate(20))?.letter == it.id.last().uppercaseChar() }
        assertTrue("matches: $matches",matches>=58)
        bytes[20] = (bytes[20]+1).toByte()
        assertNull(LetterNet.load(bytes))
        assertNull(LetterNet.load(byteArrayOf()))
        assertNull(net.mask(100,100,BooleanArray(10000)))
        assertEquals(100,traceResult(glyph('й'),glyph('й'),1)!!.coverage)
    }

    @Test fun unreliablePhotoCannotChangeThePlan() {
        val photo = record(10).copy(mode=1,scores=mapOf("HEIGHT" to 90))
        val bad = record(11).copy(mode=1,scores=mapOf("HEIGHT" to 12),confidence=mapOf("HEIGHT" to 49))
        val s = Snapshot(entries=listOf(photo,photo,bad))
        assertEquals(90,latestScores(s)["HEIGHT"])
        assertEquals(recommend(s,12),recommend(s.copy(entries=listOf(photo,photo)),12))
        val ok = s.copy(entries=listOf(bad.copy(confidence=mapOf("HEIGHT" to 50))))
        assertEquals(12,latestScores(ok)["HEIGHT"])
    }

    @Test fun backupAndSpacingRequireIndependentRecall() {
        val fail = record(5).copy(issue="part",path=packInk(glyph('й')),detail="дужка",paper=1)
        val hint = record(6)
        val good = record(7).copy(memory=true)
        val s = Snapshot(profile=Profile(neural=false,personal=true,planStart=4,planDays=90),
            entries=listOf(fail,hint))
        assertEquals('й',reviews(s,6).single().letter)
        val win = s.copy(entries=s.entries+good+good)
        assertTrue(reviews(win,9).isEmpty())
        assertEquals(1,reviews(win,10).single().wins)
        val second = win.copy(entries=win.entries+good.copy(ts=record(10).ts))
        assertTrue(reviews(second,16).isEmpty())
        assertEquals(2,reviews(second,17).single().wins)
        val store = ProgressStore(File("unused"))
        assertEquals(second,store.parse(store.toJson(second),true))
        assertTrue(reviews(s.copy(profile=Profile(repeatWeak=false)),10).isEmpty())
        assertEquals(33,(1..33).map { planLetter(it) }.toSet().size)
        for (ch in LetterNet.ABC) {
            assertTrue(letterTask(ch).words.contains(ch))
            assertTrue(letterTask(ch).challenge.contains(ch))
        }
    }

    @Test fun ctcCollapsesRepeatsAndPreservesBlanksAndUncertainty() {
        val a = floatArrayOf(.01f,.99f,0f)
        val blank = floatArrayOf(.95f,.05f,0f)
        val unknown = floatArrayOf(.29f,.35f,.36f)
        assertEquals("аа·",decode(arrayOf(a,a,blank,a,unknown,blank),listOf("","а","б")).text)
        assertTrue(compareText("Снег идёт в городе","Снег в городе").contains("3 из 4"))
    }

    @Test fun motionPressureRequiresMeasurements() {
        val e = (0..18).map { PenEvent(Pt(1f,if(it%2 == 0) 0f else 3f),it*30L,it/20f) }
        assertTrue(motionAdvice(listOf(e),1).contains("Нажим стилуса"))
        assertFalse(motionAdvice(listOf(e.map { it.copy(pressure=.5f) }),1).contains("Нажим стилуса"))
    }
}
