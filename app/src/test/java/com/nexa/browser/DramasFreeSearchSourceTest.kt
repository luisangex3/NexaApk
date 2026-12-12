package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DramasFreeSearchSourceTest {
    @Test
    fun parsesTitleSynopsisPosterAndEpisodeLinksFromSameDomain() {
        val result = NexaSearchResult(
            title = "Black Clover temporada 1",
            url = "https://www3.dramasfree.com/black-clover-temporada-1/",
            snippet = "Black Clover anime online",
            host = "www3.dramasfree.com"
        )
        val html = """
            <html>
              <head>
                <meta property="og:title" content="Black Clover Temporada 1">
                <meta property="og:description" content="Asta y Yuno compiten por convertirse en Rey Mago.">
                <meta property="og:image" content="https://www3.dramasfree.com/posters/black-clover.jpg">
              </head>
              <body>
                <h1>Black Clover Temporada 1</h1>
                <a href="/black-clover/episodio-1/">Episodio 1</a>
                <a href="/black-clover/episodio-2/">Episodio 2</a>
                <a href="https://other.example/episodio-3/">Episodio 3</a>
                <a href="/privacy/">Política de privacidad</a>
              </body>
            </html>
        """.trimIndent()

        val parsed = DramasFreeSearchSource.parsePage(result, html)

        assertEquals("Black Clover Temporada 1", parsed.title)
        assertTrue(parsed.synopsis.startsWith("Asta y Yuno"))
        assertEquals("https://www3.dramasfree.com/posters/black-clover.jpg", parsed.posterUrl)
        assertEquals(listOf(1, 2), parsed.episodes.map { it.number })
        assertEquals("https://www3.dramasfree.com/black-clover/episodio-1/", parsed.episodes.first().url)
    }

    @Test
    fun usesSearchResultMetadataWhenPageHasNoOpenGraphData() {
        val result = NexaSearchResult(
            title = "Resultado indexado",
            url = "https://www3.dramasfree.com/anime/one-piece/",
            snippet = "Página pública del título",
            host = "www3.dramasfree.com"
        )

        val parsed = DramasFreeSearchSource.parsePage(
            result,
            "<html><head><title>One Piece</title></head><body><h1>One Piece</h1></body></html>"
        )

        assertEquals("One Piece", parsed.title)
        assertEquals("Página pública del título", parsed.synopsis)
        assertTrue(parsed.episodes.isEmpty())
    }
}
