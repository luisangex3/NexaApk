package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaExtractorRegistryTest {
    private val pageUrl = "https://media.example/watch/episode-1"

    @Test
    fun extractsHtml5VideoAndQualityLabels() {
        val html = """
            <html>
              <head><title>Episode One</title></head>
              <body>
                <video poster="/images/cover.jpg">
                  <source src="/files/episode-1-720p.mp4" type="video/mp4" label="720p">
                </video>
              </body>
            </html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertEquals(1, results.size)
        assertEquals("https://media.example/files/episode-1-720p.mp4", results.single().url)
        assertEquals("720p", results.single().quality)
        assertEquals("video/mp4", results.single().mimeType)
        assertEquals("Vídeo", results.single().mediaType)
        assertEquals("https://media.example/images/cover.jpg", results.single().thumbnailUrl)
    }

    @Test
    fun extractsDirectOpenGraphMedia() {
        val html = """
            <html><head>
              <meta property="og:title" content="Public short film">
              <meta property="og:video" content="https://cdn.example/video.mp4">
              <meta property="og:video:type" content="video/mp4">
            </head></html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertEquals(1, results.size)
        assertEquals("https://cdn.example/video.mp4", results.single().url)
        assertEquals("Public short film", results.single().displayName)
    }

    @Test
    fun extractsJsonLdContentUrlButNotEmbedPage() {
        val html = """
            <html><head><title>Public video</title></head><body>
              <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "VideoObject",
                  "name": "Public video",
                  "embedUrl": "https://player.example/embed/123",
                  "contentUrl": "https://cdn.example/public-video.webm",
                  "encodingFormat": "video/webm"
                }
              </script>
            </body></html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertEquals(1, results.size)
        assertEquals("https://cdn.example/public-video.webm", results.single().url)
        assertFalse(results.any { it.url.contains("player.example") })
    }

    @Test
    fun readsReadableDirectUrlsFromJavaScriptWithoutExecutingThem() {
        val html = """
            <html><head><title>Public video</title></head><body>
              <script>
                const sources = {
                  file: "https://cdn.example/files/episode.mp4?token=visible",
                  poster: "https://cdn.example/images/poster.jpg",
                  manifest: "https://cdn.example/stream/index.m3u8"
                };
              </script>
            </body></html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertEquals(1, results.size)
        assertTrue(results.single().url.startsWith("https://cdn.example/files/episode.mp4"))
        assertEquals("URL directa en JavaScript", results.single().source)
    }

    @Test
    fun ignoresManifestsSegmentsBlobAndDataUrls() {
        listOf(
            "https://cdn.example/master.m3u8",
            "https://cdn.example/manifest.mpd",
            "https://cdn.example/segment.m4s",
            "https://cdn.example/segment.ts",
            "blob:https://media.example/opaque-id",
            "data:video/mp4;base64,AAAA"
        ).forEach { url ->
            assertFalse(DirectMediaUrl.isDirectMediaUrl(url, pageUrl, "video/mp4"))
        }
    }

    @Test
    fun recognizesExtensionlessDirectFileWhenExactMimeIsProvided() {
        val result = DirectMediaUrl.normalize(
            rawUrl = "https://cdn.example/get?id=abc",
            baseUrl = pageUrl,
            mimeType = "video/mp4"
        )
        assertEquals("mp4", result?.extension)
        assertEquals("video/mp4", result?.mimeType)
    }

    @Test
    fun runtimePublicPlayerCandidatesAreIncluded() {
        val runtime = ExtractedMediaResource(
            url = "https://cdn.example/player/video-1080.mp4",
            mimeType = "video/mp4",
            quality = "1080p",
            source = "JW Player",
            displayName = "Episode 1"
        )
        val results = MediaExtractorRegistry.extract(
            MediaExtractionContext(pageUrl = pageUrl, html = "<html></html>", runtimeCandidates = listOf(runtime))
        )
        assertEquals(1, results.size)
        assertEquals("1080p", results.single().quality)
        assertEquals("JW Player", results.single().source)
    }

    @Test
    fun registryDeduplicatesSameUrl() {
        val html = """
            <html><head>
              <meta property="og:video" content="https://cdn.example/video.mp4">
              <meta property="og:video:type" content="video/mp4">
            </head><body>
              <video src="https://cdn.example/video.mp4"></video>
            </body></html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertEquals(1, results.size)
    }

    @Test
    fun allowsInAppExtractorModulesToRegisterAndUnregister() {
        val custom = object : MediaExtractor {
            override val id = "test_custom_extractor"
            override fun extract(context: MediaExtractionContext) = emptyList<ExtractedMediaResource>()
        }
        assertTrue(MediaExtractorRegistry.register(custom))
        assertTrue(MediaExtractorRegistry.extractorIds().contains(custom.id))
        assertTrue(MediaExtractorRegistry.unregister(custom.id))
        assertFalse(MediaExtractorRegistry.extractorIds().contains(custom.id))
    }

    @Test
    fun rejectsDuplicateBuiltInExtractorIds() {
        val duplicate = object : MediaExtractor {
            override val id = "html5"
            override fun extract(context: MediaExtractionContext) = emptyList<ExtractedMediaResource>()
        }
        assertFalse(MediaExtractorRegistry.register(duplicate))
    }

    @Test
    fun extractsExtensionlessMediaFromExplicitDownloadButton() {
        val html = """
            <html><head>
              <title>Episode one</title>
              <meta property="og:image" content="https://media.example/poster.jpg">
            </head><body>
              <button
                aria-label="Descargar episodio 1"
                data-download-url="/api/download?id=episode-one"
                data-mime-type="video/mp4"
                data-quality="720p">Descargar</button>
            </body></html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertEquals(1, results.size)
        assertEquals("https://media.example/api/download?id=episode-one", results.single().url)
        assertEquals("video/mp4", results.single().mimeType)
        assertEquals("mp4", results.single().extension)
        assertEquals("720p", results.single().quality)
        assertEquals("https://media.example/poster.jpg", results.single().thumbnailUrl)
    }

    @Test
    fun ignoresPlaybackButtonsWithoutAnExplicitDownloadAction() {
        val html = """
            <html><body>
              <button aria-label="Reproducir episodio" data-url="/media/episode.mp4" type="video/mp4">
                Reproducir
              </button>
            </body></html>
        """.trimIndent()

        val results = MediaExtractorRegistry.extract(MediaExtractionContext(pageUrl, html))

        assertTrue(results.isEmpty())
    }

    @Test
    fun reportsTheRegisteredExtractorModules() {
        assertEquals(
            listOf("public_social_video", "runtime_player_api", "html5", "open_graph", "json_ld", "js_literal", "download_attribute", "explicit_download_action"),
            MediaExtractorRegistry.extractorIds()
        )
    }
}
