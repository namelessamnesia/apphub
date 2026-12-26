package app.nocturne.books

internal object Dialogue {
    const val N='n'
    const val M='m'
    const val F='f'
    data class Part(val text:String,val role:Char=N)
    fun split(s:String,lead:Char=N)=Scene().split(s,lead).map { Part(it.text,it.role) }
}

data class Casting(val enabled:Boolean=false,val female:Int=1,val male:Int=5,val infer:Boolean=false) {
    fun voice(role:Char?,narrator:Int):Int = when {
        !enabled->narrator
        role!=null && role in RoleEdits.direct -> RoleEdits.direct.indexOf(role)
        (role=='f' || (role=='F' && infer)) && Voices.isFemale(female)->female
        (role=='m' || (role=='M' && infer)) && Voices.isMale(male)->male
        else->narrator
    }
}

/** Sparse per-phrase corrections live in the chapter URI and follow the book
 * through backup and chapter reordering. A dash restores the imported cue. */
internal object RoleEdits {
    // Skip f, m and n. These are dialogue cues in old books.
    const val direct = "0123456789abcdeghijklpqrstu"
    // Place the book-wide assignments before &o= so a local override always wins.
    fun names(people:List<String>):String {
        val tags=people.joinToString(",").trimEnd(',')
        return if(tags.isEmpty()) "" else "&a=$tags"
    }
    fun person(uri:String,index:Int)=uri.substringAfter("&a=","").substringBefore('&').split(',').getOrNull(index).orEmpty()
    fun actor(uri:String,index:Int)=uri.substringAfter("&c=","").substringBefore('&').getOrNull(index)
    fun effective(uri:String,index:Int,auto:Char?)=resolve(resolve(auto,actor(uri,index)),assigned(uri,index))
    fun setActor(uri:String,person:String,voice:Char):String {
        require(person.isNotBlank() && (voice=='-' || voice in direct))
        val people=uri.substringAfter("&a=","").substringBefore('&').split(',')
        if(person !in people)return uri
        val old=uri.substringAfter("&c=","").substringBefore('&').padEnd(people.size,'-').toCharArray()
        people.forEachIndexed {i,name-> if(name==person) old[i]=voice}
        val value=String(old).trimEnd('-')
        val base=uri.substringBefore("&o=").substringBefore("&c=")
        val overrides=if("&o=" in uri)"&o="+edits(uri) else ""
        return base+(if(value.isEmpty())"" else "&c=$value")+overrides
    }
    private fun edits(uri:String) = uri.substringAfter("&o=","").substringBefore('&')
    fun assigned(uri:String,index:Int) = edits(uri).getOrNull(index) ?: '-'
    fun resolve(auto:Char?,manual:Char?) = when(manual) {
        Dialogue.F,Dialogue.M,Dialogue.N -> manual
        else -> if (manual!=null && manual in direct) manual else auto
    }
    fun set(uri:String,index:Int,role:Char):String {
        val n=ReadingClock.read(uri).lengths.size
        require(index in 0 until n && (role in "fmn-" || role in direct))
        val chars=edits(uri).take(n).padEnd(n,'-').toCharArray()
        chars[index]=role
        val value=String(chars).trimEnd('-')
        val base=uri.substringBefore("&o=")
        return if(value.isEmpty()) base else "$base&o=$value"
    }
}
