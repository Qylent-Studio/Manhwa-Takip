package com.qylent.manhwatakip

import java.math.BigDecimal
import java.net.URI
import java.util.Locale

/** What a series page says about itself: the newest chapter, how many there are and whether the series ended. */
internal object ChapterPage {
    data class Info(val latest: String?, val completed: Boolean?, val total: Int? = null)

    private const val NUMBER = "(\\d{1,5})(?:[-._](\\d{1,2}))?"
    private val chapter = Regex("(?:^|[/-])(?:bolum|bölüm|chapter|episode|ch|ep)[-_]?$NUMBER(?=$|[/_-])")
    private val chapterAfter = Regex("(?:^|[/-])$NUMBER[-_.](?:bolum|bölüm|chapter)")
    private val bare = Regex("^$NUMBER$")
    private val counted = Regex("(?<![\\d.,])(\\d{1,5})\\s+bölüm(?!\\p{L})")
    private const val LABELS = "(devam ed(?:iyor|en)|ongoing|güncel|tamamlandı|tamamlanan|completed|bitti|final)"
    private val statuses = listOf(Regex("(?:durumu?|status)\\s*:?\\s+$LABELS(?![\\p{L}])"),
        Regex("(?:webtoon|manga|manhwa|manhua)\\s*[·•-]?\\s+$LABELS(?![\\p{L}])"))

    private fun number(value: String): BigDecimal? = (chapter.find(value) ?: chapterAfter.find(value) ?: bare.find(value))
        ?.let { BigDecimal(it.groupValues[1] + "." + it.groupValues[2].ifEmpty { "0" }) }
    private fun lower(value: String) = value.lowercase(Locale.forLanguageTag("tr-TR"))

    /** The saved link may be a chapter; the list of chapters is one level up. */
    fun seriesUrl(value: String): String {
        val start = SeriesMetadataFetcher.startUrl(value)
        val uri = URI(start)
        val parts = uri.path.split('/').filter(String::isNotEmpty)
        if (parts.size < 2 || number(parts.last().lowercase(Locale.ROOT)) == null) return start
        // A bare number right under the first level may be the series' own ID.
        if (bare.matches(parts.last()) && parts.size < 3) return start
        val kept = parts.dropLast(1).let { if (it.size > 1 && it.last() in listOf("bolum", "chapter", "chapters")) it.dropLast(1) else it }
        return URI(uri.scheme, uri.authority, "/" + kept.joinToString("/"), null, null).toASCIIString()
    }

    fun parse(html: String, page: String): Info {
        val base = URI(page)
        fun host(uri: URI) = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.")
        val root = base.path.trimEnd('/').lowercase(Locale.ROOT)
        val slug = root.substringAfterLast('/')
        val visible = html.replace(Regex("<!--[\\s\\S]*?-->|<(script|style)\\b[^>]*>[\\s\\S]*?</\\1\\s*>", RegexOption.IGNORE_CASE), " ")
        val chapters = if (slug.isEmpty()) emptySet() else Regex("<a\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(visible)
            .mapNotNull { SeriesMetadataFetcher.attributes(it.value)["href"] }.distinct().mapNotNull { href ->
                val link = runCatching { base.resolve(href.trim()) }.getOrNull() ?: return@mapNotNull null
                if (host(link) != host(base)) return@mapNotNull null
                val path = link.path.orEmpty().trimEnd('/').lowercase(Locale.ROOT)
                when {
                    path.startsWith("$root/") -> number(path.removePrefix("$root/"))
                    // Some sites keep chapters beside the series: /series-name-chapter-12
                    path.substringAfterLast('/').startsWith("$slug-") -> path.substringAfterLast('/').removePrefix("$slug-").takeUnless(bare::matches)?.let(::number)
                    else -> null
                }
            }.map { it.stripTrailingZeros() }.toSet()
        val latest = chapters.maxOrNull()
        val text = lower(SeriesMetadataFetcher.text(visible))
        val label = statuses.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }
        return Info(latest?.toPlainString(), label?.let { it.startsWith("tamam") || it in listOf("completed", "bitti", "final") }, latest?.let { total(it.toInt(), chapters.size, text) })
    }

    /** The page's own "103 Bölüm" when it fits the newest chapter, else the links, unless the page lists only some of them. */
    private fun total(latest: Int, listed: Int, text: String): Int? {
        val slack = maxOf(3, latest / 10)
        return counted.findAll(text).map { it.groupValues[1].toInt() }.firstOrNull { it >= listed && it in latest - slack..latest + slack }
            ?: listed.takeIf { it >= latest - slack }
    }
}
