package com.qylent.manhwatakip

import org.junit.Assert.*
import org.junit.Test

class SeriesResearchTest {
    @Test fun onlyAllowedPurposeAndUnambiguousSeriesResolve() {
        val titles = listOf("Kül Atlası", "Ay Limanı")
        assertNull(SeriesResearch.resolve("Yarın hava nasıl?", "Kül Atlası", titles))
        assertNull(SeriesResearch.resolve("Kül Atlası ve Ay Limanı final yaptı mı?", null, titles))
        assertNull(SeriesResearch.resolve("Ay Limanı final yaptı mı?", "Kül Atlası", titles))
        assertEquals(ResearchRequest("Kül Atlası", ResearchIntent.STATUS), SeriesResearch.resolve("Kül Atlası final yaptı mı?", null, titles))
        assertEquals(ResearchRequest("Ay Limanı", ResearchIntent.LATEST_CHAPTER), SeriesResearch.resolve("Son bölüm?", "Ay Limanı", titles))
    }

    @Test fun privateTextNeverEntersQuery() {
        val request = SeriesResearch.resolve("Kül Atlası son bölüm? özel not: kitaplığım gizli", null, listOf("Kül Atlası"))!!
        assertEquals("\"Kül Atlası\" latest published chapter manga manhwa", SeriesResearch.query(request))
    }
}
