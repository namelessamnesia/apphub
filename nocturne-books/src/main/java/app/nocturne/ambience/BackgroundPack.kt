package app.nocturne.ambience

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.util.zip.*
import kotlinx.coroutines.*

internal object BackgroundPack {
    private fun checksum(file:File):Long {
        val crc=CRC32()
        file.inputStream().use { input ->
            val buf=ByteArray(65536)
            while(true) {
                val n=input.read(buf)
                if(n<0)break
                crc.update(buf,0,n)
            }
        }
        return crc.value
    }

    suspend fun load(c:Context,uri:Uri):List<File> = withContext(Dispatchers.IO) {
        val dir=UserMedia.dir(c,UserMedia.Kind.Video)
        val stage=File(dir.parentFile,"pack-"+java.util.UUID.randomUUID())
        check(stage.mkdir())
        val added=mutableListOf<File>()
        val result=linkedSetOf<File>()
        try {
            val files=mutableListOf<File>()
            var total=0L
            var entries=0
            val buf=ByteArray(65536)
            ZipInputStream(requireNotNull(c.contentResolver.openInputStream(uri)).buffered()).use { zip ->
                while(true) {
                    val entry=zip.nextEntry ?: break
                    require(++entries<=256)
                    val name=entry.name.substringAfterLast('/')
                    val isMovie=!entry.isDirectory && !name.startsWith("._") && name.contains('.') &&
                        name.substringAfterLast('.').lowercase() in setOf("mp4","webm","m4v","mov","mkv")
                    val temp=File(stage,entries.toString())
                    temp.outputStream().buffered().use { out ->
                        var size=0L
                        while(true) {
                            currentCoroutineContext().ensureActive()
                            val n=zip.read(buf)
                            if(n<0)break
                            size+=n
                            total+=n
                            require(size<=UserMedia.MAX_BYTES && total<=(1024L shl 20))
                            if(isMovie)out.write(buf,0,n)
                        }
                    }
                    if(!isMovie){temp.delete();continue}
                    require(files.size<120)
                    val stem=name.substringBeforeLast('.').filter { it.isLetterOrDigit() || it in " -_" }.trim().take(58).ifEmpty { "Фон" }
                    val ext=name.substringAfterLast('.').lowercase()
                    val key=entry.crc.toString(16)
                    val file=File(stage,"$stem.$ext")
                    val target=if(file.exists()) File(stage,"$stem-$key.$ext") else file
                    if(target.exists()){temp.delete();continue}
                    check(temp.renameTo(target))
                    val probe=MediaMetadataRetriever()
                    try {
                        probe.setDataSource(target.path)
                        require(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes")
                    } finally { probe.release() }
                    files.add(target)
                }
            }
            require(files.isNotEmpty())
            for(file in files) {
                currentCoroutineContext().ensureActive()
                var target=File(dir,file.name)
                var i=2
                while(target.exists()) {
                    if(target.length()==file.length() && checksum(target)==checksum(file))break
                    target=File(dir,file.nameWithoutExtension+"-"+(i++)+"."+file.extension)
                }
                if(!target.exists()) {
                    check(file.renameTo(target))
                    added.add(target)
                }
                result.add(target)
            }
            UserMedia.bump()
            result.toList()
        } catch(e:Throwable) {
            added.forEach { it.delete() }
            throw e
        } finally { stage.deleteRecursively() }
    }
}
