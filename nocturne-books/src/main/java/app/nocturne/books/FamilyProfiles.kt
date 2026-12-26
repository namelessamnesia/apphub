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
                    param("expression",.04f,0f,.12f),param("pause",1f,.7f,1.6f),param("treble",0f,-4f,4f))
            }
            return FamilyPack(names,vectors("vectors",count),vectors("bases",2),defaults,
                obj.optInt("style",1).coerceIn(0,2),settings,obj.optBoolean("room",false))
        }
    }
    fun encode(): ByteArray {
        fun array(values: List<FloatArray>) = JSONArray(values.map { v -> JSONArray(v.map { it.toDouble() }) })
        return JSONObject().put("format","nocturne.openvoice.v2.1").put("names",JSONArray(names))
            .put("vectors",array(vectors)).put("bases",array(bases)).put("defaults",JSONArray(defaults)).put("style",style)
            .put("room",room).put("delivery",JSONArray(delivery.map {
                JSONObject().put("rate",it.rate.toDouble()).put("pitch",it.pitch.toDouble())
                    .put("expression",it.expression.toDouble()).put("pause",it.pause.toDouble())
                    .put("treble",it.treble.toDouble())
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
        publish(runCatching { FamilyPack.parse(file(ctx).readFully()) }.getOrNull() ?: embedded)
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
    fun read(pack:FamilyPack, index:Int, silero:Silero, text:String): ByteArray {
        val base=pack.defaults[index]
        val delivery=pack.delivery[index]
        val speaker=if(base==0) "aidar" else "eugene"
        val rng=Random(321)
        val signal=silero.speak(speaker,text,delivery,pack.style,ProfileAudio.RATE) { input ->
            val pcm=ProfileAudio.resample(input)
            val result=convert(pcm,pack.bases[base],pack.vectors[index],rng)
            ProfileAudio.balance(result,delivery.treble)
            result
        }
        if(signal.none { abs(it)>.0001f })return wave(signal,ProfileAudio.RATE)
        return ProfileAudio.normalize(signal,pack.style==2,pack.room)
    }
    private fun convert(pcm:FloatArray, source:FloatArray, target:FloatArray, rng:Random): FloatArray {
        val length=max(512,pcm.size/256*256)
        val full=FloatArray(length)
        val block=384*256
        val overlap=12*256
        var start=0
        while(start<length) {
            val end=min(length,start+block)
            val chunk=render(pcm.copyOfRange(start,min(end,pcm.size)).copyOf(end-start),source,target,rng)
            for (i in chunk.indices) {
                if(start>0 && i<overlap) {
                    val a=i.toFloat()/overlap
                    full[start+i]=full[start+i]*(1f-a)+a*chunk[i]
                } else full[start+i]=chunk[i]
            }
            if(end==length) break
            start=end-overlap
        }
        return full
    }
    fun release()=model.close()
}
