package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class AnimeRecommendationTest {
    private fun anime(id: Int, title: String, genres: List<String>, score: Int?) = AnimeEntry(
        id = id, title = title, nativeTitle = "", description = "", imageUrl = "",
        format = "TV", episodes = 12, year = 2025, score = score, genres = genres,
        pageUrl = "https://anilist.co/anime/$id"
    )

    @Test
    fun `suggestions prioritize shared genres and exclude current or related titles`() {
        val seed = anime(1, "Seed", listOf("Action", "Fantasy"), 80)
        val lowMatch = anime(2, "Low match", listOf("Romance"), 99)
        val genreMatch = anime(3, "Genre match", listOf("Action"), 75)
        val strongerMatch = anime(4, "Strong match", listOf("Action", "Fantasy"), 90)

        val result = rankAnimeSuggestions(
            seed = seed,
            candidates = listOf(lowMatch, genreMatch, strongerMatch, seed, strongerMatch),
            excludedIds = setOf(3)
        )

        assertEquals(listOf(4, 2), result.map { it.id })
    }

    @Test
    fun `suggestions respect the requested limit`() {
        val seed = anime(1, "Seed", listOf("Action"), 80)
        val candidates = (2..6).map { anime(it, "Anime $it", listOf("Action"), 70 + it) }

        assertEquals(listOf(6, 5), rankAnimeSuggestions(seed, candidates, limit = 2).map { it.id })
    }
}
