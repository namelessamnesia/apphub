package app.nocturne.books

import java.net.URI
import java.util.Locale

/** Parse a pasted/shared video URL. Only an ID and an optional timestamp survive. */
data class VideoLink(val id:String,val start:Int) {
    init { require(validId(id) && start in 0..MAX) }
    fun watch()="https://www.youtube.com/watch?v=$id&t=${start}s"

    companion object {
        const val MAX = 604800
        private val key=Regex("[a-zA-Z0-9_-]{11}")
        private val url=Regex("""https?://[^\s<>"«»]+""",RegexOption.IGNORE_CASE)
        private val stamp=Regex("""(?:(\d{1,3})h)?(?:(\d{1,5})m)?(?:(\d{1,6})s?)?""")
        fun validId(s:String)=key.matches(s)
        fun seconds(s:String):Int? {
            val text=s.trim().lowercase(Locale.ROOT)
            if(text.isBlank())return null
            if(':' in text) {
                val parts=text.split(':')
                if(parts.size !in 2..3)return null
                var value=0L
                for((i,part) in parts.withIndex()) {
                    if(part.isEmpty() || part.length>5 || !part.all {it in '0'..'9'})return null
                    val n=part.toInt()
                    if(i>0 && n>=60)return null
                    value=value*60+n
                }
                return value.takeIf {it<=MAX}?.toInt()
            }
            val m=stamp.matchEntire(text)?:return null
            fun n(i:Int)=m.groupValues[i].toIntOrNull()?:0
            return (3600*n(1)+60*n(2)+n(3)).takeIf {it<=MAX}
        }
        fun parse(text:String):VideoLink? {
            for(match in url.findAll(text.take(4096))) {
                val link=runCatching {URI(match.value.trimEnd('.',',',')',']','!','?',';'))}.getOrNull() ?:continue
                if(link.rawUserInfo!=null || link.port!=-1)continue
                val path=link.rawPath.orEmpty().trim('/').split('/')
                val q=link.rawQuery.orEmpty().split('&').associate {it.substringBefore('=') to it.substringAfter('=',"")}
                val id=when(link.host?.lowercase(Locale.ROOT)) {
                    "youtu.be","www.youtu.be" -> path.singleOrNull()
                    "youtube.com","www.youtube.com","m.youtube.com","music.youtube.com" -> when {
                        path==listOf("watch") -> q["v"]
                        path.size==2 && path.first() in listOf("shorts","live","embed")-> path.last()
                        else -> null
                    }
                    else -> null
                } ?: continue
                if(validId(id)) return VideoLink(id,seconds(q["t"]?:q["start"]?:link.rawFragment.orEmpty().removePrefix("t="))?:0)
            }
            return null
        }
    }
}

internal fun videoTime(time:Int):String {
    val min=(time%3600)/60
    val sec=(time%60).toString().padStart(2,'0')
    return if(time>=3600) "${time/3600}:${min.toString().padStart(2,'0')}:$sec" else "$min:$sec"
}
