package app.nocturne.books

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.security.DigestInputStream
import java.security.MessageDigest

/** Exactly the six signed family profiles, with precomputed reference conditioning.
 * The large speech encoder and the original recordings are not shipped. */
internal object ChatterVoices {
    private const val PREF="chatter.family.v1"
    private val modelNames=setOf("tokenizer.json","embed_tokens.onnx","embed_tokens.onnx_data",
        "language_model_q4.onnx","language_model_q4.onnx_data","decoder.onnx","decoder.ort","decoder-int8.onnx.data",
        "conditional_decoder.onnx_data")
    private val required=setOf("tokenizer.json","embed_tokens.onnx","embed_tokens.onnx_data",
        "language_model_q4.onnx","language_model_q4.onnx_data")+(0..5).map{"slot$it.bin"}
    private data class Entry(val name:String,val size:Long,val sha:String)
    private data class Pack(val id:String,val files:List<Entry>,val test:Boolean)
    @Volatile private var pack:Pack?=null
    @Volatile private var checked=false
    @Volatile private var active:ChatterCore?=null
    @Volatile var calls=0
        private set
    private val slotCalls=IntArray(6)
    private data class FailedKey(val index:Int,val text:String,val english:Boolean)
    private val failures=LinkedHashMap<FailedKey,Long>()
    @Synchronized fun callsForSlot(i:Int)=slotCalls.getOrElse(i){0}
    private fun prefs(c:Context)=c.getSharedPreferences("nocturne",0)
    private fun hex(bytes:ByteArray)=bytes.joinToString(""){"%02x".format(it.toInt() and 255)}
    @Synchronized private fun manifest(c:Context):Pack? {
        if(checked)return pack
        checked=true
        if(!android.os.Process.is64Bit())return null
        pack=runCatching {
            val data=c.assets.open("chatter/manifest.json").use{it.limited(65536)}
            val json=JSONObject(data.toString(Charsets.UTF_8))
            require(json.getString("format")=="nocturne.chatter.v1")
            val files=json.getJSONArray("files")
            val entries=(0 until files.length()).map { n ->
                val f=files.getJSONObject(n)
                val name=f.getString("name")
                val size=f.getLong("size")
                val sha=f.getString("sha256")
                require(name in modelNames || name in required)
                require(size in 1L..700_000_000L && sha.matches(Regex("[0-9a-f]{64}")))
                Entry(name,size,sha)
            }
            require(entries.map{it.name}.toSet().size==entries.size &&
                entries.map{it.name}.containsAll(required) &&
                entries.count{it.name=="decoder.onnx"||it.name=="decoder.ort"}==1)
            Pack(hex(MessageDigest.getInstance("SHA-256").digest(data)),entries,json.optBoolean("fixture",false))
        }.getOrNull()
        return pack
    }
    fun available(c:Context)=manifest(c)!=null
    fun enabled(c:Context):Boolean {
        val p=manifest(c)?:return false
        return prefs(c).getBoolean(PREF,!p.test)
    }
    // Reject a remapped/imported personal profile instead of silently pretending it is the same speaker.
    fun matches(c:Context,p:FamilyPack,i:Int):Boolean {
        if(i !in 0..5 || i !in p.names.indices || !enabled(c))return false
        val bundled=EdVoices.loadAssets(c)?:return false
        return p.names[i]==bundled.names[i] && p.vectors[i].contentEquals(bundled.vectors[i])
    }
    @Synchronized fun switch(c:Context,on:Boolean) {
        if(on)require(available(c))
        release()
        failures.clear()
        prefs(c).edit().putBoolean(PREF,on).apply()
        FamilyProfiles.load(c)
    }
    @Synchronized fun release() {
        active?.close();active=null
    }
    private fun materialize(c:Context,m:Pack):File {
        val collection=File(c.codeCacheDir,"chatter-assets")
        val ready=File(collection,m.id)
        if(ready.isDirectory && m.files.all { File(ready,it.name).length()==it.size })return ready
        collection.deleteRecursively()
        val tmp=File(collection,"install")
        require(tmp.mkdirs())
        try {
            require(collection.usableSpace>m.files.sumOf{it.size}+64L*1024*1024){"Недостаточно места для Chatterbox"}
            for(item in m.files) {
                if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
                val digest=MessageDigest.getInstance("SHA-256")
                val dst=File(tmp,item.name)
                DigestInputStream(c.assets.open("chatter/"+item.name),digest).use { input ->
                    dst.outputStream().use { output ->
                        val buffer=ByteArray(131072)
                        var count=0L
                        while(true) {
                            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
                            val n=input.read(buffer)
                            if(n<0)break
                            count+=n
                            require(count<=item.size)
                            output.write(buffer,0,n)
                        }
                        require(count==item.size)
                    }
                }
                require(hex(digest.digest())==item.sha){"Повреждён Chatterbox: "+item.name}
            }
            require(tmp.renameTo(ready))
            return ready
        } finally { tmp.deleteRecursively() }
    }
    @Synchronized fun render(c:Context,index:Int,text:String,english:Boolean):FloatArray {
        require(index in 0..5)
        val m=manifest(c)?:throw IOException("Chatterbox недоступен")
        if(!enabled(c))throw IOException("Chatterbox выключен")
        val began=android.os.SystemClock.elapsedRealtime()
        val key=FailedKey(index,text,english)
        failures[key]?.let {
            if(began-it<120000L)throw IOException("Chatterbox: фраза не синтезировалась; смените режим или повторите позже.")
            failures.remove(key)
        }
        android.util.Log.i("ChatterTrace","render request slot=$index warm=${active!=null}")
        val engine=active?:run {
            val path=materialize(c,m)
            android.util.Log.i("ChatterTrace","assets ready ms=${android.os.SystemClock.elapsedRealtime()-began}")
            ChatterCore(path,3) { message -> android.util.Log.i("ChatterTrace",message) }.also{active=it}
        }
        android.util.Log.i("ChatterTrace","engine ready slot=$index ms=${android.os.SystemClock.elapsedRealtime()-began}")
        // A failed direct synthesis is not an instruction to play Aidar instead.
        return try {
            engine.render(index,text,english).also {
                calls++
                slotCalls[index]++
                android.util.Log.i("ChatterTrace","render done slot=$index ms=${android.os.SystemClock.elapsedRealtime()-began}")
            }
        } catch(e:InterruptedIOException) { throw e }
        catch(e:Exception) {
            failures[key]=android.os.SystemClock.elapsedRealtime()
            while(failures.size>64)failures.remove(failures.keys.first())
            android.util.Log.w("ChatterTrace","render failed slot=$index cause=${e.javaClass.simpleName}")
            release()
            throw IOException("Chatterbox: не удалось озвучить. Можно вручную выбрать прежний режим.",e)
        }
    }
}
