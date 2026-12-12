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
    @Test
    fun readsFlixlatSeasonTabsAndSeasonEpisodeCards() {
        val result = NexaSearchResult(
            title = "Black Clover Temporada 2",
            url = "https://flixlat.com/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/1",
            snippet = "Asta y Yuno",
            host = "flixlat.com"
        )
        val html = """
            <html><head>
              <meta property="og:title" content="Black Clover Temporada 2">
              <meta property="og:description" content="Asta y Yuno continúan su historia.">
              <meta property="og:image" content="https://img.flixlat.com/poster.webp">
            </head><body>
              <a href="/es/detail/drama/black-clover-season-1"><span>Temporada 1</span></a>
              <a href="/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/1">
                <img src="https://img.flixlat.com/episode-1.webp" alt="2-1">
              </a>
              <a href="/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/2">
                <img src="https://img.flixlat.com/episode-2.webp" alt="2-2">
              </a>
            </body></html>
        """.trimIndent()

        val parsed = FlixlatPageSource.parsePage(result, html)

        assertEquals(listOf(1), parsed.seasons.map { it.number })
        assertEquals(listOf(1, 2), parsed.episodes.map { it.number })
        assertTrue(parsed.episodes.all { it.seasonNumber == 2 })
        assertEquals("https://img.flixlat.com/episode-1.webp", parsed.episodes.first().thumbnailUrl)
    }

    @Test
    fun readsFlixlatSeasonTabsAndSeasonEpisodeCards() {
        val result = NexaSearchResult(
            title = "Black Clover Temporada 2",
            url = "https://flixlat.com/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/1",
            snippet = "Asta y Yuno",
            host = "flixlat.com"
        )
        val html = """
            <html><head>
              <meta property="og:title" content="Black Clover Temporada 2">
              <meta property="og:description" content="Asta y Yuno continúan su historia.">
              <meta property="og:image" content="https://img.flixlat.com/poster.webp">
            </head><body>
              <a href="/es/detail/drama/black-clover-season-1"><span>Temporada 1</span></a>
              <a href="/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/1">
                <img src="https://img.flixlat.com/episode-1.webp" alt="2-1">
              </a>
              <a href="/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/2">
                <img src="https://img.flixlat.com/episode-2.webp" alt="2-2">
              </a>
            </body></html>
        """.trimIndent()

        val parsed = FlixlatPageSource.parsePage(result, html)

        assertEquals(listOf(1), parsed.seasons.map { it.number })
        assertEquals(listOf(1, 2), parsed.episodes.map { it.number })
        assertTrue(parsed.episodes.all { it.seasonNumber == 2 })
        assertEquals("https://img.flixlat.com/episode-1.webp", parsed.episodes.first().thumbnailUrl)
    }

}
