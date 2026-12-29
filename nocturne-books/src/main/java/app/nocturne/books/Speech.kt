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
    @Synchronized fun render(c: Context, voice: Int, text: String,
                             diction:Boolean=c.getSharedPreferences("nocturne",0).getBoolean("diction",true),
                             expressive:Boolean=c.getSharedPreferences("nocturne",0).getBoolean("intonation",true),
                             continues:Boolean=false,
                             // Optional in-memory test probe, scoped to this one render.
                             onInput:((english:Boolean,text:String)->Unit)?=null,
                             save:((Pair<Int,String>,ByteArray)->Unit)?=null): ByteArray {
        if (Thread.interrupted()) throw InterruptedIOException()
        check(permitted(c))
        val sid = Voices.get(voice).id
        val revision=c.getSharedPreferences("pronunciation",0).getLong("version",0)
        val familyVersion=if(sid in 15..22) FamilyProfiles.revision else 0L
        val clear=sid in 0..9 && diction
        val preset=RegisterTrial.forSlot(FamilyProfiles.pack,sid-15)
        val phraseKey=preset?.let { it.key+".phrasing" } ?: if(sid in 18..22)"phrasing.extra.${sid-15}" else null
        val phrasing=expressive && phraseKey!=null &&
            c.getSharedPreferences("nocturne",0).getBoolean(phraseKey,false)
        val trial=preset?.takeIf {
            c.getSharedPreferences("nocturne",0).getBoolean(it.key,false)
        }
        val softTransfer=sid in 15..22 && c.getSharedPreferences("nocturne",0).getBoolean("voice.blend.${sid-15}",false)
        val direct=sid in 15..20 && FamilyProfiles.pack?.let { ChatterVoices.matches(c,it,sid-15) }==true
        if(!ChatterVoices.enabled(c))ChatterVoices.release()
        val ed=!direct && sid in 15..20 && FamilyProfiles.pack?.let { EdVoices.matches(c,it,sid-15) }==true
        if(!ed) EdVoices.release()
        val distinctMode=ed && EdVoices.distinct(c)
        val key = sid to "${if(direct)"chatter1/" else ""}${if(distinctMode)"distinct1/" else ""}${if(ed)"ED1/" else ""}${if(softTransfer)"soft/" else ""}${if(phrasing)"phrase/" else ""}${trial?.key.orEmpty()}$clear/$expressive/$continues/$revision/$familyVersion/$text"
        if(onInput==null) {
            val existing=ChapterReserve.read(key) ?: cache.get(key)
            if(existing!=null) { save?.invoke(key,existing); return existing }
        }
        val aliases=c.getSharedPreferences("pronunciation",0).all.filterValues { it is String }.mapValues {it.value as String}
        if(direct) {
            // Direct reference-conditioned synthesis. Keep the original phonemes and
            // delivery; don't send family voice text through Silero or OpenVoice.
            val personal=requireNotNull(FamilyProfiles.pack)
            val index=sid-15
            val delivery=personal.delivery[index]
            EdVoices.release()
            engine?.release();engine=null;engineId=-1
            family?.release();family=null
            silero?.release();silero=null
            val directPlan=SpeechPlan.make(text,aliases)
            val plan=directPlan.mapIndexed { i,piece ->
                piece.copy(expressive=expressive,continues=continues && i==directPlan.lastIndex)
            }
            val signal=NarratorPacing.compose(plan,ProfileAudio.RATE,personal.style,delivery.pause) { piece ->
                val input=ChatterTokenizer.plain(piece.text,piece.english)
                onInput?.invoke(piece.english,input)
                val raw=ChatterVoices.render(c,index,input,piece.english)
                // All family engines use the existing 22.05 kHz PCM period format.
                val pcm=ProfileAudio.resample(raw)
                if(expressive)NarratorPacing.edges(pcm,ProfileAudio.RATE) else pcm
            }
            if(familyVersion!=FamilyProfiles.revision)throw InterruptedIOException()
            val output=if(signal.any{kotlin.math.abs(it)>.0001f})ProfileAudio.normalize(signal,personal.style==2,personal.room)
                else wave(signal,ProfileAudio.RATE)
            if(onInput==null) {cache.put(key,output);save?.invoke(key,output)}
            return output
        }
        val nativeRu=clear || sid in 10..22
        val plan=if(expressive && nativeRu) RussianProsody.plan(text,aliases,continues)
            else SpeechPlan.make(text,aliases)
        val pack=if(sid in 15..22) FamilyProfiles.pack ?: throw IOException("Нет семейного профиля") else null
        // Keep each Supertonic narrator distinct while obtaining Russian articulation
        // from a native model. English always stays with the original actor.
        val source=if(clear) intArrayOf(12,10,14,12,10,11,13,11,13,11)[sid] else sid
        val speaker=Voices.get(source).speaker
        val piper=sid in 23..26
        val needsEnglish=plan.any { it.english }
        val mixed=needsEnglish && plan.any { !it.english && it.text.isNotBlank() }
        if(pack==null && !clear) { family?.release(); family=null }
        if(source !in 10..22 || plan.none { !it.english }) { silero?.release(); silero=null }
        if(source in 10..22 && !needsEnglish) {
            engine?.release(); engine=null; engineId=-1
        }
        fun model(id:Int):OfflineTts {
            if(engineId!=id) {
                engine?.release()
                engine=null
                engineId=id
            }
            return engine ?: (if(id==0) load(c) else Piper.open(c,id)).also { engine=it }
        }
        val index=sid-15
        val delivery=pack?.delivery?.get(index) ?: Delivery(rate=if(source==13) .81f else .95f)
        val hz=when {
            pack!=null || clear -> ProfileAudio.RATE
            speaker!=null -> 24000
            piper && plan.any { !it.english } -> model(sid).sampleRate()
            else -> model(0).sampleRate()
        }
        val style=pack?.style ?: 1
        val signal=NarratorPacing.compose(plan,hz,style,delivery.pause) { piece ->
            if(Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val pcm=when {
                !piece.english && (pack!=null || speaker!=null) -> {
                    val ru=silero ?: Silero(c.applicationContext).also { silero=it }
                    val name=speaker ?: if(requireNotNull(pack).defaults[index]==0) "aidar" else "eugene"
                    val selected=trial?.applyTo(delivery) ?: delivery
                    val russian=if(phrasing && piece.expressive)selected.copy(phraseSlot=PhraseTrial.contour(index)) else selected
                    val input=ru.generate(name,piece,russian,onInput)
                    if(pack!=null || clear) ProfileAudio.resample(input) else input
                }
                !piece.english && piper -> model(sid).generate(piece.text.replace("+",""),sid=0,
                    speed=if(sid==25) .90f else .95f).samples
                else -> {
                    val id=when {
                        pack!=null && delivery.englishActor in 5..9 -> delivery.englishActor
                        pack!=null && expressive -> when(index%3) { 0 -> 6; 1 -> 9; else -> 7 }
                        sid<10 -> sid
                        sid==16 || sid==11 -> 7
                        Voices.isFemale(sid) -> sid%5
                        else -> 5+sid%5
                    }
                    val input=piece.text.replace("+","")
                    val audio=model(0).generateWithConfig(input,GenerationConfig(
                        sid=id,numSteps=if(piece.english && expressive) 8 else 6,
                        speed=if(!piece.english) delivery.rate else if(expressive) .93f else .95f,
                        extra=mapOf("lang" to if(piece.english) "en" else "ru")))
                    if(piece.english)onInput?.invoke(true,input)
                    ProfileAudio.atRate(audio.samples,audio.sampleRate,hz)
                }
            }
            val result=if(ed && !piece.english && pack!=null) {
                family?.release()
                family=null
                try {
                    EdVoices.render(c,index,pcm,distinctMode).also { ProfileAudio.balance(it,pack.delivery[index].treble) }
                } catch(e:InterruptedIOException) { throw e }
                catch(e:Exception) {
                    android.util.Log.w("EdVoices","Offline fallback",e)
                    EdVoices.release()
                    val fallback=family ?: FamilyRenderer(c.applicationContext).also { family=it }
                    fallback.colour(pack,index,pcm,false,piece.expressive,phrasing,softTransfer)
                }
            } else if(pack==null && (!clear || piece.english)) pcm else {
                val renderer=family ?: FamilyRenderer(c.applicationContext).also { family=it }
                if(pack!=null) renderer.colour(pack,index,pcm,piece.english,piece.expressive,phrasing,softTransfer)
                else renderer.diction(pcm,source,sid).also {
                    if(piece.expressive && !piece.english) ProfileAudio.recoverConsonants(pcm,it)
                }
            }
            val trimmed=when {
                piece.english && pack!=null && expressive -> NarratorPacing.englishEdges(pcm,result,hz)
                needsEnglish || piece.expressive -> NarratorPacing.edges(result,hz)
                else -> result
            }
            if(mixed) NarratorPacing.matchLevel(trimmed) else trimmed
        }
        if(familyVersion!=0L && familyVersion!=FamilyProfiles.revision)throw InterruptedIOException()
        val bytes=if((pack!=null || clear) && signal.any { kotlin.math.abs(it)>.0001f })
            ProfileAudio.normalize(signal,style==2,pack?.room==true) else wave(signal,hz)
        if(onInput==null) {
            cache.put(key, bytes)
            save?.invoke(key,bytes)
        }
        return bytes
    }

    @Synchronized fun release() {
        ChatterVoices.release()
        EdVoices.release()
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
                val began=android.os.SystemClock.elapsedRealtime()
                val slot=uri.getQueryParameter("v")
                android.util.Log.i("ChatterTrace","player source request v=$slot part=${parts[1]}")
                SpokenChapter.render(app,uri,line).also { android.util.Log.i("ChatterTrace","player PCM ready v=$slot bytes=${it.size} ms=${android.os.SystemClock.elapsedRealtime()-began}") }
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
        val route=SpokenChapter(app,uri)
        val builder = ConcatenatingMediaSource2.Builder().setMediaItem(mediaItem)
        clock.lengths.forEachIndexed { part, sec ->
            val segment=route.segment(part)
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
