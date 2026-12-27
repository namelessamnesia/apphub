package app.nocturne.books

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nocturne.playback.PlaybackManager
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun OnlineBooksRow(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { VideoShelf.show() }, modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)) {
            InkIcon(Icons.Outlined.SmartDisplay, "Книги с YouTube", Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text("YouTube")
        }
        FilledTonalButton(onClick = { YandexShelf.show() }, modifier = Modifier.weight(1.18f),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)) {
            InkIcon(Icons.Outlined.Headphones, null, Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text("Яндекс Книги")
        }
    }
}

internal const val YANDEX_BOOKS = "ru.plus.bookmate"

internal fun yandexPage(url: String): Intent {
    val page = YandexLink.parse(url)?.url
        ?: listOf(YandexLink.RU, YandexLink.KZ).flatMap { listOf(YandexLink.home(it),YandexLink.catalogue(it)) }
            .firstOrNull { it == url }
    require(page == url)
    return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
}

/** The external app and the user's browser own all sign-in, billing and playback. */
private fun Context.openBooks(url: String, native: Boolean, home: Boolean = false): Boolean {
    val page = yandexPage(url)
    fun start(i: Intent) = runCatching { startActivity(i); true }.getOrDefault(false)
    fun openApp(): Boolean {
        if (home && packageManager.getLaunchIntentForPackage(YANDEX_BOOKS)?.let(::start) == true) return true
        return start(Intent(page).setPackage(YANDEX_BOOKS))
    }
    fun openWeb(): Boolean = runCatching {
        // Pin to the default browser when available, even if the OS handles book links with the app.
        val browser = CustomTabsClient.getPackageName(this, emptyList<String>())
        val tab = CustomTabsIntent.Builder().setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON).build()
        if (browser != null) tab.intent.setPackage(browser)
        tab.launchUrl(this, requireNotNull(page.data))
        true
    }.getOrDefault(false)
    val launched = (native && openApp()) || openWeb() || start(page)
    if (launched) PlaybackManager.pause()
    else Toast.makeText(this, "Установите Яндекс Книги или браузер", Toast.LENGTH_LONG).show()
    return launched
}

private data class SavedBook(val link: YandexLink, val name: String, val note: String) {
    val title get() = name.ifBlank { link.fallback }
    fun json() = JSONObject().put("url",link.url).put("name",name).put("note",note)
}

object YandexShelf {
    private var input by mutableStateOf<String?>(null)
    fun show(shared: String = "") {
        VideoShelf.close()
        input = YandexLink.parse(shared)?.url.orEmpty()
    }
    fun close() { input = null }

