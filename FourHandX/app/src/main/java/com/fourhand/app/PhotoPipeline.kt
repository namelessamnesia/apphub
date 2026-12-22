package com.fourhand.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.fourhand.app.analysis.Gray
import java.io.File
import kotlin.math.max

/** Работа с растровыми изображениями (всё локально, без сети). Анализ идёт на Gray, без android.*. */
object PhotoPipeline {

    /** Загружает фото с учётом EXIF-поворота и уменьшает до maxSide по длинной стороне. */
    fun load(ctx: Context, uri: Uri, maxSide: Int = 2000): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val rot = runCatching { ctx.contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } }.getOrNull() ?: 0f
        if (raw == null) null else rotate(fit(raw, maxSide), rot)
    } catch (e: Throwable) { null }

    fun rotate(b: Bitmap, deg: Float): Bitmap {
        if (deg == 0f) return b
        val m = Matrix().apply { postRotate(deg) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    fun fit(b: Bitmap, maxSide: Int): Bitmap {
        val l = max(b.width, b.height)
        if (l <= maxSide) return b
        val f = maxSide.toFloat() / l
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }

    fun toGray(b: Bitmap): Gray {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Gray.fromArgb(b.width, b.height, px)
    }

    fun toBitmap(g: Gray): Bitmap {
        val px = IntArray(g.w * g.h)
        for (i in px.indices) { val v = g.d[i].toInt().coerceIn(0, 255); px[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        return Bitmap.createBitmap(px, g.w, g.h, Bitmap.Config.ARGB_8888)
    }

    fun saveJpeg(b: Bitmap, f: File, quality: Int = 85) {
        f.parentFile?.mkdirs()
        f.outputStream().use { check(b.compress(Bitmap.CompressFormat.JPEG, quality, it)) }
    }

    fun decodeFile(f: File, maxSide: Int = 1200): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (max(o.outWidth, o.outHeight) / s > maxSide * 2) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    } catch (e: Throwable) { null }
}
