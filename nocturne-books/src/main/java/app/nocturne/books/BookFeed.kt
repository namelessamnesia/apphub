package app.nocturne.books

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

internal object BookFeed {
    data class Item(val title:String,val author:String,val formats:Map<String,String>)
    private val path=Regex("""/b/[0-9]+/(fb2|epub|txt)/opds""")
    fun parse(body:String):List<Item> {
        val feed=Jsoup.parse(body,"",Parser.xmlParser()).selectFirst("feed")
            ?: throw ReadProblem("Каталог недоступен. Повторите поиск позже.")
        return feed.select("entry").mapNotNull { e ->
            val formats=linkedMapOf<String,String>()
            for(link in e.select("link")) {
                if(!link.attr("rel").endsWith("/acquisition/open-access"))continue
                val href=link.attr("href").removePrefix("https://flibusta.is")
                val match=path.matchEntire(href) ?: continue
                formats[match.groupValues[1]]="https://flibusta.is"+href
            }
            val title=e.selectFirst("title")?.text().orEmpty()
            if(formats.isEmpty() || title.isBlank())null
            else Item(title,e.select("author > name").joinToString(", "){it.text()},formats)
        }.take(100)
    }
    suspend fun search(query:String)=withContext(Dispatchers.IO) {
        val term=URLEncoder.encode(query.trim(),"UTF-8").replace("+","%20")
        val url=BookDownload.url("https://flibusta.is/opds/search?searchType=books&searchTerm=$term")
        val c=url.openConnection() as HttpsURLConnection
        val stop=launch(Dispatchers.IO,start=CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { runCatching { c.disconnect() } }
        }
        try {
            c.instanceFollowRedirects=false
            c.connectTimeout=30000
            c.readTimeout=120000
            ensure(c.responseCode==200,"Каталог ответил HTTP "+c.responseCode+". Можно открыть поиск на сайте.")
            parse(c.inputStream.use { it.limited(4 shl 20) }.toString(Charsets.UTF_8))
        } finally { stop.cancel() }
    }
}
