package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeExternalSourcesTest {
    @Test
    fun includesOnlyTheConfiguredGeneralAudienceSourceLinks() {
        assertEquals(4, AnimeExternalSources.all.size)
        assertTrue(AnimeExternalSources.all.any { it.url.contains("123pelicula.com") })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("321moviesfree.com") })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("123flmsfree.com") })
        assertTrue(AnimeExternalSources.all.any { it.url.contains("dramasfree.com") })
    }

    @Test
    fun excludesSexualizedSourceRequestedSeparately() {
        assertFalse(AnimeExternalSources.all.any { it.url.contains("cuevana4br.com") })
    }
}
