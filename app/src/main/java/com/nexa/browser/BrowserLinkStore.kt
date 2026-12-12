package com.nexa.browser

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** A small, local-only history/bookmark store. No browsing data is uploaded. */
internal data class BrowserLink(
    val url: String,
    val title: String,
    val updatedAt: Long,
    val description: String = "",
    val thumbnailUrl: String = ""
)

internal object BrowserLinkStore {
    private const val PREFS = "nexa_browser_data"
    private const val HISTORY = "history_v1"
    private const val BOOKMARKS = "bookmarks_v1"
    private const val MAX_ENTRIES = 100

    fun recordVisit(context: Context, rawUrl: String, title: String) {
        val url = normalizeHttpUrl(rawUrl) ?: return
        val previous = read(context, HISTORY).firstOrNull { it.url == url }
        val items = read(context, HISTORY).filterNot { it.url == url }.toMutableList()
        items.add(
            0,
            BrowserLink(
                url = url,
                title = title.ifBlank { Uri.parse(url).host.orEmpty() },
                updatedAt = System.currentTimeMillis(),
                description = previous?.description.orEmpty(),
                thumbnailUrl = previous?.thumbnailUrl.orEmpty()
            )
        )
        write(context, HISTORY, items.take(MAX_ENTRIES))
    }

    fun addBookmark(context: Context, rawUrl: String, title: String) {
        val url = normalizeHttpUrl(rawUrl) ?: return
        val previous = read(context, BOOKMARKS).firstOrNull { it.url == url }
        val items = read(context, BOOKMARKS).filterNot { it.url == url }.toMutableList()
        items.add(
            0,
            BrowserLink(
                url = url,
                title = title.ifBlank { Uri.parse(url).host.orEmpty() },
                updatedAt = System.currentTimeMillis(),
                description = previous?.description.orEmpty(),
                thumbnailUrl = previous?.thumbnailUrl.orEmpty()
            )
        )
        write(context, BOOKMARKS, items.take(MAX_ENTRIES))
    }

    fun history(context: Context): List<BrowserLink> = read(context, HISTORY)

    fun bookmarks(context: Context): List<BrowserLink> = read(context, BOOKMARKS)

    /**
     * Updates page-preview metadata captured from the already-open WebView document.
     * Only ordinary HTTP(S) image URLs are kept; browsing metadata stays on-device.
     */
    fun updatePreview(
        context: Context,
        rawUrl: String,
        description: String,
        rawThumbnailUrl: String
    ) {
        val url = normalizeHttpUrl(rawUrl) ?: return
        val safeDescription = description.trim().take(520)
        val safeThumbnail = normalizeHttpUrl(rawThumbnailUrl).orEmpty()

        listOf(HISTORY, BOOKMARKS).forEach { key ->
            val items = read(context, key)
            if (items.none { it.url == url }) return@forEach
            write(
                context,
                key,
                items.map { item ->
                    if (item.url != url) item
                    else item.copy(
                        description = safeDescription.ifBlank { item.description },
                        thumbnailUrl = safeThumbnail.ifBlank { item.thumbnailUrl }
                    )
                }
            )
        }
    }

    fun removeHistory(context: Context, url: String) {
        write(context, HISTORY, read(context, HISTORY).filterNot { it.url == url })
    }

    fun removeBookmark(context: Context, url: String) {
        write(context, BOOKMARKS, read(context, BOOKMARKS).filterNot { it.url == url })
    }

    fun clearHistory(context: Context) {
        write(context, HISTORY, emptyList())
    }

    private fun read(context: Context, key: String): List<BrowserLink> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null)
            ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val url = normalizeHttpUrl(item.optString("url")) ?: continue
                    add(
                        BrowserLink(
                            url = url,
                            title = item.optString("title").ifBlank { Uri.parse(url).host.orEmpty() },
                            updatedAt = item.optLong("updatedAt"),
                            description = item.optString("description").take(520),
                            thumbnailUrl = normalizeHttpUrl(item.optString("thumbnailUrl")).orEmpty()
                        )
                    )
                }
            }.take(MAX_ENTRIES)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun write(context: Context, key: String, items: List<BrowserLink>) {
        val array = JSONArray()
        items.take(MAX_ENTRIES).forEach { item ->
            array.put(
                JSONObject()
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("updatedAt", item.updatedAt)
                    .put("description", item.description)
                    .put("thumbnailUrl", item.thumbnailUrl)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key, array.toString())
            .apply()
    }

    private fun normalizeHttpUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        return try {
            val uri = Uri.parse(value)
            if (uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()) uri.toString() else null
        } catch (_: Exception) {
            null
        }
    }
}
