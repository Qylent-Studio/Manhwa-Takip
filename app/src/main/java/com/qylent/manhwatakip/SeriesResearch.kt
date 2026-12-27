package com.qylent.manhwatakip

import java.util.Locale

internal enum class ResearchIntent(val suffix: String) {
    STATUS("official publication status completed manga manhwa"),
    LATEST_CHAPTER("latest published chapter manga manhwa"),
    TURKISH_SOURCES("Türkçe çeviri son bölüm manga manhwa"),
    SIMILAR("similar manga manhwa recommendations")
}

internal data class ResearchRequest(val seriesTitle: String, val intent: ResearchIntent)

internal object SeriesResearch {
    private val patterns = listOf(
        ResearchIntent.TURKISH_SOURCES to Regex("türkçe (kaynak|çeviri)|turkish (source|translation)"),
        ResearchIntent.SIMILAR to Regex("benzer (seri|manga|manhwa)|similar (series|manga|manhwa)"),
        ResearchIntent.STATUS to Regex("final yaptı|tamamlandı mı|bitti mi|did it (finish|end)|is it complete"),
        ResearchIntent.LATEST_CHAPTER to Regex("son bölüm|güncel bölüm|latest chapter")
    )

    fun resolve(message: String, selectedTitle: String?, libraryTitles: List<String>): ResearchRequest? {
        val text = message.lowercase(Locale.ROOT)
        val intent = patterns.firstOrNull { it.second.containsMatchIn(text) }?.first ?: return null
        val named = libraryTitles.distinct().filter { title ->
            title.isNotBlank() && Regex("(?<![\\p{L}\\p{N}])${Regex.escape(title.lowercase(Locale.ROOT))}(?![\\p{L}\\p{N}])").containsMatchIn(text)
        }
        if (named.size > 1 || (selectedTitle != null && named.isNotEmpty() && named.single() != selectedTitle)) return null
        val title = named.singleOrNull() ?: selectedTitle?.takeIf {
            patterns.any { (candidate, pattern) -> candidate == intent && pattern.matches(text.trim().trimEnd('?', '.', ' ')) } ||
                text.trim().trimEnd('?', '.', ' ') in listOf("final yaptı mı", "latest chapter", "türkçe kaynaklar", "benzer seriler", "turkish sources", "similar series")
        } ?: return null
        return ResearchRequest(title, intent)
    }

    fun query(request: ResearchRequest): String {
        val title = request.seriesTitle.replace(Regex("[\\p{Cc}\\p{Cf}\"]"), " ").trim().take(200)
        require(title.isNotBlank())
        return "\"$title\" ${request.intent.suffix}"
    }
}
