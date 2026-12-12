package com.nexa.browser

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONObject
import org.jsoup.Jsoup

private val AnimeBackground = Color(0xFF08090D)
private val AnimeCard = Color(0xFF191C24)
private val AnimeMuted = Color(0xFFA5AAB6)
private val AnimeBlue = Color(0xFF438BFF)
private val AnimeGreen = Color(0xFF67D5A5)

internal data class AnimeEntry(
    val id: Int,
    val title: String,
    val nativeTitle: String,
    val description: String,
    val imageUrl: String,
    val format: String,
    val episodes: Int?,
    val year: Int?,
    val score: Int?,
    val genres: List<String>,
    val pageUrl: String,
    val catalogSource: String = "AniList",
    val isAdult: Boolean = false,
    val contentRating: String = ""
)

internal fun AnimeEntry.isGeneralAudience(): Boolean {
    if (isAdult) return false
    val rating = contentRating.lowercase(Locale.ROOT)
    val restrictedRatings = listOf("r18", "r-18", "rx", "nc-17", "xxx", "adult")
    if (restrictedRatings.any(rating::contains)) return false
    val restrictedGenres = setOf("adult", "ecchi", "erotica")
    return genres.none { it.trim().lowercase(Locale.ROOT) in restrictedGenres }
}

internal data class AnimeDownloadFile(
    val id: String,
    val itemTitle: String,
    val fileName: String,
    val downloadUrl: String,
    val itemPageUrl: String,
    val licenseUrl: String,
    val sizeBytes: Long,
    val episodeNumber: Int?,
    val mimeType: String,
    val attribution: String = ""
) {
    val displayName: String get() = fileName.substringAfterLast('/')
    val sortableSize: Long get() = sizeBytes.takeIf { it > 0L } ?: Long.MAX_VALUE
}

/** Parsed intent for searches such as "Naruto capítulo 1" or "Solo Leveling S1E2". */
internal data class AnimeSearchIntent(
    val title: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null
)

internal object AnimeSearchIntentParser {
    private val seasonEpisode = Regex(
        """(?i)\b(?:temporada|season)\s*(\d{1,2})\s*(?:[,;:./_-]\s*)?(?:cap[ií]tulo|episodio|episode|ep)\s*0?(\d{1,3})\b"""
    )
    private val seasonCode = Regex("""(?i)\bS(\d{1,2})\s*E(\d{1,3})\b""")
    private val compactSeasonCode = Regex("""(?i)\b(\d{1,2})\s*[x×]\s*(\d{1,3})\b""")
    private val episodeOnly = Regex("""(?i)\b(?:cap[ií]tulo|episodio|episode|ep)\s*0?(\d{1,3})\b""")
    private val seasonOnly = Regex("""(?i)\b(?:temporada|season)\s*(\d{1,2})\b""")

    fun parse(rawQuery: String): AnimeSearchIntent? {
        val query = rawQuery.trim()
        if (query.isBlank()) return null
        seasonEpisode.find(query)?.let { match ->
            return buildIntent(query, match, match.groupValues[1].toIntOrNull(), match.groupValues[2].toIntOrNull())
        }
        seasonCode.find(query)?.let { match ->
            return buildIntent(query, match, match.groupValues[1].toIntOrNull(), match.groupValues[2].toIntOrNull())
        }
        compactSeasonCode.find(query)?.let { match ->
            return buildIntent(query, match, match.groupValues[1].toIntOrNull(), match.groupValues[2].toIntOrNull())
        }
        episodeOnly.find(query)?.let { match ->
            return buildIntent(query, match, null, match.groupValues[1].toIntOrNull())
        }
        seasonOnly.find(query)?.let { match ->
            return buildIntent(query, match, match.groupValues[1].toIntOrNull(), null)
        }
        return null
    }

