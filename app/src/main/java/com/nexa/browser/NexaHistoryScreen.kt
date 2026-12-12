package com.nexa.browser

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Date

@Composable
internal fun NexaHistoryScreen(
    onOpenLink: (String) -> Unit,
    onRepeatSearch: (String) -> Unit,
    language: String = "es"
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf("links") }
    var filter by remember { mutableStateOf("") }
    var links by remember { mutableStateOf(BrowserLinkStore.history(context)) }
    var searches by remember { mutableStateOf(SearchHistoryStore.history(context)) }

    fun refresh() {
        links = BrowserLinkStore.history(context)
        searches = SearchHistoryStore.history(context)
    }

    val isLinks = selectedTab == "links"
    Column(Modifier.fillMaxSize().background(Color(0xFF080611))) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    localizedNexaText(language, "history_title"),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    localizedNexaText(language, "history_subtitle"),
                    color = Color(0xFFA79ABF),
                    fontSize = 11.sp
                )
            }
            TextButton(onClick = {
                if (isLinks) BrowserLinkStore.clearHistory(context) else SearchHistoryStore.clear(context)
                refresh()
            }) {
                Text(localizedNexaText(language, "clear"), color = Color(0xFFFFA0A0), fontSize = 11.sp)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = isLinks,
                onClick = { selectedTab = "links"; filter = "" },
                label = { Text(localizedNexaText(language, "history_links")) },
                leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(15.dp)) }
            )
            FilterChip(
                selected = !isLinks,
                onClick = { selectedTab = "searches"; filter = "" },
                label = { Text(localizedNexaText(language, "history_searches")) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(15.dp)) }
            )
        }

        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            singleLine = true,
            placeholder = {
                Text(
                    if (isLinks) localizedNexaText(language, "history_filter_links")
                    else localizedNexaText(language, "history_filter_searches"),
                    color = Color(0xFF8995A8),
                    fontSize = 12.sp
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF8995A8)) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = Color(0xFF151C28),
                unfocusedContainerColor = Color(0xFF151C28),
                focusedBorderColor = Color(0xFF6EA8FF),
                unfocusedBorderColor = Color(0xFF293345),
                cursorColor = Color(0xFF8FB8FF)
            )
        )

        if (isLinks) {
            val visible = links.filter {
                filter.isBlank() || it.title.contains(filter, true) || it.url.contains(filter, true)
            }
            if (visible.isEmpty()) {
                EmptyHistoryState(
                    message = if (filter.isBlank()) localizedNexaText(language, "history_no_links")
                    else localizedNexaText(language, "no_results"),
                    detail = localizedNexaText(language, "history_links_hint"),
                    icon = Icons.Default.Language
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(visible, key = { it.url }) { entry ->
                        val host = Uri.parse(entry.url).host.orEmpty().removePrefix("www.")
                        val favicon = if (host.isNotBlank()) "https://$host/favicon.ico" else ""
                        var faviconFailed by remember(entry.url) { mutableStateOf(false) }
                        var thumbnailFailed by remember(entry.url) { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(17.dp))
                                .background(Color(0xFF121A27))
                                .clickable { onOpenLink(entry.url) }
                                .padding(horizontal = 11.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(width = 72.dp, height = 92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1B2A40)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (entry.thumbnailUrl.isNotBlank() && !thumbnailFailed) {
                                    AsyncImage(
                                        model = entry.thumbnailUrl,
                                        contentDescription = "Portada de ${entry.title}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        onError = { thumbnailFailed = true }
                                    )
                                } else if (favicon.isNotBlank() && !faviconFailed) {
                                    AsyncImage(
                                        model = favicon,
                                        contentDescription = localizedNexaText(language, "site_icon"),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(27.dp),
                                        onError = { faviconFailed = true }
                                    )
                                } else {
                                    Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF9BBFFF), modifier = Modifier.size(27.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    entry.title.ifBlank { host },
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.description.isNotBlank()) {
                                    Text(
                                        entry.description,
                                        color = Color(0xFF9AA6B8),
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        host,
                                        color = Color(0xFF8998AC),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    formatHistoryDate(entry.updatedAt),
                                    color = Color(0xFF768398),
                                    fontSize = 9.sp
                                )
                            }
                            IconButton(onClick = {
                                BrowserLinkStore.removeHistory(context, entry.url)
                                refresh()
                            }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = localizedNexaText(language, "remove"),
                                    tint = Color(0xFF8D99AA),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val visible = searches.filter { filter.isBlank() || it.query.contains(filter, true) }
            if (visible.isEmpty()) {
                EmptyHistoryState(
                    message = if (filter.isBlank()) localizedNexaText(language, "history_no_searches")
                    else localizedNexaText(language, "no_results"),
                    detail = localizedNexaText(language, "history_searches_hint"),
                    icon = Icons.Default.Search
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    items(visible, key = { it.query }) { entry ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onRepeatSearch(entry.query) }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF182336)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF9BBFFF), modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(entry.query, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(formatHistoryDate(entry.updatedAt), color = Color(0xFF768398), fontSize = 9.sp)
                            }
                            IconButton(onClick = {
                                SearchHistoryStore.remove(context, entry.query)
                                refresh()
                            }) { Icon(Icons.Default.Close, contentDescription = localizedNexaText(language, "remove"), tint = Color(0xFF8D99AA), modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHistoryState(
    message: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = Color(0xFF7F91AB), modifier = Modifier.size(42.dp))
            Text(message, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(detail, color = Color(0xFF929EAF), fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

private fun formatHistoryDate(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", Date(timestamp)).toString()
}
