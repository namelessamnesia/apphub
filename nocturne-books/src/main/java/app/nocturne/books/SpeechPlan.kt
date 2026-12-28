package app.nocturne.books

import kotlin.math.*

/** Per-narrator parameters. All ratios operate in the model, before timbre conversion. */
internal data class Delivery(
    val rate:Float=.95f, val pitch:Float=1f, val expression:Float=.04f,
    val pause:Float=1f, val treble:Float=0f, val englishActor:Int=-1, val phraseSlot:Int=-1
)

internal data class Inflection(val rate:Float=1f, val pitch:Float=1f, val emphasis:Int=0)
internal data class Utterance(val text:String, val spans:List<Inflection>,
    val breakMs:Int?=null, val paragraph:Boolean=false, val english:Boolean=false,
    val expressive:Boolean=false, val continues:Boolean=false) {
    /** Autostress inserts +, or replaces е with ё. Both retain the enclosing style. */
    fun controls(stressed:String, voice:Delivery):Controls {
        val n=stressed.length+2
        val c=Controls(FloatArray(n){1f},FloatArray(n){1f},LongArray(n))
        var src=0
        var begin=0
        for((end,ch) in stressed.withIndex()) {
            if(ch !in ".!?…" && end<stressed.lastIndex) continue
            val kind=SpokenRussian.type(stressed.substring(begin,end+1))
            for(i in begin..end) {
                val style=spans.getOrElse(src){ Inflection() }
                val letter=stressed[i]
                if(letter!='+' || text.getOrNull(src)=='+') src++
                val emphasis=style.emphasis
                val pos=(i-begin).toFloat()/max(1,end-begin)
                // The native question label supplies the main contour. Avoid raising
                // every question at the last syllable, especially Russian wh-questions.
                val tail=when(kind) {
                    "general_q","tag_q" -> 1.85f
                    "alternative_q" -> .6f
                    "exclam" -> .9f
                    else -> -.38f
                }
                // The new question contour is centred on the stressed vowel in tune().
                // Keep the original shape in the plain reading mode.
                val focal=expressive && kind=="general_q"
                // A comma supplied by Silero at a book boundary is not a full stop.
                // Let the model keep its native contour instead of layering on a
                // sentence-final pitch drop. Keep explicit punctuation and SSML.
                val openTail=expressive && continues && end==stressed.lastIndex &&
                    kind=="st" && stressed[end]==','
                val shape=when {
                    focal -> 0f
                    openTail -> max(0f,.4f-pos)
                    else -> .4f-pos+tail*max(0f,(pos-.62f)/.38f)
                }
                val accent=if(focal && emphasis==2) 1f else when(emphasis){2->1.05f;1->1.025f;-1->.98f;else->1f}
                c.pitch[i+1]=(voice.pitch*style.pitch*accent*(1f+voice.expression*shape)).coerceIn(.75f,1.30f)
                c.rate[i+1]=when(letter) {
                    '.',',','!','?',':',';','–','…' -> 1f
                    else -> (voice.rate*style.rate*when(emphasis){2->.90f;1->.96f;else->1f}).coerceIn(.70f,1.35f)
                }
                if(letter=='я' && stressed.getOrNull(i-1)=='+' && (i==1 || stressed.getOrNull(i-2)==' ')
                    && (i==stressed.lastIndex || !stressed[i+1].isLetter())) {
                    c.rate[i]=.70f
                    c.rate[i+1]=.70f
                }
                if(emphasis==2 && letter in "абвгдеёжзийклмнопрстуфхцчшщъыьэюя+") c.emphasis[i+1]=1
            }
            begin=end+1
        }
        return c
    }
}
internal data class Controls(val rate:FloatArray, val pitch:FloatArray, val emphasis:LongArray)