    private fun buildIntent(query: String, match: MatchResult, season: Int?, episode: Int?): AnimeSearchIntent? {
        val title = query.removeRange(match.range)
            .replace(Regex("""^[\s,;:|/._-]+|[\s,;:|/._-]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (title.length < 2) return null
        if (season != null && season !in 1..99) return null
        if (episode != null && episode !in 1..999) return null
        return AnimeSearchIntent(title, season, episode)
    }
}

internal fun normalizeAnimeSearchTitle(value: String): String =
    value.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]"""), "")

internal fun rankAnimeSuggestions(
    seed: AnimeEntry,
    candidates: List<AnimeEntry>,
    excludedIds: Set<Int> = emptySet(),
    limit: Int = 18
): List<AnimeEntry> = candidates.asSequence()
    .filter { it.id != seed.id && it.id !in excludedIds }
    .distinctBy { it.id }
    .sortedWith(
        compareByDescending<AnimeEntry> { candidate -> candidate.genres.count { it in seed.genres } }
            .thenByDescending { it.score ?: 0 }
    )
    .take(limit.coerceAtLeast(0))
    .toList()

internal object AnimeCatalogRepository {
    private const val ENDPOINT = "https://graphql.anilist.co"

    suspend fun search(title: String): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val graphQl = """
            query SearchAnime(${ '$' }search: String) {
              Page(page: 1, perPage: 30) {
                media(search: ${ '$' }search, type: ANIME, isAdult: false, sort: SEARCH_MATCH) {
                  id
                  title { romaji english native }
                  description(asHtml: false)
                  coverImage { medium large }
                  format
                  episodes
                  seasonYear
                  averageScore
                  genres
                  isAdult
                  siteUrl
                }
              }
            }
        """.trimIndent()

        val payload = JSONObject()
            .put("query", graphQl)
            .put("variables", JSONObject().put("search", title.trim()))
        val body = httpRequest(
            url = ENDPOINT,
            method = "POST",
            requestBody = payload.toString(),
            headers = mapOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Accept" to "application/json",
                "User-Agent" to "NexaAndroid/0.8.0 (anime discovery)"
            )
        )
        val root = JSONObject(body)
        if (root.has("errors")) {
            val message = root.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
            throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "No se pudo consultar el catálogo.")
        }
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
            ?: return@withContext emptyList()
        buildList {
            for (index in 0 until media.length()) {
                val item = media.optJSONObject(index) ?: continue
                val titles = item.optJSONObject("title")
                val displayTitle = titles?.optString("english")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                    ?: titles?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: titles?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: "Anime sin título"
                val nativeTitle = titles?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                val genresArray = item.optJSONArray("genres")
                val genres = buildList {
                    if (genresArray != null) {
                        for (genreIndex in 0 until genresArray.length()) {
                            genresArray.optString(genreIndex)?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                val id = item.optInt("id")
                add(
                    AnimeEntry(
                        id = id,
                        title = displayTitle,
                        nativeTitle = nativeTitle,
                        description = item.optString("description").orEmpty()
                            .replace(Regex("<[^>]*>"), " ")
                            .replace(Regex("\\s+"), " ")
                            .trim(),
                        imageUrl = item.optJSONObject("coverImage")?.let { cover -> cover.optString("medium").ifBlank { cover.optString("large") } }.orEmpty(),
                        format = item.optString("format", "ANIME"),
                        episodes = item.optInt("episodes").takeIf { it > 0 },
                        year = item.optInt("seasonYear").takeIf { it > 0 },
                        score = item.optInt("averageScore").takeIf { it > 0 },
                        genres = genres,
                        pageUrl = item.optString("siteUrl").ifBlank { "https://anilist.co/anime/$id" },
                        isAdult = item.optBoolean("isAdult", false)
                    )
                )
            }
        }
    }

    /**
     * Use AniList first. Kitsu and Jikan are metadata fallbacks only and are queried
     * only when AniList has no matches, keeping network use and rate-limit pressure low.
     */
    suspend fun searchAcrossCatalogs(title: String): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val primary = runCatching { search(title) }
        val primaryItems = primary.getOrDefault(emptyList()).filter { it.isGeneralAudience() }
        if (primaryItems.isNotEmpty()) return@withContext primaryItems

        val (kitsu, jikan) = coroutineScope {
            val kitsuTask = async { runCatching { KitsuAnimeCatalogSource.search(title) } }
            val jikanTask = async { runCatching { JikanAnimeCatalogSource.search(title) } }
            kitsuTask.await() to jikanTask.await()
        }
        if (primary.isFailure && kitsu.isFailure && jikan.isFailure) {
            throw IllegalStateException("No se pudieron consultar AniList, Kitsu ni Jikan. Comprueba tu conexión e inténtalo de nuevo.")
        }
        (kitsu.getOrDefault(emptyList()) + jikan.getOrDefault(emptyList()))
            .filter { it.isGeneralAudience() }
            .distinctBy { it.id }
            .take(30)
    }

    /** Search only domains configured in the Fuentes directory, never arbitrary result hosts. */
    suspend fun searchSourcePages(title: String): List<NexaSearchResult> = coroutineScope {
        val term = title.trim().replace(Regex("\\s+"), " ").take(90)
        if (term.length < 2) return@coroutineScope emptyList()

        val attempts = AnimeExternalSources.catalogs.map { source ->
            async(Dispatchers.IO) {
                val domain = source.searchDomain ?: return@async emptyList()
                runCatching {
                    NexaWebSearch.search("site:$domain \"$term\" anime")
                        .filter { page ->
                            val host = page.host.lowercase(Locale.ROOT).removePrefix("www.")
                            val onSource = host == domain || host.endsWith(".$domain")
                            val text = "${page.title} ${page.snippet}".lowercase(Locale.ROOT)
                            val clearlyRestricted = listOf("hentai", "ecchi", "xxx", "18+", "adult only", "porn").any(text::contains)
                            onSource && !clearlyRestricted
                        }
                        .take(6)
                }.getOrDefault(emptyList())
            }
        }
        attempts.awaitAll().flatten().distinctBy { it.url }.take(12)
    }

    /** Community suggestions for a specific title, ordered by AniList recommendation rating. */
    suspend fun recommendations(animeId: Int): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val graphQl = """
            query AnimeRecommendations(${ '$' }id: Int) {
              Media(id: ${ ' {
                recommendations(page: 1, perPage: 18, sort: RATING_DESC) {
                  nodes {
                    mediaRecommendation {
                      id
                      title { romaji english native }
                      description(asHtml: false)
                      coverImage { medium large }
                      format
                      episodes
                      seasonYear
                      averageScore
                      genres
                      isAdult
                      siteUrl
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val payload = JSONObject().put("query", graphQl).put("variables", JSONObject().put("id", animeId))
        val root = JSONObject(httpRequest(
            url = ENDPOINT,
            method = "POST",
            requestBody = payload.toString(),
            headers = mapOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Accept" to "application/json",
                "User-Agent" to "NexaAndroid/0.8.0 (anime recommendations)"
            )
        ))
        if (root.has("errors")) return@withContext emptyList()
        val nodes = root.optJSONObject("data")?.optJSONObject("Media")
            ?.optJSONObject("recommendations")?.optJSONArray("nodes") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until nodes.length()) {
                val media = nodes.optJSONObject(index)?.optJSONObject("mediaRecommendation") ?: continue
                parseAnimeItem(media)?.let(::add)
            }
        }.distinctBy { it.id }.filter { it.id != animeId && it.isGeneralAudience() }
    }

 }id, type: ANIME, isAdult: false) {
                recommendations(page: 1, perPage: 18, sort: RATING_DESC) {
                  nodes {
                    mediaRecommendation {
                      id
                      title { romaji english native }
                      description(asHtml: false)
                      coverImage { medium large }
                      format
                      episodes
                      seasonYear
                      averageScore
                      genres
                      siteUrl
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val payload = JSONObject().put("query", graphQl).put("variables", JSONObject().put("id", animeId))
        val root = JSONObject(httpRequest(
            url = ENDPOINT,
            method = "POST",
            requestBody = payload.toString(),
            headers = mapOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Accept" to "application/json",
                "User-Agent" to "NexaAndroid/0.8.0 (anime recommendations)"
            )
        ))
        if (root.has("errors")) return@withContext emptyList()
        val nodes = root.optJSONObject("data")?.optJSONObject("Media")
            ?.optJSONObject("recommendations")?.optJSONArray("nodes") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until nodes.length()) {
                val media = nodes.optJSONObject(index)?.optJSONObject("mediaRecommendation") ?: continue
                parseAnimeItem(media)?.let(::add)
            }
        }.distinctBy { it.id }.filter { it.id != animeId }
    }

    /** Trending discovery shelf shown when the user opens the Anime section. */
    suspend fun discoverTrending(): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val graphQl = """
            query NexaTrendingAnime {
              Page(page: 1, perPage: 18) {
                media(type: ANIME, isAdult: false, sort: TRENDING_DESC) {
                  id
                  title { romaji english native }
                  description(asHtml: false)
                  coverImage { medium large }
                  format
                  episodes
                  seasonYear
                  averageScore
                  genres
                  siteUrl
                }
              }
            }
        """.trimIndent()
        val root = JSONObject(httpRequest(
            url = ENDPOINT,
            method = "POST",
            requestBody = JSONObject().put("query", graphQl).toString(),
            headers = mapOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Accept" to "application/json",
                "User-Agent" to "NexaAndroid/0.8.0 (anime discovery)"
            )
        ))
        if (root.has("errors")) throw IllegalStateException("AniList no pudo cargar las tendencias.")
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
            ?: return@withContext emptyList()
        buildList {
            for (index in 0 until media.length()) {
                parseAnimeItem(media.optJSONObject(index) ?: continue)?.let(::add)
            }
        }.distinctBy { it.id }
    }

    /** Popular anime shelf used as a second discovery path, independent from current trends. */
    suspend fun discoverPopular(): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val graphQl = """
            query NexaPopularAnime {
              Page(page: 1, perPage: 18) {
                media(type: ANIME, isAdult: false, sort: POPULARITY_DESC) {
                  id
                  title { romaji english native }
                  description(asHtml: false)
                  coverImage { medium large }
                  format
                  episodes
                  seasonYear
                  averageScore
                  genres
                  siteUrl
                }
              }
            }
        """.trimIndent()
        val root = JSONObject(httpRequest(
            url = ENDPOINT,
            method = "POST",
            requestBody = JSONObject().put("query", graphQl).toString(),
            headers = mapOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Accept" to "application/json",
                "User-Agent" to "NexaAndroid/0.8.0 (popular anime discovery)"
            )
        ))
        if (root.has("errors")) throw IllegalStateException("AniList no pudo cargar los animes populares.")
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
            ?: return@withContext emptyList()
        buildList {
            for (index in 0 until media.length()) {
                parseAnimeItem(media.optJSONObject(index) ?: continue)?.let(::add)
            }
        }.distinctBy { it.id }
    }

    private fun parseAnimeItem(item: JSONObject): AnimeEntry? {
        val id = item.optInt("id")
        if (id <= 0) return null
        val titles = item.optJSONObject("title")
        val title = titles?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
            ?: titles?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
            ?: titles?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }
            ?: return null
        val genresArray = item.optJSONArray("genres")
        val genres = buildList {
            if (genresArray != null) for (index in 0 until genresArray.length()) {
                genresArray.optString(index)?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }
        return AnimeEntry(
            id = id,
            title = title,
            nativeTitle = titles?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
            description = item.optString("description").orEmpty()
                .replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim(),
            imageUrl = item.optJSONObject("coverImage")?.let { cover -> cover.optString("medium").ifBlank { cover.optString("large") } }.orEmpty(),
            format = item.optString("format", "ANIME"),
            episodes = item.optInt("episodes").takeIf { it > 0 },
            year = item.optInt("seasonYear").takeIf { it > 0 },
            score = item.optInt("averageScore").takeIf { it > 0 },
            genres = genres,
            pageUrl = item.optString("siteUrl").ifBlank { "https://anilist.co/anime/$id" },
            isAdult = item.optBoolean("isAdult", false)
        )
    }

    suspend fun relatedSeasons(animeId: Int): List<AnimeEntry> = withContext(Dispatchers.IO) {
        // AniList often links only the next/previous cour directly. Follow one more
        // relation hop so a long franchise can show more than the immediate sequel.
        val firstLevel = fetchSeasonRelations(animeId)
        val secondLevel = coroutineScope {
            firstLevel.map { season ->
                async(Dispatchers.IO) { runCatching { fetchSeasonRelations(season.id) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }
        (firstLevel + secondLevel)
            .asSequence()
            .filter { it.id != animeId && it.format in setOf("TV", "TV_SHORT", "ONA") }
            .distinctBy { it.id }
            .sortedWith(compareBy<AnimeEntry> { it.year ?: 0 }.thenBy { it.id })
            .toList()
    }

    private suspend fun fetchSeasonRelations(animeId: Int): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val graphQl = """
            query RelatedAnime(${'$'}id: Int) {
              Media(id: ${'$'}id, type: ANIME) {
                relations {
                  edges {
                    relationType
                    node {
                      id
                      title { romaji english native }
                      description(asHtml: false)
                      coverImage { medium large }
                      format
                      episodes
                      seasonYear
                      averageScore
                      genres
                      siteUrl
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val payload = JSONObject().put("query", graphQl).put("variables", JSONObject().put("id", animeId))
        val root = JSONObject(httpRequest(
            url = ENDPOINT,
            method = "POST",
            requestBody = payload.toString(),
            headers = mapOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Accept" to "application/json",
                "User-Agent" to "NexaAndroid/0.9.0 (anime season relations)"
            )
        ))
        val edges = root.optJSONObject("data")?.optJSONObject("Media")
            ?.optJSONObject("relations")?.optJSONArray("edges") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until edges.length()) {
                val edge = edges.optJSONObject(index) ?: continue
                if (edge.optString("relationType") !in setOf("PREQUEL", "SEQUEL")) continue
                val item = edge.optJSONObject("node") ?: continue
                val parsed = parseAnimeItem(item) ?: continue
                if (parsed.format in setOf("TV", "TV_SHORT", "ONA")) add(parsed)
            }
        }.distinctBy { it.id }
    }
}

/**
 * Searches Internet Archive for video files whose item metadata declares a recognized
 * Creative Commons / public-domain license. IA itself warns that it cannot guarantee
 * uploader-provided rights metadata, so Nexa always shows the item page and asks the user
 * to review the declared license before enqueueing a file.
 */
/** Common contract for media providers that return only independently downloadable files. */
internal interface AnimeMediaSource {
    val sourceId: String
    suspend fun search(title: String): List<AnimeDownloadFile>
}

internal object OpenLicenseAnimeSource : AnimeMediaSource {
    override val sourceId: String = "internet-archive"
    private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
    private const val USER_AGENT = "NexaAndroid/0.8.0 (open-license media search)"
    private val videoExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv")

    override suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
        val cleaned = title.trim().take(100)
        require(cleaned.length >= 2) { "Escribe un título más largo." }
        val safeQuery = cleaned.replace(Regex("[+\\-!(){}\\[\\]^\\\"~*?:\\\\]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val query = "mediatype:movies AND (title:(\"$safeQuery\") OR subject:(\"$safeQuery\") OR description:(\"$safeQuery\"))"
        val searchUri = Uri.parse(SEARCH_ENDPOINT).buildUpon()
            .appendQueryParameter("q", query)
            .appendQueryParameter("fl[]", "identifier")
            .appendQueryParameter("fl[]", "title")
            .appendQueryParameter("rows", "24")
            .appendQueryParameter("page", "1")
            .appendQueryParameter("output", "json")
            .build()
        val searchJson = JSONObject(httpRequest(searchUri.toString(), headers = mapOf("User-Agent" to USER_AGENT)))
        val docs = searchJson.optJSONObject("response")?.optJSONArray("docs") ?: return@withContext emptyList()
        val identifiers = buildList {
            for (index in 0 until docs.length()) {
                val id = docs.optJSONObject(index)?.optString("identifier").orEmpty()
                if (id.matches(Regex("[A-Za-z0-9._-]{1,120}"))) add(id)
            }
        }.distinct().take(18)

        coroutineScope {
            identifiers.map { identifier ->
                async(Dispatchers.IO) {
                    runCatching { readItemFiles(identifier) }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
                .distinctBy { it.id }
                .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sortableSize }.thenBy { it.fileName })
        }
    }

    private fun readItemFiles(identifier: String): List<AnimeDownloadFile> {
        val json = JSONObject(httpRequest("https://archive.org/metadata/${Uri.encode(identifier)}", headers = mapOf("User-Agent" to USER_AGENT)))
        val metadata = json.optJSONObject("metadata") ?: return emptyList()
        val license = metadata.optString("licenseurl").trim()
        if (!isRecognizedOpenLicense(license)) return emptyList()

        val itemTitle = metadata.optString("title").ifBlank { identifier }
        val files = json.optJSONArray("files") ?: return emptyList()
        return buildList {
            for (index in 0 until files.length()) {
                val file = files.optJSONObject(index) ?: continue
                val fileName = file.optString("name")
                val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (extension !in videoExtensions) continue
                // Prefer original uploads. Derivatives are skipped so a generated preview is
                // not mistaken for the source file.
                val source = file.optString("source")
                if (source.isNotBlank() && source != "original") continue
                if (file.optString("private") == "true" || fileName.contains("/")) continue
                val size = file.optString("size").toLongOrNull() ?: 0L
                if (size <= 0L) continue
                val encodedName = Uri.encode(fileName)
                val downloadUrl = "https://archive.org/download/${Uri.encode(identifier)}/$encodedName"
                val pageUrl = "https://archive.org/details/${Uri.encode(identifier)}"
                add(
                    AnimeDownloadFile(
                        id = "$identifier:$fileName",
                        itemTitle = itemTitle,
                        fileName = fileName,
                        downloadUrl = downloadUrl,
                        itemPageUrl = pageUrl,
                        licenseUrl = license,
                        sizeBytes = size,
                        episodeNumber = parseEpisodeNumber(fileName),
                        mimeType = when (extension) {
                            "mp4", "m4v", "mov" -> "video/mp4"
                            "webm" -> "video/webm"
                            "ogv" -> "video/ogg"
                            "mkv" -> "video/x-matroska"
                            else -> "application/octet-stream"
                        }
                    )
                )
            }
        }
    }

    internal fun isRecognizedOpenLicense(url: String): Boolean {
        val normalized = url.trim().lowercase(Locale.ROOT)
        if (Regex("^https://(?:www\\.)?creativecommons\\.org/licenses/(by|by-sa|by-nd)/[0-9.]+(?:/[a-z-]+)?/?(?:deed\\.[a-z-]+)?$").matches(normalized)) return true
        return normalized.matches(Regex("https://(?:www\\.)?creativecommons\\.org/publicdomain/(zero/1\\.0|mark/1\\.0)/?"))
    }

    internal fun parseEpisodeNumber(fileName: String): Int? {
        val explicitPatterns = listOf(
            Regex("(?i)(?:s\\d{1,2}e|episode|episodio|ep|cap[ií]tulo|cap)[ ._-]*0?(\\d{1,3})(?!\\d)"),
            Regex("(?i)(?:^|[ ._-])0?(\\d{1,3})[ ._-]*(?:episode|episodio|ep)(?:[ ._-]|$)")
        )
        val explicit = explicitPatterns.firstNotNullOfOrNull { regex ->
            regex.find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        if (explicit != null) return explicit.takeIf { it in 1..999 }

        // Common anime release names: "[Group] Title - 01 [1080p].mkv".
        val fansubNumber = Regex("(?i)\\s[-–]\\s*0?(\\d{1,3})(?=\\s*(?:\\[|\\(|\\.|$))")
            .find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return fansubNumber?.takeIf { it in 1..99 && it !in 1900..2099 }
    }
}

/**
 * Wikimedia Commons video search. Only original video files with an explicitly
 * recognized CC BY / BY-SA / BY-ND or public-domain license are returned.
 * The Commons description page is retained so users can review attribution and terms.
 */
internal object WikimediaCommonsAnimeSource : AnimeMediaSource {
    override val sourceId: String = "wikimedia-commons"
    private const val ENDPOINT = "https://commons.wikimedia.org/w/api.php"
    private const val USER_AGENT =
        "NexaAndroid/0.16.0 (Wikimedia Commons search; https://github.com/luisangex3/NexaApk)"
    private val videoExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv")

    override suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
        val cleaned = title.trim().take(100)
        require(cleaned.length >= 2) { "Escribe un título más largo." }
        val uri = Uri.parse(ENDPOINT).buildUpon()
            .appendQueryParameter("action", "query")
            .appendQueryParameter("generator", "search")
            .appendQueryParameter("gsrnamespace", "6")
            .appendQueryParameter("gsrsearch", "filetype:video $cleaned")
            .appendQueryParameter("gsrlimit", "20")
            .appendQueryParameter("prop", "imageinfo")
            .appendQueryParameter("iiprop", "url|mime|size|extmetadata")
            .appendQueryParameter("iiextmetadatafilter", "LicenseShortName|LicenseUrl|Artist|Credit")
            .appendQueryParameter("format", "json")
            .appendQueryParameter("formatversion", "2")
            .build()
        val root = JSONObject(httpRequest(
            uri.toString(),
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to USER_AGENT
            )
        ))
        parseSearchResponse(root)
    }

    internal fun parseSearchResponse(root: JSONObject): List<AnimeDownloadFile> {
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return buildList {
            for (index in 0 until pages.length()) {
                val page = pages.optJSONObject(index) ?: continue
                val fileName = page.optString("title").removePrefix("File:")
                if (fileName.isBlank()) continue
                val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (extension !in videoExtensions) continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = info.optString("mime").lowercase(Locale.ROOT)
                if (!mime.startsWith("video/")) continue
                val extMetadata = info.optJSONObject("extmetadata") ?: continue
                val licenseUrl = extMetadata.optJSONObject("LicenseUrl")?.optString("value").orEmpty().trim()
                if (!OpenLicenseAnimeSource.isRecognizedOpenLicense(licenseUrl)) continue
                val downloadUrl = info.optString("url").trim()
                if (!downloadUrl.startsWith("https://", ignoreCase = true)) continue
                val host = downloadUrl.substringAfter("https://", "").substringBefore('/').substringBefore(':')
                if (host.isBlank() || host.any { !(it.isLetterOrDigit() || it == '.' || it == '-') }) continue
                val size = info.optLong("size", 0L)
                if (size <= 0L) continue
                val encodedFileName = fileName
                    .replace(" ", "_")
                    .replace(":", "%3A")
                    .replace("#", "%23")
                    .replace("?", "%3F")
                val pageUrl = info.optString("descriptionurl").takeIf { it.startsWith("https://") }
                    ?: "https://commons.wikimedia.org/wiki/File:$encodedFileName"
                add(
                    AnimeDownloadFile(
                        id = "commons:$fileName",
                        itemTitle = fileName,
                        fileName = fileName,
                        downloadUrl = downloadUrl,
                        itemPageUrl = pageUrl,
                        licenseUrl = licenseUrl,
                        sizeBytes = size,
                        episodeNumber = OpenLicenseAnimeSource.parseEpisodeNumber(fileName),
                        mimeType = mime
                    )
                )
            }
        }.distinctBy { it.id }
            .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sortableSize })
    }
}

/**
 * PeerTube search adapter. It only accepts public results that explicitly set
 * downloadEnabled=true, include a recognized CC/PD license URL in their public
 * description, and expose direct MP4/WebM/Ogg files through the API.
 *
 * PeerTube is federated: each instance may enable or disable global search.
 */
internal object PeerTubeAnimeSource : AnimeMediaSource {
    override val sourceId: String = "peertube-open-downloads"
    private val instances = listOf(
        "https://peertube.cpy.re",
        "https://peer.tube",
        "https://framatube.org"
    )
    private const val USER_AGENT =
        "NexaAndroid/0.18.0 (PeerTube public licensed media search; https://github.com/luisangex3/NexaApk)"
    private val directExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov")

    override suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
        val cleaned = title.trim().take(100)
        require(cleaned.length >= 2) { "Escribe un título más largo." }
        coroutineScope {
            instances.map { base ->
                async(Dispatchers.IO) {
                    runCatching {
                        val uri = Uri.parse("$base/api/v1/search/videos").buildUpon()
                            .appendQueryParameter("search", cleaned)
                            .appendQueryParameter("count", "20")
                            .appendQueryParameter("sort", "-match")
                            .appendQueryParameter("nsfw", "false")
                            .build()
                        val json = JSONObject(httpRequest(
                            uri.toString(),
                            headers = mapOf(
                                "Accept" to "application/json",
                                "User-Agent" to USER_AGENT
                            )
                        ))
                        parseVideos(json, base)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
                .distinctBy { it.id }
                .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sortableSize })
                .take(60)
        }
    }

    internal fun parseVideos(root: JSONObject, instanceBaseUrl: String): List<AnimeDownloadFile> {
        val videos = root.optJSONArray("data") ?: return emptyList()
        val base = runCatching { java.net.URI(instanceBaseUrl) }.getOrNull() ?: return emptyList()
        return buildList {
            for (index in 0 until videos.length()) {
                val video = videos.optJSONObject(index) ?: continue
                if (!video.optBoolean("downloadEnabled", false)) continue

                val license = video.optJSONObject("licence")
                val licenseLabel = license?.optString("label").orEmpty()
                val description = video.optString("description").take(20_000)
                val descriptionLicenseUrl = Regex(
                    """https?://(?:www\.)?creativecommons\.org/(?:licenses/(?:by|by-sa|by-nd)/[0-9.]+(?:/[a-z-]+)?|publicdomain/(?:zero/1\.0|mark/1\.0))/?""",
                    RegexOption.IGNORE_CASE
                ).find(description)?.value.orEmpty()
                // PeerTube's official licence IDs from /api/v1/videos/licences:
                // 1=CC BY, 2=CC BY-SA, 3=CC BY-ND, 7=CC0, 8=Public Domain Mark.
                // NonCommercial (4-6) and All Rights Reserved (9) are excluded.
                val licenseUrl = descriptionLicenseUrl.ifBlank {
                    when (license?.optInt("id", -1)) {
                        1 -> "https://creativecommons.org/licenses/by/4.0/"
                        2 -> "https://creativecommons.org/licenses/by-sa/4.0/"
                        3 -> "https://creativecommons.org/licenses/by-nd/4.0/"
                        7 -> "https://creativecommons.org/publicdomain/zero/1.0/"
                        8 -> "https://creativecommons.org/publicdomain/mark/1.0/"
                        else -> ""
                    }
                }
                if (!OpenLicenseAnimeSource.isRecognizedOpenLicense(licenseUrl)) continue

                val pageUrl = video.optString("url").takeIf { it.startsWith("https://") }
                    ?: run {
                        val uuid = video.optString("uuid")
                        if (uuid.isBlank()) "" else "${base.scheme}://${base.host}/videos/watch/$uuid"
                    }
                if (pageUrl.isBlank()) continue

                val videoTitle = video.optString("name").ifBlank { "PeerTube video" }
                val account = video.optJSONObject("account")?.optString("displayName")
                    ?.ifBlank { video.optJSONObject("account")?.optString("name").orEmpty() }.orEmpty()
                val files = video.optJSONArray("files") ?: continue
                for (fileIndex in 0 until files.length()) {
                    val file = files.optJSONObject(fileIndex) ?: continue
                    val downloadUrl = file.optString("fileDownloadUrl")
                        .ifBlank { file.optString("fileUrl") }
                    if (!downloadUrl.startsWith("https://", true)) continue
                    val parsed = runCatching { java.net.URI(downloadUrl) }.getOrNull() ?: continue
                    if (!parsed.scheme.equals("https", true) || parsed.host.isNullOrBlank()) continue
                    val extension = parsed.path.orEmpty().substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (extension !in directExtensions) continue
                    val mime = when (extension) {
                        "mp4", "m4v", "mov" -> "video/mp4"
                        "webm" -> "video/webm"
                        "ogv" -> "video/ogg"
                        else -> continue
                    }
                    val size = file.optLong("size", -1L).takeIf { it > 0L } ?: -1L
                    val resolution = file.optJSONObject("resolution")?.optString("label").orEmpty()
                    val name = videoTitle + (if (resolution.isNotBlank()) " $resolution" else "") + ".$extension"
                    add(
                        AnimeDownloadFile(
                            id = "peertube:${base.host}:${video.optString("uuid")}:$name",
                            itemTitle = videoTitle,
                            fileName = name,
                            downloadUrl = downloadUrl,
                            itemPageUrl = pageUrl,
                            licenseUrl = licenseUrl,
                            sizeBytes = size,
                            episodeNumber = OpenLicenseAnimeSource.parseEpisodeNumber(videoTitle),
                            mimeType = mime,
                            attribution = buildString {
                                if (account.isNotBlank()) append("Autor: $account · ")
                                if (licenseLabel.isNotBlank()) append(licenseLabel)
                                else append(licenseUrl.substringAfter("creativecommons.org/"))
                            }
                        )
                    )
                }
            }
        }.distinctBy { it.id }
            .sortedBy { it.sortableSize }
    }
}

/** Combines only providers that expose an open-license downloadable original file. */
/**
 * Open Images exposes media items with Creative Commons licenses and direct HTML5
 * download sources. Search results are used only to find item pages; each page is
 * re-checked for a recognized license before a direct MP4/WebM/Ogg source is returned.
 */
internal object OpenImagesMediaSource : AnimeMediaSource {
    override val sourceId: String = "open-images"
    private const val USER_AGENT = "NexaAndroid/0.18.0 (Open Images archive search; https://github.com/luisangex3/NexaApk)"
    private val allowedExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov")

    override suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
        val cleaned = title.trim().take(100)
        require(cleaned.length >= 2) { "Escribe un título más largo." }
        val searchTerms = listOf(
            "site:openimages.eu/media $cleaned",
            "site:openbeelden.nl/media $cleaned"
        )
        val pages = coroutineScope {
            searchTerms.map { term ->
                async(Dispatchers.IO) { runCatching { NexaWebSearch.search(term) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }.filter { result ->
            val host = result.host.lowercase(Locale.ROOT)
            host == "openimages.eu" || host.endsWith(".openimages.eu") ||
                host == "openbeelden.nl" || host.endsWith(".openbeelden.nl")
        }.distinctBy { it.url }.take(12)

        coroutineScope {
            pages.map { page ->
                async(Dispatchers.IO) {
                    runCatching {
                        val html = httpRequest(page.url, headers = mapOf(
                            "User-Agent" to USER_AGENT,
                            "Accept" to "text/html,application/xhtml+xml"
                        ))
                        parseMediaPage(html, page.url)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
                .distinctBy { it.id }
                .sortedBy { it.sortableSize }
        }
    }

    internal fun parseMediaPage(html: String, pageUrl: String): List<AnimeDownloadFile> {
        if (html.isBlank()) return emptyList()
        val document = Jsoup.parse(html, pageUrl)
        val licenseBlock = document.selectFirst(".license, [class*=license]")
        val licenseUrl = licenseBlock?.selectFirst("a[rel=license]")?.absUrl("href")
            ?: document.selectFirst("a[rel=license]")?.absUrl("href").orEmpty()
        if (!OpenLicenseAnimeSource.isRecognizedOpenLicense(licenseUrl)) return emptyList()

        val itemTitle = document.selectFirst("meta[property=og:title]")?.attr("content")
            ?.takeIf { it.isNotBlank() } ?: document.title().ifBlank { "Open Images video" }
        val attribution = licenseBlock?.text().orEmpty()
        val output = LinkedHashMap<String, AnimeDownloadFile>()
        document.select("video source[src]").forEach { source ->
            val url = source.absUrl("src")
            if (!url.startsWith("https://", true)) return@forEach
            val sourceUri = runCatching { java.net.URI(url) }.getOrNull() ?: return@forEach
            val mime = source.attr("type").substringBefore(';').trim().lowercase(Locale.ROOT)
            val ext = sourceUri.path.orEmpty().substringAfterLast('/', "").substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in allowedExtensions || !mime.startsWith("video/")) return@forEach
            val fileName = sourceUri.path.orEmpty().substringAfterLast('/').ifBlank { "$itemTitle.$ext" }
            val itemId = runCatching { java.net.URI(pageUrl).path.orEmpty().substringAfterLast('/') }.getOrDefault("")
            output.putIfAbsent(
                url,
                AnimeDownloadFile(
                    id = "open-images:$itemId:$fileName",
                    itemTitle = itemTitle,
                    fileName = fileName,
                    downloadUrl = url,
                    itemPageUrl = pageUrl,
                    licenseUrl = licenseUrl,
                    sizeBytes = -1L,
                    episodeNumber = OpenLicenseAnimeSource.parseEpisodeNumber(fileName),
                    mimeType = mime,
                    attribution = attribution
                )
            )
        }
        return output.values.toList()
    }
}

internal object AuthorizedAnimeMediaRepository {
    private val sources: List<AnimeMediaSource> = listOf(
        OpenLicenseAnimeSource,
        WikimediaCommonsAnimeSource,
        OpenImagesMediaSource,
        PeerTubeAnimeSource
    )

    suspend fun search(title: String): List<AnimeDownloadFile> = coroutineScope {
        val attempts = sources.map { source ->
            async { runCatching { source.search(title) } }
        }.map { it.await() }
        if (attempts.all { it.isFailure }) {
            throw IllegalStateException(
                "No se pudieron consultar las fuentes abiertas. Comprueba tu conexión e inténtalo de nuevo."
            )
        }
        attempts.flatMap { it.getOrDefault(emptyList()) }
            .distinctBy { it.id }
            .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sortableSize })
    }
}

internal object AnimeProviderLinks {
    fun justWatch(title: String, country: String = Locale.getDefault().country): String {
        val region = country.lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-z]{2}")) } ?: "us"
        return "https://www.justwatch.com/$region/search?q=${Uri.encode(title)}"
    }

    fun crunchyroll(title: String): String = "https://www.crunchyroll.com/search?q=${Uri.encode(title)}"

    /** Library of Congress search page; item-level rights and reuse terms must be checked. */
    fun libraryOfCongressAnimation(title: String): String =
        "https://www.loc.gov/search/?q=${Uri.encode("$title animation film")}"

    /** NFAJ streams early Japanese animation; its site prohibits unauthorized copying. */
    const val japaneseAnimatedFilmClassics: String = "https://animation.filmarchives.jp/en/"

    /** Open Images provides audiovisual material under item-specific CC or public-domain terms. */
    const val openImagesArchive: String = "https://www.openimages.eu/media.en"
}

/**
 * Public Kitsu anime catalogue. This provider supplies descriptive metadata only;
 * it does not grant rights to download or redistribute video.
 */
internal object KitsuAnimeCatalogSource {
    private const val ENDPOINT = "https://kitsu.io/api/edge/anime"
    private const val USER_AGENT = "NexaAndroid/0.15.0 (anime catalogue fallback)"

    suspend fun search(title: String): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val query = title.trim().take(100)
        require(query.length >= 2) { "Escribe un título más largo." }
        val uri = Uri.parse(ENDPOINT).buildUpon()
            .appendQueryParameter("filter[text]", query)
            .appendQueryParameter("page[limit]", "20")
            .appendQueryParameter("fields[anime]", "canonicalTitle,titles,synopsis,posterImage,subtype,episodeCount,startDate,averageRating,ageRating")
            .build()
        val root = JSONObject(httpRequest(
            uri.toString(),
            headers = mapOf(
                "Accept" to "application/vnd.api+json",
                "User-Agent" to USER_AGENT
            )
        ))
        parseSearchResponse(root)
    }

    internal fun parseSearchResponse(root: JSONObject): List<AnimeEntry> {
        val data = root.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val attributes = item.optJSONObject("attributes") ?: continue
                val externalId = item.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: continue
                val rawId = externalId.toIntOrNull() ?: externalId.hashCode().let {
                    if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it)
                }
                val id = -(1 + rawId.coerceAtMost(99_999_999))
                val titles = attributes.optJSONObject("titles")
                val title = attributes.optString("canonicalTitle")
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: titles?.optString("en")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: titles?.optString("en_jp")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: continue
                val nativeTitle = titles?.optString("ja_jp")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                    .orEmpty()
                val poster = attributes.optJSONObject("posterImage")
                val subtype = attributes.optString("subtype", "ANIME").uppercase(Locale.ROOT)
                val score = attributes.optString("averageRating").toDoubleOrNull()
                    ?.toInt()?.takeIf { it in 1..100 }
                val contentRating = attributes.optString("ageRating").takeUnless { it == "null" }.orEmpty()
                add(
                    AnimeEntry(
                        id = id,
                        title = title,
                        nativeTitle = nativeTitle,
                        description = attributes.optString("synopsis").takeUnless { it == "null" }.orEmpty(),
                        imageUrl = poster?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }
                            ?: poster?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
                            ?: poster?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                        format = when (subtype) {
                            "TV" -> "TV"
                            "MOVIE" -> "MOVIE"
                            "ONA" -> "ONA"
                            "OVA" -> "OVA"
                            "SPECIAL" -> "SPECIAL"
                            else -> subtype
                        },
                        episodes = attributes.optInt("episodeCount").takeIf { it > 0 },
                        year = attributes.optString("startDate").take(4).toIntOrNull(),
                        score = score,
                        genres = emptyList(),
                        pageUrl = "https://kitsu.io/anime/$externalId",
                        catalogSource = "Kitsu",
                        isAdult = contentRating.contains("18", true) || contentRating.equals("R", true),
                        contentRating = contentRating
                    )
                )
            }
        }.distinctBy { it.id }.filter { it.isGeneralAudience() }
    }
}

