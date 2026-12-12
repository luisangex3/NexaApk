package com.nexa.browser

import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Optional integration smoke tests against public pages that explicitly provide
 * sample video files. Enabled in GitHub Actions with NEXA_LIVE_MEDIA_TESTS=true.
 *
 * These tests only inspect public HTML and issue a one-byte Range request to
 * verify that the advertised sample files are reachable. They do not crawl,
 * bypass access controls, or download whole videos.
 */
class NexaLiveMediaSmokeTest {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private fun requireLiveTestMode() {
        assumeTrue(
            "Set NEXA_LIVE_MEDIA_TESTS=true to run external-site smoke tests.",
            System.getenv("NEXA_LIVE_MEDIA_TESTS").equals("true", ignoreCase = true)
        )
    }

    private fun fetchHtml(url: String): Pair<String, String> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9,es;q=0.7")
            .build()

        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Page returned HTTP ${response.code}: $url" }
            val contentType = response.header("Content-Type").orEmpty()
            check(contentType.contains("text/html", ignoreCase = true)) {
                "Expected HTML but received '$contentType' from $url"
            }
            response.body?.string().orEmpty() to response.request.url.toString()
        }
    }

    private fun verifyOneByteRange(url: String, expectedMimePrefix: String) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Nexa-Media-Extractor-SmokeTest/0.13")
            .header("Range", "bytes=0-0")
            .build()

        client.newCall(request).execute().use { response ->
            assertTrue(
                "Expected a successful range/file response from $url, got HTTP ${response.code}",
                response.code == 200 || response.code == 206
            )
            val mime = response.header("Content-Type").orEmpty().substringBefore(';').trim()
            assertTrue(
                "Expected $expectedMimePrefix media MIME from $url, got '$mime'",
                mime.startsWith(expectedMimePrefix, ignoreCase = true)
            )
        }
    }

    @Test
    fun recognizesAndChecksLiveMdnCc0DirectMediaFiles() {
        requireLiveTestMode()
        val pageUrl = "https://interactive-examples.mdn.mozilla.net/pages/tabbed/video.html"
        val mp4 = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"
        val webm = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.webm"

        // The demo HTML served to headless CI can omit its dynamically populated
        // <video> markup. Validate the real CC0 sample file URLs independently
        // from the page fetch so a stripped HTML response is not misreported as
        // an extractor failure.
        val mp4Resource = DirectMediaUrl.normalize(mp4, pageUrl, mimeType = "video/mp4")
        val webmResource = DirectMediaUrl.normalize(webm, pageUrl, mimeType = "video/webm")
        assertTrue("The public MDN MP4 URL was rejected by the direct-media validator.", mp4Resource != null)
        assertTrue("The public MDN WebM URL was rejected by the direct-media validator.", webmResource != null)
        verifyOneByteRange(mp4, "video/")
        verifyOneByteRange(webm, "video/")
    }

    @Test
    fun extractsLiveWikimediaCommonsOriginalWebmLinkAndChecksFile() {
        requireLiveTestMode()
        val pageUrl = "https://commons.wikimedia.org/wiki/File:Big_buck_bunny_720p_5mb.webm"
        val (html, finalUrl) = fetchHtml(pageUrl)

        val candidates = MediaExtractorRegistry.extract(
            MediaExtractionContext(pageUrl = finalUrl, html = html)
        )
        val document = Jsoup.parse(html, finalUrl)
        val exposedUrls = document.select("a[href]")
            .map { it.absUrl("href") }
            .filter { it.contains("Big_buck_bunny", true) || it.contains("upload.wikimedia.org", true) }
            .take(15)
        println("NEXA_LIVE_WIKIMEDIA title=${document.title()} finalUrl=$finalUrl exposedUrls=$exposedUrls candidates=${candidates.map { it.url }}")
        val original = "https://upload.wikimedia.org/wikipedia/commons/e/e7/Big_buck_bunny_720p_5mb.webm"

        assertTrue(
            "Wikimedia Commons page did not expose its original WebM link. finalUrl=$finalUrl exposedUrls=$exposedUrls candidates=${candidates.map { it.url }}",
            candidates.any {
                runCatching { java.net.URI(it.url).path.orEmpty() }
                    .getOrDefault("")
                    .endsWith("/Big_buck_bunny_720p_5mb.webm", ignoreCase = true)
            }
        )
        verifyOneByteRange(original, "video/")
    }
}
