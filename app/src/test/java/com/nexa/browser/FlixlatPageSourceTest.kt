package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlixlatPageSourceTest {
    @Test
    fun readsPublicPageMetadataAndOnlySameSiteEpisodeLinks() {
        val result = NexaSearchResult(
            title = "Black Clover Season 2",
            url = "https://flixlat.com/es/detail/drama/black-clover-season-2/1",
            snippet = "Black Clover",
            host = "flixlat.com"
        )
        val html = """
            <html>
              <head>
                <meta property="og:title" content="Black Clover Season 2">
                <meta property="og:description" content="Asta and Yuno continue their journey.">
                <meta property="og:image" content="https://flixlat.com/posters/black-clover.jpg">
              </head>
              <body>
                <h1>Black Clover Season 2</h1>
                <a href="/es/detail/drama/black-clover-season-2/2">Episodio 2</a>
                <a href="/es/detail/drama/black-clover-season-2/3">Episodio 3</a>
                <a href="https://other.example/episodio-4">Episodio 4</a>
                <a href="/es/privacy/">Privacidad</a>
              </body>
            </html>
        """.trimIndent()

        val parsed = FlixlatPageSource.parsePage(result, html)

        assertEquals("Black Clover Season 2", parsed.title)
        assertTrue(parsed.synopsis.startsWith("Asta and Yuno"))
        assertEquals("https://flixlat.com/posters/black-clover.jpg", parsed.posterUrl)
        assertEquals(listOf(2, 3), parsed.episodes.map { it.number })
        assertTrue(parsed.episodes.all { it.url.startsWith("https://flixlat.com/") })
    }

    @Test
    fun rejectsNonFlixlatPages() {
        val result = NexaSearchResult(
            title = "Other page",
            url = "https://example.com/anime",
            snippet = "Not Flixlat",
            host = "example.com"
        )

        val parsed = FlixlatPageSource.parsePage(result, "<html><h1>Other</h1></html>")

        assertEquals("", parsed.posterUrl)
        assertTrue(parsed.episodes.isEmpty())
    }

    @Test
    fun recognizesDirectFlixlatLinksButNotOtherSites() {
        assertTrue(FlixlatPageSource.isSupportedUrl("https://flixlat.com/es/detail/drama/title/1"))
        assertTrue(!FlixlatPageSource.isSupportedUrl("https://example.com/es/detail/drama/title/1"))
        assertTrue(!FlixlatPageSource.isSupportedUrl("http://flixlat.com/es/detail/drama/title/1"))
    }
}
