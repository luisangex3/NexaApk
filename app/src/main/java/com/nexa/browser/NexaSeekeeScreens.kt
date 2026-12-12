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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private val SeekeeBg = Color(0xFF0D141D)
private val SeekeeCard = Color(0xFF151E29)
private val SeekeeLine = Color(0xFF202C39)
private val SeekeeBlue = Color(0xFF438CFF)
private val SeekeeText = Color(0xFFF4F7FB)
private val SeekeeMuted = Color(0xFFA3ADBA)

@Composable
internal fun NexaSeekeeHomeScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    recentSearches: List<SearchHistoryEntry>,
    onSearch: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(0.55f))

        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(SeekeeBlue),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        Text(
            "Nexa",
            color = SeekeeText,
            fontSize = 42.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1.5).sp,
            modifier = Modifier.padding(top = 3.dp)
        )
        Surface(
            color = Color(0xFF0D5ED7),
            shape = CircleShape,
            modifier = Modifier.clickable { onSearch(query.ifBlank { "anime popular" }) }
        ) {
            Text("Buscar todo", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp))
        }

        Surface(
            color = Color(0xFF202630),
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2A3443)),
            modifier = Modifier.fillMaxWidth().padding(top = 30.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = SeekeeMuted, modifier = Modifier.size(21.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = SeekeeText, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (query.isBlank()) Text("Busca o introduce una URL", color = SeekeeMuted, fontSize = 14.sp)
                            inner()
                        }
                    }
                )
                Box(
                    Modifier.size(38.dp).clip(CircleShape).clickable { onSearch(query) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ArrowForward, contentDescription = "Buscar", tint = SeekeeText, modifier = Modifier.size(21.dp))
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NexaHomeShortcut(Icons.Default.Movie, "Anime", Modifier.weight(1f)) { onNavigate("anime") }
            NexaHomeShortcut(Icons.Default.Language, "Fuentes", Modifier.weight(1f)) { onNavigate("sources") }
            NexaHomeShortcut(Icons.Default.History, "Historial", Modifier.weight(1f)) { onNavigate("history") }
            NexaHomeShortcut(Icons.Default.BookmarkBorder, "Marcadores", Modifier.weight(1f)) { onNavigate("bookmarks") }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NexaHomeShortcut(Icons.Default.Apps, "Ventanas", Modifier.weight(1f)) { onNavigate("tabs") }
            NexaHomeShortcut(Icons.Default.Download, "Descargas", Modifier.weight(1f)) { onNavigate("downloads") }
            NexaHomeShortcut(Icons.Default.AutoAwesome, "Chat con IA", Modifier.weight(1f)) { onNavigate("ai") }
            NexaHomeShortcut(Icons.Default.Settings, "Ajustes", Modifier.weight(1f)) { onNavigate("settings") }
        }

        Spacer(Modifier.weight(0.5f))
        if (recentSearches.isNotEmpty()) {
            val recent = recentSearches.first()
            Surface(
                color = Color(0xFF202630),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF303745)),
                modifier = Modifier.fillMaxWidth().clickable { onSearch(recent.query) }
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2D405A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFB4D0FF), modifier = Modifier.size(23.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(recent.query, color = SeekeeText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Búsqueda reciente", color = SeekeeMuted, fontSize = 10.sp)
                    }
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(SeekeeBlue), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowForward, contentDescription = "Repetir búsqueda", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        } else {
            Text("Tus búsquedas recientes aparecerán aquí.", color = SeekeeMuted, fontSize = 11.sp)
        }

        Spacer(Modifier.weight(0.65f))
        Text(
            "Navega, guarda páginas y organiza tus descargas.",
            color = Color(0xFF737D8C),
            fontSize = 10.sp,
            modifier = Modifier.padding(bottom = 14.dp)
        )
    }
}

@Composable
private fun NexaHomeShortcut(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF181B21)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color(0xFFE0E5ED), modifier = Modifier.size(25.dp))
        }
        Text(label, color = Color(0xFFD5D9E0), fontSize = 9.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 12.sp)
    }
}