/**
 * Jikan is an unofficial MyAnimeList data API. It is used only as a metadata fallback.
 * Search runs at most once per user query and only when AniList has no matching titles.
 */
internal object JikanAnimeCatalogSource {
    private const val ENDPOINT = "https://api.jikan.moe/v4/anime"
    private const val USER_AGENT = "NexaAndroid/0.15.0 (anime catalogue fallback)"

    suspend fun search(title: String): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val query = title.trim().take(100)
        require(query.length >= 2) { "Escribe un título más largo." }
        val uri = Uri.parse(ENDPOINT).buildUpon()
            .appendQueryParameter("q", query)
            .appendQueryParameter("limit", "20")
            .appendQueryParameter("sfw", "true")
            .build()
        val root = JSONObject(httpRequest(
            uri.toString(),
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to USER_AGENT
            )
        ))
        parseSearchResponse(root)
    }

    internal fun parseSearchResponse(root: JSONObject): List<AnimeEntry> {
        val data = root.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val malId = item.optInt("mal_id")
                if (malId <= 0) continue
                val titles = listOf(
                    item.optString("title_english"),
                    item.optString("title"),
                    item.optString("title_japanese")
                ).firstOrNull { it.isNotBlank() && it != "null" } ?: continue
                val images = item.optJSONObject("images")
                val webp = images?.optJSONObject("webp")
                val jpg = images?.optJSONObject("jpg")
                val genresArray = item.optJSONArray("genres")
                val genres = buildList {
                    if (genresArray != null) for (genreIndex in 0 until genresArray.length()) {
                        genresArray.optJSONObject(genreIndex)?.optString("name")
                            ?.takeIf { it.isNotBlank() && it != "null" }?.let(::add)
                    }
                }
                val fromYear = item.optJSONObject("aired")?.optJSONObject("prop")
                    ?.optJSONObject("from")?.optInt("year")?.takeIf { it > 0 }
                val score = (item.optDouble("score", 0.0) * 10.0).toInt().takeIf { it in 1..100 }
                val rawType = item.optString("type", "ANIME").uppercase(Locale.ROOT)
                val contentRating = item.optString("rating").takeUnless { it == "null" }.orEmpty()
                add(
                    AnimeEntry(
                        id = -(100_000_000 + malId.coerceAtMost(1_000_000_000)),
                        title = titles,
                        nativeTitle = item.optString("title_japanese").takeUnless { it == "null" }.orEmpty(),
                        description = item.optString("synopsis").takeUnless { it == "null" }.orEmpty(),
                        imageUrl = webp?.optString("large_image_url")?.takeIf { it.isNotBlank() && it != "null" }
                            ?: jpg?.optString("large_image_url")?.takeIf { it.isNotBlank() && it != "null" }
                            ?: jpg?.optString("image_url")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                        format = when (rawType) {
                            "TV" -> "TV"
                            "MOVIE" -> "MOVIE"
                            "OVA" -> "OVA"
                            "ONA" -> "ONA"
                            "SPECIAL" -> "SPECIAL"
                            else -> rawType
                        },
                        episodes = item.optInt("episodes").takeIf { it > 0 },
                        year = item.optInt("year").takeIf { it > 0 } ?: fromYear,
                        score = score,
                        genres = genres,
                        pageUrl = item.optString("url").takeIf { it.startsWith("https://") }
                            ?: "https://myanimelist.net/anime/$malId",
                        catalogSource = "MyAnimeList (Jikan)",
                        isAdult = contentRating.contains("R18", true) || contentRating.contains("Rx", true),
                        contentRating = contentRating
                    )
                )
            }
        }.distinctBy { it.id }.filter { it.isGeneralAudience() }
    }
}

