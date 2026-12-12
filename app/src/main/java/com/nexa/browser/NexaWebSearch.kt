package com.nexa.browser

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class NexaSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val host: String
)

internal object NexaWebSearch {
    private const val LIMIT = 12
    private val cache = LinkedHashMap<String, List<NexaSearchResult>>(16, 0.75f, true)
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun search(query: String): List<NexaSearchResult> = withContext(Dispatchers.IO) {
        val term = query.trim()
        require(term.length >= 2) { "Escribe al menos dos caracteres." }
        val key = term.lowercase(Locale.ROOT)
        synchronized(cache) { cache[key]?.let { return@withContext it } }

        val primary = runCatching { requestAndParse(buildUrl("html", term)) }.getOrDefault(emptyList())
        val results = if (primary.isNotEmpty()) primary else
            runCatching { requestAndParse(buildUrl("lite", term)) }.getOrDefault(emptyList())

        if (results.isNotEmpty()) {
            synchronized(cache) {
                cache[key] = results
                while (cache.size > 24) cache.remove(cache.keys.first())
            }
        }
        results
    }

    private fun buildUrl(path: String, query: String): String =
        (if (path == "lite") "https://lite.duckduckgo.com/lite/" else "https://html.duckduckgo.com/html/").toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("kl", "us-en")
            .build()
            .toString()

    private fun requestAndParse(url: String): List<NexaSearchResult> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/132.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "es,en;q=0.8")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("El buscador respondió HTTP ${response.code}.")
            val html = response.body?.string().orEmpty()
            if (html.isBlank()) return emptyList()
            val document = Jsoup.parse(html, url)
            val parsed = LinkedHashMap<String, NexaSearchResult>()
            document.select(".result, tr").forEach { result ->
                val anchor = result.selectFirst(".result__a, .result-link") ?: return@forEach
                val target = resolveResultUrl(anchor.attr("href")) ?: return@forEach
                val uri = runCatching { Uri.parse(target) }.getOrNull() ?: return@forEach
                val host = uri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: return@forEach
                if (host.endsWith("duckduckgo.com")) return@forEach
                val title = anchor.text().trim()
                if (title.length < 3) return@forEach
                val snippet = result.selectFirst(".result__snippet, .result-snippet")
                    ?.text()?.trim().orEmpty()
                parsed[target] = NexaSearchResult(title, target, snippet, host)
            }
            return parsed.values.take(LIMIT)
        }
    }

    private fun resolveResultUrl(raw: String): String? {
        if (raw.isBlank()) return null
        val absolute = when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> "https://html.duckduckgo.com$raw"
            else -> raw
        }
        val uri = runCatching { Uri.parse(absolute) }.getOrNull() ?: return null
        val decoded = if (uri.host.orEmpty().contains("duckduckgo.com")) {
            uri.getQueryParameter("uddg") ?: absolute
        } else absolute
        return decoded.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }
}
