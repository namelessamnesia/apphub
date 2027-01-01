package com.example.neuplayer

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Разбор снимков экрана с плейлистами (Spotify, Яндекс Музыка, SoundCloud и похожие) в список «Исполнитель — Название».
 *
 * Здесь только логика без Android: на вход идут строки текста с рамками (их даёт распознавание, см. `ScreenshotOcr.kt`),
 * на выходе список треков. Поэтому файл можно собрать и проверить отдельно от приложения.
 *
 * Как устроен разбор. Верстка у сервисов разная, но держится на трёх схемах:
 *  1. таблица с шапкой («SONG | ARTIST | ALBUM», «Title | Album», «ТРЕК»): столбцы берутся по шапке;
 *  2. строки в два этажа (название, под ним исполнитель): ищется столбец, где расстояния между строками чередуются
 *     «близко — далеко», и каждая пара — один трек;
 *  3. одна строка «Исполнитель – Название» (SoundCloud).
 * Всё лишнее (время, даты, кнопки, меню, «17 songs») отсеивается словарём и проверкой на «похожесть на текст».
 */
class OcrLine(val text: String, val x0: Int, val y0: Int, val x1: Int, val y1: Int, val conf: Int = 100) {
    val h: Int get() = max(1, y1 - y0)
    val cy: Double get() = (y0 + y1) / 2.0
    override fun toString() = "[$x0,$y0..$x1,$y1] $text"
}

/** Один прочитанный трек. Исполнитель может быть пустым: на страницах альбомов он указан один раз вверху. */
class ShotItem(val artist: String, val title: String) {
    /** Ключ для сравнения: начало названия без знаков (название на экране бывает обрезано многоточием). */
    val key: String get() = ShotText.norm(title).take(18)
    val line: String get() = if (artist.isBlank()) title else "$artist - $title"
    override fun toString() = line
}

