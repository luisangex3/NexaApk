package com.nexa.browser

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional integration smoke tests against public sample media files.
 * Enabled in GitHub Actions with NEXA_LIVE_MEDIA_TESTS=true.
 *
 * Validates publicly available media URLs and requests at most one byte of each sample file. No complete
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
        // from dynamic HTML markup so a stripped demo page is not misreported as
        // a direct-media validator failure.
        val mp4Resource = DirectMediaUrl.normalize(mp4, pageUrl, mimeType = "video/mp4")
        val webmResource = DirectMediaUrl.normalize(webm, pageUrl, mimeType = "video/webm")
        assertTrue("The public MDN MP4 URL was rejected by the direct-media validator.", mp4Resource != null)
        assertTrue("The public MDN WebM URL was rejected by the direct-media validator.", webmResource != null)
        verifyOneByteRange(mp4, "video/")
        verifyOneByteRange(webm, "video/")
    }

    @Test
    fun checksLiveWikimediaCommonsOriginalWebmFile() {
        requireLiveTestMode()
        val original = "https://upload.wikimedia.org/wikipedia/commons/e/e7/Big_buck_bunny_720p_5mb.webm"
        val candidate = DirectMediaUrl.normalize(
            rawUrl = original,
            baseUrl = "https://commons.wikimedia.org/",
            mimeType = "video/webm"
        )
        assertTrue("Wikimedia's public WebM file URL was rejected by the direct-media validator.", candidate != null)
        verifyOneByteRange(original, "video/")
    }
}
