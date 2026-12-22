package com.fourhand.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fourhand.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Stable indices keep themes from earlier backups. */
data class Palette(
    val id: String, val name: String,
    val bg0: Color, val bg1: Color, val text: Color, val muted: Color, val accent: Color, val gold: Color,
    val orb1: Color, val orb2: Color, val orb3: Color, val light: Boolean = false,
)

object Palettes {
    val all = listOf(
        Palette("night", "Ночь", Color(0xFF080C11), Color(0xFF101A26), Color(0xFFEAF0F6), Color(0xFF8D9DB0), Color(0xFF5B93D6), Color(0xFFE8D77A),
            Color(0x445B93D6), Color(0x30E8D77A), Color(0x338A6FD6)),
        Palette("graphite", "Графит", Color(0xFF080808), Color(0xFF161616), Color(0xFFF6EEE6), Color(0xFF9A948E), Color(0xFFD9CBBB), Color(0xFFE8D77A),
            Color(0x30F6EEE6), Color(0x20E8D77A), Color(0x1AFFFFFF)),
        Palette("azure", "Лазурь", Color(0xFF040A1C), Color(0xFF0B1F4A), Color(0xFFE6EEFF), Color(0xFF8CA2CC), Color(0xFF4F8DF5), Color(0xFFF2D98A),
            Color(0x554F8DF5), Color(0x302A5FD6), Color(0x332E3F9E)),
        Palette("parchment", "Пергамент", Color(0xFF110C07), Color(0xFF241A10), Color(0xFFF2E6D2), Color(0xFFA89880), Color(0xFFC9A66B), Color(0xFFE8D77A),
            Color(0x44C9A66B), Color(0x30A0522D), Color(0x30806040)),
        Palette("emerald", "Изумруд", Color(0xFF061210), Color(0xFF0E2A24), Color(0xFFE6F4EE), Color(0xFF86A89C), Color(0xFF3DBE98), Color(0xFFE8D77A),
            Color(0x443DBE98), Color(0x30E8D77A), Color(0x33207A6A)),
        Palette("wine", "Бордо", Color(0xFF12060A), Color(0xFF2B0E18), Color(0xFFF6E6EA), Color(0xFFB08F98), Color(0xFFD9607A), Color(0xFFE8D77A),
            Color(0x44D9607A), Color(0x30E8A05A), Color(0x33803050)),
        Palette("dusk", "Сумрак", Color(0xFF0A0714), Color(0xFF1C1236), Color(0xFFEEE8FA), Color(0xFF9D92BC), Color(0xFF9B7CF0), Color(0xFFE8D77A),
            Color(0x449B7CF0), Color(0x30D660A0), Color(0x332F4FBF)),
        Palette("cotton", "Хлопок", Color(0xFFF9F7F0), Color(0xFFF1EFE6), Color(0xFF19332F), Color(0xFF546561), Color(0xFF076651), Color(0xFF8D5123),
            Color(0x0E6FA99C), Color(0x11FFCB72), Color.Transparent, true),
        Palette("porcelain", "Фарфор", Color(0xFFF5F8FF), Color(0xFFEEF1FA), Color(0xFF1C2445), Color(0xFF4D5874), Color(0xFF374BA5), Color(0xFF914037),
            Color(0x0D927DE0), Color(0x157499EE), Color.Transparent, true),
        Palette("sakura", "Сакура", Color(0xFFFFF9F9), Color(0xFFFBEFEF), Color(0xFF402534), Color(0xFF765565), Color(0xFF953B59), Color(0xFF8F5321),
            Color(0x13EFADC6), Color(0x0CBA8AEF), Color.Transparent, true),
        Palette("lagoon", "Лагуна", Color(0xFF0C2328), Color(0xFF0B1B21), Color(0xFFF3F7F5), Color(0xFFB0C6C7), Color(0xFF87E1C4), Color(0xFFEFC886),
            Color(0x1920AE94), Color(0x19305673), Color.Transparent),
        Palette("ember", "Янтарь", Color(0xFF191919), Color(0xFF111111), Color(0xFFF7F1E9), Color(0xFFBFB9AF), Color(0xFFFFCB75), Color(0xFFF3AF9D),
            Color(0x17B17A37), Color.Transparent, Color.Transparent),
    )
}

