package com.nexa.browser

import android.net.Uri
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.BorderStroke
import coil.compose.AsyncImage
import java.util.Date

private val LibraryBackground = Color(0xFF191919)
private val LibrarySurface = Color(0xFF232323)
private val LibraryMuted = Color(0xFF9B9B9B)
private val LibraryBlue = Color(0xFF247BFF)
private val LibraryWhite = Color(0xFFF3F3F3)

@Composable
internal fun NexaSeekeeLibraryScreen(
    initialTab: String,
    onOpenLink: (String) -> Unit,
    onRepeatSearch: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var historyMode by remember { mutableStateOf("URL") }
    var query by remember { mutableStateOf("") }
    var bookmarks by remember { mutableStateOf(BrowserLinkStore.bookmarks(context)) }
    var history by remember { mutableStateOf(BrowserLinkStore.history(context)) }
    var searches by remember { mutableStateOf(SearchHistoryStore.history(context)) }
    var folders by remember { mutableStateOf(BrowserLinkStore.bookmarkFolders(context)) }
    var selectedFolder by remember { mutableStateOf("Todos") }
    var showFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showDeleteFolderDialog by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        bookmarks = BrowserLinkStore.bookmarks(context)
        history = BrowserLinkStore.history(context)
        searches = SearchHistoryStore.history(context)
        folders = BrowserLinkStore.bookmarkFolders(context)
    }

    val isBookmarks = selectedTab == "bookmarks"
    val visibleBookmarks = bookmarks.filter { entry ->
        (selectedFolder == "Todos" || entry.folder == selectedFolder) &&
            (query.isBlank() || entry.title.contains(query, true) || entry.url.contains(query, true))
    }
    val visibleHistory = history.filter {
        query.isBlank() || it.title.contains(query, true) || it.url.contains(query, true)
    }
    val visibleSearches = searches.filter { query.isBlank() || it.query.contains(query, true) }

    LaunchedEffect(selectedTab) { refresh() }

    Column(Modifier.fillMaxSize().background(LibraryBackground)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = LibraryWhite)
            }
            Surface(
                color = if (isBookmarks) Color.Transparent else Color.Transparent,
                modifier = Modifier.weight(1f).clickable { selectedTab = "bookmarks"; query = ""; selectedFolder = "Todos" }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
                    Text("Marcador", color = if (isBookmarks) LibraryWhite else LibraryMuted, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (isBookmarks) Box(Modifier.width(34.dp).height(4.dp).clip(CircleShape).background(LibraryWhite))
                }
            }
            Surface(
                color = Color.Transparent,
                modifier = Modifier.weight(1f).clickable { selectedTab = "history"; query = ""; historyMode = "URL" }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
                    Text("Historial", color = if (!isBookmarks) LibraryWhite else LibraryMuted, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (!isBookmarks) Box(Modifier.width(34.dp).height(4.dp).clip(CircleShape).background(LibraryWhite))
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            placeholder = { Text(if (isBookmarks) "Buscar marcadores" else "Historial de búsqueda", color = Color(0xFF777777), fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LibraryMuted) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LibraryWhite,
                unfocusedTextColor = LibraryWhite,
                focusedContainerColor = LibrarySurface,
                unfocusedContainerColor = LibrarySurface,
                focusedBorderColor = LibraryBlue,
                unfocusedBorderColor = LibrarySurface,
                cursorColor = LibraryBlue
            ),
            shape = RoundedCornerShape(13.dp)
        )

        if (isBookmarks) {
            if (folders.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibraryFilterChip("Todos", selectedFolder == "Todos") { selectedFolder = "Todos" }
                    folders.forEach { folder ->
                        LibraryFilterChip(folder, selectedFolder == folder) { selectedFolder = folder }
                    }
                }
            }
            if (visibleBookmarks.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(92.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF596273)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.BookmarkBorder, contentDescription = null, tint = Color(0xFFD3DAE6), modifier = Modifier.size(48.dp))
                        }
                        Text(if (query.isBlank()) "No hay contenido disponible" else "No hay resultados", color = Color(0xFFC8C8C8), fontSize = 15.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(visibleBookmarks, key = { it.url }) { entry ->
                        LibraryLinkRow(
                            entry = entry,
                            onOpen = { onOpenLink(entry.url) },
                            folders = folders,
                            onMove = { folder -> BrowserLinkStore.moveBookmarkToFolder(context, entry.url, folder); refresh() },
                            onRemove = { BrowserLinkStore.removeBookmark(context, entry.url); refresh() },
                            showFolder = true
                        )
                    }
                }
            }

            Surface(
                color = Color(0xFF202020),
                modifier = Modifier.fillMaxWidth().clickable { showFolderDialog = true }
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 17.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = LibraryWhite, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("Nueva carpeta", color = LibraryWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibraryFilterChip("URL", historyMode == "URL") { historyMode = "URL" }
                LibraryFilterChip("Buscar", historyMode == "Buscar") { historyMode = "Buscar" }
            }

            if (historyMode == "URL") {
                if (visibleHistory.isEmpty()) {
                    LibraryEmptyState("Todavía no hay páginas visitadas")
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        items(visibleHistory, key = { it.url }) { entry ->
                            LibraryLinkRow(
                                entry = entry,
                                onOpen = { onOpenLink(entry.url) },
                                onRemove = { BrowserLinkStore.removeHistory(context, entry.url); refresh() },
                                showFolder = false
                            )
                        }
                    }
                }
            } else {
                if (visibleSearches.isEmpty()) {
                    LibraryEmptyState("Todavía no hay búsquedas")
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        items(visibleSearches, key = { it.query }) { item ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onRepeatSearch(item.query) }.padding(horizontal = 12.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = LibraryMuted, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.query, color = LibraryWhite, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatLibraryDate(item.updatedAt), color = LibraryMuted, fontSize = 10.sp)
                                }
                                IconButton(onClick = { SearchHistoryStore.remove(context, item.query); refresh() }) {
                                    Icon(Icons.Default.Close, contentDescription = "Eliminar búsqueda", tint = LibraryMuted, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }

            Surface(color = Color(0xFF202020), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (historyMode == "URL") BrowserLinkStore.clearHistory(context) else SearchHistoryStore.clear(context)
                        refresh()
                    }) { Text("Eliminar historial", color = LibraryWhite, fontSize = 13.sp) }
                    TextButton(onClick = { query = "" }) { Text("Editar", color = LibraryWhite, fontSize = 13.sp) }
                }
            }
        }
    }

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false; newFolderName = "" },
            containerColor = LibrarySurface,
            title = { Text("Nueva carpeta", color = LibraryWhite, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.take(32) },
                    singleLine = true,
                    placeholder = { Text("Nombre de la carpeta") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LibraryWhite,
                        unfocusedTextColor = LibraryWhite,
                        focusedContainerColor = LibraryBackground,
                        unfocusedContainerColor = LibraryBackground,
                        focusedBorderColor = LibraryBlue,
                        unfocusedBorderColor = Color(0xFF454545)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (BrowserLinkStore.createBookmarkFolder(context, newFolderName)) {
                            refresh()
                            selectedFolder = newFolderName.trim()
                        }
                        showFolderDialog = false
                        newFolderName = ""
                    },
                    enabled = newFolderName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LibraryBlue)
                ) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { showFolderDialog = false; newFolderName = "" }) { Text("Cancelar", color = LibraryMuted) } }
        )
    }

    val deleteFolder = showDeleteFolderDialog
    if (deleteFolder != null) {
        AlertDialog(
            onDismissRequest = { showDeleteFolderDialog = null },
            containerColor = LibrarySurface,
            title = { Text("Eliminar carpeta", color = LibraryWhite) },
            text = { Text("Los marcadores se conservarán en «Todos».", color = LibraryMuted) },
            confirmButton = {
                TextButton(onClick = {
                    BrowserLinkStore.deleteBookmarkFolder(context, deleteFolder)
                    selectedFolder = "Todos"
                    showDeleteFolderDialog = null
                    refresh()
                }) { Text("Eliminar", color = Color(0xFFFF9696)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteFolderDialog = null }) { Text("Cancelar", color = LibraryMuted) } }
        )
    }
}

