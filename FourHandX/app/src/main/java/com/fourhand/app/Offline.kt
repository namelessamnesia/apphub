package com.fourhand.app

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.fourhand.app.analysis.*
import java.nio.FloatBuffer

/** All calls are made from a worker. A missing asset or an unsupported ABI
 * affects suggestions only. No model initialization when disabled. */
object Offline {
    private var network: LetterNet? = null
    @Synchronized private fun letters(context: Context) = network ?: context.assets.open("letters.fhn").use {
        LetterNet.load(it.readBytes()).also { model -> network = model }
    }
    fun trace(context: Context, enabled: Boolean, ink: List<List<Pt>>, ch: Char): String {
        if (!enabled) return ""
        return runCatching { letters(context)?.read(ink)?.hint(ch) ?: "Недостаточно данных для чтения." }
            .getOrDefault("Модель букв недоступна. Работает проверка формы.")
    }

    fun page(context: Context, enabled: Boolean, analysis: Analysis, kind: Kind, sample: String): String {
        val page = analysis.flat ?: return ""
        if (!enabled || analysis.blocked) return ""
        if (kind == Kind.GLYPH) return runCatching {
            val ch = sample.firstOrNull() ?: return ""
            val mask = analysis.glyphMask ?: return ""
            letters(context)?.mask(page.w,page.h,mask)?.hint(ch) ?: "Букву прочитать не удалось."
        }.getOrDefault("Модель букв недоступна. Работает проверка формы.")
        if (analysis.bands.isEmpty()) return ""
        return runCatching {
            val results = LineReader.run(context,page,analysis.bands.take(24))
            val text = results.joinToString("\n") { it.text }
            val weak = results.sumOf { it.weak }
            val limit = if (analysis.bands.size > 24) " Показаны первые 24 строки." else ""
            val compare = if (analysis.bands.size <= 24) compareText(sample,text) else ""
            listOf(text,compare,"Сомнительные знаки • $weak. Точки внутри слов стоит проверить.$limit")
                .filter { it.isNotBlank() }.joinToString("\n")
        }.getOrDefault("Модель строк недоступна. Геометрическая проверка работает.")
    }
}

internal object LineReader {
    @Suppress("UNCHECKED_CAST")
    @Synchronized fun run(ctx: Context, page: Gray, bands: List<Band>): List<Reading> {
        val env = OrtEnvironment.getEnvironment()
        val model = ctx.assets.open("lines/inference.onnx").use { it.readBytes() }
        require(model.size == 2497089)
        return OrtSession.SessionOptions().use { opts ->
            opts.setIntraOpNumThreads(2)
            opts.setInterOpNumThreads(1)
            env.createSession(model,opts).use { session ->
                val labels = listOf("") + session.metadata.customMetadata.getValue("character").split('\n') + " "
                val name = session.inputNames.single()
                bands.map { line ->
                    val (width,data) = line.tensor(page)
                    OnnxTensor.createTensor(env,FloatBuffer.wrap(data),longArrayOf(1,3,48,width.toLong())).use { tensor ->
                        session.run(mapOf(name to tensor)).use { out ->
                            decode((out[0].value as Array<Array<FloatArray>>)[0],labels)
                        }
                    }
                }
            }
        }
    }
}
