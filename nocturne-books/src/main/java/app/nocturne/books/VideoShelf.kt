package app.nocturne.books

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nocturne.playback.PlaybackManager
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private data class Episode(val id:String,val title:String,val second:Int=0,val duration:Int=0,
    val marks:List<Int> = emptyList(),val custom:Boolean=false) {
    fun watch()=VideoLink(id,second).watch()
    fun json()=JSONObject().put("id",id).put("name",title).put("s",second).put("d",duration)
        .put("marks",JSONArray(marks)).put("named",custom)
}

/** A local shelf of pointers. Never store the watch URL, share parameters or stream data. */
object VideoShelf {
    private var request by mutableStateOf<String?>(null)
    fun close() { request=null }
    fun show(shared:String="") { YandexShelf.close(); request=shared.take(4096) }
    fun share(i: Intent?) {
        if(i?.action!=Intent.ACTION_SEND || i.type!="text/plain")return
        val text=i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.take(4096)?.toString().orEmpty()
        // Keep the routing identity intact for ActivityScenario and Android's singleTop delivery.
        i.removeExtra(Intent.EXTRA_TEXT)
        if(text.isBlank())return
        val book=YandexLink.parse(text)
        if(book!=null) YandexShelf.show(book.url) else show(VideoLink.parse(text)?.watch().orEmpty())
    }
    private fun load(ctx:Context):List<Episode> {
        val array=runCatching {JSONArray(ctx.getSharedPreferences("yt-shelf",0).getString("books","[]"))}.getOrNull()?:return emptyList()
        return (0 until array.length()).mapNotNull {i->
            val o=array.optJSONObject(i)?:return@mapNotNull null
            val id=o.optString("id").takeIf(VideoLink::validId)?:return@mapNotNull null
            val m=o.optJSONArray("marks")?:JSONArray()
            Episode(id,o.optString("name").take(150),o.optInt("s").coerceIn(0,VideoLink.MAX),
                o.optInt("d").coerceIn(0,VideoLink.MAX),
                (0 until m.length()).map {m.optInt(it)}.filter {it in 0..VideoLink.MAX},o.optBoolean("named"))
        }
    }

    @Composable fun Host() {
        val input=request ?:return
        val ctx=LocalContext.current
        key(input) {
            var list by remember { mutableStateOf(load(ctx)) }
            var selected by rememberSaveable {mutableStateOf<String?>(null)}
            var link by rememberSaveable {mutableStateOf(input)}
            var title by rememberSaveable {mutableStateOf("")}
            var delete by remember {mutableStateOf<Episode?>(null)}
            val current=list.find { it.id==selected }
            fun save(items:List<Episode>) {
                list=items
                ctx.getSharedPreferences("yt-shelf",0).edit().putString("books",JSONArray(items.map {it.json()}).toString()).apply()
            }
            fun put(item:Episode) {save(listOf(item)+list.filterNot {it.id==item.id})}
            fun back() { if(selected!=null)selected=null else request=null }
            Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
                BackHandler {back()}
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                    Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                            IconButton(onClick={back()}) {InkIcon(Icons.Outlined.Close,"Закрыть полку")}
                            Text("Книги с YouTube",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                            if(theatre) MaskPair(Modifier.size(48.dp),2)
                        }
                        if(current!=null) {
                            key(current.id) {
                                VideoPlayer(current){new-> if(selected==new.id)put(new)}
                            }
                        } else {
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=24.dp)) {
                                item {
                                    val parsed=remember(link){ VideoLink.parse(link) }
                                    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                        Text("Вставьте ссылку на видео или выберите Nocturne в меню «Поделиться» на YouTube.",
                                            style=MaterialTheme.typography.bodyMedium)
                                        OutlinedTextField(link,{link=it.take(4096)},label={Text("Ссылка на видео")},modifier=Modifier.fillMaxWidth(),
                                            singleLine=true,isError=link.isNotBlank() && parsed==null,
                                            trailingIcon={if(link.isNotBlank()) IconButton({link=""}){InkIcon(Icons.Outlined.Clear,"Очистить")}})
                                        if(link.isNotBlank() && parsed==null)
                                            Text("Нужна ссылка на отдельное видео с youtube.com или youtu.be.",color=MaterialTheme.colorScheme.error)
                                        if(parsed!=null) {
                                            val exists=list.find {it.id==parsed.id}
                                            OutlinedTextField(title,{title=it.take(150)},label={Text("Название по желанию")},singleLine=true,
                                                modifier=Modifier.fillMaxWidth())
                                            Button(onClick={
                                                val old=exists?:Episode(parsed.id,"Видео · "+parsed.id)
                                                put(old.copy(title=title.trim().ifBlank {old.title},custom=old.custom || title.isNotBlank(),
                                                    second=parsed.start.takeIf {it>0}?:old.second))
                                                title="";link=""
                                            },modifier=Modifier.fillMaxWidth()) {
                                                Text(if(exists!=null)"Обновить на полке" else "На полку · "+videoTime(parsed.start))
                                            }
                                        }
                                        Text("Позиция и закладки хранятся здесь. При открытии видео подключается YouTube. Для просмотра нужен интернет.",
                                            color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                                        HorizontalDivider()
                                        Text("Моя полка · ${list.size}",style=MaterialTheme.typography.titleLarge)
                                    }
                                }
                                items(list,key={it.id}) {item ->
                                    Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=RoundedCornerShape(20.dp),
                                        onClick={ PlaybackManager.pause(); selected=item.id }) {
                                        Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                                            InkIcon(Icons.Outlined.PlayCircle,"Открыть видео",Modifier.size(40.dp))
                                            Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                                                Text(item.title,style=MaterialTheme.typography.titleMedium,maxLines=3,overflow=TextOverflow.Ellipsis)
                                                Text("${videoTime(item.second)}"+(if(item.duration>0)" / ${videoTime(item.duration)}" else "")+
                                                    "   ·   Закладки ${item.marks.size}",style=MaterialTheme.typography.bodySmall)
                                                if(item.duration>0) LinearProgressIndicator(progress={ (item.second.toFloat()/item.duration).coerceIn(0f,1f) },
                                                    modifier=Modifier.fillMaxWidth().padding(top=8.dp))
                                            }
                                            IconButton({delete=item}) {InkIcon(Icons.Outlined.DeleteOutline,"Убрать с полки")}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            delete?.let {item-> AlertDialog(onDismissRequest={delete=null},title={Text("Убрать с полки?")},
                text={Text("Позиция и закладки для «${item.title}» будут удалены из Nocturne.")},
                confirmButton={TextButton(onClick={save(list.filterNot {it.id==item.id});delete=null}){Text("Убрать")}},
                dismissButton={TextButton(onClick={delete=null}){Text("Отмена")}}) }
        }
    }
}

