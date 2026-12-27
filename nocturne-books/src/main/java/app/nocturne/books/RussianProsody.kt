package app.nocturne.books

/** Operates on the synthesis copy only. Never splits a stored reading-clock period. */
internal object RussianProsody {
    private val emphasis=Regex("""(?<![\p{L}*])\*([а-яА-ЯёЁ+]{1,32})\*(?![\p{L}*])""")
    private val end=Regex("""[.!?…]+\s+(?=\S)""")
    private val shortTitle=Regex("""(?i)(?:\b(?:mr|ms|mrs|dr|prof|st|jr|sr|rev|etc)|\b[a-z]|\b[a-z]\.[a-z])\.$""")
    private val token=Regex("""[а-яё+]+""")
    private val subjects=setOf("я","ты","мы","вы","он","она","они","это")
    private val weak=setOf("а","и","но","ну","в","на","к","с","по","из","же","ведь","не","уже","ещё","еще","бы","ли","что","как")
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
    fun tune(s:String,c:Controls):LongArray? {
        val words=token.findAll(s).toList()
        fun plain(m:MatchResult)=m.value.replace("+","")
        for(m in words) {
            val w=plain(m)
            if(w.length<4 || w.count { it in "аоуэиыеёяю" }<2)continue
            val boundary=s.getOrNull(m.range.last+1) in listOf('.',',',';','!','?',':','…')
            if(!boundary && !lightEnd.containsMatchIn(w))continue
            val last=m.value.indexOfLast { it in "аоуэиыеёяю" }
            val factor=if(boundary) .88f else .92f
            val from=m.range.first+maxOf(0,last-1)
            for(i in from..m.range.last) {
                if(c.emphasis[i+1]==0L)c.rate[i+1]=(c.rate[i+1]*factor).coerceAtLeast(.70f)
            }
        }
        if(SpokenRussian.type(s)!="general_q" || words.isEmpty())return null
        val manual=words.firstOrNull { m -> m.range.any { c.emphasis[it+1]>0 } }
        val li=words.indexOfFirst { plain(it)=="ли" }
        val candidate=manual ?: when {
            li>0 -> words[li-1]
            words.size==1 -> words.first()
            plain(words.first()) in subjects -> words.drop(1).firstOrNull { plain(it) !in weak }
            else -> null
        } ?: return null
        if(manual==null && (plain(candidate) in weak || plain(candidate) in subjects))return null
        val mask=LongArray(c.rate.size)
        for(i in candidate.range) {
            mask[i+1]=3L
            // No second lexical emphasis on an already focused question.
            c.emphasis[i+1]=0L
        }
        return mask
    }
}
