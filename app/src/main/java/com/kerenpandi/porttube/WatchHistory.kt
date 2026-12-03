package com.kerenpandi.porttube

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class WatchHistoryEntry(
    val url: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    val thumbnailUrl: String = "",
    val uploaderName: String = ""
)

object WatchHistory {
    private const val PREFS = "porttube_watch_history"
    private const val KEY = "entries"
    private const val MAX_ITEMS = 100

    @Synchronized
    fun save(context: Context, url: String, title: String, positionMs: Long, durationMs: Long, thumbnailUrl: String = "", uploaderName: String = "") {
        if (url.isBlank()) return
        val entries = get(context).filterNot { it.url == url }.toMutableList()
        entries.add(
            0,
            WatchHistoryEntry(
                url = url,
                title = title.ifBlank { url },
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                updatedAt = System.currentTimeMillis(),
                thumbnailUrl = thumbnailUrl,
                uploaderName = uploaderName
            )
        )
        val json = JSONArray()
        entries.take(MAX_ITEMS).forEach { entry ->
            json.put(JSONObject().apply {
                put("url", entry.url)
                put("title", entry.title)
                put("position", entry.positionMs)
                put("duration", entry.durationMs)
                put("updated", entry.updatedAt)
                put("thumbnail", entry.thumbnailUrl)
                put("uploader", entry.uploaderName)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json.toString()).apply()
    }

    @Synchronized
    fun get(context: Context): List<WatchHistoryEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return try {
            val json = JSONArray(raw)
            buildList {
                for (i in 0 until json.length()) {
                    val item = json.optJSONObject(i) ?: continue
                    val url = item.optString("url")
                    if (url.isBlank()) continue
                    add(
                        WatchHistoryEntry(
                            url = url,
                            title = item.optString("title", url),
                            positionMs = item.optLong("position", 0L),
                            durationMs = item.optLong("duration", 0L),
                            updatedAt = item.optLong("updated", 0L),
                            thumbnailUrl = item.optString("thumbnail", ""),
                            uploaderName = item.optString("uploader", "")
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