/** Фоны: встроенные (assets/bg) и свои (filesDir/user, попадают в резервную копию автоматически). */
object BgStore {
    class Builtin(val id: String, val name: String, val asset: String)

    /**
     * Встроенные фоны: все .jpg/.jpeg/.png из app/src/main/assets/bg. Чтобы заменить или добавить фон,
     * достаточно положить файл в эту папку и пересобрать приложение, код менять не нужно.
     * Название в списке берётся из имени файла (подчёркивания → пробелы).
     */
    fun builtins(c: Context): List<Builtin> {
        val files = try { c.assets.list("bg")?.filter { it.lowercase().let { n -> n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") } }?.sorted() ?: emptyList() } catch (e: Exception) { emptyList() }
        return files.map { f ->
            val base = f.substringBeforeLast('.')
            Builtin("a:$base", base.replace('_', ' ').replaceFirstChar { it.uppercase() }, "bg/$f")
        }
    }

    private val cache = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 6
    }

    private fun dir(c: Context) = File(c.filesDir, "user").apply { mkdirs() }

    fun customs(c: Context): List<String> =
        (File(c.filesDir, "user").listFiles() ?: emptyArray())
            .filter { it.name.startsWith("bg-") && it.name.endsWith(".jpg") }
            .sortedBy { it.name }.map { "u:${it.name}" }

    @Synchronized fun clearCache() = cache.clear()

    @Synchronized fun cached(src: String, maxPx: Int): ImageBitmap? = cache["$src@$maxPx"]

    fun load(c: Context, src: String, maxPx: Int): ImageBitmap? {
        if (src.isEmpty()) return null
        synchronized(this) { cache["$src@$maxPx"]?.let { return it } }
        return try {
            fun open() = when {
                src.startsWith("a:") -> c.assets.open(builtins(c).first { it.id == src }.asset)
                src.startsWith("u:") -> File(dir(c), File(src.removePrefix("u:")).name).inputStream()
                else -> error("?")
            }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / (s * 2) >= maxPx / 2 && o.outHeight / (s * 2) >= maxPx / 2) s *= 2
            val bmp = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            val img = bmp?.asImageBitmap()
            if (img != null) synchronized(this) { cache["$src@$maxPx"] = img }
            img
        } catch (e: Exception) { null }
    }

    /** Копирует выбранную картинку в filesDir/user (до 1600 px по длинной стороне, с учётом поворота EXIF). */
    fun addCustom(c: Context, uri: Uri): String? = try {
        val res = c.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        res.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1600) s *= 2
        var bmp = res.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }!!
        val rot = try {
            res.openInputStream(uri)!!.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        } catch (e: Exception) { 0f }
        if (rot != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
        val name = "bg-${System.currentTimeMillis()}.jpg"
        FileOutputStream(File(dir(c), name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        "u:$name"
    } catch (e: Exception) { null }

    fun deleteCustom(c: Context, id: String) {
        if (id.startsWith("u:")) File(dir(c), File(id.removePrefix("u:")).name).delete()
        synchronized(this) { cache.keys.removeAll { it.startsWith("$id@") } }
    }
}

/** Загрузка фона без мерцания: если картинка уже в кэше, она берётся сразу. */
@Composable
fun rememberBg(src: String, maxPx: Int): State<ImageBitmap?> {
    val ctx = LocalContext.current.applicationContext
    return produceState(BgStore.cached(src, maxPx), src, maxPx) {
        value = BgStore.cached(src, maxPx) ?: withContext(Dispatchers.IO) { BgStore.load(ctx, src, maxPx) }
    }
}

/** Логотип 4hand: тёмный знак на бумажной скруглённой плашке (как иконка приложения). */
@Composable
fun PenLogo(size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.24f)
    Box(
        modifier.size(size).clip(shape).background(Color(0xFFEAE3D3)).border(1.dp, Color.Black.copy(alpha = 0.14f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.logo_pen), contentDescription = "Fourhand X", modifier = Modifier.fillMaxSize(0.94f))
    }
}
