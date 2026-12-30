package app.nocturne.books

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import app.nocturne.data.Book
import kotlinx.coroutines.*
import java.io.File
import java.io.RandomAccessFile
import java.io.IOException

/** Times are media time; the observed render ratio is wall time / media time. */
internal object SpeechWatermarks {
    fun aheadUs(speed:Float)=(150_000_000L*speed.coerceIn(1f,1.6f)).toLong()
    fun startUs(speed:Float,recovering:Boolean)=
        ((if(recovering) 30_000_000L else 6_000_000L)*speed.coerceIn(.5f,2.5f)).toLong()
    // Two completed segments establish a pace. The initial model open is not
    // counted as sustained throughput. Slow production needs a longer runway;
    // fast or cached renders retain the original low-latency start.
    fun familyStartUs(speed:Float,recovering:Boolean,ratio:Double?=null,waitingMs:Long=0L):Long {
        val tempo=speed.coerceIn(.5f,2.5f)
        val pressure=(ratio ?: 0.0)*tempo
        val extra=when {
            pressure<=.95 -> 0.0
            pressure<=1.25 -> 4.0
            pressure<=1.75 -> 8.0
            else -> 12.0
        }
        val reserve=if(recovering) 8.0+extra*.67 else 12.0+extra
        // Do not spend another 15–20 seconds chasing a larger startup buffer
        // after a slow cold model. Between 30 and 45s, cap additional reserve
        // progressively to 18s (still 50% over the fast 12s target).
        // Recovery after playback starts retains the throughput-based rule.
        val budgetCap=24.0-((waitingMs-30000L)/2500.0).coerceIn(0.0,6.0)
        val seconds=if(recovering) reserve else minOf(reserve,budgetCap)
        return (seconds*tempo*1_000_000L).toLong()
    }
}

/** Track the last three completed *playback* segments for each chapter. Never
 * measure preview or look-ahead work. Snapshot reads are non-blocking w.r.t.
 * inference, and an old/seeked chapter cannot retain a stale slow estimate. */
internal object SpeechPace {
    private data class Entry(var part:Int=-1,var at:Long=0,var began:Long=0,val ratios:ArrayDeque<Double> = ArrayDeque(),var count:Int=0)
    data class Snapshot(val ratio:Double?=null,val waitedMs:Long=0L)
    private val entries=LinkedHashMap<String,Entry>()
    private fun key(book:String,chapter:String)=book+"/"+chapter
    @Synchronized fun note(book:String,chapter:String,part:Int,wallMs:Long,mediaMs:Long,now:Long) {
        val id=key(book,chapter)
        val e=entries.getOrPut(id){Entry()}
        if(part<=e.part || now-e.at>90000L) {
            e.count=0;e.ratios.clear()
        }
        if(e.count==0)e.began=now-wallMs.coerceAtLeast(0L)
        e.part=part;e.at=now;e.count++
        if(e.count>1 && mediaMs>0) {
            if(e.ratios.size==3)e.ratios.removeFirst()
            e.ratios.addLast((wallMs.toDouble()/mediaMs).coerceIn(0.0,8.0))
        }
        while(entries.size>24)entries.remove(entries.keys.first())
    }
    @Synchronized fun snapshot(book:String,chapter:String,now:Long):Snapshot {
        val e=entries[key(book,chapter)] ?: return Snapshot()
        if(now-e.at>90000L)return Snapshot()
        return Snapshot(e.ratios.takeIf {it.isNotEmpty()}?.average(),(now-e.began).coerceAtLeast(0L))
    }
    fun ratio(book:String,chapter:String,now:Long):Double? = snapshot(book,chapter,now).ratio
}

/** A changing, real amount of rendered audio, not a fake percent or timer. */
internal data class SpeechBufferSnapshot(val book:Long=-1,val readySec:Int=0,val targetSec:Int=12,val slow:Boolean=false)
internal object SpeechBufferProgress {
    private val mutable=kotlinx.coroutines.flow.MutableStateFlow(SpeechBufferSnapshot())
    val state:kotlinx.coroutines.flow.StateFlow<SpeechBufferSnapshot> = mutable
    fun update(book:String?,ready:Long,target:Long,speed:Float,slow:Boolean) {
        val id=book?.toLongOrNull() ?: return
        val tempo=speed.coerceAtLeast(.1f)
        mutable.value=SpeechBufferSnapshot(id,(ready/tempo/1_000_000L).toInt().coerceAtLeast(0),
            (target/tempo/1_000_000L).toInt().coerceAtLeast(1),slow)
    }
}

