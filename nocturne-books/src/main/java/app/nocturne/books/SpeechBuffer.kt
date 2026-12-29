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

/** Times are media time. Only the initial/recovery thresholds scale with tempo.
 * A finite allocator limit and ExoPlayer's end-of-queue escape protect short books. */
internal object SpeechWatermarks {
    fun aheadUs(speed:Float)=(150_000_000L*speed.coerceIn(1f,1.6f)).toLong()
    fun startUs(speed:Float,recovering:Boolean)=
        ((if(recovering) 30_000_000L else 6_000_000L)*speed.coerceIn(.5f,2.5f)).toLong()
    // Cold family transfer needs two initial speech segments; after an underrun
    // waiting for thirty seconds of audio unnecessarily makes an audible gap longer.
    fun familyStartUs(speed:Float,recovering:Boolean)=
        ((if(recovering) 8_000_000L else 12_000_000L)*speed.coerceIn(.5f,2.5f)).toLong()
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
        val family=uri.getQueryParameter("v")?.toIntOrNull()?.let { it in 15..22 }==true
        val threshold=if(family) SpeechWatermarks.familyStartUs(parameters.playbackSpeed,parameters.rebuffering)
                      else SpeechWatermarks.startUs(parameters.playbackSpeed,parameters.rebuffering)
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
                withContext(Dispatchers.IO) {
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
