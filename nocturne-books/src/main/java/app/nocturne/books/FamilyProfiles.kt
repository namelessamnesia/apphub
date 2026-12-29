package app.nocturne.books

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.io.File
import java.io.InterruptedIOException
import java.util.Random
import kotlin.math.*

/** Only plain numbers and short display names can be imported. Never deserialize executable model files. */
internal data class FamilyPack(val names: List<String>, val vectors: List<FloatArray>, val bases: List<FloatArray>,
                              val defaults: List<Int>, val style: Int = 1,
                              val delivery:List<Delivery> = List(names.size){ Delivery() }, val room:Boolean=false) {
    companion object {
        fun parse(bytes: ByteArray): FamilyPack {
            require(bytes.size in 100..131072)
            val obj=JSONObject(String(bytes,Charsets.UTF_8))
            require(obj.getString("format")=="nocturne.openvoice.v2.1")
            fun vectors(key: String, count:Int): List<FloatArray> {
                val list=obj.getJSONArray(key)
                require(list.length()==count)
                return List(count) { i ->
                    val row=list.getJSONArray(i)
                    require(row.length()==256)
                    val vec=FloatArray(256) { row.getDouble(it).toFloat() }
                    require(vec.all { it.isFinite() && abs(it)<100 } && vec.sumOf { (it*it).toDouble() } in .0001..100000.0)
                    vec
                }
            }
            val labels=obj.getJSONArray("names")
            val count=labels.length()
            require(count in 1..8)
            val names=List(count) { labels.getString(it).trim() }
            require(names.distinct().size==count && names.all { Regex("""[\p{L}\p{N} .'-]{1,32}""").matches(it) })
            val defaults=List(count) { obj.optJSONArray("defaults")?.optInt(it,it%2)?.coerceIn(0,1) ?: (it%2) }
            val settings=List(count) { i ->
                val row=obj.optJSONArray("delivery")?.optJSONObject(i)
                fun param(key:String,initial:Float,low:Float,high:Float)=
                    row?.optDouble(key)?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(low,high) ?: initial
                Delivery(param("rate",.95f,.8f,1.15f),param("pitch",1f,.85f,1.15f),
                    param("expression",.04f,0f,.12f),param("pause",1f,.7f,1.6f),param("treble",0f,-4f,4f),
                    row?.optInt("englishActor",-1)?.takeIf { it in 5..9 } ?: -1)
            }
            return FamilyPack(names,vectors("vectors",count),vectors("bases",2),defaults,
                obj.optInt("style",1).coerceIn(0,2),settings,obj.optBoolean("room",false))
        }
    }
    // Preserve local settings and role IDs when the import just extends the same pack.
    fun extendFrom(previous:FamilyPack?):FamilyPack {
        if(previous==null || names.size<=previous.names.size ||
           names.take(previous.names.size)!=previous.names ||
           bases.indices.any { !bases[it].contentEquals(previous.bases[it]) } ||
           previous.vectors.indices.any { !vectors[it].contentEquals(previous.vectors[it]) })return this
        return copy(defaults=previous.defaults+defaults.drop(previous.names.size),
            delivery=previous.delivery+delivery.drop(previous.names.size),style=previous.style,room=previous.room)
    }
    fun encode(): ByteArray {
        fun array(values: List<FloatArray>) = JSONArray(values.map { v -> JSONArray(v.map { it.toDouble() }) })
        return JSONObject().put("format","nocturne.openvoice.v2.1").put("names",JSONArray(names))
            .put("vectors",array(vectors)).put("bases",array(bases)).put("defaults",JSONArray(defaults)).put("style",style)
            .put("room",room).put("delivery",JSONArray(delivery.map {
                JSONObject().put("rate",it.rate.toDouble()).put("pitch",it.pitch.toDouble())
                    .put("expression",it.expression.toDouble()).put("pause",it.pause.toDouble())
                    .put("treble",it.treble.toDouble()).put("englishActor",it.englishActor)
            })).toString().toByteArray()
    }
}

internal object FamilyProfiles {
    private fun file(ctx:Context) = AtomicFile(File(ctx.noBackupFilesDir,"family.nvoice"))
    var bundled=false
        private set
    @Volatile var pack: FamilyPack? = null
        private set
    var revision by mutableStateOf(0L)
        private set
    private fun publish(p: FamilyPack?) {
        pack=p
        Voices.personal=p?.names?.mapIndexed { i,name -> RussianVoice(15+i,name,"Семейный голос · офлайн") }.orEmpty()
        revision++
    }
    @Synchronized fun load(ctx:Context) {
        Piper.detect(ctx)
        val embedded=runCatching {
            ctx.assets.open("family.nvoice").use { FamilyPack.parse(it.limited(131072)) }
        }.getOrNull()
        bundled=embedded!=null
        val existing=runCatching { FamilyPack.parse(file(ctx).readFully()) }.getOrNull() ?: embedded
        val extra=EdVoices.loadAssets(ctx)
        val compatible=existing!=null && extra!=null && existing.names.size < extra.names.size &&
            existing.names==extra.names.take(existing.names.size) &&
            existing.vectors.indices.all { existing.vectors[it].contentEquals(extra.vectors[it]) }
        publish(if(existing==null || compatible) extra?.extendFrom(existing) ?: existing else existing)
    }
    @Synchronized fun install(ctx:Context, data:FamilyPack) {
        val f=file(ctx)
        val out=f.startWrite()
        try { out.write(data.encode()); f.finishWrite(out) }
        catch(t:Throwable){f.failWrite(out);throw t}
        publish(data)
    }
    @Synchronized fun remove(ctx:Context) {
        file(ctx).delete()
        load(ctx)
    }
}