class SpeechLoadControl : DefaultLoadControl() {
    private val period=Timeline.Period()
    private val window=Timeline.Window()
    private fun spokenUri(p:LoadControl.Parameters):Uri? {
        val t=p.timeline
        val i=t.getIndexOfPeriod(p.mediaPeriodId.periodUid)
        if(i==C.INDEX_UNSET)return null
        val w=t.getPeriod(i,period).windowIndex
        return t.getWindow(w,window).mediaItem.localConfiguration?.uri?.takeIf { it.scheme=="nocturne" }
    }
    override fun shouldContinueLoading(parameters:LoadControl.Parameters):Boolean {
        val normal=super.shouldContinueLoading(parameters)
        return normal || (parameters.bufferedDurationUs<SpeechWatermarks.aheadUs(parameters.playbackSpeed) &&
            allocator.totalBytesAllocated<16*1024*1024 && spokenUri(parameters)!=null)
    }
    override fun shouldStartPlayback(parameters:LoadControl.Parameters):Boolean {
        val uri=spokenUri(parameters) ?: return super.shouldStartPlayback(parameters)
        val pace=SpeechPace.snapshot(uri.host.orEmpty(),uri.lastPathSegment.orEmpty(),android.os.SystemClock.elapsedRealtime())
        val ratio=pace.ratio
        val family=uri.getQueryParameter("v")?.toIntOrNull()?.let { it in 15..22 }==true || ratio!=null
        val threshold=if(family) SpeechWatermarks.familyStartUs(parameters.playbackSpeed,parameters.rebuffering,ratio,pace.waitedMs)
                      else SpeechWatermarks.startUs(parameters.playbackSpeed,parameters.rebuffering)
        SpeechBufferProgress.update(uri.host,parameters.bufferedDurationUs,threshold,parameters.playbackSpeed,
            ratio!=null && ratio*parameters.playbackSpeed>1.25)
        return parameters.bufferedDurationUs>=threshold ||
            allocator.totalBytesAllocated>=12*1024*1024
    }
}

/** Resolve the same cast, per-line override and boundary flags for both paths. */
internal class SpokenChapter(context:Context,private val uri:Uri) {
    private val narrator=Voices.get(uri.getQueryParameter("v")?.toIntOrNull() ?: 0).id
    private val cast=Speech.casting(context)
    private val joins=uri.getQueryParameter("j").orEmpty()
    private val roles=uri.getQueryParameter("r").orEmpty()
    private val edits=uri.getQueryParameter("o").orEmpty()
    private val actors=uri.getQueryParameter("c").orEmpty()
    private fun voiceAt(part:Int):Int {
        val role=RoleEdits.resolve(RoleEdits.resolve(roles.getOrNull(part),actors.getOrNull(part)),edits.getOrNull(part))
        return cast.voice(role,narrator)
    }
    fun segment(part:Int):Uri {
        val voice=voiceAt(part)
        val tail=when(joins.getOrNull(part+1)) { '0' -> "?p=1"; '1' -> "?join=1"; else -> "" }
        val next=cast.enabled && part+1<joins.length && voiceAt(part+1)!=voice
        val prev=cast.enabled && part>0 && voiceAt(part-1)!=voice
        val mix=when {
            next && joins[part+1]=='1' -> "aside"
            next -> "reply"
            prev -> "entry"
            else -> ""
        }
        val extra=if(mix.isEmpty())"" else (if(tail.isEmpty())"?" else "&")+"mix="+mix
        return Uri.parse("spoken://${uri.host}/${uri.lastPathSegment}/$part/$voice.wav$tail$extra")
    }
    companion object {
        fun render(c:Context,uri:Uri,line:String,save:((Pair<Int,String>,ByteArray)->Unit)?=null):ByteArray =
            Speech.render(c,uri.pathSegments[2].removeSuffix(".wav").toInt(),
                if(uri.getQueryParameter("p")=="1") line+"\u2029" else line,
                continues=uri.getQueryParameter("join")=="1",save=save).let { raw ->
                    val mix=uri.getQueryParameter("mix")
                    if(save!=null || mix==null || '<' in line)raw
                    else DialogueLevel.apply(raw,if(mix=="aside" && line.any { it in "?!…" })"reply" else mix,FamilyProfiles.pack?.style==2)
                }
    }
}

/** One explicit chapter reserve. Unlink immediately so no recording survives process exit.
 * Index by the full synthesis key, never just a chapter number or a voice ID. */
