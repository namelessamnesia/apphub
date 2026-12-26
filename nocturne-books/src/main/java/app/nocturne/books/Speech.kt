package app.nocturne.books

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ConcatenatingMediaSource2
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.wav.WavExtractor
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.IOException
import java.io.InterruptedIOException

object Speech {
    const val SAMPLE = "На набережной зажглись фонари. Ты слышишь, как шумит море? Давай останемся здесь ещё немного."
    private var engine: OfflineTts? = null
    private var engineId = -1
    private var silero: Silero? = null
    private var family: FamilyRenderer? = null
    private val cache = object : LruCache<Pair<Int, String>, ByteArray>(12 * 1024 * 1024) {
        override fun sizeOf(key: Pair<Int, String>, value: ByteArray) = value.size
    }
    fun casting(c:Context):Casting = c.getSharedPreferences("nocturne",0).let {
        Casting(it.getBoolean("roles",false),it.getInt("female",1).takeIf(Voices::isFemale) ?: 1,
            it.getInt("male",5).takeIf(Voices::isMale) ?: 5,it.getBoolean("infer",false))
    }
    fun permitted(c: Context) = c.getSharedPreferences("speech-terms", 0).getBoolean("speech-14", false)
    fun accept(c: Context) { c.getSharedPreferences("speech-terms", 0).edit().putBoolean("speech-14", true).apply() }
    private fun load(c: Context): OfflineTts {
        val model = OfflineTtsSupertonicModelConfig(
            durationPredictor = "speech/duration_predictor.int8.onnx",
            textEncoder = "speech/text_encoder.int8.onnx",
            vectorEstimator = "speech/vector_estimator.int8.onnx",
            vocoder = "speech/vocoder.int8.onnx",
            ttsJson = "speech/tts.json",
            unicodeIndexer = "speech/unicode_indexer.bin",
            voiceStyle = "speech/voice.bin",
        )
        return OfflineTts(assetManager = c.assets, config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(supertonic = model, numThreads = 3)))
    }

    /** Called by the Media3 loader or preview worker, never from the UI. */
    @Synchronized fun render(c: Context, voice: Int, text: String): ByteArray {
        if (Thread.interrupted()) throw InterruptedIOException()
        check(permitted(c))
        val sid = Voices.get(voice).id
        val revision=c.getSharedPreferences("pronunciation",0).getLong("version",0)
        val familyVersion=if(sid in 15..22) FamilyProfiles.revision else 0L
        val key = sid to "$revision/$familyVersion/$text"
        cache.get(key)?.let { return it }
        // Avoid holding three large synthesis engines during A/B previews.
        if(sid !in 15..22) {
            family?.release()
            family=null
        }
        if(sid in 10..22) {
            engine?.release()
            engine=null
            engineId=-1
        } else {
            silero?.release()
            silero=null
        }
        if(sid in 15..22) {
            val pack=FamilyProfiles.pack ?: throw IOException("Подключите семейные голоса")
            val base=silero ?: Silero(c.applicationContext).also {silero=it}
            val render=family ?: FamilyRenderer(c.applicationContext).also {family=it}
            val wav=render.read(pack,sid-15,base,text)
            if(familyVersion!=FamilyProfiles.revision) throw InterruptedIOException()
            cache.put(key,wav)
            return wav
        }
        val speaker = Voices.get(sid).speaker
        if (speaker!=null) {
            val ru = silero ?: Silero(c.applicationContext).also { silero=it }
            return ru.render(speaker,text).also {cache.put(key,it)}
        }
        val piper=sid in 23..26
        val id=if(piper) sid else 0
        if(engineId!=id) {
            engine?.release()
            engine=null
            engineId=id
        }
        val model=engine ?: (if(piper) Piper.open(c,sid) else load(c)).also { engine=it }
        val aliases=c.getSharedPreferences("pronunciation",0).all.filterValues { it is String }.mapValues {it.value as String}
        val plan=SpeechPlan.make(text,aliases)
        val hz=model.sampleRate()
        val pcm=NarratorPacing.compose(plan,hz,1,1f) { piece ->
            if(Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val plain=piece.text.replace("+","")
            val audio=if(piper)model.generate(plain,sid=0,speed=if(sid==25) .90f else .95f)
                else model.generateWithConfig(plain,GenerationConfig(sid=sid,numSteps=5,
                    speed=.95f,extra=mapOf("lang" to "ru")))
            require(hz==audio.sampleRate)
            audio.samples
        }
        val bytes=wave(pcm,hz)
        cache.put(key, bytes)
        return bytes
    }

    @Synchronized fun release() {
        engine?.release()
        engine = null
        family?.release()
        family = null
        silero?.release()
        silero = null
        cache.evictAll()
    }
}

