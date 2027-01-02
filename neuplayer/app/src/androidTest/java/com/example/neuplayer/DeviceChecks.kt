package com.example.neuplayer

import androidx.compose.ui.graphics.toArgb
import android.content.ContentValues
import android.content.Intent
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject

abstract class DeviceCheck {
    protected val ins = InstrumentationRegistry.getInstrumentation()
    protected val ctx = ins.targetContext
    protected lateinit var c: PlayerController
    protected fun log(msg: String) { Log.i("NeuTest",msg) }
    protected fun ui(block: () -> Unit) {
        var error: Throwable? = null
        ins.runOnMainSync { try { block() } catch (t: Throwable) { error = t } }
        error?.let { throw it }
    }
    protected fun eventually(label: String,timeout: Long = 14000, check: () -> Boolean) {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < timeout) {
            var pass = false
            ui { pass = check() }
            if (pass) { log("PASS $label"); return }
            Thread.sleep(150)
        }
        fail("Timeout · $label")
    }
    private fun find(n: AccessibilityNodeInfo?,s: String): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.text?.toString()?.contains(s,true) == true || n.contentDescription?.toString()?.contains(s,true) == true) return n
        for (i in 0 until n.childCount) find(n.getChild(i),s)?.let { return it }
        return null
    }
    protected fun visible(s: String, tap: Boolean = false, timeout: Long = 10000) {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < timeout) {
            var n = find(ins.uiAutomation.rootInActiveWindow,s)
            if (n != null) {
                if (!tap) { log("PASS view $s"); return }
                while (n != null) {
                    if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { log("PASS click $s"); return }
                    n = n.parent
                }
            }
            Thread.sleep(250)
        }
        fail("Missing view $s")
    }
    protected fun launch() {
        val intent = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ins.startActivitySync(intent)
        ui { c = PlayerController.obtain(ctx) }
        Thread.sleep(800)
    }
    protected fun fixtures() = c.tracks.filter { it.pathKey.contains("neucheck") }.sortedBy { it.pathKey }
    protected fun waitLibrary() = eventually("indexed 3 synthetic WAV files",22000) { fixtures().size == 3 }
}

