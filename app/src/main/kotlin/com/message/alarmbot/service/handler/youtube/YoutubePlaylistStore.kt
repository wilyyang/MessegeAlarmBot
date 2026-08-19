package com.message.alarmbot.service.handler.youtube

import android.content.Context
import org.json.JSONArray

data class YoutubeItem(val url: String, val addedBy: String, val addedAt: Long)

class YoutubePlaylistStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun list(): List<YoutubeItem> = runCatching {
        val values = JSONArray(preferences.getString(KEY_ITEMS, "[]"))
        (0 until values.length()).map { index ->
            val item = values.getJSONObject(index)
            YoutubeItem(item.getString("url"), item.optString("addedBy", "-"), item.optLong("addedAt"))
        }
    }.getOrDefault(emptyList())

    fun add(url: String, addedBy: String): Int {
        val items = list().toMutableList()
        items.removeAll { it.url == url }
        items.add(YoutubeItem(url, addedBy, System.currentTimeMillis()))
        save(items)
        return items.lastIndex + 1
    }

    fun remove(index: Int): YoutubeItem? {
        val items = list().toMutableList()
        if (index !in items.indices) return null
        val removed = items.removeAt(index)
        save(items)
        return removed
    }

    fun get(index: Int): YoutubeItem? = list().getOrNull(index)

    private fun save(items: List<YoutubeItem>) {
        val values = JSONArray()
        items.forEach { item ->
            values.put(JSONArray().let {
                org.json.JSONObject().apply {
                    put("url", item.url)
                    put("addedBy", item.addedBy)
                    put("addedAt", item.addedAt)
                }
            })
        }
        preferences.edit().putString(KEY_ITEMS, values.toString()).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "youtube_playlist"
        const val KEY_ITEMS = "items"
    }
}
