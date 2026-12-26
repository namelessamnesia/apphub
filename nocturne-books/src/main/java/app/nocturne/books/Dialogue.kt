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
    const val direct = "0123456789abcde"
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
