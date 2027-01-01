package com.example.neuplayer

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONObject

const val ASCII_MOUNT = "asciimount"
const val ASCII_TENNIS = "asciitennis"

const val ASCII_RUN = "asciirun"
const val GLASS_BOX = "glassbox"
const val TECHNO_LAB = "technolab"

fun isAsciiStage(fx: String) = fx == ASCII_MOUNT || fx == ASCII_TENNIS || fx == ASCII_RUN || fx == GLASS_BOX || fx == TECHNO_LAB

/** Тема «ASCII · гора и ястреб»: весь экран плеера в assets/asciimount. Без обложки, дорожки и громкости. */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface", "ClickableViewAccessibility")
@Composable
fun AsciiMountStage(c: PlayerController, modifier: Modifier = Modifier, onCmd: (String) -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    val act by rememberUpdatedState(onCmd)
    // бегун временно включает встроенные эффекты экрана; при выходе возвращается выбранный пользователем
    var boxOpen by remember { mutableStateOf(false) }
    val userFx = remember { Look.screenFx }
    DisposableEffect(Unit) { onDispose { Look.tempScreenFx(userFx); AudioFx.muffle(false) } }
    // темп текущего трека для синтезатора и драм-машины
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val track = c.current
    LaunchedEffect(web, track?.id, Look.colors.fx) {
        if (Look.colors.fx != TECHNO_LAB || track == null || c.radio != null) return@LaunchedEffect
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BeatDetect.detect(appCtx, track) }
        delay(600)
        if (found != null) web?.evaluateJavascript("window.beat&&beat(${found.first},${found.second})", null)
    }
    key(Look.colors.fx) { AndroidView(modifier = modifier, factory = { ctx ->
        WebView(ctx).apply {
            val view = this
            // без этого AndroidView даёт WebView высоту WRAP_CONTENT, страница считает окно нулевой высоты и игры не видно
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = true
            addJavascriptInterface(object {
                @JavascriptInterface
                fun cmd(a: String) {
                    view.post {
                        when {
                            a.startsWith("fx:") -> Look.tempScreenFx(ScreenFx.values().firstOrNull { it.key == a.drop(3) } ?: userFx)
                            a.startsWith("open:") -> boxOpen = a == "open:1"
                            a.startsWith("track:") -> c.tracks.firstOrNull { it.id == a.drop(6).toLongOrNull() }?.let { c.play(it, c.tracks) }
                            a.startsWith("seek:") -> a.drop(5).toFloatOrNull()?.let { c.seekTo((it * c.durationMs).toLong()) }
                            else -> act(a)
                        }
                    }
                }
            }, "NP")
            setOnTouchListener { w, _ -> w.parent?.requestDisallowInterceptTouchEvent(true); false }
            loadUrl("file:///android_asset/${Look.colors.fx}/index.html")
            web = this
        }
    }, onRelease = { it.destroy() }) }
    LaunchedEffect(web) {
        var sent = -1
        while (true) {
            // колонка в закрытом кубе звучит глухо, пока экран игры виден
            AudioFx.muffle(Look.colors.fx == GLASS_BOX && !boxOpen && web?.windowVisibility == android.view.View.VISIBLE)
            if (Look.colors.fx == ASCII_RUN && sent != c.tracks.size) {
                val list = org.json.JSONArray()
                // id строкой: большие числа в JS теряют точность
                c.tracks.forEach { list.put(org.json.JSONArray().put(it.id.toString()).put(it.title)) }
                web?.evaluateJavascript("window.lib?(lib($list),1):0") { r -> if (r == "1") sent = c.tracks.size }
            }
            val t = c.current
            val radio = c.radio
            val w = c.web
            val s = JSONObject()
                .put("title", radio?.let { it.song ?: it.station } ?: w?.title ?: t?.title ?: "—")
                .put("artist", radio?.station ?: w?.artist ?: t?.artist ?: "")
                .put("pos", c.positionMs)
                .put("dur", c.durationMs)
                .put("playing", c.isPlaying)
                .put("canFav", radio == null && t != null)
                .put("fav", t != null && t.id in c.favorites)
                .put("shuffle", c.shuffle)
                .put("repeat", when (c.repeat) { 1 -> 1; 2 -> 2; else -> 0 })
            web?.evaluateJavascript("window.np&&np($s)", null)
            delay(250)
        }
    }
}
