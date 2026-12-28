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
}

class SpeechLoadControl : DefaultLoadControl() {
    private val period=Timeline.Period()
    private val window=Timeline.Window()
    private fun spoken(p:LoadControl.Parameters):Boolean {
        val t=p.timeline
        val i=t.getIndexOfPeriod(p.mediaPeriodId.periodUid)
        if(i==C.INDEX_UNSET)return false
        val w=t.getPeriod(i,period).windowIndex
        return t.getWindow(w,window).mediaItem.localConfiguration?.uri?.scheme=="nocturne"
    }
    override fun shouldContinueLoading(parameters:LoadControl.Parameters):Boolean {
        val normal=super.shouldContinueLoading(parameters)
        return normal || (parameters.bufferedDurationUs<SpeechWatermarks.aheadUs(parameters.playbackSpeed) &&
            allocator.totalBytesAllocated<16*1024*1024 && spoken(parameters))
    }
    override fun shouldStartPlayback(parameters:LoadControl.Parameters):Boolean {
        if(!spoken(parameters))return super.shouldStartPlayback(parameters)
        return parameters.bufferedDurationUs>=SpeechWatermarks.startUs(parameters.playbackSpeed,parameters.rebuffering) ||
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
    fun segment(part:Int):Uri {
        val role=RoleEdits.resolve(RoleEdits.resolve(roles.getOrNull(part),actors.getOrNull(part)),edits.getOrNull(part))
        val voice=cast.voice(role,narrator)
        val tail=when(joins.getOrNull(part+1)) { '0' -> "?p=1"; '1' -> "?join=1"; else -> "" }
        return Uri.parse("spoken://${uri.host}/${uri.lastPathSegment}/$part/$voice.wav$tail")
    }
    companion object {
        fun render(c:Context,uri:Uri,line:String,save:((Pair<Int,String>,ByteArray)->Unit)?=null):ByteArray =
            Speech.render(c,uri.pathSegments[2].removeSuffix(".wav").toInt(),
                if(uri.getQueryParameter("p")=="1") line+"\u2029" else line,
                continues=uri.getQueryParameter("join")=="1",save=save)
    }
}

/** One explicit chapter reserve. Unlink immediately so no recording survives process exit.
 * Index by the full synthesis key, never just a chapter number or a voice ID. */
internal object ChapterReserve {
    private const val limit=192L*1024*1024
    private class Store(dir:File):java.io.Closeable {
        val file=File.createTempFile("chapter-",".pcm",dir).let { path ->
            val fd=RandomAccessFile(path,"rw")
            if(!path.delete()){fd.close();throw IOException("Не удалось создать временный буфер")}
            fd
        }
        val index=mutableMapOf<Pair<Int,String>,Pair<Long,Int>>()
        fun append(key:Pair<Int,String>,bytes:ByteArray) {
            if(key in index)return
            val position=file.length()
            if(position+bytes.size>limit)throw IOException("Глава превышает 192 МБ")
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
        store?.read(key)?.also { hits++ }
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
        val lines=withContext(Dispatchers.IO) { SpeechFiles.read(c.filesDir,book.id,chapter) }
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
}
