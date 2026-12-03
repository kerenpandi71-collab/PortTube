package com.kerenpandi.porttube

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only channel subscriptions. This never calls YouTube account APIs.
 * The "channels" preference key is intentionally kept for compatibility with
 * earlier PortTube builds that already stored subscribed channel URLs.
 */
object SubscriptionStore {
    private const val PREFS = "porttube_subs"
    private const val KEY_CHANNELS = "channels"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getAll(context: Context): Set<String> =
        HashSet(prefs(context).getStringSet(KEY_CHANNELS, emptySet()) ?: emptySet())

    fun contains(context: Context, url: String): Boolean = getAll(context).contains(url)

    fun add(context: Context, url: String) {
        val channels = getAll(context).toMutableSet()
        channels.add(url)
        prefs(context).edit().putStringSet(KEY_CHANNELS, channels).apply()
    }

    fun remove(context: Context, url: String) {
        val channels = getAll(context).toMutableSet()
        channels.remove(url)
        prefs(context).edit().putStringSet(KEY_CHANNELS, channels).apply()
    }

    fun toggle(context: Context, url: String): Boolean {
        val wasSubscribed = contains(context, url)
        if (wasSubscribed) remove(context, url) else add(context, url)
        return !wasSubscribed
    }

    fun exportJson(context: Context): String {
        val root = JSONObject()
            .put("format", "PortTubeSubscriptions")
            .put("version", 1)
            .put("channels", JSONArray(getAll(context).sorted()))
        return root.toString(2)
    }

    /** Returns the number of valid channel URLs imported. Existing entries are preserved. */
    fun importJson(context: Context, json: String): Int {
        val root = JSONObject(json)
        require(root.optString("format") == "PortTubeSubscriptions") {
            "File bukan backup langganan PortTube"
        }
        val array = root.optJSONArray("channels") ?: JSONArray()
        val channels = getAll(context).toMutableSet()
        var added = 0
        for (i in 0 until array.length()) {
            val url = array.optString(i).trim()
            if (url.startsWith("https://www.youtube.com/") ||
                url.startsWith("https://youtube.com/") ||
                url.startsWith("https://m.youtube.com/")) {
                if (channels.add(url)) added++
            }
        }
        prefs(context).edit().putStringSet(KEY_CHANNELS, channels).apply()
        return added
    }
}
