package com.nexa.browser

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WikimediaCommonsAnimeSourceTest {
    @Test
    fun parsesOnlyDirectVideosWithRecognizedOpenLicenses() {
        val root = JSONObject(
            """
            {
              "query": {
                "pages": [
                  {
                    "title": "File:Open Anime Episode 02.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/example/open-anime-02.webm",
                        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Open_Anime_Episode_02.webm",
                        "mime": "video/webm",
                        "size": 123456,
                        "extmetadata": {
                          "LicenseUrl": { "value": "https://creativecommons.org/licenses/by-sa/4.0/" },
                          "LicenseShortName": { "value": "CC BY-SA 4.0" }
                        }
                      }
                    ]
                  },
                  {
                    "title": "File:Restricted Anime Episode 03.mp4",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/example/restricted.mp4",
                        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Restricted_Anime_Episode_03.mp4",
                        "mime": "video/mp4",
                        "size": 200000,
                        "extmetadata": {
                          "LicenseUrl": { "value": "https://creativecommons.org/licenses/by-nc/4.0/" }
                        }
                      }
                    ]
                  },
                  {
                    "title": "File:Anime Poster.jpg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/example/poster.jpg",
                        "mime": "image/jpeg",
                        "size": 50000,
                        "extmetadata": {
                          "LicenseUrl": { "value": "https://creativecommons.org/licenses/by/4.0/" }
                        }
                      }
                    ]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val files = try {
            WikimediaCommonsAnimeSource.parseSearchResponse(root)
        } catch (error: Throwable) {
            error.printStackTrace()
            throw error
        }

        assertEquals(1, files.size)
        assertEquals("Open Anime Episode 02.webm", files.single().fileName)
        assertEquals(2, files.single().episodeNumber)
        assertEquals("video/webm", files.single().mimeType)
        assertEquals("https://creativecommons.org/licenses/by-sa/4.0/", files.single().licenseUrl)
        assertEquals("https://commons.wikimedia.org/wiki/File:Open_Anime_Episode_02.webm", files.single().itemPageUrl)
    }

    @Test
    fun rejectsMissingLicenseAndNonHttpsOriginalUrl() {
        val root = JSONObject(
            """
            {
              "query": {
                "pages": [
                  {
                    "title": "File:No License.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/example/no-license.webm",
                        "mime": "video/webm",
                        "size": 12345,
                        "extmetadata": {}
                      }
                    ]
                  },
                  {
                    "title": "File:Unsafe URL.webm",
                    "imageinfo": [
                      {
                        "url": "http://upload.wikimedia.org/example/unsafe.webm",
                        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Unsafe_URL.webm",
                        "mime": "video/webm",
                        "size": 12345,
                        "extmetadata": {
                          "LicenseUrl": { "value": "https://creativecommons.org/licenses/by/4.0/" }
                        }
                      }
                    ]
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val files = try {
            WikimediaCommonsAnimeSource.parseSearchResponse(root)
        } catch (error: Throwable) {
            error.printStackTrace()
            throw error
        }
        assertTrue(files.isEmpty())
    }
}
