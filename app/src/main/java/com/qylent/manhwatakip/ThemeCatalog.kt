package com.qylent.manhwatakip

import kotlin.math.pow

internal data class ThemePreset(val id: String, val name: String, val dark: Boolean, val custom: Boolean, val radius: Float, val colors: String)
internal data class ThemeTokens(val dark: Boolean, val paper: Int, val panel: Int, val ink: Int, val muted: Int,
    val rule: Int, val accent: Int, val actionInk: Int, val onAccent: Int, val userBubble: Int, val radius: Float,
    /** Colours of the light behind a glass theme; empty for flat themes. */
    val glow: List<Int> = emptyList()) {
    val glass get() = glow.isNotEmpty()
}

internal data class AppearanceSelection(val themeId: String = ThemeCatalog.CLASSIC, val accents: Map<String, Int> = emptyMap(), val darkVariant: Boolean = false) {
    fun encode() = org.json.JSONObject().put("themeId", themeId).put("accents", org.json.JSONObject(accents)).put("darkVariant", darkVariant)

    companion object {
        fun from(value: String?): AppearanceSelection {
            val data = value?.let { runCatching { org.json.JSONObject(it) }.getOrNull() } ?: return AppearanceSelection()
            val id = data.optString("themeId")
            val colors = data.optJSONObject("accents")
            val validColors = ThemeCatalog.presets.filter { it.custom }.mapNotNull { preset ->
                (colors?.opt(preset.id) as? Int)?.let { preset.id to (it or 0xff000000.toInt()) }
            }.toMap()
            return AppearanceSelection(ThemeCatalog.preset(id)?.id ?: ThemeCatalog.CLASSIC, validColors, data.opt("darkVariant") == true)
        }
    }
}

internal object ThemeCatalog {
    const val CLASSIC = "classic"
    val presets = listOf(
        ThemePreset("midnight_ink", "Midnight Ink", true, true, 18f, "14131a 211e2a f5effb bfb4cb 51475d c5a2ff 30263e"),
        ThemePreset("seoul_neon", "Seoul Neon", true, true, 22f, "071321 122740 eaf7ff abc9e2 376287 65daff 193553"),
        ThemePreset("windows_fluent", "Windows 11 Fluent", false, true, 18f, "e9eff7 f6f9ff 17263a 435773 a3b2c5 1454a3 dce7f7"),
        ThemePreset("macos_graphite", "Apple macOS Graphite", false, true, 10f, "ebebed f9f9fa 232428 52545d b2b4bb 454752 e2e2e8"),
        ThemePreset("liquid_glass", "Apple Liquid Glass", false, true, 32f, "e9ecfa ffffff 1f1b33 443d5e 9d94b3 5a36a0 dcd6f0"),
        ThemePreset("amoled_black", "AMOLED Black", true, false, 14f, "000000 111111 ffffff c6c6c6 555555 efefef 242424"),
        ThemePreset("steam_library", "Steam Library", true, false, 9f, "17232e 22374a f1f7ff bacfdf 516c83 92d6f4 30475c"),
        ThemePreset("webtoon_pop", "Webtoon Pop", false, true, 26f, "fff2e8 fffaf3 302123 67454a cb9d9d a92353 f9dbe7")
    )
    private val classicDark = ThemePreset(CLASSIC, "Classic", true, false, 20f, "0d1216 192128 edf3f8 a9b9c6 34424d 4cc7df 253541")
    private val classicLight = ThemePreset(CLASSIC, "Classic", false, false, 20f, "edf2f8 dee6f1 162438 4c6077 b7c5d6 0563c1 cadbed")
    private val darkColors = mapOf(
        "windows_fluent" to "141b26 202d40 e8f2ff b5c7df 526781 86bbff 283e5d",
        "macos_graphite" to "1c1c1e 29292d f5f5f7 c3c3cb 61616b c0c2ce 3a3a40",
        "liquid_glass" to "0c0b16 2a2740 f7f3ff d2c8e8 695781 cdb4ff 3a3358",
        "webtoon_pop" to "28191e 38242c fff2eb e8c0d0 814858 ff99bd 532d3f"
    )
    private val glowLight = listOf(0xffa9ccff, 0xffffc2de, 0xffb5eedd, 0xffd3bfff).map { it.toInt() }
    private val glowDark = listOf(0xff23408f, 0xff6a2460, 0xff0c4f50, 0xff46309a).map { it.toInt() }
    fun preset(id: String) = presets.firstOrNull { it.id == id }
    fun supportsDarkVariant(id: String) = id in darkColors
    fun resolve(id: String, classicDark: Boolean, accentOverride: Int?, darkVariant: Boolean = false): ThemeTokens {
        val base = preset(id) ?: if (classicDark) this.classicDark else classicLight
        val p = darkColors[id]?.takeIf { darkVariant }?.let { base.copy(dark = true, colors = it) } ?: base
        val c = p.colors.split(' ').map { it.toInt(16) or 0xff000000.toInt() }
        val accent = accentOverride?.takeIf { p.custom }?.or(0xff000000.toInt()) ?: c[5]
        val onAccent = if (contrast(accent, 0xff000000.toInt()) >= 4.5) 0xff000000.toInt() else 0xffffffff.toInt()
        val glow = if (id != "liquid_glass") emptyList() else if (p.dark) glowDark else glowLight
        // Glass has no fixed colour of its own, so the text has to work on every light it can sit on.
        val backs = listOf(c[1]) + glow + glow.map { mix(c[1], it, Glass.PANE) }
        val actionInk = listOf(accent, c[5]).firstOrNull { ink -> backs.all { contrast(ink, it) >= 4.5 } } ?: c[2]
        return ThemeTokens(p.dark, c[0], c[1], c[2], c[3], c[4], accent, actionInk, onAccent, c[6], p.radius, glow)
    }
    fun withAlpha(color: Int, share: Float) = (color and 0xffffff) or ((share * 255).toInt() shl 24)
    fun mix(top: Int, below: Int, share: Float): Int = listOf(16, 8, 0).fold(0xff000000.toInt()) { result, shift ->
        result or (((top ushr shift and 255) * share + (below ushr shift and 255) * (1 - share)).toInt() shl shift)
    }

    fun contrast(first: Int, second: Int): Double {
        fun luminance(rgb: Int): Double {
            fun channel(shift: Int): Double {
                val s = (rgb ushr shift and 255) / 255.0
                return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        }
        val a = luminance(first)
        val b = luminance(second)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }
}
