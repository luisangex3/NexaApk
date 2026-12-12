package com.nexa.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val SearchBackground = Color(0xFF080A0F)
private val SearchSurface = Color(0xFF171B24)
private val SearchSurfaceAlt = Color(0xFF202633)
private val SearchText = Color(0xFFF4F6FA)
private val SearchMuted = Color(0xFF9AA4B5)
private val SearchAccent = Color(0xFF6EA8FF)

@Composable
internal fun NexaSearchScreen(
    initialQuery: String,
    onBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onOpenAnime: (String) -> Unit,
    onOpenHistory: () -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }
    var submitted by remember { mutableStateOf(initialQuery) }
    var activeTab by remember { mutableStateOf("Todo") }
    var anime by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var web by remember { mutableStateOf(emptyList<NexaSearchResult>()) }
    var youtube by remember { mutableStateOf(emptyList<NexaSearchResult>()) }
    var facebook by remember { mutableStateOf(emptyList<NexaSearchResult>()) }
    var youtubeLoadedQuery by remember { mutableStateOf("") }
    var facebookLoadedQuery by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var aiSummary by remember { mutableStateOf("") }
    var aiSummaryError by remember { mutableStateOf("") }
    var aiSummaryLoading by remember { mutableStateOf(false) }
    var popularRanking by remember { mutableStateOf(emptyList<AnimeEntry>()) }
    var popularLoading by remember { mutableStateOf(false) }
    var popularCategory by remember { mutableStateOf("Para ti") }
    val scope = rememberCoroutineScope()
    val historyContext = LocalContext.current

    LaunchedEffect(Unit) {
        popularLoading = true
        val (trending, popular) = coroutineScope {
            val trendingTask = async { runCatching { AnimeCatalogRepository.discoverTrending() } }
            val popularTask = async { runCatching { AnimeCatalogRepository.discoverPopular() } }
            trendingTask.await() to popularTask.await()
        }
        popularRanking = (trending.getOrDefault(emptyList()) + popular.getOrDefault(emptyList())).distinctBy { it.id }
        popularLoading = false
    }

    fun summarizeSearchResults() {
        if (aiSummaryLoading || submitted.isBlank()) return
        val sourceBlock = buildString {
            web.take(8).forEachIndexed { index, item ->
                append(index + 1).append(". ").append(item.title).append("\n")
                append(item.snippet.take(360)).append("\n")
                append(item.url).append("\n\n")
            }
            anime.take(6).forEachIndexed { index, item ->
                append("Anime ").append(index + 1).append(": ").append(item.title)
                append(" · ").append(item.year?.toString() ?: "año no indicado")
                append(" · ").append(item.episodes?.let { it.toString() + " episodios" } ?: "episodios no indicados")
                append("\n")
            }
        }.take(7000)
        if (sourceBlock.isBlank()) {
            aiSummaryError = "Primero busca y espera los resultados."
            return
        }
        val prefs = historyContext.getSharedPreferences("nexa_ai", android.content.Context.MODE_PRIVATE)
        val endpoint = prefs.getString("endpoint", "https://openrouter.ai/api/v1/chat/completions")
            ?: "https://openrouter.ai/api/v1/chat/completions"
        val model = prefs.getString("model", "openrouter/free")?.ifBlank { "openrouter/free" } ?: "openrouter/free"
        val apiKey = ApiKeyVault.read(historyContext)
        if (apiKey.isBlank()) {
            aiSummaryError = "Configura tu propia clave API en Ajustes para activar el resumen inteligente."
            return
        }
        val summaryQuery = submitted
        val prompt = "Consulta del usuario: " + summaryQuery +
            "\n\nResultados recuperados por Nexa:\n" + sourceBlock +
            "\nResume la información útil en español. Usa solo los datos presentes arriba. " +
            "Añade las URLs exactas como referencias junto a cada afirmación sobre páginas web. " +
            "Distingue metadatos del catálogo de hechos confirmados por páginas. " +
            "Si los resultados no responden a la consulta, dilo claramente y no inventes datos. " +
            "No afirmes que una descarga está autorizada por el mero hecho de que exista una página."
        aiSummaryLoading = true
        aiSummaryError = ""
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                callAiEndpoint(
                    endpoint = endpoint,
                    model = model,
                    apiKey = apiKey,
                    prompt = prompt,
                    systemPrompt = "Eres el asistente de investigación de Nexa. Resume solo las fuentes proporcionadas. No inventes citas, URLs, fechas ni hechos; expresa claramente la incertidumbre."
                )
            }
            if (submitted != summaryQuery) return@launch
            aiSummaryLoading = false
            if (result.isSuccess) aiSummary = result.getOrThrow()
            else aiSummaryError = result.exceptionOrNull()?.message ?: "No se pudo generar el resumen."
        }
    }

    fun runSearch(term: String) {
        val normalized = term.trim()
        if (normalized.length < 2 || loading) return
        submitted = normalized
        SearchHistoryStore.record(historyContext, normalized)
        aiSummary = ""
        aiSummaryError = ""
        aiSummaryLoading = false
        activeTab = "Todo"
        error = ""
        scope.launch {
            loading = true
            try {
                val (animeResult, sourceResult) = coroutineScope {
                    val animeTask = async { runCatching { AnimeCatalogRepository.searchAcrossCatalogs(normalized) } }
                    val sourceTask = async { runCatching { AnimeCatalogRepository.searchSourcePages(normalized) } }
                    animeTask.await() to sourceTask.await()
                }
                anime = animeResult.getOrDefault(emptyList()).filter { it.isGeneralAudience() }
                web = sourceResult.getOrDefault(emptyList())
                youtube = emptyList()
                facebook = emptyList()
                youtubeLoadedQuery = ""
                facebookLoadedQuery = ""
                if (anime.isEmpty() && web.isEmpty()) {
                    error = animeResult.exceptionOrNull()?.localizedMessage
                        ?: sourceResult.exceptionOrNull()?.localizedMessage
                        ?: "No encontramos resultados. Prueba con otro nombre."
                }
            } finally {
                loading = false
            }
        }
    }

    fun selectTab(tab: String) {
        activeTab = tab
        val term = submitted
        if (term.length < 2 || loading) return
        when (tab) {
            "YouTube" -> if (youtubeLoadedQuery != term) {
                scope.launch {
                    loading = true
                    error = ""
                    try {
                        youtube = NexaPlatformSearch.search(NexaPlatform.YOUTUBE, term)
                        youtubeLoadedQuery = term
                        if (youtube.isEmpty()) error = "No encontramos vídeos públicos para esta búsqueda."
                    } catch (e: Exception) {
                        error = e.localizedMessage ?: "No se pudo buscar en YouTube."
                    } finally {
                        loading = false
                    }
                }
            }
            "Facebook" -> if (facebookLoadedQuery != term) {
                scope.launch {
                    loading = true
                    error = ""
                    try {
                        facebook = NexaPlatformSearch.search(NexaPlatform.FACEBOOK, term)
                        facebookLoadedQuery = term
                        if (facebook.isEmpty()) error = "No encontramos resultados públicos de Facebook."
                    } catch (e: Exception) {
                        error = e.localizedMessage ?: "No se pudo buscar en Facebook."
                    } finally {
                        loading = false
                    }
                }
            }
        }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.length >= 2) runSearch(initialQuery)
    }

    val visibleAnime = activeTab == "Todo" || activeTab == "Anime"
    val visibleWeb = activeTab == "Todo" || activeTab == "Fuentes"
    val activePlatformResults = when (activeTab) {
        "YouTube" -> youtube
        "Facebook" -> facebook
        else -> emptyList()
    }

    Column(Modifier.fillMaxSize().background(SearchBackground)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = SearchText)
            }
            Column(Modifier.weight(1f)) {
                Text("Buscar", color = SearchText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Historial, tendencias y resultados", color = SearchMuted, fontSize = 11.sp)
            }
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF22395F)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SearchAccent, modifier = Modifier.size(21.dp))
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Todo", "Anime", "Fuentes", "YouTube", "Facebook").forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { selectTab(tab) },
                    label = { Text(tab, fontSize = 11.sp) }
                )
            }
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = SearchAccent)
                    Text("Buscando en la web y el catálogo…", color = SearchMuted, fontSize = 12.sp)
                }
            }
            error.isNotBlank() && anime.isEmpty() && web.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = SearchMuted, modifier = Modifier.size(42.dp))
                    Text(error, color = SearchText, fontSize = 13.sp)
                    TextButton(onClick = { runSearch(submitted) }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reintentar")
                    }
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (submitted.isBlank()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Historial", color = SearchText, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = onOpenHistory) { Text("Historial completo  ›", color = SearchMuted, fontSize = 10.sp) }
                        }
                    }
                    val recent = SearchHistoryStore.history(historyContext).take(5)
                    if (recent.isEmpty()) {
                        item { Text("Tus búsquedas recientes aparecerán aquí.", color = SearchMuted, fontSize = 11.sp) }
                    } else {
                        items(recent, key = { "recent-${it.query}" }) { item ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    query = item.query
                                    runSearch(item.query)
                                }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, tint = SearchMuted, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(item.query, color = SearchText, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                Icon(Icons.Default.ArrowForward, contentDescription = null, tint = SearchMuted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    item {
                        Text("Ranking popular", color = SearchText, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 9.dp))
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            listOf("Para ti", "Películas", "Series", "Anime", "Minidramas").forEach { category ->
                                FilterChip(
                                    selected = popularCategory == category,
                                    onClick = { popularCategory = category },
                                    label = { Text(category, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    val ranking = when (popularCategory) {
                        "Películas" -> popularRanking.filter { it.format == "MOVIE" }
                        "Series", "Anime" -> popularRanking.filter { it.format in listOf("TV", "TV_SHORT", "ONA", "OVA", "SPECIAL") }
                        "Minidramas" -> popularRanking.filter { it.format in listOf("TV_SHORT", "ONA") }
                        else -> popularRanking
                    }.take(10)
                    if (popularLoading) {
                        item { CircularProgressIndicator(color = SearchAccent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp) }
                    } else if (ranking.isNotEmpty()) {
                        items(ranking, key = { "popular-${it.id}" }) { item ->
                            AnimeRankingRow(
                                rank = ranking.indexOf(item) + 1,
                                anime = item,
                                onClick = { onOpenAnime(item.title) }
                            )
                        }
                    } else {
                        item { Text("No hay títulos disponibles en esta categoría.", color = SearchMuted, fontSize = 11.sp) }
                    }
                } else {
                    item {
                        Text(
                            "Resultados para “$submitted”",
                            color = SearchText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            "${anime.size} títulos · ${web.size} páginas encontradas",
                            color = SearchMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }

                if (submitted.isNotBlank()) {
                    item {
                        Surface(
                            color = Color(0xFF152039),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SearchAccent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Resumen inteligente", color = SearchText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    TextButton(
                                        onClick = { summarizeSearchResults() },
                                        enabled = !aiSummaryLoading && !loading && (web.isNotEmpty() || anime.isNotEmpty())
                                    ) {
                                        Text(if (aiSummary.isBlank()) "Resumir" else "Actualizar", color = SearchAccent, fontSize = 11.sp)
                                    }
                                }
                                if (aiSummaryLoading) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(color = SearchAccent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Analizando los resultados encontrados…", color = SearchMuted, fontSize = 10.sp)
                                    }
                                }
                                if (aiSummaryError.isNotBlank()) {
                                    Text(aiSummaryError, color = Color(0xFFFFB5B5), fontSize = 10.sp, lineHeight = 14.sp)
                                }
                                if (aiSummary.isNotBlank()) {
                                    Text(aiSummary, color = SearchText, fontSize = 12.sp, lineHeight = 18.sp)
                                } else if (!aiSummaryLoading && aiSummaryError.isBlank()) {
                                    Text("El buscador encuentra páginas. El modelo puede resumirlas cuando pulses Resumir.", color = SearchMuted, fontSize = 10.sp, lineHeight = 14.sp)
                                }
                            }
                        }
                    }
                }

                if (visibleAnime && anime.isNotEmpty()) {
                    item {
                        SectionHeading("Anime y series", "Temporadas y episodios del catálogo")
                    }
                    items(anime, key = { "anime-${it.id}" }) { item ->
                        AnimeSearchResultCard(item = item, onOpen = { onOpenAnime(item.title) })
                    }
                }

                if (visibleWeb && web.isNotEmpty()) {
                    item {
                        SectionHeading("Fuentes de anime", "Resultados encontrados en los catálogos que configuraste")
                    }
                    items(web, key = { "web-${it.url}" }) { item ->
                        WebSearchResultCard(item = item, label = "Página web", onOpen = { onOpenWeb(item.url) })
                    }
                }

                if (activeTab == "YouTube" && activePlatformResults.isNotEmpty()) {
                    item { SectionHeading("Vídeos de YouTube", "Resultados públicos · abre el vídeo en el navegador") }
                    items(activePlatformResults, key = { "youtube-${it.url}" }) { item ->
                        WebSearchResultCard(item = item, label = "YouTube", onOpen = { onOpenWeb(item.url) })
                    }
                }

                if (activeTab == "Facebook" && activePlatformResults.isNotEmpty()) {
                    item { SectionHeading("Resultados públicos de Facebook", "Páginas y publicaciones visibles en la búsqueda web") }
                    items(activePlatformResults, key = { "facebook-${it.url}" }) { item ->
                        WebSearchResultCard(item = item, label = "Facebook", onOpen = { onOpenWeb(item.url) })
                    }
                }

                if (activeTab in setOf("YouTube", "Facebook") && !loading && activePlatformResults.isEmpty() && error.isNotBlank()) {
                    item {
                        Surface(color = SearchSurface, shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(error, color = SearchText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Puedes abrir el sitio dentro de Nexa y navegar normalmente.", color = SearchMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }

                if (activeTab == "Todo" && anime.isEmpty() && web.isEmpty()) {
                    item {
                        Surface(color = SearchSurface, shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("No encontramos resultados", color = SearchText, fontWeight = FontWeight.SemiBold)
                                Text("Prueba el nombre original, el título en inglés o una búsqueda más corta.", color = SearchMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }

                item {
                    Surface(color = Color(0xFF121C2D), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = SearchAccent)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Cuando una página exponga un archivo de vídeo directo compatible, aparecerá el botón de descarga en el navegador de Nexa.",
                                color = Color(0xFFC3D3EA),
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 5.dp, bottom = 1.dp)) {
        Text(title, color = SearchText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(subtitle, color = SearchMuted, fontSize = 10.sp)
    }
}

@Composable
private fun AnimeSearchResultCard(item: AnimeEntry, onOpen: () -> Unit) {
    Surface(
        color = SearchSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = "Portada de ${item.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(90.dp).height(124.dp).clip(RoundedCornerShape(12.dp))
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(item.title, color = SearchText, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(item.year?.toString(), item.format.replace('_', ' '), item.episodes?.let { "$it episodios" })
                        .joinToString(" · "),
                    color = SearchMuted,
                    fontSize = 10.sp
                )
                val description = item.description.take(100).let { if (item.description.length > 100) "$it…" else it }
                if (description.isNotBlank()) Text(description, color = Color(0xFFB7C0CE), fontSize = 10.sp, lineHeight = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f, fill = false))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Temporadas y episodios", color = SearchAccent, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = SearchAccent, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun WebSearchResultCard(item: NexaSearchResult, label: String = "Página web", onOpen: () -> Unit) {
    Surface(color = SearchSurface, shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(SearchSurfaceAlt), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = SearchAccent, modifier = Modifier.size(14.dp))
                }
                Text(label, color = SearchMuted, fontSize = 10.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.ArrowForward, contentDescription = null, tint = SearchMuted, modifier = Modifier.size(15.dp))
            }
            Text(item.title, color = SearchText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.snippet.isNotBlank()) {
                Text(item.snippet, color = SearchMuted, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Text("Abrir en Nexa  ›", color = SearchAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
