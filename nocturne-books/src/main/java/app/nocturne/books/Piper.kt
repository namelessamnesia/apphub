package app.nocturne.books

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.zip.ZipInputStream

/** One VITS model at a time. Only the shared phonemizer data needs a filesystem path. */
internal object Piper {
    private val names=listOf("irina","denis","dmitri","ruslan")
    fun detect(c:Context) {
        val files=c.assets.list("piper")?.toSet().orEmpty()
        Voices.piperEnabled="phones.zip" in files && names.all { "$it.onnx" in files && "$it.txt" in files }
    }
    private fun phones(c:Context):String {
        val root=File(c.noBackupFilesDir,"piper-phones-v1")
        val data=File(root,"espeak-ng-data")
        if(File(data,"ru_dict").isFile && File(data,"phondata").isFile)return data.path
        val tmp=File(c.noBackupFilesDir,"piper-unpack")
        tmp.deleteRecursively()
        check(tmp.mkdirs())
        try {
            ZipInputStream(c.assets.open("piper/phones.zip").buffered()).use { zip ->
                while(true) {
                    val entry=zip.nextEntry ?: break
                    require(entry.name.startsWith("espeak-ng-data/") && ".." !in entry.name.split('/'))
                    if(entry.isDirectory)continue
                    val dest=File(tmp,entry.name)
                    dest.parentFile!!.mkdirs()
                    dest.outputStream().buffered().use { zip.copyTo(it) }
                }
            }
            check(File(tmp,"espeak-ng-data/ru_dict").isFile && File(tmp,"espeak-ng-data/phondata").isFile)
            root.deleteRecursively()
            check(tmp.renameTo(root))
        } finally { tmp.deleteRecursively() }
        return data.path
    }
    fun open(c:Context,id:Int):OfflineTts {
        val path="piper/"+names[id-23]
        val model=OfflineTtsVitsModelConfig(model="$path.onnx",tokens="$path.txt",
            dataDir=phones(c),noiseScale=.62f,noiseScaleW=.68f)
        return OfflineTts(assetManager=c.assets,config=OfflineTtsConfig(
            model=OfflineTtsModelConfig(vits=model,numThreads=3)))
    }
}
