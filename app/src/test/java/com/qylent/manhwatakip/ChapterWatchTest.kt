package com.qylent.manhwatakip

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class ChapterWatchTest {
    private fun series(chapter: String = "", status: ReadingStatus = ReadingStatus.ONGOING) = Series(title = "Kule", url = "https://a.com/manga/kule", lastChapter = chapter, status = status)
    private fun site(latest: String, completed: Boolean? = false, notified: String = latest) = SiteState("https://a.com/manga/kule", latest, completed, notified)

    @Test fun readsOnlyTheSeriesOwnChapters() {
        val html = """<script>var x='<a href="/manga/kule/bolum/chapter-999">'</script>
            <p>Durum</p><p>Devam Ediyor</p> <a href="/manga/kule/bolum/chapter-12">12</a> <a href='https://www.a.com/manga/kule/bolum/chapter-12-5/'>12.5</a>
            <a href="/manga/baska/bolum/chapter-300">öneri</a> <a href="https://b.com/manga/kule/bolum/chapter-400">reklam</a>"""
        assertEquals(ChapterPage.Info("12.5", false, null), ChapterPage.parse(html, "https://a.com/manga/kule"))
        assertEquals(ChapterPage.Info("24", true, null), ChapterPage.parse("Webtoon · Tamamlandı <a href=\"/webtoon/kule/1\"></a><a href=\"/webtoon/kule/24\"></a><a href=\"/webtoon/kule?p=99\"></a>", "https://t.com/webtoon/kule"))
        assertEquals(ChapterPage.Info(null, null), ChapterPage.parse("<p>Final haberleri, Güncel duyurular</p>", "https://t.com/webtoon/kule"))
        assertEquals(ChapterPage.Info(null, null), ChapterPage.parse("<a href=\"/bolum-5\"></a>", "https://t.com/"))
    }
    @Test fun countsChapters() {
        fun total(links: IntRange, text: String) = ChapterPage.parse(links.joinToString("") { "<a href='/manga/kule/bolum/chapter-$it'></a>" } + "<p>$text</p>", "https://a.com/manga/kule").total
        assertEquals("chapter 0 counts too", 103, total(0..102, "Puan 103 Bölüm 158 Takipçi"))
        assertEquals("the page lists only the newest ones", 146, total(130..146, "9 Puan 146 Bölüm 327 Takipçi"))
        assertEquals(24, total(1..24, "Çeviren A · 19 bölüm B · 6 bölüm"))
        assertNull(total(130..146, "Son Bölümler"))
    }
    @Test fun findsTheSeriesPageOfAChapterLink() {
        assertEquals("https://a.com/manga/kule", ChapterPage.seriesUrl("https://a.com/manga/kule/bolum/chapter-7"))
        assertEquals("https://t.com/webtoon/kule", ChapterPage.seriesUrl("https://t.com/webtoon/kule/7"))
        assertEquals("https://t.com/webtoon/kule", ChapterPage.seriesUrl("https://t.com/webtoon/kule"))
        assertEquals("https://t.com/webtoon/123", ChapterPage.seriesUrl("https://t.com/webtoon/123"))
    }
    @Test fun announcesEachChapterOnce() {
        assertNull("first look only sets the start", ChapterWatch.news(series(), null, site("40")))
        assertEquals("Bölüm 12 yayımlandı · okumadığın 2 bölüm var", ChapterWatch.news(series("10"), null, site("12")))
        assertNull("already announced", ChapterWatch.news(series("10"), site("12"), site("12")))
        assertEquals("Bölüm 13 yayımlandı", ChapterWatch.news(series(), site("12"), site("13")))
        assertNull("a site that lost chapters is no news", ChapterWatch.news(series("10"), site("12"), site("9")))
        assertEquals("Seri tamamlandı", ChapterWatch.news(series("12"), site("12"), site("12", completed = true)))
        assertNull(ChapterWatch.news(series("12"), site("12", completed = null), site("12", completed = true)))
    }
    @Test fun stateSurvivesStorageAndBadDataIsIgnored() {
        val state = site("12.5", completed = null).copy(checkedAt = 5, error = "x", total = 14)
        assertEquals(state, SiteState.decode(state.encode().toString())); assertNull(SiteState.decode("{}"))
        assertEquals(0, ChapterWatch.unread(series("12"), null)); assertEquals(1, ChapterWatch.unread(series("12"), state))
    }
    @Test fun nextCheckIsTodayOrTomorrow() {
        val now = ZonedDateTime.parse("2026-12-27T18:30:00+03:00")
        assertEquals(30, ChapterWatch.delay(now, 19 * 60).toMinutes()); assertEquals(24 * 60 - 30L, ChapterWatch.delay(now, 18 * 60).toMinutes())
        assertEquals(24 * 60L, ChapterWatch.delay(now, 18 * 60 + 30).toMinutes())
    }
    @Test fun waitingSeriesReachTheShelfOnlyWithSomethingToRead() {
        val waiting = series("10"); val reading = series("3", ReadingStatus.READING)
        assertEquals(reading, HomeShelf.from(listOf(waiting, reading), mapOf(waiting.id to 9L), emptyList()).current)
        assertEquals(waiting, HomeShelf.from(listOf(waiting, reading), mapOf(waiting.id to 9L), emptyList(), setOf(waiting.id)).current)
    }
}
