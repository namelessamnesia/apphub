package com.example.neuplayer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var ctrl: PlayerController
    private var granted by mutableStateOf(false)
    private var requestedAudio = false

    override fun onResume() {
        super.onResume()
        val allowed = audioGranted()
        if (allowed != granted) {
            granted = allowed
            if (allowed) ctrl.rescan() else ctrl.withoutLibrary()
        }
    }

    private fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun audioGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, audioPermission()) == PackageManager.PERMISSION_GRANTED

    private fun permsToAsk(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33)
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        Look.load(applicationContext) // тема и шрифт — до первого кадра
        // пока идёт скачивание, контроллер переживает закрытие экрана
        ctrl = PlayerController.obtain(applicationContext)
        ctrl.connect()
        handleShare(intent)

        granted = audioGranted()
        setContent {
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                requestedAudio = true
                if (audioGranted()) {
                    if (!granted) ctrl.rescan()
                    granted = true
                } else {
                    granted = false
                    ctrl.withoutLibrary()
                }
            }
            LaunchedEffect(Unit) {
                if (granted) ctrl.rescan() else if (ctrl.onlineOnly) ctrl.withoutLibrary() else launcher.launch(permsToAsk())
            }
            NeuTheme {
                ScreenFxHost {
                    App(ctrl, granted) {
                        if (requestedAudio && !shouldShowRequestPermissionRationale(audioPermission())) {
                            val settings = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package",packageName,null))
                            if (settings.resolveActivity(packageManager) != null) startActivity(settings)
                            else launcher.launch(permsToAsk())
                        } else launcher.launch(permsToAsk())
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    /** Ссылка из «Поделиться» (YouTube, SoundCloud): открывает окно скачивания и сразу качает. */
    private fun handleShare(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true) {
            val t = i.getStringExtra(Intent.EXTRA_TEXT)
            if (!t.isNullOrBlank() && LinkDownload.extractUrl(t) != null) {
                // Spotify, Apple Music, Deezer, Яндекс Музыку не скачать: из них собирается онлайн-плейлист
                if (PlaylistImport.isForeign(t)) ctrl.incomingImport = t else ctrl.incomingLink = t
            }
        }
    }

    override fun onStop() {
        ctrl.saveState()
        super.onStop()
    }

    override fun onDestroy() {
        ctrl.release()
        super.onDestroy()
    }
}
