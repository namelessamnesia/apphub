package app.nocturne.books

import android.net.Uri
import android.webkit.*
import androidx.compose.foundation.layout.*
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
    var pendingBook by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(pendingBook) {
        val id=pendingBook ?: return@LaunchedEffect
        lifecycle.withResumed {
            added(id)
            pendingBook=null
        }
    }
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var request by remember { mutableStateOf<Request?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var view by remember { mutableStateOf<WebView?>(null) }
    fun search(host:String) {
        error=""
        site=host
    }
    fun close() { open=false;site="";request=null;error="";link="" }
    fun start(r:Request) {
        val cookie=if(r.agent!=null && Uri.parse(r.link).host?.let { it==site || it.endsWith(".$site") }==true)
            CookieManager.getInstance().getCookie(r.link) else null
        request=null
        site=""
        error=""
        job=scope.launch {
            val dir=java.io.File(ctx.cacheDir,"fetch-"+java.util.UUID.randomUUID())
            try {
                withContext(Dispatchers.IO) { check(dir.mkdir()) }
                val file=BookDownload.fetch(dir,r.link,r.agent,cookie)
                val voice=ctx.getSharedPreferences("nocturne",0).getInt("book_voice",0)
                val book=BookImport.load(ctx,Uri.fromFile(file),voice,picker::choose)
                if(AppState.demoData)AppState.setDemo(false)
                AppState.books.add(0,book)
                if(!AppState.playing && !AppState.speechBusy)app.nocturne.playback.PlaybackManager.reading(book.id)
                AppState.persistAll()
                close()
                pendingBook=book.id
            } catch(e:CancellationException) { throw e }
            catch(e:ReadProblem) { error=e.message.orEmpty() }
            catch(_:Exception) { error="Загрузка не удалась. Проверьте подключение, адрес и формат книги." }
            finally {
                withContext(NonCancellable+Dispatchers.IO) { dir.deleteRecursively() }
                job=null
            }
        }
    }
    if(open && job==null && site.isEmpty()) {
        AlertDialog(onDismissRequest={close()},title={Text("Поиск и загрузка")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query,{query=it},modifier=Modifier.testTag("book-search"),label={Text("Автор или название")},singleLine=true)
                for(host in listOf("flibusta.is","z-library.sk")) {
                    OutlinedButton(onClick={search(host)},modifier=Modifier.fillMaxWidth(),enabled=query.isNotBlank()) {
                        Text(if(host=="flibusta.is")"Флибуста" else "Z-Library")
                    }
                }
                Text("Поиск откроет сайт. Загружайте книги, на которые у вас есть права.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(link,{link=it},modifier=Modifier.testTag("book-direct"),label={Text("Прямая ссылка HTTPS")},singleLine=true)
                if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={TextButton(enabled=link.isNotBlank(),onClick={
            if(runCatching { BookDownload.url(link) }.isSuccess)request=Request(link.trim())
            else error="Вставьте HTTPS-ссылку на файл."
        }){Text("Скачать")}},dismissButton={TextButton(onClick={close()}){Text("Закрыть")}})
    }
    if(open && site.isNotEmpty()) {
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
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
                            webViewClient=object:WebViewClient() {
                                override fun shouldOverrideUrlLoading(web:WebView,r:WebResourceRequest):Boolean {
                                    val domain=r.url.host.orEmpty()
                                    val ok=r.url.scheme=="https" && (domain==host || domain.endsWith(".$host")) &&
                                        r.url.port in listOf(-1,443) && r.url.userInfo==null
                                    if(!ok && r.isForMainFrame)error="Переход за пределы каталога заблокирован. Используйте прямую ссылку."
                                    return !ok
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
            confirmButton={TextButton(onClick={start(r)}){Text("Скачать и открыть")}},
            dismissButton={TextButton(onClick={request=null}){Text("Отмена")}})
    }
    if(job!=null && !picker.visible)AlertDialog(onDismissRequest={job?.cancel()},
        title={Text("Загружаю книгу…")},text={LinearProgressIndicator(Modifier.fillMaxWidth())},
        confirmButton={TextButton(onClick={job?.cancel()}){Text("Отмена")}})
    return {AppState.showImport=false;open=true}
}
