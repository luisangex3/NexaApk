package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicSocialVideoExtractorTest {
    @Test
    fun detectsFacebookDirectVideoExposedByPublicHtml5Player() {
        val html = """
            <html>
              <head>
                <title>Public Facebook clip</title>
                <meta property="og:title" content="Public Facebook clip">
                <meta property="og:image" content="https://cdn.example/thumb.jpg">
              </head>
              <body>
                <video poster="https://cdn.example/thumb.jpg">
                  <source type="video/mp4" src="https://video.example-cdn.net/public/clip.mp4">
                </video>
              </body>
            </html>
        """.trimIndent()

        val files = PublicSocialVideoExtractor().extract(
            MediaExtractionContext(
                pageUrl = "https://www.facebook.com/watch/?v=12345",
                html = html
            )
        )

        assertEquals(1, files.size)
        assertEquals("https://video.example-cdn.net/public/clip.mp4", files.single().url)
        assertTrue(files.single().source.contains("Facebook"))
    }

    @Test
    fun detectsVimeoDirectOpenGraphVideoButNotAnIframeOrManifest() {
        val html = """
            <html>
              <head>
                <meta property="og:title" content="Vimeo public download">
                <meta property="og:video" content="https://cdn.example/vimeo-file.mp4">
                <meta property="og:video:type" content="video/mp4">
              </head>
              <body>
                <iframe src="https://player.example/embed/protected"></iframe>
                <video><source src="https://cdn.example/stream.m3u8" type="application/x-mpegURL"></video>
              </body>
            </html>
        """.trimIndent()

        val files = PublicSocialVideoExtractor().extract(
            MediaExtractionContext(
                pageUrl = "https://vimeo.com/123456",
                html = html
            )
        )

        assertEquals(1, files.size)
        assertEquals("https://cdn.example/vimeo-file.mp4", files.single().url)
        assertTrue(files.single().source.contains("Vimeo"))
    }

    @Test
    fun ignoresNonSupportedHostAndDoesNotResolvePlayerIframes() {
        val html = """
            <html>
              <body>
                <iframe src="https://player.example/video.mp4"></iframe>
              </body>
            </html>
        """.trimIndent()

        assertTrue(
            PublicSocialVideoExtractor().extract(
                MediaExtractionContext("https://example.com/video", html)
            ).isEmpty()
        )
        assertTrue(
            PublicSocialVideoExtractor().extract(
                MediaExtractionContext("https://www.facebook.com/watch/1", html)
            ).isEmpty()
        )
    }
}
