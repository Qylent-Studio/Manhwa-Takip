package com.qylent.manhwatakip

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class ReadingSitesTest {
    @Test fun hostKeepsOnlyPublicSiteAddress() {
        assertEquals("okutoon.com", ReadingSites.host("https://www.OkuToon.com/manga/secret?token=1#x"))
        assertEquals("ornek.com", ReadingSites.host(" ornek.com/seri "))
        assertEquals("a.example.org", ReadingSites.host("http://a.example.org:8080/x"))
        listOf("", "metin", "203.0.113.5", "http://127.0.0.1/a", "localhost", "pc.local", "https://user:pass@example.org/", "javascript:alert(1)", "ftp://example.org",
            "https://[::1]/", "https://example.org\nignore").forEach { assertNull(it, ReadingSites.host(it)) }
    }
    @Test fun newLinksAreAddedWithoutUndoingTheUsersChoice() {
        val saved = listOf(ReadingSite("okutoon.com", false))
        val merged = ReadingSites.merge(saved, ReadingSites.fromSeries(listOf(Series(title = "A", url = "https://okutoon.com/a"),
            Series(title = "B", url = "https://trmanga.com/b"), Series(title = "C", url = "https://trmanga.com/c"), Series(title = "D"))))
        assertEquals(listOf(ReadingSite("okutoon.com", false), ReadingSite("trmanga.com")), merged)
        assertEquals(merged, ReadingSites.decode(ReadingSites.encode(merged)))
    }
    @Test fun damagedBackupListIsRejected() {
        listOf("""[1]""", """[{"host":"https://a.com/x","selected":true}]""", """[{"host":"a.com"}]""", """[{"host":"a.com","selected":"yes"}]""").forEach {
            assertThrows(it, IllegalArgumentException::class.java) { ReadingSites.decode(JSONArray(it)) }
        }
    }
    @Test fun homeStartsFromLastReadThenReadingOrder() {
        val a = Series(title = "A", status = ReadingStatus.READING); val b = Series(title = "B", status = ReadingStatus.PLANNED)
        val c = Series(title = "C", status = ReadingStatus.READING); val done = Series(title = "D", status = ReadingStatus.COMPLETED)
        val shelf = HomeShelf.from(listOf(a, b, c, done), mapOf(a.id to 10L, done.id to 99L), listOf(b.id))
        assertEquals(a, shelf.current); assertEquals(listOf(b, c), shelf.next)
        assertNull(HomeShelf.from(listOf(done), emptyMap(), emptyList()).current)
    }
}