internal object ShotText {
    fun norm(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) {
            val c = if (ch == 'ё') 'е' else ch
            if (Character.isLetterOrDigit(c)) sb.append(c)
        }
        return sb.toString()
    }

    fun letters(s: String): Int = s.count { Character.isLetter(it) }
    fun alnum(s: String): Int = s.count { Character.isLetterOrDigit(it) }

    /** Расстояние Левенштейна (для исправления опечаток распознавания в именах). */
    fun edit(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    fun median(v: List<Double>): Double {
        if (v.isEmpty()) return 0.0
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}

object ScreenshotParser {

    // ───────────────────────── hOCR → строки ─────────────────────────

    private val lineStartRe = Regex("""<span class=['"]ocr(?:_line|_header|_caption|_textfloat)['"][^>]*?title=["']([^"']*)["'][^>]*>""")
    private val wordRe = Regex("""<span class=['"]ocrx_word['"][^>]*?title=["']([^"']*)["'][^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
    private val bboxRe = Regex("""bbox (\d+) (\d+) (\d+) (\d+)""")
    private val confRe = Regex("""x_wconf (\d+)""")
    private val tagRe = Regex("<[^>]+>")

    private fun unescape(s: String): String = s
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")

    private class W(val text: String, val x0: Int, val y0: Int, val x1: Int, val y1: Int, val conf: Int)

    /**
     * Строки из hOCR (так отдаёт Tesseract). Строка режется на части там, где между словами широкий просвет:
     * это соседние столбцы таблицы, склеивать их нельзя.
     */
    fun parseHocr(hocr: String): List<OcrLine> {
        val out = ArrayList<OcrLine>()
        val starts = lineStartRe.findAll(hocr).toList()
        for ((i, m) in starts.withIndex()) {
            val end = if (i + 1 < starts.size) starts[i + 1].range.first else hocr.length
            val chunk = hocr.substring(m.range.last + 1, end)
            val words = ArrayList<W>()
            for (wm in wordRe.findAll(chunk)) {
                val b = bboxRe.find(wm.groupValues[1]) ?: continue
                val text = unescape(tagRe.replace(wm.groupValues[2], "")).trim()
                if (text.isEmpty()) continue
                val conf = confRe.find(wm.groupValues[1])?.groupValues?.get(1)?.toIntOrNull() ?: 70
                words.add(W(text, b.groupValues[1].toInt(), b.groupValues[2].toInt(), b.groupValues[3].toInt(), b.groupValues[4].toInt(), conf))
            }
            if (words.isEmpty()) continue
            val h = max(1.0, STextMedian(words.map { (it.y1 - it.y0).toDouble() }))
            var seg = ArrayList<W>()
            fun flush() {
                if (seg.isEmpty()) return
                out.add(
                    OcrLine(
                        seg.joinToString(" ") { it.text },
                        seg.minOf { it.x0 }, seg.minOf { it.y0 }, seg.maxOf { it.x1 }, seg.maxOf { it.y1 },
                        seg.map { it.conf }.average().toInt()
                    )
                )
                seg = ArrayList()
            }
            for (w in words) {
                if (seg.isNotEmpty() && w.x0 - seg.last().x1 > 2.2 * h) flush()
                seg.add(w)
            }
            flush()
        }
        return out
    }

    private fun STextMedian(v: List<Double>) = ShotText.median(v)

    // ───────────────────────── словари и шаблоны ─────────────────────────

    private val timeRe = Regex("""^\s*\d{1,2}\s*[:.]\s*\d{2}(\s*[:.]\s*\d{2})?\s*$""")
    private val dateRe = Regex(
        """^\s*(\d{4}[-./]\d{2}[-./]\d{2}|\d{1,2}[./]\d{1,2}[./]\d{2,4}|(an?|\d+)\s+(sec|min|minute|hour|day|week|month|year)s?\s+ago|(\d+|день|час|неделю|месяц|год)\s*(сек|мин|час|ч|дн|дня|дней|день|нед|мес|лет|г)\.?\s*назад|вчера|сегодня|yesterday|today)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val countRe = Regex(
        """^\s*(by\s+.{1,30}[•·.*+»-]\s*)?\d+\s*(songs?|tracks?|треков|трека|трек|песен|песни|песня|episodes?|выпуск\w*)\b.*$""",
        RegexOption.IGNORE_CASE
    )
    private val durationWordsRe = Regex("""^\s*(длительность|duration)\b.*$""", RegexOption.IGNORE_CASE)
    private val badgeRe = Regex("""^(e|explicit|clean|lyrics|hq|new|новое|live|hi-?res)$""", RegexOption.IGNORE_CASE)

    private val headTitle = setOf(
        "song", "songs", "title", "titles", "track", "tracks", "name", "трек", "треки", "название", "песня", "песни",
        "названиетрека", "tpek", "трэк"
    )
    private val headArtist = setOf("artist", "artists", "исполнитель", "исполнители", "артист", "артисты", "ucnonhutenb")
    private val headAlbum = setOf("album", "albums", "альбом", "альбомы")

    private val uiExact: Set<String> = listOf(
        "play", "pause", "shuffle", "shuffle play", "following", "follow", "followers", "follower", "download", "downloaded",
        "filter", "search", "browse", "radio", "home", "your library", "library", "public playlist", "private playlist",
        "playlist", "playlists", "custom order", "explicit", "queue", "history", "lyrics", "cancel", "edit", "rename",
        "make secret", "make public", "make collaborative", "delete playlist", "delete", "available offline", "share",
        "add to playlist", "add to queue", "go to artist", "go to album", "more", "see all", "recently played", "now playing",
        "main", "your music", "songs", "albums", "artists", "local files", "starred", "activity", "new playlist",
        "view all", "view tracks", "like", "liked songs", "save", "saved",
        "список", "история", "слушать", "перемешать", "главное", "главная", "подкасты и книги", "детям", "потоки", "коллекция",
        "поиск", "поиск трека", "моя волна", "добавить описание", "добавить обложку", "поток по плейлисту",
        "поток по альбому", "поток по исполнителю", "добавить в очередь", "добавить в плейлист", "поделиться",
        "удалить плейлист", "удалить", "приватный плейлист", "загрузить трек", "перейти к исполнителю", "перейти к альбому",
        "в меню пуск", "нравится", "скачать", "отмена", "изменить", "переименовать", "плейлист", "альбом", "исполнитель",
        "сейчас играет", "очередь", "тексты", "текст", "ещё", "еще", "подписаться", "вы подписаны", "поделиться ссылкой",
        "queued", "loading", "download all tracks", "download complete playlist", "soundcloud downloader",
        "download tracks", "easy tutorial", "show more", "show less", "share", "repost", "like", "comment"
    ).map { ShotText.norm(it) }.toSet()

    private val uiPrefixes: List<String> = listOf(
        "created by", "updated every", "your weekly", "сейчас играет", "собран для", "собрано для", "каждый день",
        "длительность", "исполнитель:", "artist:", "обновил", "обновлено", "based on", "made for", "by spotify",
        "hecb", "download all", "soundcloud"
    )

    /** Единственная причина выкинуть строку: на ней нет названия трека. */
    internal fun isNoise(l: OcrLine): Boolean {
        val t = l.text.trim()
        if (t.length < 2) return true
        val letters = ShotText.letters(t)
        val alnum = ShotText.alnum(t)
        val nonSpace = t.count { !it.isWhitespace() }
        if (alnum < 2) return true
        if (alnum * 2 < nonSpace) return true                         // «=p», «eee», «$ @»: значки, прочитанные как текст
        if (l.conf in 0..24) return true
        if (timeRe.matches(t) || dateRe.matches(t) || countRe.matches(t) || durationWordsRe.matches(t)) return true
        if (letters == 0 && (alnum <= 3 || t.any { it == ':' })) return true   // «342», «$16» — время, прочитанное без двоеточия
        val n = ShotText.norm(t)
        if (n in uiExact) return true
        val low = t.lowercase().trimStart { !it.isLetterOrDigit() }
        if (uiPrefixes.any { low.startsWith(it) }) return true
        return false
    }

    // ───────────────────────── склейка и чистка ─────────────────────────

    /** Обрывки одной визуальной строки (цветные куски текста) склеиваются, если стоят почти вплотную. */
    internal fun glue(src: List<OcrLine>): List<OcrLine> {
        val s = src.sortedWith(compareBy({ it.cy }, { it.x0 }))
        val used = BooleanArray(s.size)
        val out = ArrayList<OcrLine>()
        for (i in s.indices) {
            if (used[i]) continue
            var cur = s[i]
            used[i] = true
            var again = true
            while (again) {
                again = false
                for (j in s.indices) {
                    if (used[j]) continue
                    val b = s[j]
                    val sameRow = abs(b.cy - cur.cy) < 0.4 * min(cur.h, b.h)
                    val gap = b.x0 - cur.x1
                    if (sameRow && gap in -2..(0.8 * max(cur.h, b.h)).toInt()) {
                        cur = OcrLine(
                            cur.text + " " + b.text, min(cur.x0, b.x0), min(cur.y0, b.y0), max(cur.x1, b.x1), max(cur.y1, b.y1),
                            min(cur.conf, b.conf)
                        )
                        used[j] = true
                        again = true
                    }
                }
            }
            out.add(cur)
        }
        return out
    }

    private val trimStart = "|_=~*•·©®¢°»«[]{}<>^\\/ \t"
    private val trimEnd = "|_=~*•·©®¢°»«<>^\\/ \t"

    internal fun cleanTitle(s: String): String {
        var t = s.trim()
        // заглавная «I» часто читается как «|»: «| Follow Rivers»
        t = t.replace(Regex("""^[|!l]\s+(?=\p{L})"""), "I ")
        t = t.trimStart { it in trimStart }.trimEnd { it in trimEnd }
        t = t.replace(Regex("""\s*(\.{2,}|…)$"""), "").trim()
        t = t.replace(Regex("""\s+[-–—]$"""), "").trim()
        return t.replace(Regex("\\s{2,}"), " ")
    }

    /** Доля букв и цифр среди непробельных знаков: у мусора от значков и обложек она низкая. */
    internal fun quality(s: String): Double {
        val ns = s.count { !it.isWhitespace() }
        return if (ns == 0) 0.0 else ShotText.alnum(s).toDouble() / ns
    }

    // ───────────────────────── общие приёмы ─────────────────────────

    private fun clusters(ls: List<OcrLine>, tol: Double): List<List<OcrLine>> {
        val sorted = ls.sortedBy { it.x0 }
        val out = ArrayList<MutableList<OcrLine>>()
        for (l in sorted) {
            val last = out.lastOrNull()
            if (last != null && abs(l.x0 - ShotText.median(last.map { it.x0.toDouble() })) <= tol) last.add(l) else out.add(mutableListOf(l))
        }
        return out
    }

    /**
     * Столбец с двухэтажными строками: расстояния между центрами строк чередуются «близко — далеко».
     * Возвращает группы строк (одна группа — один трек) или null, если столбец устроен иначе.
     */
    private fun stackedRows(col: List<OcrLine>): List<List<OcrLine>>? {
        val s = col.sortedBy { it.cy }
        if (s.size < 4) return null
        val d = (0 until s.size - 1).map { s[it + 1].cy - s[it].cy }
        var lo = d.minOrNull() ?: return null
        var hi = d.maxOrNull() ?: return null
        if (lo <= 0.0 || hi < lo * 1.6) return null
        repeat(12) {
            val mid = (lo + hi) / 2
            val a = d.filter { it <= mid }
            val b = d.filter { it > mid }
            if (a.isEmpty() || b.isEmpty()) return null
            lo = a.average()
            hi = b.average()
        }
        if (hi < lo * 1.5) return null
        val th = (lo + hi) / 2
        val rows = ArrayList<MutableList<OcrLine>>()
        rows.add(mutableListOf(s[0]))
        for (i in 1 until s.size) if (d[i - 1] > th) rows.add(mutableListOf(s[i])) else rows.last().add(s[i])
        val pairs = rows.count { it.size == 2 }
        if (pairs >= 2 && pairs * 2 >= rows.size) return rows
        // три строки на трек: загрузивший, название, счётчики прослушиваний (SoundCloud)
        return if (rows.size >= 4 && rows.count { it.size == 3 } * 10 >= rows.size * 8) rows else null
    }

    /** Ровно по три строки на трек у большинства групп: сверху исполнитель (загрузивший), ниже название. */
    private fun isTriple(rows: List<List<OcrLine>>): Boolean = rows.count { it.size == 3 } * 10 >= rows.size * 8

    /** «1 phem – hi <3»; перед номером бывает мусор от аватарки («En 1 …», «foe 3 …»). */
    private val inlineRe = Regex("""^(?:\S{1,4}\s+)?(?:\d{1,3}\s*[.)]?\s+)?(.{2,70}?)\s+[–—-]\s+(.{2,})$""")
    private val indexedInlineRe = Regex("""^(?:\S{1,4}\s+)?\d{1,3}\s*[.)]?\s+(.{2,70}?)\s+[–—-]\s+(.{2,})$""")
    private val dashOnlyRe = Regex("""^(.{2,70}?)\s+[–—-]\s+(.{2,})$""")

    private fun splitDash(s: String): Pair<String, String>? {
        val m = dashOnlyRe.find(s.trim()) ?: return null
        val a = m.groupValues[1].trim()
        val b = m.groupValues[2].trim()
        return if (ShotText.letters(a) >= 2 && ShotText.alnum(b) >= 2) a to b else null
    }

    /** Две строки этажа → трек. Обычно сверху название, снизу исполнитель; у SoundCloud сверху загрузивший, а «Артист - Название» ниже. */
    private fun rowToItem(rows: List<OcrLine>, triple: Boolean = false): ShotItem? {
        if (triple && rows.size >= 2) {
            val a = rows[0].text
            val b = rows[1].text
            val sd = splitDash(b) ?: splitDash(a)
            if (sd != null) return ShotItem(cleanTitle(sd.first), cleanTitle(sd.second))
            return ShotItem(a, cleanTitle(b))
        }
        val first = rows[0].text
        if (rows.size == 1) {
            val one = splitDash(first)
            return if (one != null) ShotItem(cleanTitle(one.first), cleanTitle(one.second)) else ShotItem("", cleanTitle(first))
        }
        val second = rows[1].text
        if (splitDash(first) == null) {
            val sd = splitDash(second)
            if (sd != null) return ShotItem(cleanTitle(sd.first), cleanTitle(sd.second))
        }
        return ShotItem(second, cleanTitle(first))
    }

    // ───────────────────────── схемы ─────────────────────────

    private class Header(val kind: Int, val line: OcrLine)   // 0 название, 1 исполнитель, 2 альбом

    private fun headerOf(l: OcrLine): Header? {
        val n = ShotText.norm(l.text)
        return when {
            n in headTitle -> Header(0, l)
            n in headArtist -> Header(1, l)
            n in headAlbum -> Header(2, l)
            else -> null
        }
    }

    /**
     * Шапка таблицы: в одной строке рядом стоят «название» и «исполнитель» или «альбом» (SONG | ARTIST | ALBUM, Title | Album).
     * Одиночные слова вроде «Songs» в боковом меню шапкой не считаются.
     */
    private fun findTableHeader(all: List<OcrLine>, top: Double, bottom: Double): List<Header>? {
        val limit = top + (bottom - top) * 0.55
        val cand = all.filter { it.cy <= limit }.mapNotNull { headerOf(it) }
        var best: List<Header>? = null
        for (t in cand.filter { it.kind == 0 }.sortedBy { it.line.cy }) {
            val row = cand.filter { it !== t && it.kind != 0 && abs(it.line.cy - t.line.cy) <= t.line.h && it.line.x0 > t.line.x0 + 2 * t.line.h }
            if (row.isEmpty()) continue
            val same = (listOf(t) + row).sortedBy { it.line.x0 }
            if (all.count { it.cy > t.line.cy + t.line.h } >= 3 && (best == null || same.size > best.size)) best = same
        }
        return best
    }

    /** Одинокая шапка «ТРЕК» (страница альбома Яндекс Музыки, где исполнитель указан один раз над списком). */
    private fun findSingleTitle(all: List<OcrLine>, top: Double, bottom: Double): OcrLine? {
        val limit = top + (bottom - top) * 0.55
        return all.filter { it.cy <= limit && headerOf(it)?.kind == 0 }.minByOrNull { it.cy }
            ?.takeIf { t -> all.count { it.cy > t.cy + t.h } >= 3 }
    }

    private fun fromHeader(headers: List<Header>, lines: List<OcrLine>): List<ShotItem> {
        val t = headers[0].line
        val h = max(1.0, t.h.toDouble())
        val next = headers.drop(1).firstOrNull()
        val left = t.x0 - h
        val right = next?.line?.x0?.minus(h) ?: Double.MAX_VALUE
        val below = lines.filter { it.cy > t.cy + 0.8 * h }
        val titleCol = below.filter { it.x0 >= left && it.x0 < right }
        val artistHead = headers.firstOrNull { it.kind == 1 }
        if (artistHead != null) {
            val aLeft = artistHead.line.x0 - h
            val aNext = headers.firstOrNull { it.line.x0 > artistHead.line.x0 + h }
            val aRight = aNext?.line?.x0?.minus(h) ?: Double.MAX_VALUE
            val artistCol = below.filter { it.x0 >= aLeft && it.x0 < aRight }
            val items = ArrayList<ShotItem>()
            for (tl in titleCol.sortedBy { it.cy }) {
                val a = artistCol.filter { abs(it.cy - tl.cy) <= 0.75 * max(tl.h, it.h) }.minByOrNull { abs(it.cy - tl.cy) }
                items.add(ShotItem(a?.text.orEmpty(), cleanTitle(tl.text)))
            }
            return items
        }
        // без столбца исполнителей: названия идут двухэтажными строками (название, под ним исполнитель)
        val rows = stackedRows(titleCol)
        if (rows != null) return rows.mapNotNull { rowToItem(it) }
        return titleCol.sortedBy { it.cy }.map { ShotItem("", cleanTitle(it.text)) }
    }

    private fun fromStacked(lines: List<OcrLine>): List<ShotItem> {
        if (lines.size < 4) return emptyList()
        val medH = ShotText.median(lines.map { it.h.toDouble() })
        val cols = clusters(lines, max(6.0, 0.7 * medH)).filter {
            it.size >= 4 && ShotText.median(it.map { l -> l.text.length.toDouble() }) >= 4
        }
        val items = ArrayList<ShotItem>()
        for (c in cols) {
            val rows = stackedRows(c) ?: continue
            if (rows.size < 3) continue
            val triple = isTriple(rows)
            items.addAll(rows.mapNotNull { rowToItem(it, triple) })
        }
        return items
    }

    private fun fromInline(lines: List<OcrLine>): List<ShotItem> {
        val medH = ShotText.median(lines.map { it.h.toDouble() })
        var best: List<ShotItem> = emptyList()
        for (col in clusters(lines, max(10.0, 1.5 * medH))) {
            if (col.size < 3) continue
            val hits = col.sortedBy { it.cy }.mapNotNull { l ->
                val t = l.text.trim()
                val m = indexedInlineRe.find(t) ?: inlineRe.find(t) ?: return@mapNotNull null
                ShotItem(cleanTitle(m.groupValues[1]), cleanTitle(m.groupValues[2]))
            }
            // в столбце с треками «Артист – Название» должно быть у большинства строк
            if (hits.size >= 3 && hits.size * 100 >= col.size * 55 && hits.size > best.size) best = hits
        }
        return best
    }

    private fun fromPairedColumns(lines: List<OcrLine>): List<ShotItem> {
        if (lines.size < 6) return emptyList()
        val medH = ShotText.median(lines.map { it.h.toDouble() })
        val cols = clusters(lines, max(6.0, 0.7 * medH)).filter {
            it.size >= 3 && ShotText.median(it.map { l -> l.text.length.toDouble() }) >= 4
        }
        for (i in 0 until cols.size - 1) {
            val a = cols[i]
            val b = cols[i + 1]
            if (abs(a.size - b.size) > max(1, a.size / 4)) continue
            val items = ArrayList<ShotItem>()
            var hit = 0
            for (la in a.sortedBy { it.cy }) {
                val lb = b.minByOrNull { abs(it.cy - la.cy) }
                val ok = lb != null && abs(lb.cy - la.cy) <= 0.7 * la.h
                if (ok) hit++
                items.add(ShotItem(if (ok) lb!!.text else "", cleanTitle(la.text)))
            }
            if (hit * 10 >= a.size * 7) return items
        }
        return emptyList()
    }

    // ───────────────────────── главный вход ─────────────────────────

    /** Список плейлистов («17 songs» под каждым названием): названия в нём — не треки. */
    private fun looksLikePlaylistOfPlaylists(raw: List<OcrLine>): Boolean =
        raw.count { countRe.matches(it.text.trim()) } >= 3

    private val navLabels: Set<String> = listOf(
        "home", "search", "your library", "library", "create", "premium", "browse", "radio",
        "главная", "главное", "поиск", "коллекция", "моя волна", "радио", "подкасты и книги", "детям", "потоки"
    ).map { ShotText.norm(it) }.toSet()

    /**
     * Нижняя панель вкладок («Home · Search · Your Library») и мини-плеер над ней: в них названия играющего трека, которые
     * в список не входят. Если подписи вкладок найдены в нижней четверти, всё, что ниже отметки чуть выше них, отбрасывается.
     */
    private fun navCutoff(all: List<OcrLine>, top: Double, bottom: Double): Double? {
        val zone = top + (bottom - top) * 0.75
        val nav = all.filter { it.cy >= zone && ShotText.norm(it.text) in navLabels }
        if (nav.size < 2) return null
        val cy = ShotText.median(nav.map { it.cy })
        if (nav.count { abs(it.cy - cy) <= 0.6 * it.h } < 2) return null
        return cy - 0.1 * (bottom - top)
    }

    internal fun debugHeaders(raw: List<OcrLine>): String {
        val merged = glue(raw.filter { it.text.isNotBlank() })
        val top = merged.minOf { it.y0 }.toDouble()
        val bottom = merged.maxOf { it.y1 }.toDouble()
        val table = findTableHeader(merged, top, bottom)
        val single = findSingleTitle(merged, top, bottom)
        return "table=" + table?.joinToString { "${it.kind}:${it.line.text}@${it.line.y0}" } + " single=" + single?.let { "${it.text}@${it.y0}" }
    }

    fun parse(raw: List<OcrLine>): List<ShotItem> {
        val merged = glue(raw.filter { it.text.isNotBlank() })
        if (merged.isEmpty()) return emptyList()
        val top = merged.minOf { it.y0 }.toDouble()
        val bottom = merged.maxOf { it.y1 }.toDouble()
        val table = findTableHeader(merged, top, bottom)
        val single = if (table == null) findSingleTitle(merged, top, bottom) else null
        val navEnd = navCutoff(merged, top, bottom)
        val lines = merged.filter { !isNoise(it) && (navEnd == null || it.cy <= navEnd) }
        if (lines.size < 2) return emptyList()

        val found: List<ShotItem> = if (table != null) fromHeader(table, lines) else {
            val scope = if (single != null) lines.filter { it.cy > single.cy + single.h } else lines
            val st = fromStacked(scope)
            when {
                st.size >= 3 -> st
                looksLikePlaylistOfPlaylists(merged) -> emptyList()
                else -> {
                    val inl = fromInline(scope)
                    if (inl.size >= 3) inl else {
                        val paired = fromPairedColumns(scope)
                        if (paired.isNotEmpty()) paired else if (single != null) fromTitleOnly(scope) else emptyList()
                    }
                }
            }
        }
        return polish(found)
    }

    /** Страница альбома: самый длинный столбец названий под шапкой «ТРЕК». Исполнитель — из строки «Исполнитель: …», если читается. */
    private fun fromTitleOnly(lines: List<OcrLine>): List<ShotItem> {
        val medH = ShotText.median(lines.map { it.h.toDouble() })
        val col = clusters(lines, max(6.0, 0.7 * medH))
            .filter { it.size >= 3 && ShotText.median(it.map { l -> l.text.length.toDouble() }) >= 5 }
            .maxByOrNull { it.size } ?: return emptyList()
        return col.sortedBy { it.cy }.map { ShotItem("", cleanTitle(it.text)) }
    }

    // ───────────────────────── после разбора ─────────────────────────

    /** Символ-разделитель «Исполнитель • Альбом», который распознавание прочитало как «+», «»» или «e»: ищем один и тот же везде. */
    private val sepTokenRe = Regex("""\s+(\S)\s+""")

    private fun stripAlbumSuffix(items: List<ShotItem>): List<ShotItem> {
        val withArtist = items.filter { it.artist.isNotBlank() }
        if (withArtist.size < 3) return items
        val counts = HashMap<Char, Int>()
        for (it in withArtist) {
            val seen = HashSet<Char>()
            for (m in sepTokenRe.findAll(it.artist)) {
                val c = m.groupValues[1][0]
                if (!Character.isLetterOrDigit(c) || c in "eEoOcC") seen.add(c)
            }
            for (c in seen) counts[c] = (counts[c] ?: 0) + 1
        }
        val sure = "•·●∙»«°*¢"
        val best = counts.entries.maxByOrNull { it.value }
        val common = if (best != null && best.value * 100 >= withArtist.size * 60) best.key else null
        return items.map { item ->
            var a = item.artist
            // уверенные «пуговицы» режем всегда; неуверенные («+», «e») только если они встречаются почти в каждой строке
            val cut = Regex("""\s+([${Regex.escape(sure)}]|${if (common != null) Regex.escape(common.toString()) else "(?!)"})\s+""").find(a)
            if (cut != null) a = a.substring(0, cut.range.first)
            ShotItem(cleanArtist(a), item.title)
        }
    }

    /** Одинокий первый знак перед исполнителем: значок E (explicit), прочитанный как «@», «О», «Е», «0», «€»… */
    private fun isBadgeToken(w: String): Boolean =
        w.length == 1 && (!w[0].isLetterOrDigit() || w[0] in "OoОоEeЕе0€")

    private fun cleanArtist(s: String): String {
        var t = s.trim().trimStart { it in trimStart }.trimEnd { it in trimEnd }
        val words = t.split(Regex("\\s+")).toMutableList()
        while (words.isNotEmpty() && badgeRe.matches(words.first())) words.removeAt(0)
        if (words.size >= 2 && isBadgeToken(words.first()) && ShotText.letters(words.drop(1).joinToString(" ")) >= 2) words.removeAt(0)
        t = words.joinToString(" ").trim()
        t = t.replace(Regex("""[,;]\s*$"""), "").trim()
        return t
    }

    /** Исправление опечаток распознавания: «Trove Sivan» рядом с пятью «Troye Sivan» — это один исполнитель. */
    private fun unifyArtists(items: List<ShotItem>): List<ShotItem> {
        val freq = LinkedHashMap<String, Int>()
        for (i in items) if (i.artist.isNotBlank()) freq[i.artist] = (freq[i.artist] ?: 0) + 1
        if (freq.size < 2) return items
        val repl = HashMap<String, String>()
        for ((a, n) in freq) {
            val na = ShotText.norm(a)
            if (na.length < 5) continue
            var best: String? = null
            var bestN = n
            for ((b, m) in freq) {
                if (a == b || m <= bestN) continue
                val nb = ShotText.norm(b)
                val lim = if (na.length >= 10) 2 else 1
                if (abs(na.length - nb.length) <= lim && ShotText.edit(na, nb) <= lim) { best = b; bestN = m }
            }
            if (best != null && bestN >= 2 * n) repl[a] = best
        }
        return items.map { if (it.artist in repl) ShotItem(repl[it.artist]!!, it.title) else it }
    }

    private fun polish(found: List<ShotItem>): List<ShotItem> {
        var items = found
            .map { ShotItem(if (quality(it.artist) < 0.7) "" else cleanArtist(it.artist), cleanTitle(it.title)) }
            .filter { ShotText.alnum(it.title) >= 2 && quality(it.title) >= 0.7 }
        items = stripAlbumSuffix(items)
        items = unifyArtists(items)
        val seen = HashSet<String>()
        return items.filter { seen.add(ShotText.norm(it.artist).take(12) + "|" + it.key) }
    }

    // ───────────────────────── несколько снимков ─────────────────────────

    /**
     * Снимки одного плейлиста идут внахлёст (прокрутил — снял ещё раз), поэтому повторяющийся хвост предыдущего снимка
     * и начало следующего склеиваются; остальные повторы убираются по названию.
     */
    fun merge(pages: List<List<ShotItem>>): List<ShotItem> {
        val out = ArrayList<ShotItem>()
        for (page in pages) {
            var k = min(out.size, page.size)
            while (k > 0) {
                val tail = out.subList(out.size - k, out.size)
                if ((0 until k).all { tail[it].key == page[it].key }) break
                k--
            }
            out.addAll(page.drop(k))
        }
        val seen = HashSet<String>()
        return out.filter { seen.add(it.key) }
    }

    fun toText(items: List<ShotItem>): String = items.joinToString("\n") { it.line }
}