/** Tiny, local SSML subset for plain text. No XML evaluation, resources, entities or external audio. */
internal object SpeechPlan {
    private val scripts=Regex("[A-Za-z]+|[А-Яа-яЁё]+")
    private val latin=Regex("[A-Za-z]+")
    private val token=Regex("""<(/?)([a-zA-Z][a-zA-Z0-9_-]{0,24})\b([^<>]{0,112})>|\u2029|(?:\r?\n[ \t]*){2,}""")
    private val attribute=Regex("""([a-zA-Z]+)\s*=\s*["']([^"']{1,20})["']""")
    private val time=Regex("""(\d{1,5}(?:\.\d{1,3})?)(ms|s)""")
    private fun ratio(s:String?):Float {
        if(s==null || !s.endsWith('%'))return 1f
        val number=s.dropLast(1).toFloatOrNull()?.takeIf { it.isFinite() } ?: return 1f
        return (number/100+(if(s[0] in "+-") 1f else 0f)).coerceIn(.7f,1.35f)
    }
    fun make(raw:String,aliases:Map<String,String> = emptyMap()):List<Utterance> {
        val lines=mutableListOf<Utterance>()
        val sentence=StringBuilder()
        val styles=mutableListOf<Inflection>()
        val stack=mutableListOf<Pair<String,Inflection>>()
        val normal=Inflection()
        var style=normal
        var space=false
        var en=false
        fun flush(ms:Int?=null,paragraph:Boolean=false) {
            val flat=sentence.toString()
            var start=0
            for(piece in Phrases.divide(flat)) {
                val at=flat.indexOf(piece,start).coerceAtLeast(start)
                lines.add(Utterance(piece,styles.subList(at,at+piece.length).toList(),english=en))
                start=at+piece.length
            }
            if(ms!=null || paragraph) {
                if(lines.isEmpty() && ms!=null)lines.add(Utterance("",emptyList()))
                if(lines.isNotEmpty()) {
                    val last=lines.last()
                    val pause=if(ms!=null) min(5000,(last.breakMs ?: 0)+ms) else last.breakMs
                    lines[lines.lastIndex]=last.copy(breakMs=pause,paragraph=paragraph && pause==null)
                }
            }
            sentence.clear()
            styles.clear()
            space=false
        }
        fun appendText(s:String) {
            if(s.isEmpty())return
            val value=if(en) Phrases.clean(s.replace('’','\'').replace(Regex("""\[\d{1,4}]""")," "))
                else SpokenRussian.clean(s,aliases)
            if(value.isNotEmpty()) {
                if(sentence.isNotEmpty() && (space || s.first().isWhitespace()) && value.first() !in ".!?…,:;") {
                    sentence.append(' ')
                    styles.add(style)
                }
                sentence.append(value)
                repeat(value.length){styles.add(style)}
                space=false
            }
            if(s.last().isWhitespace()) space=true
        }
        // Split after markup parsing, before Russian normalization. A user-defined
        // Cyrillic pronunciation of a Latin name explicitly overrides detection.
        fun add(rawPart:String) {
            val expanded=SpokenRussian.chapters(rawPart)
            val part=if(aliases.isEmpty()) expanded else latin.replace(expanded) { aliases[it.value.lowercase()] ?: it.value }
            var start=0
            var seen=false
            for(m in scripts.findAll(part)) {
                val english=m.value.first() in 'A'..'Z' || m.value.first() in 'a'..'z'
                if(english!=en) {
                    if(seen) {
                        appendText(part.substring(start,m.range.first))
                        start=m.range.first
                    }
                    if(sentence.isNotEmpty())flush()
                    en=english
                }
                seen=true
            }
            appendText(part.substring(start))
        }
        var pos=0
        for(m in token.findAll(raw)) {
            add(raw.substring(pos,m.range.first))
            pos=m.range.last+1
            val name=m.groupValues[2].lowercase()
            val args=attribute.findAll(m.groupValues[3]).associate {it.groupValues[1].lowercase() to it.groupValues[2].lowercase()}
            when {
                name.isEmpty() -> flush(paragraph=true)
                m.groupValues[1]=="/" -> if(stack.lastOrNull()?.first==name)style=stack.removeAt(stack.lastIndex).second
                name=="break" -> time.matchEntire(args["time"].orEmpty())?.let {
                    val multiplier=if(it.groupValues[2]=="s")1000 else 1
                    flush((it.groupValues[1].toDouble()*multiplier).roundToInt().coerceIn(0,5000))
                }
                name in listOf("prosody","emphasis") && stack.size<8 && !m.value.endsWith("/>") -> {
                    stack.add(name to style)
                    style=if(name=="prosody") style.copy(rate=(style.rate*ratio(args["rate"])).coerceIn(.7f,1.35f),
                        pitch=(style.pitch*ratio(args["pitch"])).coerceIn(.75f,1.3f))
                    else style.copy(emphasis=when(args["level"]){"strong"->2;"reduced"->-1;"none"->0;else->1})
                }
            }
        }
        add(raw.substring(pos))
        flush()
        require(lines.size<=80) { "Слишком много фрагментов для синтеза" }
        return lines
    }
}