private fun openInYoutube(ctx:Context,url:String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure {Toast.makeText(ctx,"Не удалось открыть YouTube",Toast.LENGTH_SHORT).show()}
}

@SuppressLint("SetJavaScriptEnabled")
@Composable private fun VideoPlayer(item:Episode, update:(Episode)->Unit) {
    val ctx=LocalContext.current
    val latest by rememberUpdatedState(item)
    val save by rememberUpdatedState(update)
    var view by remember {mutableStateOf<WebView?>(null)}
    var active by remember {mutableStateOf(false)}
    var errorCode by remember { mutableIntStateOf(0) }
    var ready by remember {mutableStateOf(false)}
    var stamp by rememberSaveable {mutableStateOf("")}
    LifecycleResumeEffect(Unit) {
        active=true
        onPauseOrDispose {
            active=false
            view?.apply { evaluateJavascript("if(window.p&&p.pauseVideo)p.pauseVideo()",null); onPause() }
            view=null
            ready=false
        }
    }
    LaunchedEffect(view,active,ready) {
        val current=view?:return@LaunchedEffect
        if(!active || ready)return@LaunchedEffect
        delay(20000)
        if(current===view && active && !ready && errorCode==0)errorCode=-1
    }
    LaunchedEffect(view,active) {
        val current=view?:return@LaunchedEffect
        if(!active)return@LaunchedEffect
        while(true) {
            delay(1250)
            current.evaluateJavascript("window.statusBook ? statusBook() : null") { raw->
                if(current!==view || !active) return@evaluateJavascript
                val js=runCatching {JSONArray(raw)}.getOrNull() ?: return@evaluateJavascript
                if(js.optInt(0)<0) {errorCode=-js.optInt(0);ready=false;return@evaluateJavascript}
                val state=js.optInt(0)
                if(state==0)return@evaluateJavascript
                ready=true
                val second=if(state==2) js.optInt(1).coerceIn(0,VideoLink.MAX) else latest.second
                val duration=js.optInt(2).takeIf {it in 1..VideoLink.MAX}?:latest.duration
                val title=js.optString(3).take(150).takeIf {it.isNotBlank() && !latest.custom}?:latest.title
                val next=latest.copy(second=second,duration=duration,title=title)
                if(next!=latest) save(next)
            }
        }
    }
    // Never pass user-provided HTML or a Java/Kotlin bridge into the iframe.
    if(active && errorCode==0) {
        AndroidView(factory={ context->
            val origin="https://${context.packageName}"
            WebView(context).apply {
                settings.javaScriptEnabled=true
                settings.domStorageEnabled=true
                settings.allowFileAccess=false
                settings.allowContentAccess=false
                settings.mediaPlaybackRequiresUserGesture=true
                webViewClient=object:WebViewClient() {
                    override fun shouldOverrideUrlLoading(v:WebView,request:WebResourceRequest):Boolean {
                        if(!request.isForMainFrame)return false
                        if(request.hasGesture() && request.url.scheme=="https")openInYoutube(ctx,request.url.toString())
                        return true
                    }
                }
                val html="""<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
                    <meta name="referrer" content="strict-origin-when-cross-origin">
                    <style>body,html,#player{height:100%;width:100%;padding:0;margin:0;background:black;overflow:hidden}</style>
                    </head><body><div id="player"></div><script>
                    var p,signal=0;
                    function onYouTubeIframeAPIReady(){
                      p=new YT.Player('player',{width:'100%',height:'100%',videoId:'${item.id}',
                        playerVars:{playsinline:1,controls:1,autoplay:0,start:${item.second},origin:'$origin'},
                        events:{onReady:()=>{if(signal===0)signal=1;},onError:e=>signal=-Math.abs(Number(e.data)||1),
                          onStateChange:e=>{if(e.data===1 && signal>=0)signal=2;}}});
                    }
                    function statusBook(){
                      if(signal<=0)return [signal];
                      return [signal,Math.floor(p.getCurrentTime()),Math.floor(p.getDuration()),p.getVideoData ? (p.getVideoData().title||'') : ''];
                    }
                    </script><script src="https://www.youtube.com/iframe_api"></script></body></html>"""
                loadDataWithBaseURL("$origin/",html,"text/html","UTF-8",null)
                view=this
            }
        },modifier=Modifier.fillMaxWidth().heightIn(min=200.dp,max=260.dp).aspectRatio(16f/9),
            onReset=null,onRelease={v->if(view===v)view=null;v.stopLoading();v.destroy()})
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(item.title,style=MaterialTheme.typography.titleLarge,maxLines=3,overflow=TextOverflow.Ellipsis)
        if(errorCode!=0) {
            Text(when(errorCode){
                -1 -> "Плеер не загрузился. Проверьте сеть или откройте ссылку в YouTube."
                100 -> "Встраивание недоступно. Проверьте, доступна ли запись в YouTube."
                101,150 -> "Встраивание недоступно. Автор разрешил просмотр только на YouTube."
                153 -> "Встраивание недоступно. YouTube не распознал приложение. Откройте ссылку в YouTube."
                else -> "Встраивание недоступно. Код YouTube · $errorCode"
            },color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick={ready=false;errorCode=0}){Text("Повторить")}
        }
        Text("Место · ${videoTime(item.second)}  /  "+(if(item.duration>0)videoTime(item.duration) else "—"),
            style=MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Button(onClick={save(item.copy(marks=(item.marks+item.second).distinct().sorted()))},
                enabled=item.second !in item.marks) {Text("Закладка")}
            TextButton(onClick={openInYoutube(ctx,item.watch())}) {Text("Открыть в YouTube")}
        }
        Text("Встроенный плеер запоминает время, пока открыт экран. После просмотра в YouTube время можно указать вручную.",
            style=MaterialTheme.typography.bodySmall)
        fun seek(second:Int) {
            save(item.copy(second=second))
            if(ready) view?.evaluateJavascript("if(window.p&&p.seekTo)p.seekTo($second,true)",null)
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            OutlinedTextField(stamp,{stamp=it.take(10)},label={Text("Место · ч:мм:сс")},singleLine=true,modifier=Modifier.weight(1f))
            TextButton(onClick={VideoLink.seconds(stamp)?.let {seek(it);stamp=""}},enabled=VideoLink.seconds(stamp)!=null) {Text("Перейти")}
        }
        item.marks.forEach { second ->
            Row(Modifier.fillMaxWidth().clickable { seek(second) },verticalAlignment=Alignment.CenterVertically) {
                Text("Закладка · ${videoTime(second)}",Modifier.weight(1f))
                IconButton({save(item.copy(marks=item.marks-second))}){InkIcon(Icons.Outlined.Clear,"Убрать закладку")}
            }
        }
    }
}
