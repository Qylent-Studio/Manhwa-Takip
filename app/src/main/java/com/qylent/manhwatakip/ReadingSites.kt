package com.qylent.manhwatakip

import java.net.URI
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class ReadingSite(val host: String, val selected: Boolean = true)

/** Sites remembered from series links. Only the host is ever stored or shared, never a series link. */
object ReadingSites {
    private const val MAX = 1000
    private val names = mapOf("golgebahcesi.com" to "Gölge Bahçesi", "eldermanga.com" to "Elder Manga",
        "uzaymanga.com" to "Uzay Manga", "okutoon.com" to "OkuToon", "trmanga.com" to "TR Manga")
    // The last label must start with a letter, so IP addresses never qualify.
    private val domain = Regex("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{1,62}")
    private val privateSuffixes = setOf("local", "localhost", "lan", "internal", "home")

    fun name(host: String): String = names[host] ?: host

    /** Accepts a full link or a bare address; null when it is not a public site. */
    fun host(value: String): String? {
        val text = value.trim()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull() ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || uri.userInfo != null) return null
        val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        return host.takeIf { it.length <= 253 && domain.matches(it) && it.substringAfterLast('.') !in privateSuffixes }
    }

    /** Keeps every saved choice and appends sites that are new. */
    fun merge(saved: List<ReadingSite>, incoming: List<ReadingSite>): List<ReadingSite> =
        (saved + incoming).distinctBy { it.host }.take(MAX)

    fun select(sites: List<ReadingSite>, host: String, selected: Boolean) = sites.map { if (it.host == host) it.copy(selected = selected) else it }

    /** Started series per site and status; a series that is only planned does not make its site an example. */
    fun counts(entries: List<Series>): Map<String, Map<ReadingStatus, Int>> = entries.filter { it.status != ReadingStatus.PLANNED }
        .mapNotNull { entry -> host(entry.url)?.let { it to entry.status } }
        .groupBy({ it.first }, { it.second }).mapValues { (_, statuses) -> statuses.groupingBy { it }.eachCount() }
    fun fromSeries(entries: List<Series>): List<ReadingSite> = counts(entries).keys.map { ReadingSite(it) }
    fun mostRead(sites: List<ReadingSite>, entries: List<Series>): List<ReadingSite> =
        counts(entries).let { counts -> sites.sortedByDescending { counts[it.host]?.values?.sum() ?: 0 } }
    fun usage(counts: Map<ReadingStatus, Int>): String = if (counts.isEmpty()) "okunan seri yok" else "${counts.values.sum()} seri: " +
        listOf(ReadingStatus.READING, ReadingStatus.ONGOING, ReadingStatus.COMPLETED, ReadingStatus.PAUSED, ReadingStatus.DROPPED).filter { it in counts }
            .joinToString { "${counts[it]} ${it.label.lowercase(Locale.forLanguageTag("tr-TR"))}" }

    fun encode(sites: List<ReadingSite>) = JSONArray().apply { sites.forEach { put(JSONObject().put("host", it.host).put("selected", it.selected)) } }
    fun decode(data: JSONArray): List<ReadingSite> {
        require(data.length() <= MAX) { "Yedekte site listesi çok büyük." }
        return (0 until data.length()).map { index ->
            val row = data.opt(index) as? JSONObject
            val host = row?.opt("host") as? String
            val selected = row?.opt("selected") as? Boolean
            require(host != null && selected != null && host(host) == host) { "Yedekte site listesi geçersiz." }
            ReadingSite(host, selected)
        }.distinctBy { it.host }
    }

    /** Prompt text; hosts are pattern-checked, so they cannot carry instructions. */
    fun prompt(hosts: List<String>): String = if (hosts.isEmpty()) "" else
        "Örnek siteler (exampleSites): " + hosts.joinToString { host -> name(host).let { if (it == host) host else "$it ($host)" } } +
            ". Bunlar okuduğum sitelerden örneklerdir: önce bunları kontrol et, ama bunlarla sınırlı kalma; benzer ücretsiz Türkçe siteleri de araştır. "
}

/** Most read first. Call on the library executor: every write to the list happens there. */
fun LibraryApplication.rememberSites(entries: List<Series>): List<ReadingSite> {
    val preferences = AppPreferences(this)
    val saved = preferences.sites
    return ReadingSites.merge(saved, ReadingSites.fromSeries(entries)).also { if (it != saved) preferences.sites = it }
        .let { ReadingSites.mostRead(it, entries) }
}

/** Call on the library executor. */
fun LibraryApplication.changeSites(change: (List<ReadingSite>) -> List<ReadingSite>) {
    val preferences = AppPreferences(this)
    val saved = preferences.sites
    change(saved).let { if (it != saved) preferences.sites = it }
}
