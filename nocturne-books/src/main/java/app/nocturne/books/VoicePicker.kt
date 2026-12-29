package app.nocturne.books

import androidx.compose.ui.semantics.*
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nocturne.data.AppState
import app.nocturne.data.Book
import app.nocturne.playback.PlaybackManager
import java.io.File
import kotlinx.coroutines.*

@Composable
fun SpeechTerms(accept: () -> Unit, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val license = remember {
        val piper=if(Voices.piperEnabled)listOf("SOURCE.txt","irina.md","denis.md","dmitri.md","ruslan.md")
            .joinToString("\n") { ctx.assets.open("piper/$it").bufferedReader().use { r -> r.readText() } } else ""
        piper+"\n"+listOf("OPENVOICE", "SILERO", "LICENSE", "MODEL-CODE", "SHERPA", "ORT", "PYTORCH").joinToString("\n\n") {
            runCatching { ctx.assets.open("speech/$it.txt").bufferedReader().use { r -> r.readText() } }.getOrDefault("")
        }
    }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text("Голоса на устройстве") },
        text = {
            Column(Modifier.heightIn(max=390.dp).verticalScroll(rememberScrollState())) {
                if (theatre) MaskPair(Modifier.fillMaxWidth().height(80.dp))
                Text("${Voices.all.size} голосов читают по-русски. Текст обрабатывается на телефоне. Подписка и подключение к интернету не нужны.")
                Spacer(Modifier.height(12.dp))
                Text("Личные профили работают на телефоне через OpenVoice V2 от MyShell (MIT) и Silero. Используйте свои записи или записи с разрешения диктора. Три встроенных профиля доступны всем. Свои импортированные профили храните в тайне.",style=MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                if(Voices.piperEnabled) Text("Piper · Ирина, Денис, Дмитрий и Руслан. Модели VITS от rhasspy, конверсия k2-fsa. Условия для каждого набора приведены ниже.",style=MaterialTheme.typography.bodyMedium)
                Text("Пять голосов Silero v5.6 RU от Silero Team доступны для некоммерческого использования по CC BY-NC-SA 4.0. Модель преобразована для PyTorch Lite. Исходник и условия — github.com/snakers4/silero-models.",
                    style=MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Text("Модель Supertonic 3 от Supertone Inc. • версия INT8 от k2-fsa, движок sherpa-onnx. Для использования модели нужно соблюдать лицензию OpenRAIL-M, включая пункт 5 и ограничения приложения A.",
                    style=MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Text(license, style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick={Speech.accept(ctx); accept()}) { Text("Принимаю условия") } },
        dismissButton = { TextButton(onClick=dismiss) { Text("Закрыть") } }
    )
}

@Composable
fun PlaybackConsent() {
    AppState.termsFor?.let { (id, pos) ->
        SpeechTerms(accept={ AppState.termsFor=null; PlaybackManager.open(id, pos) },
            dismiss={ AppState.termsFor=null })
    }
}

private class Preview(private val ctx: Context) {
    var busy by mutableStateOf<Int?>(null)
    var sound by mutableStateOf<Int?>(null)
    var mode by mutableStateOf<Boolean?>(null)
        private set
    var pausedId: Long? = null
    private var task: Job? = null
    private var player: MediaPlayer? = null
    private var file: File? = null
    fun stop() {
        if(busy!=null) android.util.Log.i("FamilyStage","preview cancel voice="+busy)
        task?.cancel()
        task=null
        player?.release()
        player=null
        file?.delete()
        file=null
        busy=null
        sound=null
        mode=null
    }
    fun resume() {
        val id=pausedId
        pausedId=null
        if (id!=null && AppState.currentBookId==id) PlaybackManager.open(id, AppState.book(id)?.positionSec)
    }
    fun play(scope: CoroutineScope, voice: Int, sample: String, diction:Boolean, expressive:Boolean) {
        if ((busy==voice || sound==voice) && mode==expressive) { stop(); return }
        stop()
        if (AppState.playing || AppState.speechBusy) {
            pausedId=AppState.currentBookId
            PlaybackManager.pause()
        }
        mode=expressive
        busy=voice
        task=scope.launch {
            try {
                val start=android.os.SystemClock.elapsedRealtime()
                android.util.Log.i("FamilyStage","preview start voice="+voice+" chars="+sample.length)
                val bytes=runInterruptible(Dispatchers.IO) { Speech.render(ctx,voice,sample,diction,expressive) }
                ensureActive()
                android.util.Log.i("FamilyStage","preview pcm voice="+voice+" bytes="+bytes.size+" ms="+(android.os.SystemClock.elapsedRealtime()-start))
                val tmp=File.createTempFile("voice-", ".wav", ctx.cacheDir)
                file=tmp
                withContext(Dispatchers.IO) { tmp.writeBytes(bytes) }
                ensureActive()
                val p=MediaPlayer()
                player=p
                p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                p.setDataSource(tmp.absolutePath)
                p.setOnPreparedListener { if (player==it) { busy=null; sound=voice
                    val rate=SpeechTempo.value(AppState.currentBook?.takeIf { b -> b.isText })
                    if(rate!=1f)runCatching { it.playbackParams=android.media.PlaybackParams().setPitch(1f).setSpeed(rate) }
                    it.start(); android.util.Log.i("FamilyStage","preview playing voice="+voice+" ms="+(android.os.SystemClock.elapsedRealtime()-start)) } }
                p.setOnCompletionListener { if(player===it)stop() }
                p.setOnErrorListener { who,_,_ ->
                    if(player===who) {
                        stop()
                        Toast.makeText(ctx,"Проигрыватель не открыл аудиопробу",Toast.LENGTH_LONG).show()
                    }
                    true
                }
                p.prepareAsync()
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) {
                ensureActive()
                stop()
                val detail=when(e) {
                    is LinkageError -> "Не удалось загрузить модуль синтеза"
                    is java.io.IOException -> "Нет доступа к файлам голоса"
                    is IllegalArgumentException -> "Не удалось озвучить этот фрагмент"
                    else -> "Сбой синтеза (${e.javaClass.simpleName})"
                }
                Toast.makeText(ctx,Voices.get(voice).name+" · "+detail,Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
fun NarratorSettings() {
    val ctx=LocalContext.current
    val prefs=remember {ctx.getSharedPreferences("nocturne",0)}
    var show by remember {mutableStateOf(false)}
    val current=AppState.currentBook?.takeIf {it.isText}
    val narration=Voices.get(current?.voice ?: prefs.getInt("book_voice",0))
    val cast=Speech.casting(ctx)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable{show=true}
        .padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
        if(theatre) MaskPair(Modifier.size(51.dp)) else InkIcon(Icons.Outlined.Headphones,null)
        Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
            Text("Голоса и роли",style=MaterialTheme.typography.titleMedium)
            Text(if(cast.enabled) listOf(narration.name,Voices.get(cast.female).name,Voices.get(cast.male).name).joinToString(" · ")
                else "Читает "+narration.name+"  ·  ${Voices.all.size} голосов",style=MaterialTheme.typography.bodySmall)
        }
        Text("Выбрать",color=MaterialTheme.colorScheme.primary)
    }
    if(show) VoicePicker(current,true) {show=false}
}

@Composable
fun VoicePicker(book: Book?, settings:Boolean=false, dismiss: () -> Unit) {
    val ctx=LocalContext.current.applicationContext
    val prefs=remember {ctx.getSharedPreferences("nocturne",0)}
    val scope=rememberCoroutineScope()
    val preview=remember { Preview(ctx) }
    var expressive by remember { mutableStateOf(prefs.getBoolean("intonation",true)) }
    var diction by remember { mutableStateOf(prefs.getBoolean("diction",true)) }
    var chosen by remember { mutableIntStateOf(Voices.get(book?.voice ?: prefs.getInt("book_voice",0)).id) }
    var cast by remember {mutableStateOf(Speech.casting(ctx))}
    var role by remember {mutableIntStateOf(0)}
    var terms by remember { mutableStateOf(!Speech.permitted(ctx)) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { preview.stop() } }
    fun cancel() { preview.stop(); preview.resume(); dismiss() }
    if (terms) {
        SpeechTerms({terms=false},{if(!Speech.permitted(ctx)) cancel() else terms=false})
        return
    }
    val m=MaterialTheme.colorScheme
    var model by remember {mutableIntStateOf(Voices.group(chosen))}
    val familyVersion=FamilyProfiles.revision
    val initialFamily = remember { familyVersion }
    fun familyChanged() {
        preview.stop()
        if (FamilyProfiles.pack==null) {
            if (chosen>=15) chosen=11
            if (cast.male>=15) cast=cast.copy(male=11)
        }
        AppState.currentBook?.takeIf { it.isText }?.let { now ->
            if(AppState.playing || AppState.speechBusy) preview.pausedId=now.id
            PlaybackManager.invalidate(now.id)
        }
    }
    var useBook by remember {mutableStateOf(false)}
    var custom by remember {mutableStateOf("")}
    var editing by remember {mutableStateOf(false)}
    val stress=remember {ctx.getSharedPreferences("pronunciation",0)}
    var before by remember {mutableLongStateOf(stress.getLong("version",0))}
    var dictionary by remember {mutableStateOf(false)}
    if(dictionary)Pronunciation {
        dictionary=false
        val changed=before!=stress.getLong("version",0)
        before=stress.getLong("version",0)
        AppState.currentBook?.takeIf { it.isText && changed }?.let {now->
            if(AppState.playing || AppState.speechBusy) preview.pausedId=now.id
            PlaybackManager.invalidate(now.id)
        }
    }
    var rescanning by remember {mutableStateOf(false)}
    var refreshed by remember {mutableStateOf(false)}
    val passage by produceState<String?>(null,book?.id) {
        if(book!=null && book.isText) value=withContext(Dispatchers.IO) {
            runCatching {
                val i=book.chapterIndexAt(book.positionSec)
                val c=book.chapters[i]
                val row=ReadingClock.read(c.uri).part(book.positionSec-book.chapterStart(i))
                SpeechFiles.read(ctx.filesDir,book.id,android.net.Uri.parse(c.uri).lastPathSegment!!.toInt())[row]
            }.getOrNull()
        }
    }
    val selectedId=when(role){1->cast.female;2->cast.male;else->chosen}
    fun choose(id:Int) {
        if (preview.sound!=id && preview.busy!=id) preview.stop()
        when(role){1->cast=cast.copy(female=id);2->cast=cast.copy(male=id);else->chosen=id}
    }
    fun confirm() {
            val refresh=expressive!=prefs.getBoolean("intonation",true) || Speech.casting(ctx)!=cast || familyVersion!=initialFamily || diction!=prefs.getBoolean("diction",true)
            val wasPlaying=AppState.playing || AppState.speechBusy || preview.pausedId!=null
            preview.stop()
            prefs.edit().putBoolean("intonation",expressive).putBoolean("diction",diction).putBoolean("roles",cast.enabled).putBoolean("infer",cast.infer).putInt("female",cast.female).putInt("male",cast.male)
                .apply { if(settings) putInt("book_voice",chosen) }.apply()
            if(book!=null) PlaybackManager.changeVoice(book.id,chosen,wasPlaying && AppState.currentBookId==book.id,refresh)
            val cur=AppState.currentBook
            if(refresh && cur!=null && cur.isText && cur.id!=book?.id)
                PlaybackManager.changeVoice(cur.id,cur.voice,wasPlaying,true)
            else if(preview.pausedId!=book?.id) preview.resume()
            dismiss()
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest={cancel()},
        properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)
    ) {
        Surface(
            modifier=Modifier.safeDrawingPadding().imePadding().padding(8.dp).widthIn(max=500.dp).fillMaxWidth(),
            shape=RoundedCornerShape(24.dp),color=m.surface
        ) {
            Column(Modifier.padding(horizontal=16.dp,vertical=8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={cancel()}) { InkIcon(Icons.Outlined.Close,"Отмена") }
                    Column(Modifier.weight(1f)) {
                        Text("Кто читает?",style=MaterialTheme.typography.titleMedium)
                        Text("Выбран · "+Voices.get(selectedId).name,style=MaterialTheme.typography.bodySmall,
                            maxLines=1,overflow=TextOverflow.Ellipsis,color=m.primary)
                    }
                    Button(enabled=!rescanning,onClick={confirm()},contentPadding=PaddingValues(horizontal=12.dp)) {
                        Text("Выбрать",maxLines=1)
                    }
                }
                HorizontalDivider()
                Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        TempoButton(book){preview.stop()}
                        Text("По ролям",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        Switch(cast.enabled,{preview.stop();cast=cast.copy(enabled=it);role=0;model=Voices.group(chosen)},modifier=Modifier.semantics {contentDescription="Читать по ролям"})
                    }
                    if(cast.enabled) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            listOf("Автор","Она","Он").forEachIndexed {i,title ->
                                val id=when(i){1->cast.female;2->cast.male;else->chosen}
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if(role==i)m.primaryContainer else m.surface)
                                    .clickable {preview.stop();role=i;model=if(i==0)Voices.group(id) else 3}.padding(vertical=7.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally) {
                                    val ink=if(role==i)m.onPrimaryContainer else m.onSurface
                                    Text(title,color=ink,style=MaterialTheme.typography.labelLarge)
                                    Text(Voices.get(id).name,color=ink,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().clickable {cast=cast.copy(infer=!cast.infer)},verticalAlignment=Alignment.CenterVertically) {
                            Checkbox(checked=cast.infer,onCheckedChange={cast=cast.copy(infer=it)})
                            Column(Modifier.weight(1f)) {
                                Text("По контексту",style=MaterialTheme.typography.labelLarge)
                                Text("Для коротких ответов между знакомыми репликами. Возможны ошибки.",style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        if(chosen==cast.female || chosen==cast.male)
                            Text("Один из голосов совпадает с рассказчиком.",style=MaterialTheme.typography.labelSmall,color=m.primary)
                    } else Text(if(settings)"Выберите рассказчика для новых книг"+(if(book!=null)" и текущей книги." else ".")
                                else "Рассказчик сохранится для этой книги. ▶ выбирает голос для пробы. Нажмите «Выбрать», чтобы применить.",
                            style=MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        if(role!=0) {
                            val count=Voices.all.count { if(role==1) Voices.isFemale(it.id) else Voices.isMale(it.id) }
                            FilterChip(selected=model==3,onClick={preview.stop();model=3},label={Text("Все · $count")})
                        }
                        listOf("Supertonic 3", "Silero 5.6", "Семья", "", "Piper").forEachIndexed {i,title ->
                            if(i==3 || i==4 && !Voices.piperEnabled)return@forEachIndexed
                            if(role!=1 || i!=2)FilterChip(selected=model==i,onClick={preview.stop();model=i},label={Text(title)})
                        }
                        }
                        if(model==1 || model==2 || model==0 && diction) IconButton(modifier=Modifier.size(36.dp),onClick={preview.stop();dictionary=true}) {
                            InkIcon(Icons.Outlined.MenuBook,"Ударения Silero")
                        }
                    }
                    if(cast.enabled && book!=null && !refreshed && book.chapters.firstOrNull()?.uri?.contains("&rev=14")==false) {
                        TextButton(enabled=!rescanning,onClick={
                            rescanning=true
                            preview.stop()
                            scope.launch {
                                try {
                                    val chapters=withContext(Dispatchers.Default) {
                                        book.chapters.map { c->
                                            ensureActive()
                                            val rows=SpeechFiles.read(ctx.filesDir,book.id,android.net.Uri.parse(c.uri).lastPathSegment!!.toInt())
                                            c.copy(uri=Recast.chapter(c.uri,rows))
                                        }
                                    }
                                    val fresh=AppState.book(book.id)?:return@launch
                                    check(fresh.chapters==book.chapters)
                                    if(AppState.currentBookId==book.id && (AppState.playing || AppState.speechBusy))preview.pausedId=book.id
                                    PlaybackManager.invalidate(book.id)
                                    AppState.update(fresh.copy(chapters=chapters))
                                    AppState.persistAll()
                                    refreshed=true
                                    Toast.makeText(ctx,"Роли обновлены. Позиция и пометки сохранены.",Toast.LENGTH_SHORT).show()
                                } catch(e:CancellationException){throw e}
                                catch(e:Exception){Toast.makeText(ctx,"Не удалось обновить разметку книги",Toast.LENGTH_SHORT).show()}
                                finally {rescanning=false}
                            }
                        }) {Text(if(rescanning)"Проверяю главы…" else "Обновить роли старой книги")}
                    }
                    key(role,model) {
                        if(model==0) {
                            Row(Modifier.fillMaxWidth().clickable { preview.stop();diction=!diction }.padding(horizontal=8.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Русская дикция",style=MaterialTheme.typography.titleSmall)
                                    Text(if(diction)"Произношение Silero, тембр Supertonic. Требует больше времени."
                                        else "Оригинальное звучание Supertonic",style=MaterialTheme.typography.bodySmall)
                                }
                                Switch(diction,{ preview.stop();diction=it })
                            }
                        }
                        if(model==1 || model==2 || model==0 && diction || model==3) {
                            Row(Modifier.fillMaxWidth().clickable { preview.stop();expressive=!expressive }.padding(horizontal=8.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Интонация",style=MaterialTheme.typography.titleSmall)
                                    Text(if(expressive)"Паузы, окончания и акценты в вопросах"
                                        else "Обычная подача Silero",style=MaterialTheme.typography.bodySmall)
                                }
                                Switch(expressive,{ preview.stop();expressive=it },modifier=Modifier.semantics {contentDescription="Интонация речи"})
                            }
                        }
                        val roster = if(model==3) Voices.all.sortedByDescending { it.id in 15..22 } else Voices.all
                        for ((i,v) in roster.withIndex()) {
                            if((model!=3 && Voices.group(v.id)!=model) || role==1 && !Voices.isFemale(v.id) || role==2 && !Voices.isMale(v.id)) continue
                            val selected = v.id == selectedId
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if(selected) m.primary.copy(alpha=.15f) else m.surface)
                                .clickable {choose(v.id)}.padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                if (theatre) MaskPair(Modifier.size(40.dp),i)
                                else RadioButton(selected,onClick=null,modifier=Modifier.size(32.dp))
                                Column(Modifier.padding(horizontal=8.dp).weight(1f)) {
                                    Text(v.name,style=MaterialTheme.typography.titleMedium,color=if(selected)m.primary else m.onSurface)
                                    Text(v.profile,style=MaterialTheme.typography.bodySmall,color=m.onSurfaceVariant)
                                    if(preview.busy==v.id) Text("Готовим образец · справа отмена",style=MaterialTheme.typography.labelSmall,color=m.onSurfaceVariant)
                                }
                                if (selected && theatre) Text("✓",color=m.primary)
                                IconButton(onClick={choose(v.id);preview.play(scope,v.id, if(useBook) passage ?: Speech.SAMPLE else custom.takeIf { editing && it.isNotBlank() } ?: Speech.SAMPLE,diction,expressive)}) {
                                    if (preview.busy==v.id) CircularProgressIndicator(Modifier.size(21.dp).semantics {contentDescription="Отменить пробу · ${v.name}"}, strokeWidth=2.dp)
                                    else InkIcon(if(preview.sound==v.id) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                        "Образец · ${v.name}")
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                        }
                        if(model==2 && role!=1) FamilyPanel(familyVersion, {preview.stop()}, {familyChanged()})
                        TextButton(onClick={preview.stop();editing=!editing;useBook=false}) {
                            Text(if(editing)"Вернуть стандартную фразу" else "Попробовать свой текст")
                        }
                        if(editing) {
                            TextButton(onClick={preview.stop();useBook=false;custom="На берегу реки мы услышали тихий голос. Good evening! How was your journey?"}) {
                                Text("Подставить пример на двух языках")
                            }
                            if(expressive && (model in 1..3 || model==0 && diction)) {
                                TextButton(onClick={preview.stop();useBook=false;custom="Ты *слышишь* шум моря? Ты слышишь шум *моря*? В конце долгого путешествия мы вернулись домой. Вдалеке показались первые дома."}) {
                                    Text("Проверить интонацию и ударения")
                                }
                                Text("Выделите одно слово звёздочками, например «Ты *слышишь* шум моря?»",style=MaterialTheme.typography.bodySmall)
                            }
                            Text("Английский текст читает Supertonic. Для семейных голосов сохраняется обработка тембра, для Silero и Piper подбирается английский диктор.",style=MaterialTheme.typography.bodySmall)
                            OutlinedTextField(value=custom,onValueChange={preview.stop();useBook=false;custom=it.take(420)},
                                label={Text("Фраза для кнопки ▶")},minLines=2,maxLines=6,modifier=Modifier.fillMaxWidth())
                            val compare=selectedId in 10..22 || selectedId in 0..9 && diction
                            if(compare && (model==3 || model==Voices.group(selectedId))) {
                                val sample=custom.takeIf { it.isNotBlank() } ?: Speech.SAMPLE
                                Text("Сравнить · ${Voices.get(selectedId).name}",style=MaterialTheme.typography.titleSmall)
                                Text("Одна фраза в двух вариантах. Выбор для книги не изменится.",style=MaterialTheme.typography.bodySmall)
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    for(withTone in listOf(false,true)) {
                                        val playing=preview.mode==withTone && (preview.busy==selectedId || preview.sound==selectedId)
                                        OutlinedButton(onClick={
                                            preview.play(scope,selectedId,sample,diction,withTone)
                                        },modifier=Modifier.weight(1f),contentPadding=PaddingValues(6.dp)) {
                                            if(playing && preview.busy!=null) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp)
                                            else InkIcon(if(playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,null)
                                            Spacer(Modifier.width(4.dp))
                                            Text(if(withTone) "С интонацией" else "Обычно",style=MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                            Text("Пауза  <break time=\"500ms\"/>  ·  Абзац отделите пустой строкой.",
                                style=MaterialTheme.typography.bodySmall)
                            if(model==1 || model==2 || model==3) Text(
                                "Silero и семейные голоса понимают з+амок и зам+ок, <emphasis level=\"strong\">слово</emphasis> и <prosody rate=\"90%\" pitch=\"-5%\">фразу</prosody>.",
                                style=MaterialTheme.typography.bodySmall)
                        }
                        if(model>=1) TextButton(onClick={preview.stop();dictionary=true}) {Text("Словарь ударений")}
                        TextButton(onClick={preview.stop();terms=true}) {Text("Условия и лицензии")}
                    }
                    if(passage!=null) {
                        Row(Modifier.fillMaxWidth().clickable { preview.stop();useBook=!useBook }.padding(top=8.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Проба на тексте книги",style=MaterialTheme.typography.labelLarge)
                                Text(if(useBook) passage.orEmpty() else if(editing && custom.isNotBlank()) "Свой текст" else "Одинаковая фраза для сравнения",
                                    style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                            Switch(useBook,{preview.stop();useBook=it})
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceButton(book: Book, modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton(onClick={show=true},modifier=modifier,contentPadding=PaddingValues(horizontal=14.dp,vertical=8.dp)) {
        InkIcon(Icons.Outlined.Headphones,null,Modifier.size(20.dp))
        Spacer(Modifier.width(7.dp))
        Text(Voices.get(book.voice).name, maxLines=1,overflow=TextOverflow.Ellipsis)
    }
    if (show) VoicePicker(book) {show=false}
}
