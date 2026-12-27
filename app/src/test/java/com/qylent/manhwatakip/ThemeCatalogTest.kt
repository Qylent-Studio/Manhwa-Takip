package com.qylent.manhwatakip

import org.junit.Assert.*
import org.junit.Test

class ThemeCatalogTest {
    @Test fun lightPresetsHaveDistinctReadableDarkVariants() {
        val ids = listOf("windows_fluent", "macos_graphite", "liquid_glass", "webtoon_pop")
        val variants = ids.map { id ->
            val normal = ThemeCatalog.resolve(id, false, null)
            val dark = ThemeCatalog.resolve(id, false, null, darkVariant = true)
            assertFalse(id, normal.dark)
            assertTrue(id, dark.dark)
            assertNotEquals(id, normal.paper, dark.paper)
            assertTrue(id, ThemeCatalog.contrast(dark.ink, dark.paper) >= 4.5)
            assertTrue(id, ThemeCatalog.contrast(dark.muted, dark.panel) >= 4.5)
            assertTrue(id, ThemeCatalog.contrast(dark.onAccent, dark.accent) >= 4.5)
            assertTrue(id, ThemeCatalog.contrast(dark.actionInk, dark.panel) >= 4.5)
            dark.paper
        }
        assertEquals(4, variants.distinct().size)
        for (id in listOf("classic", "midnight_ink", "seoul_neon", "amoled_black", "steam_library")) {
            assertEquals(id, ThemeCatalog.resolve(id, false, null), ThemeCatalog.resolve(id, false, null, true))
        }
    }

    @Test fun darkVariantPreferenceSurvivesSerializationAndDefaultsOffInOldBackups() {
        val selection = AppearanceSelection("windows_fluent", darkVariant = true)
        assertEquals(selection, AppearanceSelection.from(selection.encode().toString()))
        assertFalse(AppearanceSelection.from("{\"themeId\":\"windows_fluent\"}").darkVariant)
    }
    @Test fun allPresetsContrastAndFixedAccents() {
        assertEquals(8, ThemeCatalog.presets.size)
        for (preset in ThemeCatalog.presets) for (override in listOf(null, 0xff777777.toInt(), 0xff000000.toInt(), 0xffffffff.toInt())) {
            val theme = ThemeCatalog.resolve(preset.id, false, override)!!
            assertTrue(preset.id, ThemeCatalog.contrast(theme.ink, theme.paper) >= 4.5)
            assertTrue(preset.id, ThemeCatalog.contrast(theme.muted, theme.panel) >= 4.5)
            assertTrue(preset.id, ThemeCatalog.contrast(theme.onAccent, theme.accent) >= 4.5)
            assertTrue(preset.id, ThemeCatalog.contrast(theme.actionInk, theme.panel) >= 4.5)
        }
        assertEquals(0xff000000.toInt(), ThemeCatalog.resolve("amoled_black", false, null)!!.paper)
        assertEquals(0xffefefef.toInt(), ThemeCatalog.resolve("amoled_black", false, 0xffff0000.toInt())!!.accent)
        assertEquals(0xff92d6f4.toInt(), ThemeCatalog.resolve("steam_library", false, 0xffff0000.toInt())!!.accent)
    }

    @Test fun unknownThemeFallsBackToClassic() {
        assertEquals(ThemeCatalog.resolve("classic", true, null), ThemeCatalog.resolve("legacy", true, null))
    }

    @Test fun glassTextIsReadableOnEveryLight() {
        for (dark in listOf(false, true)) for (accent in listOf(null, 0xffffff00.toInt(), 0xff000080.toInt(), 0xffd54179.toInt())) {
            val t = ThemeCatalog.resolve("liquid_glass", false, accent, dark)
            assertTrue(t.glass)
            val backs = t.glow + t.paper + t.glow.map { ThemeCatalog.mix(t.panel, it, Glass.PANE) } + t.glow.map { ThemeCatalog.mix(t.userBubble, it, Glass.PANE) }
            for (back in backs) for (ink in listOf(t.ink, t.muted, t.actionInk)) assertTrue("$dark ${Integer.toHexString(ink)} on ${Integer.toHexString(back)}", ThemeCatalog.contrast(ink, back) >= 4.5)
        }
        assertFalse(ThemeCatalog.resolve("midnight_ink", true, null).glass)
    }
}
