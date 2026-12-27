package com.qylent.manhwatakip

import java.util.Locale

internal object AppLocale {
    val selections = listOf("system", "tr", "en")

    fun resolve(selection: String, systemLanguages: List<String>): String {
        if (selection == "tr" || selection == "en") return selection
        return systemLanguages.asSequence().map { Locale.forLanguageTag(it).language }
            .firstOrNull { it == "tr" || it == "en" } ?: "tr"
    }

    fun current(selection: String): String {
        val system = android.content.res.Resources.getSystem().configuration.locales
        return resolve(selection, (0 until system.size()).map { system[it].toLanguageTag() })
    }
}
