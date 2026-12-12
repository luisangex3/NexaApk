package com.nexa.browser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class DramasFreeEpisode(
    val number: Int,
    val title: String,
    val url: String,
    val seasonNumber: Int? = null,
    val thumbnailUrl: String = ""
)

internal data class DramasFreeSeason(
    val number: Int,
    val title: String,
    val url: String
)

internal data class DramasFreeResult(
    val title: String,
    val synopsis: String,
    val posterUrl: String,
    val pageUrl: String,
    val sourceHost: String,
    val episodes: List<DramasFreeEpisode>,
    val seasons: List<DramasFreeSeason> = emptyList()
)

internal object DramasFreeSearchSource {
    const val SOURCE_HOST = "www3.dramasfree.com"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Mobile Safari/537.36"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun search(term: String): List<DramasFreeResult> {
        val query = term.trim()
        require(query.length >= 2) { "Escribe al menos dos caracteres." }

        // Keep the search constrained to the domain the user selected.
        val searchResults = NexaWebSearch.search("site:$SOURCE_HOST $query")
            .filter { isDramasFreeHost(it.host) && isDramasFreeUrl(it.url) }
            .distinctBy { it.url }
            .take(8)

        return coroutineScope {
            searchResults.map { result ->
                async(Dispatchers.IO) {
                    runCatching { loadResultPage(result) }.getOrElse {
                        DramasFreeResult(
                            title = result.title,
                            synopsis = result.snippet,
                            posterUrl = "",
                            pageUrl = result.url,
                            sourceHost = result.host,
                            episodes = emptyList()
                        )
                    }
                }
            }.awaitAll()
        }
    }

    private fun loadResultPage(result: NexaSearchResult): DramasFreeResult {
        val request = Request.Builder()
            .url(result.url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "es,en;q=0.8")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return DramasFreeResult(
                    title = result.title,
                    synopsis = result.snippet,
                    posterUrl = "",
                    pageUrl = result.url,
                    sourceHost = result.host,
                    episodes = emptyList()
                )
            }
            val html = response.body?.string().orEmpty()
            if (html.isBlank()) {
                return DramasFreeResult(
                    result.title, result.snippet, "", result.url, result.host, emptyList()
                )
            }
            return parsePage(result, html)
        }
    }

    internal fun parsePage(result: NexaSearchResult, html: String): DramasFreeResult {
        val document = Jsoup.parse(html, result.url)
        val title = firstNonBlank(
            document.selectFirst("meta[property=og:title]")?.attr("content"),
            document.selectFirst("h1")?.text(),
            document.title(),
            result.title
        )
        val synopsis = firstNonBlank(
            document.selectFirst("meta[property=og:description]")?.attr("content"),
            document.selectFirst("meta[name=description]")?.attr("content"),
            document.selectFirst("[itemprop=description]")?.text(),
            document.selectFirst(".description, .summary, .synopsis")?.text(),
            result.snippet
        ).take(520)
        val poster = firstNonBlank(
            document.selectFirst("meta[property=og:image]")?.absUrl("content"),
            document.selectFirst("meta[name=twitter:image]")?.absUrl("content"),
            document.selectFirst(".poster img, .cover img, .thumb img, img[itemprop=image]")?.absUrl("src"),
            document.selectFirst(".poster img, .cover img, .thumb img")?.absUrl("data-src")
        ).takeIf(::isHttpUrl).orEmpty()

        val episodes = document.select("a[href]")
            .mapNotNull { anchor ->
                val url = anchor.absUrl("href").trim()
                if (!isDramasFreeUrl(url)) return@mapNotNull null
                val text = anchor.text().trim().ifBlank { anchor.attr("title").trim() }
                val evidence = "$text $url"
                val number = episodeNumber(evidence) ?: return@mapNotNull null
                if (number !in 1..2000) return@mapNotNull null
                if (!evidence.contains("episod", true) &&
                    !evidence.contains("cap", true) &&
                    !evidence.contains("/ep-", true) &&
                    !evidence.contains("/ep/", true)
                ) return@mapNotNull null

                DramasFreeEpisode(
                    number = number,
                    title = text.ifBlank { "Episodio $number" },
                    url = url
                )
            }
            .distinctBy { it.number to it.url }
            .sortedBy { it.number }
            .take(200)

        return DramasFreeResult(
            title = title,
            synopsis = synopsis,
            posterUrl = poster,
            pageUrl = result.url,
            sourceHost = result.host.ifBlank {
                runCatching { URI(result.url).host.orEmpty() }.getOrDefault(SOURCE_HOST)
            },
            episodes = episodes
        )
    }

    private fun episodeNumber(value: String): Int? {
        val patterns = listOf(
            Regex("(?i)(?:episodio|episode|cap[ií]tulo|cap|ep)[ ._:#-]*(\\d{1,4})"),
            Regex("(?i)/(?:episodio|episode|capitulo|cap|ep)[-_/](\\d{1,4})(?:/|\\?|$)")
        )
        return patterns.firstNotNullOfOrNull { it.find(value)?.groupValues?.getOrNull(1)?.toIntOrNull() }
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private fun isDramasFreeHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT).removePrefix("www.")
        return normalized == "dramasfree.com" || normalized.endsWith(".dramasfree.com")
    }

    private fun isDramasFreeUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", true) &&
            !uri.host.isNullOrBlank() &&
            isDramasFreeHost(uri.host)
    }

    private fun isHttpUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank()
    }
}
