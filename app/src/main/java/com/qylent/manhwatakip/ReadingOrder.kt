package com.qylent.manhwatakip

import org.json.JSONObject
import org.json.JSONArray

/** Separate from library backups and MCP; ordering never edits a series. */
object ReadingOrder {
    private fun ids(value: Any?): List<String> {
        require(value is JSONArray && value.length() <= 10_000) { "Okuma sırası listesi geçersiz." }
        val result = (0 until value.length()).map { index ->
            val id = value.get(index)
            require(id is String && id.matches(Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}"))) { "Seri kimliği geçersiz." }
            id
        }
        require(result.distinct().size == result.size) { "Okuma sırasında yinelenen seri var." }
        return result
    }
    fun encode(ids: List<String>, library: List<Series>): String {
        validate(ids, library)
        val rows = library.associateBy { it.id }
        return JSONObject().put("format", "manhwa-reading-order").put("version", 1).put("seriesIds", JSONArray(ids))
            .put("entries", JSONArray(ids.map { JSONObject().put("id", it).put("title", rows.getValue(it).title) })).toString()
    }
    fun decode(text: String): List<String> {
        require(text.toByteArray(Charsets.UTF_8).size <= 4 * 1024 * 1024) { "Okuma sırası JSON 4 MB sınırını aşıyor." }
        ChatGptTransfer.strictJson(text)
        try {
            val root = JSONObject(text)
            require(root.keys().asSequence().toSet().let { it.containsAll(setOf("format", "version", "seriesIds")) && (it - setOf("format", "version", "seriesIds", "entries")).isEmpty() })
            require(root.get("format") == "manhwa-reading-order" && root.get("version") == 1) { "Okuma sırası JSON biçimi/sürümü geçersiz." }
            val result = ids(root.get("seriesIds"))
            if (root.has("entries")) {
                val entries = root.getJSONArray("entries")
                require(entries.length() == result.size)
                result.forEachIndexed { index, id ->
                    val entry = entries.getJSONObject(index)
                    require(entry.keys().asSequence().toSet() == setOf("id", "title") && entry.get("id") == id && entry.get("title") is String)
                }
            }
            return result
        } catch (error: org.json.JSONException) { throw IllegalArgumentException("Okuma sırası JSON geçersiz.", error) }
    }
    fun validate(ids: List<String>, library: List<Series>) {
        ids(JSONArray(ids))
        require(library.map { it.id }.toSet().containsAll(ids)) { "Okuma sırasında bulunamayan veya silinmiş seri var." }
    }
    fun checkExpected(expected: List<String>, current: List<String>) {
        require(expected == current) { "Okuma sırası değişmiş; güncel sırayı yeniden al. Hiçbir değişiklik uygulanmadı." }
    }
    fun desktop(payload: JSONObject): Pair<List<String>, List<String>> {
        require(payload.keys().asSequence().toSet() == setOf("expectedSeriesIds", "seriesIds")) { "Okuma sırası aktarım alanları geçersiz." }
        return ids(payload.opt("expectedSeriesIds")) to ids(payload.opt("seriesIds"))
    }
}
