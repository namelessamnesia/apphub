package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test

class OnlineSourcesTest {
    @Test fun yandexShareKeepsOnlyThePublicPage() {
        val a = YandexLink.parse("Слушаю на Яндекс Книгах «https://books.yandex.ru/audio/polka-1-2-Hql1b1gd/?utm_source=share#part=1»")!!
        assertEquals("https://books.yandex.ru/audio/polka-1-2-Hql1b1gd", a.url)
        assertEquals("Аудиокнига", a.kind)
        assertEquals(a.key, YandexLink.parse("https://books.yandex.ru/audio/Hql1b1gd")!!.key)
        assertNotEquals(a.key, YandexLink.parse("https://books.yandex.ru/books/Hql1b1gd")!!.key)
        assertNotEquals(a.key, YandexLink.parse("https://books.yandex.ru/audio/hql1b1gd")!!.key)
    }
    @Test fun linksAndCatalogueAreRegional() {
        assertEquals("Полка",YandexLink.parse("https://books.yandex.ru/bookshelves/kF7W0TOh")!!.kind)
        assertEquals("Книга",YandexLink.parse("https://BOOKS.YANDEX.RU/books/sibir-YNFZkdp8.")!!.kind)
        assertEquals("books.yandex.kz",YandexLink.parse("https://books.yandex.kz/audio/Hql1b1gd")!!.host)
        assertEquals("https://books.yandex.kz/audiobooks",YandexLink.catalogue(YandexLink.KZ))
        assertEquals("https://books.yandex.ru/",YandexLink.home("others.test"))
    }
    @Test fun noSignInOrRedirects() {
        listOf("http://books.yandex.ru/audio/Hql1b1gd","https://others.test/?url=https://books.yandex.ru/audio/Hql1b1gd",
            "https://youtu.be/jNQXAC9IVRw","https://books.yandex.ru.evil.test/books/Hql1b1gd",
            "https://u@books.yandex.kz/audio/Hql1b1gd","https://books.yandex.ru@others.test/books/Hql1b1gd",
            "https://books.yandex.ru:443/books/Hql1b1gd","https://books.yandex.ru/audio/%2Fabcde",
            "https://books.yandex.ru/audio/Hql1b1gd/other-episodes","https://books.yandex.ru/audio/../login",
            "https://books.yandex.ru/oauth/return?code=abcdef","https://passport.yandex.ru/auth",
            "https://books.yandex.ru/redirect?next=https://others.test/").forEach {
            assertNull(it, YandexLink.parse(it))
        }
    }
}
