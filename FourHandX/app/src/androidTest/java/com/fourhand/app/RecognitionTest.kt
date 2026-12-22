package com.fourhand.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fourhand.app.analysis.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecognitionTest {
    @Test fun modelsReadLocalRussianAndCanBeBypassed() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val glyph = Glyphs.parse(ctx.assets.open("glyphs/ru.txt").bufferedReader().use { it.readText() })
            .getValue("ru.lower.о").traceTemplate(20)
        assertEquals("", Offline.trace(ctx,false,glyph,'о'))
        assertTrue(Offline.trace(ctx,true,glyph,'о').contains("«О»"))
        val bmp = Bitmap.createBitmap(1000,540,Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 80f; color = Color.BLACK }
        c.drawText("Мама мыла раму",45f,150f,p)
        p.typeface = Typeface.createFromAsset(ctx.assets,"fonts/marck.ttf")
        c.drawText("Мама мыла раму",45f,355f,p)
        val g = PhotoPipeline.toGray(bmp)
        val lines = listOf(Band(40f,80f,720f,169f),Band(40f,290f,700f,375f))
        val read = LineReader.run(ctx,g,lines)
        println("OCR smoke $read")
        assertTrue(read.toString(),read.first().text.contains("мама",ignoreCase=true))
        val a = Analyzer.analyze(g,Spec(Kind.TEXT))
        assertFalse(a.blocked)
        assertTrue(a.bands.isNotEmpty())
        assertEquals("",Offline.page(ctx,false,a,Kind.TEXT,""))
        val text = Offline.page(ctx,true,a,Kind.TEXT,"")
        assertTrue(text,text.contains("мама",ignoreCase=true))
    }
}
