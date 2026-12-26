package app.nocturne.books

/** Prefer words of attribution. For standalone dialogue, also check self-reference and an introduction.
 * All text, including the author's words, stays readable in its original order. */
internal object Dialogue {
    const val N='n'
    const val M='m'
    const val F='f'
    data class Part(val text:String,val role:Char=N)
    private val separator=Regex("""\s+[—–-]\s+""")
    private val quotes=Regex("""[«„“"]([^»“”"]+)[»“”"]""")
    private fun who(s:String)=Attribution.author(s)
    fun split(s:String,lead:Char=N):List<Part> {
        fun normal()=listOf(Part(s))
        fun self(text:String): Char {
            val own=Attribution.self(text)
            return if(own==N) lead else if(lead==N || lead==own) own else N
        }
        if(s.isBlank()) return emptyList()
        if(s.first() in "—–-") {
            val first=separator.find(s) ?: return listOf(Part(s,self(s)))
            val again=separator.find(s,first.range.last+1)
            val attribution=s.substring(first.range.last+1,again?.range?.first ?: s.length)
                .take(88).substringBefore(".").substringBefore(";")
            val role=who(attribution)
            if(role==N) return if(again==null && s[first.range.first-1] !in ",.?!…") listOf(Part(s,self(s))) else normal()
            return buildList {
                add(Part(s.take(first.range.first),role))
                add(Part(s.substring(first.range.first,again?.range?.first ?: s.length).trim()))
                if(again!=null) add(Part(s.substring(again.range.first).trim(),role))
            }
        }
        val quote=quotes.find(s) ?: return normal()
        val intro=s.take(quote.range.first).trim()
        val tail=s.substring(quote.range.last+1).trim()
        val before=Attribution.lead(intro)
        val after=if(tail.trimStart(' ', ',', '.', '!', '?').firstOrNull() in listOf('—','–','-'))
            who(tail.trimStart('.',',',' ').take(90).substringBefore('.')) else N
        val role=when {
            before!=N && after!=N && before!=after->N
            before!=N->before
            after!=N->after
            intro.isEmpty() && !tail.any {it.isLetterOrDigit()}->self(quote.groupValues[1])
            else->N
        }
        if(role==N)return normal()
        return buildList {
            if(intro.isNotBlank()) add(Part(intro))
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

/** Sparse per-phrase corrections live in the chapter URI and follow the book
 * through backup and chapter reordering. A dash restores the imported cue. */
internal object RoleEdits {
    private fun edits(uri:String) = uri.substringAfter("&o=","").substringBefore('&')
    fun assigned(uri:String,index:Int) = edits(uri).getOrNull(index) ?: '-'
    fun resolve(auto:Char?,manual:Char?) = when(manual) {
        Dialogue.F,Dialogue.M,Dialogue.N -> manual
        else -> auto
    }
    fun set(uri:String,index:Int,role:Char):String {
        val n=ReadingClock.read(uri).lengths.size
        require(index in 0 until n && role in "fmn-")
        val chars=edits(uri).take(n).padEnd(n,'-').toCharArray()
        chars[index]=role
        val value=String(chars).trimEnd('-')
        val base=uri.substringBefore("&o=")
        return if(value.isEmpty()) base else "$base&o=$value"
    }
}
