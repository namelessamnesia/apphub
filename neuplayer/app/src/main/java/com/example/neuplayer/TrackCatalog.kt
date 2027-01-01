package com.example.neuplayer

import java.text.Normalizer
import java.util.Locale
import org.json.JSONObject

/** Independent recording fields. Zero or empty means the source supplies no value. */
data class Recording(
    val country: String = "",
    val genre: String = "",
    val edition: Int = 0,
    val original: Int = 0,
    val voice: String = "",
    val language: String = "",
    val estimated: Boolean = false,
    val alac: Boolean = false
) {
    fun date(tag: Int): String {
        val release = edition.takeIf { it > 0 } ?: tag.takeIf { it in 1900..2100 } ?: 0
        return when {
            original <= 0 -> if (release > 0) release.toString() else ""
            release > original -> "$release ($original)"
            else -> "Ремастер ($original)"
        }
    }
    fun languageName(): String = when (language) {
        "zxx" -> "Без слов"
        "" -> ""
        else -> Locale(language).getDisplayLanguage(Locale("ru")).replaceFirstChar { it.uppercase() }
    }
}

class TrackCatalog(root: JSONObject) {
    private val index = HashMap<String, Recording>(root.length() * 2)
    init {
        val iterator = root.keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            val row = root.getJSONArray(key)
            index[normalize(key)] = Recording(row.getString(0), row.getString(1), row.getInt(2),
                row.getInt(3), row.getString(4), row.getString(5), row.optBoolean(6), row.optBoolean(7))
        }
    }
    private fun normalize(path: String) =
        Normalizer.normalize(path.replace('\\', '/').trimStart('/'), Normalizer.Form.NFC).lowercase()

    fun lookup(path: String): Recording? = index[normalize(path.substringAfter('|'))]
}

fun Track.recordingLabel(): String = if (recording.original > 0) recording.date(year) else ""

fun Track.artistWithEdition(): String {
    val date = recordingLabel()
    return if (date.isBlank()) artist else "$date · $artist"
}