/** Called serially by Speech. Convert an entire phrase where possible, with short overlaps to
 * cap activations on long sentences. No user samples are sent to a service or kept in the APK. */
internal class FamilyRenderer(private val ctx: Context) {
    private val env = OrtEnvironment.getEnvironment()
    private val model: OrtSession = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(3)
        options.setInterOpNumThreads(1)
        val file=File(ctx.codeCacheDir,"openvoice-18.onnx")
        val asset="silero/colour.onnx"
        if (!file.exists() || file.length()!=ctx.assets.open(asset).use { it.available().toLong() }) {
            val tmp=File.createTempFile("colour",".tmp",ctx.codeCacheDir)
            try {
                ctx.assets.open(asset).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(tmp.renameTo(file))
            } finally { tmp.delete() }
        }
        env.createSession(file.absolutePath,options)
    }
    private fun tensor(x:FloatArray, vararg dims:Long) =
        OnnxTensor.createTensor(env,FloatBuffer.wrap(x),dims)
    private fun render(pcm:FloatArray, source:FloatArray, target:FloatArray, rng:Random): FloatArray {
        if(Thread.currentThread().isInterrupted) throw InterruptedIOException()
        val spec=ProfileAudio.spectrum(pcm)
        val frames=(spec.size/513).toLong()
        val noise=FloatArray(frames.toInt()*192) { rng.nextGaussian().toFloat() }
        val inputs=mapOf("spec" to tensor(spec,1,513,frames),"source" to tensor(source,1,256,1),
            "target" to tensor(target,1,256,1),"noise" to tensor(noise,1,192,frames))
        val y=try {
            model.run(inputs).use { result ->
                val buffer=(result[0] as OnnxTensor).floatBuffer
                FloatArray(buffer.remaining()).also { buffer.get(it) }
            }
        } finally { inputs.values.forEach { it.close() } }
        require(y.size==frames.toInt()*256)
        return y
    }
    private var encoder:OrtSession?=null
    // English uses a different source actor. Measure its embedding instead of
    // pretending that this was generated by the Russian reference speaker.
    private fun reference(pcm:FloatArray):FloatArray {
        val session=encoder ?: OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            env.createSession(ctx.assets.open("silero/profile.onnx").use { it.readBytes() },options)
        }.also { encoder=it }
        val spec=ProfileAudio.spectrum(pcm.copyOf(pcm.size.coerceIn(16384,ProfileAudio.RATE*10)))
        return tensor(spec,1,513,(spec.size/513).toLong()).use { x ->
            session.run(mapOf("spec" to x)).use { out ->
                val buffer=(out[0] as OnnxTensor).floatBuffer
                require(buffer.remaining()==256)
                FloatArray(256).also { buffer.get(it) }
            }
        }
    }
    // Synthetic anchors in UI voice order, F1..M5 then the five Silero voices.
    private val factory by lazy {
        val anchors=JSONArray(ctx.assets.open("speech/diction.txt").bufferedReader().use { it.readText() })
        List(15) { i ->
            val row=anchors.getJSONArray(i)
            FloatArray(256) { row.getDouble(it).toFloat() }
        }
    }
    fun diction(pcm:FloatArray,source:Int,target:Int)=convert(pcm,factory[source],factory[target],Random(321))
    fun colour(pack:FamilyPack,index:Int,pcm:FloatArray,english:Boolean,expressive:Boolean=false,phrasing:Boolean=false,softTransfer:Boolean=false):FloatArray {
        val source=if(english)reference(pcm) else pack.bases[pack.defaults[index]]
        val target=pack.vectors[index]
        // One decoder pass. No mixing of unsynchronised voiced waveforms.
        val colour=if(!english && softTransfer)
            FloatArray(target.size) { .74f*target[it]+.26f*source[it] } else target
        val result=convert(pcm,source,colour,Random(321))
        if(expressive && !english) ProfileAudio.recoverConsonants(pcm,result)
        if(phrasing && expressive && !english)PhraseTrial.tail(pcm,result,PhraseTrial.contour(index))
        ProfileAudio.balance(result,pack.delivery[index].treble)
        return result
    }
    private fun convert(pcm:FloatArray, source:FloatArray, target:FloatArray, rng:Random): FloatArray {
        // Keep the last partial hop. Each join gets real context on both sides,
        // and the outer edges receive silent guard frames for the decoder.
        val length=max(512,(pcm.size+255)/256*256)
        val margin=20*256
        val full=FloatArray(length)
        val padded=FloatArray(length+2*margin)
        pcm.copyInto(padded,margin)
        val block=448*256
        val overlap=4*256
        var start=0
        while(start<length) {
            var end=min(length,start+block)
            // Move the crossfade to a quiet hop within the last 0.55 s.
            // Keep positions aligned with the encoder's 256-sample hop.
            if(end<length) {
                var best=Double.POSITIVE_INFINITY
                val limit=end
                for(at in limit downTo limit-48*256 step 256) {
                    var power=0.0
                    for(j in at-overlap until at) {
                        val v=pcm[j]
                        power+=v*v
                    }
                    if(power<best) { best=power; end=at }
                    if(best<.0002)break
                }
            }
            val chunk=render(padded.copyOfRange(start,end+2*margin),source,target,rng)
            for (i in 0 until end-start) {
                val a=if(start>0 && i<overlap) i.toFloat()/overlap else 1f
                full[start+i]=full[start+i]*(1f-a)+a*chunk[margin+i]
            }
            if(end==length)break
            start=end-overlap
        }
        return full
    }
    fun release() { encoder?.close(); model.close() }
}