@RunWith(AndroidJUnit4::class)
class NoPermissionTest: DeviceCheck() {
    @Test fun firstLaunch() {
        launch()
        for (i in 1..16) {
            val root = ins.uiAutomation.rootInActiveWindow
            val system = root?.packageName?.toString().orEmpty()
            if (system.contains("permissioncontroller") || system.contains("packageinstaller")) {
                root?.findAccessibilityNodeInfosByViewId("$system:id/permission_deny_button")
                    ?.firstOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            if (system == ctx.packageName && i > 6) break
            Thread.sleep(250)
        }
        visible("Только онлайн",true,20000)
        eventually("online without permission") { c.onlineOnly && c.tracks.isEmpty() }
        visible("Главная")
        visible("Коллекция",true)
        visible("Общее избранное")
    }
}

@RunWith(AndroidJUnit4::class)
class PlayerDeviceTest: DeviceCheck() {
    private fun generate(index: Int) {
        val rate = 16000
        val bytes = rate * (if (index == 3) 12 else 52) * 2
        val h = ByteBuffer.allocate(44+bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun text(s: String) { h.put(s.toByteArray()) }
        text("RIFF"); h.putInt(36+bytes); text("WAVEfmt "); h.putInt(16); h.putShort(1); h.putShort(1)
        h.putInt(rate); h.putInt(rate*2); h.putShort(2); h.putShort(16); text("data"); h.putInt(bytes)
        for (n in 0 until bytes/2) {
            val level = if (n % (rate/2) < 1000) 5000 else 1100
            h.putShort((level * sin(2*Math.PI*(220+index*110)*n/rate)).toInt().toShort())
        }
        if (android.os.Build.VERSION.SDK_INT < 29) {
            @Suppress("DEPRECATION")
            val music = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC)
            val f = java.io.File(music,"NeuCheck/NeuCheck$index.wav")
            f.parentFile?.mkdirs()
            f.writeBytes(h.array())
            val done = java.util.concurrent.CountDownLatch(1)
            android.media.MediaScannerConnection.scanFile(ctx,arrayOf(f.path),arrayOf("audio/wav")) { _,_ -> done.countDown() }
            check(done.await(12,java.util.concurrent.TimeUnit.SECONDS))
            return
        }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME,"NeuCheck$index.wav")
            put(MediaStore.Audio.Media.RELATIVE_PATH,"Music/NeuCheck/")
            put(MediaStore.Audio.Media.MIME_TYPE,"audio/wav")
            put(MediaStore.Audio.Media.IS_PENDING,1)
        }
        val r = ctx.contentResolver
        val uri = checkNotNull(r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values))
        checkNotNull(r.openOutputStream(uri)).use { it.write(h.array()) }
        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING,0)
        r.update(uri,values,null,null)
    }

    @Test fun devicePlaybackAndViews() {
        for (i in 1..3) generate(i)
        launch()
        waitLibrary()
        val ts = fixtures()
        val ids = ts.map { it.id }
        visible("Главная",timeout=18000)
        visible("Коллекция",true)
        visible("Общее избранное")
        ui {
            c.tools.page = ""
            c.changeAutoMore(false)
            c.playList(ts,true)
        }
        eventually("shuffle on with active playback") { c.shuffle && c.isPlaying }
        ui { c.playList(ts,false,fixed=true) }
        eventually("ordered playback and elapsed position") { !c.shuffle && c.queue == ids && c.isPlaying && c.currentId == ids.first() && c.positionMs > 500 }
        ui { c.seekTo(34000) }
        eventually("seek without a false listen") { c.positionMs >= 34000 && c.stats[ids.first()] == null }
        ui { c.pause() }
        eventually("pause") { !c.isPlaying }
        val sample = WebTrack("",ts[1].title,ts[1].artist,"",ts[1].durationMs,localId=ids[1])
        val savedPosition = c.positionMs
        ui { c.previewVariant(sample) }
        eventually("local preview on separate decoder") { !c.previewLoading && c.previewUrl != null }
        ui { c.stopVariantPreview() }
        eventually("preview leaves paused queue and seek position intact") {
            !c.isPlaying && c.currentId == ids[0] && c.queue == ids && kotlin.math.abs(c.positionMs-savedPosition) < 500
        }
        ui { c.resume() }
        eventually("resume after pause") { c.isPlaying }
        ui { c.previewVariant(sample) }
        eventually("preview pauses active player") { !c.previewLoading && c.previewUrl != null && !c.isPlaying }
        ui { c.stopVariantPreview() }
        eventually("active playback resumed in original queue") { c.isPlaying && c.currentId == ids[0] && c.queue == ids }
        ui { c.pause(); c.next() }
        eventually("next while paused") { c.currentId == ids[1] }
        ui { c.prev() }
        eventually("previous") { c.currentId == ids[0] }
        ui { c.toggleFav(ts[0]); c.createPlaylistWith("NeuCheckList",ids.take(2)) }
        eventually("favorite and playlist") { ids[0] in c.allFavorites && c.playlists.any { it.name == "NeuCheckList" } }
        ui {
            c.tools.saveRule("NeuCheckRule",SmartFilter(query="NeuCheck",minutes=2))
            c.sound.saveTempo(ts[0],120,"C")
            c.tools.put("moments|" + ts[0].pathKey,JSONObject().put("3000","Cue").toString())
            c.tools.target = ts.first()
        }
        val copy = JSONObject(backup(c,LongPlay.snapshot()))
        val restored = readBackup(c.tracks,copy,decodeWeb=c.webLists::decodeLists)
        assertTrue(ts.all { restored.ids[it.id] == it.id })
        assertTrue(ids[0] in restored.favorites)
        assertEquals(ids.take(2),restored.playlists.single { it.name == "NeuCheckList" }.trackIds)
        assertTrue(restored.tools.has("moments|" + ts[0].pathKey))
        val exported = m3u(c,c.playlists.single { it.name == "NeuCheckList" })
        assertTrue(exported.startsWith("#EXTM3U"))
        assertTrue(exported.contains("NeuCheck1.wav",true))
        log("PASS Android JSON backup and M3U8 export")
        val w = WebTrack("https://example.invalid/track",ts[0].title,ts[0].artist,"",ts[0].durationMs,localId=ts[0].id)
        ui {
            assertEquals(ts[0],c.localFor(w))
            c.preferStream(w,true)
            assertNull(c.localFor(w))
            c.preferStream(w,false)
            assertEquals(ts[0],c.localFor(w))
        }
        log("PASS offline source override")
        localCover(ctx,ts.first().uri,320)
        val theme = ThemeStore.toJson(Look.colors,ThemeStore.currentLook())
        ui {
            val imported = ThemeStore.importText(ctx,theme)
            assertEquals(Look.colors.accent.toArgb(),imported.accent.toArgb())
            ThemeStore.delete(ctx,imported.key)
        }
        log("PASS cover fallback and theme round trip")
        val pages = listOf("rules" to "Живые подборки","wave" to "Моя волна","tape" to "Кассета",
            "history" to "Дневник","favorites" to "Избранное","moments" to "Моменты","dupes" to "Возможные дубли",
            "edit" to "NeuCheck","quick" to "Действия на главной","themes" to "Мои темы","sound" to "Звук и метки",
            "full" to "Волна","backup" to "Перенос библиотеки")
        for ((key,label) in pages) {
            ui { c.tools.page = key }
            visible(label)
            ui { c.tools.page = "" }
            Thread.sleep(160)
        }
        ui { c.tools.shortcut = 3 }
        visible("Сохранить как живую")
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        ui { c.seekTo(2050); c.sound.a = 2000; c.sound.b = 3400; c.resume() }
        eventually("A-B loop started") { c.isPlaying && c.positionMs in 2410L..3400L }
        Thread.sleep(3300)
        eventually("A-B loop repeated",2500) { c.positionMs in 1900L..3500L && c.isPlaying }
        ui {
            c.sound.a = -1; c.sound.b = -1
            c.tools.put("sound","{\"fade\":2,\"gain\":\"track\"}")
            c.sound.settings()
            c.seekTo(ts.first().durationMs-3600)
        }
        eventually("overlap player prepared") { c.sound.fading }
        eventually("second song after crossfade") { c.currentId == ids[1] && c.isPlaying && c.positionMs > 1100 }
        ui {
            c.sleepAfterCurrent()
            c.seekTo(ts[1].durationMs-1500)
        }
        eventually("sleep at track boundary") { !c.sleepAfterTrack && !c.isPlaying }
        ui {
            c.playList(listOf(ts.last()),false,fixed=true)
        }
        eventually("short track playing") { c.currentId == ids.last() && c.isPlaying }
        ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        eventually("background listen threshold",16000) { c.stats[ids.last()]?.count == 1 }
        ui {
            c.pause()
            c.playList(ts,false,fixed=true)
            c.pause()
            c.seekTo(6100)
        }
        eventually("save playback position") { !c.isPlaying && c.currentId == ids[0] && c.positionMs in 6000L..6600L }
        ui { c.saveState() }
        Thread.sleep(1100)
    }
}

@RunWith(AndroidJUnit4::class)
class RestartDeviceTest: DeviceCheck() {
    @Test fun coldRestart() {
        launch()
        waitLibrary()
        val ts = fixtures()
        eventually("queue and seek restored") { c.queue == ts.map { it.id } && c.positionMs in 5900L..7000L && !c.isPlaying }
        eventually("saved favorites, rules and playlists") {
            ts[0].id in c.allFavorites && "NeuCheckRule" in c.tools.rules() && c.playlists.any { it.name == "NeuCheckList" }
        }
        eventually("background play counted once") { c.stats[ts.last().id]?.count == 1 }
        ui { c.waveFrom(SmartFilter(query="NeuCheck")) }
        eventually("wave playback constrained to test tracks") { c.isPlaying && c.queue.all { id -> ts.any { it.id == id } } }
    }
}
