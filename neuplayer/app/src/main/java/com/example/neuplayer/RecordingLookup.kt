package com.example.neuplayer

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/** LRCLIB search is deliberately stricter here than when displaying lyrics. */
object RecordingLookup {
    private val pacer = Pacer(1100)
    private val words = mapOf(
        "en" to "the my you your with this that love me know there and in for was will are what when we they have not from like it's",
        "fr" to "je tu le les des du que de elle il est pas une nous vous pour avec dans sur qui au ces mais mon",
        "de" to "der die das ich nicht du und bist den ist von mein mit zu sie wir auf auch mir wie",
        "it" to "che della per non sono il io gli nel con come una mi di del più ma sei tuo",
        "es" to "que yo los el para esta una me eres las por como al no mi en la con estás",
        "pt" to "que você eu uma não meu minha na com para mais mas como quando tudo sua",
        "ru" to "я ты меня тебя что как не мы мне для всё это было нет так где мой только",
        "he" to "אני את של זה לי על לא אתה כל עם אם יש כי היה מה"
    ).mapValues { it.value.split(' ').toSet() }
    private val token = Regex("""[\p{L}']+""")
    fun language(text: String): String {
        val tokens = token.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()
        val scores = words.mapValues { (_, dict) -> tokens.count { it in dict } }.entries.sortedByDescending { it.value }
        val best = scores.first()
        return if (best.value >= 6 && best.value >= 2 * scores[1].value &&
            tokens.filter { it in words.getValue(best.key) }.distinct().size >= 3) best.key else ""
    }

    fun cacheKey(t: Track) = listOf(t.pathKey, t.artist, t.title, t.album, t.durationMs).joinToString("¦")

    suspend fun find(t: Track): String {
        val url = "https://lrclib.net/api/search?artist_name=${urlEnc(t.artist)}&track_name=${urlEnc(t.title)}"
        val arr = JSONArray(pacer.paced { Online.httpGetLenient(url) } ?: return "")
        val matches = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (!r.jstr("artistName").equals(t.artist, true) || !r.jstr("trackName").equals(t.title, true)) continue
            if (abs(r.optDouble("duration", -10.0) - t.durationMs / 1000.0) > 3) continue
            val value = if (r.optBoolean("instrumental")) "zxx" else {
                val text = r.jstr("plainLyrics")
                val ml = Translate.lyricLanguage(text)
                val wordsLang = language(text)
                if (ml.isNotEmpty() && wordsLang.isNotEmpty() && ml != wordsLang) "" else ml.ifEmpty { wordsLang }
            }
            if (value.isNotEmpty()) matches.add(value)
        }
        return matches.singleOrNull().orEmpty()
    }

    fun apply(t: Track, lang: String?): Track {
        val r = t.recording
        if (lang.isNullOrBlank() || r.language.isNotEmpty() || t.isBook) return t
        if (lang == "zxx" && r.voice.isNotEmpty()) return t
        val voice = if (lang == "zxx") "inst" else r.voice.ifEmpty { "sung" }
        return t.copy(recording = r.copy(language = lang, voice = voice))
    }
}
