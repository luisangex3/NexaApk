package com.nexa.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private val NexaBg = Color(0xFF080611)
private val NexaCard = Color(0xFF171026)
private val NexaCardRaised = Color(0xFF211638)
private val NexaPurple = Color(0xFF7C3AED)
private val NexaViolet = Color(0xFFA855F7)
private val NexaText = Color(0xFFF5F3FF)
private val NexaMuted = Color(0xFFA79ABF)
private val FeaturedBlackCloverUrl = "https://flixlat.com/es/detail/drama/ZLH4fOXjZQi1uL9LHYdIk-Black-Clover-Season-2/1"
private val FeaturedBlackCloverPoster = "https://img.flixlat.com/cover/20261003/1791042067062_60abd0b682ad67356db2bc6183ccd6f0nJuX6eauBhxWHDdalooZMNKBXTB.webp?imageMogr2%2Fformat%2Fwebp="

@Composable
internal fun NexaSeekeeHomeScreen(
    recentSearches: List<SearchHistoryEntry>,
    onSearch: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenAnime: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenProfile: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NexaBg),
        contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 10.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Color(0xFF4C1D95), NexaPurple, NexaViolet))), contentAlignment = Alignment.Center) {
                    Text("N", color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("NEXA", color = NexaText, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.2.sp)
                    Text("Navega · Mira · Descarga", color = NexaMuted, fontSize = 10.sp)
                }
                IconButton(onClick = onOpenAi) { Icon(Icons.Default.AutoAwesome, contentDescription = "Nexa AI", tint = NexaViolet, modifier = Modifier.size(22.dp)) }
                IconButton(onClick = onOpenProfile) { Icon(Icons.Default.Person, contentDescription = "Perfil", tint = NexaText, modifier = Modifier.size(23.dp)) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Tu próximo anime está aquí", color = NexaText, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                Text("Busca una serie, pega un enlace o continúa donde lo dejaste.", color = NexaMuted, fontSize = 12.sp, lineHeight = 18.sp)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(NexaCardRaised).border(1.dp, Color(0xFF3B285C), RoundedCornerShape(17.dp)).padding(start = 13.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = NexaViolet, modifier = Modifier.size(19.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = NexaText, fontSize = 13.sp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch(query.trim()) }),
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                        decorationBox = { inner -> Box { if (query.isBlank()) Text("Buscar anime o pegar URL…", color = Color(0xFF827695), fontSize = 12.sp); inner() } }
                    )
                    Surface(color = NexaPurple, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(39.dp).clickable { if (query.isNotBlank()) onSearch(query.trim()) }) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.ArrowForward, contentDescription = "Buscar", tint = Color.White) }
                    }
                }
            }
        }
        item {
            Surface(color = NexaCard, shape = RoundedCornerShape(23.dp), border = BorderStroke(1.dp, Color(0xFF4C2B80)), modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF261044), Color(0xFF120B22), Color(0xFF080611)))).padding(15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(color = Color(0xFF4C1D95), shape = CircleShape) {
                                Text("DESTACADO", color = Color(0xFFE9D5FF), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                            }
                            Text("Black Clover", color = NexaText, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Temporada 2 · Acción · Fantasía", color = Color(0xFFD2B9F7), fontSize = 10.sp)
                            Text("Asta y Yuno continúan su camino para convertirse en el Rey Mago.", color = NexaMuted, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Button(onClick = { onSearch(FeaturedBlackCloverUrl) }, shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = NexaPurple), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Ver anime", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        AsyncImage(model = FeaturedBlackCloverPoster, contentDescription = "Portada de Black Clover", contentScale = ContentScale.Crop, modifier = Modifier.width(112.dp).height(158.dp).clip(RoundedCornerShape(15.dp)))
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Explora Nexa", color = NexaText, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("Todo en un lugar", color = NexaMuted, fontSize = 10.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    HomeActionCard(Icons.Default.Movie, "Anime", "Busca series y temporadas", NexaViolet, Modifier.weight(1f), onOpenAnime)
                    HomeActionCard(Icons.Default.Language, "Navegador", "Abre cualquier página", NexaPurple, Modifier.weight(1f), onOpenBrowser)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    HomeActionCard(Icons.Default.Download, "Descargas", "Administra tus archivos", Color(0xFFB06BFA), Modifier.weight(1f), onOpenDownloads)
                    HomeActionCard(Icons.Default.AutoAwesome, "Nexa AI", "Tu asistente integrado", Color(0xFF9D7BFF), Modifier.weight(1f), onOpenAi)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tendencias", color = NexaText, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("Buscar más  ›", color = NexaViolet, fontSize = 10.sp, modifier = Modifier.clickable { onSearch("anime popular") })
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(listOf(Triple("Black Clover", "Acción · Fantasía", FeaturedBlackCloverPoster), Triple("One Piece", "Aventura · Acción", ""), Triple("Jujutsu Kaisen", "Acción · Sobrenatural", ""), Triple("Naruto Shippuden", "Aventura · Ninja", ""))) { entry ->
                        Surface(color = NexaCard, shape = RoundedCornerShape(16.dp), modifier = Modifier.width(116.dp).clickable { onSearch(entry.first) }) {
                            Column {
                                if (entry.third.isNotBlank()) {
                                    AsyncImage(entry.third, contentDescription = entry.first, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(112.dp))
                                } else {
                                    Box(Modifier.fillMaxWidth().height(112.dp).background(Brush.linearGradient(listOf(Color(0xFF3B1764), Color(0xFF141020)))), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Movie, contentDescription = null, tint = NexaViolet, modifier = Modifier.size(34.dp))
                                    }
                                }
                                Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(entry.first, color = NexaText, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(entry.second, color = NexaMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (recentSearches.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Búsquedas recientes", color = NexaText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    recentSearches.forEach { entry ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(NexaCard).clickable { query = entry.query; onSearch(entry.query) }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, tint = NexaMuted, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(9.dp))
                            Text(entry.query, color = NexaText, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = NexaMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
        item {
            Text("Nexa organiza enlaces y metadatos públicos de páginas externas. La disponibilidad del contenido depende de cada sitio.", color = Color(0xFF716582), fontSize = 9.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun HomeActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(color = NexaCard, shape = RoundedCornerShape(17.dp), border = BorderStroke(1.dp, Color(0xFF2C2140)), modifier = modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(35.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.17f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = NexaText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = NexaMuted, fontSize = 9.sp, lineHeight = 12.sp)
            }
        }
    }
}

@Composable
internal fun DramasFreeSearchScreen(
    initialQuery: String,
    onSearch: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenSource: (String) -> Unit
) {
    var results by remember { mutableStateOf(emptyList<DramasFreeResult>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }

    LaunchedEffect(initialQuery) {
        query = initialQuery
        val term = initialQuery.trim()
        if (term.length < 2) {
            results = emptyList()
            error = ""
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = ""
        try {
            results = if (FlixlatPageSource.isSupportedUrl(term)) {
                FlixlatPageSource.search(term)
            } else {
                coroutineScope {
                    listOf(
                        async { runCatching { DramasFreeSearchSource.search(term) }.getOrDefault(emptyList()) },
                        async { runCatching { FlixlatPageSource.search(term) }.getOrDefault(emptyList()) }
                    ).awaitAll().flatten().distinctBy { it.pageUrl }.take(12)
                }
            }
            if (results.isEmpty()) error = "No encontramos páginas relacionadas con “$term”."
        } catch (exception: Exception) {
            error = exception.localizedMessage ?: "No se pudo completar la búsqueda."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().background(NexaBg)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Descubre anime", color = NexaText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexaCardRaised).padding(start = 12.dp, end = 5.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, contentDescription = null, tint = NexaViolet, modifier = Modifier.size(18.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = NexaText, fontSize = 12.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch(query.trim()) }),
                    modifier = Modifier.weight(1f).padding(horizontal = 9.dp, vertical = 10.dp),
                    decorationBox = { inner -> Box { if (query.isBlank()) Text("Nombre de anime o URL…", color = NexaMuted, fontSize = 11.sp); inner() } }
                )
                Button(onClick = { if (query.isNotBlank()) onSearch(query.trim()) }, colors = ButtonDefaults.buttonColors(containerColor = NexaPurple), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Buscar", fontSize = 11.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SourcePill("ANIME", "Temporadas")
                SourcePill("WEB", "Páginas")
                SourcePill("URL", "Enlace directo")
            }
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = NexaViolet, strokeWidth = 2.dp, modifier = Modifier.size(29.dp))
                    Text("Buscando en Nexa…", color = NexaMuted, fontSize = 12.sp)
                }
            }
            results.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = NexaViolet, modifier = Modifier.size(42.dp))
                    Text(error.ifBlank { "Busca un anime para ver sus páginas y episodios." }, color = NexaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("También puedes pegar un enlace de Flixlat directamente.", color = NexaMuted, fontSize = 11.sp, lineHeight = 16.sp)
                    Button(onClick = { onOpenSource("https://flixlat.com/es/") }, colors = ButtonDefaults.buttonColors(containerColor = NexaPurple)) { Text("Abrir Flixlat") }
                }
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(results, key = { it.pageUrl }) { result -> DramasFreeResultCard(result, onOpenEpisode, onOpenSource) }
            }
        }
    }
}

@Composable
private fun SourcePill(label: String, detail: String) {
    Surface(color = NexaCard, shape = CircleShape, border = BorderStroke(1.dp, Color(0xFF34234D))) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, color = NexaViolet, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
            Text(detail, color = NexaMuted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun DramasFreeResultCard(
    result: DramasFreeResult,
    onOpenEpisode: (String) -> Unit,
    onOpenSource: (String) -> Unit
) {
    val seasonNumbers = (result.seasons.map { it.number } + result.episodes.mapNotNull { it.seasonNumber }).distinct().sorted()
    val initialSeason = result.episodes.firstOrNull()?.seasonNumber ?: result.seasons.firstOrNull()?.number ?: 1
    var selectedSeason by remember(result.pageUrl) { mutableStateOf(initialSeason) }
    var selectedEpisode by remember(result.pageUrl) { mutableStateOf(result.episodes.firstOrNull()?.url ?: result.pageUrl) }
    var selectedEpisodeNumber by remember(result.pageUrl) { mutableStateOf(result.episodes.firstOrNull()?.number) }
    val currentEpisodes = result.episodes.filter { (it.seasonNumber ?: initialSeason) == selectedSeason }
    val seasonUrl = result.seasons.firstOrNull { it.number == selectedSeason }?.url

    Surface(color = NexaCard, shape = RoundedCornerShape(21.dp), border = BorderStroke(1.dp, Color(0xFF302044)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.width(112.dp).height(154.dp).clip(RoundedCornerShape(14.dp)).background(NexaCardRaised)) {
                    if (result.posterUrl.isNotBlank()) AsyncImage(result.posterUrl, contentDescription = result.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Default.Movie, contentDescription = null, tint = NexaViolet, modifier = Modifier.size(42.dp)) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(result.title, color = NexaText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 23.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text("Acción · Aventura · Anime", color = NexaViolet, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    if (result.synopsis.isNotBlank()) Text(result.synopsis, color = NexaMuted, fontSize = 10.sp, lineHeight = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    Text(result.episodes.size.toString() + " episodios detectados", color = Color(0xFFC8B5E8), fontSize = 9.sp)
                    Text("Página de anime", color = Color(0xFF77668C), fontSize = 9.sp)
                }
            }
            if (seasonNumbers.isNotEmpty()) {
                Text("Temporadas", color = NexaText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(seasonNumbers) { number ->
                        val season = result.seasons.firstOrNull { it.number == number }
                        Surface(color = if (selectedSeason == number) NexaPurple else NexaCardRaised, shape = RoundedCornerShape(11.dp), modifier = Modifier.clickable {
                            selectedSeason = number
                            selectedEpisode = season?.url ?: result.episodes.firstOrNull { it.seasonNumber == number }?.url ?: result.pageUrl
                            selectedEpisodeNumber = result.episodes.firstOrNull { it.seasonNumber == number }?.number
                            if (season != null && season.url != result.pageUrl) onOpenSource(season.url)
                        }) {
                            Text("T" + number, color = NexaText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp))
                        }
                    }
                }
            }
            Text("Episodios", color = NexaText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (currentEpisodes.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(currentEpisodes, key = { it.seasonNumber.toString() + "-" + it.number + "-" + it.url }) { episode ->
                        Surface(color = if (selectedEpisode == episode.url) Color(0xFF321B56) else NexaCardRaised, shape = RoundedCornerShape(13.dp), border = if (selectedEpisode == episode.url) BorderStroke(1.dp, NexaViolet) else null, modifier = Modifier.width(112.dp).clickable {
                            selectedEpisode = episode.url
                            selectedEpisodeNumber = episode.number
                        }) {
                            Column {
                                Box(Modifier.fillMaxWidth().height(66.dp).background(Color(0xFF2B1B42))) {
                                    val thumb = episode.thumbnailUrl.ifBlank { result.posterUrl }
                                    if (thumb.isNotBlank()) AsyncImage(thumb, contentDescription = episode.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    Box(Modifier.align(Alignment.Center).size(27.dp).clip(CircleShape).background(Color(0x99080611)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    }
                                }
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Episodio " + episode.number, color = NexaText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text(episode.title, color = NexaMuted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            } else {
                Text("Esta página no expone los enlaces de episodios como texto. Abre la página original para ver la lista completa.", color = NexaMuted, fontSize = 10.sp, lineHeight = 15.sp)
            }
            Button(onClick = { onOpenEpisode(selectedEpisode.ifBlank { seasonUrl ?: result.pageUrl }) }, modifier = Modifier.fillMaxWidth().height(45.dp), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = NexaPurple)) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(selectedEpisodeNumber?.let { "Reproducir episodio " + it } ?: "Abrir página original", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text("La reproducción se abre en la página de origen.", color = Color(0xFF77668C), fontSize = 9.sp)
        }
    }
}
