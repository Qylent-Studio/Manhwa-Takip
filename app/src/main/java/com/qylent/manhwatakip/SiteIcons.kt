package com.qylent.manhwatakip

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Site logos, read from the site itself; no icon service learns which sites are saved. */
class SiteIcons(context: Context, private val web: PublicWebClient = PublicWebClient()) {
    private val directory = File(context.cacheDir, "site-icons")
    private val memory = ConcurrentHashMap<String, Bitmap>()
    private val failed = ConcurrentHashMap<String, Long>()
    // Own threads: a slow site must not hold up covers or the AI chat.
    private val executor = Executors.newFixedThreadPool(3)

    fun bind(activity: Activity, host: String, show: (Bitmap) -> Unit) {
        memory[host]?.let { show(it); return }
        if (System.currentTimeMillis() - (failed[host] ?: 0) < RETRY_MS) return
        executor.execute {
            val icon = memory[host] ?: runCatching { load(host) }.getOrNull()
            if (icon == null) failed[host] = System.currentTimeMillis()
            else { memory[host] = icon; activity.runOnUiThread { if (!activity.isDestroyed) show(icon) } }
        }
    }

    private fun load(host: String): Bitmap? {
        val file = File(directory, "$host.png")
        if (file.isFile) BitmapFactory.decodeFile(file.path)?.let { return it }
        val icon = fetch(host) ?: return null
        directory.mkdirs()
        val part = File.createTempFile("icon", null, directory)
        try { part.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }; part.renameTo(file) } finally { part.delete() }
        return icon
    }

    private fun fetch(host: String): Bitmap? {
        val declared = runCatching { web.getPage("https://$host/").let { links(String(it.bytes, Charsets.UTF_8), it.url) } }.getOrDefault(emptyList())
        return (declared.take(3) + "https://$host/favicon.ico").firstNotNullOfOrNull { url ->
            runCatching { CoverStore.decode(web.get(url, 512 * 1024, true)) }.getOrNull()
        }?.let { icon ->
            val scale = SIZE.toFloat() / maxOf(icon.width, icon.height)
            if (scale >= 1f) icon else Bitmap.createScaledBitmap(icon, (icon.width * scale).toInt().coerceAtLeast(1), (icon.height * scale).toInt().coerceAtLeast(1), true)
        }
    }

    companion object {
        private const val SIZE = 128
        private const val RETRY_MS = 10 * 60_000L

        /** Icon links in the page, touch icons and larger sizes first. Android cannot decode SVG, so those are left out. */
        internal fun links(html: String, page: String): List<String> = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html)
            .map { CoverFetcher.attributes(it.value) }.mapNotNull { link ->
                val rel = link["rel"].orEmpty().lowercase(Locale.ROOT).split(' ')
                val touch = rel.any { it.startsWith("apple-touch-icon") }
                val href = link["href"].orEmpty()
                if (!touch && "icon" !in rel || href.isBlank() || link["type"].orEmpty().contains("svg") || href.substringBefore('?').endsWith(".svg", ignoreCase = true)) return@mapNotNull null
                val url = runCatching { URI(page).resolve(href.trim()) }.getOrNull()?.takeIf { it.scheme == "https" } ?: return@mapNotNull null
                val size = link["sizes"].orEmpty().substringBefore('x').toIntOrNull() ?: 0
                Triple(touch, size, url.toString())
            }.sortedWith(compareByDescending<Triple<Boolean, Int, String>> { it.first }.thenByDescending { it.second }).map { it.third }.distinct().toList()
    }
}
