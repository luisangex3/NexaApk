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

/**
 * Reads public page metadata and same-site episode navigation links only.
 * It does not inspect embedded players, discover stream URLs, or download media.
 */
internal object FlixlatPageSource {
    private const val SOURCE_HOST = "flixlat.com"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/132.0 Mobile Safari/537.36"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun isSupportedUrl(rawUrl: String): Boolean = isFlixlatUrl(rawUrl)

    suspend fun search(term: String): List<DramasFreeResult> {
        val query = term.trim()
        require(query.length >= 2) { "Escribe al menos dos caracteres." }

        val results = if (isFlixlatUrl(query)) {
            listOf(
                NexaSearchResult(
                    title = "",
                    url = query,
                    snippet = "",
                    host = runCatching { URI(query).host.orEmpty() }.getOrDefault(SOURCE_HOST)
                )
            )
        } else {
            NexaWebSearch.search("site:flixlat.com/es/detail $query")
                .filter { isFlixlatHost(it.host) && isFlixlatUrl(it.url) }
                .distinctBy { it.url }
                .take(6)
        }

        return coroutineScope {
            results.map { result ->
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
            val finalUrl = response.request.url.toString()
            if (!response.isSuccessful || !isFlixlatUrl(finalUrl)) {
                return DramasFreeResult(
                    result.title,
                    result.snippet,
                    "",
                    result.url,
                    result.host,
                    emptyList()
                )
            }
            val html = response.body?.string().orEmpty()
            if (html.isBlank()) {
                return DramasFreeResult(
                    result.title,
                    result.snippet,
                    "",
                    result.url,
                    result.host,
                    emptyList()
                )
            }
            val finalResult = result.copy(
                url = finalUrl,
                host = runCatching { URI(finalUrl).host.orEmpty() }.getOrDefault(SOURCE_HOST)
            )
            return parsePage(finalResult, html)
        }
    }

    internal fun parsePage(result: NexaSearchResult, html: String): DramasFreeResult {
        if (!isFlixlatUrl(result.url)) {
            return DramasFreeResult(
                result.title,
                result.snippet,
                "",
                result.url,
                result.host,
                emptyList()
            )
        }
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
            document.selectFirst("img[itemprop=image]")?.absUrl("src"),
            document.selectFirst(".poster img, .cover img, .detail-poster img")?.absUrl("src")
        ).takeIf(::isHttpUrl).orEmpty()

        val episodes = document.select("a[href]").mapNotNull { anchor ->
            val url = anchor.absUrl("href").trim()
            if (!isFlixlatUrl(url)) return@mapNotNull null

            val label = anchor.text().trim().ifBlank { anchor.attr("title").trim() }
            val evidence = "$label $url"
            val number = episodeNumber(evidence) ?: return@mapNotNull null
            val hasEpisodeContext = evidence.contains("episod", true) ||
                evidence.contains("episode", true) ||
                evidence.contains("capítulo", true) ||
                evidence.contains("capitulo", true) ||
                Regex("(?i)/(?:episode|episodio|ep|capitulo|cap)[-_/]").containsMatchIn(url)
            if (!hasEpisodeContext || number !in 1..2000) return@mapNotNull null

            DramasFreeEpisode(
                number = number,
                title = label.ifBlank { "Episodio $number" },
                url = url
            )
        }.distinctBy { it.number to it.url }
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
        return patterns.firstNotNullOfOrNull {
            it.find(value)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private fun isFlixlatHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT).removePrefix("www.")
        return normalized == SOURCE_HOST || normalized.endsWith(".$SOURCE_HOST")
    }

    private fun isFlixlatUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        return uri.scheme.equals("https", true) &&
            !uri.host.isNullOrBlank() &&
            isFlixlatHost(uri.host)
    }

    private fun isHttpUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        return uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()
    }
}
