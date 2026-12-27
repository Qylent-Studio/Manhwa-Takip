package com.qylent.manhwatakip

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLocaleTest {
    @Test fun systemUsesFirstSupportedOrTurkish() {
        assertEquals("en", AppLocale.resolve("system", listOf("de-DE", "en-GB", "tr-TR")))
        assertEquals("tr", AppLocale.resolve("system", listOf("de-DE")))
    }

    @Test fun explicitSelectionWins() {
        assertEquals("tr", AppLocale.resolve("tr", listOf("en-US")))
        assertEquals("en", AppLocale.resolve("en", listOf("tr-TR")))
    }
}
