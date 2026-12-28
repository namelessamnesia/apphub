package app.nocturne.books

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import java.io.File
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.zip.ZipFile

/** No web requests, external XML entities, scripts, or archive extraction. */
object BookReader {
    private const val MB = 1024 * 1024
    private const val BAD = "Формат не поддерживается или файл повреждён."
    private const val PROTECTED = "Книга защищена. Выберите файл без DRM и пароля."
    private val label = Regex("""^(?:глава|часть|книга|том|раздел|пролог|эпилог|введение|заключение|chapter|part)(?=\s|$|[.:—-]).{0,90}$""",RegexOption.IGNORE_CASE)
    private val markdownTitle = Regex("^#{1,6}\\s+")
    private val link = Regex("""!?\[([^]]*)]\([^)]*\)""")
    private val encoding = Regex("""(?i)(?:encoding|charset)\s*=\s*["']?\s*([\w-]+)""")

    internal fun booksIn(zip:ZipFile):List<String> {
        ensure(zip.size()<=12000,TOO_BIG)
        if(zip.getEntry("META-INF/container.xml")!=null || zip.getEntry("word/document.xml")!=null ||
            zip.getEntry("content.xml")!=null)return emptyList()
        val types=setOf("txt","md","markdown","html","htm","xhtml","fb2","pdf","epub","docx","odt","fbz")
        val books=zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.filter { name ->
            name.length<=1024 && !name.startsWith('/') && name.split('/').none {
                it==".." || it=="__MACOSX" || it.startsWith("._")
            } && name.substringAfterLast('.', "").lowercase() in types
        }.sorted().toList()
        ensure(books.isNotEmpty(),"В ZIP нет поддерживаемых электронных книг.")
        ensure(books.distinct().size==books.size,"В ZIP совпадают пути книг.")
        return books
    }

    // Large illustrated FB2s store base64 images after all text bodies.
    // Stop at a trailing binary element, never at the first body or a chapter break.
    private fun fbText(src:java.io.InputStream):String {
        val out=java.io.ByteArrayOutputStream()
        val buf=ByteArray(32768)
        var tail=""
        val end=Regex("""</body>\s*<binary[\s>]""",RegexOption.IGNORE_CASE)
        while(true) {
            val n=src.read(buf)
            if(n<0)break
            val sample=tail+String(buf,0,n,Charsets.ISO_8859_1)
            val at=end.find(sample)?.let { it.range.first+7-tail.length }
            val take=at?.coerceAtLeast(0) ?: n
            ensure(out.size()+take<=16*MB,TOO_BIG)
            out.write(buf,0,take)
            if(at!=null)break
            tail=sample.takeLast(512)
        }
        return decode(out.toByteArray())
    }

    fun read(file: File, filename: String): Publication {
        ensure(file.length() in 1..(64L * MB), if (file.length() == 0L) BAD else TOO_BIG)
        val kind = filename.substringAfterLast('.', "").lowercase()
        val fallback = filename.substringBeforeLast('.').removeSuffix(".fb2").ifBlank { "Без названия" }
        fun raw(max: Int) = file.inputStream().use { decode(it.limited(max * MB)) }
        return when (kind) {
            "txt", "md", "markdown" -> plain(raw(8), fallback, kind != "txt")
            "fb2" -> fb2(file.inputStream().use { fbText(it) }, fallback)
            "html", "htm", "xhtml" -> {
                val doc = Jsoup.parse(raw(6))
                val chapters = Chapters()
                html(doc, chapters)
                chapters.book(doc.title(), doc.selectFirst("meta[name=author]")?.attr("content").orEmpty(), fallback)
            }
            "epub", "docx", "odt", "fbz", "zip" -> ZipFile(file).use { zip ->
                ensure(zip.size() <= 12000, TOO_BIG)
                val archive = Archive(zip)
                when {
                    kind == "epub" || archive.has("META-INF/container.xml") -> epub(archive, fallback)
                    kind == "docx" || archive.has("word/document.xml") -> office(archive, fallback, false)
                    kind == "odt" || archive.has("content.xml") -> office(archive, fallback, true)
                    else -> {
                        val found = zip.entries().asSequence().filter {
                            !it.isDirectory && it.name.endsWith(".fb2", true) &&
                                !it.name.startsWith("__MACOSX/") && !it.name.substringAfterLast('/').startsWith("._")
                        }.toList()
                        ensure(found.size == 1, "В ZIP должна быть одна книга FB2.")
                        fb2(zip.getInputStream(found.first()).use { fbText(it) }, fallback)
                    }
                }
            }
            else -> throw ReadProblem("Выберите FB2, FB2.ZIP, EPUB, TXT, PDF, DOCX, ODT, HTML или MD.")
        }
    }

