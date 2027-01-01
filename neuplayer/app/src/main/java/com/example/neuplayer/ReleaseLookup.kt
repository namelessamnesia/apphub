package com.example.neuplayer

import org.json.JSONObject
import kotlin.math.abs

/** Match the specific version. Homonyms and incompatible durations are skipped. */
object ReleaseLookup {
    private val pacer = Pacer(3500)
    private fun key(s: String) = s.trim().lowercase().replace(Regex("""\s+"""), " ")

    data class Hit(val genre: String, val year: Int)

    fun match(tracks: List<Track>, json: JSONObject): Map<Long, Hit> {
        val data = json.getJSONArray("results")
        val byTitle = tracks.groupBy { key(it.title) }
        val hits = mutableMapOf<Long, MutableSet<Hit>>()
        for (j in 0 until data.length()) {
            val song = data.getJSONObject(j)
            val title = key(song.jstr("trackName"))
            val candidates = byTitle[title] ?: continue
            for (t in candidates) {
                if (key(song.jstr("artistName")) != key(t.artist)) continue
                if (abs(song.optLong("trackTimeMillis", -5000) - t.durationMs) > 3000L) continue
                val album = t.album.trim()
                if (album.isNotBlank() && album != "Неизвестный альбом" &&
                    key(song.jstr("collectionName")) != key(album)) continue
                val genre = normGenres(song.jstr("primaryGenreName")).joinToString("|")
                val year = song.jstr("releaseDate").take(4).toIntOrNull()?.takeIf { it in 1900..2100 } ?: 0
                if (genre.isNotEmpty() || year > 0) hits.getOrPut(t.id) { mutableSetOf() }.add(Hit(genre, year))
            }
        }
        return hits.mapNotNull { (id, values) -> values.singleOrNull()?.let { id to it } }.toMap()
    }

    suspend fun find(tracks: List<Track>): Map<Long, Hit> {
        val artist = tracks.first().artist
        val url = "https://itunes.apple.com/search?term=${urlEnc(artist)}&entity=song&limit=200"
        val body = pacer.paced { Online.httpGet(url) } ?: return emptyMap()
        return match(tracks, JSONObject(body))
    }

    fun apply(t: Track, cached: String?): Track {
        if (cached.isNullOrEmpty()) return t
        val r = t.recording
        val genre = cached.substringAfter(';', "")
        val replace = genre.isNotBlank() && (r.estimated || r.genre.isBlank()) && t.genre.isBlank()
        val year = cached.substringBefore(';').toIntOrNull() ?: 0
        return t.copy(recording = r.copy(
            genre = if (replace) genre else r.genre,
            estimated = !replace && r.estimated,
            edition = if (r.edition == 0 && r.original == 0) year else r.edition
        ))
    }
}
