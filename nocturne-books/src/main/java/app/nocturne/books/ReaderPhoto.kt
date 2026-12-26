package app.nocturne.books

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object ReaderPhoto {
    private fun path(c: Context, id: Long) = File(SpeechFiles.folder(c.filesDir,id),"paper.jpg")
    /** Persist a small, re-encoded private copy. No file-system paths from the picker are trusted. */
    suspend fun choose(c: Context, id: Long, source: Uri?) = withContext(Dispatchers.IO) {
        val file=path(c,id)
        if(source==null) return@withContext !file.exists() || file.delete()
        val tmp=File(file.parentFile,"paper.part")
        try {
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            val resolver=c.contentResolver
            resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,opts) }
            if(opts.outHeight<1 || opts.outWidth<1 || maxOf(opts.outWidth,opts.outHeight)>32000) return@withContext false
            opts.inJustDecodeBounds=false;opts.inSampleSize=1
            while(maxOf(opts.outHeight,opts.outWidth)/opts.inSampleSize>1800) opts.inSampleSize*=2
            val bmp=resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,opts) }
                ?:return@withContext false
            try {
                tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG,88,it) } && tmp.renameTo(file)
            } finally {bmp.recycle()}
        } catch(_:Exception) {false}
        finally {tmp.delete()}
    }
    @Composable
    fun Show(c: Context, id: Long, revision:Int, strength:Int) {
        val photo by produceState<Bitmap?>(null,id,revision) {
            value=withContext(Dispatchers.IO) {
                val file=path(c,id)
                if(!file.isFile) return@withContext null
                val o=BitmapFactory.Options().apply {inJustDecodeBounds=true}
                BitmapFactory.decodeFile(file.path,o)
                if(o.outWidth in 1..1900 && o.outHeight in 1..1900) BitmapFactory.decodeFile(file.path) else null
            }
        }
        photo?.let {Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,alpha=strength/100f)}
    }
}
