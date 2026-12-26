package app.nocturne.books

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.media.MediaBrowserService
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.nocturne.playback.PlaybackManager

/** Optional platform protocol. Use only the browser root, media IDs and actions offered by the provider.
 * No notification access, service impersonation, session scanning or audio URLs. */
internal class BooksSession(private val context: Context, private val component: ComponentName) {
    companion object {
        @Suppress("DEPRECATION")
        fun discover(context: Context): BooksSession? {
            val intent = Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(YANDEX_BOOKS)
            val service = context.packageManager.queryIntentServices(intent, 0).mapNotNull { it.serviceInfo }
                .firstOrNull { it.packageName == YANDEX_BOOKS && it.exported && it.enabled &&
                    (it.permission.isNullOrBlank() || context.checkSelfPermission(it.permission) == 0) } ?: return null
            return BooksSession(context.applicationContext, ComponentName(service.packageName, service.name))
        }
    }

    private val timer = Handler(Looper.getMainLooper())
    private var browser: MediaBrowser? = null
    private var controller: MediaController? = null
    private val stack = mutableListOf<Pair<String,String>>()
    private var subscription: String? = null
    var heading by mutableStateOf("Медиатека")
        private set
    var status by mutableStateOf("")
        private set
    var books by mutableStateOf<List<MediaBrowser.MediaItem>>(emptyList())
        private set
    var playing by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
        private set
    var actions by mutableLongStateOf(0)
        private set
    private val guard = Runnable { unavailable() }
    private val change = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            playing = state?.state == PlaybackState.STATE_PLAYING
            actions = state?.actions ?: 0L
            if (state?.state == PlaybackState.STATE_ERROR) status = "Откройте книгу в Яндексе и проверьте доступ."
        }
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            title = metadata?.description?.title?.toString().orEmpty()
        }
        override fun onSessionDestroyed() { unavailable() }
    }
    private fun unavailable() {
        disconnect()
        status = "Приложение Яндекса не открыло медиатеку. Проверьте вход или продолжите в самом сервисе."
    }
    private fun waiting() {
        status = "Подключение…"
        timer.removeCallbacks(guard)
        timer.postDelayed(guard, 10000)
    }
    fun connect() {
        disconnect()
        waiting()
        val callback = object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                val client = browser ?: return
                runCatching {
                    val remote = MediaController(context, client.sessionToken)
                    check(remote.packageName == component.packageName)
                    controller = remote
                    remote.registerCallback(change)
                    change.onMetadataChanged(remote.metadata)
                    change.onPlaybackStateChanged(remote.playbackState)
                    stack.add(client.root to "Медиатека")
                    load()
                }.onFailure { unavailable() }
            }
            override fun onConnectionFailed() { unavailable() }
            override fun onConnectionSuspended() { unavailable() }
        }
        runCatching {
            browser = MediaBrowser(context, component, callback, null)
            browser?.connect()
        }.onFailure { unavailable() }
    }
    private fun load() {
        val client = browser ?: return
        val (id, label) = stack.last()
        books = emptyList()
        heading = label
        waiting()
        runCatching {
            subscription?.let { client.unsubscribe(it) }
            subscription = id
            client.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                    if (browser !== client || subscription != parentId) return
                    timer.removeCallbacks(guard)
                    books = children.filter { it.isPlayable || it.isBrowsable }.toList()
                    status = if (books.isEmpty()) "Здесь пока нет доступных книг." else ""
                }
                override fun onError(parentId: String) {
                    if (browser === client && subscription == parentId) unavailable()
                }
            })
        }.onFailure { unavailable() }
    }
    fun open(item: MediaBrowser.MediaItem) {
        if (item !in books) return
        val id = item.mediaId ?: return
        if (item.isBrowsable) {
            if (stack.any { it.first == id }) return
            stack.add(id to (item.description.title?.toString() ?: "Подборка"))
            load()
        } else if (item.isPlayable) control {
            PlaybackManager.pause()
            playFromMediaId(id, null)
        }
    }
    private fun control(command: MediaController.TransportControls.() -> Unit) {
        runCatching { controller?.transportControls?.command() }.onFailure { unavailable() }
    }
    fun toggle() = control {
        if (playing) pause() else { PlaybackManager.pause(); play() }
    }
    fun up(): Boolean {
        if (stack.size < 2) return false
        stack.removeAt(stack.lastIndex)
        load()
        return true
    }
    fun disconnect() {
        timer.removeCallbacks(guard)
        runCatching { controller?.unregisterCallback(change) }
        controller = null
        val old = browser
        browser = null
        runCatching { old?.disconnect() }
        stack.clear()
        subscription = null
        books = emptyList()
        title = ""
        playing = false
        actions = 0
    }
}

@Composable internal fun BooksSessionView(session: BooksSession, external: () -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(session.heading, style = MaterialTheme.typography.titleLarge)
            if (session.status.isNotBlank()) Text(session.status, Modifier.padding(vertical = 12.dp))
            if (session.title.isNotBlank()) {
                val needed = if (session.playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(session.title, Modifier.weight(1f))
                    if ((session.actions and (needed or PlaybackState.ACTION_PLAY_PAUSE)) != 0L) {
                        IconButton(onClick = { session.toggle() }) {
                            InkIcon(if (session.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Пуск или пауза")
                        }
                    }
                }
            }
            TextButton(onClick = external) { Text("Перейти в Яндекс Книги") }
        }
        items(session.books) { entry ->
            Surface(onClick = { session.open(entry) }, shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    InkIcon(if (entry.isBrowsable) Icons.Outlined.Bookmarks else Icons.Outlined.PlayArrow, null)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(entry.description.title?.toString() ?: "Без названия", style = MaterialTheme.typography.titleMedium)
                        entry.description.subtitle?.let { Text(it.toString(), style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
