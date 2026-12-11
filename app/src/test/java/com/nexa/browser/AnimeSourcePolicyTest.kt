package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeSourcePolicyTest {
    @Test
    fun acceptsCreativeCommonsLicensesWithoutNonCommercialRestriction() {
        assertTrue(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/licenses/by/4.0/"))
        assertTrue(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/licenses/by/3.0/us/"))
        assertTrue(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/licenses/by-sa/3.0/"))
        assertTrue(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/licenses/by-nd/4.0/"))
        assertTrue(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/publicdomain/zero/1.0/"))
        assertTrue(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/publicdomain/mark/1.0/"))
    }

    @Test
    fun rejectsUnknownOrNonCommercialLicenses() {
        assertFalse(OpenLicenseAnimeSource.isRecognizedOpenLicense(""))
        assertFalse(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://example.com/license"))
        assertFalse(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/licenses/by-nc/4.0/"))
        assertFalse(OpenLicenseAnimeSource.isRecognizedOpenLicense("https://creativecommons.org/licenses/by-nc-sa/4.0/"))
    }

    @Test
    fun extractsEpisodeNumbersOnlyFromExplicitEpisodeMarkers() {
        assertEquals(1, OpenLicenseAnimeSource.parseEpisodeNumber("Solo.Leveling.S01E01.1080p.mp4"))
        assertEquals(12, OpenLicenseAnimeSource.parseEpisodeNumber("Anime_Episode_012.webm"))
        assertEquals(3, OpenLicenseAnimeSource.parseEpisodeNumber("capitulo-03-final.mp4"))
        assertEquals(1, OpenLicenseAnimeSource.parseEpisodeNumber("[SubsPlease] Tokyo Revengers - 01 [1080p].mkv"))
        assertEquals(12, OpenLicenseAnimeSource.parseEpisodeNumber("Anime - 12 [720p].mp4"))
        assertEquals(null, OpenLicenseAnimeSource.parseEpisodeNumber("Anime.2024.1080p.mp4"))
        assertEquals(null, OpenLicenseAnimeSource.parseEpisodeNumber("Anime - 2024 [1080p].mp4"))
    }
}
