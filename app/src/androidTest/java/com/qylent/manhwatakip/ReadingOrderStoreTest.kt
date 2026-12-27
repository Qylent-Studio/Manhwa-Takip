package com.qylent.manhwatakip

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ReadingOrderStoreTest {
    @Test fun schemaSixUpgradePreservesLibraryAndBridgeDecisions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "reading-order-upgrade-${UUID.randomUUID()}.db"
        try {
            val entry = LibraryStore(context, name).use { store ->
                store.recordBridgeRejection("fixture-token")
                store.save(Series(title = "Eski kayıt", categories = listOf("Korunan kategori"), notes = "Korunan not"))
            }
            android.database.sqlite.SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.execSQL("DROP TABLE reading_order"); db.version = 6
            }
            LibraryStore(context, name).use { store ->
                assertEquals(entry, store.get(entry.id))
                assertEquals(mapOf("fixture-token" to "rejected"), store.bridgeDecisions())
                assertTrue(store.categories().contains("Korunan kategori"))
                assertTrue(store.readingOrder().isEmpty())
                store.replaceReadingOrder(emptyList(), listOf(entry.id))
                assertEquals(listOf(entry.id), store.readingOrder())
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun queuePersistsRejectsWholeInvalidUpdatesAndDeletionPrunesWithoutChangingSeries() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "reading-order-${UUID.randomUUID()}.db"
        try {
            lateinit var first: Series
            lateinit var second: Series
            LibraryStore(context, name).use { store ->
                first = store.save(Series(title = "Bir", notes = "Korunur", status = ReadingStatus.READING))
                second = store.save(Series(title = "İki"))
                assertEquals(emptyList<String>(), store.readingOrder())
                store.replaceReadingOrder(emptyList(), listOf(first.id, second.id))
                assertThrows(IllegalArgumentException::class.java) { store.replaceReadingOrder(emptyList(), listOf(second.id)) }
                assertThrows(IllegalArgumentException::class.java) { store.replaceReadingOrder(listOf(first.id, second.id), listOf(first.id, UUID.randomUUID().toString())) }
                assertThrows(IllegalArgumentException::class.java) { store.replaceReadingOrder(listOf(first.id, second.id), listOf(first.id, first.id)) }
                assertEquals(listOf(first.id, second.id), store.readingOrder())
                store.replaceReadingOrder(listOf(first.id, second.id), listOf(second.id, first.id))
                assertEquals(first, store.get(first.id)); assertEquals(second, store.get(second.id)); assertTrue(store.history().isEmpty())
            }
            LibraryStore(context, name).use { store ->
                assertEquals(listOf(second.id, first.id), store.readingOrder())
                store.replaceReadingOrder(listOf(second.id, first.id), listOf(first.id))
                assertEquals(second, store.get(second.id))
                store.delete(first)
                assertTrue(store.readingOrder().isEmpty())
                assertThrows(IllegalArgumentException::class.java) { store.replaceReadingOrder(emptyList(), listOf(first.id)) }
                assertEquals(second, store.get(second.id))
            }
        } finally { context.deleteDatabase(name) }
    }
}
