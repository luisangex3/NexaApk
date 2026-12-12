package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenImagesMediaSourceTest {
    @Test
    fun returnsOnlyDirectVideoWithRecognizedLicenseAndAttribution() {
        val html = """
            <html>
              <head><meta property="og:title" content="Open Animation Short"></head>
              <body>
                <div class="oip_media">
                  <video>
                    <source type="video/mp4; codecs=avc1" src="https://openimages.eu/files/12/animation-short.mp4">
                    <source type="application/x-mpegurl" src="https://openimages.eu/files/12/animation-short.m3u8">
                  </video>
                  <span class="license">
                    <a property="cc:attributionName">Archive Creator</a>
                    licensed under
                    <a rel="license" href="https://creativecommons.org/licenses/by-sa/3.0/">CC BY-SA</a>
                  </span>
                </div>
              </body>
            </html>
        """.trimIndent()

        val files = OpenImagesMediaSource.parseMediaPage(html, "https://openimages.eu/media/123/open-animation")

        assertEquals(1, files.size)
        assertEquals("animation-short.mp4", files.single().fileName)
        assertEquals("https://openimages.eu/files/12/animation-short.mp4", files.single().downloadUrl)
        assertEquals("https://creativecommons.org/licenses/by-sa/3.0/", files.single().licenseUrl)
        assertTrue(files.single().attribution.contains("Archive Creator"))
        assertEquals(-1L, files.single().sizeBytes)
    }

    @Test
    fun rejectsNonCommercialLicenseForAutomaticDownloads() {
        val html = """
            <html>
              <body>
                <div class="license">
                  <a rel="license" href="https://creativecommons.org/licenses/by-nc-sa/3.0/">CC BY-NC-SA</a>
                </div>
                <video><source type="video/mp4" src="https://openimages.eu/files/short.mp4"></video>
              </body>
            </html>
        """.trimIndent()

        assertTrue(OpenImagesMediaSource.parseMediaPage(html, "https://openimages.eu/media/123/short").isEmpty())
    }
}
