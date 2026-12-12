package com.nexa.browser

import okhttp3.OkHttpClient
import okhttp3.Request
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
            .header("User-Agent", "Nexa-Media-Extractor-SmokeTest/0.13")
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.8")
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
    fun extractsLiveMdnCc0Html5VideoSourcesAndChecksDirectFiles() {
        requireLiveTestMode()
        val pageUrl = "https://interactive-examples.mdn.mozilla.net/pages/tabbed/video.html"
        val (html, finalUrl) = fetchHtml(pageUrl)

        val candidates = MediaExtractorRegistry.extract(
            MediaExtractionContext(pageUrl = finalUrl, html = html)
        )
        val mp4 = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"
        val webm = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.webm"

        assertTrue("MDN live page did not expose the MP4 source.", candidates.any { it.url == mp4 })
        assertTrue("MDN live page did not expose the WebM source.", candidates.any { it.url == webm })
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
        val original = "https://upload.wikimedia.org/wikipedia/commons/e/e7/Big_buck_bunny_720p_5mb.webm"

        assertTrue(
            "Wikimedia Commons page did not expose its original WebM link.",
            candidates.any { it.url == original }
        )
        verifyOneByteRange(original, "video/")
    }
}
