package com.qylent.manhwatakip

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ReadingOrderTest {
    private val first = Series(title = "Bir", notes = "Gizli not")
    private val second = Series(title = "İki")
    private val library = listOf(first, second)
    private fun file(ids: List<String>) = JSONObject().put("format", "manhwa-reading-order").put("version", 1)
        .put("seriesIds", JSONArray(ids))

    @Test fun separateExportRoundTripsOrderAndContainsOnlyIdsAndTitles() {
        val text = ReadingOrder.encode(listOf(second.id, first.id), library)
        assertEquals(listOf(second.id, first.id), ReadingOrder.decode(text))
        val root = JSONObject(text)
        assertEquals(setOf("format", "version", "seriesIds", "entries"), root.keys().asSequence().toSet())
        assertEquals(second.title, root.getJSONArray("entries").getJSONObject(0).getString("title"))
        assertFalse(text.contains("Gizli not"))
    }

    @Test fun emptyQueueIsValidAndOptionalMetadataIsNotAnIdentitySource() {
        assertEquals(emptyList<String>(), ReadingOrder.decode(file(emptyList()).toString()))
        val json = file(listOf(first.id)).put("entries", JSONArray().put(JSONObject().put("id", first.id).put("title", "Eski ad")))
        assertEquals(listOf(first.id), ReadingOrder.decode(json.toString()))
    }

    @Test fun malformedDuplicateUnknownDeletedAndStaleQueuesAreRejected() {
        for (json in listOf(file(listOf(first.id, first.id)), file(listOf("bad-id")),
            file(listOf(first.id)).put("version", 2), file(listOf(first.id)).put("version", "1"),
            file(listOf(first.id)).put("format", "manhwa-library"), file(listOf(first.id)).put("notes", "no"))) {
            assertThrows(IllegalArgumentException::class.java) { ReadingOrder.decode(json.toString()) }
        }
        assertThrows(IllegalArgumentException::class.java) { ReadingOrder.validate(listOf(first.id), emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { ReadingOrder.checkExpected(listOf(first.id), emptyList()) }
        ReadingOrder.checkExpected(listOf(first.id, second.id), listOf(first.id, second.id))
        assertThrows(IllegalArgumentException::class.java) { ReadingOrder.checkExpected(listOf(first.id, second.id), listOf(second.id, first.id)) }
    }

    @Test fun desktopPayloadAcceptsOnlyTwoIdArrays() {
        val payload = JSONObject().put("expectedSeriesIds", JSONArray()).put("seriesIds", JSONArray(listOf(first.id)))
        val change = ReadingOrder.desktop(payload)
        assertEquals(emptyList<String>(), change.first)
        assertEquals(listOf(first.id), change.second)
        assertThrows(IllegalArgumentException::class.java) { ReadingOrder.desktop(payload.put("status", "READING")) }
    }
}
