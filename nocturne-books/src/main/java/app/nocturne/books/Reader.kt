package app.nocturne.books

import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nocturne.data.*
import app.nocturne.playback.PlaybackManager
import app.nocturne.ui.book.AddBookmarkDialog
import kotlinx.coroutines.*

private data class PageTone(val label: String, val bg: Color, val fg: Color, val accent: Color)
private val tones = listOf(
    PageTone("Сцена", Ink, Cream, Lilac),
    PageTone("Бумага", Color(0xFFF4EBD7), Color(0xFF35281D), Color(0xFF923821)),
    PageTone("День", Color(0xFFFFFDFC), Color(0xFF272731), Color(0xFF544186)),
    PageTone("Ночь", Color.Black, Color(0xFFE4E2DF), Color(0xFFAECCBF)),
)
private data class Hit(val second: Int, val title: String, val text: String)

private suspend fun search(book: Book, term: String) = withContext(Dispatchers.IO) {
    val hits=ArrayList<Hit>()
    var start=0
    for(c in book.chapters) {
        ensureActive()
        val lines=SpeechFiles.read(AppState.appCtx.filesDir,book.id,Uri.parse(c.uri).lastPathSegment!!.toInt())
        val times=ReadingClock.read(c.uri)
        for ((i,line) in lines.withIndex()) {
            if (line.contains(term,true)) hits.add(Hit(start+times.starts[i],c.title,line))
            if(hits.size>=75) return@withContext hits
        }
        start+=c.durationSec
    }
    hits
}

