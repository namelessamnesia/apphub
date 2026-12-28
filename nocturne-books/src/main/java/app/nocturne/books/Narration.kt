package app.nocturne.books

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class RussianVoice(val id: Int, val name: String, val profile: String, val speaker: String? = null)

object Voices {
    // Supertonic 3 voice.bin contains F1…F5, M1…M5. Names are local UI aliases.
    private val factory = listOf(
        RussianVoice(0, "Анна", "Женский · F1"), RussianVoice(1, "Вера", "Женский · F2"),
        RussianVoice(2, "Алиса", "Женский · F3"), RussianVoice(3, "София", "Женский · F4"),
        RussianVoice(4, "Дарья", "Женский · F5"), RussianVoice(5, "Илья", "Мужской · M1"),
        RussianVoice(6, "Михаил", "Мужской · M2"), RussianVoice(7, "Роман", "Мужской · M3"),
        RussianVoice(8, "Лев", "Мужской · M4"), RussianVoice(9, "Артём", "Мужской · M5"),
        RussianVoice(10, "Бая", "Женский · Silero", "baya"),
        RussianVoice(11, "Айдар", "Мужской · Silero", "aidar"),
        RussianVoice(12, "Ксения", "Женский · Silero", "kseniya"),
        RussianVoice(13, "Евгений", "Мужской · Silero", "eugene"),
        RussianVoice(14, "Ксения II", "Женский · Silero", "xenia"),
    )
    @Volatile internal var personal: List<RussianVoice> = emptyList()
    @Volatile internal var piperEnabled=false
    private val piper=listOf(
        RussianVoice(23,"Ирина","Женский · Piper"),
        RussianVoice(24,"Денис","Мужской · Piper"),
        RussianVoice(25,"Дмитрий","Мужской · Piper"),
        RussianVoice(26,"Руслан","Мужской · Piper")
    )
    val all: List<RussianVoice> get() = factory + personal + if(piperEnabled) piper else emptyList()
    fun group(id: Int) = when(id) { in 23..26 -> 4; in 15..22 -> 2; in 10..14 -> 1; else -> 0 }
    fun isFemale(id: Int) = id in 0..4 || id==10 || id==12 || id==14 || id==23 && piperEnabled
    fun isMale(id: Int) = id in 5..9 || id==11 || id==13 || id in 24..26 && piperEnabled || personal.any { it.id==id }
    fun get(id: Int) = all.firstOrNull { it.id == id } ?: if(id in 15..22) factory[11] else factory.first()
}

data class Publication(val title: String, val author: String, val sections: List<Section>)
data class Section(val title: String, val lines: List<String>, val roles:String="", val joins:String="", val people:List<String> = emptyList())

class ReadProblem(message: String) : Exception(message)
internal fun ensure(ok: Boolean, message: String) { if (!ok) throw ReadProblem(message) }
internal const val TOO_BIG = "Книга слишком большая. Попробуйте разделить её на части."
internal const val MAX_CHARS = 2_500_000
internal fun InputStream.limited(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16384)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        ensure(n <= limit - out.size(), TOO_BIG)
        out.write(buffer, 0, n)
    }
}

