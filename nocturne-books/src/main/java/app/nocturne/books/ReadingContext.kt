package app.nocturne.books

/** Narrow grammatical cues only. Unknown contexts are left to the model.
 * Resolve each occurrence independently, never cache a context-dependent accent. */
internal object ReadingContext {
    private val tokens=Regex("""[а-яё+]+|[.,!?:;…]""")
    // «ли» alone signals a question, not the meaning of the verb.
    private val location=setOf("возле","рядом","посреди","около","неподвижно","здесь","там","напротив","у")
    private val pronouns=setOf("он","она","оно","кто")
    private val infinitive=Regex("""[а-яё]+(?:ть|ти|чь)(?:ся|сь)?""")
    fun apply(text:String,overrides:Set<String> = emptySet()):String {
        val words=tokens.findAll(text).toList()
        var i=0
        return tokens.replace(text) { m ->
            val previous=words.getOrNull(i-1)?.value?.replace("+","")
            val next=words.getOrNull(++i)?.value?.replace("+","")
            val w=m.value
            if(w in overrides || '+' in w) return@replace w
            when(w) {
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
                            cue in location && words.asSequence().drop(i+at+1)
                                .map { it.value.replace("+","") }
                                .takeWhile { it.firstOrNull()?.isLetter()==true }
                                .none { infinitive.matches(it) } -> "сто+ит"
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
