package app.nocturne.books

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nocturne.data.*
import app.nocturne.playback.PlaybackManager
import app.nocturne.ui.ImportHost
import app.nocturne.ui.NocturneApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun isTelevision(config:Configuration,intent:Intent?) =
    (config.uiMode and Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_TELEVISION ||
        intent?.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)==true

private val paper=Color(0xfffff0cf)
private val amber=Color(0xffedc58d)
private val ink=Color(0xff10151f)
private val muted=Color(0xffbdc6d0)

@Composable private fun TvAction(text:String,modifier:Modifier=Modifier,selected:Boolean=false,
                                 invoke:()->Unit) {
    var focused by remember {mutableStateOf(false)}
    Box(modifier.heightIn(min=43.dp).clip(RoundedCornerShape(10.dp))
        .background(when { focused->amber;selected->Color(0xff435267);else->Color(0xff222e3d) })
        .onFocusChanged {focused=it.isFocused}.clickable(onClick=invoke)
        .padding(horizontal=13.dp,vertical=10.dp),contentAlignment=Alignment.CenterStart) {
        Text(text,color=if(focused)ink else paper,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

private fun movePhrase(book:Book,dir:Int) {
    val i=book.chapterIndexAt(book.positionSec)
    val start=book.chapterStart(i)
    val clock=ReadingClock.read(book.chapters[i].uri)
    val p=clock.part(book.positionSec-start)+dir
    val target=when {
        p<0 && i>0 -> book.chapterStart(i-1)+ReadingClock.read(book.chapters[i-1].uri).starts.let { it[it.size-2] }
        p<0 -> 0
        p>=clock.lengths.size && i==book.chapters.lastIndex -> return
        else -> start+clock.starts[p]
    }
    PlaybackManager.seekToSec(target)
}

@Composable private fun TvPage(b:Book,onBack:()->Unit) {
    val c=LocalContext.current
    val view=LocalView.current
    val focus=remember {FocusRequester()}
    val i=b.chapterIndexAt(b.positionSec)
    val chapter=b.chapters[i]
    val clock=remember(chapter.uri){ReadingClock.read(chapter.uri)}
    val part=clock.part(b.positionSec-b.chapterStart(i))
    val lines by produceState(emptyList<String>(),b.id,chapter.uri) {
        value=emptyList()
        value=withContext(Dispatchers.IO){
            runCatching {SpeechFiles.read(c.filesDir,b.id,Uri.parse(chapter.uri).lastPathSegment!!.toInt())}.getOrDefault(emptyList())
        }
    }
    DisposableEffect(view) {
        val previous=view.keepScreenOn
        view.keepScreenOn=true
        onDispose {view.keepScreenOn=previous}
    }
    BackHandler { onBack() }
    LaunchedEffect(Unit){focus.requestFocus()}
    Column(Modifier.fillMaxSize().background(ink).focusRequester(focus)
        .onPreviewKeyEvent { event ->
            val e=event.nativeKeyEvent
            if(e.action!=KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
            when(e.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> movePhrase(b,-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> movePhrase(b,1)
                KeyEvent.KEYCODE_DPAD_UP -> PlaybackManager.previousChapter()
                KeyEvent.KEYCODE_DPAD_DOWN -> PlaybackManager.nextChapter()
                KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER -> if(e.repeatCount==0)PlaybackManager.toggle()
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusable().padding(horizontal=52.dp,vertical=32.dp),
        verticalArrangement=Arrangement.SpaceBetween) {
        Text("${b.title}   /   ${chapter.title}",fontSize=18.sp,color=amber,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(lines.getOrNull(part)?.replace('\u2029','\n').orEmpty(),color=paper,fontFamily=FontFamily.Serif,
            fontSize=30.sp,lineHeight=42.sp)
        Column {
            LinearProgressIndicator(progress={b.progress},modifier=Modifier.fillMaxWidth(),color=amber,trackColor=Color(0xff354153))
            Spacer(Modifier.height(14.dp))
            Text("← →  Фраза       ↑ ↓  Глава       OK  ${if(AppState.playing || AppState.speechBusy) "Пауза" else "Озвучить"}       ${b.percent} %",color=muted,fontSize=16.sp)
        }
    }
}

/** A 10-foot layout for an actual D-pad. Both views share the phone library, queue and position. */
@Composable internal fun Television() {
    var full by rememberSaveable {mutableStateOf(false)}
    var page by rememberSaveable {mutableStateOf(false)}
    var choose by remember {mutableStateOf(false)}
    if(full) {
        BackHandler { full=false }
        NocturneApp()
        return
    }
    val b=AppState.currentBook ?: AppState.books.firstOrNull()
    val focus=remember {FocusRequester()}
    val readerFocus=remember {FocusRequester()}
    val active=AppState.playing || AppState.speechBusy
    val reading=page && b!=null && b.isText
    LaunchedEffect(reading,full,b?.id) {
        if(b!=null && AppState.currentBookId!=b.id) PlaybackManager.reading(b.id)
        if(!reading)focus.requestFocus()
    }
    ImportHost { id -> PlaybackManager.reading(id) }
    PlaybackConsent()
    if(choose)VoicePicker(b?.takeIf {it.isText},settings=b?.isText!=true){choose=false}
    if(reading && b!=null) { TvPage(b) {page=false}; return }
    Column(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(ink,Color(0xff162535))))
        .padding(horizontal=38.dp,vertical=24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Nocturne",fontSize=32.sp,fontFamily=FontFamily.Serif,color=paper,modifier=Modifier.weight(1f))
            TvAction("Добавить книгу",if(b==null)Modifier.focusRequester(focus) else Modifier) {AppState.showImport=true}
            TvAction("Голоса") {choose=true}
            TvAction("Все разделы") {full=true}
        }
        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(.39f)) {
                Text("БИБЛИОТЕКА    ${AppState.books.size}",color=amber,fontSize=13.sp,letterSpacing=1.sp)
                Spacer(Modifier.height(12.dp))
                LazyColumn(verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    items(AppState.books,key={it.id}) { book ->
                        TvAction(book.title,Modifier.fillMaxWidth().focusProperties { right=if(b?.isText==true) readerFocus else focus },book.id==b?.id) {
                            PlaybackManager.reading(book.id)
                        }
                    }
                }
            }
            Column(Modifier.weight(.61f).fillMaxHeight(),verticalArrangement=Arrangement.Center) {
                if(b==null) {
                    Text("Первая книга",color=paper,fontFamily=FontFamily.Serif,fontSize=34.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Выберите «Добавить книгу». Откройте электронную книгу для чтения и озвучки или папку с аудиокнигой.",color=muted,fontSize=18.sp,lineHeight=26.sp)
                } else {
                    val chapter=b.chapters.getOrNull(b.chapterIndexAt(b.positionSec))
                    Text(if(b.isText)"${b.format}    ·    ${Voices.get(b.voice).name}" else "Аудиокнига",
                        color=amber,fontSize=16.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(b.title,color=paper,fontFamily=FontFamily.Serif,fontSize=32.sp,lineHeight=38.sp,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(b.author,color=muted,fontSize=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Spacer(Modifier.height(16.dp))
                    Text("${b.percent} %    ·    ${chapter?.title.orEmpty()}",maxLines=1,overflow=TextOverflow.Ellipsis,color=paper,fontSize=16.sp)
                    LinearProgressIndicator(progress={b.progress},modifier=Modifier.fillMaxWidth().padding(vertical=12.dp),color=amber,trackColor=Color(0xff354153))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TvAction(if(active)"Пауза" else if(b.isText)"Озвучить" else "Слушать",Modifier.focusRequester(focus)) {PlaybackManager.toggle()}
                        if(b.isText) TvAction("Читать",Modifier.focusRequester(readerFocus)) {page=true}
                        TvAction("−15 с") {PlaybackManager.seekBy(-15)}
                        TvAction("+15 с") {PlaybackManager.seekBy(15)}
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TvAction("Предыдущая глава") {PlaybackManager.previousChapter()}
                        TvAction("Следующая глава") {PlaybackManager.nextChapter()}
                    }
                    if(AppState.speechBusy)Text("Готовлю озвучку…",color=amber,fontSize=15.sp)
                }
            }
        }
    }
}
