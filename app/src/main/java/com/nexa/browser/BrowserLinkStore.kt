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
    val folder: String? = null
)

internal object BrowserLinkStore {
    private const val PREFS = "nexa_browser_data"
    private const val HISTORY = "history_v1"
    private const val BOOKMARKS = "bookmarks_v1"
    private const val BOOKMARK_FOLDERS = "bookmark_folders_v1"
    private const val MAX_ENTRIES = 100

    fun recordVisit(context: Context, rawUrl: String, title: String) {
        val url = normalizeHttpUrl(rawUrl) ?: return
        val items = read(context, HISTORY).filterNot { it.url == url }.toMutableList()
        items.add(0, BrowserLink(url, title.ifBlank { Uri.parse(url).host.orEmpty() }, System.currentTimeMillis()))
        write(context, HISTORY, items.take(MAX_ENTRIES))
    }

    fun addBookmark(context: Context, rawUrl: String, title: String) {
        val url = normalizeHttpUrl(rawUrl) ?: return
        val items = read(context, BOOKMARKS).filterNot { it.url == url }.toMutableList()
        items.add(0, BrowserLink(url, title.ifBlank { Uri.parse(url).host.orEmpty() }, System.currentTimeMillis()))
        write(context, BOOKMARKS, items.take(MAX_ENTRIES))
    }

    fun history(context: Context): List<BrowserLink> = read(context, HISTORY)

    fun bookmarks(context: Context): List<BrowserLink> = read(context, BOOKMARKS)

    fun bookmarkFolders(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(BOOKMARK_FOLDERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    array.optString(index).trim().takeIf { it.isNotBlank() }?.let(::add)
                }
            }.distinct().take(40)
        }.getOrDefault(emptyList())
    }

    fun createBookmarkFolder(context: Context, rawName: String): Boolean {
        val name = rawName.trim().take(32)
        if (name.isBlank()) return false
        val folders = bookmarkFolders(context)
        if (folders.any { it.equals(name, true) } || folders.size >= 40) return false
        writeFolders(context, folders + name)
        return true
    }

    fun moveBookmarkToFolder(context: Context, url: String, folder: String?) {
        val knownFolders = bookmarkFolders(context)
        val target = folder?.takeIf { candidate -> knownFolders.any { it == candidate } }
        val items = read(context, BOOKMARKS).map { item ->
            if (item.url == url) item.copy(folder = target) else item
        }
        write(context, BOOKMARKS, items)
    }

    fun deleteBookmarkFolder(context: Context, folder: String) {
        val items = read(context, BOOKMARKS).map { item ->
            if (item.folder == folder) item.copy(folder = null) else item
        }
        write(context, BOOKMARKS, items)
        writeFolders(context, bookmarkFolders(context).filterNot { it == folder })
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
                            folder = item.optString("folder").takeIf { it.isNotBlank() }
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
                    .put("folder", item.folder.orEmpty())
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key, array.toString())
            .apply()
    }

    private fun writeFolders(context: Context, folders: List<String>) {
        val array = JSONArray()
        folders.distinct().take(40).forEach { array.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(BOOKMARK_FOLDERS, array.toString())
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
