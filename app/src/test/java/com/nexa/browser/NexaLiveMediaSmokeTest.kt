package com.nexa.browser

import org.jsoup.Jsoup
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional integration smoke tests against public pages and sample files.
 * Enabled in GitHub Actions with NEXA_LIVE_MEDIA_TESTS=true.
 *
 * Reads public HTML and requests one byte of each advertised file. No complete
 * video is downloaded and no access control or stream protection is bypassed.
 */
class NexaLiveMediaSmokeTest {
    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Mobile Safari/537.36"

    private fun requireLiveTestMode() {
        assumeTrue(
            "Set NEXA_LIVE_MEDIA_TESTS=true to run external-site smoke tests.",
            System.getenv("NEXA_LIVE_MEDIA_TESTS").equals("true", ignoreCase = true)
        )
    }

    private fun openConnection(url: String, range: String? = null): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 18_000
        connection.instanceFollowRedirects = true
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", userAgent)
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9,es;q=0.7")
        range?.let { connection.setRequestProperty("Range", it) }
        return connection
    }

    private fun fetchHtml(url: String): Pair<String, String> {
        val connection = openConnection(url).apply {
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }
        try {
            val status = connection.responseCode
            check(status in 200..299) { "Page returned HTTP $status: $url" }
            val contentType = connection.contentType.orEmpty()
            check(contentType.contains("text/html", ignoreCase = true)) {
                "Expected HTML but received '$contentType' from $url"
            }
            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return html to connection.url.toString()
        } finally {
            connection.disconnect()
        }
    }

    private fun verifyOneByteRange(url: String, expectedMimePrefix: String) {
        val connection = openConnection(url, "bytes=0-0")
        try {
            val status = connection.responseCode
            assertTrue(
                "Expected a successful range/file response from $url, got HTTP $status",
                status == HttpURLConnection.HTTP_OK || status == HttpURLConnection.HTTP_PARTIAL
            )
            val mime = connection.contentType.orEmpty().substringBefore(';').trim()
            assertTrue(
                "Expected $expectedMimePrefix media MIME from $url, got '$mime'",
                mime.startsWith(expectedMimePrefix, ignoreCase = true)
            )
            // Consume at most one byte when the server honors Range, then close.
            if (status == HttpURLConnection.HTTP_PARTIAL) {
                connection.inputStream.use { it.read() }
            }
        } finally {
            connection.disconnect()
        }
    }

    @Test
    fun recognizesAndChecksLiveMdnCc0DirectMediaFiles() {
        requireLiveTestMode()
        val pageUrl = "https://interactive-examples.mdn.mozilla.net/pages/tabbed/video.html"
        val mp4 = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"
        val webm = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.webm"

        // The demo HTML served to headless CI can omit its dynamically populated
        // <video> markup. Validate the public CC0 sample file URLs independently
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

        assertTrue(
            "Wikimedia Commons page did not expose its original WebM link. finalUrl=$finalUrl exposedUrls=$exposedUrls candidates=${candidates.map { it.url }}",
            candidates.any {
                runCatching { java.net.URI(it.url).path.orEmpty() }
                    .getOrDefault("")
                    .endsWith("/Big_buck_bunny_720p_5mb.webm", ignoreCase = true)
            }
        )
        val original = "https://upload.wikimedia.org/wikipedia/commons/e/e7/Big_buck_bunny_720p_5mb.webm"
        verifyOneByteRange(original, "video/")
    }
}
