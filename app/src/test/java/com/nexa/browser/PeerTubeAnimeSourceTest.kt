package com.nexa.browser

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeerTubeAnimeSourceTest {
    @Test
    fun acceptsOnlyDownloadEnabledDirectVideosWithRecognizedLicense() {
        val json = JSONObject(
            """
            {
              "data": [
                {
                  "uuid": "public-open-short",
                  "url": "https://peertube.example/videos/watch/public-open-short",
                  "name": "Open Anime Episode 03",
                  "downloadEnabled": true,
                  "description": "Released under CC BY-SA 4.0 https://creativecommons.org/licenses/by-sa/4.0/",
                  "licence": { "id": 2, "label": "Attribution - Share Alike" },
                  "account": { "name": "creator", "displayName": "Open Creator" },
                  "files": [
                    {
                      "fileUrl": "https://cdn.example/videos/short-720.mp4",
                      "fileDownloadUrl": "https://cdn.example/download/short-720.mp4",
                      "size": 7000000,
                      "resolution": { "id": 720, "label": "720p" }
                    },
                    {
                      "fileUrl": "https://cdn.example/videos/short-720.m3u8",
                      "fileDownloadUrl": "https://cdn.example/download/short-720.m3u8",
                      "size": 1000,
                      "resolution": { "id": 720, "label": "720p" }
                    }
                  ]
                },
                {
                  "uuid": "disabled-short",
                  "url": "https://peertube.example/videos/watch/disabled-short",
                  "name": "Disabled Download",
                  "downloadEnabled": false,
                  "description": "CC BY-SA https://creativecommons.org/licenses/by-sa/4.0/",
                  "licence": { "id": 2, "label": "Attribution - Share Alike" },
                  "files": [
                    {
                      "fileDownloadUrl": "https://cdn.example/download/disabled.mp4",
                      "size": 100
                    }
                  ]
                },
                {
                  "uuid": "noncommercial-short",
                  "url": "https://peertube.example/videos/watch/noncommercial-short",
                  "name": "Non-commercial",
                  "downloadEnabled": true,
                  "description": "CC BY-NC-SA https://creativecommons.org/licenses/by-nc-sa/4.0/",
                  "licence": { "id": 6, "label": "Attribution - Non Commercial" },
                  "files": [
                    {
                      "fileDownloadUrl": "https://cdn.example/download/noncommercial.mp4",
                      "size": 100
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )

        val files = PeerTubeAnimeSource.parseVideos(json, "https://peertube.example")

        assertEquals(1, files.size)
        assertEquals("https://cdn.example/download/short-720.mp4", files.single().downloadUrl)
        assertEquals("https://creativecommons.org/licenses/by-sa/4.0/", files.single().licenseUrl)
        assertEquals(3, files.single().episodeNumber)
        assertTrue(files.single().attribution.contains("Open Creator"))
        assertEquals(7_000_000L, files.single().sizeBytes)
    }

    @Test
    fun recognizesStandardCreativeCommonsLicenseIdWhenDescriptionHasNoUrl() {
        val json = JSONObject(
            """
            {
              "data": [
                {
                  "uuid": "license-id-only",
                  "url": "https://peertube.example/videos/watch/license-id-only",
                  "name": "Open Anime Episode 04",
                  "downloadEnabled": true,
                  "description": "Open animated short",
                  "licence": { "id": 2, "label": "Attribution - Share Alike" },
                  "account": { "displayName": "Open Creator" },
                  "files": [
                    {
                      "fileDownloadUrl": "https://cdn.example/open-anime-04.webm",
                      "size": 4000000
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )

        val files = PeerTubeAnimeSource.parseVideos(json, "https://peertube.example")

        assertEquals(1, files.size)
        assertEquals("https://creativecommons.org/licenses/by-sa/4.0/", files.single().licenseUrl)
        assertEquals(4, files.single().episodeNumber)
    }

    @Test
    fun rejectsVideosWithoutExplicitCreativeCommonsOrPublicDomainUrl() {
        val json = JSONObject(
            """
            {
              "data": [
                {
                  "uuid": "unknown-license",
                  "url": "https://peertube.example/videos/watch/unknown-license",
                  "name": "Unknown License",
                  "downloadEnabled": true,
                  "description": "Freely shared, no canonical license URL",
                  "licence": { "id": 9, "label": "All Rights Reserved" },
                  "files": [
                    { "fileDownloadUrl": "https://cdn.example/unknown.mp4", "size": 100 }
                  ]
                }
              ]
            }
            """.trimIndent()
        )

        assertTrue(PeerTubeAnimeSource.parseVideos(json, "https://peertube.example").isEmpty())
    }
}
