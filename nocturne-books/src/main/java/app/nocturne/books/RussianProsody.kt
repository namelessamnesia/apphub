package app.nocturne.books

/** Operates on the synthesis copy only. Never splits a stored reading-clock period. */
internal object RussianProsody {
    private val emphasis=Regex("""(?<![\p{L}*])\*([а-яА-ЯёЁ+]{1,32})\*(?![\p{L}*])""")
    private val end=Regex("""[.!?…]+\s+(?=\S)""")
    private val shortTitle=Regex("""(?i)(?:\b(?:mr|ms|mrs|dr|prof|st|jr|sr|rev|etc)|\b[a-z]|\b[a-z]\.[a-z])\.$""")
    private val token=Regex("""[а-яё+]+""")
    private val subjects=setOf("я","ты","мы","вы","он","она","они","это")
    private val weak=setOf("а","и","но","ну","в","на","к","с","по","из","же","ведь","не","ни","бы","б","ж","лишь","уже","ещё","еще","ли","что","как")
    private val vowels="аоуэиыеёяю"
    private val connected=Regex("""(?:ия|ию|ии|ие|ая|яя|ую|юю|ое|ее|ые|ея|ья|ье|ью)$""")
    private val reflexive=Regex("""(?:лись|лась|лся|лось|тся|ться|ешься|емся)$""")
    private val fillers=setOf("а","но","ну","и","ведь","уже","еще","ещё","разве","неужели","правда","может","точно","тоже","всё","все")
    private val starts=setOf("слышишь","слышите","видишь","видите","хочешь","хотите","помнишь","помните",
        "знаешь","знаете","пойдём","пойдем","пойдёшь","пойдешь","готов","готова","готовы","можно","нужно","будешь","будете")
    private val lightEnd=Regex("""(?:ый|ий|ой|ую|ая|ое|ее|ые|ие|ого|его|ыми|ими|аяся|ется|ится|лись|лась)$""")

    fun plan(raw:String,aliases:Map<String,String> = emptyMap(),continues:Boolean=false):List<Utterance> {
        val input=emphasis.replace(raw) { "<emphasis level=\"strong\">${it.groupValues[1]}</emphasis>" }
        val plan=SpeechPlan.make(input,aliases)
        val out=ArrayList<Utterance>()
        for((i,p) in plan.withIndex()) {
            if(p.text.isBlank()) { out.add(p); continue }
            var start=0
            // Separate real stops. A long pause in the middle of a single acoustic
            // prediction can stretch the first vowel of the following sentence.
            for(m in end.findAll(p.text)) {
                val stop=m.range.first+m.value.trimEnd().length
                val text=p.text.substring(start,stop)
                if(!text.any { it.isLetter() } || !p.text.substring(m.range.last+1).any { it.isLetter() })continue
                if(p.english && shortTitle.containsMatchIn(text))continue
                if(text.length<16 && '?' !in text && p.text.length<42 && '?' !in p.text)continue
                out.add(Utterance(text,p.spans.subList(start,stop),english=p.english,expressive=true))
                start=m.range.last+1
            }
            val joined=p.breakMs==null && !p.paragraph && (i<plan.lastIndex || continues)
            out.add(p.copy(text=p.text.substring(start),spans=p.spans.drop(start),expressive=true,continues=joined))
        }
        return out
    }

