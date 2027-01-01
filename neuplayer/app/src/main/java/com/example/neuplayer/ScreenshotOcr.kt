package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Список треков по снимкам экрана (Spotify, Яндекс Музыка, SoundCloud и т. п.).
 *
 * Распознавание текста идёт на телефоне: Tesseract (русский + английский, модели лежат в `assets/tessdata`), без интернета и ключей.
 * Картинку готовит `ShotPrep`, строки в треки превращает `ScreenshotParser`. ML Kit для этого не годится: в нём нет кириллицы.
 */
object ScreenshotOcr {
    private const val LANGS = "rus+eng"
    private val models = listOf("eng", "rus")

    /** Модели из assets копируются в `files/tess/tessdata` один раз: Tesseract читает их только с диска. */
    private fun dataRoot(ctx: Context): File {
        val root = File(ctx.filesDir, "tess")
        val dir = File(root, "tessdata")
        dir.mkdirs()
        for (m in models) {
            val f = File(dir, "$m.traineddata")
            if (f.exists() && f.length() > 1_000_000L) continue
            val tmp = File(dir, "$m.traineddata.tmp")
            ctx.assets.open("tessdata/$m.traineddata").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(f)) {
                tmp.copyTo(f, overwrite = true)
                tmp.delete()
            }
        }
        return root
    }

    /** Пиксели снимка; слишком большие картинки (больше ~4500 px по длинной стороне) читаются с уменьшением. */
    private fun decode(ctx: Context, uri: Uri): Triple<IntArray, Int, Int> {
        val resolver = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("Не удалось открыть картинку")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Это не картинка или формат не поддерживается")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4500) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IOException("Не удалось прочитать картинку")
        try {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            return Triple(px, bmp.width, bmp.height)
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Читает снимки по порядку и склеивает результат (снимки одного плейлиста идут внахлёст, повторы убираются).
     * `onProgress(сделано, всего)` зовётся из фонового потока.
     */
    suspend fun read(ctx: Context, uris: List<Uri>, onProgress: (Int, Int) -> Unit): List<ShotItem> =
        withContext(Dispatchers.Default) {
            val root = dataRoot(ctx)
            val api = TessBaseAPI()
            try {
                if (!api.init(root.absolutePath + "/", LANGS)) throw IOException("Не удалось запустить распознавание текста")
                // «разрозненный текст»: так находятся и названия, и исполнители в разных столбцах
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
                val pages = ArrayList<List<ShotItem>>()
                for ((i, uri) in uris.withIndex()) {
                    ensureActive()
                    onProgress(i, uris.size)
                    val (px, w, h) = decode(ctx, uri)
                    val gray = ShotPrep.prepare(px, w, h)
                    api.setImage(gray.px, gray.w, gray.h, 1, gray.w)
                    val hocr = api.getHOCRText(0).orEmpty()
                    pages.add(ScreenshotParser.parse(ScreenshotParser.parseHocr(hocr)))
                }
                onProgress(uris.size, uris.size)
                ScreenshotParser.merge(pages)
            } finally {
                api.recycle()
            }
        }
}
