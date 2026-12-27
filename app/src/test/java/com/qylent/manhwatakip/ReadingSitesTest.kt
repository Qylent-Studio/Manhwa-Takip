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
        val merged = ReadingSites.merge(saved, ReadingSites.fromSeries(listOf(Series(title = "A", url = "https://okutoon.com/a", status = ReadingStatus.READING),
            Series(title = "B", url = "https://trmanga.com/b", status = ReadingStatus.COMPLETED), Series(title = "C", url = "https://trmanga.com/c", status = ReadingStatus.DROPPED), Series(title = "D"))))
        assertEquals(listOf(ReadingSite("okutoon.com", false), ReadingSite("trmanga.com")), merged)
        assertEquals(merged, ReadingSites.decode(ReadingSites.encode(merged)))
    }
    @Test fun sitesGrowWithStartedSeriesAndTheMostReadComesFirst() {
        fun entry(url: String, status: ReadingStatus) = Series(title = url, url = "https://$url", status = status)
        val entries = listOf(entry("a.com/1", ReadingStatus.READING), entry("b.com/1", ReadingStatus.COMPLETED), entry("b.com/2", ReadingStatus.READING),
            entry("b.com/3", ReadingStatus.COMPLETED), entry("b.com/4", ReadingStatus.PLANNED), entry("planned.com/1", ReadingStatus.PLANNED))
        val sites = ReadingSites.mostRead(ReadingSites.merge(listOf(ReadingSite("manual.com")), ReadingSites.fromSeries(entries)), entries)
        assertEquals(listOf("b.com", "a.com", "manual.com"), sites.map { it.host })
        assertEquals("3 seri: 1 okunuyor, 2 tamamlandı", ReadingSites.usage(ReadingSites.counts(entries).getValue("b.com")))
    }
    @Test fun siteLogoPrefersLargeTouchIconsAndSkipsUnusableOnes() {
        val html = """<link rel="stylesheet" href="/a.css"><link rel="icon" href="/x.svg" type="image/svg+xml"><LINK REL='shortcut icon' HREF='/small.png' sizes='16x16'>
            <link rel="icon" sizes="192x192" href="https://cdn.example.org/big.png?v=1&amp;b=2"><link rel="apple-touch-icon" href="touch.png"><link rel="icon" href="data:image/png;base64,AA"><link rel="icon" href="http://example.org/plain.png">"""
        assertEquals(listOf("https://example.org/tr/touch.png", "https://cdn.example.org/big.png?v=1&b=2", "https://example.org/small.png"), SiteIcons.links(html, "https://example.org/tr/"))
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
