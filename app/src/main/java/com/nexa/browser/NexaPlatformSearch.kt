package com.nexa.browser

internal enum class NexaPlatform {
    YOUTUBE,
    FACEBOOK
}

/**
 * Platform search uses web result pages, not private APIs or video extractors.
 * The browser opens the result and the normal direct-file extractor decides
 * whether the page exposes an ordinary downloadable media file.
 */
internal object NexaPlatformSearch {
    fun buildQuery(platform: NexaPlatform, term: String): String {
        val cleaned = term.trim().take(120)
        require(cleaned.length >= 2) { "Escribe al menos dos caracteres." }
        return when (platform) {
            NexaPlatform.YOUTUBE -> "site:youtube.com/watch OR site:youtu.be $cleaned"
            NexaPlatform.FACEBOOK -> "site:facebook.com/watch OR site:facebook.com/reel OR site:fb.watch $cleaned"
        }
    }

    suspend fun search(platform: NexaPlatform, term: String): List<NexaSearchResult> {
        val results = NexaWebSearch.search(buildQuery(platform, term))
        return results.filter { result ->
            val host = result.host.lowercase()
            when (platform) {
                NexaPlatform.YOUTUBE -> host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"
                NexaPlatform.FACEBOOK -> host == "facebook.com" || host.endsWith(".facebook.com") || host == "fb.watch"
            }
        }
    }
}
