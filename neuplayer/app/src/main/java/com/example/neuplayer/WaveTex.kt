package com.example.neuplayer

import android.content.Context
import android.graphics.*

/** Волны, залитые настоящими картинками-текстурами: форма — громкость трека. */
object WaveTex {
    private val res = mapOf(
        "aleph" to R.drawable.tx_aleph, // волна платы для тем Aleph (tools/build_aleph_art.py)
        "moire" to R.drawable.tx_moire, "flame" to R.drawable.tx_flame,
        "noise" to R.drawable.tx_noise, "aurora" to R.drawable.tx_aurora,
        "chrome" to R.drawable.tx_chrome, "grunge" to R.drawable.tx_grunge, "oil" to R.drawable.tx_liquid,
        "toner" to R.drawable.tx_toner, "dither" to R.drawable.tx_dither, "glitch" to R.drawable.tx_glitch,
        "leaf" to R.drawable.tx_leaf,
        "orb" to R.drawable.orb_frames,
        // волны из картинок (плёнки, негативы, коллаж): res/drawable-nodpi/wv_*.webp, tools/build_wave_strips.py
        "col_purple" to R.drawable.wv_col_purple, "col_moon" to R.drawable.wv_col_moon, "col_ridge" to R.drawable.wv_col_ridge,
        "col_rainbow" to R.drawable.wv_col_rainbow, "bw_1" to R.drawable.wv_bw_1, "bw_2" to R.drawable.wv_bw_2,
        "bw_3" to R.drawable.wv_bw_3, "red_1" to R.drawable.wv_red_1, "red_2" to R.drawable.wv_red_2,
        "red_3" to R.drawable.wv_red_3, "slide_1" to R.drawable.wv_slide_1, "slide_2" to R.drawable.wv_slide_2,
        "slide_3" to R.drawable.wv_slide_3, "night_1" to R.drawable.wv_night_1, "night_2" to R.drawable.wv_night_2,
        "night_3" to R.drawable.wv_night_3, "cine_1" to R.drawable.wv_cine_1, "cine_2" to R.drawable.wv_cine_2,
        "cine_3" to R.drawable.wv_cine_3, "k400_1" to R.drawable.wv_k400_1, "k400_2" to R.drawable.wv_k400_2,
        "k400_3" to R.drawable.wv_k400_3,
        // тема «Бестиарий» (tools/build_wild_art.py): вырезки семи плакатов как есть
        "wild_bloom" to R.drawable.wv_wild_bloom, "wild_butterfly" to R.drawable.wv_wild_butterfly, "wild_swallow" to R.drawable.wv_wild_swallow,
        "wild_lion" to R.drawable.wv_wild_lion, "wild_leopard" to R.drawable.wv_wild_leopard, "wild_horse_paint" to R.drawable.wv_wild_horse_paint, "wild_horse_blur" to R.drawable.wv_wild_horse_blur,
        // темы по постерам (tools/build_dots_art.py)
        "bible_1" to R.drawable.wv_bible_1, "bible_2" to R.drawable.wv_bible_2, "hl_wing" to R.drawable.wv_hl_wing, "hl_moth" to R.drawable.wv_hl_moth, "frc_mosaic" to R.drawable.wv_frc_mosaic, "frc_pixels" to R.drawable.wv_frc_pixels, "nr_grid" to R.drawable.wv_nr_grid, "nr_lines" to R.drawable.wv_nr_lines, "nb_grid" to R.drawable.wv_nb_grid, "nb_lines" to R.drawable.wv_nb_lines, "ind_dense" to R.drawable.wv_ind_dense, "ind_wings" to R.drawable.wv_ind_wings,
        // «Сущность · Бумага» и «Сущность · VHS» (tools/build_entity_art.py); в приложении их рисует EntityFx.kt, здесь — для виджета
        "entity" to R.drawable.tx_entity, "vhs" to R.drawable.tx_vhs
    )
    private val bitmaps = HashMap<String, Bitmap>()
    private var app: Context? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun has(key: String) = key in res

    @Synchronized
    fun bitmap(key: String): Bitmap? = bitmaps[key] ?: app?.let { c ->
        val id = res[key] ?: return null
        BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false })
            ?.also { bitmaps[key] = it }
    }

    fun draw(cv: Canvas, key: String, amps: FloatArray, w: Float, h: Float, progress: Float) {
        val bmp = bitmap(key) ?: return
        val n = amps.size
        val path = Path()
        path.moveTo(0f, h / 2f)
        for (i in 0 until n) path.lineTo((i + 0.5f) * w / n, h / 2f - amps[i].coerceIn(0.08f, 1f) * h / 2f)
        path.lineTo(w, h / 2f)
        for (i in n - 1 downTo 0) path.lineTo((i + 0.5f) * w / n, h / 2f + amps[i].coerceIn(0.08f, 1f) * h / 2f)
        path.close()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(w / bmp.width, h / bmp.height) })
        }
        // сыгранная часть яркая, остальная приглушённая
        for ((from, to, alpha) in listOf(Triple(0f, w * progress, 255), Triple(w * progress, w, 90))) {
            val save = cv.save()
            cv.clipRect(from, 0f, to, h)
            paint.alpha = alpha
            cv.drawPath(path, paint)
            cv.restoreToCount(save)
        }
    }
}
