package com.example.neuplayer

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Тема «Daily Pict»: 3D-устройство в WebView (assets/dailypict). */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility", "JavascriptInterface")
@Composable
fun DailyPictPage(c: PlayerController, page: String, onExtra: (String) -> Unit, onLibrary: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    val library by rememberUpdatedState(onLibrary)
    val context = androidx.compose.ui.platform.LocalContext.current
    val extra by rememberUpdatedState(onExtra)
    val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
    val stream = android.media.AudioManager.STREAM_MUSIC
    val maxVol = am.getStreamMaxVolume(stream)
    key(page) { AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
        WebView(ctx).apply {
            val view = this
            // без этого AndroidView даёт WebView высоту WRAP_CONTENT, страница считает окно нулевой высоты и 3D не видно
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(object {
                @JavascriptInterface
                fun cmd(a: String, v: Float) {
                    view.post {
                        when (a) {
                            "play" -> if (c.isPlaying) c.pause() else c.resume()
                            "next" -> c.next()
                            "prev" -> c.prev()
                            "seek" -> c.seekTo((v * c.durationMs).toLong())
                            "shuffle" -> c.toggleShuffle()
                            "repeat" -> c.cycleRepeat()
                            "fav" -> c.current?.let { c.toggleFav(it) }
                            "lib" -> library()
                            "theme" -> Look.sheetOpen = true
                            "vol" -> am.setStreamVolume(stream, Math.round(v * maxVol), 0)
                            else -> extra(a)
                        }
                    }
                }
            }, "NP")
            // чтобы вращение не перелистывало страницы
            setOnTouchListener { w, _ -> w.parent?.requestDisallowInterceptTouchEvent(true); false }
            loadUrl("file:///android_asset/$page/index.html")
            web = this
        }
    }, onRelease = { it.destroy() }) }
    LaunchedEffect(web) {
        var sent = -1L
        while (true) {
            val t = c.current
            val s = JSONObject()
                .put("title", t?.title ?: "").put("artist", t?.artist ?: "")
                .put("playing", c.isPlaying)
                .put("pos", if (c.durationMs > 0) c.positionMs.toDouble() / c.durationMs else 0.0)
                .put("fav", t != null && t.id in c.favorites)
                .put("vol", am.getStreamVolume(stream).toDouble() / maxVol)
                .put("shuffle", c.shuffle).put("repeat", c.repeat != 0)
            web?.evaluateJavascript("window.np&&np($s)", null)
            // обложка уходит в страницу один раз на трек
            if (page != "dailypict" && t != null && t.id != sent) {
                val art = loadArt(context, t)
                    ?: android.graphics.BitmapFactory.decodeResource(context.resources, RandomCover.playing(t.id))
                if (art != null) {
                    val out = java.io.ByteArrayOutputStream()
                    android.graphics.Bitmap.createScaledBitmap(art, 512, 512, true)
                        .compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
                    val b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                    web?.evaluateJavascript("window.cover?(cover('data:image/jpeg;base64,$b64'),1):0") { r -> if (r == "1") sent = t.id }
                }
            }
            delay(300)
        }
    }
}