internal object ChapterReserve {
    private const val limit=192L*1024*1024
    private class Store(dir:File,val capacity:Long=limit):java.io.Closeable {
        val file=File.createTempFile("chapter-",".pcm",dir).let { path ->
            val fd=RandomAccessFile(path,"rw")
            if(!path.delete()){fd.close();throw IOException("Не удалось создать временный буфер")}
            fd
        }
        val index=mutableMapOf<Pair<Int,String>,Pair<Long,Int>>()
        fun append(key:Pair<Int,String>,bytes:ByteArray) {
            if(key in index)return
            val position=file.length()
            if(position+bytes.size>capacity)throw IOException("Глава превышает 192 МБ")
            file.seek(position)
            file.write(bytes)
            index[key]=position to bytes.size
        }
        fun read(key:Pair<Int,String>):ByteArray? {
            val (pos,size)=index[key] ?: return null
            file.seek(pos)
            return ByteArray(size).also { file.readFully(it) }
        }
        override fun close()=file.close()
    }
    private var store:Store?=null
    @Volatile var hits=0
        private set
    @Synchronized fun read(key:Pair<Int,String>):ByteArray?=try {
        (store?.read(key) ?: active?.read(key) ?: pending?.read(key))?.also { hits++ }
    } catch(_:IOException) { clear(); null }
    @Synchronized fun clear() {
        val old=store
        store=null
        runCatching { old?.close() }
    }
    @Synchronized private fun publish(next:Store) {
        clear()
        store=next
        hits=0
    }
    suspend fun prepare(c:Context,book:Book,chapter:Int,progress:(Int,Int)->Unit) {
        require(book.isText && Speech.permitted(c))
        val uri=Uri.parse(book.chapters[chapter].uri+"&v="+book.voice)
        val route=SpokenChapter(c,uri)
        val lines=withContext(Dispatchers.IO) { SpeechFiles.read(c.filesDir,book.id,requireNotNull(uri.lastPathSegment).toInt()) }
        require(lines.size==ReadingClock.read(uri.toString()).lengths.size)
        val next=Store(c.cacheDir)
        var complete=false
        try {
            progress(0,lines.size)
            for(i in lines.indices) {
                currentCoroutineContext().ensureActive()
                runInterruptible(Dispatchers.IO) {
                    SpokenChapter.render(c,route.segment(i),lines[i],next::append)
                }
                progress(i+1,lines.size)
            }
            currentCoroutineContext().ensureActive()
            publish(next)
            complete=true
        } finally { if(!complete)next.close() }
    }

    private var active:Store?=null
    private var pending:Store?=null
    @Volatile var preparedParts=0
        private set

    // A single service worker owns both slots. Publish each complete WAV immediately.
    // Never hold this lock during synthesis, which itself consults read().
    @Synchronized private fun rotate(promote:Boolean) {
        runCatching { active?.close() }
        active=if(promote) pending else null
        if(!promote)runCatching { pending?.close() }
        pending=null
        preparedParts=0
    }
    @Synchronized private fun appendAhead(key:Pair<Int,String>,bytes:ByteArray) {
        requireNotNull(pending).append(key,bytes)
        preparedParts++
    }
    private var owner:Job?=null
    fun follow(context:Context,player:androidx.media3.exoplayer.ExoPlayer):Job {
        val app=context.applicationContext
        val prior=owner
        prior?.cancel()
        return CoroutineScope(Dispatchers.Main).launch {
            prior?.join()
            var current:Uri?=null
            var target:Uri?=null
            var lines=emptyList<String>()
            var route:SpokenChapter?=null
            var cursor=0
            try {
                while(isActive) {
                    delay(400)
                    val now=player.currentMediaItem?.localConfiguration?.uri?.takeIf { it.scheme=="nocturne" }
                    val index=player.nextMediaItemIndex
                    val next=if(now==null || index==C.INDEX_UNSET || index==player.currentMediaItemIndex) null
                        else player.getMediaItemAt(index).localConfiguration?.uri?.takeIf { it.scheme=="nocturne" }
                    if(now!=current || next!=target) {
                        withContext(Dispatchers.IO) { rotate(now!=null && now==target) }
                        current=now
                        target=next
                        lines=emptyList()
                        route=null
                        cursor=0
                        continue
                    }
                    if(next==null || !player.isPlaying || cursor<0 ||
                        player.totalBufferedDuration<20000L*player.playbackParameters.speed.coerceAtLeast(.5f))continue
                    try {
                        withContext(Dispatchers.IO) {
                            if(route==null) {
                                lines=SpeechFiles.read(app.filesDir,requireNotNull(next.host).toLong(),
                                    requireNotNull(next.lastPathSegment).toInt())
                                route=SpokenChapter(app,next)
                                val dir=app.cacheDir
                                if(dir.usableSpace<96L*1024*1024)throw IOException("Мало места")
                                val slot=Store(dir,64L*1024*1024)
                                synchronized(ChapterReserve) { pending=slot }
                            }
                            if(cursor<lines.size) {
                                ensureActive()
                                SpokenChapter.render(app,requireNotNull(route).segment(cursor),lines[cursor],::appendAhead)
                                cursor++
                            }
                            if(cursor>=lines.size)cursor=-1
                        }
                    } catch(e:CancellationException) { throw e }
                    catch(_:Exception) { cursor=-1 }
                    catch(_:LinkageError) { cursor=-1 }
                }
            } finally { withContext(NonCancellable+Dispatchers.IO) { rotate(false) } }
        }.also { owner=it }
    }
}
