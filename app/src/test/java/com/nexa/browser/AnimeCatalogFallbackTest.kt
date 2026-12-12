package com.nexa.browser

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeCatalogFallbackTest {
    @Test
    fun parsesKitsuMetadataWithoutTreatingItAsDownloadAvailability() {
        val results = KitsuAnimeCatalogSource.parseSearchResponse(
            JSONObject(
                """
                {
                  "data": [
                    {
                      "id": "7",
                      "attributes": {
                        "canonicalTitle": "Cowboy Bebop",
                        "titles": { "ja_jp": "カウボーイビバップ" },
                        "synopsis": "A space western.",
                        "posterImage": {
                          "large": "https://media.kitsu.io/poster/large.jpg"
                        },
                        "subtype": "TV",
                        "episodeCount": 26,
                        "startDate": "1998-04-03",
                        "averageRating": "82.28"
                      }
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val anime = results.single()
        assertEquals("Cowboy Bebop", anime.title)
        assertEquals("カウボーイビバップ", anime.nativeTitle)
        assertEquals(26, anime.episodes)
        assertEquals(1998, anime.year)
        assertEquals(82, anime.score)
        assertEquals("TV", anime.format)
        assertEquals("Kitsu", anime.catalogSource)
        assertEquals("https://kitsu.io/anime/7", anime.pageUrl)
        assertTrue(anime.id < 0)
    }

    @Test
    fun parsesJikanSearchMetadataAndConvertsScoresToCatalogScale() {
        val results = JikanAnimeCatalogSource.parseSearchResponse(
            JSONObject(
                """
                {
                  "data": [
                    {
                      "mal_id": 21,
                      "url": "https://myanimelist.net/anime/21/One_Piece",
                      "title": "One Piece",
                      "title_english": "One Piece",
                      "title_japanese": "ワンピース",
                      "type": "TV",
                      "episodes": 1000,
                      "score": 8.7,
                      "synopsis": "Pirates search for treasure.",
                      "year": 1999,
                      "images": {
                        "webp": {
                          "large_image_url": "https://cdn.example.test/one-piece.webp"
                        }
                      },
                      "genres": [
                        { "name": "Action" },
                        { "name": "Adventure" }
                      ]
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val anime = results.single()
        assertEquals("One Piece", anime.title)
        assertEquals("ワンピース", anime.nativeTitle)
        assertEquals(1000, anime.episodes)
        assertEquals(1999, anime.year)
        assertEquals(87, anime.score)
        assertEquals(listOf("Action", "Adventure"), anime.genres)
        assertEquals("MyAnimeList (Jikan)", anime.catalogSource)
        assertEquals("https://myanimelist.net/anime/21/One_Piece", anime.pageUrl)
        assertTrue(anime.id < 0)
    }
}
