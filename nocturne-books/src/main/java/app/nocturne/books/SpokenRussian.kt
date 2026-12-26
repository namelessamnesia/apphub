package app.nocturne.books

/** Speech-only normalisation. Never rewrite the saved book, highlights or reading clock. */
internal object SpokenRussian {
    private val numbers = Regex("[0-9]+")
    private val footnote = Regex("""\[\s*\d{1,4}\s*]""")
    private val space = Regex("\\s+")
    private val hhmm=Regex("""(?<!\d)([01]?\d|2[0-3]):([0-5]\d)(?!\d)""")
    private val basic="ноль один два три четыре пять шесть семь восемь девять десять одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать семнадцать восемнадцать девятнадцать".split(' ')
    private val tens="ноль десять двадцать тридцать сорок пятьдесят шестьдесят семьдесят восемьдесят девяносто".split(' ')
    private val hundreds="ноль сто двести триста четыреста пятьсот шестьсот семьсот восемьсот девятьсот".split(' ')
    private val latin="эй би си ди и эф джи эйч ай джей кей эл эм эн о пи кью ар эс ти ю ви дабл-ю икс уай зет".split(' ')
    private fun count(n:Int,a:String,b:String,c:String)=when {
        n%100 in 11..14 ->c
        n%10==1 ->a
        n%10 in 2..4 ->b
        else->c
    }
    private fun small(n:Int,female:Boolean=false)=buildList {
        if(n>=100)add(hundreds[n/100])
        if(n%100>=20)add(tens[n%100/10])
        val last=if(n%100<20)n%100 else n%10
        if(last!=0 || n==0) add(when {
            female && last==1 ->"одна"
            female && last==2 ->"две"
            else -> basic[last]
        })
    }.joinToString(" ")
    private fun cardinal(s:String):String {
        if(s.length>9 || s.length>1 && s.startsWith('0')) return s.map {basic[it-'0']}.joinToString(" ")
        val n=s.toInt()
        return buildList {
            val m=n/1000000
            val k=n/1000%1000
            if(m>0){add(small(m));add(count(m,"миллион","миллиона","миллионов"))}
            if(k>0){add(small(k,true));add(count(k,"тысяча","тысячи","тысяч"))}
            if(n%1000>0 || n==0)add(small(n%1000))
        }.joinToString(" ")
    }
    private val word=Regex("[а-яё]+")
    private val q=Regex("""^(?:а |но |ну )?(?:как|когда|како[йею]|какая|где|зачем|почему|кто|откуда|куда|что|сколько|чей|чья|чем|кого)\b""")
    fun type(sentence:String):String {
        val clean=sentence.lowercase().trimStart(' ','-','–','—','«','"','„','“').trimEnd('»','"','”',' ').replace("+","")
        return when {
            '?' in clean && (clean.endsWith(", правда?") || clean.endsWith(", да?")) -> "tag_q"
            '?' in clean && " или " in clean -> "alternative_q"
            '?' in clean && q.containsMatchIn(clean) -> "wh_q"
            '?' in clean -> "general_q"
            '!' in clean -> "exclam"
            else -> "st"
        }
    }
    fun clean(text:String):String {
        val noNotes=footnote.replace(text," ").ifBlank {text}.replace("...","…")
            .replace(Regex("""[?]+!+[!?]*|!+\?[!?]*"""),"?").replace(Regex("!{2,}"),"!").replace(Regex("""\?{2,}"""),"?")
        val times=hhmm.replace(noNotes) {
            val h=it.groupValues[1].toInt()
            val m=it.groupValues[2].toInt()
            small(h)+" "+count(h,"час","часа","часов")+
                if(m==0)"" else " "+small(m,true)+" "+count(m,"минута","минуты","минут")
        }
        val raw=numbers.replace(times) {" "+cardinal(it.value)+" "}
            .lowercase().replace("—","–").replace("%"," процентов ").replace("№"," номер ")
            .replace("т. е.","то есть").replace("т. д.","так далее").replace("т. п.","тому подобное")
        val mapped=buildString {
            for(c in raw) when(c) {
                in 'а'..'я','ё','.',',',';',':','?','!','-','–','…' -> append(c)
                in 'a'..'z' -> append(" ${latin[c-'a']} ")
                else -> append(' ')
            }
        }
        return space.replace(mapped," ").trim(' ','–','-').replace(Regex(" +([.,;:!?…])"),"$1")
    }
    // Bound memory even for a long serial number or an abbreviation-heavy sentence.
    /** Expand common abbreviations before number conversion and speech chunking. */
    private fun expandAbbreviations(text: String): String {
        return text
            .replace(Regex("""(?i)\bи\s+т\.\s*д\."""), "и так далее")
            .replace(Regex("""(?i)\bи\s+т\.\s*п\."""), "и тому подобное")
            .replace(Regex("""(?i)\bт\.\s*е\."""), "то есть")
            .replace(Regex("""(?i)\bг\.(?=\s+\d{3,4}\b)"""), "год")
            .replace(Regex("""(?i)\bстр\.(?=\s+\d)"""), "страница")
    }
    fun parts(text:String):List<String> = Phrases.divide(clean(expandAbbreviations(text.lowercase()))).toList()
    fun vocals(s:String)=s.indices.filter {s[it] in "аеёиоуыэюя"}
    fun words(text:String)=word.findAll(text).map {it.value}.distinct().filter {it.length in 2..40 && vocals(it).size in 2..10}.toList()
    fun stressed(text:String,marks:Map<String,String>)=word.replace(text){ marks[it.value] ?: it.value }
}
