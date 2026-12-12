package com.nexa.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TabsBg = Color(0xFF080611)
private val TabsCard = Color(0xFF171026)
private val TabsMuted = Color(0xFF9BA6B7)
private val TabsBlue = Color(0xFFA855F7)
private val TabsWhite = Color(0xFFF5F7FB)

internal data class NexaBrowserTabInfo(
    val id: String,
    val title: String,
    val url: String,
    val host: String,
    val isIncognito: Boolean,
    val isActive: Boolean
)

@Composable
internal fun BrowserTabsScreen(
    tabs: List<NexaBrowserTabInfo>,
    incognitoSelected: Boolean,
    incognitoSupported: Boolean,
    onBack: () -> Unit,
    onSelectMode: (Boolean) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseAll: (Boolean) -> Unit
) {
    val visible = tabs.filter { it.isIncognito == incognitoSelected }
    Column(Modifier.fillMaxSize().background(TabsBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = TabsWhite)
            }
            Column(Modifier.weight(1f)) {
                Text("Pestañas", color = TabsWhite, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("${tabs.size} abiertas", color = TabsMuted, fontSize = 11.sp)
            }
            Surface(color = Color(0xFF202B3D), shape = CircleShape) {
                Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Apps, contentDescription = null, tint = TabsBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tabs.size.toString(), color = TabsWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B202A)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModeButton(
                label = "Normal",
                count = tabs.count { !it.isIncognito },
                selected = !incognitoSelected,
                modifier = Modifier.weight(1f),
                onClick = { onSelectMode(false) }
            )
            ModeButton(
                label = "Incógnito",
                count = tabs.count { it.isIncognito },
                selected = incognitoSelected,
                modifier = Modifier.weight(1f),
                enabled = incognitoSupported,
                onClick = { onSelectMode(true) }
            )
        }

        if (incognitoSelected) {
            Surface(
                color = Color(0xFF1A2030),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFFAFA0FF), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Navegación privada", color = TabsWhite, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text(
                            if (incognitoSupported) "Cookies, almacenamiento e historial separados de las pestañas normales. Cerrar las pestañas privadas elimina su perfil." else "Esta versión de Android WebView no ofrece perfiles privados aislados.",
                            color = TabsMuted,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        if (incognitoSelected) Icons.Default.Shield else Icons.Default.Apps,
                        contentDescription = null,
                        tint = Color(0xFF78869B),
                        modifier = Modifier.size(45.dp)
                    )
                    Text(if (incognitoSelected) "No hay pestañas privadas" else "No hay pestañas abiertas", color = TabsWhite, fontWeight = FontWeight.SemiBold)
                    Text("Abre una página nueva para empezar.", color = TabsMuted, fontSize = 11.sp)
                    Button(
                        onClick = { onNewTab(incognitoSelected) },
                        enabled = !incognitoSelected || incognitoSupported,
                        colors = ButtonDefaults.buttonColors(containerColor = TabsBlue)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Nueva pestaña")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visible.chunked(2), key = { row -> row.first().id }) { rowTabs ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowTabs.forEach { tab ->
                            BrowserTabCard(
                                tab = tab,
                                modifier = Modifier.weight(1f),
                                onOpen = { onSelectTab(tab.id) },
                                onClose = { onCloseTab(tab.id) }
                            )
                        }
                        if (rowTabs.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item {
                    Surface(
                        color = TabsCard,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().clickable { onNewTab(incognitoSelected) }
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF3B1D61)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = TabsBlue, modifier = Modifier.size(24.dp))
                            }
                            Text("Nueva página", color = TabsWhite, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Surface(
            color = Color(0xFF151922),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = TabsWhite)
                }
                IconButton(onClick = { onNewTab(incognitoSelected) }, enabled = !incognitoSelected || incognitoSupported) {
                    Icon(Icons.Default.Add, contentDescription = "Nueva pestaña", tint = TabsWhite, modifier = Modifier.size(29.dp))
                }
                IconButton(onClick = { onCloseAll(incognitoSelected) }, enabled = visible.isNotEmpty()) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Cerrar pestañas", tint = TabsWhite, modifier = Modifier.size(25.dp))
                }
            }
        }
    }
}

