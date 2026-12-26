package app.nocturne.books

/** Attribution is based only on explicit Russian speech verbs close to direct speech.
 * All text, including the author's words, stays readable in its original order. */
internal object Dialogue {
    const val N='n'
    const val M='m'
    const val F='f'
    data class Part(val text:String,val role:Char=N)
    private val verb=Regex("""\b(сказал|рассказал|спросил|ответил|произн[её]с|прошептал|шепнул|воскликнул|продолжил|заметил|добавил|проговорил|выдохнул|подумал|возразил|закричал|крикнул|пробормотал|буркнул|промолвил|повторил|подтвердил|вздохнул|рассмеялся|рассмеялась|отозвался|отозвалась|улыбнулся|улыбнулась|согласился|согласилась|перебил|объяснил|уточнил|поинтересовался|поинтересовалась|напомнил|удивился|удивилась|позвал|прочитал|вымолвил|предложил|попросил|прошепнул|приказал|отметил|признался|призналась|поздоровался|поздоровалась|подхватил|догадался|догадалась|проворчал)(а?)\b""",RegexOption.IGNORE_CASE)
    private val separator=Regex("""\s+[—–-]\s+""")
    private val quotes=Regex("""[«„“"]([^»“”"]+)[»“”"]""")
    private fun who(s:String):Char {
        val matches=verb.findAll(s).map {
            val form=it.value.lowercase()
            if(form.endsWith("а") || form.endsWith("лась")) F else M
        }.distinct().take(2).toList()
        return matches.singleOrNull() ?: N
    }
    fun split(s:String):List<Part> {
        fun normal()=listOf(Part(s))
        if(s.isBlank()) return emptyList()
        if(s.first() in "—–-") {
            val first=separator.find(s) ?: return normal()
            val again=separator.find(s,first.range.last+1)
            val attribution=s.substring(first.range.last+1,again?.range?.first ?: s.length)
                .take(88).substringBefore(".").substringBefore(";")
            val role=who(attribution)
            if(role==N)return normal()
            return buildList {
                add(Part(s.take(first.range.first),role))
                add(Part(s.substring(first.range.first,again?.range?.first ?: s.length).trim()))
                if(again!=null) add(Part(s.substring(again.range.first).trim(),role))
            }
        }
        val quote=quotes.find(s) ?: return normal()
        val lead=s.take(quote.range.first).trim()
        val tail=s.substring(quote.range.last+1).trim()
        val before=if(lead.endsWith(':')) who(lead.takeLast(90).substringAfterLast('.')) else N
        val after=if(tail.trimStart(' ', ',', '.', '!', '?').firstOrNull() in listOf('—','–','-'))
            who(tail.trimStart('.',',',' ').take(90).substringBefore('.')) else N
        val role=when {before==N->after;after==N || before==after->before;else->N}
        if(role==N)return normal()
        return buildList {
            if(lead.isNotBlank()) add(Part(lead))
            if(tail.any {it.isLetterOrDigit()}) {
                add(Part(quote.value,role));add(Part(tail))
            } else add(Part(quote.value+tail,role))
        }
    }
}

data class Casting(val enabled:Boolean=false,val female:Int=1,val male:Int=5) {
    fun voice(role:Char?,narrator:Int):Int = when {
        !enabled->narrator
        role==Dialogue.F && female in 0..4->female
        role==Dialogue.M && male in 5..9->male
        else->narrator
    }
}