/** One Media3 window per chapter, one seekable PCM period per spoken phrase.
 * Only the look-ahead buffer is generated. No WAV of an entire book is stored. */
class BookSources(context: Context, private val audio: MediaSource.Factory = DefaultMediaSourceFactory(context))
    : MediaSource.Factory by audio {
    private val app = context.applicationContext
    private val speech = ProgressiveMediaSource.Factory(
        DataSource.Factory { ByteArrayDataSource(ByteArrayDataSource.UriResolver { uri ->
            try {
                val parts = uri.pathSegments
                val book = requireNotNull(uri.host).toLong()
                val line = SpeechFiles.read(app.filesDir, book, parts[0].toInt())[parts[1].toInt()]
                val paragraph=uri.getQueryParameter("p")=="1"
                Speech.render(app, parts[2].removeSuffix(".wav").toInt(), if(paragraph) line+"\u2029" else line)
            } catch (e: InterruptedIOException) { throw e }
            catch (e: Exception) { throw IOException("Сбой чтения фрагмента", e) }
            catch (e: LinkageError) { throw IOException("Модуль речи недоступен", e) }
        }) },
        ExtractorsFactory { arrayOf(WavExtractor()) },
    )
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri
        if (uri == null || uri.scheme != "nocturne") return audio.createMediaSource(mediaItem)
        val clock = ReadingClock.read(uri.toString())
        val narrator = Voices.get(uri.getQueryParameter("v")?.toIntOrNull() ?: 0).id
        val cast=Speech.casting(app)
        val joins=uri.getQueryParameter("j").orEmpty()
        val roles=uri.getQueryParameter("r").orEmpty()
        val edits=uri.getQueryParameter("o").orEmpty()
        val actors=uri.getQueryParameter("c").orEmpty()
        val builder = ConcatenatingMediaSource2.Builder().setMediaItem(mediaItem)
        clock.lengths.forEachIndexed { part, sec ->
            val voice=cast.voice(RoleEdits.resolve(RoleEdits.resolve(roles.getOrNull(part),actors.getOrNull(part)),edits.getOrNull(part)),narrator)
            val tail=if(joins.getOrNull(part+1)=='0') "?p=1" else ""
            val segment = Uri.parse("spoken://${uri.host}/${uri.lastPathSegment}/$part/$voice.wav$tail")
            builder.add(speech.createMediaSource(MediaItem.fromUri(segment)), sec * 1000L)
        }
        return builder.build()
    }
}

object SpeechPosition {
    /** ExoPlayer exposes real period times, MediaController only sees the combined window. */
    fun second(player: ExoPlayer?, uri: String, index: Int): Int? {
        if (player == null || player.currentMediaItemIndex != index) return null
        val timeline = player.currentTimeline
        if (index !in 0 until timeline.windowCount) return null
        val clock = ReadingClock.read(uri)
        val win = timeline.getWindow(index, Timeline.Window())
        if (win.isPlaceholder || win.lastPeriodIndex - win.firstPeriodIndex + 1 != clock.lengths.size) return null
        val part = player.currentPeriodIndex - win.firstPeriodIndex
        if (part !in clock.lengths.indices) return null
        val p = timeline.getPeriod(player.currentPeriodIndex, Timeline.Period())
        return clock.second(part, player.currentPosition - p.positionInWindowMs, p.durationMs)
    }

    fun seek(player: ExoPlayer?, uri: String, index: Int, second: Int): Long {
        val clock = ReadingClock.read(uri)
        val part = clock.part(second)
        val tl = player?.currentTimeline
        if (tl != null && index in 0 until tl.windowCount) {
            val win = tl.getWindow(index, Timeline.Window())
            if (!win.isPlaceholder && win.lastPeriodIndex - win.firstPeriodIndex + 1 == clock.lengths.size) {
                val p = tl.getPeriod(win.firstPeriodIndex + part, Timeline.Period())
                return p.positionInWindowMs + if (p.isPlaceholder) 0L else clock.offsetMs(second, part, p.durationMs)
            }
        }
        return clock.starts[part] * 1000L
    }
}
