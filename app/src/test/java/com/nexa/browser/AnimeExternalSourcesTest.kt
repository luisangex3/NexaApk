package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeExternalSourcesTest {
    @Test
    fun includesConfiguredCataloguesAndSuppliedTitlePages() {
        assertEquals(2, AnimeExternalSources.catalogs.size)
        assertEquals(6, AnimeExternalSources.all.size)
        assertTrue(AnimeExternalSources.catalogs.any { it.searchDomain == "video.playspelis.com" })
        assertTrue(AnimeExternalSources.catalogs.any { it.searchDomain == "peliculaplay.com" })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("123pelicula.com") })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("321moviesfree.com") })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("123flmsfree.com") })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("dramasfree.com") })
    }

    @Test
    fun adultFlagAndAgeRatingKeepRestrictedEntriesOutOfGeneralCatalogue() {
        val regularAnime = AnimeEntry(
            id = 1,
            title = "Example anime",
            nativeTitle = "",
            description = "",
            imageUrl = "",
            format = "TV",
            episodes = 12,
            year = 2025,
            score = 80,
            genres = emptyList(),
            pageUrl = "https://anilist.co/anime/1"
        )
        assertTrue(regularAnime.isGeneralAudience())
        assertFalse(regularAnime.copy(isAdult = true).isGeneralAudience())
        assertFalse(regularAnime.copy(contentRating = "R18").isGeneralAudience())
        assertFalse(regularAnime.copy(genres = listOf("ecchi")).isGeneralAudience())
    }
}