@Composable
private fun ModeButton(label: String, count: Int, selected: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        color = if (selected) Color(0xFF30394A) else Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(Modifier.padding(vertical = 11.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (!enabled) Color(0xFF5E6572) else TabsWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (count > 0) {
                Spacer(Modifier.width(7.dp))
                Text(count.toString(), color = TabsMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun BrowserTabCard(
    tab: NexaBrowserTabInfo,
    modifier: Modifier,
    onOpen: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(TabsCard)
            .border(1.dp, if (tab.isActive) TabsBlue else Color(0xFF2B3342), RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .padding(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (tab.isIncognito) Icons.Default.Lock else Icons.Default.Home,
                contentDescription = null,
                tint = if (tab.isIncognito) Color(0xFFB8A5FF) else TabsMuted,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                tab.title.ifBlank { "Nueva página" },
                color = TabsWhite,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(25.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Cerrar pestaña", tint = TabsMuted, modifier = Modifier.size(15.dp))
            }
        }
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.78f).padding(top = 7.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(if (tab.isIncognito) listOf(Color(0xFF282338), Color(0xFF151822)) else listOf(Color(0xFF273B59), Color(0xFF111722)))),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x332F88FF)), contentAlignment = Alignment.Center) {
                    Icon(if (tab.isIncognito) Icons.Default.Shield else Icons.Default.Language, contentDescription = null, tint = if (tab.isIncognito) Color(0xFFB9A9FF) else TabsBlue, modifier = Modifier.size(23.dp))
                }
                Text(tab.host.ifBlank { "Nexa" }, color = TabsWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Vista previa", color = TabsMuted, fontSize = 9.sp)
            }
        }
        Text(
            tab.url.ifBlank { "about:blank" },
            color = TabsMuted,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp)
        )
        if (tab.isActive) {
            Text("Pestaña activa", color = TabsBlue, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
internal fun NexaProfileDashboard(
    history: List<BrowserLink>,
    bookmarkCount: Int,
    downloadCount: Int,
    tabCount: Int,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenRecent: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(TabsBg)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = TabsWhite)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Mi Nexa", color = TabsWhite, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Text("Tu navegador, tus archivos y tu actividad", color = TabsMuted, fontSize = 11.sp)
                    }
                    Box(
                        Modifier.size(43.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF276FD0), Color(0xFF8AABF0)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }

            item {
                Surface(
                    color = Color(0xFF17263A),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenBrowser)
                ) {
                    Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(17.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF2671CD), Color(0xFF79A9F4)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Nexa Browser", color = TabsWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Navegación privada, pestañas y descargas en un solo lugar.", color = Color(0xFFB7C7DD), fontSize = 10.sp, lineHeight = 14.sp)
                            Text("Abrir navegador  ›", color = Color(0xFF9CC2FF), fontWeight = FontWeight.SemiBold, fontSize = 10.sp)
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tu actividad", color = TabsWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text("Guardada en este dispositivo", color = TabsMuted, fontSize = 9.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProfileStat("Marcadores", bookmarkCount.toString(), Icons.Default.BookmarkBorder, Modifier.weight(1f), onOpenBookmarks)
                        ProfileStat("Historial", history.size.toString(), Icons.Default.History, Modifier.weight(1f), onOpenHistory)
                        ProfileStat("Descargas", downloadCount.toString(), Icons.Default.Download, Modifier.weight(1f), onOpenDownloads)
                    }
                }
            }

            item {
                Surface(
                    color = TabsCard,
                    shape = RoundedCornerShape(19.dp),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenTabs)
                ) {
                    Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF25344C)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Apps, contentDescription = null, tint = TabsBlue, modifier = Modifier.size(23.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Pestañas abiertas", color = TabsWhite, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text("$tabCount pestañas · Normal e incógnito", color = TabsMuted, fontSize = 10.sp)
                        }
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TabsBlue)
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Seguir explorando", color = TabsWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenHistory) { Text("Todo  ›", color = TabsBlue, fontSize = 11.sp) }
                    }
                    if (history.isEmpty()) {
                        Surface(color = TabsCard, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Todavía no hay páginas recientes", color = TabsWhite, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("Cuando navegues por Nexa, tus páginas aparecerán aquí.", color = TabsMuted, fontSize = 10.sp)
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            history.take(3).forEach { item ->
                                Surface(
                                    color = TabsCard,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f).clickable { onOpenRecent(item.url) }
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Box(
                                            Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(10.dp))
                                                .background(Brush.linearGradient(listOf(Color(0xFF243651), Color(0xFF172131)))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Language, contentDescription = null, tint = TabsBlue, modifier = Modifier.size(26.dp))
                                        }
                                        Text(item.title.ifBlank { item.url }, color = TabsWhite, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(UriSafeHost(item.url), color = TabsMuted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Herramientas", color = TabsWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
                    ProfileRow(Icons.Default.Language, "Navegador", "Abrir una página o buscar en la web", onOpenBrowser)
                    ProfileRow(Icons.Default.Apps, "Pestañas", "Cambiar entre ventanas normales e incógnito", onOpenTabs)
                    ProfileRow(Icons.Default.History, "Historial", "Revisar o eliminar tus visitas", onOpenHistory)
                    ProfileRow(Icons.Default.BookmarkBorder, "Marcadores", "Tus páginas guardadas", onOpenBookmarks)
                    ProfileRow(Icons.Default.Download, "Gestor de descargas", "Progreso, pausas y archivos", onOpenDownloads)
                    ProfileRow(Icons.Default.Settings, "Ajustes", "Privacidad, ahorro de datos y notificaciones", onOpenSettings)
                }
            }
        }
    }
}
@Composable
private fun ProfileStat(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(color = TabsCard, shape = RoundedCornerShape(16.dp), modifier = modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = TabsBlue, modifier = Modifier.size(21.dp))
            Text(value, color = TabsWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(label, color = TabsMuted, fontSize = 9.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ProfileRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(color = TabsCard, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = TabsMuted, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = TabsWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TabsMuted, fontSize = 9.sp)
            }
            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TabsMuted, modifier = Modifier.size(16.dp))
        }
    }
}

private fun UriSafeHost(rawUrl: String): String =
    runCatching { android.net.Uri.parse(rawUrl).host.orEmpty().removePrefix("www.") }.getOrDefault("")
