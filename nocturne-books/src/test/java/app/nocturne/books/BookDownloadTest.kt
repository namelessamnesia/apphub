package app.nocturne.books

import org.junit.Test
import org.junit.Assert.*

class BookDownloadTest {
    @Test fun siteSearch() {
        assertEquals("https://flibusta.is/booksearch?ask=A%20%26%20B",BookDownload.search("flibusta.is","A & B"))
        assertEquals("https://z-library.sk/s/A%2FB",BookDownload.search("z-library.sk","A/B"))
        for(link in listOf("file:///book.fb2","http://example.org","https://example.org@other.org/","https://localhost/")) {
            assertTrue(runCatching { BookDownload.url(link) }.isFailure)
        }
    }
    @Test fun detectBooks() {
        fun checkType(s:String)=BookDownload.extension("/get/123","","application/octet-stream",s.toByteArray())
        assertEquals("zip",checkType("PK\u0003\u0004"))
        assertEquals("epub",checkType("PK\u0003\u0004mimetypeapplication/epub+zip"))
        assertEquals("fb2",checkType("<?xml version='1.0'?><FictionBook>"))
        assertEquals("pdf",checkType("%PDF-1.4"))
        assertTrue(runCatching { checkType("<html>Login") }.isFailure)
        assertTrue(runCatching { checkType("EXE") }.isFailure)
    }
}
