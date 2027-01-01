package com.example.neuplayer

/**
 * Обложки онлайн-треков покрупнее.
 *
 * В выдаче поиска у SoundCloud, YouTube и Bandcamp лежат миниатюры (100–300 px), а в плеере обложка занимает
 * полэкрана, поэтому раньше она была мутной. Здесь для известных сервисов подбирается тот же файл в большем размере.
 * В списках остаётся прежняя миниатюра (быстрее и дешевле по трафику).
 */
object WebArt {
    // SoundCloud: …-large.jpg (100 px), …-t300x300.jpg, …-crop.jpg, …-original.png → …-t500x500.jpg (есть у любой обложки)
    private val scRe = Regex("""-(?:mini|tiny|small|badge|large|crop|t\d+x\d+|original)\.(?:jpg|jpeg|png|webp)(?=\?|$)""")

    // Google (обложки YouTube Music, аватары): …=w120-h120-l90-rj и …=s88-c → 800 px
    private val gWhRe = Regex("""=w\d+-h\d+""")
    private val gSRe = Regex("""=s\d+""")

    // Bandcamp: …/img/a1234567890_2.jpg; _5 — 700 px, _10 — 1200 px (оставляем, если уже крупная)
    private val bcRe = Regex("""(/img/a\d+)_(\d+)\.(jpg|png)""")

    private val ytRe = Regex("""https?://i\d?\.ytimg\.com/vi(?:_webp)?/([A-Za-z0-9_-]{11})/""")

    /** Тот же файл крупнее; null — для этого адреса мы не знаем, как увеличить (или он уже крупный). */
    fun bigger(url: String): String? {
        if (!url.startsWith("http")) return null
        return when {
            "sndcdn.com" in url -> {
                val r = scRe.replace(url, "-t500x500.jpg")
                if (r != url) r else null
            }
            "googleusercontent.com" in url || "ggpht.com" in url -> {
                var r = gWhRe.replace(url, "=w800-h800")
                r = gSRe.replace(r, "=s800")
                if (r != url) r else null
            }
            "bcbits.com" in url -> {
                val m = bcRe.find(url) ?: return null
                val n = m.groupValues[2].toIntOrNull() ?: return null
                if (n == 10 || n == 5 || n == 0 || n == 16) null
                else url.replace(m.value, "${m.groupValues[1]}_5.${m.groupValues[3]}")
            }
            else -> null
        }
    }

    /** Для метаданных (уведомление, экран блокировки): только безопасные увеличения, без проверки «а есть ли такой файл». */
    fun forMetadata(url: String): String = bigger(url) ?: url

    /**
     * Адреса по порядку: сначала самые крупные, в конце исходный. Загрузчик берёт первый, который открылся.
     * У YouTube крупной картинки есть не у каждого ролика, поэтому там перебор: maxres → hq720 → то, что дал поиск.
     */
    fun candidates(url: String): List<String> {
        val out = LinkedHashSet<String>()
        ytRe.find(url)?.let { m ->
            val id = m.groupValues[1]
            out.add("https://i.ytimg.com/vi/$id/maxresdefault.jpg")
            out.add("https://i.ytimg.com/vi/$id/hq720.jpg")
        }
        bigger(url)?.let { out.add(it) }
        out.add(url)
        return out.toList()
    }
}
