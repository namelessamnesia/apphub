package app.nocturne.books

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import org.pytorch.IValue
import org.pytorch.LiteModuleLoader
import org.pytorch.Module
import org.pytorch.Tensor
import java.io.File
import java.io.InterruptedIOException
import java.util.Random
import kotlin.math.*

/** Only plain numbers and short display names can be imported. Never deserialize executable model files. */
internal data class FamilyPack(val names: List<String>, val vectors: List<FloatArray>, val bases: List<FloatArray>,
                              val defaults: List<Int>, val style: Int = 1) {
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
            return FamilyPack(names,vectors("vectors",count),vectors("bases",2),defaults, obj.optInt("style",1).coerceIn(0,2))
        }
    }
    fun encode(): ByteArray {
        fun array(values: List<FloatArray>) = JSONArray(values.map { v -> JSONArray(v.map { it.toDouble() }) })
        return JSONObject().put("format","nocturne.openvoice.v2.1").put("names",JSONArray(names))
            .put("vectors",array(vectors)).put("bases",array(bases)).put("defaults",JSONArray(defaults)).put("style",style)
            .toString().toByteArray()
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
    private val model: Module = LiteModuleLoader.loadModuleFromAsset(ctx.assets, "silero/colour.ptl")
    private fun tensor(x:FloatArray, vararg dims:Long) = IValue.from(Tensor.fromBlob(x,dims))
    private fun render(pcm:FloatArray, source:FloatArray, target:FloatArray): FloatArray {
        if(Thread.currentThread().isInterrupted) throw InterruptedIOException()
        val spec=ProfileAudio.spectrum(pcm)
        val frames=(spec.size/513).toLong()
        val rng=Random(321)
        val noise=FloatArray(frames.toInt()*192) { rng.nextGaussian().toFloat() }
        val y=model.forward(tensor(spec,1,513,frames),tensor(source,1,256,1),tensor(target,1,256,1),
            tensor(noise,1,192,frames)).toTensor().dataAsFloatArray
        require(y.size==frames.toInt()*256)
        return y
    }
    fun read(pack:FamilyPack, index:Int, silero:Silero, text:String): ByteArray {
        val base=pack.defaults[index]
        val spoken=silero.render(if(base==0) "aidar" else "eugene",text)
        val pcm=ProfileAudio.resample(spoken)
        val length=pcm.size/256*256
        val full=FloatArray(length)
        val block=384*256
        val overlap=12*256
        var start=0
        while(start<length) {
            val end=min(length,start+block)
            val chunk=render(pcm.copyOfRange(start,end),pack.bases[base],pack.vectors[index])
            for (i in chunk.indices) {
                if(start>0 && i<overlap) {
                    val a=i.toFloat()/overlap
                    full[start+i]=full[start+i]*(1f-a)+a*chunk[i]
                } else full[start+i]=chunk[i]
            }
            if(end==length) break
            start=end-overlap
        }
        return ProfileAudio.normalize(NarratorPacing.apply(full,text,pack.style),pack.style==2)
    }
    fun release()=model.destroy()
}