@Composable
private fun LibraryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) LibraryBlue else LibrarySurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
    ) {
        Text(label, color = LibraryWhite, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LibraryLinkRow(
    entry: BrowserLink,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    folders: List<String> = emptyList(),
    onMove: (String?) -> Unit = {},
    showFolder: Boolean
) {
    var menuExpanded by remember(entry.url) { mutableStateOf(false) }
    val host = Uri.parse(entry.url).host.orEmpty().removePrefix("www.")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF30343B)), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = "https://$host/favicon.ico",
                contentDescription = "Icono de $host",
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.title.ifBlank { host }, color = LibraryWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.url, color = LibraryMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (showFolder) entry.folder ?: "Sin carpeta" else formatLibraryDate(entry.updatedAt),
                color = Color(0xFF7D8795),
                fontSize = 9.sp
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Más opciones", tint = LibraryMuted)
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                if (showFolder) {
                    DropdownMenuItem(text = { Text("Sin carpeta") }, onClick = { menuExpanded = false; onMove(null) })
                    folders.forEach { folder ->
                        DropdownMenuItem(text = { Text("Mover a $folder") }, onClick = { menuExpanded = false; onMove(folder) })
                    }
                    if (entry.folder != null) {
                        DropdownMenuItem(text = { Text("Eliminar carpeta") }, onClick = { menuExpanded = false })
                    }
                }
                DropdownMenuItem(text = { Text("Eliminar") }, onClick = { menuExpanded = false; onRemove() })
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(message: String) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(Icons.Default.History, contentDescription = null, tint = Color(0xFF77859A), modifier = Modifier.size(43.dp))
            Text(message, color = Color(0xFFC8C8C8), fontSize = 14.sp)
        }
    }
}

private fun formatLibraryDate(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", Date(timestamp)).toString()
}
