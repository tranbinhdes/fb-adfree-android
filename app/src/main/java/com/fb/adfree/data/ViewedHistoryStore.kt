package com.fb.adfree.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ViewedHistoryItem(
    val id: String,
    val type: String, // "reel" or "post"
    val author: String,
    val title: String,
    val url: String,
    val thumbnailUrl: String = "",
    val viewedAtMs: Long = System.currentTimeMillis()
)

class ViewedHistoryStore(private val storageDir: File) {

    private val historyFile: File
        get() = File(storageDir, FILE_NAME)

    private var cachedItems: List<ViewedHistoryItem>? = null

    @Synchronized
    fun load(): List<ViewedHistoryItem> {
        cachedItems?.let { return it }
        val file = historyFile
        if (!file.exists() || !file.isFile) {
            cachedItems = emptyList()
            return emptyList()
        }
        val loaded = try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) emptyList()
            else {
                val arr = JSONArray(raw)
                val result = ArrayList<ViewedHistoryItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (!url.startsWith("http")) continue
                    result += ViewedHistoryItem(
                        id = obj.optString("id").ifBlank { url.hashCode().toString() },
                        type = if (obj.optString("type") == "reel") "reel" else "post",
                        author = obj.optString("author").ifBlank { "Facebook" },
                        title = obj.optString("title"),
                        url = url,
                        thumbnailUrl = obj.optString("thumbnailUrl").trim().takeIf { it.startsWith("http") }.orEmpty(),
                        viewedAtMs = obj.optLong("viewedAtMs", 0L)
                    )
                }
                result.sortedByDescending { it.viewedAtMs }.take(MAX_ITEMS)
            }
        } catch (_: Exception) {
            emptyList()
        }
        cachedItems = loaded
        return loaded
    }

    @Synchronized
    fun record(item: ViewedHistoryItem): List<ViewedHistoryItem> {
        if (!item.url.startsWith("http")) return load()
        val existingList = load()
        val previous = existingList.firstOrNull { it.url.equals(item.url, ignoreCase = true) || it.id == item.id }
        val mergedItem = if (item.thumbnailUrl.isBlank() && previous != null && previous.thumbnailUrl.isNotBlank()) {
            item.copy(thumbnailUrl = previous.thumbnailUrl)
        } else {
            item
        }
        val current = existingList.filterNot { it.url.equals(item.url, ignoreCase = true) || it.id == item.id }
        val updated = (listOf(mergedItem) + current).take(MAX_ITEMS)
        cachedItems = updated
        saveList(updated)
        return updated
    }

    @Synchronized
    fun remove(id: String): List<ViewedHistoryItem> {
        val updated = load().filterNot { it.id == id }
        cachedItems = updated
        saveList(updated)
        return updated
    }

    @Synchronized
    fun clear(): List<ViewedHistoryItem> {
        cachedItems = emptyList()
        saveList(emptyList())
        return emptyList()
    }

    private fun saveList(items: List<ViewedHistoryItem>) {
        if (!storageDir.exists()) storageDir.mkdirs()
        val arr = JSONArray()
        for (it in items) {
            arr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("type", it.type)
                    put("author", it.author)
                    put("title", it.title)
                    put("url", it.url)
                    put("thumbnailUrl", it.thumbnailUrl)
                    put("viewedAtMs", it.viewedAtMs)
                }
            )
        }
        val tmp = File(storageDir, "$FILE_NAME.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (historyFile.exists()) historyFile.delete()
        if (!tmp.renameTo(historyFile)) {
            historyFile.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val FILE_NAME = "fb_viewed_history.json"
        private const val MAX_ITEMS = 120
    }
}