@Composable
private fun ReaderIndex(book: Book, initial: Int, close: () -> Unit, jump: (Int) -> Unit) {
    var tab by remember { mutableIntStateOf(initial) }
    var term by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<List<Hit>?>(null) }
    LaunchedEffect(term) {
        result=null
        if(term.trim().length>=2) {
            delay(240)
            result=try {search(book,term.trim())} catch(e: CancellationException) {throw e}
                catch(_:Exception) {emptyList()}
        }
    }
    val marks=AppState.bookmarks.filter {it.bookId==book.id}.sortedBy {it.positionSec}
    AlertDialog(onDismissRequest=close,title={Text("По книге")},text={
        Column {
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("Главы","Метки","Поиск").forEachIndexed { i,s ->
                    FilterChip(tab==i,{tab=i},{Text(s)})
                }
            }
            if(tab==2) {
                OutlinedTextField(term,{term=it},label={Text("Найти в тексте")},singleLine=true)
                if(term.trim().length>=2 && result==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(result?.isEmpty()==true) Text("Совпадений нет")
                if(result?.size==75) Text("Первые 75 совпадений")
            }
            if(tab==1 && marks.isEmpty()) Text("Добавьте первую закладку кнопкой вверху страницы.")
            val hits=when(tab) {
                1 -> marks.map {Hit(it.positionSec,it.title,it.note.ifBlank {it.chapterTitle})}
                2 -> result.orEmpty()
                else -> remember(book.chapters) {
                    var pos=0
                    book.chapters.mapIndexed {i,c -> Hit(pos,"${i+1}  ·  ${c.title}","").also { pos+=c.durationSec }}
                }
            }
            key(tab) {
                val current=book.chapterIndexAt(book.positionSec)
                val list=rememberLazyListState(if(tab==0) current else 0)
                LazyColumn(Modifier.heightIn(max=360.dp),state=list) {
                    itemsIndexed(hits) {i,hit ->
                        Column(Modifier.fillMaxWidth().clickable {jump(hit.second);close()}.padding(vertical=12.dp)) {
                            Text(hit.title, style=MaterialTheme.typography.titleMedium,
                                color=if(tab==0 && i==current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            if(hit.text.isNotEmpty()) Text(hit.text,maxLines=4,overflow=TextOverflow.Ellipsis)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text("Закрыть")}})
}

@Composable
fun ReaderScreen(onBack: () -> Unit, player: () -> Unit) {
    val b=AppState.currentBook
    if(b==null || !b.isText) {LaunchedEffect(Unit){onBack()}; return}
    val ctx=LocalContext.current
    val prefs=remember {ctx.getSharedPreferences("nocturne",0)}
    val theme=MaterialTheme.colorScheme
    val defaultTone=when(AppState.themeMode) {
        ThemeMode.Masque -> 0
        ThemeMode.Light -> 2
        ThemeMode.Paper -> 1
        else -> 3
    }
    var tone by remember { mutableIntStateOf(prefs.getInt("page_theme",defaultTone).coerceIn(tones.indices)) }
    var size by remember { mutableIntStateOf(prefs.getInt("page_font",20).coerceIn(15,34)) }
    var gap by remember { mutableIntStateOf(prefs.getInt("page_gap",155).coerceIn(120,210)) }
    var margin by remember { mutableIntStateOf(prefs.getInt("page_edge",22).coerceIn(12,46)) }
    var serif by remember { mutableStateOf(prefs.getBoolean("page_serif",true)) }
    var awake by remember { mutableStateOf(prefs.getBoolean("page_awake",false)) }
    var chrome by rememberSaveable { mutableStateOf(true) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var dialog by remember { mutableIntStateOf(0) }
    val t=tones[tone]
    val index=b.chapterIndexAt(b.positionSec)
    val chapter=b.chapters[index]
    val start=b.chapterStart(index)
    val clock=remember(chapter.uri) { ReadingClock.read(chapter.uri) }
    val active=clock.part(b.positionSec-start)
    val playing=AppState.playing || AppState.speechBusy
    val view=LocalView.current
    val scope=rememberCoroutineScope()
    val lines by produceState<List<String>?>(null,chapter.uri) {
        value=null
        value=withContext(Dispatchers.IO) {
            runCatching { SpeechFiles.read(ctx.filesDir,b.id,Uri.parse(chapter.uri).lastPathSegment!!.toInt()) }
                .getOrDefault(emptyList())
        }
    }
    DisposableEffect(awake) {
        val before=view.keepScreenOn
        if(awake) view.keepScreenOn=true
        onDispose {view.keepScreenOn=before}
    }
    LifecycleResumeEffect(b.id) {
        val session=scope.launch {
            while(isActive) {
                delay(1000)
                if(dialog==0 && !AppState.playing && !AppState.speechBusy && !AppState.demoData)
                    ReadingDiary.add(ctx,b.id,false)
            }
        }
        onPauseOrDispose {session.cancel(); ReadingDiary.flush(ctx); AppState.persist()}
    }
    BackHandler(!chrome) {chrome=true}
    var request by remember { mutableIntStateOf(0) }
    fun jump(sec: Int) {
        follow=true
        PlaybackManager.seekToSec(sec)
        request++
    }
    val touch=if(tone==0) Sun else t.accent
    Box(Modifier.fillMaxSize().background(t.bg).statusBarsPadding().navigationBarsPadding(),contentAlignment=Alignment.TopCenter) {
        Column(Modifier.widthIn(max=760.dp).fillMaxSize()) {
            if(chrome) Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onBack){InkIcon(Icons.AutoMirrored.Outlined.ArrowBack,"Назад",tint=t.fg)}
                Text(b.title,color=t.fg,style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f))
                IconButton(onClick={dialog=5}) {InkIcon(Icons.Outlined.Search,"Искать в книге",tint=t.fg)}
                IconButton(onClick={dialog=3}) {InkIcon(Icons.Outlined.BookmarkBorder,"Добавить закладку",tint=t.fg)}
                TextButton(onClick={dialog=1}) {Text("Аа",fontSize=21.sp,fontFamily=FontFamily.Serif,color=t.accent)}
            }
            LinearProgressIndicator(progress={b.progress},color=t.accent,trackColor=t.fg.copy(alpha=.1f),
                modifier=Modifier.fillMaxWidth().height(2.dp))
            val rows=lines
            if(rows.isNullOrEmpty() || rows.size!=clock.lengths.size) {
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    if (rows==null) CircularProgressIndicator(color=t.accent)
                    else Text("Текст недоступен. Откройте исходный файл ещё раз.",color=t.fg)
                }
            } else key(chapter.uri) {
                val list=rememberLazyListState(if(active==0) 0 else active+1)
                val live by rememberUpdatedState(playing)
                val line by rememberUpdatedState(active)
                var manual by remember {mutableStateOf(false)}
                LaunchedEffect(list) {
                    list.interactionSource.interactions.collect {
                        if(it is DragInteraction.Start) {manual=true; if(live) follow=false}
                    }
                }
                LaunchedEffect(list) {
                    snapshotFlow {list.isScrollInProgress}.collect { moving ->
                        if(!moving && manual) {
                            manual=false
                            if(!live) {
                                val row=(list.firstVisibleItemIndex-1).coerceIn(rows.indices)
                                if(row!=line) PlaybackManager.seekToSec(start+clock.starts[row])
                            }
                        }
                    }
                }
                LaunchedEffect(active,request,follow,playing) {
                    if (!follow || manual) return@LaunchedEffect
                    val item=list.layoutInfo.visibleItemsInfo.firstOrNull {it.index==active+1}
                    if (item==null || item.offset<0 || item.offset+item.size>list.layoutInfo.viewportEndOffset) {
                        val target=if(active==0) 0 else active+1
                        if(playing && kotlin.math.abs(list.firstVisibleItemIndex-target)<6) list.animateScrollToItem(target)
                        else list.scrollToItem(target)
                    }
                }
                LazyColumn(state=list,modifier=Modifier.weight(1f).fillMaxWidth(),
                    contentPadding=PaddingValues(horizontal=margin.dp,vertical=14.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().clickable {chrome=!chrome}) {
                            if(tone==0 && theatre) MaskPair(Modifier.width(80.dp).height(54.dp))
                            Text("ГЛАВА ${index+1}  /  ${b.chapters.size}",color=touch,letterSpacing=1.6.sp,
                                style=MaterialTheme.typography.labelSmall,modifier=Modifier.padding(top=12.dp))
                            Text(chapter.title,color=t.accent,style=MaterialTheme.typography.headlineMedium,
                                modifier=Modifier.padding(top=5.dp,bottom=16.dp))
                        }
                    }
                    itemsIndexed(rows) { i, raw ->
                        val display=if(i==0) raw.removePrefix(chapter.title.trimEnd('.',' ')+".\u2029") else raw
                        val lit=i==active && (playing || chrome)
                        Text(display.replace("\u2029","\n"),color=t.fg,
                            fontFamily=if(serif) FontFamily.Serif else FontFamily.SansSerif,
                            fontSize=size.sp,lineHeight=(size*gap/100f).sp,
                            modifier=Modifier.fillMaxWidth().padding(vertical=2.dp).clip(RoundedCornerShape(9.dp))
                                .background(if(lit) t.accent.copy(alpha=.17f) else Color.Transparent)
                                .clickable {
                                    if (!chrome || (i==active && !playing)) chrome=!chrome
                                    else jump(start+clock.starts[i])
                                }.padding(horizontal=6.dp,vertical=4.dp))
                    }
                    item {
                        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            if(index>0) TextButton(onClick={jump(b.chapterStart(index-1))}) {Text("Назад",color=t.accent)}
                            Spacer(Modifier.weight(1f))
                            if(index<b.chapters.lastIndex) Button(onClick={jump(b.chapterStart(index+1))}) {Text("Следующая глава")}
                            else Button(onClick={
                                PlaybackManager.invalidate(b.id)
                                AppState.update(b.copy(positionSec=b.durationSec))
                                AppState.markFinished(b.id);AppState.persist();onBack()
                            }) {Text("Завершить книгу")}
                        }
                    }
                }
            }
            if(chrome) {
                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("${b.percent}%  ·  ${index+1}/${b.chapters.size}",style=MaterialTheme.typography.labelMedium,color=t.fg)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={ if(!follow) follow=true else chrome=false }) {
                        Text(if(!follow) "К озвучке" else "Без панелей",color=t.accent)
                    }
                    TextButton(onClick=player){Text("Плеер",color=t.accent)}
                }
                Row(Modifier.padding(start=12.dp,end=12.dp,bottom=10.dp).fillMaxWidth()
                    .clip(CircleShape).background(if(tone==0)Masque.surfaceVariant else theme.surfaceVariant)
                    .padding(horizontal=8.dp,vertical=5.dp),horizontalArrangement=Arrangement.SpaceEvenly,
                    verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={dialog=2}) {InkIcon(Icons.AutoMirrored.Outlined.FormatListBulleted,"Главы и закладки",tint=theme.onSurface)}
                    IconButton(onClick={jump((b.positionSec-15).coerceAtLeast(0))}) {InkIcon(Icons.Outlined.Replay,"Назад 15 секунд",tint=theme.onSurface)}
                    FilledIconButton(onClick={
                        follow=true
                        if (playing) PlaybackManager.pause() else PlaybackManager.open(b.id,b.positionSec)
                    },modifier=Modifier.size(52.dp)) {
                        if(AppState.speechBusy) CircularProgressIndicator(Modifier.size(22.dp),strokeWidth=2.dp,color=theme.onPrimary)
                        else InkIcon(if(playing)Icons.Outlined.Pause else Icons.Outlined.PlayArrow,if(playing)"Пауза" else "Озвучить",tint=theme.onPrimary)
                    }
                    IconButton(onClick={jump((b.positionSec+30).coerceAtMost(b.durationSec-1))}) {InkIcon(Icons.Outlined.Refresh,"Вперёд 30 секунд",tint=theme.onSurface)}
                    IconButton(onClick={dialog=4}) {InkIcon(Icons.Outlined.Headphones,"Голос",tint=theme.onSurface)}
                }
            } else Text("${b.percent}%    ·    ${index+1} / ${b.chapters.size}",color=t.fg.copy(alpha=.65f),
                modifier=Modifier.padding(horizontal=margin.dp,vertical=6.dp).clickable {chrome=true},
                style=MaterialTheme.typography.labelSmall)
        }
    }
    when(dialog) {
        1 -> {
            fun save() {
                prefs.edit().putInt("page_theme",tone).putInt("page_font",size).putInt("page_gap",gap)
                    .putInt("page_edge",margin).putBoolean("page_serif",serif).putBoolean("page_awake",awake).apply()
                dialog=0
            }
            AlertDialog(onDismissRequest={save()},title={Text("Оформление")},text={
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Тихо шёл дождь.",fontFamily=if(serif)FontFamily.Serif else FontFamily.SansSerif,
                        color=t.fg,fontSize=size.sp,lineHeight=(size*gap/100f).sp,
                        modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(t.bg).padding(horizontal=margin.dp,vertical=15.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        tones.forEachIndexed {i,x-> FilterChip(i==tone,{tone=i},{Text(x.label)})}
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Шрифт с засечками",Modifier.weight(1f))
                        Switch(serif,{serif=it})
                    }
                    Text("Размер  ·  $size")
                    Slider(size.toFloat(),{size=it.toInt()},valueRange=15f..34f)
                    Text("Межстрочный интервал  ·  $gap%")
                    Slider(gap.toFloat(),{gap=it.toInt()},valueRange=120f..210f)
                    Text("Поля  ·  $margin")
                    Slider(margin.toFloat(),{margin=it.toInt()},valueRange=12f..46f)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Не гасить экран",Modifier.weight(1f))
                        Switch(awake,{awake=it})
                    }
                }
            },confirmButton={TextButton(onClick={save()}){Text("Готово")}})
        }
        2,5 -> ReaderIndex(b,if(dialog==5)2 else 0,{dialog=0},{jump(it)})
        3 -> AddBookmarkDialog(b,{dialog=0})
        4 -> VoicePicker(b){dialog=0}
    }
}
