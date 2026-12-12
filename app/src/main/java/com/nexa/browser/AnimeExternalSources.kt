package com.nexa.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class AnimeExternalSource(
    val id: String,
    val name: String,
    val detail: String,
    val url: String,
    val isCatalog: Boolean = false,
    val searchDomain: String? = null
)

/**
 * External pages supplied for general-audience anime titles.
 * Nexa opens the original page in its WebView; it does not extract protected streams.
 */
internal object AnimeExternalSources {
    /**
     * Catalogues configured for title searches. Results are requested by exact host
     * and opened in Nexa's normal WebView, so the original page controls its playback.
     */
    val catalogs: List<AnimeExternalSource> = listOf(
        AnimeExternalSource(
            id = "playspelis-catalog",
            name = "PlaySpelis",
            detail = "Catálogo de anime · búsqueda por título",
            url = "https://video.playspelis.com/",
            isCatalog = true,
            searchDomain = "video.playspelis.com"
        ),
        AnimeExternalSource(
            id = "peliculaplay-catalog",
            name = "PeliculaPlay",
            detail = "Catálogo externo · búsqueda por título",
            url = "https://peliculaplay.com/",
            isCatalog = true,
            searchDomain = "peliculaplay.com"
        )
    )

    val all: List<AnimeExternalSource> = catalogs + listOf(
        AnimeExternalSource(
            id = "123pelicula-naruto",
            name = "123Pelicula",
            detail = "Naruto · ficha de temporada",
            url = "https://ver.123pelicula.com/es/detail/drama/GGCScosEDKZxW5ejPWH9n-Naruto/1"
        ),
        AnimeExternalSource(
            id = "321movies-akame",
            name = "321MoviesFree",
            detail = "Akame ga Kill · ficha de temporada",
            url = "https://ww20.321moviesfree.com/es/detail/drama/GKiwAA5jZ7e59KPjVL2wB-Akame-ga-Kill/1"
        ),
        AnimeExternalSource(
            id = "123flms-instant-death",
            name = "123FlmsFree",
            detail = "My Instant Death Ability Is So Overpowered · ficha",
            url = "https://ww1.123flmsfree.com/es/detail/drama/vSXeCjVtO3juMvZKA0TxV-My-Instant-Death-Ability-is-So-Overpowered-No-One-/1"
        ),
        AnimeExternalSource(
            id = "dramasfree-attack-titan",
            name = "DramasFree",
            detail = "Attack on Titan · temporada 1",
            url = "https://www3.dramasfree.com/es/detail/drama/Fk9igzgtTaKNtmV6CEUfy-Attack-on-Titan-Season-1/1"
        )
    )
}

@Composable
internal fun AnimeSourceDirectoryScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val background = Color(0xFF0D141D)
    val card = Color(0xFF151E29)
    val line = Color(0xFF202C39)
    val primary = Color(0xFFF4F7FB)
    val muted = Color(0xFFA3ADBA)
    val accent = Color(0xFF438CFF)

    Column(Modifier.fillMaxSize().background(background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = primary)
            }
            Column(Modifier.weight(1f)) {
                Text("Fuentes de anime", color = primary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("${AnimeExternalSources.catalogs.size} catálogos configurados · ${AnimeExternalSources.all.size} accesos", color = muted, fontSize = 11.sp)
            }
        }

        Text(
            "Los catálogos configurados aparecen primero. Al buscar un anime, Nexa consulta estos dominios y abre la ficha original dentro del navegador.",
            color = muted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(AnimeExternalSources.all, key = { it.id }) { source ->
                Surface(
                    color = card,
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, line),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenUrl(source.url) }
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF24364A)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF9DC3FF), modifier = Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(source.name, color = primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(source.detail, color = muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                source.url.substringBefore("/es/detail"),
                                color = Color(0xFF8EA0B8),
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(color = Color(0xFF1D3D65), shape = CircleShape) {
                            Text("ABRIR", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.width(1.dp))
                Text(
                    "Los enlaces son páginas externas. Nexa no garantiza su disponibilidad, catálogo ni permisos de distribución. Las descargas siguen limitadas a archivos directos que la página exponga y que puedan descargarse legalmente.",
                    color = Color(0xFF798697),
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
        }
    }
}