private fun httpRequest(
    url: String,
    method: String = "GET",
    requestBody: String? = null,
    headers: Map<String, String> = emptyMap()
): String {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 12_000
        readTimeout = 20_000
        instanceFollowRedirects = true
        headers.forEach { (key, value) -> setRequestProperty(key, value) }
        if (requestBody != null) doOutput = true
    }
    try {
        if (requestBody != null) {
            connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
        }.orEmpty()
        if (code !in 200..299) throw IllegalStateException("El servicio respondió HTTP $code.")
        return body
    } finally {
        connection.disconnect()
    }
}

@Composable
internal fun AnimeSearchScreen(
    initialQuery: String = "",
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
    onDownloadFile: (AnimeEntry, AnimeDownloadFile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Para ti") }
    var selectedAnime by remember { mutableStateOf<AnimeEntry?>(null) }
    var showDownloadDetail by remember { mutableStateOf(false) }
    var relatedSeasons by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var relatedRecommendations by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var popularAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf("") }
    var sourceFiles by remember { mutableStateOf(emptyList<AnimeDownloadFile>()) }
    var webPages by remember { mutableStateOf(emptyList<NexaSearchResult>()) }
    var loadingSources by remember { mutableStateOf(false) }
    var sourceError by remember { mutableStateOf("") }
    var selectedFileIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var rightsConfirmed by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf("") }
    var requestedEpisodeNumber by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val historyContext = LocalContext.current

    suspend fun loadDiscovery() {
        discoveryLoading = true
        discoveryError = ""
        val (trendingResult, popularResult) = coroutineScope {
            val trendingTask = async { runCatching { AnimeCatalogRepository.discoverTrending() } }
            val popularTask = async { runCatching { AnimeCatalogRepository.discoverPopular() } }
            trendingTask.await() to popularTask.await()
        }
        discoveryAnime = trendingResult.getOrDefault(emptyList())
        popularAnime = popularResult.getOrDefault(emptyList()).filterNot { popular -> discoveryAnime.any { it.id == popular.id } }
        if (discoveryAnime.isEmpty() && popularAnime.isEmpty()) {
            discoveryError = trendingResult.exceptionOrNull()?.localizedMessage
                ?: popularResult.exceptionOrNull()?.localizedMessage
                ?: "No se pudieron cargar las recomendaciones."
        }
        discoveryLoading = false
    }

    LaunchedEffect(Unit) {
        if (discoveryAnime.isEmpty() && popularAnime.isEmpty()) loadDiscovery()
    }

    fun searchAnime(rawQuery: String = query) {
        val term = rawQuery.trim()
        if (term.length < 2 || loading) return
        SearchHistoryStore.record(historyContext, term)
        scope.launch {
            loading = true
            error = ""
            submittedQuery = term
            selectedAnime = null
            showDownloadDetail = false
            requestedEpisodeNumber = null
            try {
                val intent = AnimeSearchIntentParser.parse(term)
                val catalogQuery = intent?.title ?: term
                val found = AnimeCatalogRepository.searchAcrossCatalogs(catalogQuery)
                results = found

                val episodeNumber = intent?.episodeNumber
                if (episodeNumber != null && found.isNotEmpty()) {
                    val normalizedQuery = normalizeAnimeSearchTitle(catalogQuery)
                    val selected = found.maxByOrNull { anime ->
                        val candidate = normalizeAnimeSearchTitle(anime.title)
                        when {
                            candidate == normalizedQuery -> 100
                            candidate.startsWith(normalizedQuery) -> 80
                            normalizedQuery.startsWith(candidate) -> 70
                            candidate.contains(normalizedQuery) -> 60
                            else -> 0
                        }
                    } ?: found.first()
                    selectedAnime = selected
                    showDownloadDetail = true
                    requestedEpisodeNumber = episodeNumber
                    relatedSeasons = listOf(selected)
                    relatedRecommendations = emptyList()
                    sourceFiles = emptyList()
                    selectedFileIds = emptySet()
                    rightsConfirmed = false
                    sourceError = ""
                    downloadMessage = ""
                    loadingSources = true
                    try {
                        val matching = AuthorizedAnimeMediaRepository.search(selected.title)
                            .filter { it.episodeNumber == episodeNumber }
                            .sortedBy { it.sortableSize }
                        sourceFiles = matching
                        val lightest = matching.filter { it.sizeBytes > 0L }.minByOrNull { it.sizeBytes }
                        selectedFileIds = lightest?.let { setOf(it.id) } ?: emptySet()
                    } catch (exception: Exception) {
                        sourceError = exception.localizedMessage
                            ?: "No se pudieron consultar archivos autorizados para el episodio."
                    } finally {
                        loadingSources = false
                    }
                }
            } catch (exception: Exception) {
                error = exception.localizedMessage ?: "No se pudo completar la búsqueda."
                results = emptyList()
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(initialQuery) {
        val initial = initialQuery.trim()
        if (initial.length >= 2) {
            query = initial
            searchAnime(initial)
        }
    }

    fun openAnime(anime: AnimeEntry) {
        selectedAnime = anime
        showDownloadDetail = false
        requestedEpisodeNumber = null
        relatedSeasons = listOf(anime)
        relatedRecommendations = emptyList()
        sourceFiles = emptyList()
        webPages = emptyList()
        selectedFileIds = emptySet()
        sourceError = ""
        downloadMessage = ""
        rightsConfirmed = false
        scope.launch {
            loadingSources = true
            try {
                val (pageResult, relatedResult, recommendationResult) = coroutineScope {
                    val pageTask = async {
                        runCatching {
                            AnimeCatalogRepository.searchSourcePages(anime.title)
                        }
                    }
                    val seasonTask = async {
                        if (anime.catalogSource == "AniList") {
                            runCatching { AnimeCatalogRepository.relatedSeasons(anime.id) }
                        } else {
                            Result.success(emptyList())
                        }
                    }
                    val recommendationTask = async {
                        if (anime.catalogSource == "AniList") {
                            runCatching { AnimeCatalogRepository.recommendations(anime.id) }
                        } else {
                            Result.success(emptyList())
                        }
                    }
                    Triple(pageTask.await(), seasonTask.await(), recommendationTask.await())
                }
                webPages = pageResult.getOrDefault(emptyList())
                if (pageResult.isFailure) {
                    sourceError = pageResult.exceptionOrNull()?.localizedMessage
                        ?: "No se pudieron encontrar páginas relacionadas."
                }
                val related = relatedResult.getOrDefault(emptyList())
                relatedSeasons = (related + anime).distinctBy { it.id }
                    .sortedWith(compareBy<AnimeEntry> { it.year ?: 0 }.thenBy { it.id })
                val apiSuggestions = recommendationResult.getOrDefault(emptyList())
                val localSuggestions = rankAnimeSuggestions(
                    seed = anime,
                    candidates = discoveryAnime + popularAnime + results,
                    excludedIds = relatedSeasons.map { it.id }.toSet()
                )
                relatedRecommendations = (apiSuggestions + localSuggestions)
                    .distinctBy { it.id }
                    .filter { it.id != anime.id && it.isGeneralAudience() && relatedSeasons.none { season -> season.id == it.id } }
                    .take(18)
            } finally {
                loadingSources = false
            }
        }
    }

    fun openAuthorizedDownloads(anime: AnimeEntry, episodeNumber: Int? = null) {
        selectedAnime = anime
        showDownloadDetail = true
        requestedEpisodeNumber = episodeNumber
        sourceFiles = emptyList()
        selectedFileIds = emptySet()
        rightsConfirmed = false
        sourceError = ""
        downloadMessage = ""
        loadingSources = true
        scope.launch {
            try {
                val matches = AuthorizedAnimeMediaRepository.search(anime.title)
                    .let { files -> if (episodeNumber == null) files else files.filter { it.episodeNumber == episodeNumber } }
                sourceFiles = matches
                if (episodeNumber != null) {
                    val lightest = matches.filter { it.sizeBytes > 0L }.minByOrNull { it.sizeBytes }
                    selectedFileIds = lightest?.let { setOf(it.id) } ?: emptySet()
                }
            } catch (exception: Exception) {
                sourceError = exception.localizedMessage
                    ?: "No se pudieron consultar fuentes con licencia abierta."
            } finally {
                loadingSources = false
            }
        }
    }

    val visibleResults = when (selectedFilter) {
        "Series" -> results.filter { it.format in listOf("TV", "TV_SHORT", "ONA", "OVA", "SPECIAL") }
        "Películas" -> results.filter { it.format == "MOVIE" }
        "Minidramas" -> results.filter { it.format in listOf("TV_SHORT", "ONA") }
        else -> results
    }
    val rankingSource = (discoveryAnime + popularAnime).distinctBy { it.id }
    val rankingItems = when (selectedFilter) {
        "Películas" -> rankingSource.filter { it.format == "MOVIE" }
        "Series", "Anime" -> rankingSource.filter { it.format in listOf("TV", "TV_SHORT", "ONA", "OVA", "SPECIAL") }
        "Minidramas" -> rankingSource.filter { it.format in listOf("TV_SHORT", "ONA") }
        else -> rankingSource
    }.take(40)

    if (selectedAnime != null) {
        val currentAnime = selectedAnime!!
        if (showDownloadDetail) {
            AnimeDownloadDetailScreen(
                anime = currentAnime,
                files = sourceFiles,
                seasons = relatedSeasons,
                recommendations = relatedRecommendations,
                loadingSources = loadingSources,
                sourceError = sourceError,
                selectedFileIds = selectedFileIds,
                rightsConfirmed = rightsConfirmed,
                downloadMessage = downloadMessage,
                requestedEpisodeNumber = requestedEpisodeNumber,
                onBack = { showDownloadDetail = false },
                onOpenUrl = onOpenUrl,
                onSelectSeason = { openAnime(it) },
                onSelectRecommendation = { openAnime(it) },
                onRightsConfirmed = { rightsConfirmed = it },
                onToggleFile = { id, checked ->
                    selectedFileIds = if (checked) selectedFileIds + id else selectedFileIds - id
                },
                onSelectAll = { checked ->
                    val numbered = sourceFiles.filter { it.episodeNumber != null }
                    val preferredIds = sourceFiles.filter { it.episodeNumber == null }.map { it.id } +
                        numbered.groupBy { it.episodeNumber }.values.mapNotNull { variants ->
                            variants.minByOrNull { it.sortableSize }?.id
                        }
                    selectedFileIds = if (checked) preferredIds.toSet() else emptySet()
                },
                onDownloadSelected = {
                    val selected = sourceFiles.filter { it.id in selectedFileIds }
                    if (rightsConfirmed && selected.isNotEmpty()) {
                        selected.forEach { onDownloadFile(currentAnime, it) }
                        downloadMessage = "Se añadieron ${selected.size} archivos a la cola de descargas."
                        selectedFileIds = emptySet()
                    }
                },
                onDownloadOne = { file -> onDownloadFile(currentAnime, file) }
            )
        } else {
            AnimeSearchDetailScreen(
                anime = currentAnime,
                seasons = relatedSeasons,
                recommendations = relatedRecommendations,
                pages = webPages,
                loading = loadingSources,
                error = sourceError,
                onBack = { selectedAnime = null },
                onSelectSeason = { openAnime(it) },
                onSelectRecommendation = { openAnime(it) },
                onOpenPage = onOpenUrl,
                onSearchEpisode = onSearchWeb,
                onOpenDownloads = { openAuthorizedDownloads(currentAnime) },
                onOpenEpisodeDownloads = { episode -> openAuthorizedDownloads(currentAnime, episode) }
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(AnimeBackground).padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("Búsquedas populares", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Explora rankings y busca títulos, temporadas y episodios", color = AnimeMuted, fontSize = 12.sp)
            }
            Icon(Icons.Default.Movie, contentDescription = null, tint = AnimeBlue, modifier = Modifier.size(27.dp))
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Ej. Solo Leveling, Naruto, One Piece", color = AnimeMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AnimeMuted) },
            trailingIcon = {
                IconButton(onClick = { searchAnime() }, enabled = query.trim().length >= 2 && !loading) {
                    Icon(Icons.Default.Search, contentDescription = "Buscar anime", tint = AnimeBlue)
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { searchAnime() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = AnimeCard,
                unfocusedContainerColor = AnimeCard,
                focusedBorderColor = AnimeBlue,
                unfocusedBorderColor = Color(0xFF303642),
                cursorColor = AnimeBlue,
                focusedPlaceholderColor = AnimeMuted,
                unfocusedPlaceholderColor = AnimeMuted
            ),
            shape = RoundedCornerShape(18.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Para ti", "Películas", "Series", "Anime", "Minidramas").forEach { filter ->
                FilterChip(selected = selectedFilter == filter, onClick = { selectedFilter = filter }, label = { Text(filter) })
            }
        }

        when {
            loading -> LoadingAnimeState("Buscando en el catálogo…")
            error.isNotBlank() -> CenterAnimeMessage(error, "Reintentar") { searchAnime() }
            submittedQuery.isNotBlank() && results.isEmpty() -> CenterAnimeMessage(
                "No encontramos títulos para “$submittedQuery”. Prueba con el título en japonés o inglés.", null, null
            )
            results.isEmpty() -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                        Text(
                            when (selectedFilter) {
                                "Películas" -> "Películas populares"
                                "Series" -> "Series populares"
                                "Minidramas" -> "Minidramas"
                                else -> "Ranking popular"
                            },
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Títulos generales del catálogo público de AniList.", color = AnimeMuted, fontSize = 11.sp)
                    }
                }
                if (discoveryLoading && rankingSource.isEmpty()) {
                    item { LoadingAnimeState("Preparando recomendaciones…") }
                } else if (discoveryError.isNotBlank() && rankingSource.isEmpty()) {
                    item {
                        CenterAnimeMessage(discoveryError, "Reintentar") {
                            scope.launch { loadDiscovery() }
                        }
                    }
                } else if (rankingItems.isEmpty()) {
                    item { CenterAnimeMessage("No hay títulos disponibles en esta categoría por ahora.", null, null) }
                } else {
                    items(rankingItems, key = { it.id }) { anime ->
                        AnimeRankingRow(
                            rank = rankingItems.indexOf(anime) + 1,
                            anime = anime,
                            onClick = { openAnime(anime) }
                        )
                    }
                }
                item {
                    Text(
                        "El ranking usa el orden de tendencias y popularidad publicado por AniList. Las puntuaciones solo aparecen cuando el catálogo las proporciona.",
                        color = AnimeMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(vertical = 7.dp)
                    )
                }
            }
            visibleResults.isEmpty() -> CenterAnimeMessage("No hay resultados en esta categoría.", null, null)
            else -> LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(
                        "${visibleResults.size} resultados para “$submittedQuery”",
                        color = AnimeMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                items(visibleResults, key = { it.id }) { anime ->
                    AnimeResultCard(
                        anime = anime,
                        onWhereToWatch = { onOpenUrl(AnimeProviderLinks.justWatch(anime.title)) },
                        onEpisodes = { openAnime(anime) },
                        onDetails = { onOpenUrl(anime.pageUrl) }
                    )
                }
                if (discoveryAnime.isNotEmpty() || popularAnime.isNotEmpty()) {
                    item {
                        AnimeSuggestionShelf(
                            title = "También te puede interesar",
                            subtitle = "Más anime para descubrir",
                            anime = (discoveryAnime + popularAnime).distinctBy { it.id }
                                .filterNot { item -> visibleResults.any { it.id == item.id } }.take(12),
                            onAnimeClick = { openAnime(it) }
                        )
                    }
                }
                item {
                    Text(
                        "El catálogo reúne títulos y episodios. Las páginas relacionadas se abren dentro de Nexa; el botón de descarga aparece cuando la propia página expone un archivo directo compatible.",
                        color = AnimeMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}


@Composable
internal fun AnimeRankingRow(
    rank: Int,
    anime: AnimeEntry,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(AnimeCard)
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            Modifier.size(width = 78.dp, height = 112.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF262A33)),
            contentAlignment = Alignment.TopStart
        ) {
            AsyncImage(
                model = anime.imageUrl,
                contentDescription = "Portada de ${anime.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Surface(
                color = when (rank) {
                    1 -> Color(0xFFE33A37)
                    2 -> Color(0xFFE17B32)
                    3 -> Color(0xFFB88739)
                    else -> Color(0xFF5C4A30)
                },
                shape = RoundedCornerShape(topStart = 9.dp, bottomEnd = 8.dp)
            ) {
                Text(rank.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(anime.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(anime.year?.toString(), anime.format.replace('_', ' '), anime.genres.firstOrNull()).joinToString(" · "),
                color = AnimeMuted,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (anime.episodes != null) "${anime.episodes} episodios" else "Episodios sin especificar",
                color = AnimeMuted,
                fontSize = 10.sp
            )
            if (anime.score != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC247), modifier = Modifier.size(13.dp))
                    Text(String.format(java.util.Locale.US, "%.1f", anime.score / 10f), color = Color(0xFFFFC247), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AnimeDownloadDetailScreen(
    anime: AnimeEntry,
    files: List<AnimeDownloadFile>,
    seasons: List<AnimeEntry>,
    recommendations: List<AnimeEntry>,
    loadingSources: Boolean,
    sourceError: String,
    selectedFileIds: Set<String>,
    rightsConfirmed: Boolean,
    downloadMessage: String,
    requestedEpisodeNumber: Int?,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSelectSeason: (AnimeEntry) -> Unit,
    onSelectRecommendation: (AnimeEntry) -> Unit,
    onRightsConfirmed: (Boolean) -> Unit,
    onToggleFile: (String, Boolean) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onDownloadSelected: () -> Unit,
    onDownloadOne: (AnimeDownloadFile) -> Unit
) {
    val numberedFiles = files.filter { it.episodeNumber != null }
    val defaultSelectableIds = files.filter { it.episodeNumber == null }.map { it.id } +
        numberedFiles.groupBy { it.episodeNumber }.values.mapNotNull { variants -> variants.minByOrNull { it.sortableSize }?.id }
    val allSelected = defaultSelectableIds.isNotEmpty() && defaultSelectableIds.all { it in selectedFileIds }
    val registeredEpisodes = anime.episodes ?: 0
    val displayedEpisodes = requestedEpisodeNumber?.let { listOf(it) }
        ?: if (registeredEpisodes > 0) (1..registeredEpisodes.coerceAtMost(2000)).toList() else emptyList()

    Column(Modifier.fillMaxSize().background(AnimeBackground).padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text("Episodios y descargas", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Revisa la disponibilidad por fuente", color = AnimeMuted, fontSize = 11.sp)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = AnimeCard), shape = RoundedCornerShape(18.dp)) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (anime.imageUrl.isNotBlank()) {
                            AsyncImage(
                                model = anime.imageUrl,
                                contentDescription = "Portada de ${anime.title}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.width(92.dp).height(132.dp).clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(anime.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (anime.nativeTitle.isNotBlank()) Text(anime.nativeTitle, color = AnimeMuted, fontSize = 11.sp)
                            Text(
                                listOfNotNull(anime.format.replace('_', ' '), anime.year?.toString()).joinToString(" · "),
                                color = AnimeMuted, fontSize = 11.sp
                            )
                            Text(
                                if (registeredEpisodes > 0) "$registeredEpisodes episodios registrados" else "Cantidad de episodios sin confirmar",
                                color = Color(0xFFB7CBF5), fontSize = 12.sp
                            )
                            Text("Ficha del catálogo", color = Color(0xFF8EB7FF), fontSize = 11.sp)
                            OutlinedButton(onClick = { onOpenUrl(anime.pageUrl) }) { Text("Abrir ${anime.catalogSource}", fontSize = 11.sp) }
                        }
                    }
                }
            }

            if (seasons.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Temporadas relacionadas", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            seasons.forEachIndexed { index, season ->
                                FilterChip(
                                    selected = season.id == anime.id,
                                    onClick = { if (season.id != anime.id) onSelectSeason(season) },
                                    label = { Text("${index + 1}. ${season.title}", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        Text("${seasons.size} partes relacionadas encontradas. Se muestran sus títulos y el año registrado para evitar confundir temporadas diferentes.", color = AnimeMuted, fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }

            if (recommendations.isNotEmpty()) {
                item {
                    AnimeSuggestionShelf(
                        title = "Animes relacionados",
                        subtitle = "Si te gustó ${anime.title}, quizá también disfrutes estos títulos",
                        anime = recommendations,
                        onAnimeClick = onSelectRecommendation
                    )
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202C26)), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = AnimeGreen)
                            Text("Fuentes con licencia abierta", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Nexa busca archivos en Internet Archive, Wikimedia Commons, Open Images y PeerTube. PeerTube solo se acepta si el autor ha activado downloadEnabled y la descripción contiene una URL de licencia Creative Commons o de dominio público reconocida. Revisa siempre la ficha, el tamaño y la atribución antes de descargar.",
                            color = Color(0xFFC6D1CA), fontSize = 11.sp, lineHeight = 16.sp
                        )
                        Text("El catálogo puede mostrar todos los episodios aunque todavía no exista un archivo autorizado para descargar. No se inventan enlaces.", color = Color(0xFF9DAFA3), fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                    requestedEpisodeNumber?.let { "Archivos del episodio ${it.toString().padStart(2, '0')}" } ?: "Archivos encontrados",
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp
                )
                        Text("${files.size} archivos con licencia declarada", color = AnimeMuted, fontSize = 11.sp)
                    }
                    if (loadingSources) CircularProgressIndicator(color = AnimeBlue, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }

            if (loadingSources && files.isEmpty()) {
                item { Text("Consultando fuentes abiertas…", color = AnimeMuted, fontSize = 12.sp) }
            }
            if (sourceError.isNotBlank()) {
                item { Text(sourceError, color = Color(0xFFFFA6A6), fontSize = 12.sp) }
            }
            if (!loadingSources && files.isEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = AnimeCard), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (requestedEpisodeNumber != null) "No hay una descarga directa autorizada para el episodio ${requestedEpisodeNumber}."
                                else "No encontramos archivos directos autorizados.",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Nexa no inventa enlaces ni descarga copias comerciales sin permiso. Comprueba dónde está disponible oficialmente; las descargas sin conexión se gestionan dentro de cada servicio autorizado.",
                                color = AnimeMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenUrl(AnimeProviderLinks.justWatch(anime.title)) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Dónde verlo", fontSize = 11.sp) }
                                OutlinedButton(
                                    onClick = { onOpenUrl(AnimeProviderLinks.crunchyroll(anime.title)) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Crunchyroll", fontSize = 11.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenUrl(AnimeProviderLinks.libraryOfCongressAnimation(anime.title)) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Archivo LoC", fontSize = 10.sp) }
                                OutlinedButton(
                                    onClick = { onOpenUrl(AnimeProviderLinks.japaneseAnimatedFilmClassics) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Anime japonés clásico", fontSize = 10.sp, maxLines = 1) }
                            }
                            OutlinedButton(
                                onClick = { onOpenUrl(AnimeProviderLinks.openImagesArchive) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Buscar animación en Open Images (Creative Commons)", fontSize = 10.sp) }
                            Text(
                                "Open Images incluye material CC y de dominio público: revisa la licencia y atribución de cada obra (algunas licencias limitan el uso comercial). LoC requiere comprobar derechos por título; NFAJ no permite copias no autorizadas. Estos archivos históricos no se integran como episodios comerciales automáticos.",
                                color = Color(0xFF9DAFA3),
                                fontSize = 9.sp,
                                lineHeight = 13.sp
                            )
                        }
                    }
                }
            }

            if (files.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = allSelected, onCheckedChange = onSelectAll)
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (numberedFiles.isNotEmpty()) "Seleccionar todos los capítulos/archivos disponibles" else "Seleccionar todos los archivos",
                                color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp
                            )
                            Text("${selectedFileIds.size}/${files.size} seleccionados", color = AnimeMuted, fontSize = 10.sp)
                        }
                    }
                }
            }

            if (displayedEpisodes.isNotEmpty()) {
                item {
                    Text(
                        if (requestedEpisodeNumber != null) "Episodio solicitado" else "Episodios de esta temporada",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp
                    )
                    Text(
                        if (requestedEpisodeNumber != null) "Nexa buscó únicamente este capítulo y preseleccionó la versión más ligera disponible."
                        else "La lista procede del catálogo. Solo puedes marcar capítulos cuando Nexa encuentra un archivo directo permitido.",
                        color = AnimeMuted, fontSize = 10.sp, lineHeight = 14.sp
                    )
                }
                items(displayedEpisodes, key = { episode -> "episode-$episode" }) { episode ->
                    val matching = numberedFiles.filter { it.episodeNumber == episode }.sortedBy { it.sortableSize }
                    val preferred = matching.firstOrNull()
                    val checked = preferred != null && preferred.id in selectedFileIds
                    var showAlternatives by remember(episode) { mutableStateOf(false) }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AnimeCard).padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                enabled = preferred != null,
                                onCheckedChange = { checkedNow -> preferred?.let { onToggleFile(it.id, checkedNow) } }
                            )
                            Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
                                Text("Episodio ${episode.toString().padStart(2, '0')}", color = if (preferred != null) Color.White else AnimeMuted, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                if (preferred != null) {
                                    val sizeLabel = if (preferred.sizeBytes > 0L) "versión más ligera" else "tamaño no publicado"
                                    Text(
                                        "${preferred.displayName} · ${formatBytes(preferred.sizeBytes)} · $sizeLabel",
                                        color = AnimeMuted, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text("Sin archivo autorizado", color = AnimeMuted, fontSize = 9.sp)
                                }
                            }
                            if (preferred != null) {
                                androidx.compose.material3.TextButton(
                                    onClick = { onOpenUrl(preferred.itemPageUrl) },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) { Text("Fuente", color = Color(0xFF8EB7FF), fontSize = 10.sp) }
                            }
                        }
                        if (matching.size > 1) {
                            androidx.compose.material3.TextButton(
                                onClick = { showAlternatives = !showAlternatives },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 45.dp, end = 4.dp, top = 0.dp, bottom = 2.dp)
                            ) {
                                Text(
                                    if (showAlternatives) "Ocultar ${matching.size - 1} alternativas" else "Ver ${matching.size - 1} versiones más",
                                    color = Color(0xFF8EB7FF),
                                    fontSize = 10.sp
                                )
                            }
                            if (showAlternatives) {
                                matching.drop(1).forEach { alternative ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(start = 42.dp, end = 6.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = alternative.id in selectedFileIds,
                                            onCheckedChange = { checkedNow -> onToggleFile(alternative.id, checkedNow) }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(alternative.displayName, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${formatBytes(alternative.sizeBytes)} · alternativa", color = AnimeMuted, fontSize = 9.sp)
                                        }
                                        androidx.compose.material3.TextButton(
                                            onClick = { onOpenUrl(alternative.itemPageUrl) },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                                        ) { Text("Fuente", color = Color(0xFF8EB7FF), fontSize = 9.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
                if (requestedEpisodeNumber == null && registeredEpisodes > 2000) {
                    item { Text("Se muestran los primeros 2.000 episodios; el catálogo registra $registeredEpisodes.", color = AnimeMuted, fontSize = 10.sp) }
                }
                val unnumberedFiles = files.filter { it.episodeNumber == null }
                if (unnumberedFiles.isNotEmpty()) {
                    item { Text("Otros archivos de vídeo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                    items(unnumberedFiles, key = { "other-${it.id}" }) { file ->
                        ArchiveDownloadFileRow(
                            file = file,
                            selected = file.id in selectedFileIds,
                            confirmed = rightsConfirmed,
                            onChecked = { onToggleFile(file.id, it) },
                            onReview = { onOpenUrl(file.itemPageUrl) },
                            onDownload = { onDownloadOne(file) }
                        )
                    }
                }
            } else if (files.isNotEmpty()) {
                items(files, key = { it.id }) { file ->
                    ArchiveDownloadFileRow(
                        file = file,
                        selected = file.id in selectedFileIds,
                        confirmed = rightsConfirmed,
                        onChecked = { onToggleFile(file.id, it) },
                        onReview = { onOpenUrl(file.itemPageUrl) },
                        onDownload = { onDownloadOne(file) }
                    )
                }
            }

            if (files.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = rightsConfirmed, onCheckedChange = onRightsConfirmed)
                            Text("He revisado la ficha original y confirmo que la licencia permite esta descarga.", color = AnimeMuted, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                        Button(
                            onClick = onDownloadSelected,
                            enabled = rightsConfirmed && selectedFileIds.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AnimeBlue)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (requestedEpisodeNumber != null && selectedFileIds.size == 1)
                                    "Descargar versión más ligera"
                                else
                                    "Añadir a descargas (${selectedFileIds.size})"
                            )
                        }
                    }
                }
            }

            if (downloadMessage.isNotBlank()) item { Text(downloadMessage, color = AnimeGreen, fontSize = 12.sp) }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
@Composable
private fun AnimeSearchDetailScreen(
    anime: AnimeEntry,
    seasons: List<AnimeEntry>,
    recommendations: List<AnimeEntry>,
    pages: List<NexaSearchResult>,
    loading: Boolean,
    error: String,
    onBack: () -> Unit,
    onSelectSeason: (AnimeEntry) -> Unit,
    onSelectRecommendation: (AnimeEntry) -> Unit,
    onOpenPage: (String) -> Unit,
    onSearchEpisode: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenEpisodeDownloads: (Int) -> Unit
) {
    val registeredEpisodes = (anime.episodes ?: 0).coerceAtMost(2000)
    val episodePreview = (1..registeredEpisodes.coerceAtMost(20)).toList()
    val safeRecommendations = recommendations
        .filter { it.isGeneralAudience() && it.id != anime.id }
        .distinctBy { it.id }
        .take(18)
    val firstPage = pages.firstOrNull()
    val fallbackCatalog = AnimeExternalSources.catalogs.firstOrNull()

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    anime.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(anime.year?.toString(), anime.format.replace('_', ' ')).joinToString(" · "),
                    color = AnimeMuted,
                    fontSize = 10.sp
                )
            }
            IconButton(onClick = { onSearchEpisode("${anime.title} anime episodios") }) {
                Icon(Icons.Default.Search, contentDescription = "Buscar en fuentes", tint = AnimeBlue)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 5.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp)
        ) {
            item {
                Surface(
                    color = Color(0xFF050505),
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF252525)),
                    modifier = Modifier.fillMaxWidth().height(184.dp)
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "REPRODUCCIÓN",
                            color = Color(0xFF8C8C8C),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.3.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (firstPage != null) "Fuente encontrada" else "Abre una fuente para continuar",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Text(
                            firstPage?.host ?: fallbackCatalog?.name ?: "Catálogo de anime",
                            color = AnimeMuted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(top = 5.dp)
                        )
                        Spacer(Modifier.height(9.dp))
                        Button(
                            onClick = {
                                when {
                                    firstPage != null -> onOpenPage(firstPage.url)
                                    fallbackCatalog != null -> onOpenPage(fallbackCatalog.url)
                                    else -> onSearchEpisode("${anime.title} anime episodio")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AnimeBlue)
                        ) {
                            Text(if (firstPage != null) "Abrir fuente" else "Abrir catálogo")
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Episodios", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (registeredEpisodes > 0) "$registeredEpisodes episodios" else "Número de episodios no disponible",
                            color = AnimeMuted,
                            fontSize = 10.sp
                        )
                    }
                    if (registeredEpisodes > 20) {
                        TextButton(onClick = { onSearchEpisode("${anime.title} lista completa de episodios") }) {
                            Text("Ver todos", color = AnimeBlue, fontSize = 11.sp)
                        }
                    }
                }
                if (seasons.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(top = 9.dp)
                    ) {
                        items(seasons.filter { it.isGeneralAudience() }, key = { "season-${it.id}" }) { season ->
                            FilterChip(
                                selected = season.id == anime.id,
                                onClick = { if (season.id != anime.id) onSelectSeason(season) },
                                label = {
                                    Text(season.title, maxLines = 1, fontSize = 10.sp, overflow = TextOverflow.Ellipsis)
                                }
                            )
                        }
                    }
                }
                if (episodePreview.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 10.dp)
                    ) {
                        items(episodePreview, key = { "episode-$it" }) { number ->
                            Surface(
                                color = if (number == 1) Color(0xFF595959) else Color(0xFF232323),
                                shape = RoundedCornerShape(13.dp),
                                modifier = Modifier.size(width = 76.dp, height = 76.dp)
                                    .clickable {
                                        onSearchEpisode("${anime.title} episodio $number")
                                    }
                            ) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        number.toString(),
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("EPISODIO", color = Color(0xFFBDBDBD), fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Fuentes disponibles", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Resultados de los catálogos configurados", color = AnimeMuted, fontSize = 10.sp)
                    }
                    if (loading) CircularProgressIndicator(color = AnimeBlue, modifier = Modifier.size(19.dp), strokeWidth = 2.dp)
                }
            }
            if (error.isNotBlank()) item {
                Text(error, color = Color(0xFFFFAAAA), fontSize = 11.sp)
            }
            if (pages.isEmpty() && !loading) {
                item {
                    Text(
                        "No encontramos una ficha para este título. Puedes consultar los catálogos configurados.",
                        color = AnimeMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
                items(AnimeExternalSources.catalogs, key = { "catalog-${it.id}" }) { source ->
                    Surface(
                        color = Color(0xFF181818),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF303030)),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenPage(source.url) }
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(source.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text(source.detail, color = AnimeMuted, fontSize = 10.sp)
                            }
                            Text("ABRIR  ›", color = AnimeBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            items(pages, key = { "source-${it.url}" }) { page ->
                Surface(
                    color = Color(0xFF171717),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B2B2B)),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenPage(page.url) }
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(page.host, color = Color(0xFF9DAFC5), fontSize = 10.sp)
                        Text(page.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (page.snippet.isNotBlank()) {
                            Text(page.snippet, color = AnimeMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text("Abrir página original  ›", color = AnimeBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (safeRecommendations.isNotEmpty()) {
                item {
                    Text("Más títulos similares", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                items(
                    safeRecommendations.chunked(3),
                    key = { row -> row.joinToString(separator = "-") { it.id.toString() } }
                ) { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        row.forEach { similar ->
                            AnimeSimilarPosterCard(
                                anime = similar,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectRecommendation(similar) }
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(anime.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        anime.description.take(520).let { if (anime.description.length > 520) "$it…" else it },
                        color = AnimeMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    OutlinedButton(onClick = onOpenDownloads, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Buscar descargas con licencia abierta")
                    }
                }
            }
            item { Spacer(Modifier.height(5.dp)) }
        }
    }
}

@Composable
private fun AnimeSimilarPosterCard(
    anime: AnimeEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(13.dp)).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(150.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF202020))
        ) {
            AsyncImage(
                model = anime.imageUrl,
                contentDescription = "Portada de ${anime.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                color = Color.Black,
                shape = RoundedCornerShape(bottomEnd = 9.dp),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text("Anime", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
            }
        }
        Text(anime.title, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (anime.score != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC233), modifier = Modifier.size(13.dp))
                Text(String.format(Locale.US, "%.1f", anime.score / 10f), color = Color(0xFFFFC233), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun ArchiveDownloadFileRow(
    file: AnimeDownloadFile,
    selected: Boolean,
    confirmed: Boolean,
    onChecked: (Boolean) -> Unit,
    onReview: () -> Unit,
    onDownload: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = AnimeCard), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = selected, onCheckedChange = onChecked)
                Column(Modifier.weight(1f)) {
                    Text(file.itemTitle, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(file.displayName, color = AnimeMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (file.attribution.isNotBlank()) {
                        Text(file.attribution, color = Color(0xFF9DAFA3), fontSize = 9.sp, lineHeight = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        buildString {
                            append(file.fileName.substringAfterLast('.', "archivo").uppercase(Locale.ROOT))
                            append(" · ")
                            append(formatBytes(file.sizeBytes))
                            file.episodeNumber?.let { append(" · Episodio $it") }
                        },
                        color = Color(0xFFB9C9E9), fontSize = 10.sp
                    )
                }
            }
            Text("Licencia declarada: ${file.licenseUrl.substringAfter("creativecommons.org/")}", color = AnimeGreen, fontSize = 10.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReview, modifier = Modifier.weight(1f)) { Text("Revisar fuente", fontSize = 11.sp) }
                Button(
                    onClick = onDownload,
                    enabled = confirmed,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AnimeBlue)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Descargar", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun AnimeSuggestionShelf(
    title: String,
    subtitle: String,
    anime: List<AnimeEntry>,
    onAnimeClick: (AnimeEntry) -> Unit
) {
    if (anime.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(4.dp)).background(AnimeBlue))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(subtitle, color = AnimeMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            items(anime.distinctBy { it.id }, key = { "suggestion-${it.id}" }) { item ->
                AnimeSuggestionCard(item = item, onClick = { onAnimeClick(item) })
            }
        }
    }
}

@Composable
private fun AnimeSuggestionCard(item: AnimeEntry, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(130.dp).clip(RoundedCornerShape(16.dp))
            .background(AnimeCard).clickable(onClick = onClick).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (item.imageUrl.isNotBlank()) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = "Portada de ${item.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(11.dp))
            )
        } else {
            Box(
                Modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF293345)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Movie, contentDescription = null, tint = AnimeBlue, modifier = Modifier.size(32.dp)) }
        }
        Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            item.year?.let { Text(it.toString(), color = AnimeMuted, fontSize = 9.sp) }
            item.score?.let {
                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFCA71), modifier = Modifier.size(10.dp))
                Text("${it / 10.0}", color = Color(0xFFFFD38C), fontSize = 9.sp)
            }
        }
        Text("Ver episodios  ›", color = Color(0xFF8EB7FF), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AnimeResultCard(
    anime: AnimeEntry,
    onWhereToWatch: () -> Unit,
    onEpisodes: () -> Unit,
    onDetails: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = AnimeCard)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (anime.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = anime.imageUrl,
                        contentDescription = "Portada de ${anime.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(92.dp).height(132.dp).clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        Modifier.width(92.dp).height(132.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF293345)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = AnimeBlue, modifier = Modifier.size(36.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(anime.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (anime.nativeTitle.isNotBlank() && anime.nativeTitle != anime.title) {
                        Text(anime.nativeTitle, color = AnimeMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(anime.format.replace('_', ' '), color = AnimeMuted, fontSize = 10.sp)
                        anime.year?.let {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = AnimeMuted, modifier = Modifier.size(12.dp))
                            Text(it.toString(), color = AnimeMuted, fontSize = 10.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        anime.episodes?.let { Text("$it episodios", color = AnimeMuted, fontSize = 10.sp) }
                        anime.score?.let {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFCA71), modifier = Modifier.size(12.dp))
                            Text("${it / 10.0}/10", color = Color(0xFFFFD38C), fontSize = 10.sp)
                        }
                    }
                    if (anime.genres.isNotEmpty()) {
                        Text(anime.genres.take(3).joinToString(" · "), color = Color(0xFF9EBEFF), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    androidx.compose.material3.TextButton(onClick = onDetails) {
                        Text("Ver ficha del catálogo", color = Color(0xFF8EB7FF), fontSize = 11.sp)
                    }
                }
            }
            if (anime.description.isNotBlank()) {
                Text(
                    anime.description,
                    color = Color(0xFFD4D7E0),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onEpisodes,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AnimeBlue)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Episodios y descargas", fontSize = 11.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onWhereToWatch, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Dónde verlo", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun LoadingAnimeState(message: String) {
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = AnimeBlue)
            Text(message, color = AnimeMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CenterAnimeMessage(message: String, actionLabel: String?, action: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(message, color = AnimeMuted, fontSize = 13.sp)
            if (actionLabel != null && action != null) OutlinedButton(onClick = action) { Text(actionLabel) }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(Locale.ROOT, bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> "%.1f MB".format(Locale.ROOT, bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.0f KB".format(Locale.ROOT, bytes / 1024.0)
    else -> "$bytes B"
}
