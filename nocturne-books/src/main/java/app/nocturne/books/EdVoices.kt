package app.nocturne.books

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.*
import java.nio.*
import java.security.DigestInputStream
import java.security.MessageDigest
import kotlin.math.*

/** Only this build's pinned bundle is accepted. No executable data in .nvoice. */
internal object EdVoices {
    private const val HASH="5571ef7ad3336b67f318832b4d784a12f7d59c425e225e36760ff6752c5408d7"
    private const val MODE="ed.enabled.1"
    private fun dir(c:Context)=File(c.noBackupFilesDir,"ed-"+HASH.take(16))
    private fun prefs(c:Context)=c.getSharedPreferences("nocturne",0)
    @Volatile private var builtIn:FamilyPack?=null
    fun embedded()=builtIn!=null
    fun loadAssets(c:Context):FamilyPack? {
        if(!android.os.Process.is64Bit())return null
        return builtIn ?: runCatching {
            c.assets.open("ed/profiles").use { FamilyPack.parse(it.limited(131072)) }
                .also { require(it.names.size==6); builtIn=it }
        }.getOrNull()
    }
    fun installed(c:Context)=embedded() || File(dir(c),"ed.onnx").isFile
    fun enabled(c:Context)=prefs(c).getBoolean(MODE,embedded()) && installed(c)
    // Read only signed APK assets. Materialize lazily off the main thread, and
    // publish through an atomic directory rename after a complete verified copy.
    private fun runtimeDir(c:Context):File {
        if(!embedded())return dir(c)
        val id=c.assets.open("ed/checksum").bufferedReader().use { it.readLine() }
        require(id.matches(Regex("[0-9a-f]{64}")))
        val root=File(c.codeCacheDir,"ed-assets")
        val ready=File(root,id)
        if(ready.isDirectory)return ready
        root.deleteRecursively()
        val tmp=File(root,"install")
        require(tmp.mkdirs())
        val hash=MessageDigest.getInstance("SHA-256")
        try {
            for(name in listOf("ed.onnx")+(0..5).map { "slot"+it }) {
                DigestInputStream(c.assets.open("ed/"+name),hash).use { input ->
                    File(tmp,name).outputStream().use { input.copyTo(it,131072) }
                }
            }
            require(hash.digest().joinToString(""){"%02x".format(it.toInt() and 255)}==id)
            require(tmp.renameTo(ready))
            return ready
        } finally { tmp.deleteRecursively() }
    }
    @Volatile private var profile:FamilyPack?=null
    private fun reference(c:Context)=builtIn ?: profile ?: FamilyPack.parse(File(dir(c),"profiles").readBytes()).also {profile=it}
    fun matches(c:Context,p:FamilyPack,i:Int):Boolean {
        if(i !in 0..5 || !enabled(c))return false
        val r=reference(c)
        return r.names[i]==p.names[i] && r.vectors[i].contentEquals(p.vectors[i])
    }
    @Synchronized fun switch(c:Context,on:Boolean) {
        if(on) require(installed(c))
        release()
        prefs(c).edit().putBoolean(MODE,on).apply()
        FamilyProfiles.load(c)
    }
    @Synchronized fun install(c:Context,stream:InputStream) {
        require(android.os.Process.is64Bit())
        val dst=dir(c)
        val tmp=File(c.noBackupFilesDir,"ed-install")
        tmp.deleteRecursively()
        require(tmp.mkdir())
        try {
            val hash=MessageDigest.getInstance("SHA-256")
            DataInputStream(DigestInputStream(stream.buffered(131072),hash)).use { input ->
                require(input.readLong()==0x4e4f435445443031L)
                val buf=ByteArray(131072)
                fun take(name:String,limit:Int) {
                    var size=input.readInt()
                    require(size in 1..limit)
                    File(tmp,name).outputStream().use { out ->
                        while(size>0) {
                            val n=minOf(buf.size,size)
                            input.readFully(buf,0,n)
                            out.write(buf,0,n)
                            size-=n
                        }
                    }
                }
                take("ed.onnx",450000000)
                take("profiles",131072)
                repeat(6){take("slot"+it,16000000)}
                require(input.read()==-1)
            }
            require(hash.digest().joinToString(""){"%02x".format(it.toInt() and 255)}==HASH)
            val r=FamilyPack.parse(File(tmp,"profiles").readBytes())
            require(r.names.size==6)
            val p=FamilyProfiles.pack
            val combined=if(p==null)r else if(p.names.size>=6) {
                require((0..5).all { p.names[it]==r.names[it] && p.vectors[it].contentEquals(r.vectors[it]) })
                p
            } else {
                require(p.names==r.names.take(p.names.size) && p.vectors.indices.all { p.vectors[it].contentEquals(r.vectors[it]) })
                r.copy(delivery=p.delivery+r.delivery.drop(p.names.size),style=p.style,room=p.room)
            }
            if(!installed(c))require(tmp.renameTo(dst))
            profile=r
            FamilyProfiles.install(c,combined)
            switch(c,true)
        } finally { tmp.deleteRecursively() }
    }
    @Synchronized fun remove(c:Context) {
        switch(c,false)
        profile=null
        dir(c).deleteRecursively()
        File(c.codeCacheDir,"ed-assets").deleteRecursively()
    }
    private val env by lazy { OrtEnvironment.getEnvironment() }
    private var session:OrtSession?=null
    private var mappedModel:ByteBuffer?=null
    private var current=-1
    private var bank:OnnxTensor?=null
    private var params:OnnxTensor?=null
    @Volatile var calls=0
        private set
    @Synchronized fun release() {
        current=-1
        bank?.close();bank=null
        params?.close();params=null
        session?.close();session=null
        mappedModel=null
    }
    private const val DISTINCT="ed.distinct.v1"
    private var enhanced=false
    fun distinct(c:Context)=embedded() && prefs(c).getBoolean(DISTINCT,false)
    @Synchronized fun setDistinct(c:Context,on:Boolean) {
        prefs(c).edit().putBoolean(DISTINCT,on).apply()
        FamilyProfiles.load(c)
    }
    // Embedded model is signed APK data. Mapping its uncompressed asset avoids a
    // 421 MB extraction/second on-disk copy at every code-cache invalidation.
    // Imported legacy packs still use their verified private files.
    private fun embeddedModel(c:Context,opts:OrtSession.SessionOptions):OrtSession {
        val fd=try { c.assets.openFd("ed/ed.onnx") } catch(_:IOException) {
            return env.createSession(File(runtimeDir(c),"ed.onnx").absolutePath,opts)
        }
        val start=android.os.SystemClock.elapsedRealtime()
        return fd.use { asset ->
            require(asset.length==421291049L) { "Неверный размер встроенной модели" }
            asset.createInputStream().use { stream ->
                val mapped=stream.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY,asset.startOffset,asset.length)
                mapped.order(ByteOrder.nativeOrder())
                android.util.Log.i("FamilyStage","ed apk mapped bytes="+asset.length+" ms="+(android.os.SystemClock.elapsedRealtime()-start))
                env.createSession(mapped,opts).also { mappedModel=mapped }
            }
        }
    }
    private fun load(c:Context,i:Int,requested:Boolean):OrtSession {
        val model=session ?: OrtSession.SessionOptions().use { opts ->
            opts.setIntraOpNumThreads(2)
            opts.setInterOpNumThreads(1)
            opts.setCPUArenaAllocator(false)
            opts.setMemoryPatternOptimization(false)
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.EXTENDED_OPT)
            val open=android.os.SystemClock.elapsedRealtime()
            val next=if(embedded()) embeddedModel(c,opts)
                     else env.createSession(File(runtimeDir(c),"ed.onnx").absolutePath,opts)
            next.also {session=it; android.util.Log.i("FamilyStage","ed model open ms="+(android.os.SystemClock.elapsedRealtime()-open)+" pssKB="+android.os.Debug.getPss())}
        }
        val use=requested && "weight" in model.inputNames
        if(current!=i || enhanced!=use) {
            current=-1
            bank?.close();bank=null
            params?.close();params=null
            // Only the selected bank is read. No copy of all six slots to disk.
            val raw=if(embedded()) c.assets.open("ed/slot"+i).use { it.limited(16000000) }
                    else File(runtimeDir(c),"slot"+i).inputStream().use { it.limited(16000000) }
            val size=raw.size.toLong()
            val n=(size-81920)/4104
            require(n in 4L..3800L && size==81920+4104*n)
            var offset=0
            fun read(count:Int):FloatBuffer {
                val buf=ByteBuffer.allocateDirect(count).order(ByteOrder.LITTLE_ENDIAN)
                buf.put(raw,offset,count)
                offset+=count
                buf.flip()
                return buf.asFloatBuffer()
            }
            val rows=read(81920)
            if(use) {
                val strength=floatArrayOf(.40f,.20f,0f,.16f,.35f,.55f)[i]
                for(j in 0 until 1024) {
                    val target=rows[3072+j]
                    rows.put(3072+j,target+strength*(target-rows[2048+j]))
                }
            }
            params=OnnxTensor.createTensor(env,rows,longArrayOf(20,1024))
            bank=OnnxTensor.createTensor(env,read((4104*n).toInt()),longArrayOf(n,1026))
            enhanced=use
            current=i
        }
        return model
    }
    private fun infer(model:OrtSession,x:FloatArray):FloatArray {
        return OnnxTensor.createTensor(env,FloatBuffer.wrap(x),longArrayOf(x.size.toLong())).use { a ->
            val feed=mutableMapOf("audio" to a,"bank" to requireNotNull(bank),"params" to requireNotNull(params))
            val weight=if("weight" in model.inputNames)
                OnnxTensor.createTensor(env,FloatBuffer.wrap(floatArrayOf(if(!enhanced) .42f else if(current==2) .12f else .16f)),longArrayOf())
                else null
            weight.use { w ->
                if(w!=null) feed["weight"]=w
                model.run(feed).use {
                val b=(it[0] as OnnxTensor).floatBuffer
                require(b.remaining() in x.size-480..x.size)
                FloatArray(b.remaining()).also { z -> b.get(z) }
                }
            }
        }
    }
    private fun energy(z:FloatArray):FloatArray {
        val raw=FloatArray((z.size+159)/160)
        for(i in z.indices)raw[i/160]+=z[i]*z[i]
        val w=floatArrayOf(.002f,.018f,.089f,.232f,.318f,.232f,.089f,.018f,.002f)
        val e=FloatArray(raw.size){ i ->
            var s=0f
            for(k in w.indices)s+=w[k]*raw[(i+k-4).coerceIn(raw.indices)]
            sqrt(s+1e-8f)
        }
        val peak=e.maxOrNull()!!.coerceAtLeast(1e-5f)
        for(i in e.indices)e[i]/=peak
        return e
    }
    @Synchronized fun render(c:Context,i:Int,pcm:FloatArray,distinctMode:Boolean=false):FloatArray {
        if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
        val started=android.os.SystemClock.elapsedRealtime()
        val model=load(c,i,distinctMode)
        if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
        val src=ProfileAudio.atRate(pcm,ProfileAudio.RATE,16000)
        // Real left and right context, plus a silent guard for the decoder's last hop.
        val dst=FloatArray(src.size)
        var start=0
        while(start<src.size) {
            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
            val end=min(start+96000,src.size)
            val from=max(0,start-4800)
            val input=src.copyOfRange(from,min(src.size,end+4800))
            val before=android.os.SystemClock.elapsedRealtime()
            val part=infer(model,input.copyOf(input.size+960))
            android.util.Log.i("FamilyStage","ed infer slot="+i+" input="+input.size+" output="+part.size+" ms="+(android.os.SystemClock.elapsedRealtime()-before))
            for(at in start until end){
                val alpha=if(start==0)1f else min(1f,(at-start)/960f)
                dst[at]+=alpha*(part[at-from]-dst[at])
            }
            if(end==src.size)break
            start=end-960
        }
        val a=energy(src)
        val b=energy(dst)
        val gain=FloatArray(a.size){ ((a[it]+.001f)/(b[it]+.001f)).pow(.58f).coerceIn(.25f,1.6f) }
        for(j in dst.indices){
            val u=max(0f,(j-80)/160f)
            val k=u.toInt()
            dst[j]*=gain[k]+(u-k)*(gain[min(k+1,gain.lastIndex)]-gain[k])
        }
        val out=ProfileAudio.atRate(dst,16000,ProfileAudio.RATE).copyOf(pcm.size)
        EdEndings.restore(pcm,out)
        require(out.all{it.isFinite()} && out.any{abs(it)>.0001f})
        calls++
        android.util.Log.i("FamilyStage","ed total slot="+i+" samples="+out.size+" ms="+(android.os.SystemClock.elapsedRealtime()-started))
        return out
    }
}
