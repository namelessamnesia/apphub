package app.nocturne.books

/** Narrow grammatical cues only. Unknown contexts are left to the model.
 * Resolve each occurrence independently, never cache a context-dependent accent. */
internal object ReadingContext {
    // Full forms only. Keep ambiguous forms out of the unconditional dictionary.
    private val accents="""звон+ит звон+ишь звон+ят позвон+ит позвон+ишь позвон+ят перезвон+ит
        включ+ит включ+ишь включ+ат выключ+ит отключ+ит повтор+ит повтор+ишь повтор+ят
        начал+ась началс+я принял+а понял+а занял+а взял+а дал+а отдал+а сдал+а
        ждал+а спал+а жил+а был+а взял+ась принял+ась верн+улась
        крас+ивее крас+ивейший б+анты т+орты т+ортов ш+арфы ср+едства ср+едствами
        килом+етр килом+етра килом+етров сантим+етр сантим+етра сантим+етров
        докум+ент докум+енты догов+ор догов+оры катал+ог катал+ога кварт+ал
        кварт+ала алфав+ит алфав+ита портф+ель портф+еля жалюз+и щав+ель
        облегч+ить углуб+ить балов+ать избалов+ать обесп+ечение ход+атайство
        нам+ерение зав+идно д+осуха д+онизу издалек+а вдалек+е
        впотьм+ах навстр+ечу наиз+усть по+одаль
        фр+одо б+ильбо г+эндальф г+эндальфа г+эндальфу г+эндальфом г+эндальфе
        араг+орн араг+орна араг+орну араг+орном араг+орне г+имли м+ерри
        л+еголас л+еголаса л+еголасу л+еголасом г+оллум г+оллума г+оллуму г+оллумом
        х+оббит х+оббита х+оббиту х+оббитом х+оббиты х+оббитов х+оббитам х+оббитами
        х+урин х+урина т+уор т+уора т+ургон т+ургона м+оргот м+оргота м+орготом
        ил+уватар т+улкас с+индары м+ириэль н+имлот ф+инвэ эльд+алиэ
        подожд+и подожд+ите оглян+улась оглян+улся оберн+улся оберн+улась
        прошепт+ал прошепт+ала прошепт+али спрос+ил спрос+ила спрос+или
        отв+етил отв+етила отв+етили улыбн+улся улыбн+улась протян+ула
        поднял+а поднял+ась подошл+а ушл+а пришл+а вошл+а нашл+а пошл+а
        вздохн+ула""".trim().split(Regex("""\s+"""))
        .associateBy { it.replace("+","") }
    private val tokens=Regex("""[а-яё+]+|[.,!?:;…]""")
    // «ли» alone signals a question, not the meaning of the verb.
    private val location=setOf("возле","рядом","посреди","около","неподвижно","здесь","там","напротив","у")
    private val pronouns=setOf("он","она","оно","кто")
    private val infinitive=Regex("""[а-яё]+(?:ть|ти|чь)(?:ся|сь)?""")
    // A comma can enclose a location inside the same question. Never carry
    // the search into the next sentence or treat every -ть noun as a verb.
    private val near=setOf("там","здесь","рядом")
    private val placeVerbs=setOf("ждать","искать","сидеть","стоять","ночевать","оставаться","останавливаться")
    private val parentheticalPlace=setOf("у","в","во","на","около","возле","за","под","перед","между")
    private fun afterLocation(cue:String,tail:List<String>,original:String):String {
        val close=tail.indexOfLast { it=="," }
        if(cue in near && tail.firstOrNull()=="," &&
            tail.getOrNull(1) in parentheticalPlace && close in 3..7 && tail.count { it=="," }==2) {
            val verb=tail.getOrNull(close+1).orEmpty()
            if(verb in placeVerbs)
                return "ст+оит"
        }
        return if(tail.any { infinitive.matches(it) })original else "сто+ит"
    }

