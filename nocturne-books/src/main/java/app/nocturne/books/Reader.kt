package app.nocturne.books

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.graphics.luminance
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

@OptIn(ExperimentalFoundationApi::class)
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
    val editionKey="edition-${b.id}"
    var tone by remember(b.id) { mutableIntStateOf(prefs.getInt("$editionKey-tone",prefs.getInt("page_theme",defaultTone)).coerceIn(tones.indices)) }
    var font by remember(b.id) { mutableIntStateOf(prefs.getInt("$editionKey-font",tones[tone].font).coerceIn(families.indices)) }
    var art by remember {mutableStateOf(prefs.getBoolean("page_art",true))}
    var drop by remember {mutableStateOf(prefs.getBoolean("page_cap",true))}
    var align by remember {mutableStateOf(prefs.getBoolean("page_justify",false))}
    var marking by remember {mutableIntStateOf(-1)}
    var size by remember { mutableIntStateOf(prefs.getInt("page_font",20).coerceIn(15,34)) }
    var gap by remember { mutableIntStateOf(prefs.getInt("page_gap",155).coerceIn(120,210)) }
    var margin by remember { mutableIntStateOf(prefs.getInt("page_edge",22).coerceIn(12,46)) }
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
    var rev by remember {mutableIntStateOf(0)}
    var strength by remember {mutableIntStateOf(prefs.getInt("$editionKey-photo",16).coerceIn(0,35))}
    fun changePhoto(uri:Uri?) {
        scope.launch {
            if(ReaderPhoto.choose(ctx,b.id,uri)) {rev++; if(strength==0) strength=16}
            else Toast.makeText(ctx,"Не удалось изменить фон",Toast.LENGTH_SHORT).show()
        }
    }
    val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri ->
        if(uri!=null)changePhoto(uri)
    }
    var fileFont by remember(b.id) { mutableStateOf<FontFamily?>(null) }
    var own by remember(b.id) { mutableStateOf(prefs.getBoolean("$editionKey-own",false)) }
    LaunchedEffect(b.id) {fileFont=ReaderFont.load(ctx,b.id)}
    val fontPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri ->
        if(uri!=null) scope.launch {
            val f=ReaderFont.install(ctx,b.id,uri)
            if(f!=null) {fileFont=f;own=true}
            else Toast.makeText(ctx,"Нужен шрифт TTF или OTF до 12 МБ",Toast.LENGTH_LONG).show()
        }
    }
    fun body(sample:String) = fileFont?.takeIf {own} ?: face(font,sample)
    val chapterKey=chapter.uri.substringBefore("&o=")
    val lines by produceState<List<String>?>(null,chapterKey) {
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
    LaunchedEffect(Unit) {
        if(!prefs.getBoolean("ink-tip",false)) {
            Toast.makeText(ctx,"Удерживайте текст, чтобы подчеркнуть или выделить цитату",Toast.LENGTH_LONG).show()
            prefs.edit().putBoolean("ink-tip",true).apply()
        }
    }
    BackHandler(!chrome) {chrome=true}
    var request by remember { mutableIntStateOf(0) }
    fun jump(sec: Int) {
        follow=true
        PlaybackManager.seekToSec(sec)
        request++
    }
    fun displayText(i:Int,raw:String):String {
        val prefix=chapter.title.trimEnd('.',' ')+"."
        val clean=if(i==0 && raw==prefix && clock.lengths.size>1) "" else if(i==0 && raw.startsWith(prefix) && raw.getOrNull(prefix.length)?.isWhitespace()==true)
            raw.drop(prefix.length).trimStart() else raw
        return clean.replace("\u2029","\n")
    }
    fun keyFor(i:Int) = "ink-${b.id}-${chapter.uri.substringBefore('?').substringAfterLast('/')}-$i"
    if(marking>=0 && marking in clock.lengths.indices && lines?.getOrNull(marking)!=null) {
        MarkDialog(prefs,keyFor(marking),b,start+clock.starts[marking],displayText(marking,lines!![marking])) {marking=-1}
    }
    val light=t.bg.luminance()>.4f
    val barWindow=(ctx as? android.app.Activity)?.window
    DisposableEffect(light) {
        val controller=barWindow?.let {androidx.core.view.WindowCompat.getInsetsController(it,view)}
        val before=controller?.isAppearanceLightStatusBars ?: false
        val nav=controller?.isAppearanceLightNavigationBars ?: false
        controller?.isAppearanceLightStatusBars=light
        controller?.isAppearanceLightNavigationBars=light
        onDispose {
            controller?.isAppearanceLightStatusBars=before
            controller?.isAppearanceLightNavigationBars=nav
        }
    }
    Box(Modifier.fillMaxSize().background(t.bg).statusBarsPadding().navigationBarsPadding(),contentAlignment=Alignment.TopCenter) {
        PageBackground(t)
        ReaderPhoto.Show(ctx,b.id,rev,strength)
        Column(Modifier.widthIn(max=760.dp).fillMaxSize()) {
            if(chrome) Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onBack){InkIcon(Icons.AutoMirrored.Outlined.ArrowBack,"Назад",tint=if(light)Ink else t.fg)}
                Text(b.title,color=t.fg,style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f))
                IconButton(onClick={dialog=5}) {InkIcon(Icons.Outlined.Search,"Искать в книге",tint=if(light)Ink else t.fg)}
                IconButton(onClick={dialog=3}) {InkIcon(Icons.Outlined.BookmarkBorder,"Добавить закладку",tint=if(light)Ink else t.fg)}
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
            } else key(chapterKey) {
                val blocks=remember(rows) {printRanges(rows,Uri.parse(chapter.uri).getQueryParameter("j").orEmpty())}
                val currentBlock=blocks.indexOfFirst {active in it}.coerceAtLeast(0)
                val list=rememberLazyListState(if(currentBlock==0) 0 else currentBlock+1)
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
                                val block=blocks[(list.firstVisibleItemIndex-1).coerceIn(blocks.indices)]
                                if(line !in block) PlaybackManager.seekToSec(start+clock.starts[block.first])
                            }
                        }
                    }
                }
                LaunchedEffect(active,request,follow,playing) {
                    if (!follow || manual) return@LaunchedEffect
                    val item=list.layoutInfo.visibleItemsInfo.firstOrNull {it.index==currentBlock+1}
                    if (item==null || item.offset<0 || item.offset+item.size>list.layoutInfo.viewportEndOffset) {
                        val target=if(currentBlock==0) 0 else currentBlock+1
                        if(playing && kotlin.math.abs(list.firstVisibleItemIndex-target)<6) list.animateScrollToItem(target)
                        else list.scrollToItem(target)
                    }
                }
                LazyColumn(state=list,modifier=Modifier.weight(1f).fillMaxWidth(),
                    contentPadding=PaddingValues(horizontal=margin.dp,vertical=14.dp)) {
                    item {
                        Box(Modifier.fillMaxWidth().clickable {chrome=!chrome}) {
                            ChapterHeading(t,b,index,art)
                        }
                    }
                    items(blocks.size) { n ->
                        val group=blocks[n]
                        val offsets=IntArray(group.count())
                        val display=buildAnnotatedString {
                            for(i in group) {
                                val part=displayText(i,rows[i])
                                if(length>0 && part.firstOrNull() !in listOf(',', '.', ';', ':', '!', '?')) append(" ")
                                val from=length
                                offsets[i-group.first]=from
                                val cap=drop && (i==0 || (i==1 && displayText(0,rows[0]).isEmpty()))
                                append(printText(part,annotation(prefs,keyFor(i)),t,cap,size))
                                if(i==active && playing && from<length)
                                    addStyle(SpanStyle(background=t.accent.copy(alpha=.18f)),from,length)
                            }
                        }
                        if(display.isEmpty()) return@items
                        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        val touched=remember {intArrayOf(group.first)}
                        Text(display,color=t.fg,onTextLayout={layout=it},
                            fontFamily=body(display.text),textAlign=if(align)TextAlign.Justify else TextAlign.Start,
                            fontSize=size.sp,lineHeight=(size*gap/100f).sp,
                            style=LocalTextStyle.current.copy(hyphens=Hyphens.Auto),
                            modifier=Modifier.fillMaxWidth().padding(vertical=2.dp).clip(RoundedCornerShape(9.dp))
                                .drawBehind {
                                    if(active in group && !playing && chrome) {
                                        drawLine(t.accent,Offset(1f,6f),Offset(1f,this.size.height-6f),2.dp.toPx())
                                    }
                                }
                                .combinedClickable(onLongClickLabel="Выделить цитату",onLongClick={
                                    if(playing) PlaybackManager.pause()
                                    marking=touched[0]
                                },onClick={
                                    val i=touched[0]
                                    if (!chrome || (i==active && !playing)) chrome=!chrome
                                    else jump(start+clock.starts[i])
                                }).padding(horizontal=6.dp,vertical=4.dp)
                                .pointerInput(group,display.text) {
                                    awaitEachGesture {
                                        val down=awaitFirstDown(requireUnconsumed=false)
                                        val pos=layout?.getOffsetForPosition(down.position) ?: 0
                                        touched[0]=group.first+offsets.indexOfLast {it<=pos}.coerceAtLeast(0)
                                    }
                                })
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
                    val cast=Speech.casting(ctx)
                    val role=RoleEdits.effective(chapter.uri,active,Uri.parse(chapter.uri).getQueryParameter("r")?.getOrNull(active))
                    val name=Voices.get(cast.voice(role,b.voice)).name
                    Text(if(cast.enabled) "${b.percent}% · $name" else "${b.percent}%  ·  ${index+1}/${b.chapters.size}",
                        style=MaterialTheme.typography.labelMedium,color=t.fg,maxLines=1,overflow=TextOverflow.Ellipsis,
                        modifier=Modifier.weight(1f,fill=false).clickable {dialog=4})
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={dialog=6},contentPadding=PaddingValues(horizontal=4.dp)) {
                        Text(SpeechTempo.label(SpeechTempo.value(b)),color=t.accent,maxLines=1)
                    }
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
            } else Text(if(tone>=11)"· · [  ${index+1}  ] · ·     ${b.percent}%" else "${b.percent}%    ·    ${index+1} / ${b.chapters.size}",color=t.fg.copy(alpha=.65f),
                modifier=Modifier.padding(horizontal=margin.dp,vertical=6.dp).clickable {chrome=true},
                style=MaterialTheme.typography.labelSmall)
        }
    }
    when(dialog) {
        1 -> {
            fun save() {
                prefs.edit().putBoolean("$editionKey-own",own).putInt("page_theme",tone).putInt("page_font",size).putInt("page_gap",gap)
                    .putInt("page_edge",margin).putInt("$editionKey-tone",tone).putInt("$editionKey-font",font)
                    .putInt("$editionKey-photo",strength).putBoolean("page_art",art).putBoolean("page_cap",drop).putBoolean("page_justify",align).putBoolean("page_awake",awake).apply()
                dialog=0
            }
            AlertDialog(onDismissRequest={save()},title={Text("Оформление")},text={
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Тихо шёл дождь.",fontFamily=body("Я"),
                        color=t.fg,fontSize=size.sp,lineHeight=(size*gap/100f).sp,
                        modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(t.bg).padding(horizontal=margin.dp,vertical=15.dp))
                    Spacer(Modifier.height(12.dp))
                    EditionPicker(tone,font,{tone=it;font=tones[it].font;align=it==2 || it>=11;own=false},{font=it;own=false})
                    if(font==13 && !own) Text("Libre Baskerville для латиницы, Old Standard для кириллицы.",style=MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={fontPicker.launch(arrayOf("*/*"))}) {Text("Свой TTF / OTF")}
                        if(fileFont!=null) FilterChip(own,{own=!own},{Text("Свой")})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={photoPicker.launch(arrayOf("image/*"))}){Text("Свой фон")}
                        TextButton(onClick={changePhoto(null)}){Text("Убрать фото")}
                    }
                    Text("Насыщенность фото  ·  $strength%")
                    Slider(strength.toFloat(),{strength=it.toInt()},valueRange=0f..35f)
                    Text("Размер  ·  $size")
                    Slider(size.toFloat(),{size=it.toInt()},valueRange=15f..34f)
                    Text("Межстрочный интервал  ·  $gap%")
                    Slider(gap.toFloat(),{gap=it.toInt()},valueRange=120f..210f)
                    Text("Поля  ·  $margin")
                    Slider(margin.toFloat(),{margin=it.toInt()},valueRange=12f..46f)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Буквица",Modifier.weight(1f))
                        Switch(drop,{drop=it})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Иллюстрации",Modifier.weight(1f))
                        Switch(art,{art=it})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("По ширине",Modifier.weight(1f))
                        Switch(align,{align=it})
                    }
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
        6 -> TempoDialog(b,{dialog=0})
    }
}
