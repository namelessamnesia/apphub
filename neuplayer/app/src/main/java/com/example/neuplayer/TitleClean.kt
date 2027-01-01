package com.example.neuplayer

/**
 * Чистит названия, исполнителей и альбомы от рекламы сайтов, откуда когда-то скачали файлы:
 * «(www.lightaudio.ru)», «(SkySound.cc)», «_(TheMP3.Info)», «Слушать онлайн. Музыка Mail.Ru»,
 * «скачать бесплатно mp3» и подобного. Сами файлы и теги не меняются — чистится только то, что видно в приложении.
 *
 * Список составлен по реальной библиотеке (7080 файлов): lightaudio.ru, skysound.cc, themp3.info, hydr0.org,
 * rilds.com, avesong.com, vagant-music.com, mail.ru, mp3tornado.net, muzce.com, muzbomb.net, hitparad.fm,
 * zvyki.com, hitmos.fm, mp3seven.net, audiolord.net, mp3.pm. Новые сайты ловятся по общему виду «(слово.домен)».
 */
object TitleClean {
    private const val TLD = "ru|com|net|org|info|fm|cc|me|su|pm|to|ua|by|kz|io|co|tv|pw|xyz|top|club|eu|biz|us|ws|ly|am|ee|lv|lt|md|in|pl|de|fr|uk"

    // «(www.site.ru)», «[site.com]», «(SkySound7.com)» — домен в скобках целиком; перед ним может стоять «_» или пробелы
    private val bracketDomain = Regex("""[\s_]*[(\[{]\s*(?:https?://)?(?:www\.)?[\p{L}\p{N}][\p{L}\p{N}\-]{1,}(?:\.[\p{L}\p{N}\-]+)*\.(?:$TLD)(?:/\S*)?\s*[)\]}]""", RegexOption.IGNORE_CASE)

    // известные сайты без скобок: «www.lightaudio.ru - Artist - Song», «Artist - Song lightaudio.ru»
    private val knownSite = Regex(
        """[\s_]*(?:https?://)?(?:www\.)?(?:lightaudio|skysound7?|themp3|hydr0|rilds|avesong|vagant-music|mp3tornado|muzce|muzbomb|hitparad|zvyki|hitmos|mp3seven|audiolord|zaycev|zaycev\.net|muzofond|mp3party|hotmo|myzuka|muzmo|zf|mp3|vk|my\.mail|music\.mail|mail)\.(?:$TLD)\b/?""",
        RegexOption.IGNORE_CASE
    )
    private val bareWww = Regex("""[\s_]*\bwww\.[\p{L}\p{N}\-]+(?:\.[\p{L}\p{N}\-]+)*\.(?:$TLD)\b/?""", RegexOption.IGNORE_CASE)

    // «Слушать онлайн», «Музыка Mail.Ru», «скачать бесплатно», «скачать mp3», «free download», «в хорошем качестве».
    // Голые «скачать», «слушать», «download» вырезаются только в самом конце названия, чтобы не задеть настоящие названия.
    private val phrases = Regex(
        """[\s_]*[-–—.,:|]*[\s_]*\b(?:""" +
            """слушать\s+(?:музыку\s+)?онлайн|слушать\s+музыку|музыка\s+mail\.?\s*ru|""" +
            """скачать\s+(?:бесплатно\s+)?(?:mp3|мп3|музыку|песню|трек)(?:\s+бесплатно)?|скачать\s+бесплатно|""" +
            """бесплатно\s+(?:скачать\s+)?(?:mp3|мп3)|бесплатно\s+без\s+регистрации|онлайн\s+бесплатно|""" +
            """free\s+download|download\s+free|free\s+mp3(?:\s+download)?|mp3\s+download|download\s+mp3|""" +
            """в\s+хорошем\s+качестве|в\s+высоком\s+качестве)\b[\s.]*""",
        RegexOption.IGNORE_CASE
    )
    private val bareTail = Regex("""[\s_]*[-–—.,:|]*[\s_]*\b(?:скачать|слушать|download)[\s.]*$""", RegexOption.IGNORE_CASE)

    // одинокие «mp3», «[mp3]», «(mp3)», «320 kbps» в конце названия
    private val tailTech = Regex("""[\s_]*[(\[]?\s*(?:mp3|мп3)\s*[)\]]?\s*$""", RegexOption.IGNORE_CASE)
    private val kbps = Regex("""[\s_]*[(\[]\s*\d{2,3}\s*kbps\s*[)\]]""", RegexOption.IGNORE_CASE)
    private val copyMark = Regex("""\s*\(\d{1,2}\)\s*$""")
    private val emptyBrackets = Regex("""\s*[(\[{]\s*[)\]}]""")
    private val spaces = Regex("""\s{2,}""")
    private val edgeJunk = Regex("""^[\s_\-–—.,:|]+|[\s_\-–—.,:|]+$""")

    /** Очищенная строка; если после чистки ничего не осталось — исходная. */
    fun clean(raw: String): String {
        if (raw.length < 3) return raw
        var s = raw
        var cut = false
        fun sub(r: Regex) {
            val n = r.replace(s, " ")
            if (n != s) { s = n; cut = true }
        }
        sub(bracketDomain)
        sub(phrases)      // до «knownSite»: «Музыка Mail.Ru» вырезается целиком, а не огрызком
        sub(knownSite)
        sub(bareWww)
        sub(bareTail)
        sub(kbps)
        // «mp3» в конце убираем всегда, но только если до этого что-то ещё осталось
        val t = tailTech.replace(s, "")
        if (t.isNotBlank() && t != s) { s = t; cut = true }
        if (!cut) return raw
        s = emptyBrackets.replace(s, " ")
        s = copyMark.replace(s, "") // «(1)» от повторной загрузки из браузера
        s = edgeJunk.replace(s.trim(), "").trim()
        // файловые имена вида «Artist_-_Song»: подчёркивания вместо пробелов
        if (' ' !in s && '_' in s) s = s.replace('_', ' ')
        s = spaces.replace(s, " ").trim()
        return if (s.isNotEmpty()) s else raw
    }
}
