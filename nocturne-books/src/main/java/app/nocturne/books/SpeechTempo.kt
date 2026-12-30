package app.nocturne.books

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.nocturne.data.AppState
import app.nocturne.data.Book
import app.nocturne.playback.PlaybackManager
import kotlinx.coroutines.*
import kotlin.math.roundToInt

object SpeechTempo {
    private var ticks by mutableIntStateOf(0)
    fun init(c:Context) {
        ticks=c.getSharedPreferences("nocturne",0).getInt("readerRate20",0).takeIf { it in 2..80 } ?: 0
    }
    fun value(book:Book?)=if(ticks>0)ticks/20f else (book?.speed ?: 1f).coerceIn(.1f,4f)
    fun label(rate:Float)=java.lang.String.format(java.util.Locale.ROOT,"%.2f×",rate).replace('.',',')
    fun save(c:Context,n:Int) {
        ticks=n.coerceIn(2,80)
        c.getSharedPreferences("nocturne",0).edit().putInt("readerRate20",ticks).apply()
    }
}

@Composable
fun TempoButton(book:Book?,stop:()->Unit={}) {
    var show by remember { mutableStateOf(false) }
    TextButton(onClick={stop();show=true},modifier=Modifier.semantics { contentDescription="Скорость чтения" }) {
        Text(SpeechTempo.label(SpeechTempo.value(book)),maxLines=1)
    }
    if(show)TempoDialog(book,{show=false},false)
}

@Composable
fun TempoDialog(book:Book?,dismiss:()->Unit,allowPrepare:Boolean=true) {
    val c=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var n by remember { mutableIntStateOf((SpeechTempo.value(book)*20).roundToInt()) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    fun set(next:Int) {
        n=next.coerceIn(2,80)
        SpeechTempo.save(c,n)
        PlaybackManager.applySpeechTempo()
    }
    AlertDialog(onDismissRequest=dismiss,title={Text("Скорость чтения")},text={
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("Для всех чтецов и ролей")
            Text(SpeechTempo.label(n/20f),style=MaterialTheme.typography.headlineLarge)
            Slider(value=n.toFloat(),onValueChange={n=it.roundToInt()},valueRange=2f..80f,steps=77,
                onValueChangeFinished={set(n)},modifier=Modifier.semantics { stateDescription=SpeechTempo.label(n/20f) })
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text("0,10×");Text("4,00×")
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                TextButton(enabled=n>2,onClick={set(n-1)}){Text("−0,05")}
                OutlinedButton(onClick={set(20)}){Text("1×")}
                TextButton(enabled=n<80,onClick={set(n+1)}){Text("+0,05")}
            }
            if(allowPrepare && book!=null && book.isText && Speech.permitted(c)) {
                HorizontalDivider(Modifier.padding(vertical=10.dp))
                Text("Если чтение прерывается, подготовьте главу заранее. Чтение остановится на время подготовки.",style=MaterialTheme.typography.bodySmall)
                if(running)LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=6.dp))
                if(status.isNotEmpty())Text(status)
                if(!running && !ready)TextButton(onClick={
                    val index=book.chapterIndexAt(book.positionSec)
                    PlaybackManager.pause()
                    running=true
                    scope.launch {
                        try {
                            ChapterReserve.prepare(c,book,index) { i,total -> status="Глава ${index+1} · $i из $total" }
                            ready=true
                            status="Глава ${index+1} готова"
                        } catch(e:CancellationException){throw e}
                        catch(e:Exception){status="Не удалось подготовить главу. Проверьте свободное место."}
                        finally {running=false}
                    }
                }) { Text("Подготовить главу") }
                if(ready)Button(onClick={
                    dismiss()
                    if(AppState.currentBookId==book.id)PlaybackManager.open(book.id,AppState.book(book.id)?.positionSec)
                }){Text("Слушать")}
            }
        }
    },confirmButton={TextButton(onClick=dismiss){Text(if(running)"Отменить" else "Готово")}})
}


/** Actual buffer counter while the player waits. The prepared chapter mode
 * remains an explicit alternative when the phone cannot sustain real time. */
@Composable
fun SpeechBufferStatus(bookId:Long,onPrepare:()->Unit) {
    val state by SpeechBufferProgress.state.collectAsState()
    val active=state.takeIf { it.book==bookId }
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(if(active==null || active.readySec==0) "Загрузка модели и первые фразы…"
            else "Готово ${active.readySec} с аудио · запас ${active.targetSec} с",
            style=MaterialTheme.typography.labelMedium)
        if(active?.slow==true) Text("Синтез медленнее чтения. Накапливаем запас.",
            style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            TextButton(onClick=onPrepare) { Text("Подготовить главу") }
            TextButton(onClick={PlaybackManager.pause()}) { Text("Отменить") }
        }
    }
}
