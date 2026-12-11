package com.nexa.browser

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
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
    val pageUrl: String
)

internal data class AnimeDownloadFile(
    val id: String,
    val itemTitle: String,
    val fileName: String,
    val downloadUrl: String,
    val itemPageUrl: String,
    val licenseUrl: String,
    val sizeBytes: Long,
    val episodeNumber: Int?,
    val mimeType: String
) {
    val displayName: String get() = fileName.substringAfterLast('/')
}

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
                media(search: ${ '$' }search, type: ANIME, sort: SEARCH_MATCH) {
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
                        pageUrl = item.optString("siteUrl").ifBlank { "https://anilist.co/anime/$id" }
                    )
                )
            }
        }
    }

    /** Community suggestions for a specific title, ordered by AniList recommendation rating. */
    suspend fun recommendations(animeId: Int): List<AnimeEntry> = withContext(Dispatchers.IO) {
        val graphQl = """
            query AnimeRecommendations(${ '$' }id: Int) {
              Media(id: ${ '$' }id, type: ANIME) {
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
            pageUrl = item.optString("siteUrl").ifBlank { "https://anilist.co/anime/$id" }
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
            query RelatedAnime(${ '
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
internal object OpenLicenseAnimeSource {
    private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
    private const val USER_AGENT = "NexaAndroid/0.8.0 (open-license media search)"
    private val videoExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv")

    suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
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
                .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sizeBytes }.thenBy { it.fileName })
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
            Regex("(?i)(?:s\\d{1,2}e|episode|episodio|ep|capitulo|cap)[ ._-]*0?(\\d{1,3})(?!\\d)"),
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

internal object AnimeProviderLinks {
    fun justWatch(title: String, country: String = Locale.getDefault().country): String {
        val region = country.lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-z]{2}")) } ?: "us"
        return "https://www.justwatch.com/$region/search?q=${Uri.encode(title)}"
    }

    fun crunchyroll(title: String): String = "https://www.crunchyroll.com/search?q=${Uri.encode(title)}"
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
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDownloadFile: (AnimeDownloadFile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Todos") }
    var selectedAnime by remember { mutableStateOf<AnimeEntry?>(null) }
    var relatedSeasons by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var relatedRecommendations by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var popularAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf("") }
    var sourceFiles by remember { mutableStateOf(emptyList<AnimeDownloadFile>()) }
    var loadingSources by remember { mutableStateOf(false) }
    var sourceError by remember { mutableStateOf("") }
    var selectedFileIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var rightsConfirmed by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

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

    fun searchAnime() {
        val term = query.trim()
        if (term.length < 2 || loading) return
        scope.launch {
            loading = true
            error = ""
            submittedQuery = term
            selectedAnime = null
            try {
                results = AnimeCatalogRepository.search(term)
            } catch (exception: Exception) {
                error = exception.localizedMessage ?: "No se pudo completar la búsqueda."
                results = emptyList()
            } finally {
                loading = false
            }
        }
    }

    fun openAnime(anime: AnimeEntry) {
        selectedAnime = anime
        relatedSeasons = listOf(anime)
        relatedRecommendations = emptyList()
        sourceFiles = emptyList()
        selectedFileIds = emptySet()
        sourceError = ""
        downloadMessage = ""
        rightsConfirmed = false
        scope.launch {
            loadingSources = true
            try {
                val primaryLookup = runCatching { OpenLicenseAnimeSource.search(anime.title) }
                val nativeLookup = if (anime.nativeTitle.isNotBlank() && !anime.nativeTitle.equals(anime.title, ignoreCase = true)) {
                    runCatching { OpenLicenseAnimeSource.search(anime.nativeTitle) }
                } else Result.success(emptyList())
                sourceFiles = (primaryLookup.getOrDefault(emptyList()) + nativeLookup.getOrDefault(emptyList()))
                    .distinctBy { it.id }
                if (primaryLookup.isFailure && nativeLookup.isFailure) {
                    sourceError = primaryLookup.exceptionOrNull()?.localizedMessage
                        ?: "No se pudieron consultar las fuentes abiertas."
                }
                val related = runCatching { AnimeCatalogRepository.relatedSeasons(anime.id) }.getOrDefault(emptyList())
                relatedSeasons = (related + anime).distinctBy { it.id }.sortedWith(compareBy<AnimeEntry> { it.year ?: 0 }.thenBy { it.id })
                val apiSuggestions = runCatching { AnimeCatalogRepository.recommendations(anime.id) }
                    .getOrDefault(emptyList())
                val localSuggestions = rankAnimeSuggestions(
                    seed = anime,
                    candidates = discoveryAnime + popularAnime + results,
                    excludedIds = relatedSeasons.map { it.id }.toSet()
                )
                relatedRecommendations = (apiSuggestions + localSuggestions)
                    .distinctBy { it.id }
                    .filter { it.id != anime.id && relatedSeasons.none { season -> season.id == it.id } }
                    .take(18)
            } finally {
                loadingSources = false
            }
        }
    }

    val visibleResults = when (selectedFilter) {
        "Series" -> results.filter { it.format in listOf("TV", "TV_SHORT", "ONA") }
        "Películas" -> results.filter { it.format == "MOVIE" }
        else -> results
    }

    if (selectedAnime != null) {
        AnimeDownloadDetailScreen(
            anime = selectedAnime!!,
            files = sourceFiles,
            seasons = relatedSeasons,
            recommendations = relatedRecommendations,
            loadingSources = loadingSources,
            sourceError = sourceError,
            selectedFileIds = selectedFileIds,
            rightsConfirmed = rightsConfirmed,
            downloadMessage = downloadMessage,
            onBack = { selectedAnime = null },
            onOpenUrl = onOpenUrl,
            onSelectSeason = { openAnime(it) },
            onSelectRecommendation = { openAnime(it) },
            onRightsConfirmed = { rightsConfirmed = it },
            onToggleFile = { fileId, checked ->
                selectedFileIds = if (checked) selectedFileIds + fileId else selectedFileIds - fileId
            },
            onSelectAll = { checked ->
                selectedFileIds = if (checked) {
                    val lightestPerEpisode = sourceFiles
                        .filter { it.episodeNumber != null }
                        .groupBy { it.episodeNumber }
                        .values
                        .mapNotNull { variants -> variants.minByOrNull { it.sizeBytes }?.id }
                    val extras = sourceFiles.filter { it.episodeNumber == null }.map { it.id }
                    (lightestPerEpisode + extras).toSet()
                } else {
                    emptySet()
                }
            },
            onDownloadSelected = {
                if (!rightsConfirmed) {
                    downloadMessage = "Primero revisa la ficha y la licencia declarada por la fuente."
                } else {
                    val selected = sourceFiles.filter { it.id in selectedFileIds }
                    selected.forEach(onDownloadFile)
                    downloadMessage = "Se enviaron ${selected.size} archivo(s) al gestor de descargas."
                }
            },
            onDownloadOne = { file ->
                if (rightsConfirmed) {
                    onDownloadFile(file)
                    downloadMessage = "Descarga añadida: ${file.displayName}"
                } else {
                    downloadMessage = "Revisa la ficha y confirma la licencia antes de descargar."
                }
            }
        )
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
                Text("Buscar anime", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Catálogo amplio y fuentes con licencia abierta", color = AnimeMuted, fontSize = 12.sp)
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
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Todos", "Series", "Películas").forEach { filter ->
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Text("Descubre tu próximo anime", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Explora títulos populares y encuentra algo nuevo para ver.", color = AnimeMuted, fontSize = 12.sp)
                    }
                }
                item {
                    when {
                        discoveryLoading && discoveryAnime.isEmpty() -> LoadingAnimeState("Preparando recomendaciones…")
                        discoveryError.isNotBlank() && discoveryAnime.isEmpty() -> CenterAnimeMessage(discoveryError, "Reintentar") {
                            scope.launch { loadDiscovery() }
                        }
                        discoveryAnime.isNotEmpty() -> AnimeSuggestionShelf(
                            title = "En tendencia",
                            subtitle = "Lo que está llamando la atención ahora",
                            anime = discoveryAnime,
                            onAnimeClick = { openAnime(it) }
                        )
                        else -> Text("No hay sugerencias disponibles por ahora.", color = AnimeMuted, fontSize = 12.sp)
                    }
                }
                if (popularAnime.isNotEmpty()) {
                    item {
                        AnimeSuggestionShelf(
                            title = "Populares que quizá te gusten",
                            subtitle = "Los títulos más vistos del catálogo",
                            anime = popularAnime.take(14),
                            onAnimeClick = { openAnime(it) }
                        )
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFF52627C), modifier = Modifier.size(22.dp))
                        Text("Busca por nombre para encontrar temporadas y episodios.", color = AnimeMuted, fontSize = 11.sp)
                    }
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
                        "El catálogo muestra muchos títulos, pero la descarga directa solo aparece cuando una fuente declara una licencia abierta reconocida. La disponibilidad de anime comercial depende de acuerdos con sus titulares.",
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
        numberedFiles.groupBy { it.episodeNumber }.values.mapNotNull { variants -> variants.minByOrNull { it.sizeBytes }?.id }
    val allSelected = defaultSelectableIds.isNotEmpty() && defaultSelectableIds.all { it in selectedFileIds }
    val registeredEpisodes = anime.episodes ?: 0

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
                            OutlinedButton(onClick = { onOpenUrl(anime.pageUrl) }) { Text("Abrir AniList", fontSize = 11.sp) }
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
                            "Nexa busca archivos de vídeo en Internet Archive y solo muestra los que incluyen una licencia Creative Commons o de dominio público reconocida. La licencia la declara quien subió el material; revisa la ficha original antes de descargar.",
                            color = Color(0xFFC6D1CA), fontSize = 11.sp, lineHeight = 16.sp
                        )
                        Text("El catálogo puede mostrar todos los episodios aunque todavía no exista un archivo autorizado para descargar. No se inventan enlaces.", color = Color(0xFF9DAFA3), fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Archivos encontrados", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
            if (!loadingSources && files.isEmpty() && sourceError.isBlank()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = AnimeCard), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No encontramos archivos directos autorizados.", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("El anime puede estar en el catálogo, pero no haber una copia que Nexa pueda descargar directamente. Puedes comprobar su disponibilidad legal en tu región.", color = AnimeMuted, fontSize = 11.sp, lineHeight = 16.sp)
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

            if (registeredEpisodes > 0) {
                item {
                    Text("Episodios de esta temporada", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("La lista procede del catálogo. Solo puedes marcar capítulos cuando Nexa encuentra un archivo directo permitido.", color = AnimeMuted, fontSize = 10.sp, lineHeight = 14.sp)
                }
                items((1..registeredEpisodes.coerceAtMost(100)).toList(), key = { "episode-$it" }) { episode ->
                    val matching = numberedFiles.filter { it.episodeNumber == episode }.sortedBy { it.sizeBytes }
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
                                    Text(
                                        "${preferred.displayName} · ${formatBytes(preferred.sizeBytes)} · versión más ligera",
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
                                            Text(alternative.displayName, color = White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                if (registeredEpisodes > 100) {
                    item { Text("Se muestran los primeros 100 episodios; el catálogo registra $registeredEpisodes.", color = AnimeMuted, fontSize = 10.sp) }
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
                            Text("Añadir a descargas (${selectedFileIds.size})")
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
 }id: Int) {
              Media(id: ${ '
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
internal object OpenLicenseAnimeSource {
    private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
    private const val USER_AGENT = "NexaAndroid/0.8.0 (open-license media search)"
    private val videoExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv")

    suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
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
                .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sizeBytes }.thenBy { it.fileName })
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
            Regex("(?i)(?:s\\d{1,2}e|episode|episodio|ep|capitulo|cap)[ ._-]*0?(\\d{1,3})(?!\\d)"),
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

internal object AnimeProviderLinks {
    fun justWatch(title: String, country: String = Locale.getDefault().country): String {
        val region = country.lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-z]{2}")) } ?: "us"
        return "https://www.justwatch.com/$region/search?q=${Uri.encode(title)}"
    }

    fun crunchyroll(title: String): String = "https://www.crunchyroll.com/search?q=${Uri.encode(title)}"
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
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDownloadFile: (AnimeDownloadFile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Todos") }
    var selectedAnime by remember { mutableStateOf<AnimeEntry?>(null) }
    var relatedSeasons by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var relatedRecommendations by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var popularAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf("") }
    var sourceFiles by remember { mutableStateOf(emptyList<AnimeDownloadFile>()) }
    var loadingSources by remember { mutableStateOf(false) }
    var sourceError by remember { mutableStateOf("") }
    var selectedFileIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var rightsConfirmed by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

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

    fun searchAnime() {
        val term = query.trim()
        if (term.length < 2 || loading) return
        scope.launch {
            loading = true
            error = ""
            submittedQuery = term
            selectedAnime = null
            try {
                results = AnimeCatalogRepository.search(term)
            } catch (exception: Exception) {
                error = exception.localizedMessage ?: "No se pudo completar la búsqueda."
                results = emptyList()
            } finally {
                loading = false
            }
        }
    }

    fun openAnime(anime: AnimeEntry) {
        selectedAnime = anime
        relatedSeasons = listOf(anime)
        relatedRecommendations = emptyList()
        sourceFiles = emptyList()
        selectedFileIds = emptySet()
        sourceError = ""
        downloadMessage = ""
        rightsConfirmed = false
        scope.launch {
            loadingSources = true
            try {
                val primaryLookup = runCatching { OpenLicenseAnimeSource.search(anime.title) }
                val nativeLookup = if (anime.nativeTitle.isNotBlank() && !anime.nativeTitle.equals(anime.title, ignoreCase = true)) {
                    runCatching { OpenLicenseAnimeSource.search(anime.nativeTitle) }
                } else Result.success(emptyList())
                sourceFiles = (primaryLookup.getOrDefault(emptyList()) + nativeLookup.getOrDefault(emptyList()))
                    .distinctBy { it.id }
                if (primaryLookup.isFailure && nativeLookup.isFailure) {
                    sourceError = primaryLookup.exceptionOrNull()?.localizedMessage
                        ?: "No se pudieron consultar las fuentes abiertas."
                }
                val related = runCatching { AnimeCatalogRepository.relatedSeasons(anime.id) }.getOrDefault(emptyList())
                relatedSeasons = (related + anime).distinctBy { it.id }.sortedWith(compareBy<AnimeEntry> { it.year ?: 0 }.thenBy { it.id })
                val apiSuggestions = runCatching { AnimeCatalogRepository.recommendations(anime.id) }
                    .getOrDefault(emptyList())
                val localSuggestions = rankAnimeSuggestions(
                    seed = anime,
                    candidates = discoveryAnime + popularAnime + results,
                    excludedIds = relatedSeasons.map { it.id }.toSet()
                )
                relatedRecommendations = (apiSuggestions + localSuggestions)
                    .distinctBy { it.id }
                    .filter { it.id != anime.id && relatedSeasons.none { season -> season.id == it.id } }
                    .take(18)
            } finally {
                loadingSources = false
            }
        }
    }

    val visibleResults = when (selectedFilter) {
        "Series" -> results.filter { it.format in listOf("TV", "TV_SHORT", "ONA") }
        "Películas" -> results.filter { it.format == "MOVIE" }
        else -> results
    }

    if (selectedAnime != null) {
        AnimeDownloadDetailScreen(
            anime = selectedAnime!!,
            files = sourceFiles,
            seasons = relatedSeasons,
            recommendations = relatedRecommendations,
            loadingSources = loadingSources,
            sourceError = sourceError,
            selectedFileIds = selectedFileIds,
            rightsConfirmed = rightsConfirmed,
            downloadMessage = downloadMessage,
            onBack = { selectedAnime = null },
            onOpenUrl = onOpenUrl,
            onSelectSeason = { openAnime(it) },
            onSelectRecommendation = { openAnime(it) },
            onRightsConfirmed = { rightsConfirmed = it },
            onToggleFile = { fileId, checked ->
                selectedFileIds = if (checked) selectedFileIds + fileId else selectedFileIds - fileId
            },
            onSelectAll = { checked ->
                selectedFileIds = if (checked) {
                    val lightestPerEpisode = sourceFiles
                        .filter { it.episodeNumber != null }
                        .groupBy { it.episodeNumber }
                        .values
                        .mapNotNull { variants -> variants.minByOrNull { it.sizeBytes }?.id }
                    val extras = sourceFiles.filter { it.episodeNumber == null }.map { it.id }
                    (lightestPerEpisode + extras).toSet()
                } else {
                    emptySet()
                }
            },
            onDownloadSelected = {
                if (!rightsConfirmed) {
                    downloadMessage = "Primero revisa la ficha y la licencia declarada por la fuente."
                } else {
                    val selected = sourceFiles.filter { it.id in selectedFileIds }
                    selected.forEach(onDownloadFile)
                    downloadMessage = "Se enviaron ${selected.size} archivo(s) al gestor de descargas."
                }
            },
            onDownloadOne = { file ->
                if (rightsConfirmed) {
                    onDownloadFile(file)
                    downloadMessage = "Descarga añadida: ${file.displayName}"
                } else {
                    downloadMessage = "Revisa la ficha y confirma la licencia antes de descargar."
                }
            }
        )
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
                Text("Buscar anime", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Catálogo amplio y fuentes con licencia abierta", color = AnimeMuted, fontSize = 12.sp)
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
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Todos", "Series", "Películas").forEach { filter ->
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Text("Descubre tu próximo anime", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Explora títulos populares y encuentra algo nuevo para ver.", color = AnimeMuted, fontSize = 12.sp)
                    }
                }
                item {
                    when {
                        discoveryLoading && discoveryAnime.isEmpty() -> LoadingAnimeState("Preparando recomendaciones…")
                        discoveryError.isNotBlank() && discoveryAnime.isEmpty() -> CenterAnimeMessage(discoveryError, "Reintentar") {
                            scope.launch { loadDiscovery() }
                        }
                        discoveryAnime.isNotEmpty() -> AnimeSuggestionShelf(
                            title = "En tendencia",
                            subtitle = "Lo que está llamando la atención ahora",
                            anime = discoveryAnime,
                            onAnimeClick = { openAnime(it) }
                        )
                        else -> Text("No hay sugerencias disponibles por ahora.", color = AnimeMuted, fontSize = 12.sp)
                    }
                }
                if (popularAnime.isNotEmpty()) {
                    item {
                        AnimeSuggestionShelf(
                            title = "Populares que quizá te gusten",
                            subtitle = "Los títulos más vistos del catálogo",
                            anime = popularAnime.take(14),
                            onAnimeClick = { openAnime(it) }
                        )
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFF52627C), modifier = Modifier.size(22.dp))
                        Text("Busca por nombre para encontrar temporadas y episodios.", color = AnimeMuted, fontSize = 11.sp)
                    }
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
                        "El catálogo muestra muchos títulos, pero la descarga directa solo aparece cuando una fuente declara una licencia abierta reconocida. La disponibilidad de anime comercial depende de acuerdos con sus titulares.",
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
        numberedFiles.groupBy { it.episodeNumber }.values.mapNotNull { variants -> variants.minByOrNull { it.sizeBytes }?.id }
    val allSelected = defaultSelectableIds.isNotEmpty() && defaultSelectableIds.all { it in selectedFileIds }
    val registeredEpisodes = anime.episodes ?: 0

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
                            OutlinedButton(onClick = { onOpenUrl(anime.pageUrl) }) { Text("Abrir AniList", fontSize = 11.sp) }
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
                            "Nexa busca archivos de vídeo en Internet Archive y solo muestra los que incluyen una licencia Creative Commons o de dominio público reconocida. La licencia la declara quien subió el material; revisa la ficha original antes de descargar.",
                            color = Color(0xFFC6D1CA), fontSize = 11.sp, lineHeight = 16.sp
                        )
                        Text("El catálogo puede mostrar todos los episodios aunque todavía no exista un archivo autorizado para descargar. No se inventan enlaces.", color = Color(0xFF9DAFA3), fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Archivos encontrados", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
            if (!loadingSources && files.isEmpty() && sourceError.isBlank()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = AnimeCard), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No encontramos archivos directos autorizados.", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("El anime puede estar en el catálogo, pero no haber una copia que Nexa pueda descargar directamente. Puedes comprobar su disponibilidad legal en tu región.", color = AnimeMuted, fontSize = 11.sp, lineHeight = 16.sp)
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

            if (registeredEpisodes > 0) {
                item {
                    Text("Episodios de esta temporada", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("La lista procede del catálogo. Solo puedes marcar capítulos cuando Nexa encuentra un archivo directo permitido.", color = AnimeMuted, fontSize = 10.sp, lineHeight = 14.sp)
                }
                items((1..registeredEpisodes.coerceAtMost(100)).toList(), key = { "episode-$it" }) { episode ->
                    val matching = numberedFiles.filter { it.episodeNumber == episode }.sortedBy { it.sizeBytes }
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
                                    Text(
                                        "${preferred.displayName} · ${formatBytes(preferred.sizeBytes)} · versión más ligera",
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
                                            Text(alternative.displayName, color = White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                if (registeredEpisodes > 100) {
                    item { Text("Se muestran los primeros 100 episodios; el catálogo registra $registeredEpisodes.", color = AnimeMuted, fontSize = 10.sp) }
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
                            Text("Añadir a descargas (${selectedFileIds.size})")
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
 }id, type: ANIME) {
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
internal object OpenLicenseAnimeSource {
    private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
    private const val USER_AGENT = "NexaAndroid/0.8.0 (open-license media search)"
    private val videoExtensions = setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv")

    suspend fun search(title: String): List<AnimeDownloadFile> = withContext(Dispatchers.IO) {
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
                .sortedWith(compareBy<AnimeDownloadFile> { it.episodeNumber ?: Int.MAX_VALUE }.thenBy { it.sizeBytes }.thenBy { it.fileName })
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
            Regex("(?i)(?:s\\d{1,2}e|episode|episodio|ep|capitulo|cap)[ ._-]*0?(\\d{1,3})(?!\\d)"),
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

internal object AnimeProviderLinks {
    fun justWatch(title: String, country: String = Locale.getDefault().country): String {
        val region = country.lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-z]{2}")) } ?: "us"
        return "https://www.justwatch.com/$region/search?q=${Uri.encode(title)}"
    }

    fun crunchyroll(title: String): String = "https://www.crunchyroll.com/search?q=${Uri.encode(title)}"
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
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDownloadFile: (AnimeDownloadFile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Todos") }
    var selectedAnime by remember { mutableStateOf<AnimeEntry?>(null) }
    var relatedSeasons by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var relatedRecommendations by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var popularAnime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf("") }
    var sourceFiles by remember { mutableStateOf(emptyList<AnimeDownloadFile>()) }
    var loadingSources by remember { mutableStateOf(false) }
    var sourceError by remember { mutableStateOf("") }
    var selectedFileIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var rightsConfirmed by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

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

    fun searchAnime() {
        val term = query.trim()
        if (term.length < 2 || loading) return
        scope.launch {
            loading = true
            error = ""
            submittedQuery = term
            selectedAnime = null
            try {
                results = AnimeCatalogRepository.search(term)
            } catch (exception: Exception) {
                error = exception.localizedMessage ?: "No se pudo completar la búsqueda."
                results = emptyList()
            } finally {
                loading = false
            }
        }
    }

    fun openAnime(anime: AnimeEntry) {
        selectedAnime = anime
        relatedSeasons = listOf(anime)
        relatedRecommendations = emptyList()
        sourceFiles = emptyList()
        selectedFileIds = emptySet()
        sourceError = ""
        downloadMessage = ""
        rightsConfirmed = false
        scope.launch {
            loadingSources = true
            try {
                val primaryLookup = runCatching { OpenLicenseAnimeSource.search(anime.title) }
                val nativeLookup = if (anime.nativeTitle.isNotBlank() && !anime.nativeTitle.equals(anime.title, ignoreCase = true)) {
                    runCatching { OpenLicenseAnimeSource.search(anime.nativeTitle) }
                } else Result.success(emptyList())
                sourceFiles = (primaryLookup.getOrDefault(emptyList()) + nativeLookup.getOrDefault(emptyList()))
                    .distinctBy { it.id }
                if (primaryLookup.isFailure && nativeLookup.isFailure) {
                    sourceError = primaryLookup.exceptionOrNull()?.localizedMessage
                        ?: "No se pudieron consultar las fuentes abiertas."
                }
                val related = runCatching { AnimeCatalogRepository.relatedSeasons(anime.id) }.getOrDefault(emptyList())
                relatedSeasons = (related + anime).distinctBy { it.id }.sortedWith(compareBy<AnimeEntry> { it.year ?: 0 }.thenBy { it.id })
                val apiSuggestions = runCatching { AnimeCatalogRepository.recommendations(anime.id) }
                    .getOrDefault(emptyList())
                val localSuggestions = rankAnimeSuggestions(
                    seed = anime,
                    candidates = discoveryAnime + popularAnime + results,
                    excludedIds = relatedSeasons.map { it.id }.toSet()
                )
                relatedRecommendations = (apiSuggestions + localSuggestions)
                    .distinctBy { it.id }
                    .filter { it.id != anime.id && relatedSeasons.none { season -> season.id == it.id } }
                    .take(18)
            } finally {
                loadingSources = false
            }
        }
    }

    val visibleResults = when (selectedFilter) {
        "Series" -> results.filter { it.format in listOf("TV", "TV_SHORT", "ONA") }
        "Películas" -> results.filter { it.format == "MOVIE" }
        else -> results
    }

    if (selectedAnime != null) {
        AnimeDownloadDetailScreen(
            anime = selectedAnime!!,
            files = sourceFiles,
            seasons = relatedSeasons,
            recommendations = relatedRecommendations,
            loadingSources = loadingSources,
            sourceError = sourceError,
            selectedFileIds = selectedFileIds,
            rightsConfirmed = rightsConfirmed,
            downloadMessage = downloadMessage,
            onBack = { selectedAnime = null },
            onOpenUrl = onOpenUrl,
            onSelectSeason = { openAnime(it) },
            onSelectRecommendation = { openAnime(it) },
            onRightsConfirmed = { rightsConfirmed = it },
            onToggleFile = { fileId, checked ->
                selectedFileIds = if (checked) selectedFileIds + fileId else selectedFileIds - fileId
            },
            onSelectAll = { checked ->
                selectedFileIds = if (checked) {
                    val lightestPerEpisode = sourceFiles
                        .filter { it.episodeNumber != null }
                        .groupBy { it.episodeNumber }
                        .values
                        .mapNotNull { variants -> variants.minByOrNull { it.sizeBytes }?.id }
                    val extras = sourceFiles.filter { it.episodeNumber == null }.map { it.id }
                    (lightestPerEpisode + extras).toSet()
                } else {
                    emptySet()
                }
            },
            onDownloadSelected = {
                if (!rightsConfirmed) {
                    downloadMessage = "Primero revisa la ficha y la licencia declarada por la fuente."
                } else {
                    val selected = sourceFiles.filter { it.id in selectedFileIds }
                    selected.forEach(onDownloadFile)
                    downloadMessage = "Se enviaron ${selected.size} archivo(s) al gestor de descargas."
                }
            },
            onDownloadOne = { file ->
                if (rightsConfirmed) {
                    onDownloadFile(file)
                    downloadMessage = "Descarga añadida: ${file.displayName}"
                } else {
                    downloadMessage = "Revisa la ficha y confirma la licencia antes de descargar."
                }
            }
        )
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
                Text("Buscar anime", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Catálogo amplio y fuentes con licencia abierta", color = AnimeMuted, fontSize = 12.sp)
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
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Todos", "Series", "Películas").forEach { filter ->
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Text("Descubre tu próximo anime", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Explora títulos populares y encuentra algo nuevo para ver.", color = AnimeMuted, fontSize = 12.sp)
                    }
                }
                item {
                    when {
                        discoveryLoading && discoveryAnime.isEmpty() -> LoadingAnimeState("Preparando recomendaciones…")
                        discoveryError.isNotBlank() && discoveryAnime.isEmpty() -> CenterAnimeMessage(discoveryError, "Reintentar") {
                            scope.launch { loadDiscovery() }
                        }
                        discoveryAnime.isNotEmpty() -> AnimeSuggestionShelf(
                            title = "En tendencia",
                            subtitle = "Lo que está llamando la atención ahora",
                            anime = discoveryAnime,
                            onAnimeClick = { openAnime(it) }
                        )
                        else -> Text("No hay sugerencias disponibles por ahora.", color = AnimeMuted, fontSize = 12.sp)
                    }
                }
                if (popularAnime.isNotEmpty()) {
                    item {
                        AnimeSuggestionShelf(
                            title = "Populares que quizá te gusten",
                            subtitle = "Los títulos más vistos del catálogo",
                            anime = popularAnime.take(14),
                            onAnimeClick = { openAnime(it) }
                        )
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFF52627C), modifier = Modifier.size(22.dp))
                        Text("Busca por nombre para encontrar temporadas y episodios.", color = AnimeMuted, fontSize = 11.sp)
                    }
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
                        "El catálogo muestra muchos títulos, pero la descarga directa solo aparece cuando una fuente declara una licencia abierta reconocida. La disponibilidad de anime comercial depende de acuerdos con sus titulares.",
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
        numberedFiles.groupBy { it.episodeNumber }.values.mapNotNull { variants -> variants.minByOrNull { it.sizeBytes }?.id }
    val allSelected = defaultSelectableIds.isNotEmpty() && defaultSelectableIds.all { it in selectedFileIds }
    val registeredEpisodes = anime.episodes ?: 0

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
                            OutlinedButton(onClick = { onOpenUrl(anime.pageUrl) }) { Text("Abrir AniList", fontSize = 11.sp) }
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
                            "Nexa busca archivos de vídeo en Internet Archive y solo muestra los que incluyen una licencia Creative Commons o de dominio público reconocida. La licencia la declara quien subió el material; revisa la ficha original antes de descargar.",
                            color = Color(0xFFC6D1CA), fontSize = 11.sp, lineHeight = 16.sp
                        )
                        Text("El catálogo puede mostrar todos los episodios aunque todavía no exista un archivo autorizado para descargar. No se inventan enlaces.", color = Color(0xFF9DAFA3), fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Archivos encontrados", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
            if (!loadingSources && files.isEmpty() && sourceError.isBlank()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = AnimeCard), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No encontramos archivos directos autorizados.", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("El anime puede estar en el catálogo, pero no haber una copia que Nexa pueda descargar directamente. Puedes comprobar su disponibilidad legal en tu región.", color = AnimeMuted, fontSize = 11.sp, lineHeight = 16.sp)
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

            if (registeredEpisodes > 0) {
                item {
                    Text("Episodios de esta temporada", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("La lista procede del catálogo. Solo puedes marcar capítulos cuando Nexa encuentra un archivo directo permitido.", color = AnimeMuted, fontSize = 10.sp, lineHeight = 14.sp)
                }
                items((1..registeredEpisodes.coerceAtMost(100)).toList(), key = { "episode-$it" }) { episode ->
                    val matching = numberedFiles.filter { it.episodeNumber == episode }.sortedBy { it.sizeBytes }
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
                                    Text(
                                        "${preferred.displayName} · ${formatBytes(preferred.sizeBytes)} · versión más ligera",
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
                                            Text(alternative.displayName, color = White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                if (registeredEpisodes > 100) {
                    item { Text("Se muestran los primeros 100 episodios; el catálogo registra $registeredEpisodes.", color = AnimeMuted, fontSize = 10.sp) }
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
                            Text("Añadir a descargas (${selectedFileIds.size})")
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
