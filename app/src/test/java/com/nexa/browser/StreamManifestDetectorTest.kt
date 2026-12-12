package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamManifestDetectorTest {
    private val pageUrl = "https://media.example/watch/episode-2"

    @Test
    fun detectsRelativeHlsAndDashManifestUrls() {
        val hls = StreamManifestDetector.fromUrl(
            rawUrl = "../streams/master.m3u8?token=abc",
            baseUrl = pageUrl
        )
        val dash = StreamManifestDetector.fromUrl(
            rawUrl = "https://cdn.example/video/manifest.mpd?signature=xyz",
            baseUrl = pageUrl
        )

        assertEquals(StreamManifestType.HLS, hls?.type)
        assertEquals("https://media.example/streams/master.m3u8?token=abc", hls?.url)
        assertEquals(StreamManifestType.DASH, dash?.type)
        assertTrue(dash?.url?.contains("manifest.mpd") == true)
    }

    @Test
    fun extractsManifestCandidatesFromHtmlPlayerAndLinks() {
        val html = """
            <html>
              <head><title>Demo episode</title></head>
              <body>
                <video src="/media/main.m3u8"></video>
                <iframe src="https://player.example/embed/episode.mpd"></iframe>
                <a href="/download/master.m3u8?token=1">HLS</a>
                <source src="/media/file.mp4" type="video/mp4">
              </body>
            </html>
        """.trimIndent()

        val results = StreamManifestDetector.extract(pageUrl, html)

        assertEquals(3, results.size)
        assertEquals(setOf(StreamManifestType.HLS, StreamManifestType.DASH), results.map { it.type }.toSet())
        assertTrue(results.any { it.url == "https://media.example/media/main.m3u8" })
        assertTrue(results.any { it.url == "https://player.example/embed/episode.mpd" })
        assertTrue(results.any { it.url == "https://media.example/download/master.m3u8?token=1" })
    }

    @Test
    fun detectsManifestUrlsDeclaredInsideReadableJavaScript() {
        val html = """
            <html><head><title>Script stream</title></head><body>
              <script>
                const master = "https://cdn.example/live/master.m3u8?token=abc123";
                const dash = "/media/episode/manifest.mpd";
                const poster = "/images/poster.jpg";
              </script>
            </body></html>
        """.trimIndent()

        val results = StreamManifestDetector.extract(pageUrl, html)

        assertEquals(2, results.size)
        assertTrue(results.any { it.url == "https://cdn.example/live/master.m3u8?token=abc123" })
        assertTrue(results.any { it.url == "https://media.example/media/episode/manifest.mpd" })
    }

    @Test
    fun capturesPublicManifestUrlFromAnEmbeddedPlayerDocumentReference() {
        val html = """
            <html><head><title>Episode player</title></head><body>
              <iframe src="/embedded/player/master.m3u8?episode=1"></iframe>
              <iframe src="https://player.example/embed/episode.mpd"></iframe>
              <iframe src="https://player.example/embed/page"></iframe>
            </body></html>
        """.trimIndent()

        val results = StreamManifestDetector.extract(pageUrl, html)

        assertEquals(2, results.size)
        assertTrue(results.any { it.url == "https://media.example/embedded/player/master.m3u8?episode=1" })
        assertTrue(results.any { it.url == "https://player.example/embed/episode.mpd" })
    }

    @Test
    fun ignoresDirectFilesBlobDataAndNonHttpUrls() {
        assertNull(StreamManifestDetector.fromUrl("blob:https://media.example/id", pageUrl))
        assertNull(StreamManifestDetector.fromUrl("data:application/vnd.apple.mpegurl,abc", pageUrl))
        assertNull(StreamManifestDetector.fromUrl("https://cdn.example/video.mp4", pageUrl))
        assertNull(StreamManifestDetector.fromUrl("javascript:alert(1)", pageUrl))
    }

    @Test
    fun ignoresStreamingSegmentsAndDoesNotTreatThemAsManifests() {
        listOf("segment.ts", "chunk.m4s", "init.mp4", "key.bin").forEach { file ->
            assertNull(StreamManifestDetector.fromUrl("https://cdn.example/$file", pageUrl))
        }
    }
}
