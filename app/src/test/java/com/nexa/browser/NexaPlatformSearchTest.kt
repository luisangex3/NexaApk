package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class NexaPlatformSearchTest {
    @Test
    fun youtubeSearchUsesPublicVideoResultPages() {
        assertEquals(
            "site:youtube.com/watch OR site:youtu.be Solo Leveling trailer",
            NexaPlatformSearch.buildQuery(NexaPlatform.YOUTUBE, "Solo Leveling trailer")
        )
    }

    @Test
    fun facebookSearchUsesPublicWatchAndReelPages() {
        assertEquals(
            "site:facebook.com/watch OR site:facebook.com/reel OR site:fb.watch anime",
            NexaPlatformSearch.buildQuery(NexaPlatform.FACEBOOK, "anime")
        )
    }

    @Test
    fun searchQueryIsTrimmedAndBounded() {
        assertEquals(
            "site:youtube.com/watch OR site:youtu.be Naruto",
            NexaPlatformSearch.buildQuery(NexaPlatform.YOUTUBE, "   Naruto   ")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTooShortSearchTerms() {
        NexaPlatformSearch.buildQuery(NexaPlatform.YOUTUBE, "x")
    }
}