    fun apply(text:String,overrides:Set<String> = emptySet()):String {
        val words=tokens.findAll(text).toList()
        var i=0
        return tokens.replace(text) { m ->
            val previous=words.getOrNull(i-1)?.value?.replace("+","")
            val next=words.getOrNull(++i)?.value?.replace("+","")
            val w=m.value
            if(w in overrides || '+' in w) return@replace w
            accents[w]?.let { return@replace it }
            when(w) {
                "ее" -> "её"
                "еще" -> "ещё"
                "все" -> when(next) {
                    "равно","закончилось","кончено","получилось","произошло","изменилось" -> "всё"
                    else -> w
                }
                "начала" -> when(previous) {
                    "она","девушка","мать","сестра","женщина" -> "начал+а"
                    "с","до","от","после","для","самого" -> "нач+ала"
                    else -> w
                }
                "мука" -> when(previous) {
                    "пшеничная","ржаная","овсяная","рисовая","кукурузная" -> "мук+а"
                    "невыносимая","душевная","страшная","настоящая" -> "м+ука"
                    else -> w
                }
                "атлас" -> when {
                    previous in listOf("географический","дорожный","школьный","анатомический") || next in listOf("мира","дорог","звёздного") -> "+атлас"
                    previous in listOf("шёлковый","шелковый","гладкий") -> "атл+ас"
                    else -> w
                }
                "замка","замке","замком","замку" -> when {
                    previous in listOf("старинного","средневекового","королевского","средневековом","королевском","башни","башня","стены","ворота","стен","руины","хозяин","средневековым","средневековому") -> w.replaceFirst("а","+а")
                    previous in listOf("дверного","навесного","кодового","дверном","навесном","дверным","кодовым","дверному","скважина","личинка") -> w.replace("к","к+")
                    else -> w
                }
                // Isolated initial «я» often collapses into the next vowel in Silero.
                "я" -> if(previous==null || previous in listOf(".","!","?","…",":")) "+я" else w
                "города" -> when(previous) {
                    "из","около","вокруг","возле","центре","центр","окраине","краю","этого","старого","родного","нашего","жители","жителей","мэр","улицы","пределами" -> "г+орода"
                    "все","наши","большие","эти","другие","новые","старые" -> "город+а"
                    "два","три","четыре" -> "г+орода"
                    else -> w
                }
                "воды" -> when(previous) {
                    "без","из","глоток","стакан","капля","капли","питьевой","чистой","холодной","горячей","берега","поверхности","края","уровень","немного","шум","запас","нет","наберите","выпить","попить","много","мало","до","у","струя" -> "вод+ы"
                    "тихие","бурные","минеральные","талые","чистые","эти","подземные","тёмные","темные" -> "в+оды"
                    else -> w
                }
                "реки" -> when(previous) {
                    "берег","берегу","берега","дно","дне","вдоль","этой","из","течение","течением","течения","устье","устья","посреди","нашей" -> "рек+и"
                    "эти","наши","горные","широкие","все" -> "р+еки"
                    "две" -> "рек+и"
                    else -> w
                }
                "замок" -> when {
                    previous in listOf("старинный","средневековый","древний","рыцарский","королевский","сказочный") || next in listOf("короля","рыцаря","дракона") -> "з+амок"
                    previous in listOf("дверной","врезной","навесной","кодовый","амбарный","защёлкнул","запер","отпер") || next in listOf("двери","зажигания","щёлкнул") -> "зам+ок"
                    else -> w
                }
                "плачу" -> when(next) {
                    "за","наличными","картой","налоги","деньги" -> "плач+у"
                    "от","навзрыд","горько" -> "пл+ачу"
                    else -> w
                }
                "стоит" -> when {
                    previous in listOf("сколько","чего","дорого","дёшево") || next in listOf("денег","дорого","дёшево","попробовать","подумать") -> "ст+оит"
                    next=="ли" -> {
                        fun following(offset:Int)=words.getOrNull(i+offset)?.value?.replace("+","")
                        val at=if(following(1) in pronouns) 2 else 1
                        val cue=following(at).orEmpty()
                        when {
                            cue in setOf("денег","дорого","дёшево") || infinitive.matches(cue) -> "ст+оит"
                            cue in location -> afterLocation(cue,words.asSequence().drop(i+at+1)
                                .map { it.value.replace("+","") }
                                .takeWhile { it=="," || it.firstOrNull()?.isLetter()==true }
                                .toList(),w)
                            else -> w
                        }
                    }
                    next in listOf("возле","рядом","посреди","около","неподвижно") -> "сто+ит"
                    else -> w
                }
                else -> w
            }
        }
    }
}
