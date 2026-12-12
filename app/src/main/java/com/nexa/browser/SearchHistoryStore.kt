package com.nexa.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class SearchHistoryEntry(
    val query: String,
    val updatedAt: Long
)

internal object SearchHistoryStore {
    private const val PREFS = "nexa_search_history"
    private const val KEY = "queries_v1"
    private const val MAX_ENTRIES = 120

    fun record(context: Context, rawQuery: String) {
        val query = rawQuery.trim().replace(Regex("\\s+"), " ").take(180)
        if (query.length < 2) return
        val items = read(context).filterNot { it.query.equals(query, ignoreCase = true) }.toMutableList()
        items.add(0, SearchHistoryEntry(query, System.currentTimeMillis()))
        write(context, items.take(MAX_ENTRIES))
    }

    fun history(context: Context): List<SearchHistoryEntry> = read(context)

    fun remove(context: Context, query: String) {
        write(context, read(context).filterNot { it.query == query })
    }

    fun clear(context: Context) {
        write(context, emptyList())
    }

    private fun read(context: Context): List<SearchHistoryEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val query = item.optString("query").trim()
                    if (query.length >= 2) add(SearchHistoryEntry(query, item.optLong("updatedAt")))
                }
            }.take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    private fun write(context: Context, entries: List<SearchHistoryEntry>) {
        val array = JSONArray()
        entries.take(MAX_ENTRIES).forEach { entry ->
            array.put(JSONObject().put("query", entry.query).put("updatedAt", entry.updatedAt))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }
}
