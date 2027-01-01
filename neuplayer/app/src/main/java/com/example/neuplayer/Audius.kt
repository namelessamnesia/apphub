package com.example.neuplayer

import android.net.Uri
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Audius: открытый каталог с полными треками. Для поиска и прослушивания хватает API Key.
 * Bearer Token сюда не кладётся: он серверный и даёт право записи.
 */
object Audius {
    private const val KEY = "0x422dea9c238346df65aec05fcbbf0405b303706d"
    private const val API = "https://api.audius.co/v1"
    private const val AUTH = "app_name=NeuPlayer&api_key=$KEY"
    const val PAGE = 30

    fun isAudius(url: String) = "audius.co/" in url

    /** Адрес потока: сервер сам перенаправит на живой узел. */
    fun streamUrl(pageUrl: String): String {
        val id = Uri.parse(pageUrl).getQueryParameter("id") ?: throw IOException("Нет id трека Audius")
        return "$API/tracks/$id/stream?$AUTH"
    }

    private fun get(path: String): JSONObject {
        val joint = if ('?' in path) "&" else "?"
        val body = Online.httpGetLenient("$API$path$joint$AUTH") ?: throw IOException("Audius не ответил")
        return JSONObject(body)
    }

    private fun toTrack(o: JSONObject): WebTrack? {
        // платные и закрытые треки не играют, поэтому не показываем
        if (!o.optBoolean("is_streamable", true) || o.optBoolean("is_stream_gated")) return null
        val id = o.optString("id")
        val title = o.optString("title").trim()
        if (id.isEmpty() || title.isEmpty()) return null
        return WebTrack(
            "https://audius.co" + o.optString("permalink", "/tracks") + "?id=" + id,
            title,
            o.optJSONObject("user")?.optString("name").orEmpty(),
            o.optJSONObject("artwork")?.optString("480x480").orEmpty(),
            o.optLong("duration") * 1000L
        )
    }

    private fun list(o: JSONObject): List<WebTrack> {
        val arr = o.optJSONArray("data") ?: return listOfNotNull(o.optJSONObject("data")?.let { toTrack(it) })
        return (0 until arr.length()).mapNotNull { toTrack(arr.getJSONObject(it)) }
    }

    /** Поиск; пустой запрос показывает то, что сейчас в тренде. */
    suspend fun tracks(query: String, offset: Int): List<WebTrack> = withContext(Dispatchers.IO) {
        val page = "limit=$PAGE&offset=$offset"
        list(get(if (query.isEmpty()) "/tracks/trending?$page" else "/tracks/search?query=${Uri.encode(query)}&$page"))
    }

    /** Вставленная ссылка audius.co на трек или плейлист. */
    suspend fun fromLink(link: String): List<WebTrack> = withContext(Dispatchers.IO) {
        val found = get("/resolve?url=${Uri.encode(link)}")
        val first = found.optJSONArray("data")?.optJSONObject(0)
        if (first != null && first.has("playlist_name")) list(get("/playlists/${first.getString("id")}/tracks"))
        else list(found)
    }
}
