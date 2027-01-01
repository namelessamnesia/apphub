package com.example.neuplayer

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}

object Translate {
    suspend fun lyricLanguage(text: String): String {
        if (text.count { it.isLetter() } < 40) return ""
        val client = LanguageIdentification.getClient()
        return try {
            val code = client.identifyLanguage(text.take(1500)).awaitResult()
            if (code == "und") "" else code.substringBefore('-')
        } finally {
            client.close()
        }
    }

    /**
     * Построчный перевод на русский (на устройстве, ML Kit). Возвращает список той же длины, что и lines.
     * null — перевод не нужен (текст уже русский) или язык не определён/не поддерживается.
     * Исключение — нет интернета для скачивания языковой модели (результат не кэшируется).
     */
    suspend fun toRussian(ctx: Context, trackId: Long, lines: List<String>): List<String>? {
        val dir = File(ctx.filesDir, "lyrics").apply { mkdirs() }
        val cache = File(dir, "$trackId.ru.json")
        if (cache.exists()) {
            try {
                val o = JSONObject(cache.readText())
                if (o.optBoolean("none")) return null
                val arr = o.getJSONArray("t")
                if (arr.length() == lines.size) return (0 until arr.length()).map { arr.getString(it) }
            } catch (e: Exception) {
                // битый кэш — переводим заново
            }
        }

        val sample = lines.filter { it.isNotBlank() }.take(12).joinToString(". ")
        val ident = LanguageIdentification.getClient()
        val code = try {
            ident.identifyLanguage(sample).awaitResult()
        } finally {
            ident.close()
        }
        val src = if (code == "und" || code == "ru") null else TranslateLanguage.fromLanguageTag(code)
        if (src == null) {
            cache.writeText(JSONObject().put("none", true).toString())
            return null
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(src)
            .setTargetLanguage(TranslateLanguage.RUSSIAN)
            .build()
        val translator = Translation.getClient(options)
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitResult()
            val memo = HashMap<String, String>()
            val out = ArrayList<String>(lines.size)
            for (l in lines) {
                if (l.isBlank()) {
                    out.add("")
                    continue
                }
                val known = memo[l]
                if (known != null) {
                    out.add(known)
                } else {
                    val t = translator.translate(l).awaitResult()
                    memo[l] = t
                    out.add(t)
                }
            }
            val arr = JSONArray()
            out.forEach { arr.put(it) }
            cache.writeText(JSONObject().put("t", arr).toString())
            return out
        } finally {
            translator.close()
        }
    }
}
