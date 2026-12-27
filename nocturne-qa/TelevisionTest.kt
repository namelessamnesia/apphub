package app.nocturne.books

import android.Manifest
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.*
import app.nocturne.MainActivity
import app.nocturne.data.AppState
import app.nocturne.data.LibraryStore
import app.nocturne.playback.PlaybackManager
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

/** A landscape Android fixture launched via the real leanback entry point. Only remote keys. */
@RunWith(AndroidJUnit4::class)
class TelevisionTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun expectText(value:String) {
        compose.waitUntil(timeoutMillis=12000) {
            compose.onAllNodesWithText(value,substring=true,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()
        }
    }
    @get:Rule val permission:GrantPermissionRule=GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    @Test fun dpad() {
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val d=UiDevice.getInstance(inst)
        val file=File(ctx.cacheDir,"Вечер.fb2")
        file.writeText("""<FictionBook><description><title-info><book-title>Тёплый вечер</book-title>
            <author><first-name>Анна</first-name><last-name>Белова</last-name></author></title-info></description>
            <body><section><title><p>Маяк</p></title><p>У старого маяка зажглись огни.</p></section>
            <section><title><p>Волны</p></title><p>Прибой коснулся песка, и мы пошли вдоль берега.</p></section></body></FictionBook>""")
        val book=runBlocking { BookImport.load(ctx,Uri.fromFile(file),15) }
        LibraryStore.saveBooks(ctx,listOf(book))
        ctx.getSharedPreferences("nocturne",0).edit().putLong("current",book.id).putBoolean("seen",true).apply()
        ctx.getSharedPreferences("speech-terms",0).edit().putBoolean("speech-14",true).apply()
        val folder=File(ctx.getExternalFilesDir(null),"qa").apply {mkdirs()}
        fun shot(label:String) {
            SystemClock.sleep(600)
            val bitmap=inst.uiAutomation.takeScreenshot()
            File(folder,"tv-$label.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setPackage(ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        check(ctx.packageManager.queryIntentActivities(intent,0).any { it.activityInfo.packageName==ctx.packageName })
        intent.setClass(ctx,MainActivity::class.java)
        try {
            d.setOrientationLeft()
            // Phone emulator starts in touch mode. A TV has a hardware D-pad.
            d.pressDPadDown()
            d.waitForIdle(2000)
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                check(d.wait(Until.hasObject(By.text("Все разделы")),15000))
                shot("shelf")
                d.pressDPadRight()
                d.waitForIdle(2000)
                if(d.hasObject(By.text("Тёплый вечер").focused(true))) {
                    d.pressDPadRight()
                    d.waitForIdle(2000)
                }
                if(d.hasObject(By.text("Озвучить").focused(true)))d.pressDPadRight()
                d.pressDPadCenter()
                shot("reader")
                expectText("У старого маяка")
                d.pressDPadRight()
                shot("next")
                scenario.onActivity { check(AppState.currentBook?.chapterIndexAt(AppState.currentBook!!.positionSec)==1) { "TV did not advance to the second chapter" } }
                expectText("Прибой коснулся")
                d.pressDPadLeft()
                expectText("У старого маяка")
                d.pressDPadCenter()
                expectText("Пауза")
                d.pressBack()
                compose.waitForIdle()
                shot("return")
                expectText("Все разделы")
                scenario.onActivity { PlaybackManager.pause(); PlaybackManager.invalidate(book.id) }
            }
        } finally { d.setOrientationNatural(); d.unfreezeRotation() }
    }
}
