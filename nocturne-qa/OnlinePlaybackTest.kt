package app.nocturne.books

import android.Manifest
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.nocturne.MainActivity
import org.json.JSONArray
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Optional, live, foreground smoke test on a blank CI emulator. No video, page dumps or cookies are saved. */
@RunWith(AndroidJUnit4::class)
class OnlinePlaybackTest {
    @get:Rule val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val device = UiDevice.getInstance(inst)
    private val id = "jNQXAC9IVRw"
    private fun record(value:String) {
        val dir=File(ctx.getExternalFilesDir(null),"qa").apply {mkdirs()}
        File(dir,"youtube-status.txt").writeText(value)
        Log.i("OnlineTest",value)
    }
    private fun row() = JSONArray(ctx.getSharedPreferences("yt-shelf",0).getString("books","[]"))
        .let { a-> (0 until a.length()).map {a.getJSONObject(it)}.first {it.getString("id")==id} }
    private fun rejection():String? {
        return when {
            device.hasObject(By.textContains("Встраивание недоступно")) -> "PLAYER_REJECTED"
            device.hasObject(By.textContains("Плеер не загрузился")) -> "LOAD_TIMEOUT"
            device.hasObject(By.textContains("confirm you’re not a bot")) -> "SIGN_IN_REQUIRED"
            device.hasObject(By.textContains("video is unavailable")) -> "VIDEO_UNAVAILABLE"
            else -> null
        }
    }
    @Test fun liveYoutube() {
        ctx.getSharedPreferences("nocturne",0).edit().putBoolean("seen",true).putBoolean("ink-tip",true).apply()
        val i=Intent(ctx,MainActivity::class.java).apply {
            action=Intent.ACTION_SEND
            type="text/plain"
            putExtra(Intent.EXTRA_TEXT,"https://youtu.be/$id?t=2")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.startActivity(Intent(i).apply { flags=Intent.FLAG_ACTIVITY_SINGLE_TOP })
            }
            checkNotNull(device.wait(Until.findObject(By.text("На полку · 0:02")),15000)).click()
            checkNotNull(device.wait(Until.findObject(By.textContains(id)),6000)).click()
            checkNotNull(device.wait(Until.findObject(By.text("Открыть в YouTube")),12000))
            check(row().getInt("s")==2)
            SystemClock.sleep(8500)
            rejection()?.let {why->record("BLOCKED $why");return}
            val player=device.wait(Until.findObject(By.clazz("android.webkit.WebView")),4000)
            if(player==null){record("BLOCKED WEBVIEW_NOT_VISIBLE");return}
            val bounds=player.visibleBounds
            check(bounds.width()>0 && bounds.height()>0)
            // A single tap, as a reader would use, on the visible official player.
            device.click(bounds.centerX(),bounds.centerY())
            val times=mutableListOf<Int>()
            repeat(22) {
                SystemClock.sleep(1100)
                rejection()?.let {why->record("BLOCKED $why");return}
                val r=row()
                val pos=r.getInt("s")
                if(pos!=times.lastOrNull())times.add(pos)
                if(r.getInt("d")>0 && pos>=6 && times.size>=3) {
                    checkNotNull(device.wait(Until.findObject(By.text("Закладка")),2500)).click()
                    SystemClock.sleep(600)
                    check(row().getJSONArray("marks").length()==1)
                    checkNotNull(device.wait(Until.findObject(By.desc("Закрыть полку")),4500)).click()
                    SystemClock.sleep(600)
                    val saved=row().getInt("s")
                    check(saved>=6)
                    record("PASS liveClock=$times duration=${r.getInt("d")} saved=$saved bookmarks=1")
                    return
                }
            }
            val status=when {
                device.hasObject(By.textContains("Sign in")) -> "SIGN_IN"
                device.hasObject(By.textContains("Ошибка")) -> "PLAYER_ERROR"
                else -> "NO_CLOCK"
            }
            record("BLOCKED $status positions=$times duration=${row().getInt("d")}")
        }
    }
}