    private fun decode(bytes: ByteArray): String {
        val prefix = String(bytes, 0, minOf(512, bytes.size), Charsets.ISO_8859_1)
        val ascii = if (prefix.trimStart().startsWith("<")) encoding.find(prefix)?.groupValues?.get(1) else null
        val windows = Charset.forName("windows-1251")
        val text = when {
            prefix.startsWith("ÿþ") || prefix.startsWith("þÿ") -> String(bytes, Charsets.UTF_16)
            prefix.startsWith("ï»¿") -> String(bytes, Charsets.UTF_8)
            ascii?.lowercase() in setOf("cp1251", "windows-1251") -> String(bytes, windows)
            ascii?.lowercase() in setOf("koi8-r", "koi8-u") -> String(bytes, Charset.forName(ascii!!))
            else -> String(bytes, Charsets.UTF_8).let { if ('\uFFFD' in it) String(bytes, windows) else it }
        }
        ensure('\u0000' !in text, BAD)
        return text.removePrefix("\uFEFF")
    }

    internal fun plain(text: String, fallback: String, md: Boolean = false, author: String = ""): Publication {
        val out = Chapters()
        var title = ""
        var code = false
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (md && (line.startsWith("~~~") || line.startsWith("\u0060\u0060\u0060"))) {
                code = !code
            } else if (!code && line.isNotEmpty()) {
                when {
                    md && markdownTitle.containsMatchIn(line) -> {
                        val s = line.replaceFirst(markdownTitle, "").trimEnd('#', ' ')
                        if (title.isEmpty() && line.startsWith("# ")) title = s
                        out.begin(s)
                    }
                    line.length <= 110 && label.matches(line) -> out.begin(line)
                    md -> out.paragraph(link.replace(line, "$1").replace("**", "").replace("__", ""))
                    else -> out.paragraph(line)
                }
            }
        }
        return out.book(title, author, fallback)
    }

    private fun xml(source: String) = Jsoup.parse(source, "", Parser.xmlParser())
    private fun Element.local() = tagName().substringAfterLast(':').lowercase()
    private fun Element.named(name: String) = getAllElements().filter { it.local() == name }
    private fun Element.firstNamed(name: String) = getAllElements().firstOrNull { it.local() == name }

    private fun fb2(source: String, fallback: String): Publication {
        // Covers can occupy most of the file. Stop before the trailing base64 payloads.
        val lastBody = source.lastIndexOf("</body>", ignoreCase = true)
        val doc = xml(if (lastBody >= 0) source.take(lastBody + 7) else source)
        val info = doc.firstNamed("title-info")
        val author = info?.children()?.filter { it.local() == "author" }?.joinToString(", ") { a ->
            listOf("first-name", "middle-name", "last-name").mapNotNull { a.firstNamed(it)?.text() }
                .joinToString(" ").ifBlank { a.firstNamed("nickname")?.text().orEmpty() }
        }.orEmpty()
        val out = Chapters(4_500_000,60000)
        doc.named("body").filter { it.attr("name").lowercase() !in setOf("notes", "comments", "footnotes") }
            .forEach { body ->
                body.select("a[type=note], a[type=notes], binary, image").remove()
                var inTitle = false
                NodeTraversor.traverse(object : NodeVisitor {
                    override fun head(node: Node, depth: Int) {
                        val e = node as? Element ?: return
                        when (e.local()) {
                            "title" -> {
                                val title = e.children().joinToString(" ") { it.text() }.ifBlank { e.text() }
                                out.begin(title)
                                inTitle = true
                            }
                            "p", "v", "subtitle", "text-author", "date" -> if (!inTitle) out.paragraph(e.text())
                        }
                    }
                    override fun tail(node: Node, depth: Int) {
                        if (node is Element && node.local() == "title") inTitle = false
                    }
                }, body)
            }
        return out.book(info?.firstNamed("book-title")?.text().orEmpty(), author, fallback)
    }

    private class Archive(val zip: ZipFile) {
        var remaining = 32 * MB
        fun has(name: String) = zip.getEntry(name) != null
        fun get(name: String, max: Int = 6): String {
            val entry = zip.getEntry(name) ?: throw ReadProblem("В архиве отсутствует часть книги.")
            val limit = minOf(remaining, max * MB)
            ensure(entry.size <= limit, TOO_BIG)
            val bytes = zip.getInputStream(entry).use { it.limited(limit) }
            remaining -= bytes.size
            return decode(bytes)
        }
    }

    private fun resolve(base: String, href: String): String {
        val path = URLDecoder.decode(href.substringBefore('#').substringBefore('?').replace("+", "%2B"), "UTF-8")
        ensure(!path.startsWith('/') && !path.contains('\\') && !path.contains("://"), BAD)
        val result = ArrayList<String>()
        for (part in "$base/$path".split('/')) when (part) {
            "", "." -> Unit
            ".." -> { ensure(result.isNotEmpty(), BAD); result.removeAt(result.lastIndex) }
            else -> result.add(part)
        }
        return result.joinToString("/")
    }

    private fun epub(z: Archive, fallback: String): Publication {
        val root = xml(z.get("META-INF/container.xml", 1)).firstNamed("rootfile") ?: throw ReadProblem(BAD)
        val path = resolve("", root.attr("full-path"))
        val opf = xml(z.get(path, 2))
        val meta = opf.firstNamed("metadata")
        val assets = opf.named("item").associateBy { it.attr("id") }
        val order = opf.named("itemref").filter { !it.attr("linear").equals("no", true) }
        ensure(order.isNotEmpty(), "В EPUB нет списка глав.")
        ensure(order.size <= 3000, TOO_BIG)
        val encrypted = if (z.has("META-INF/encryption.xml")) xml(z.get("META-INF/encryption.xml", 1))
            .named("cipherreference").map { resolve("", it.attr("URI")) }.toSet() else emptySet()
        val out = Chapters()
        order.forEach { ref ->
            val item = assets[ref.attr("idref")] ?: throw ReadProblem(BAD)
            val type = item.attr("media-type")
            if (type.startsWith("image/") || type.startsWith("audio/") ||
                "nav" in item.attr("properties").split(' ')) return@forEach
            val page = resolve(path.substringBeforeLast('/', ""), item.attr("href"))
            ensure(page !in encrypted, PROTECTED)
            out.begin("")
            html(Jsoup.parse(z.get(page)), out)
        }
        return out.book(meta?.firstNamed("title")?.text().orEmpty(),
            meta?.named("creator")?.joinToString(", ") { it.text() }.orEmpty(), fallback)
    }

    private fun html(doc: Document, out: Chapters) {
        doc.select("script, style, noscript, nav, svg, iframe, template, [hidden], [aria-hidden=true], " +
            "[role=doc-endnotes], [role=doc-noteref], [role=doc-footnote]").remove()
        doc.getAllElements().filter { it.attr("epub:type") in setOf("footnote", "endnotes", "noteref", "toc") }
            .forEach { it.remove() }
        val buffer = StringBuilder()
        fun flush() { if (buffer.isNotEmpty()) { out.paragraph(buffer.toString()); buffer.clear() } }
        val heads = setOf("h1", "h2", "h3", "h4")
        var inTitle = false
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                if (node is Element) {
                    if (node.isBlock || node.local() == "br") flush()
                    if (node.local() in heads) { inTitle = true; out.begin(node.text()) }
                } else if (node is TextNode && !inTitle) buffer.append(node.wholeText)
            }
            override fun tail(node: Node, depth: Int) {
                if (node is Element) {
                    if (node.local() in heads) inTitle = false
                    if (node.isBlock) flush()
                }
            }
        }, doc.body())
        flush()
    }

    private fun office(z: Archive, fallback: String, odt: Boolean): Publication {
        val metaPath = if (odt) "meta.xml" else "docProps/core.xml"
        val meta = if (z.has(metaPath)) xml(z.get(metaPath, 1)) else null
        val doc = xml(z.get(if (odt) "content.xml" else "word/document.xml", 10))
        val out = Chapters()
        val tags = if (odt) setOf("text:p", "text:h") else setOf("w:p")
        doc.getAllElements().filter { it.tagName() in tags }.forEach { p ->
            val s = if (odt) p.text() else p.getElementsByTag("w:t").joinToString("") { it.wholeText() }
            val style = p.getElementsByTag("w:pStyle").firstOrNull()?.attr("w:val").orEmpty()
            if (p.tagName() == "text:h" || style.startsWith("Heading", true) ||
                style.startsWith("Заголовок", true) || (s.length <= 110 && label.matches(s))) out.begin(s)
            else out.paragraph(s)
        }
        return out.book(meta?.firstNamed("title")?.text().orEmpty(),
            meta?.firstNamed("creator")?.text().orEmpty(), fallback)
    }
}
