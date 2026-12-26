package app.nocturne.books

import java.net.URI
import java.util.Locale

/** Only reconstruct public catalogue links. Never persist a sign-in URL, query or fragment. */
class YandexLink private constructor(val host: String, val section: String, val slug: String) {
    val url = "https://$host/$section/$slug"
    val key = "$host/$section/" + slug.substringAfterLast('-')
    val kind get() = when(section) {
        "audio" -> "Аудиокнига"
        "bookshelves" -> "Полка"
        else -> "Книга"
    }
    val fallback get() = "$kind · " + slug.substringAfterLast('-')

    companion object {
        const val RU = "books.yandex.ru"
        const val KZ = "books.yandex.kz"
        private val sites = setOf(RU, KZ)
        private val urlPattern = Regex("""(?<![\p{L}\d_:/=?&])https://[^\s<>"«»]+""", RegexOption.IGNORE_CASE)
        private val publicPage = Regex("""/(audio|books|bookshelves)/((?:[A-Za-z0-9_][A-Za-z0-9_-]{0,260}-)?[a-zA-Z0-9_]{5,40})/?""")

        fun home(site: String): String = "https://" + (site.takeIf { it in sites } ?: RU) + "/"
        fun catalogue(site: String) = home(site) + "audiobooks"

        fun parse(text: String): YandexLink? {
            for (m in urlPattern.findAll(text.take(4096))) {
                val uri = runCatching { URI(m.value.trimEnd('.', ',', ')', ']', '!', '?', ';', '…')) }
                    .getOrNull() ?: continue
                val host = uri.host?.lowercase(Locale.ROOT) ?: continue
                if (host !in sites || uri.rawUserInfo != null || uri.port != -1 ||
                    !uri.rawAuthority.equals(host, ignoreCase = true)) continue
                val data = publicPage.matchEntire(uri.rawPath.orEmpty()) ?: continue
                return YandexLink(host, data.groupValues[1], data.groupValues[2])
            }
            return null
        }
    }
}
