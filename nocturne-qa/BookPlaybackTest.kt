package app.nocturne.books

import android.Manifest
import app.nocturne.ambience.Ambience
import app.nocturne.ambience.BackgroundPack
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import android.net.Uri
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.nocturne.MainActivity
import app.nocturne.data.*
import app.nocturne.playback.PlaybackManager
import app.nocturne.playback.PlayerHolder
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookPlaybackTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun expectText(value:String) {
        compose.waitUntil(timeoutMillis=12000) {
            compose.onAllNodesWithText(value,substring=true,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()
        }
    }
    @get:Rule val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val device = UiDevice.getInstance(inst)

    private fun shot(name: String) {
        compose.waitForIdle()
        SystemClock.sleep(450)
        val image = inst.uiAutomation.takeScreenshot()
        val dir = File(ctx.getExternalFilesDir(null),"qa").apply {mkdirs()}
        File(dir,"$name.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
    private fun click(label: String, desc: Boolean=false) {
        // Android accessibility does not advance Compose's test animation clock.
        // Synchronize around every remote tap, including navigation transitions.
        compose.waitForIdle()
        val selector=if(desc) By.desc(label) else By.text(label)
        var obj=device.wait(Until.findObject(selector),3000)
        if(obj==null && label in listOf("На ночь","Рассказ","София","Семья","Silero 5.6")) {
            if(label=="Семья" || label=="Silero 5.6") {
                val tab=device.findObject(By.text("Supertonic 3"))?.visibleBounds
                if(tab!=null)device.swipe(device.displayWidth*3/4,tab.centerY(),device.displayWidth/4,tab.centerY(),18)
            } else {
                val list=device.findObjects(By.scrollable(true)).maxByOrNull { it.visibleBounds.height() }
                list?.scroll(androidx.test.uiautomator.Direction.DOWN,.55f)
            }
            obj=device.wait(Until.findObject(selector),4000)
        }
        if(obj==null && !desc) {
            // A dynamically added Compose button may not be in UiDevice's cached tree.
            // Read a current snapshot. Only tap the exact visible text.
            val ui=inst.uiAutomation
            runCatching { ui.waitForIdle(250,4000) }
            val node=ui.rootInActiveWindow?.findAccessibilityNodeInfosByText(label)
                ?.firstOrNull { it.isVisibleToUser && it.text?.toString()==label }
            if(node!=null) {
                val bounds=android.graphics.Rect()
                node.getBoundsInScreen(bounds)
                if(!bounds.isEmpty) {
                    device.click(bounds.centerX(),bounds.centerY())
                    SystemClock.sleep(500)
                    return
                }
            }
            obj=device.wait(Until.findObject(selector),5000)
        }
        if(obj==null) shot("missing-control")
        checkNotNull(obj) {"Cannot find $label"}.click()
        compose.waitForIdle()
        SystemClock.sleep(300)
    }

    private fun playing(wait: Long=55000): Boolean {
        val deadline=SystemClock.elapsedRealtime()+wait
        val ok=AtomicBoolean()
        while(SystemClock.elapsedRealtime()<deadline) {
            inst.runOnMainSync { ok.set(AppState.playing && (PlayerHolder.exo?.isPlaying == true)) }
            if(ok.get())return true
            SystemClock.sleep(250)
        }
        return false
    }

    private fun epubFixture():Book {
        val input=File(ctx.cacheDir,"Переход.epub")
        java.util.zip.ZipOutputStream(input.outputStream()).use { zip ->
            fun add(name:String,body:String) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
            add("mimetype","application/epub+zip")
            add("META-INF/container.xml","""<container><rootfiles><rootfile full-path="OPS/content.opf"/></rootfiles></container>""")
            add("OPS/content.opf","""<package><manifest>
                <item id="a" href="a.xhtml" media-type="application/xhtml+xml"/>
                <item id="b" href="b.xhtml" media-type="application/xhtml+xml"/>
                </manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            add("OPS/a.xhtml","<h1>Первая</h1><p>Она взяла книгу и положила её на стол. За окном шумело море.</p>"+
                "<p>Дождь уже закончился. С дальнего берега реки послышался чей-то тихий и удивительно знакомый голос.</p>")
            add("OPS/b.xhtml","<h1>Вторая</h1><p>Он прочитал ещё несколько страниц и только тогда заметил, что за окном светает.</p>")
        }
        return runBlocking { BookImport.load(ctx,Uri.fromFile(input),16) }
    }

    // No seek, play or navigation events between the two boundaries.
    private fun continuous(book:Book,wait:Long) {
        check(book.chapters.size==2 && ReadingClock.read(book.chapters[0].uri).lengths.size>1)
        val until=SystemClock.elapsedRealtime()+wait
        val seen=mutableSetOf<Pair<Int,Int>>()
        val advanced=AtomicBoolean(false)
        while(SystemClock.elapsedRealtime()<until && !advanced.get()) {
            inst.runOnMainSync {
                val p=PlayerHolder.exo ?: return@runOnMainSync
                if(!p.isPlaying || p.currentMediaItem?.mediaId?.substringBefore(':')!=book.id.toString()) return@runOnMainSync
                seen.add(p.currentMediaItemIndex to p.currentPeriodIndex)
                if(p.currentMediaItemIndex==1 && p.currentPosition>=350)advanced.set(true)
            }
            SystemClock.sleep(120)
        }
        assertTrue("${book.format} did not reach the next phrase or chapter: $seen",
            advanced.get() && seen.count { it.first==0 }>=2)
        android.util.Log.i("BookTest","Continuous ${book.format} playback passed: $seen")
    }

    private fun loadFixture():Book {
        ctx.getSharedPreferences("yt-shelf",0).edit().clear().apply()
        ctx.getSharedPreferences("yandex-shelf",0).edit().clear().apply()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("seen",true).putBoolean("ink-tip",true).apply()
        // Fixture preferences are isolated to the CI emulator.
        ctx.getSharedPreferences("speech-terms",0).edit().putBoolean("speech-14",true).apply()
        val demo=File(ctx.cacheDir,"Лунный сад.fb2")
        demo.writeText("""<?xml version="1.0" encoding="UTF-8"?>
        <FictionBook><description><title-info><book-title>Лунный сад</book-title>
        <author><first-name>Лидия</first-name><last-name>Ланская</last-name></author>
        </title-info></description><body><section><title><p>Звёздная карта</p></title>
        <p>У старой пристани, там, где заканчивается город, стоял дом с синими ставнями.</p>
        <p>Вечером я пришёл за ключом. В окне уже горел свет, а в раскрытой двери меня ждала хозяйка.</p>
        <p>Она раскрыла карту и провела пальцем от реки до самого края бумаги.</p>
        <p>— Видишь эту точку? — спросила Елена. — Именно здесь в июле зацветают ночные сады.</p>
        <p>— Как красиво! — ответил я.</p>
        <p>Я был уверен, что знаю город наизусть. Но этой улицы никогда не видел.</p></section>
        <section><title><p>Фонари</p></title><p>К полуночи мы подошли к саду и увидели первые огни. Я зажёг фонарь и тихо открыл дверь.</p></section></body></FictionBook>""")
        val archive=File(ctx.cacheDir,"Полка.ZIP")
        java.util.zip.ZipOutputStream(archive.outputStream()).use { z ->
            for(path in listOf("Книги/Лунный сад.fb2","Заметка.txt")) {
                z.putNextEntry(java.util.zip.ZipEntry(path))
                z.write(if(path.endsWith(".txt")) "Вечером мы вышли на берег реки.".toByteArray() else demo.readBytes())
                z.closeEntry()
            }
        }
        val book=runBlocking { BookImport.load(ctx,Uri.fromFile(archive),0) { names ->
            assertEquals(2,names.size)
            names.single { it.endsWith(".fb2") }
        } }
        java.util.zip.ZipOutputStream(archive.outputStream()).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("Вечер/Берег.TXT"))
            z.write("Вечером мы вышли на берег реки. Волны тихо шумели у причала.".toByteArray())
            z.closeEntry()
        }
        val solo=runBlocking { BookImport.load(ctx,Uri.fromFile(archive),11) }
        assertEquals("TXT",solo.format)
        assertTrue(SpeechFiles.read(ctx.filesDir,solo.id,0).first().contains("Вечером"))
        archive.delete()
        demo.delete()
        assertEquals(2,book.chapters.size)
        val extra=SampleData.books().take(5)
        LibraryStore.saveBooks(ctx,listOf(book)+extra)
        ctx.getSharedPreferences("yt-shelf",0).edit().clear().apply()
        ctx.getSharedPreferences("yandex-shelf",0).edit().clear().apply()
        ctx.getSharedPreferences("nocturne",0).edit().putLong("current",book.id).apply()
        return book
    }


    // Regression: choose the actual family narrator and play text from a cold process.
    // Do not pre-render a sample or prime the cache first.
    private fun openColdVoicePicker() {
        compose.waitUntil(timeoutMillis=15000) {
            compose.onAllNodesWithContentDescription("Голос").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Голос").performClick()
        compose.waitForIdle()
    }

    @Test fun coldChonishvili() = coldFamilyRead(true)
    @Test fun coldChonishviliOld() = coldFamilyRead(false)
    @Test fun releaseFamilyRead() = coldFamilyRead(true, InstrumentationRegistry.getArguments().getString("voice")?.toIntOrNull() ?: 15)
    private fun coldFamilyRead(ed:Boolean, familyId:Int=15) {
        require(familyId in 15..20)
        val pace=InstrumentationRegistry.getArguments().getString("pace")?.toIntOrNull() ?: 20
        val b=loadFixture()
        val prefs=ctx.getSharedPreferences("nocturne",0)
        // Stock family mode, no role overrides or accelerated tempo.
        prefs.edit().putInt("readerRate20",pace).putBoolean("roles",false).putBoolean("ed.enabled.1",ed)
            .putBoolean("ed.distinct.v1",false).commit()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            // The previous exact-APK test already verified the picker UI. Use the
            // same production voice-selection API here, avoiding accessibility lookup
            // flakiness while keeping a real cold app/player path.
            a.onActivity {
                PlaybackManager.changeVoice(b.id,familyId,false)
                assertEquals(familyId,AppState.book(b.id)!!.voice)
                android.util.Log.i("FamilyTrace","selected "+familyId+" ED="+EdVoices.enabled(ctx)+" matches="+
                    (FamilyProfiles.pack?.let { EdVoices.matches(ctx,it,familyId-15) }==true))
            }
            val before=EdVoices.calls
            val start=SystemClock.elapsedRealtime()
            a.onActivity { PlaybackManager.open(b.id,0) }
            var last=0L
            val heard=mutableSetOf<Int>()
            var first=-1L
            var stallSince=-1L
            var maxStall=0L
            var nextChapter=false
            var failure:String?=null
            while(SystemClock.elapsedRealtime()-start<300000 && !nextChapter && failure==null) {
                val elapsed=SystemClock.elapsedRealtime()-start
                a.onActivity {
                    val p=PlayerHolder.exo
                    val uri=p?.currentMediaItem?.localConfiguration?.uri
                    val playing=p?.isPlaying==true
                    if(p!=null && playing && uri?.getQueryParameter("v")==familyId.toString() && p.currentMediaItem?.mediaId?.substringBefore(':')==b.id.toString()){
                        if(first<0)first=elapsed
                        heard.add(p.currentPeriodIndex)
                        if(p.currentMediaItemIndex>=1 && p.currentPosition>=350)nextChapter=true
                        if(stallSince>=0) { maxStall=maxOf(maxStall,elapsed-stallSince);stallSince=-1 }
                    } else if(first>=0 && p!=null && p.playWhenReady && p.playbackState==androidx.media3.common.Player.STATE_BUFFERING) {
                        if(stallSince<0)stallSince=elapsed
                        maxStall=maxOf(maxStall,elapsed-stallSince)
                    }
                    failure=p?.playerError?.errorCodeName
                    if(elapsed-last>=10000 || failure!=null) {
                        android.util.Log.i("FamilyTrace","elapsed="+elapsed+" state="+p?.playbackState+
                            " ready="+p?.playWhenReady+" playing="+playing+" voice="+uri?.getQueryParameter("v")+
                            " busy="+AppState.speechBusy+" period="+p?.currentPeriodIndex+" buffered="+
                            p?.totalBufferedDuration+" calls="+(EdVoices.calls-before)+" error="+failure)
                        last=elapsed
                    }
                }
                SystemClock.sleep(200)
            }
            android.util.Log.i("FamilyTrace","end first="+first+" maxStall="+maxStall+" periods="+heard+" nextChapter="+nextChapter+" calls="+(EdVoices.calls-before)+" error="+failure)
            assertTrue("Cold Chonishvili failed: first=$first periods=$heard error=$failure",first>=0 && heard.size>=3 && nextChapter)
            assertTrue("Unexpected ED path",if(ed) EdVoices.calls>before else EdVoices.calls==before)
            if(ed) {
                assertTrue("Waiting for first audio: $first ms",first in 0L..60000L)
                assertTrue("Audible gap after start: $maxStall ms",maxStall<=2000)
            }
            a.onActivity { PlaybackManager.pause() }
        }
    }



    // An interrupted initial load can leave the same selected playlist in
    // IDLE with playWhenReady=true and no error. Simulate that exact state
    // inside the engine (not a user/session STOP command).
    @Test fun releaseIdleRecovery() {
        val b=loadFixture()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("roles",false)
            .putBoolean("ed.enabled.1",true).putBoolean("ed.distinct.v1",false)
            .putInt("readerRate20",20).commit()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            val before=EdVoices.calls
            a.onActivity {
                PlaybackManager.changeVoice(b.id,15,false)
                PlaybackManager.open(b.id,0)
            }
            val deadline=SystemClock.elapsedRealtime()+10000
            var injected=false
            while(!injected && SystemClock.elapsedRealtime()<deadline) {
                a.onActivity {
                    val p=PlayerHolder.exo
                    if(p!=null && p.playWhenReady && p.playbackState==androidx.media3.common.Player.STATE_BUFFERING &&
                        p.currentMediaItem?.mediaId?.substringBefore(':')==b.id.toString()) {
                        p.stop()
                        assertEquals(androidx.media3.common.Player.STATE_IDLE,p.playbackState)
                        assertTrue(p.playWhenReady)
                        injected=true
                        android.util.Log.i("FamilyTrace","injected initial idle")
                    }
                }
                if(!injected)SystemClock.sleep(100)
            }
            assertTrue("Initial buffer never began",injected)
            val start=SystemClock.elapsedRealtime()
            assertTrue("Same narrator did not resume from idle",playing(60000))
            a.onActivity {
                assertEquals("15",PlayerHolder.exo?.currentMediaItem?.localConfiguration?.uri?.getQueryParameter("v"))
                assertTrue(EdVoices.calls>before)
                android.util.Log.i("FamilyTrace","idle recovery ms="+(SystemClock.elapsedRealtime()-start))
                PlaybackManager.pause()
            }
            SystemClock.sleep(2500)
            a.onActivity { assertFalse(PlayerHolder.exo?.playWhenReady==true) }
        }
    }

    @Test fun coldFamilyShortBook() {
        loadFixture()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("roles",false)
            .putBoolean("ed.enabled.1",true).commit()
        val input=File(ctx.cacheDir,"Короткая проверка.txt").apply {writeText("Мой ёж спит.")}
        val book=runBlocking { BookImport.load(ctx,Uri.fromFile(input),15) }
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            val before=EdVoices.calls
            val start=SystemClock.elapsedRealtime()
            a.onActivity {
                AppState.books.add(book)
                PlaybackManager.open(book.id,0)
            }
            assertTrue("Short family book stuck below prebuffer threshold",playing(90000))
            a.onActivity {
                assertEquals("15",PlayerHolder.exo?.currentMediaItem?.localConfiguration?.uri?.getQueryParameter("v"))
                assertTrue(EdVoices.calls>before)
                android.util.Log.i("FamilyTrace","short book first ms="+(SystemClock.elapsedRealtime()-start))
                PlaybackManager.pause()
            }
        }
    }

    @Test fun coldChonishviliPreview() = coldFamilyPreview(true)
    @Test fun coldChonishviliOldPreview() = coldFamilyPreview(false)
    @Test fun releaseFamilyPreview() = coldFamilyPreview(true, InstrumentationRegistry.getArguments().getString("voice")?.toIntOrNull() ?: 15)
    private fun coldFamilyPreview(ed:Boolean, familyId:Int=15) {
        require(familyId in 15..20)
        loadFixture()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("roles",false).putBoolean("ed.enabled.1",ed)
            .putBoolean("ed.distinct.v1",false).commit()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            // Family names become available after MainActivity loads embedded profiles.
            val voice=Voices.get(familyId)
            assertEquals(familyId,voice.id)
            val voiceName=voice.name
            compose.onNodeWithText("Читать").performClick()
            expectText("Аа")
            openColdVoicePicker()
            compose.onNodeWithText("Семья").performScrollTo().performClick()
            compose.onNodeWithText(voiceName).performScrollTo().performClick()
            val am=requireNotNull(ctx.getSystemService(android.media.AudioManager::class.java))
            val before=EdVoices.calls
            val start=SystemClock.elapsedRealtime()
            compose.onNodeWithContentDescription("Образец · "+voiceName).performScrollTo().performClick()
            var started=false
            var last=0L
            while(SystemClock.elapsedRealtime()-start<300000 && !started) {
                val elapsed=SystemClock.elapsedRealtime()-start
                started=am.isMusicActive && (if(ed) EdVoices.calls>before else EdVoices.calls==before)
                if(elapsed-last>=10000) {
                    android.util.Log.i("FamilyTrace","preview elapsed="+elapsed+" active="+am.isMusicActive+
                        " calls="+(EdVoices.calls-before))
                    last=elapsed
                }
                SystemClock.sleep(200)
            }
            android.util.Log.i("FamilyTrace","preview end ms="+(SystemClock.elapsedRealtime()-start)+
                " started="+started+" calls="+(EdVoices.calls-before))
            assertTrue("Cold family preview didn't play: "+familyId,started)
        }
    }


    @Test fun coldChonishviliPreviewCancel() {
        loadFixture()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("roles",false).putBoolean("ed.enabled.1",true)
            .putBoolean("ed.distinct.v1",false).commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            expectText("Читать")
            compose.onNodeWithText("Читать").performClick()
            expectText("Аа")
            openColdVoicePicker()
            compose.onNodeWithText("Семья").performScrollTo().performClick()
            compose.onNodeWithText("Чонишвили").performScrollTo().performClick()
            val am=requireNotNull(ctx.getSystemService(android.media.AudioManager::class.java))
            val play="Образец · Чонишвили"
            val cancel="Отменить пробу · Чонишвили"
            fun exists(desc:String)=compose.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()
            compose.onNodeWithContentDescription(play).performScrollTo().performClick()
            compose.waitUntil(timeoutMillis=8000){exists(cancel)}
            compose.onNodeWithContentDescription(cancel).performClick()
            compose.waitUntil(timeoutMillis=8000){exists(play) && !exists(cancel)}
            SystemClock.sleep(1500)
            assertFalse("Cancelled preview started playback",am.isMusicActive)
            val start=SystemClock.elapsedRealtime()
            val before=EdVoices.calls
            compose.onNodeWithContentDescription(play).performClick()
            compose.waitUntil(timeoutMillis=8000){exists(cancel)}
            var started=false
            while(SystemClock.elapsedRealtime()-start<300000 && !started) {
                started=am.isMusicActive && EdVoices.calls>before
                SystemClock.sleep(200)
            }
            android.util.Log.i("FamilyTrace","preview cancel/restart elapsed="+(SystemClock.elapsedRealtime()-start)+" started="+started)
            assertTrue("Preview did not recover after cancel",started)
        }
    }

    @Test fun coldChonishviliDirect() = coldFamilyDirect(true)
    @Test fun coldChonishviliOldDirect() = coldFamilyDirect(false)
    private fun coldFamilyDirect(ed:Boolean) {
        ctx.getSharedPreferences("speech-terms",0).edit().putBoolean("speech-14",true).commit()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("ed.enabled.1",ed)
            .putBoolean("ed.distinct.v1",false).commit()
        FamilyProfiles.load(ctx)
        assertEquals(ed,FamilyProfiles.pack?.let { EdVoices.matches(ctx,it,0) }==true)
        val before=EdVoices.calls
        val start=SystemClock.elapsedRealtime()
        val wave=Speech.render(ctx,15,"Где твой плащ?")
        android.util.Log.i("FamilyTrace","direct ms="+(SystemClock.elapsedRealtime()-start)+" bytes="+wave.size+
            " calls="+(EdVoices.calls-before))
        assertTrue(wave.size>16000 && (if(ed) EdVoices.calls>before else EdVoices.calls==before))
        Speech.release()
    }


    @Test fun releaseFamilyPrepare() {
        loadFixture()
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("roles",false).putBoolean("ed.enabled.1",true)
            .putInt("readerRate20",20).commit()
        val input=File(ctx.cacheDir,"Подготовка.txt").apply {
            writeText("Мой ёж спит.\n\nЗа окном тихо шумит дождь.")
        }
        val book=runBlocking { BookImport.load(ctx,Uri.fromFile(input),15) }
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            a.onActivity { AppState.books.add(book); FamilyProfiles.load(ctx) }
            val steps=mutableListOf<Pair<Int,Int>>()
            val started=SystemClock.elapsedRealtime()
            runBlocking { ChapterReserve.prepare(ctx,book,0) { n,total -> steps.add(n to total) } }
            assertTrue(steps.isNotEmpty() && steps.last().first==steps.last().second && steps.last().second>0)
            assertTrue("No actual ED transfer in prepare",EdVoices.calls>0)
            android.util.Log.i("FamilyTrace","chapter prepare ms="+(SystemClock.elapsedRealtime()-started)+" steps="+steps)
            a.onActivity { PlaybackManager.open(book.id,0) }
            assertTrue("Prepared family chapter didn't play",playing(30000))
            assertTrue("Prepared audio cache was not consumed",ChapterReserve.hits>0)
            a.onActivity { PlaybackManager.pause() }
        }
    }

    @Test fun pickerSwitch() {
        val book=loadFixture()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            compose.onNodeWithText("Читать").performClick()
            expectText("Аа")
            fun pick(tab:String,name:String,id:Int) {
                click("Голос",true)
                compose.onNodeWithText(tab).performScrollTo().performClick()
                compose.onNodeWithText(name).performScrollTo().performClick()
                compose.onNodeWithText("Проба на тексте книги").performScrollTo()
                shot("picker-$id")
                val button=requireNotNull(device.wait(Until.findObject(By.text("Выбрать")),5000))
                assertTrue(button.visibleCenter.y in 1 until device.displayHeight/2)
                device.click(button.visibleCenter.x,button.visibleCenter.y)
                compose.waitForIdle()
                expectText("Аа")
                a.onActivity { assertEquals(id,AppState.book(book.id)!!.voice) }
            }
            val family=Voices.all.single { it.name=="Nosferatu" }
            pick("Семья",family.name,family.id)
            a.onActivity { PlaybackManager.changeVoice(book.id,11,true) }
            assertTrue("Aidar didn't start",playing(150000))
            fun verifyVoice(id:Int) {
                a.onActivity {
                    val uri=PlayerHolder.exo?.currentMediaItem?.localConfiguration?.uri
                    android.util.Log.i("BookTest","playing narrator="+uri?.getQueryParameter("v"))
                    assertEquals(id.toString(),uri?.getQueryParameter("v"))
                }
            }
            verifyVoice(11)
            pick("Silero 5.6","Бая",10)
            assertTrue("Baya didn't start",playing(150000))
            verifyVoice(10)
            a.onActivity { PlaybackManager.pause() }
        }
    }

    @Test fun readAndListen() {
        val book=loadFixture()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            device.wait(Until.hasObject(By.text("Читать")),12000)
            shot("01-home")
            click("Добавить книгу",true)
            compose.onNodeWithText("Поиск книг и скачивание по ссылке").performScrollTo().performClick()
            compose.onNodeWithTag("book-search").performTextReplacement("Пушкин")
            compose.onNodeWithTag("book-direct").performTextReplacement("https://example.org/library.zip")
            compose.onNodeWithText("Скачать").performClick()
            expectText("Скачать и открыть")
            shot("book-download")
            compose.onNodeWithText("Отмена").performClick()
            compose.onNodeWithText("Закрыть").performClick()
            compose.onNodeWithText("Читать").performClick()
            expectText("Аа")
            shot("02-reader")
            click("Аа")
            shot("12-type")
            click("Роман")
            click("Готово")
            shot("13-novel")
            click("Аа")
            click("Газета")
            click("Готово")
            shot("14-paper")
            for ((i,label) in listOf("Гравюра","Каслон","Спенсер","Баскервиль","Понент","Турин").withIndex()) {
                click("Аа")
                click(label)
                click("Готово")
                shot("edition-$i")
            }
            click("Голос",true)
            shot("03-voices")
            click("Скорость чтения",true)
            click("−0,05")
            expectText("0,95×")
            shot("tempo")
            click("1×")
            click("Готово")
            click("Читать по ролям",true)
            click("Она")
            compose.onNodeWithText("София").performScrollTo().performClick()
            compose.waitForIdle()
            shot("roles")
            click("Silero 5.6")
            shot("silero")
            click("Ударения Silero",true)
            val input=device.wait(Until.findObject(By.clazz("android.widget.EditText")),7000)
            checkNotNull(input).text="замок"
            expectText("зАмок")
            compose.onNodeWithText("зАмок").performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals("з+амок",ctx.getSharedPreferences("pronunciation",0).getString("замок",null))
            shot("stress")
            click("Готово")
            click("Supertonic 3")
            click("Выбрать")
            assertEquals(Casting(true,3,5),Speech.casting(ctx))
            assertTrue(book.chapters[0].uri.contains("fnfm"))
            assertTrue(book.chapters[0].uri.contains("Елена"))

            // The reader should let a user fix a missed cue without changing text or books.
            compose.waitForIdle()
            expectText("пристани")
            compose.onNodeWithText("пристани",substring=true).performTouchInput {
                longClick(durationMillis=900)
            }
            expectText("Пометка на полях")
            shot("edit-role")
            compose.onNodeWithText("Она").performClick()
            compose.waitForIdle()
            a.onActivity {
                val edited=AppState.currentBook!!.chapters.first()
                assertEquals("f",Uri.parse(edited.uri).getQueryParameter("o"))
                assertEquals(book.chapters[0].durationSec,edited.durationSec)
            }
            click("Озвучить",true)
            assertTrue("No speech from Media3",playing())
            SystemClock.sleep(1500)
            shot("04-speaking")
            val pack=File(ctx.cacheDir,"clip-pack.zip")
            java.util.zip.ZipOutputStream(pack.outputStream()).use { out ->
                out.putNextEntry(java.util.zip.ZipEntry("clips/Огонь.mp4"))
                ctx.assets.open("backgrounds/fireplace.mp4").use { it.copyTo(out) }
                out.closeEntry()
            }
            assertEquals(57,app.nocturne.ambience.BgCatalog.bundled(ctx).size)
            val clip=runBlocking { BackgroundPack.load(ctx,Uri.fromFile(pack)).single() }
            assertEquals(clip,runBlocking { BackgroundPack.load(ctx,Uri.fromFile(pack)).single() })
            val clipId="user:"+clip.name
            a.onActivity {
                AppState.bgVideoSound=true
                AppState.bgId=clipId
            }
            click("Плеер")
            for(n in listOf(5,37,800,100)) {
                a.onActivity { Ambience.setSpeed(clipId,n) }
                compose.waitUntil(timeoutMillis=15000) {
                    val ok=AtomicBoolean(false)
                    inst.runOnMainSync { ok.set(Ambience.rates()==(n/100f to 1f)) }
                    ok.get()
                }
            }
            click("Фон и звук",true)
            expectText("Скорость видео")
            compose.onNodeWithText("−0,01").performScrollTo().performClick()
            expectText("0,99×")
            shot("video-rate")
            click("Готово")
            a.onActivity {
                assertEquals(99,Ambience.speed(clipId))
                assertEquals(100,Ambience.speed("gradient"))
                AppState.bgId="gradient"
            }
            shot("05-disc")
            click("Компакт")
            shot("06-compact")
            click("Обложка")
            shot("07-cover")
            click("Текст")
            shot("08-return")
            a.onActivity {
                PlaybackManager.seekToSec(book.chapterStart(1))
            }
            SystemClock.sleep(500)
            assertTrue("Failed to seek to chapter 2",playing())
            a.onActivity { assertEquals(1,PlayerHolder.exo!!.currentMediaItemIndex) }
            a.onActivity { PlaybackManager.changeVoice(book.id,6,true) }
            SystemClock.sleep(700)
            assertTrue("Voice change failed",playing())
            a.onActivity {
                assertEquals(6,AppState.currentBook?.voice)
                PlaybackManager.pause()
            }
            device.pressBack()
            SystemClock.sleep(650)
            click("Библиотека")
            shot("09-library")
            click("Книги с YouTube",true)
            expectText("Ссылка на видео")
            val link=device.wait(Until.findObject(By.clazz("android.widget.EditText")),5000)
            checkNotNull(link).text="https://youtu.be/Ab_-defgh12?t=3723"
            device.waitForIdle(2000)
            expectText("На полку · 1:02:03")
            compose.onNodeWithText("На полку · 1:02:03").performClick()
            expectText("Закладки 0")
            shot("youtube")
            click("Закрыть полку",true)
            click("Яндекс Книги")
            expectText("Каталог аудиокниг")
            assertEquals("https://books.yandex.ru/audiobooks", yandexPage(YandexLink.catalogue(YandexLink.RU)).dataString)
            assertEquals(android.content.Intent.ACTION_VIEW,yandexPage("https://books.yandex.ru/audio/Hql1b1gd").action)
            check(runCatching { yandexPage("https://example.com/") }.isFailure)
            compose.onNodeWithTag("yandex-url").performScrollTo().performTextReplacement("https://books.yandex.ru/audio/Hql1b1gd?utm=example")
            expectText("Сохранить")
            compose.onNodeWithText("Сохранить").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("yandex-url"))).performScrollToNode(hasText("Аудиокнига · Hql1b1gd"))
            expectText("Аудиокнига · Hql1b1gd")
            compose.onNodeWithContentDescription("Название и заметка").performScrollTo().performClick()
            compose.onNodeWithTag("yandex-name").performTextReplacement("Полка. О главных книгах русской литературы")
            compose.onNodeWithTag("yandex-note").performTextReplacement("Том 1 · 18:45")
            compose.onNodeWithText("Готово").performClick()
            compose.onNodeWithContentDescription("Закрыть Яндекс Книги").performClick()
            click("Яндекс Книги")
            compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("yandex-url"))).performScrollToNode(hasText("Том 1 · 18:45"))
            expectText("Том 1 · 18:45")
            shot("yandex")
            click("Закрыть Яндекс Книги",true)
            click("Статистика")
            shot("10-calendar")
            click("Настройки")
            shot("11-settings")
            a.onActivity { PlaybackManager.invalidate(book.id) }
            click("Голоса и роли")
            shot("settings-roles")
            compose.onNodeWithText("Семья").performScrollTo().performClick()
            compose.onNodeWithText("Интонация").performScrollTo().performClick()
            expectText("Обычная подача Silero")
            compose.onNodeWithText("Интонация").performClick()
            expectText("Паузы, окончания и акценты в вопросах")
            compose.onNodeWithText("Чонишвили").performScrollTo().performClick()
            compose.waitForIdle()
            shot("family")
            compose.onNodeWithText("Попробовать свой текст").performScrollTo().performClick()
            compose.onNodeWithText("Проверить интонацию и ударения").performScrollTo().performClick()
            compose.onNodeWithText("Обычно").performScrollTo().assertExists()
            compose.onNodeWithText("С интонацией").performScrollTo().assertExists()
            shot("intonation")
            compose.onNodeWithText("Вернуть стандартную фразу").performScrollTo().performClick()
            compose.onNodeWithText("На ночь").performScrollTo().performClick()
            compose.waitUntil(timeoutMillis=10000) { FamilyProfiles.pack?.style==2 }
            compose.onNodeWithText("Рассказ").performScrollTo().performClick()
            compose.waitUntil(timeoutMillis=10000) { FamilyProfiles.pack?.style==1 }
            click("Он")
            compose.onNodeWithText("Терновский").performScrollTo().performClick()
            compose.waitForIdle()
            shot("family-pair")
            click("Выбрать")
            assertEquals(16,Speech.casting(ctx).male)
            assertEquals(3,Speech.casting(ctx).female)
            assertEquals(15,ctx.getSharedPreferences("nocturne",0).getInt("book_voice",0))
            click("Голоса и роли")
            click("Читать по ролям",true)
            click("Выбрать")
            assertTrue(!Speech.casting(ctx).enabled)
            assertEquals(16,Speech.casting(ctx).male)
            assertEquals(3,Speech.casting(ctx).female)
            // Public, original fixture. Distinguish network access from an import failure.
            a.onActivity { AppState.showImport=true }
            compose.onNodeWithText("Поиск книг и скачивание по ссылке").performScrollTo().performClick()
            val sample="https://raw.githubusercontent.com/namelessamnesia/apphub/nocturne-books/nocturne-qa/catalog-probe.fb2"
            compose.onNodeWithTag("book-direct").performTextReplacement(sample)
            compose.onNodeWithText("Скачать").performClick()
            compose.onNodeWithText("Скачать и открыть").performClick()
            val title="Тропинка к обсерватории"
            val received=AtomicBoolean(false)
            compose.waitUntil(timeoutMillis=55000) {
                inst.runOnMainSync { received.set(AppState.books.firstOrNull()?.title==title) }
                received.get() || compose.onAllNodesWithText("Поиск и загрузка").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText("Скачать и открыть").fetchSemanticsNodes().isEmpty()
            }
            if(received.get()) {
                a.onActivity {
                    val downloaded=AppState.books.first()
                    assertEquals("FB2",downloaded.format)
                    assertTrue(downloaded.chapters.isNotEmpty())
                    assertTrue(SpeechFiles.read(ctx.filesDir,downloaded.id,0).any { "шаги" in it })
                }
                expectText("Слушать")
                shot("catalog-success")
                compose.onNodeWithText("Читать").performScrollTo().performClick()
                expectText("Аа")
                expectText("шаги")
                shot("catalog-reader")
                click("Озвучить",true)
                assertTrue("HTTPS import did not play",playing(85000))
                a.onActivity { PlaybackManager.pause() }
                android.util.Log.i("BookTest","HTTPS book imported, opened and playing")
                device.pressBack()
                expectText("Слушать")
                compose.waitForIdle()
                probeCatalog(a)
            } else {
                shot("catalog-unavailable")
                android.util.Log.w("BookTest","HTTPS import not verified")
            }
        }
    }

    // Live service status is separate from the deterministic tests.
    private fun probeCatalog(a:ActivityScenario<MainActivity>) {
        a.onActivity { AppState.showImport=true }
        compose.onNodeWithText("Поиск книг и скачивание по ссылке").performScrollTo().performClick()
        compose.onNodeWithTag("book-search").performTextReplacement("Барышня-крестьянка")
        compose.onNodeWithText("Флибуста").performScrollTo().performClick()
        fun visible(tag:String)=compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        compose.waitUntil(timeoutMillis=165000) { visible("feed-list") || visible("feed-empty") }
        val tag="format-249311-fb2"
        if(!visible(tag)) {
            android.util.Log.w("BookTest","Flibusta item unavailable")
            shot("opds-unavailable")
            return
        }
        android.util.Log.i("BookTest","Flibusta item found")
        compose.onNodeWithTag(tag).performClick()
        compose.onNodeWithText("Скачать и слушать").performClick()
        val loaded=AtomicBoolean(false)
        compose.waitUntil(timeoutMillis=200000) {
            inst.runOnMainSync { loaded.set(AppState.books.firstOrNull()?.title?.contains("Барышня",true)==true) }
            loaded.get() || visible("feed-error")
        }
        if(!loaded.get()) {
            android.util.Log.w("BookTest","Flibusta file unavailable")
            shot("opds-file-unavailable")
            return
        }
        assertTrue("OPDS import did not play",playing(85000))
        a.onActivity {
            assertTrue(AppState.currentBook?.title?.contains("Барышня",true)==true)
            PlaybackManager.pause()
        }
        android.util.Log.i("BookTest","Flibusta imported and playing")
        compose.waitForIdle()
    }

    @Test fun secondBookPlayback() {
        val first=loadFixture()
        EdVoices.switch(ctx,false)
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            ctx.getSharedPreferences("nocturne",0).edit().putInt("book_voice",15).apply()
            a.onActivity { PlaybackManager.open(first.id,0) }
            check(playing(85000))
            a.onActivity { PlaybackManager.pause();AppState.showImport=true }
            compose.onNodeWithText("Поиск книг и скачивание по ссылке").performScrollTo().performClick()
            val live=InstrumentationRegistry.getArguments().getString("source")=="live"
            val url=if(live)"https://flibusta.is/b/249311/fb2/opds" else "https://example.org/replay.fb2"
            compose.onNodeWithTag("book-direct").performTextReplacement(url)
            compose.onNodeWithText("Скачать").performClick()
            compose.onNodeWithText("Скачать и слушать").performClick()
            val until=SystemClock.elapsedRealtime()+if(live)210000 else 95000
            var loaded=false
            var playingTarget=false
            while(SystemClock.elapsedRealtime()<until && !playingTarget) {
                a.onActivity {
                    val target=AppState.books.first()
                    loaded=target.title.contains("Барышня",true)
                    val player=PlayerHolder.exo
                    playingTarget=loaded && AppState.currentBookId==target.id && player?.isPlaying==true &&
                        player.currentMediaItem?.mediaId?.substringBefore(':')==target.id.toString()
                    android.util.Log.i("BookTest","Second live=$live loaded=$loaded target=$playingTarget active="+AppState.playing+" busy="+AppState.speechBusy+" same="+(AppState.currentBookId==target.id)+" err="+player?.playerError?.errorCodeName)
                }
                if(!playingTarget)SystemClock.sleep(2000)
            }
            if(!loaded && live)android.util.Log.w("BookTest","Live file unavailable")
            else check(playingTarget) { "Second book did not play" }
            a.onActivity { PlaybackManager.pause() }
        }
    }

    @Test fun rolePlayback() {
        loadFixture()
        FamilyProfiles.load(ctx)
        val file=File(ctx.cacheDir,"two-speakers.fb2")
        file.writeText("""<?xml version="1.0" encoding="UTF-8"?>
        <FictionBook><description><title-info><book-title>Два фонаря</book-title></title-info></description>
        <body><section><title><p>Первый путь</p></title>
        <p>— Ты слышишь шаги? — спросила она. — Уже поздно.</p>
        <p>— Подожди, — ответил он. — Свет ещё горит.</p>
        <p>Вера спросила его о поездке.</p></section>
        <section><title><p>Переход</p></title><p>Город затих.</p>
        <p>— Я вернулась, — сказала она.</p><p>— Я рад, — сказал он.</p></section></body></FictionBook>""")
        val book=runBlocking { BookImport.load(ctx,Uri.fromFile(file),11) }
        val prefs=ctx.getSharedPreferences("nocturne",0)
        val previous=Speech.casting(ctx)
        fun cast(on:Boolean,f:Int=10,m:Int=13) {
            prefs.edit().putBoolean("roles",on).putInt("female",f).putInt("male",m).apply()
        }
        fun routed(ch:Int):List<Int> {
            val uri=Uri.parse(book.chapters[ch].uri+"&v=11")
            val route=SpokenChapter(ctx,uri)
            return SpeechFiles.read(ctx.filesDir,book.id,ch).indices.map {
                route.segment(it).pathSegments[2].removeSuffix(".wav").toInt()
            }
        }
        try {
            cast(true)
            val first=routed(0)
            android.util.Log.i("BookTest","Roles $first / ${routed(1)}")
            check(first.windowed(3).contains(listOf(10,11,10)) && first.windowed(3).contains(listOf(13,11,13)))
            check(first.last()==11 && routed(1).first()==11)
            assertEquals(57,app.nocturne.ambience.BgCatalog.bundled(ctx).size)
            EdVoices.switch(ctx,false)
            val pack=ctx.assets.open("family.nvoice").use { FamilyPack.parse(it.readBytes()) }
            val extra=pack.copy(names=pack.names+listOf("Probe A","Probe B"),
                vectors=pack.vectors+pack.vectors.take(2),delivery=pack.delivery+listOf(Delivery(),Delivery()),
                defaults=pack.defaults+listOf(0,0))
            val local=pack.copy(room=true,style=2)
            val expanded=FamilyPack.parse(extra.encode()).extendFrom(local)
            check(expanded.names.size==5 && expanded.room && expanded.style==2)
            // A strict extension may not silently reset the existing cast or delivery.
            FamilyProfiles.install(ctx,expanded)
            FamilyProfiles.load(ctx)
            check(FamilyProfiles.pack?.names==expanded.names)
            val six=expanded.copy(names=expanded.names+"Probe C",vectors=expanded.vectors+listOf(expanded.bases[0]),
                defaults=expanded.defaults+0,delivery=expanded.delivery+Delivery(),room=false,style=1)
            val imported=FamilyPack.parse(six.encode()).extendFrom(FamilyProfiles.pack)
            check(imported.room && imported.style==2 && imported.names.take(5)==expanded.names)
            FamilyProfiles.install(ctx,imported)
            FamilyProfiles.load(ctx)
            check(FamilyProfiles.pack?.names==six.names)
            for(id in 15..20) {
                check(Voices.get(id).id==id)
                val wav=Speech.render(ctx,id,"Тихо гаснет свет.",true,true)
                check(wav.size>22050)
            }
            android.util.Log.i("BookTest","Six slots installed, reloaded and rendered")
            ActivityScenario.launch(MainActivity::class.java).use { a ->
                expectText("Читать")
                val blendKey="voice.blend.1"
                val original=prefs.getBoolean(blendKey,false)
                try {
                    fun preview(mode:Boolean):ByteArray {
                        prefs.edit().putBoolean(blendKey,mode).apply()
                        return Speech.render(ctx,16,"Вдали погас свет.",true,true)
                    }
                    val full=preview(false)
                    val soft=preview(true)
                    // Voice conversion preserves the source frame count; the final waveform
                    // can differ slightly because output-dependent edge trimming and punctuation
                    // pacing run afterwards. Check both duration drift and actual audio change.
                    val fullRate=java.nio.ByteBuffer.wrap(full).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(24)
                    val softRate=java.nio.ByteBuffer.wrap(soft).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(24)
                    check(fullRate==softRate && fullRate in 16000..48000) { "Unexpected sample rates: $fullRate / $softRate" }
                    val driftMs=kotlin.math.abs(full.size-soft.size)*1000L/(2*fullRate)
                    android.util.Log.i("BookTest","Soft transfer WAV ${full.size} / ${soft.size} bytes; drift ${driftMs} ms")
                    check(!full.contentEquals(soft)) { "Soft transfer did not change the rendered waveform" }
                    check(driftMs<=120) { "Soft transfer changed phrase duration by ${driftMs} ms" }
                    check(full.contentEquals(preview(false))) { "Disabling soft transfer did not recover the cached baseline" }
                } finally { prefs.edit().putBoolean(blendKey,original).apply() }
                a.onActivity { AppState.books.add(book) }
                runBlocking { ChapterReserve.prepare(ctx,book,1) { _,_-> } }
                a.onActivity { PlaybackManager.open(book.id,0) }
                assertTrue(playing(90000))
                continuous(book,170000)
                check(ChapterReserve.hits>0)
                a.onActivity {
                    cast(false)
                    PlaybackManager.changeVoice(book.id,11,true,true)
                }
                assertTrue(playing(90000))
                check(routed(0).all { it==11 })
                a.onActivity {
                    cast(true,12,20)
                    PlaybackManager.changeVoice(book.id,11,true,true)
                    PlaybackManager.seekToSec(0)
                }
                check(12 in routed(0) && 20 in routed(0))
                assertTrue(playing(90000))
                continuous(book,170000)
                a.onActivity { PlaybackManager.pause() }
                android.util.Log.i("BookTest","Role change and seek passed including slot 20")
            }
        } finally {
            FamilyProfiles.remove(ctx)
            cast(previous.enabled,previous.female,previous.male)
            ChapterReserve.clear()
        }
    }

    @Test fun edSix() {
        loadFixture()
        FamilyProfiles.load(ctx)
        val hiss=FloatArray(220*80){if(it in 220*50 until 220*61) (if(it%2==0).1f else -.1f) else if(it<220*50).08f else 0f}
        val probe=FloatArray(hiss.size){if(it in 220*50 until 220*61)hiss[it]*.4f else if(it>=220*61).001f else hiss[it]}
        EdEndings.restore(hiss,probe)
        check(probe[0]==hiss[0] && probe[220*55]>.04f && probe[220*65]==.001f && probe.last()<.0003f)
        check(EdVoices.embedded() && EdVoices.enabled(ctx))
        Speech.release()
        try {
            check(runCatching { EdVoices.install(ctx,byteArrayOf(1,2).inputStream()) }.isFailure)
            check(FamilyProfiles.pack?.names?.size==6)
            FamilyProfiles.load(ctx)
            val p=requireNotNull(FamilyProfiles.pack)
            val text="Где твой плащ?"
            for(i in 0..5) {
                check(EdVoices.matches(ctx,p,i))
                val count=EdVoices.calls
                val bytes=Speech.render(ctx,15+i,text,true,true)
                check(bytes.size>16000 && EdVoices.calls>count)
                android.util.Log.i("BookTest","ED slot $i rendered ${bytes.size} bytes")
            }
            val before=EdVoices.calls
            EdVoices.switch(ctx,false)
            check(Speech.render(ctx,15,text,true,true).size>16000 && EdVoices.calls==before)
            EdVoices.switch(ctx,true)
            check(Speech.render(ctx,15,"Свет погас.",true,true).size>16000 && EdVoices.calls>before)
        } finally {
            Speech.release()
            EdVoices.remove(ctx)
            FamilyProfiles.remove(ctx)
        }
    }
    @Test fun voicesAndChapters() {
        val book=loadFixture()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            expectText("Читать")
            a.onActivity {
                assertEquals(book.id,AppState.currentBookId)
                PlaybackManager.reading(book.id)
            }
            val dir = File(ctx.getExternalFilesDir(null),"qa").apply {mkdirs()}
            val line=Speech.SAMPLE
            val sizes = Voices.all.sortedByDescending {it.id}.map { v->
                val out=Speech.render(ctx,v.id,if(v.id in 15..22) "На набережной зажглись фонари. Ты слышишь, как шумит море?" else line)
                val b=java.nio.ByteBuffer.wrap(out).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                val hz=b.getInt(24)
                val frames=(out.size-44)/2
                var loud=0
                var peak=0
                for(j in 44 until out.size-1 step 2) {
                    val a=kotlin.math.abs(b.getShort(j).toInt())
                    if(a>300) loud++
                    peak=maxOf(a,peak)
                }
                android.util.Log.i("BookTest","Voice ${v.id} · ${frames*1000L/hz} ms · peak $peak · $loud voiced frames")
                check(hz in 16000..48000 && frames>hz*2 && peak>900 && loud>hz/4) { "Invalid PCM for ${v.id}" }
                if(v.id>=23) {
                    File(dir,"synthetic-${v.id}.wav").writeBytes(out)
                }
                if(v.id<15 && v.speaker!=null) File(dir,"voice-${v.id}.wav").writeBytes(out)
                android.util.Log.i("BookTest","Voice ${v.id} · ${out.size} bytes")
                out.size
            }
            val sample=Speech.render(ctx,11,"Мы договорились встретиться в 12:35. Где ты?")
            assertTrue(sample.size>65536)
            a.onActivity { PlaybackManager.changeVoice(book.id,10,true) }
            assertTrue("Silero playback failed",playing(85000))
            a.onActivity { PlaybackManager.pause() }
            assertTrue(sizes.all { it>65536 })
            assertTrue(sizes.distinct().size>2)
            assertEquals(22,sizes.size)
            val marked=Speech.render(ctx,17,"<prosody rate=\"90%\" pitch=\"-5%\">З+амок.</prosody><break time=\"500ms\"/><emphasis level=\"strong\">Зам+ок!</emphasis>")
            var zeros=0
            var longest=0
            for(i in 44 until marked.size-1 step 2) {
                zeros=if(marked[i].toInt()==0 && marked[i+1].toInt()==0) zeros+1 else 0
                longest=maxOf(longest,zeros)
            }
            assertTrue("Missing SSML pause",longest>=11025)
            android.util.Log.i("BookTest","SSML pause · $longest samples")
            a.onActivity { PlaybackManager.changeVoice(book.id,15,true) }
            assertTrue("Family playback failed",playing(100000))
            a.onActivity { PlaybackManager.pause() }
            android.util.Log.i("BookTest","22 offline Android samples and family playback: $sizes")

            // Two formats, one start each. Wait for real Media3 playback, including the first
            // audible part of chapter two. Changing the narrator must retain the reading clock.
            val epub=epubFixture()
            a.onActivity {
                AppState.books.add(epub)
                PlaybackManager.open(epub.id,0)
            }
            continuous(epub,180000)
            a.onActivity {
                PlaybackManager.pause()
                val position=AppState.book(epub.id)!!.positionSec
                PlaybackManager.changeVoice(epub.id,17,false)
                assertEquals(17,AppState.book(epub.id)!!.voice)
                assertEquals(position,AppState.book(epub.id)!!.positionSec)
                PlaybackManager.open(book.id,0)
            }
            continuous(book,240000)
            a.onActivity { PlaybackManager.invalidate(book.id) }
            // Long playback with a small known vocabulary. Rendering before playback
            // separates queue/seek regressions from emulator CPU throughput.
            val id=System.currentTimeMillis()
            val phrases=List(64){ if(it%2==0) "Вечер медленно опускался на город. Над крышами светилась луна."
                else "Зажглись фонари, и мы пошли домой вдоль тихого берега." }
            val clock=ReadingClock(IntArray(16){5})
            val following=listOf("За рекой уже светились окна маленького дома.")+phrases.drop(16)
            val second=ReadingClock(IntArray(following.size){5})
            val fixture=book.copy(id=id,positionSec=0,voice=11,speed=1f,
                chapters=listOf(Chapter("Запас",clock.duration,clock.uri(id,0)),Chapter("Дальше",second.duration,second.uri(id,1))))
            SpeechFiles.save(ctx.filesDir,id,Publication("Запас","",listOf(Section("Запас",phrases.take(16)),Section("Дальше",following))))
            runBlocking { ChapterReserve.prepare(ctx,fixture,0) { _,_-> } }
            Speech.release()
            a.onActivity {
                AppState.books.add(fixture)
                PlaybackManager.open(id,0)
            }
            assertTrue(playing(45000))
            for(n in listOf(2,18,19,80,20)) {
                a.onActivity { SpeechTempo.save(ctx,n); PlaybackManager.applySpeechTempo() }
                compose.waitUntil(timeoutMillis=8000) {
                    val ok=AtomicBoolean(false)
                    inst.runOnMainSync { ok.set(PlayerHolder.exo!!.playbackParameters.speed==n/20f) }
                    ok.get()
                }
            }
            val stalls=java.util.concurrent.atomic.AtomicInteger()
            val listener=object:androidx.media3.common.Player.Listener {
                override fun onPlaybackStateChanged(playbackState:Int) {
                    if(playbackState==androidx.media3.common.Player.STATE_BUFFERING)stalls.incrementAndGet()
                }
            }
            a.onActivity {
                PlayerHolder.exo!!.addListener(listener)
                AppState.sfxId="window"
            }
            SystemClock.sleep(25000)
            a.onActivity {
                assertEquals(0,PlayerHolder.exo!!.currentMediaItemIndex)
                android.util.Log.i("BookTest","Ahead parts="+ChapterReserve.preparedParts)
                assertTrue(ChapterReserve.preparedParts>0)
                AppState.sfxId="bin_alpha"
            }
            SystemClock.sleep(101000)
            a.onActivity {
                val player=PlayerHolder.exo!!
                AppState.sfxId="off"
                player.removeListener(listener)
                assertEquals(1,player.currentMediaItemIndex)
                android.util.Log.i("BookTest","Prepared 126s periods=${player.currentPeriodIndex} hits=${ChapterReserve.hits} stalls=${stalls.get()} speed=0.10/0.90/0.95/4.00/1.00")
                assertTrue(player.isPlaying && player.currentPeriodIndex>10 && ChapterReserve.hits>10)
                assertEquals(0,stalls.get())
                PlaybackManager.pause()
                ChapterReserve.clear()
            }
        }
    }
}