object Phrases {
    private val spaces = Regex("[\\s\\u00A0\\u2000-\\u200B\\u202F]+")
    private val end = Regex("""[.!?…]+[»"”)]*(?=\s|$)""")
    private val weak = Regex("""(?:[,;:]|[–—])(?=\s)""")
    private val abbreviations = Regex("""(?:\b[А-ЯЁA-Z]|(?:^|\s)(?:г|ул|стр|т|им|др|см|рис|гл|д|н|п|вв))\.$""")
    const val LIMIT = 148
    fun clean(s: String) = s.replace("\u00ad", "").replace("\uFEFF", "").replace(spaces, " ").trim()
    private val bindRight=setOf("в","во","с","со","на","у","к","ко","за","под","над","из","для","от","до",
        "по","при","без","об","о","через","перед","не","ни","и","а","но","что","чтобы","как","или")
    private val conjunction=setOf("и","а","но","или","пока","когда","чтобы","потому","который","которая")
    // Only the fallback for unpunctuated Russian. Keep the preposition with its
    // complement and leave enough right context for a separate model call.
    private fun breath(window:String,remaining:Int):Int? {
        if(window.none { it in 'а'..'я' || it in 'А'..'Я' } || '<' in window || '>' in window)return null
        val limit=minOf(LIMIT,remaining-32)
        var fallback:Int?=null
        for(i in limit downTo maxOf(72,limit-48)) {
            if(window[i]!=' ')continue
            val left=window.substring(0,i).substringAfterLast(' ').lowercase().replace("+","")
            val right=window.substring(i+1).substringBefore(' ').lowercase().replace("+","")
            if(left in bindRight || left.lastOrNull()?.isDigit()==true ||
                right in setOf("ли","же","бы","б","ж"))continue
            if(right in conjunction)return i
            if(fallback==null)fallback=i
        }
        return fallback
    }
    fun divide(raw: String): Sequence<String> = sequence {
        val text = raw.split('\u2029').joinToString("\u2029") { clean(it) }
        var offset = 0
        while (offset < text.length) {
            val window = text.substring(offset, minOf(offset + LIMIT + 1, text.length))
            val stop = if (window.length <= LIMIT) window.length else {
                val strong = end.findAll(window).map { it.range.last + 1 }
                    .lastOrNull { it in 25..LIMIT && !abbreviations.containsMatchIn(window.take(it)) }
                val soft = weak.findAll(window).lastOrNull { it.range.last in 60 until LIMIT }
                strong ?: soft?.let { it.range.last + 1 }
                    ?: breath(window,text.length-offset)
                    ?: window.lastIndexOf(' ', LIMIT).takeIf { it > 0 }
                    ?: if (window[LIMIT].isLowSurrogate()) LIMIT - 1 else LIMIT
            }
            // Never cut a supported tag through an attribute value.
            val lt=window.lastIndexOf('<',stop-1)
            val safe=if(lt>0 && lt>window.lastIndexOf('>',stop-1) && text.indexOf('>',offset+lt) in
                (offset+stop)..(offset+lt+140)) lt else stop
            val piece = window.take(safe).trim()
            if (piece.any { it.isLetterOrDigit() }) yield(piece)
            offset += safe
            while (offset < text.length && text[offset].isWhitespace()) offset++
        }
    }
    fun seconds(text: String) = (text.length / 14.0 + .3).roundToInt().coerceAtLeast(1)
}

/** A book uses a stable reading clock. Actual speech length may vary with the voice. */
class ReadingClock(val lengths: IntArray) {
    val starts = IntArray(lengths.size + 1)
    init {
        require(lengths.isNotEmpty() && lengths.size <= 160)
        lengths.forEachIndexed { i, length ->
            require(length in 1..60)
            starts[i + 1] = starts[i] + length
        }
    }
    val duration get() = starts.last()
    fun part(second: Int) = (starts.indexOfFirst { it > second }.let { if (it < 0) starts.lastIndex else it } - 1)
        .coerceIn(lengths.indices)
    fun second(part: Int, elapsedMs: Long, actualMs: Long): Int {
        val span = actualMs.takeIf { it > 0 } ?: (lengths[part] * 1000L)
        return starts[part] + (elapsedMs.coerceIn(0, span) * lengths[part] / span).toInt().coerceAtMost(lengths[part] - 1)
    }
    fun offsetMs(second: Int, part: Int, actualMs: Long) =
        (second - starts[part]).coerceIn(0, lengths[part] - 1).toLong() *
            (actualMs.takeIf { it > 0 } ?: lengths[part] * 1000L) / lengths[part]
    fun uri(id: Long, index: Int) = "nocturne://$id/$index?d=${lengths.joinToString(",")}"
    companion object {
        fun read(uri: String) = ReadingClock(uri.substringAfter("?d=").substringBefore('&')
            .split(',').map { it.toInt() }.toIntArray())
    }
}

