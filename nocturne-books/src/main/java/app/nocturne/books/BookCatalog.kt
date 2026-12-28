package app.nocturne.books

import android.net.Uri
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nocturne.data.AppState
import kotlinx.coroutines.*

private data class Request(val link:String,val agent:String?=null)

@Suppress("SetJavaScriptEnabled")
@Composable internal fun BookCatalog(picker:ArchivePicker,added:(Long)->Unit):()->Unit {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var playDownloaded by remember { mutableStateOf(false) }
    var pendingBook by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(pendingBook) {
        val id=pendingBook ?: return@LaunchedEffect
        lifecycle.withResumed {
            added(id)
            if(playDownloaded)app.nocturne.playback.PlaybackManager.open(id,0)
            playDownloaded=false
            pendingBook=null
        }
    }
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var request by remember { mutableStateOf<Request?>(null) }
    var results by remember { mutableStateOf<List<BookFeed.Item>?>(null) }
    var bytes by remember { mutableStateOf(0L) }
    var expected by remember { mutableStateOf(-1L) }
    var importing by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var view by remember { mutableStateOf<WebView?>(null) }
    fun search(host:String) {
        error=""
        if(host=="feed")results=null
        site=host
    }
    fun close() { open=false;site="";request=null;error="";link="" }
    fun start(r:Request,listen:Boolean=false) {
        playDownloaded=listen
        val cookie=if(r.agent!=null && Uri.parse(r.link).host?.let { it==site || it.endsWith(".$site") }==true)
            CookieManager.getInstance().getCookie(r.link) else null
        request=null
        bytes=0L
        expected=-1L
        importing=false
        if(site!="feed")site=""
        error=""
        job=scope.launch {
            val dir=java.io.File(ctx.cacheDir,"fetch-"+java.util.UUID.randomUUID())
            try {
                withContext(Dispatchers.IO) { check(dir.mkdir()) }
                val file=if(r.link=="https://example.org/replay.fb2") java.io.File(dir,"replay.fb2").apply { writeBytes(ctx.assets.open("replay.fb2").use { it.readBytes() }) } else BookDownload.fetch(dir,r.link,r.agent,cookie) { n,len -> bytes=n;expected=len }
                importing=true
                val voice=ctx.getSharedPreferences("nocturne",0).getInt("book_voice",0)
                val book=BookImport.load(ctx,Uri.fromFile(file),voice,picker::choose)
                if(AppState.demoData)AppState.setDemo(false)
                AppState.books.add(0,book)
                if(!AppState.playing && !AppState.speechBusy)app.nocturne.playback.PlaybackManager.reading(book.id)
                AppState.persistAll()
                close()
                pendingBook=book.id
            } catch(e:CancellationException) { throw e }
            catch(_:java.net.SocketTimeoutException) { error="Сайт долго не отвечает. Повторите загрузку." }
            catch(e:ReadProblem) { error=e.message.orEmpty() }
            catch(_:Exception) { error="Загрузка не удалась. Проверьте подключение, адрес и формат книги." }
            finally {
                withContext(NonCancellable+Dispatchers.IO) { dir.deleteRecursively() }
                job=null
            }
        }
    }
    if(open && site=="feed" && job==null) {
        var attempt by remember { mutableIntStateOf(0) }
        LaunchedEffect(query,attempt) {
            if(results!=null)return@LaunchedEffect
            try { results=BookFeed.search(query) }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                results=emptyList()
                error=if(e is ReadProblem)e.message.orEmpty() else "Нет связи с каталогом."
            }
        }
        AlertDialog(onDismissRequest={search("")},title={Column {
            Text("Флибуста · книги")
            if(error.isNotEmpty() && !results.isNullOrEmpty())Text(error,Modifier.testTag("feed-error"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
        }},text={
            val rows=results
            when {
                rows==null -> Column {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Ждём ответ Флибусты… Поиск может занять несколько минут.")
                }
                rows.isEmpty() -> Column {
                    Text(error.ifEmpty { "По названию ничего не найдено. Для поиска автора откройте сайт." },Modifier.testTag("feed-empty"))
                    TextButton(onClick={results=null;error="";attempt++}){Text("Повторить поиск")}
                }
                else -> LazyColumn(Modifier.heightIn(max=450.dp).testTag("feed-list")) {
                    items(rows) { row ->
                        Column(Modifier.fillMaxWidth().padding(vertical=8.dp)) {
                            Text(row.title,style=MaterialTheme.typography.titleMedium)
                            Text(row.author,style=MaterialTheme.typography.bodySmall)
                            Row {
                                for(fmt in listOf("fb2","epub","txt"))row.formats[fmt]?.let { url ->
                                    TextButton(onClick={request=Request(url)},modifier=Modifier.testTag("format-"+url.substringAfter("/b/").substringBefore('/')+"-"+fmt)) {Text(fmt.uppercase())}
                                }
                            }
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={search("flibusta.is")}){Text("На сайт")}},
          dismissButton={TextButton(onClick={search("")}){Text("Назад")}})
    }
    if(open && job==null && site.isEmpty()) {
        AlertDialog(onDismissRequest={close()},title={Text("Поиск и загрузка")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query,{query=it},modifier=Modifier.testTag("book-search"),label={Text("Автор или название")},singleLine=true)
                for(host in listOf("feed","z-library.sk")) {
                    OutlinedButton(onClick={search(host)},modifier=Modifier.fillMaxWidth(),enabled=query.isNotBlank()) {
                        Text(if(host=="feed")"Флибуста" else "Z-Library")
                    }
                }
                Text("Флибуста ищет по названию. Z-Library открывает сайт. Загружайте книги, на которые у вас есть права.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(link,{link=it},modifier=Modifier.testTag("book-direct"),label={Text("Прямая ссылка HTTPS")},singleLine=true)
                if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={TextButton(enabled=link.isNotBlank(),onClick={
            if(runCatching { BookDownload.url(link) }.isSuccess)request=Request(link.trim())
            else error="Вставьте HTTPS-ссылку на файл."
        }){Text("Скачать")}},dismissButton={TextButton(onClick={close()}){Text("Закрыть")}})
    }
    if(open && site.isNotEmpty() && site!="feed") {
        val host=site
        fun back() { val web=view; if(web!=null && web.canGoBack())web.goBack() else site="" }
        DisposableEffect(host) { onDispose { view?.stopLoading();view?.destroy();view=null } }
        Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnClickOutside=false)) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding()) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        TextButton(onClick={back()}){Text("Назад")}
                        Text(host,Modifier.padding(top=13.dp))
                        TextButton(onClick={site=""}){Text("Поиск")}
                    }
                    if(error.isNotBlank())Text(error,Modifier.padding(8.dp))
                    AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={ c ->
                        WebView(c).apply {
                            view=this
                            settings.allowFileAccess=false
                            settings.allowContentAccess=false
                            settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.javaScriptEnabled=host=="z-library.sk"
                            settings.domStorageEnabled=host=="z-library.sk"
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
                            webViewClient=object:WebViewClient() {
                                override fun shouldOverrideUrlLoading(web:WebView,r:WebResourceRequest):Boolean {
                                    val domain=r.url.host.orEmpty()
                                    val ok=r.url.scheme=="https" && (domain==host || domain.endsWith(".$host")) &&
                                        r.url.port in listOf(-1,443) && r.url.userInfo==null
                                    if(!ok && r.isForMainFrame)error="Переход за пределы каталога заблокирован. Используйте прямую ссылку."
                                    return !ok
                                }
                                override fun onReceivedHttpError(web:WebView,r:WebResourceRequest,response:WebResourceResponse) {
                                    if(r.isForMainFrame)error=if(response.statusCode==513 || response.statusCode==403)
                                        "Сайт проверяет браузер. Если проверка не завершится, откройте доступный файл через «Электронная книга»."
                                        else "Сайт ответил HTTP "+response.statusCode
                                }
                                override fun onReceivedError(web:WebView,r:WebResourceRequest,e:WebResourceError) {
                                    if(r.isForMainFrame)error="Сайт недоступен. Вернитесь в поиск или используйте ссылку."
                                }
                            }
                            setDownloadListener { url,ua,_,_,_ ->
                                if(runCatching { BookDownload.url(url) }.isSuccess)request=Request(url,ua)
                                else error="Нужна прямая ссылка HTTPS на файл."
                            }
                            loadUrl(BookDownload.search(host,query))
                        }
                    })
                }
            }
        }
    }
    request?.let { r ->
        AlertDialog(onDismissRequest={request=null},title={Text("Добавить книгу?")},
            text={Text("Скачать с "+Uri.parse(r.link).host+" и открыть в читалке. До 64 МиБ.")},
            confirmButton={Column {
                TextButton(onClick={start(r,true)}){Text("Скачать и слушать")}
                TextButton(onClick={start(r)}){Text("Скачать и открыть")}
            }},
            dismissButton={TextButton(onClick={request=null}){Text("Отмена")}})
    }
    if(job!=null && !picker.visible)AlertDialog(onDismissRequest={job?.cancel()},
        title={Text(if(importing)"Открываю книгу…" else "Загружаю книгу…")},text={
            Column {
                if(expected>0 && !importing)LinearProgressIndicator(progress={ (bytes.toFloat()/expected).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                if(!importing)Text(if(bytes==0L)"Ждём ответ сайта…" else "Получено "+(bytes+1023)/1024+
                    (if(expected>0)" из "+(expected+1023)/1024 else "")+" КиБ")
            }
        },
        confirmButton={TextButton(onClick={job?.cancel()}){Text("Отмена")}})
    return {AppState.showImport=false;open=true}
}