@Composable
internal fun DramasFreeSearchScreen(
    initialQuery: String,
    onOpenEpisode: (String) -> Unit,
    onOpenSource: (String) -> Unit
) {
    var results by remember { mutableStateOf(emptyList<DramasFreeResult>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(initialQuery) {
        val term = initialQuery.trim()
        if (term.length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        loading = true
        error = ""
        try {
            results = DramasFreeSearchSource.search(term)
            if (results.isEmpty()) {
                error = "No encontramos páginas de www3.dramasfree.com para “$term”."
            }
        } catch (exception: Exception) {
            error = exception.localizedMessage ?: "No se pudo consultar DramasFree."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().background(SeekeeBg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Resultados de búsqueda", color = SeekeeText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Fuente: www3.dramasfree.com", color = SeekeeMuted, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Surface(color = Color(0xFF1B2E47), shape = CircleShape) {
                Text("${results.size}", color = Color(0xFF9FC3FF), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp))
            }
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    CircularProgressIndicator(color = SeekeeBlue, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    Text("Buscando en DramasFree…", color = SeekeeMuted, fontSize = 12.sp)
                }
            }
        } else if (results.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = SeekeeBlue, modifier = Modifier.size(44.dp))
                    Text(error.ifBlank { "Busca un anime desde la barra inferior." }, color = SeekeeText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("La búsqueda se limita al dominio configurado. Puedes abrir la página fuente para consultar su catálogo.", color = SeekeeMuted, fontSize = 11.sp, lineHeight = 16.sp)
                    Button(onClick = { onOpenSource("https://www3.dramasfree.com/") }, colors = ButtonDefaults.buttonColors(containerColor = SeekeeBlue)) {
                        Text("Abrir DramasFree")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(results, key = { it.pageUrl }) { result ->
                    DramasFreeResultCard(result, onOpenEpisode, onOpenSource)
                }
            }
        }
    }
}

@Composable
private fun DramasFreeResultCard(
    result: DramasFreeResult,
    onOpenEpisode: (String) -> Unit,
    onOpenSource: (String) -> Unit
) {
    var chosenEpisode by remember(result.pageUrl) {
        mutableStateOf(result.episodes.firstOrNull()?.url.orEmpty())
    }
    var chosenNumber by remember(result.pageUrl) {
        mutableStateOf(result.episodes.firstOrNull()?.number)
    }
    var showAllEpisodes by remember(result.pageUrl) { mutableStateOf(false) }
    var menuExpanded by remember(result.pageUrl) { mutableStateOf(false) }

    Surface(
        color = SeekeeBg,
        shape = RoundedCornerShape(5.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = "https://${result.sourceHost}/favicon.ico",
                    contentDescription = "Icono de ${result.sourceHost}",
                    modifier = Modifier.size(19.dp).clip(CircleShape),
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.width(8.dp))
                Text(result.sourceHost, color = SeekeeMuted, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box {
                    Text("•••", color = SeekeeMuted, fontSize = 18.sp, modifier = Modifier.clickable { menuExpanded = true }.padding(horizontal = 5.dp, vertical = 1.dp))
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Abrir página original") }, onClick = { menuExpanded = false; onOpenSource(result.pageUrl) })
                    }
                }
            }

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SeekeeCard).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(result.title, color = SeekeeBlue, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (result.synopsis.isNotBlank()) {
                            Text(
                                result.synopsis,
                                color = SeekeeMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    if (result.posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = result.posterUrl,
                            contentDescription = "Portada de ${result.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 102.dp, height = 132.dp).clip(RoundedCornerShape(9.dp))
                        )
                    }
                }

                if (result.episodes.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val numbers = result.episodes.map { it.number }
                        val compact = if (numbers.size <= 5) {
                            numbers
                        } else {
                            listOf(numbers.first(), numbers.getOrElse(1) { numbers.first() }, -1, numbers[numbers.lastIndex - 1], numbers.last())
                        }
                        compact.forEach { number ->
                            if (number == -1) {
                                Box {
                                    EpisodeNumberButton("…", selected = false, onClick = { showAllEpisodes = true })
                                    DropdownMenu(expanded = showAllEpisodes, onDismissRequest = { showAllEpisodes = false }) {
                                        result.episodes.forEach { episode ->
                                            DropdownMenuItem(
                                                text = { Text(episode.number.toString()) },
                                                onClick = {
                                                    chosenEpisode = episode.url
                                                    chosenNumber = episode.number
                                                    showAllEpisodes = false
                                                }
                                            )
                                        }
                                    }
                                }
                            } else {
                                val episode = result.episodes.firstOrNull { it.number == number } ?: return@forEach
                                EpisodeNumberButton(
                                    label = episode.number.toString(),
                                    selected = chosenNumber == episode.number,
                                    onClick = { chosenEpisode = episode.url; chosenNumber = episode.number }
                                )
                            }
                        }
                    }
                } else {
                    Text("No se pudo leer una lista de episodios desde esta página.", color = SeekeeMuted, fontSize = 10.sp)
                }

                Button(
                    onClick = {
                        val target = chosenEpisode.ifBlank { result.pageUrl }
                        onOpenEpisode(target)
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF202B38), contentColor = SeekeeText),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text(
                        if (chosenNumber != null) "Reproducir episodio ${chosenNumber}" else "Abrir página original",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(7.dp))
                    Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(1.dp).background(SeekeeLine))
        }
    }
}

@Composable
private fun EpisodeNumberButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) Color(0xFF28466B) else Color(0xFF1D2835),
        shape = RoundedCornerShape(11.dp),
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, SeekeeBlue) else null,
        modifier = Modifier.size(width = 60.dp, height = 48.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) Color.White else Color(0xFFC5CED9), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun NexaSeekeeBrowserBar(
    query: String,
    tabCount: Int,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(color = Color(0xFF0A1018), shadowElevation = 9.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            BrowserBarIcon(Icons.Default.ArrowBack, "Atrás", onBack)
            BrowserBarIcon(Icons.Default.Home, "Inicio", onHome)
            Row(
                Modifier.weight(1f).height(43.dp).clip(CircleShape).background(Color(0xFF1C2734)).clickable(onClick = onSubmit).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF8F9DB0), modifier = Modifier.size(17.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = SeekeeText, fontSize = 12.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.weight(1f).padding(start = 7.dp),
                    decorationBox = { inner ->
                        Box {
                            if (query.isBlank()) Text("Buscar anime…", color = Color(0xFF8491A3), fontSize = 12.sp)
                            inner()
                        }
                    }
                )
            }
            Surface(
                color = Color(0xFF1C2734),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(34.dp).clickable(onClick = onOpenTabs)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(tabCount.coerceAtLeast(1).toString(), color = SeekeeText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Box {
                Text("•••", color = SeekeeText, fontSize = 19.sp, modifier = Modifier.clickable { menuExpanded = true }.padding(horizontal = 5.dp, vertical = 3.dp))
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Historial") }, onClick = { menuExpanded = false; onOpenHistory() })
                    DropdownMenuItem(text = { Text("Descargas") }, onClick = { menuExpanded = false; onOpenDownloads() })
                    DropdownMenuItem(text = { Text("Ajustes") }, onClick = { menuExpanded = false; onOpenSettings() })
                }
            }
        }
    }
}

@Composable
private fun BrowserBarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(35.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color(0xFFE4EAF2),
            modifier = Modifier.size(22.dp)
        )
    }
}
