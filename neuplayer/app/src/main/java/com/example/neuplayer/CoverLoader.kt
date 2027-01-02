package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size

/** Must be called on a worker thread. API 28 has no ContentResolver.loadThumbnail. */
internal fun localCover(context: Context, uri: Uri, size: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= 29) {
        return try { context.contentResolver.loadThumbnail(uri, Size(size,size),null) }
        catch (_: Exception) { null }
    }
    return try {
        val reader = MediaMetadataRetriever()
        val picture = try {
            reader.setDataSource(context,uri)
            reader.embeddedPicture
        } finally { reader.release() } ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(picture,0,picture.size,opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        opts.inJustDecodeBounds = false
        val edge = maxOf(opts.outWidth,opts.outHeight)
        while (edge / opts.inSampleSize.coerceAtLeast(1) > size * 2) {
            opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
        }
        BitmapFactory.decodeByteArray(picture,0,picture.size,opts)
    } catch (_: Exception) { null }
}