/** Bound the size of every generated timeline, even for a novel in a single TXT file. */
internal class Chapters(private val maxChars:Int=MAX_CHARS,private val maxParts:Int=32000) {
    private val result = ArrayList<Section>()
    private val lines = ArrayList<String>()
    private val roles=StringBuilder()
    private val joins=StringBuilder()
    private val people=ArrayList<String>()
    private var heading = ""
    private var count = 0
    private var part = 1
    private var total = 0
    private var scene = Scene()
    private var buffered: String? = null
    private var pendingHeading = false
    private val pending = StringBuilder()
    fun begin(label: String) {
        emit("")
        flush()
        finish()
        heading = Phrases.clean(label).take(180)
        scene = Scene()
        pendingHeading = heading.isNotBlank()
        part = 1
    }
    fun paragraph(value: String) {
        val s = Phrases.clean(value)
        if (!s.any { it.isLetterOrDigit() }) return
        total += s.length
        ensure(total <= maxChars, TOO_BIG)
        emit(s)
        buffered=s
    }
    private fun emit(following: String) {
        val s=buffered ?: return
        buffered=null
        if (pendingHeading) {
            if (!s.equals(heading, ignoreCase = true)) append(heading.trimEnd('.', ' ') + ".")
            pendingHeading = false
        }
        val parts=scene.read(s,following)
        if (parts.size==1 && parts.first().role==Dialogue.N) {
            append(s)
        } else {
            flush()
            for((k,fragment) in parts.withIndex()) {
                pending.append(fragment.text)
                flush(fragment.role,k>0,fragment.person)
            }
        }
    }
    private fun append(text: String) {
        if (pending.isNotEmpty() && pending.length + 1 + text.length > Phrases.LIMIT) flush()
        if (pending.isNotEmpty()) pending.append('\u2029')
        pending.append(text)
    }
    private fun flush(role:Char=Dialogue.N,continuation:Boolean=false,person:String="") {
        if (pending.isEmpty()) return
        var join=continuation
        Phrases.divide(pending.toString()).forEach { phrase ->
            if (lines.size == 120) { finish(); part++ }
            ensure(++count <= maxParts, TOO_BIG)
            joins.append(if(join && lines.isNotEmpty()) '1' else '0')
            join=true
            lines.add(phrase)
            roles.append(role)
            people.add(person)
        }
        pending.clear()
    }
    private fun finish() {
        if (lines.isEmpty()) return
        ensure(result.size < 1800, TOO_BIG)
        val name = if (heading.isBlank()) "Часть ${result.size + 1}" else if (part == 1) heading else "$heading · $part"
        result.add(Section(name, lines.toList(),roles.toString(),joins.toString(),people.toList()))
        people.clear()
        joins.clear()
        roles.clear()
        lines.clear()
    }
    fun book(title: String, author: String, fallback: String): Publication {
        emit("")
        flush()
        finish()
        ensure(result.isNotEmpty(), "В книге нет доступного текста. Для сканов нужно распознавание текста.")
        return Publication(Phrases.clean(title).ifBlank { fallback }.take(300),
            Phrases.clean(author).take(240), result)
    }
}

object SpeechFiles {
    fun folder(files: File, id: Long) = File(files, "books/$id")
    fun path(files: File, id: Long, index: Int) = File(folder(files, id), "$index.txt")
    fun read(files: File, id: Long, index: Int): List<String> {
        val file = path(files, id, index)
        ensure(file.length() in 1..100000, "Текст главы недоступен")
        return file.readLines().also { rows ->
            ensure(rows.size in 1..160 && rows.all { it.length in 1..Phrases.LIMIT }, "Ошибка текста главы")
        }
    }
    fun save(files: File, id: Long, book: Publication) {
        val dest = folder(files, id)
        val temp = File(dest.parentFile, ".$id.part")
        check(!dest.exists() && temp.mkdirs())
        try {
            book.sections.forEachIndexed { i, section ->
                File(temp, "$i.txt").writeText(section.lines.joinToString("\n"))
            }
            check(temp.renameTo(dest))
        } finally { if (temp.exists()) temp.deleteRecursively() }
    }
}

fun wave(samples: FloatArray, rate: Int): ByteArray {
    require(samples.isNotEmpty() && rate in 8000..96000 && samples.size <= 90 * rate)
    val bytes = samples.size * 2
    val out = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
    out.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray()).putInt(16)
    out.putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
    out.put("data".toByteArray()).putInt(bytes)
    for (s in samples) out.putShort((s.coerceIn(-1f, 1f) * 32767).roundToInt().toShort())
    return out.array()
}

/** A paragraph may contain several narration periods. Keep the typeset text together
 * without making a single scroll target taller than a typical phone viewport. */
internal fun printRanges(lines:List<String>,joins:String):List<IntRange> = buildList {
    var start=0
    var length=0
    for(i in lines.indices) {
        if(i>0 && (joins.getOrNull(i)!='1' || length+1+lines[i].length>210)) {
            add(start until i)
            start=i
            length=0
        }
        length+=lines[i].length+1
    }
    if(lines.isNotEmpty()) add(start..lines.lastIndex)
}