    // Silero expects IDs for the leading | and trailing ~ as well as the added +.
    // Focus ID 3 is the model's own single-star question accent.
    fun tune(s:String,c:Controls,expression:Float=.04f):LongArray? {
        val words=token.findAll(s).toList()
        if(words.isEmpty())return null
        fun plain(m:MatchResult)=m.value.replace("+","")
        fun slow(i:Int,factor:Float,minimum:Float=.70f) {
            if(c.emphasis[i+1]!=0L)return
            val original=c.rate[i+1]
            c.rate[i+1]=minOf(original,(original*factor).coerceAtLeast(minimum))
        }
        // A leading single consonant can get only one frame, particularly in
        // "в конце". Stretch this onset only before another consonant.
        if(words.size>1 && plain(words.first()) in setOf("в","с","к") &&
            words[1].value.first() !in vowels && words[1].value.first()!='+' &&
            words[1].range.first==words[0].range.last+2) {
            val at=words[0].range.first
            if(c.rate[at+1]<=1.03f)slow(at,.67f,.62f)
        }
        for(m in words) {
            val w=plain(m)
            if(w.length<4 || w.count { it in vowels }<2)continue
            val boundary=s.getOrNull(m.range.last+1) in listOf('.',',',';','!','?',':','…')
            val last=m.value.indexOfLast { it in vowels }
            val stressed=m.value[last]=='ё' || m.value.getOrNull(last-1)=='+'
            val adjacent=!stressed && connected.containsMatchIn(w)
            val reflex=!stressed && reflexive.containsMatchIn(w)
            if(!adjacent && !reflex && !boundary && !lightEnd.containsMatchIn(w))continue
            // The decoder rounds predicted durations to whole frames. A few
            // percent on a 2-3 frame vowel can leave it completely unchanged.
            // Preserve the stressed nucleus in "моя" and "большая".
            val start=m.range.first+maxOf(0,last-1)
            for(i in start..m.range.last) {
                if(s[i]=='+')continue
                val factor=when {
                    adjacent && i<m.range.first+last && (s.getOrNull(i-1)=='+' || s[i]=='ё') -> 1f
                    adjacent -> .82f
                    reflex -> .84f
                    boundary -> .88f
                    else -> .92f
                }
                slow(i,factor)
            }
        }
        if(SpokenRussian.type(s)!="general_q")return null
        val manual=words.firstOrNull { m -> m.range.any { c.emphasis[it+1]>0 } }
        val li=words.indexOfFirst { plain(it)=="ли" }
        val first=words.indexOfFirst { plain(it) !in fillers }.coerceAtLeast(0)
        fun lexical(m:MatchResult):Boolean {
            val w=plain(m)
            return w !in weak && w !in subjects && w !in fillers && w.any { it in vowels }
        }
        val candidate=manual ?: when {
            li>0 -> words[li-1]
            // In a direct address the name before the comma is not the question.
            first+1<words.size && s.getOrNull(words[first].range.last+1)==',' &&
                plain(words[first+1]) in subjects -> words.drop(first+2).firstOrNull { lexical(it) }
            first+1<words.size && s.getOrNull(words[first].range.last+1)==',' &&
                plain(words[first+1]) in starts -> words[first+1]
            words.size==1 -> words.first()
            plain(words[first]) in subjects -> words.drop(first+1).firstOrNull { lexical(it) }
            plain(words[first]) in starts -> words[first]
            first>0 && lexical(words[first]) -> words[first]
            else -> null
        } ?: return null
        if(manual==null && (plain(candidate) in weak || plain(candidate) in subjects))return null
        val mask=LongArray(c.rate.size)
        for(i in candidate.range) {
            mask[i+1]=3L
            c.emphasis[i+1]=0L
        }
        val centre=candidate.range.firstOrNull { i -> s[i] in vowels && (s[i]=='ё' || s.getOrNull(i-1)=='+') }
            ?: candidate.range.filter { s[it] in vowels }.singleOrNull()
            ?: return mask
        // A local rise followed by a gentle return, tied to the marked syllable.
        // Keep Silero's trained mask even if additional melody has been disabled.
        val amount=expression.coerceIn(0f,.12f)
        if(amount>0f) for(i in s.indices) {
            if(s[i] !in 'а'..'я' && s[i]!='ё' && s[i]!='+')continue
            val distance=(i-centre-.5)/2.0
            val rise=(2.85f*amount).coerceAtMost(.16f)*kotlin.math.exp(-.5*distance*distance).toFloat()
            val fall=if(i>candidate.range.last+1) minOf(amount,.055f) else 0f
            c.pitch[i+1]=(c.pitch[i+1]*(1f+rise-fall)).coerceIn(.75f,1.30f)
        }
        return mask
    }
}
