package app.nocturne.books

import java.io.File
import java.net.*
import kotlinx.coroutines.*

internal object BookDownload {
    private const val limit=64L shl 20
    private val formats=setOf("txt","md","markdown","pdf","epub","docx","odt","fb2","zip","fbz")
    fun search(site:String,query:String):String {
        val term=URLEncoder.encode(query.trim(),"UTF-8").replace("+","%20")
        return when(site) {
            "flibusta.is" -> "https://flibusta.is/booksearch?ask=$term"
            "z-library.sk" -> "https://z-library.sk/s/$term"
            else -> throw ReadProblem("Неизвестный каталог")
        }
    }
    fun url(value:String):URL {
        val u=URI(value.trim())
        ensure(u.scheme.equals("https",true) && !u.host.isNullOrEmpty() && u.rawUserInfo==null &&
            u.port in listOf(-1,443) && u.host.contains('.') && !u.host.endsWith(".local",true) &&
            !u.host.endsWith(".localhost",true),"Нужна публичная HTTPS-ссылка на книгу.")
        return u.toURL()
    }
    fun extension(path:String,disposition:String,mime:String,header:ByteArray):String {
        val type=mime.substringBefore(';').trim().lowercase()
        val start=String(header,Charsets.ISO_8859_1).trimStart().lowercase()
        ensure(type !in setOf("text/html","application/xhtml+xml","application/json") &&
            !start.contains("<html") && !start.contains("<!doctype html"),
            "Пришла веб-страница. Откройте каталог и выберите скачивание файла.")
        val name=Regex("""(?i)filename\*?\s*=\s*"?([^";]+)""").find(disposition)?.groupValues?.get(1)
        val ext=(name ?: path.substringAfterLast('/')).trim().substringAfterLast('.',"").lowercase()
        if(start.startsWith("%pdf-"))return "pdf"
        if(start.startsWith("pk\u0003\u0004"))return when {
            ext in setOf("docx","odt","epub","fbz") -> ext
            type=="application/epub+zip" || start.contains("application/epub+zip") -> "epub"
            else -> "zip"
        }
        if("<fictionbook" in start)return "fb2"
        if(ext in formats && ext !in setOf("zip","epub","pdf","docx","odt","fbz"))return ext
        if(type=="text/plain")return "txt"
        throw ReadProblem("Не удалось определить формат книги. Выберите FB2, EPUB, ZIP, PDF или TXT.")
    }
    suspend fun fetch(dir:File,link:String,agent:String?,cookie:String?,progress:(Long,Long)->Unit={_,_->}):File=withContext(Dispatchers.IO) {
        val origin=url(link)
        var target=origin
        repeat(6) {
            ensure(InetAddress.getAllByName(target.host).all { !it.isAnyLocalAddress && !it.isLoopbackAddress &&
                !it.isSiteLocalAddress && !it.isLinkLocalAddress && !it.isMulticastAddress &&
                !(it is Inet6Address && (it.address[0].toInt() and 254)==252) },"Нужна публичная ссылка.")
            val c=target.openConnection() as javax.net.ssl.HttpsURLConnection
            val stop=launch(Dispatchers.IO,start=CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { runCatching { c.disconnect() } }
            }
            try {
                c.instanceFollowRedirects=false
                c.useCaches=false
                c.connectTimeout=30000
                c.readTimeout=150000
                c.setRequestProperty("Accept-Encoding","identity")
                if(agent!=null)c.setRequestProperty("User-Agent",agent)
                if(cookie!=null && it==0)c.setRequestProperty("Cookie",cookie)
                val status=c.responseCode
                if(status in listOf(301,302,303,307,308)) {
                    val location=c.getHeaderField("Location") ?: throw ReadProblem("Ссылка устарела.")
                    target=url(URL(target,location).toExternalForm())
                    return@repeat
                }
                ensure(status==200,"Сайт ответил HTTP $status. Проверьте доступ или откройте каталог.")
                progress(0L,c.contentLengthLong)
                ensure(c.contentLengthLong<=limit,TOO_BIG)
                c.inputStream.buffered().use { input ->
                    input.mark(4096)
                    val head=ByteArray(4096)
                    var size=0
                    while(size<head.size) {
                        val n=input.read(head,size,head.size-size)
                        if(n<0)break
                        size+=n
                    }
                    ensure(size>0,"Файл пуст.")
                    input.reset()
                    val ext=extension(target.path,c.getHeaderField("Content-Disposition").orEmpty(),c.contentType.orEmpty(),head.copyOf(size))
                    val hint=Regex("""(?i)filename\*?\s*=\s*"?([^";]+)""")
                        .find(c.getHeaderField("Content-Disposition").orEmpty())?.groupValues?.get(1)
                        ?: target.path.substringAfterLast('/')
                    val title=runCatching { URLDecoder.decode(hint.substringAfter("''"),"UTF-8") }
                        .getOrDefault("").substringBeforeLast('.').filter { it.isLetterOrDigit() || it in " -_" }
                        .trim().take(54).ifEmpty { "Книга" }
                    val file=File(dir,"$title.$ext")
                    ensure(file.createNewFile(),"Не удалось сохранить файл.")
                    try {
                        var total=0L
                        file.outputStream().buffered().use { out ->
                            val buf=ByteArray(32768)
                            while(true) {
                                currentCoroutineContext().ensureActive()
                                val n=input.read(buf)
                                if(n<0)break
                                total+=n
                                ensure(total<=limit,TOO_BIG)
                                out.write(buf,0,n)
                                if(total/131072!=(total-n)/131072L || total==n.toLong() || total==c.contentLengthLong)progress(total,c.contentLengthLong)
                            }
                        }
                        ensure(c.contentLengthLong<0 || total==c.contentLengthLong,"Загрузка прервалась.")
                        return@withContext file
                    } catch(e:Throwable) {file.delete();throw e}
                }
            } finally {stop.cancel()}
        }
        throw ReadProblem("Слишком много перенаправлений.")
    }
}