    @Composable fun Host() {
        val shared = input ?: return
        key(shared) {
            Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Shelf(shared)
                }
            }
        }
    }

    private fun read(raw: String?): List<SavedBook> {
        val a = runCatching { JSONArray(raw ?: "[]") }.getOrNull() ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val obj = a.optJSONObject(i) ?: return@mapNotNull null
            val link = YandexLink.parse(obj.optString("url")) ?: return@mapNotNull null
            SavedBook(link, obj.optString("name").take(150), obj.optString("note").take(250))
        }.distinctBy { it.link.key }
    }

    @Composable private fun Shelf(shared: String) {
        val ctx = LocalContext.current
        val focus = LocalFocusManager.current
        val prefs = remember { ctx.getSharedPreferences("yandex-shelf", 0) }
        var books by remember { mutableStateOf(read(prefs.getString("books", null))) }
        var last by remember { mutableStateOf(prefs.getString("last", null)) }
        var native by remember { mutableStateOf(prefs.getBoolean("native", true)) }
        var kz by remember { mutableStateOf(prefs.getBoolean("kz", false)) }
        val site = if (kz) YandexLink.KZ else YandexLink.RU
        var url by remember { mutableStateOf(shared) }
        val parsed = remember(url) { YandexLink.parse(url) }
        val existing = books.find { it.link.key == parsed?.key }
        var title by remember(parsed?.key) { mutableStateOf(existing?.name.orEmpty()) }
        var remove by remember { mutableStateOf<SavedBook?>(null) }
        var edit by remember { mutableStateOf<SavedBook?>(null) }
        var app by remember { mutableStateOf(false) }
        var media by remember { mutableStateOf<BooksSession?>(null) }
        var browse by remember { mutableStateOf(false) }
        LifecycleResumeEffect(Unit) {
            app = ctx.packageManager.getLaunchIntentForPackage(YANDEX_BOOKS) != null
            media = BooksSession.discover(ctx)
            onPauseOrDispose { media?.disconnect(); media = null; browse = false }
        }
        fun save(items: List<SavedBook>, latest: String? = last) {
            books = items
            last = latest
            prefs.edit().putString("books", JSONArray(items.map { it.json() }).toString())
                .putString("last", latest).apply()
        }
        fun launch(item: SavedBook) {
            if (ctx.openBooks(item.link.url, app && native))
                save(listOf(item) + books.filterNot { it.link.key == item.link.key }, item.link.key)
        }
        fun add(alsoOpen: Boolean) {
            val link = parsed ?: return
            val book = SavedBook(link, title.trim().ifBlank { existing?.name.orEmpty() }, existing?.note.orEmpty())
            save(listOf(book) + books.filterNot { it.link.key == link.key })
            focus.clearFocus()
            url = ""
            if (alsoOpen) launch(book)
        }
        fun back() {
            if (browse && media?.up() != true) {
                media?.disconnect()
                browse = false
            } else if (!browse) close()
        }
        BackHandler { back() }
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ back() }) { InkIcon(if (browse) Icons.Outlined.ChevronLeft else Icons.Outlined.Close,
                    if (browse) "Назад" else "Закрыть Яндекс Книги") }
                Text("Яндекс Книги", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (theatre) MaskPair(Modifier.size(48.dp), 1)
            }
            val active = media
            if (browse && active != null) {
                BooksSessionView(active) {
                    active.disconnect()
                    browse = false
                    ctx.openBooks(YandexLink.home(site), app && native, home = true)
                }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("Слушать с Яндекс ID", style = MaterialTheme.typography.titleLarge)
                            Text("Войдите в Яндекс и выберите «Мои книги». Подпиской и позицией в книге управляет Яндекс.",
                                style = MaterialTheme.typography.bodyMedium)
                            if (app) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(true to "Приложение", false to "Браузер").forEach { (value, name) ->
                                        FilterChip(selected = value == native, onClick = {
                                            native = value
                                            prefs.edit().putBoolean("native", native).apply()
                                        }, label = { Text(name) })
                                    }
                                }
                            }
                            Button(onClick = { ctx.openBooks(YandexLink.home(site), app && native, home = true) },
                                modifier = Modifier.fillMaxWidth()) {
                                InkIcon(Icons.Outlined.Headphones, null)
                                Spacer(Modifier.width(9.dp))
                                Text(if (app && native) "Открыть приложение" else "Открыть сайт Яндекса")
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { ctx.openBooks(YandexLink.catalogue(site), app && native) },
                                    modifier = Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
                                    Text("Каталог аудиокниг")
                                }
                                TextButton(onClick = {
                                    kz = !kz
                                    prefs.edit().putBoolean("kz", kz).apply()
                                }) { Text(if (kz) "Сайт · KZ" else "Сайт · RU") }
                            }
                            if (active != null) OutlinedButton(onClick = { active.connect(); browse = true },
                                modifier = Modifier.fillMaxWidth()) { Text("Открыть медиатеку здесь") }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Мои ссылки · ${books.size}", style = MaterialTheme.typography.titleLarge)
                        Text("В Яндекс Книгах нажмите «Поделиться» → Nocturne или вставьте ссылку. Эти карточки видны только в Nocturne.",
                            style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(url, { url = it.take(4096) }, modifier = Modifier.fillMaxWidth().testTag("yandex-url"),
                            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                            keyboardActions=KeyboardActions(onDone={ focus.clearFocus() }),
                            label = { Text("Ссылка на книгу или полку") }, singleLine = true,
                            isError = url.isNotBlank() && parsed == null,
                            trailingIcon = { if (url.isNotBlank()) IconButton({ url = "" }) {
                                InkIcon(Icons.Outlined.Clear, "Очистить")
                            } })
                        if (parsed != null) {
                            OutlinedTextField(title, { title = it.take(150) }, modifier = Modifier.fillMaxWidth(),
                                label = { Text("Название по желанию") }, singleLine = true,
                                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                                keyboardActions=KeyboardActions(onDone={ add(false) }))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { add(false) }, modifier = Modifier.weight(1f)) {
                                    Text(if (existing == null) "Сохранить" else "Обновить")
                                }
                                Button(onClick = { add(true) }, modifier = Modifier.weight(1f)) {
                                    Text(if (parsed.section == "audio") "Слушать" else "Открыть")
                                }
                            }
                        } else if (url.isNotBlank()) {
                            Text("Нужна прямая ссылка на аудиокнигу, книгу или полку с books.yandex.ru или books.yandex.kz.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                items(books, key = { it.link.key }) { book ->
                    Surface(onClick = { launch(book) }, shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                            InkIcon(if (book.link.section == "audio") Icons.Outlined.Headphones else Icons.Outlined.Bookmarks,
                                "Открыть в Яндекс Книгах", Modifier.size(32.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(if (book.link.key == last) "Открывали последней" else book.link.kind,
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(book.title, style = MaterialTheme.typography.titleMedium,
                                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                                if (book.note.isNotBlank()) Text(book.note, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton({ edit = book }) { InkIcon(Icons.Outlined.Edit, "Название и заметка") }
                            IconButton({ remove = book }) { InkIcon(Icons.Outlined.DeleteOutline, "Убрать ссылку") }
                        }
                    }
                }
            }
        }
        edit?.let { item ->
            var name by rememberSaveable(item.link.key) { mutableStateOf(item.name) }
            var note by rememberSaveable(item.link.key) { mutableStateOf(item.note) }
            AlertDialog(onDismissRequest = { edit = null }, title = { Text("Моя карточка") },
                text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(150) }, modifier=Modifier.testTag("yandex-name"), label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(note, { note = it.take(250) }, modifier=Modifier.testTag("yandex-note"), label = { Text("Заметка или время") }, maxLines = 4)
                } },
                confirmButton = { TextButton({
                    save(books.map { if (it == item) it.copy(name = name.trim(), note = note.trim()) else it })
                    edit = null
                }) { Text("Готово") } },
                dismissButton = { TextButton({ edit = null }) { Text("Отмена") } })
        }
        remove?.let { item ->
            AlertDialog(onDismissRequest = { remove = null }, title = { Text("Убрать из Nocturne?") },
                text = { Text("Ссылка и заметка будут удалены. Книга останется в вашем аккаунте Яндекса.") },
                confirmButton = { TextButton({
                    save(books - item, last?.takeUnless { it == item.link.key })
                    remove = null
                }) { Text("Убрать") } },
                dismissButton = { TextButton({ remove = null }) { Text("Отмена") } })
        }
    }
}
