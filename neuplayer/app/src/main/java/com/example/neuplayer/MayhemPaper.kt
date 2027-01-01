package com.example.neuplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap

// Зерно чёрной бумаги в темах Mayhem. Картинка `mayhem_paper.webp` — присланная текстура как есть (нейтральное серое, 1672×941,
// в среднем 9 из 255), её края сходятся, поэтому она просто повторяется один к одному. Ложится поверх всего экрана
// со сложением (BlendMode.Plus): тёмное получает светлые крупинки, светлое (текст, волна, обложки) почти не меняется.
// Яркость подобрана под палитры: в «Mayhem · Оранж» к почти чёрному фону добавляется 1× зерна, в «Mayhem · Серая» — 1,2× к тёмно-серому.
// Остальное оформление экрана в этих темах — только цвета и шрифт; волна «Сигнал» не затрагивается.

/** Картинка зерна: грузится один раз при первом показе темы. */
object MayhemPaper {
    private var app: Context? = null
    private var bmp: Bitmap? = null
    private var shader: ShaderBrush? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    /** Кисть с плиткой зерна (1 пиксель картинки = 1 пиксель экрана), null — если картинку не удалось загрузить. */
    @Synchronized
    fun brush(): ShaderBrush? = shader ?: app?.let { c ->
        val b = bmp ?: BitmapFactory.decodeResource(
            c.resources, R.drawable.mayhem_paper, BitmapFactory.Options().apply { inScaled = false }
        )?.also { bmp = it }
        b?.let { ShaderBrush(ImageShader(it.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)) }?.also { shader = it }
    }
}

/** Множитель яркости зерна: зерно складывается с фоном, поэтому это просто насколько заметны крупинки. */
private fun grain(gain: Float) = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            gain, 0f, 0f, 0f, 0f,
            0f, gain, 0f, 0f, 0f,
            0f, 0f, gain, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val orangeGrain = grain(1.0f)
private val grayGrain = grain(1.2f)

/**
 * Зерно бумаги поверх экрана в темах Mayhem (и в своих темах, сделанных на их основе, если они тёмные).
 * В остальных темах ничего не рисует и картинку не загружает.
 */
fun Modifier.mayhemFrame(): Modifier = drawWithCache {
    onDrawWithContent {
        drawContent()
        val c = Look.colors
        val gray = c.fx == MAYHEM_BW
        if (c.light || (!gray && c.fx != MAYHEM_RED)) return@onDrawWithContent
        val brush = MayhemPaper.brush() ?: return@onDrawWithContent
        drawRect(brush, colorFilter = if (gray) grayGrain else orangeGrain, blendMode = BlendMode.Plus)
    }
}
