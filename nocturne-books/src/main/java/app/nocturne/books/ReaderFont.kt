package app.nocturne.books

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.text.font.*
import java.io.File
import kotlinx.coroutines.*

internal object ReaderFont {
    private fun path(ctx:Context,id:Long) = File(SpeechFiles.folder(ctx.filesDir,id),"typeface.ttf")
    suspend fun load(ctx:Context,id:Long) = withContext(Dispatchers.IO) {
        val file=path(ctx,id)
        if(file.isFile) runCatching {FontFamily(Typeface.createFromFile(file))}.getOrNull() else null
    }
    suspend fun install(ctx:Context,id:Long,uri:Uri):FontFamily? = withContext(Dispatchers.IO) {
        val file=path(ctx,id)
        val tmp=File.createTempFile("font-",".ttf",file.parentFile)
        try {
            val bytes=ctx.contentResolver.openInputStream(uri)?.use {it.limited(12*1024*1024)}
                ?: return@withContext null
            val magic=java.nio.ByteBuffer.wrap(bytes).int
            if(magic!=0x00010000 && magic!=0x4f54544f) return@withContext null
            tmp.writeBytes(bytes)
            val face=Typeface.Builder(tmp).build() ?: return@withContext null
            if(tmp.renameTo(file)) FontFamily(face) else null
        } catch(_:Exception) { null } finally { tmp.delete() }
    }
}
