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
 * Reads public metadata, season navigation, episode labels and thumbnails only.
 * It does not inspect embedded players, extract media streams, or download video.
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
            listOf(NexaSearchResult("", query, "", runCatching { URI(query).host.orEmpty() }.getOrDefault(SOURCE_HOST)))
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
                        DramasFreeResult(result.title, result.snippet, "", result.url, result.host, emptyList())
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
                return DramasFreeResult(result.title, result.snippet, "", result.url, result.host, emptyList())
            }
            val html = response.body?.string().orEmpty()
            if (html.isBlank()) return DramasFreeResult(result.title, result.snippet, "", result.url, result.host, emptyList())
            return parsePage(result.copy(url = finalUrl, host = URI(finalUrl).host.orEmpty()), html)
        }
    }

    internal fun parsePage(result: NexaSearchResult, html: String): DramasFreeResult {
        if (!isFlixlatUrl(result.url)) {
            return DramasFreeResult(result.title, result.snippet, "", result.url, result.host, emptyList())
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

        val seasons = document.select("a[href]").mapNotNull { anchor ->
            val url = anchor.absUrl("href").trim()
            if (!isFlixlatUrl(url)) return@mapNotNull null
            val label = firstNonBlank(anchor.text(), anchor.attr("title"), anchor.attr("aria-label"))
            val match = Regex("(?i)(?:temporada|season)\\s*(\\d{1,2})").find(label)
                ?: if (anchor.selectFirst("img") == null) {
                    Regex("(?i)(?:temporada|season)[-_/ ]*(\\d{1,2})").find(url)
                } else {
                    null
                }
                ?: return@mapNotNull null
            val number = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            if (number !in 1..99 || url == result.url) return@mapNotNull null
            DramasFreeSeason(number, label.ifBlank { "Temporada $number" }, url)
        }.distinctBy { it.number to it.url }.sortedBy { it.number }.take(50)

        val episodes = document.select("a[href]").mapNotNull { anchor ->
            val url = anchor.absUrl("href").trim()
            if (!isFlixlatUrl(url)) return@mapNotNull null
            val image = anchor.selectFirst("img")
            val label = firstNonBlank(anchor.text(), anchor.attr("title"), anchor.attr("aria-label"), image?.attr("alt"), image?.attr("title"))
            val combined = "$label $url"
            val seasonEpisode = Regex("(?<!\\d)(\\d{1,2})\\s*[-–x×]\\s*(\\d{1,3})(?!\\d)").find(label)
                ?: Regex("(?i)(?:season|temporada)\\s*(\\d{1,2}).{0,24}?(?:episode|episodio|cap[ií]tulo)\\s*(\\d{1,3})").find(combined)
            val seasonWord = Regex("(?i)(?:episodio|episode|cap[ií]tulo|ep)[ ._:#-]*(\\d{1,3})").find(combined)
            val pathSegment = runCatching { URI(url).path.trimEnd('/').substringAfterLast('/').toIntOrNull() }.getOrNull()
            val isSeasonLink = Regex("(?i)(?:temporada|season)\\s*\\d+").containsMatchIn(label)
            val detailPathWithIndex = runCatching { URI(url).path.contains("/es/detail/drama/") && pathSegment != null }.getOrDefault(false)
            val number = seasonEpisode?.groupValues?.getOrNull(2)?.toIntOrNull()
                ?: seasonWord?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: (if (image != null && detailPathWithIndex && !isSeasonLink) pathSegment else null)
                ?: return@mapNotNull null
            val seasonNumber = seasonEpisode?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("(?i)(\\d{1,2})\\s*[-–x×]\\s*\\d{1,3}").find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val hasEpisodeEvidence = seasonEpisode != null || seasonWord != null || (image != null && detailPathWithIndex && !isSeasonLink)
            if (!hasEpisodeEvidence || number !in 1..2000 || isSeasonLink) return@mapNotNull null

            val thumbnail = firstNonBlank(image?.absUrl("data-src"), image?.absUrl("data-original"), image?.absUrl("src"), anchor.selectFirst("source")?.absUrl("src"))
                .takeIf(::isHttpUrl).orEmpty()
            DramasFreeEpisode(number, label.ifBlank { "Episodio $number" }, url, seasonNumber, thumbnail)
        }.distinctBy { Triple(it.seasonNumber, it.number, it.url) }
            .sortedWith(compareBy<DramasFreeEpisode> { it.seasonNumber ?: 0 }.thenBy { it.number })
            .take(200)

        return DramasFreeResult(
            title = title,
            synopsis = synopsis,
            posterUrl = poster,
            pageUrl = result.url,
            sourceHost = result.host.ifBlank { runCatching { URI(result.url).host.orEmpty() }.getOrDefault(SOURCE_HOST) },
            episodes = episodes,
            seasons = seasons
        )
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private fun isFlixlatHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT).removePrefix("www.")
        return normalized == SOURCE_HOST || normalized.endsWith(".$SOURCE_HOST")
    }

    private fun isFlixlatUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        return uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && isFlixlatHost(uri.host)
    }

    private fun isHttpUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        return uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()
    }
}
