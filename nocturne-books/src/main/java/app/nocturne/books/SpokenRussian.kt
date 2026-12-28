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
    private val word=Regex("""(?:\+?[а-яё])++""")
    private val q=Regex("""^(?:(?:а|но|ну|так|тогда|и)\s+)?(?:(?:в|во|на|у|от|с|со|к|ко|до|о|об|из|для|про|за|по)\s+)?(?:как|когда|как(?:ая|ое|ой|ую|ие|их|им|ого|ому|ом|ою|ими)|котор(?:ая|ое|ый|ую|ые|ых|ым|ого|ому|ом|ой|ыми)|где|зачем|почему|кто|откуда|куда|что|сколько|чей|чья|чьё|чьи|чем|чём|чего|кого|кому|кем|ком|чему|отчего)(?![а-яё])""")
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
    private val names=mapOf(
        "john" to "джон", "james" to "джеймс", "jack" to "джек", "jane" to "джейн",
        "smith" to "смит", "george" to "джордж", "charles" to "чарльз", "london" to "лондон",
        "sherlock" to "шерлок", "holmes" to "холмс", "watson" to "ватсон", "mary" to "мэри",
        "alice" to "алиса", "harry" to "гарри", "potter" to "поттер", "william" to "уильям",
        "jean" to "жан", "valjean" to "вальжан", "hugo" to "гюго", "paris" to "париж",
        "thomas" to "томас", "michael" to "майкл", "henry" to "генри", "david" to "дэвид",
        "new" to "нью", "york" to "йорк", "nocturne" to "нокт+юрн", "google" to "гугл",
        "youtube" to "ютуб", "android" to "андроид"
    )
    private val english=Regex("[a-zA-Z]+")
    private val multi=Regex("ch|sh|ph|qu|th|ck|oo|ee|ou|ai|ay|ea|ya|yu|zh|[a-z]")
    private val digraphs=mapOf("ch" to "ч","sh" to "ш","ph" to "ф","qu" to "кв",
        "th" to "т","ck" to "к","oo" to "у","ee" to "и","ou" to "ау","ai" to "эй",
        "ay" to "эй","ea" to "и","ya" to "я","yu" to "ю","zh" to "ж")
    private val mono="а б к д е ф г х и дж к л м н о п к р с т у в в кс и з".split(" ")
    private fun foreign(source:String,aliases:Map<String,String>):String {
        val key=source.lowercase()
        aliases[key]?.let { return it }
        names[key]?.let { return it }
        if(key.length==1 || source.all {it.isUpperCase()} && source.length<=6)
            return key.map {latin[it-'a']}.joinToString(" ")
        return multi.replace(key) {digraphs[it.value] ?: mono[it.value[0]-'a']}
    }
    private val ordinal=("нулевой первый второй третий четвёртый пятый шестой седьмой восьмой девятый " +
        "десятый одиннадцатый двенадцатый тринадцатый четырнадцатый пятнадцатый шестнадцатый семнадцатый восемнадцатый девятнадцатый").split(' ')
    private val decades="ноль десятый двадцатый тридцатый сороковой пятидесятый шестидесятый семидесятый восьмидесятый девяностый".split(' ')
    private val centuries="ноль сотый двухсотый трёхсотый четырёхсотый пятисотый шестисотый семисотый восьмисотый девятисотый".split(' ')
    private fun year(n:Int,form:String):String {
        val k=when {
            n%1000==0 -> n
            n%100==0 -> n%1000
            n%100<20 -> n%100
            n%10==0 -> n%100
            else -> n%10
        }
        val last=when {
            k==2000 -> "двухтысячный"
            k==1000 -> "тысячный"
            k>=100 -> centuries[k/100]
            k>=20 -> decades[k/10]
            else -> ordinal[k]
        }
        val prefix=if(n==k) "" else cardinal((n-k).toString()).removePrefix("одна ")+" "
        return prefix+when {
            form=="года" -> (if(last=="третий") "третьего" else last.dropLast(2)+"ого")+" года"
            form!="году" -> "$last год"
            last=="третий" -> "третьем году"
            else -> last.dropLast(2)+"ом году"
        }
    }
    // Never route Russian chapter numbers such as «Глава IV» to an English actor.
    // A standalone Latin I, common in English, must remain a pronoun.
    private val heading=Regex("""(?<![\p{L}])(глава|часть|книга|том|раздел|акт|пролог|эпизод|гл\.)\s+([IVXLC]{1,9}|[1-9]\d{0,2})(?![\p{L}\d-])""",RegexOption.IGNORE_CASE)
    private val roman by lazy {
        val units=listOf("","I","II","III","IV","V","VI","VII","VIII","IX")
        val tens=listOf("","X","XX","XXX","XL","L","LX","LXX","LXXX","XC")
        (1..100).associateBy { if(it==100)"C" else tens[it/10]+units[it%10] }
    }
    fun chapters(text:String):String = heading.replace(text) { m ->
        val label=m.groupValues[1].lowercase().let { if(it=="гл.") "глава" else it }
        val raw=m.groupValues[2]
        val n=raw.toIntOrNull() ?: roman[raw.uppercase()] ?: return@replace m.value
        val order=year(n,"год").removeSuffix(" год")
        val title=when {
            label !in listOf("глава","книга","часть") -> order
            order.endsWith("третий") -> order.removeSuffix("третий")+"третья"
            else -> order.dropLast(2)+"ая"
        }
        "$label $title"
    }

    private val yearSuffix=Regex("""(?<![а-яё0-9])(?:(в|во|с|до|после|из|от)\s+)?([12]\d{3}|[1-9]\d{2})\s*(г\.|года?(?![а-яё])|году(?![а-яё]))""")
    private val abbreviations=listOf(
        """т\.\s*д\.""" to "так далее", """т\.\s*п\.""" to "тому подобное",
        """т\.\s*е\.""" to "то есть", """т\.\s*к\.""" to "так как",
        """стр\.(?=\s*\d)""" to "страница ", """гл\.(?=\s*\d)""" to "глава ",
        """г\.(?=\s*\d{3,4})""" to "год ", """г\.(?=\s*[а-яё])""" to "город ",
        """ул\.(?=\s*[а-яё])""" to "улица ", """им\.(?=\s*[а-яё])""" to "имени "
    ).map { Regex("(?<![а-яё])"+it.first) to it.second }

    // Preserve a shared abbreviation/full stop before lowercasing loses the cue.
    private val finalAbbreviation=Regex("""(?i)(?<![а-яё0-9])(?:[12]\d{3}\s*г|т\.\s*[дп])\.(?=\s+(?-i:[А-ЯЁ][а-яё]))""")
    fun clean(text:String,aliases:Map<String,String> = emptyMap()):String {
        val punctuated=finalAbbreviation.replace(text) { it.value+"." }
        var expanded=english.replace(punctuated){ foreign(it.value,aliases) }.lowercase()
            .replace('\u00a0',' ').replace('\u202f',' ')
            .replace(Regex("([аеёиоуыэюя])\u0301"),"+$1")
        expanded=yearSuffix.replace(expanded) {
            val pre=it.groupValues[1]
            val word=it.groupValues[3]
            val form=when {
                word!="г." -> word
                pre in listOf("в","во") -> "году"
                pre.isNotEmpty() -> "года"
                else -> "год"
            }
            (if(pre.isEmpty()) "" else "$pre ")+year(it.groupValues[2].toInt(),form)+
                (if(word!="г.") "" else if(it.range.last==expanded.lastIndex) "." else " ")
        }
        for((rule,reading) in abbreviations) expanded=rule.replace(expanded,reading)
        val noNotes=footnote.replace(expanded," ").ifBlank {expanded}.replace("...","…")
            .replace(Regex("""[?]+!+[!?]*|!+\?[!?]*"""),"?").replace(Regex("!{2,}"),"!").replace(Regex("""\?{2,}"""),"?")
        val times=hhmm.replace(noNotes) {
            val h=it.groupValues[1].toInt()
            val m=it.groupValues[2].toInt()
            small(h)+" "+count(h,"час","часа","часов")+
                if(m==0)"" else " "+small(m,true)+" "+count(m,"минута","минуты","минут")
        }
        val quantities=Regex("""(?<![\d.,])(\d{1,9})\s*(%|кг|км|см|мм|кВт)(?![а-яё])""",RegexOption.IGNORE_CASE).replace(times) {
            val unit=when(it.groupValues[2].lowercase()) {
                "кг" -> "килограмм"
                "км" -> "километр"
                "см" -> "сантиметр"
                "мм" -> "миллиметр"
                "квт" -> "киловатт"
                else -> "процент"
            }
            val n=it.groupValues[1]
            cardinal(n)+" "+count(n.toInt(),unit,unit+"а",unit+"ов")
        }
        val raw=numbers.replace(quantities) {" "+cardinal(it.value)+" "}
            .lowercase().replace("—","–").replace("%"," процентов ").replace("№"," номер ")
            .replace(Regex("""\+(?![аеёиоуыэюя])""")," ")
        val mapped=buildString {
            for(c in raw) when(c) {
                in 'а'..'я','ё','.',',',';',':','?','!','-','–','…' -> append(c)
                '+' -> append(c)
                else -> append(' ')
            }
        }
        return space.replace(mapped," ").trim(' ','–','-').replace(Regex(" +([.,;:!?…])"),"$1")
    }
    fun parts(text:String):List<String> = Phrases.divide(clean(text)).toList()
    fun vocals(s:String)=s.indices.filter {s[it] in "аеёиоуыэюя"}
    fun words(text:String)=word.findAll(text).map {it.value}.distinct().filter {'+' !in it && it.length in 2..40 && vocals(it).size in 2..10}.toList()
    fun stressed(text:String,marks:Map<String,String>)=word.replace(text){ if('+' in it.value) it.value else marks[it.value] ?: it.value }
}
