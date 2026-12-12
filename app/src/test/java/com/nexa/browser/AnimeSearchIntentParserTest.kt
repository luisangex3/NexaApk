package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class AnimeSearchIntentParserTest {
    @Test
    fun parsesAnimeEpisodeSearchInSpanish() {
        val intent = AnimeSearchIntentParser.parse("Naruto capítulo 1")
        assertNotNull(intent)
        assertEquals("Naruto", intent?.title)
        assertEquals(null, intent?.seasonNumber)
        assertEquals(1, intent?.episodeNumber)
    }

    @Test
    fun parsesSeasonAndEpisodeInSpanish() {
        val intent = AnimeSearchIntentParser.parse("Solo Leveling temporada 1 episodio 02")
        assertNotNull(intent)
        assertEquals("Solo Leveling", intent?.title)
        assertEquals(1, intent?.seasonNumber)
        assertEquals(2, intent?.episodeNumber)
    }

    @Test
    fun parsesCompactSeasonEpisodeForms() {
        val sxe = AnimeSearchIntentParser.parse("Dragon Ball S2E03")
        assertEquals("Dragon Ball", sxe?.title)
        assertEquals(2, sxe?.seasonNumber)
        assertEquals(3, sxe?.episodeNumber)

        val compact = AnimeSearchIntentParser.parse("One Piece 1x07")
        assertEquals("One Piece", compact?.title)
        assertEquals(1, compact?.seasonNumber)
        assertEquals(7, compact?.episodeNumber)
    }

    @Test
    fun stripsSeasonWithoutInventingEpisode() {
        val intent = AnimeSearchIntentParser.parse("Naruto temporada 1")
        assertEquals("Naruto", intent?.title)
        assertEquals(1, intent?.seasonNumber)
        assertNull(intent?.episodeNumber)
    }

    @Test
    fun recognizesAccentedSpanishEpisodeLabelsInOpenMediaFiles() {
        assertEquals(1, OpenLicenseAnimeSource.parseEpisodeNumber("Naruto - Capítulo 01.webm"))
    }

    @Test
    fun leavesPlainAnimeTitleUnchanged() {
        assertNull(AnimeSearchIntentParser.parse("Naruto"))
    }
}
