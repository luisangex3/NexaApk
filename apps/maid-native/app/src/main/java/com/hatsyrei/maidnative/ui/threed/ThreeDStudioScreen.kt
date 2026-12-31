package com.hatsyrei.maidnative.ui.threed

import android.content.Intent
import android.net.Uri
import android.content.ContentResolver
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hatsyrei.maidnative.data.remote.Http
import com.hatsyrei.maidnative.data.threews.ThreeWsClient
import com.hatsyrei.maidnative.data.threews.ThreeWsException
import com.hatsyrei.maidnative.data.threews.ThreeWsModel
import com.hatsyrei.maidnative.data.threews.ThreeWsInspection
import com.hatsyrei.maidnative.data.threews.ThreeWsAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreeDStudioScreen(
    apiKey: String,
    onSaveApiKey: suspend (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { ThreeWsClient() }
    var keyInput by remember(apiKey) { mutableStateOf(apiKey) }
    var revealKey by rememberSaveable { mutableStateOf(false) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var selectedPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var photoSubject by rememberSaveable { mutableStateOf("object") }
    var model by remember { mutableStateOf<ThreeWsModel?>(null) }
    var inspection by remember { mutableStateOf<ThreeWsInspection?>(null) }
    var availability by remember { mutableStateOf<ThreeWsAvailability?>(null) }
    var checkingAvailability by remember { mutableStateOf(true) }
    var previewExpanded by remember { mutableStateOf(false) }
    var tier by rememberSaveable { mutableStateOf("standard") }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var pendingDownload by remember { mutableStateOf<ThreeWsModel?>(null) }
    var studioBusyLabel by remember { mutableStateOf<String?>(null) }
    var studioResultLabel by remember { mutableStateOf<String?>(null) }
    var studioResult by remember { mutableStateOf<JSONObject?>(null) }
    var editInstruction by rememberSaveable { mutableStateOf("") }
    var selectedStyle by rememberSaveable { mutableStateOf("low_poly") }
    var libraryItems by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var libraryBusy by remember { mutableStateOf(false) }
    var libraryMessage by remember { mutableStateOf<String?>(null) }

    fun startStudioAction(
        label: String,
        action: suspend (String) -> JSONObject,
    ) {
        if (studioBusyLabel != null) return
        val activeKey = keyInput.ifBlank { apiKey }
        if (activeKey.isBlank()) {
            errorMessage = "Guarda primero tu API Key de three.ws."
            return
        }
        studioBusyLabel = label
        errorMessage = null
        studioResult = null
        studioResultLabel = null
        scope.launch {
            runCatching {
                val first = action(activeKey)
                val jobId = first.optString("job_id")
                    .ifBlank { first.optString("jobId") }
                    .ifBlank { first.optString("turntable_job_id") }
                if (jobId.isNotBlank()) client.waitForStudioJob(jobId, activeKey) else first
            }.onSuccess { result ->
                studioResult = result
                studioResultLabel = label
                val newGlb = findHttpsUrl(
                    result,
                    setOf("rigged_glb_url", "animated_glb_url", "glb_url", "glbUrl", "model_url", "modelUrl"),
                )
                if (!newGlb.isNullOrBlank() && newGlb != model?.glbUrl) {
                    model = model?.copy(
                        glbUrl = newGlb,
                        downloadUrl = newGlb,
                        viewerUrl = null,
                        rigged = label.contains("rig", ignoreCase = true) ||
                            label.contains("anim", ignoreCase = true),
                    )
                    inspection = runCatching { client.inspect(newGlb) }.getOrNull()
                }
            }.onFailure { failure ->
                errorMessage = failure.message ?: "No se pudo completar $label."
            }
            studioBusyLabel = null
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        selectedPhotos = uris.take(6)
        errorMessage = null
    }

    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        val chosen = pendingDownload
        pendingDownload = null
        if (uri != null && chosen != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val request = Request.Builder().url(chosen.downloadUrl).get().build()
                        Http.client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) throw IllegalStateException("Descarga fallida: HTTP " + response.code)
                            val stream = response.body?.byteStream()
                                ?: throw IllegalStateException("El archivo GLB está vacío.")
                            val output = context.contentResolver.openOutputStream(uri)
                                ?: throw IllegalStateException("Android no pudo crear el archivo.")
                            stream.use { input -> output.use { target -> input.copyTo(target) } }
                        }
                    }
                }
                result.onSuccess {
                    Toast.makeText(context, "Modelo GLB guardado.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, it.message ?: "No se pudo descargar.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        availability = runCatching { client.availability() }.getOrNull()
        checkingAvailability = false
    }

    fun refreshAvailability() {
        if (checkingAvailability) return
        checkingAvailability = true
        scope.launch {
            availability = runCatching { client.availability() }.getOrNull()
            checkingAvailability = false
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Studio 3D", fontWeight = FontWeight.SemiBold)
                        Text("three.ws · Texto a GLB", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Volver") }
                },
            )
        },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = insets.calculateTopPadding() + 12.dp, bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Convierte tus ideas en modelos 3D", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                    Text("Describe un objeto, genera su GLB, gíralo, inspecciónalo y descárgalo para tu juego.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF141414),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val stateColor = when (availability?.state) {
                            "healthy" -> Color(0xFF63C98B)
                            "degraded" -> Color(0xFFFFC46B)
                            "unavailable" -> Color(0xFFFF837B)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(color = stateColor, shape = RoundedCornerShape(50), modifier = Modifier.size(9.dp)) {}
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Conexión three.ws", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                availability?.headline ?: if (checkingAvailability) "Comprobando servicio…" else "No se pudo consultar el estado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!availability?.advice.isNullOrBlank()) {
                                Text(availability!!.advice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        TextButton(onClick = { refreshAvailability() }, enabled = !checkingAvailability) {
                            Text(if (checkingAvailability) "…" else "Actualizar")
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Conexión API", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it; savedMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("API Key de three.ws") },
                            visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton(onClick = { revealKey = !revealKey }) {
                                Text(if (revealKey) "Ocultar" else "Mostrar")
                            }
                            Spacer(Modifier.weight(1f))
                            Button(enabled = keyInput.isNotBlank() && !saving, onClick = {
                                scope.launch {
                                    saving = true
                                    runCatching { onSaveApiKey(keyInput.trim()) }
                                        .onSuccess { savedMessage = "API Key guardada de forma cifrada en este teléfono." }
                                        .onFailure { errorMessage = it.message ?: "No se pudo guardar la clave." }
                                    saving = false
                                }
                            }) { Text(if (saving) "Guardando…" else "Guardar") }
                        }
                        FilledTonalButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://three.ws/dashboard/api-keys")))
                            }
                        }) { Text("Obtener API Key ↗") }
                        savedMessage?.let { Text(it, color = Color(0xFF69C58D), style = MaterialTheme.typography.bodySmall) }
                        Text("La clave se cifra con Android Keystore y solo se envía a three.ws.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Crear modelo 3D", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Genera desde texto o usa varias fotos de referencia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            ) { Text(if (selectedPhotos.isEmpty()) "Añadir fotos" else "Cambiar fotos") }
                            if (selectedPhotos.isNotEmpty()) {
                                FilledTonalButton(onClick = { selectedPhotos = emptyList() }) { Text("Quitar") }
                            }
                        }
                        if (selectedPhotos.isNotEmpty()) {
                            Text(
                                "${selectedPhotos.size} de 6 fotos seleccionadas",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "Usa vistas del mismo objeto: frontal, lateral y trasera. Máximo 8 MB por foto. No se aceptan fotos de personas reales.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("¿Qué muestran las fotos?", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    "object" to "Objeto",
                                    "product" to "Producto",
                                    "artwork" to "Obra",
                                    "character_design" to "Diseño de personaje",
                                    "place_or_scene" to "Escena",
                                ).forEach { (value, label) ->
                                    FilterChip(
                                        selected = photoSubject == value,
                                        onClick = { photoSubject = value },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it.take(1000); errorMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 4,
                            maxLines = 7,
                            placeholder = {
                                Text(
                                    if (selectedPhotos.isEmpty()) "Ejemplo: una pistola futurista compacta, negra mate, con detalles metálicos…"
                                    else "Detalles opcionales para guiar la reconstrucción desde las fotos…",
                                )
                            },
                            supportingText = { Text(prompt.length.toString() + "/1000 · Una sola idea") },
                        )
                        Text("Calidad", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = tier == "draft",
                                onClick = { tier = "draft" },
                                label = { Text("Draft · rápido") },
                            )
                            FilterChip(
                                selected = tier == "standard",
                                onClick = { tier = "standard" },
                                label = { Text("Standard · detalle") },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                prompt = "Personaje de videojuego de cuerpo completo, armadura táctica futurista, materiales PBR."
                            }) { Text("Personaje") }
                            FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                prompt = "Rifle de asalto futurista para videojuego FPS, silueta clara y detalles mecánicos."
                            }) { Text("Arma FPS") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                prompt = "Vehículo todoterreno futurista, ruedas grandes y carrocería blindada."
                            }) { Text("Vehículo") }
                            FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                prompt = "Criatura fantástica original de videojuego, cuerpo completo y silueta detallada."
                            }) { Text("Criatura") }
                        }
                        Button(
                            enabled = !busy && keyInput.ifBlank { apiKey }.isNotBlank() &&
                                (prompt.trim().length >= 3 || selectedPhotos.isNotEmpty()),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                busy = true
                                errorMessage = null
                                model = null
                                inspection = null
                                scope.launch {
                                    runCatching {
                                        val key = keyInput.ifBlank { apiKey }
                                        val photoUrls = selectedPhotos.map { uri ->
                                            val (bytes, contentType) = withContext(Dispatchers.IO) {
                                                readPhoto(context.contentResolver, uri)
                                            }
                                            client.uploadPhoto(bytes, contentType, key)
                                        }
                                        client.generate(
                                            prompt = prompt,
                                            apiKey = key,
                                            tier = tier,
                                            photoUrls = photoUrls,
                                            photoSubject = if (photoUrls.isEmpty()) null else photoSubject,
                                        )
                                    }.onSuccess { generated ->
                                        model = generated
                                        inspection = runCatching { client.inspect(generated.downloadUrl) }.getOrNull()
                                    }.onFailure { failure ->
                                        val retry = (failure as? ThreeWsException)?.retryAfterSeconds
                                        errorMessage = failure.message.orEmpty() +
                                            if (retry != null) " Vuelve a intentarlo en $retry segundos." else ""
                                    }
                                    busy = false
                                }
                            },
                        ) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.size(8.dp))
                                Text("Generando…")
                            } else Text(if (selectedPhotos.isEmpty()) "Generar modelo 3D" else "Generar desde fotos")
                        }
                        Text("La generación usa los motores gratuitos disponibles de three.ws. Cada cuenta necesita una cuenta three.ws; las opciones de mayor calidad y algunos motores externos pueden tener coste.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            errorMessage?.let { text ->
                item {
                    Surface(color = Color(0xFF3B1D1D), shape = RoundedCornerShape(16.dp)) {
                        Text(text, Modifier.padding(14.dp), color = Color(0xFFFFB4AB))
                    }
                }
            }
            model?.let { generated ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Modelo generado", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    "GLB · " + generated.tier.uppercase() +
                                        if (generated.rigged) " · CON ESQUELETO" else " · MALLA ESTÁTICA",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("✓", color = Color(0xFF69C58D), fontWeight = FontWeight.Bold)
                        }
                        ModelPreview(generated.downloadUrl)
                        FilledTonalButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { previewExpanded = true },
                        ) { Text("Ampliar visor 3D") }
                        Text(generated.prompt, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inspection?.let { stats ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Inspección del modelo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.weight(1f))
                                        Text(if (stats.valid) "Válido" else "Revisar", color = if (stats.valid) Color(0xFF69C58D) else Color(0xFFFFC46B))
                                    }
                                    Text(
                                        "${stats.triangles} triángulos · ${stats.vertices} vértices · ${formatBytes(stats.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        "${stats.textures} texturas · ${stats.animations} animaciones · ${stats.joints} articulaciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (stats.errors > 0 || stats.warnings > 0) {
                                        Text("${stats.errors} errores · ${stats.warnings} advertencias", color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(modifier = Modifier.weight(1f), onClick = {
                                pendingDownload = generated
                                downloadLauncher.launch("modelo-3d.glb")
                            }) { Text("Descargar GLB ↓") }
                            FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, generated.viewerUrl ?: generated.downloadUrl)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "Compartir modelo 3D")) }
                            }) { Text("Compartir ↗") }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Herramientas para videojuegos",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Prepara el modelo para tu motor, crea un esqueleto y genera un giro 360° para presentarlo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = studioBusyLabel == null,
                                onClick = {
                                    startStudioAction("Paquete Godot") { key ->
                                        client.makeGameReady(
                                            glbUrl = generated.downloadUrl,
                                            apiKey = key,
                                            engine = "godot",
                                            polyBudget = 6000,
                                            lodCount = 3,
                                            textureSize = 1024,
                                        )
                                    }
                                },
                            ) {
                                if (studioBusyLabel == "Paquete Godot") {
                                    CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.size(8.dp))
                                }
                                Text("Preparar para Godot")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    modifier = Modifier.weight(1f),
                                    enabled = studioBusyLabel == null,
                                    onClick = {
                                        startStudioAction("Rig y animación") { key ->
                                            client.rigAndAnimate(generated.downloadUrl, key)
                                        }
                                    },
                                ) {
                                    if (studioBusyLabel == "Rig y animación") {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else Text("Rig + animar")
                                }
                                FilledTonalButton(
                                    modifier = Modifier.weight(1f),
                                    enabled = studioBusyLabel == null,
                                    onClick = {
                                        startStudioAction("Vídeo 360°") { key ->
                                            client.makeTurntable(
                                                glbUrl = generated.downloadUrl,
                                                apiKey = key,
                                                aspect = "landscape",
                                                seconds = 5,
                                            )
                                        }
                                    },
                                ) {
                                    if (studioBusyLabel == "Vídeo 360°") {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else Text("Vídeo 360°")
                                }
                            }
                            studioBusyLabel?.let { label ->
                                Surface(
                                    color = Color(0xFF151515),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text(
                                            "$label · procesando en three.ws",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            studioResult?.let { result ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            studioResultLabel ?: "Resultado",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        val status = result.optString("status").ifBlank { "completed" }
                                        Text("Estado: $status", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val detail = result.optString("message")
                                            .ifBlank { result.optString("summary") }
                                            .ifBlank { result.optString("remedy") }
                                        if (detail.isNotBlank()) {
                                            Text(detail, style = MaterialTheme.typography.bodySmall)
                                        }
                                        val zip = findHttpsUrl(result, setOf("zip_url", "archive_url", "package_url", "download_url"))
                                        val mp4 = findHttpsUrl(result, setOf("turntable_mp4_url", "mp4_url", "video_url"))
                                        val gif = findHttpsUrl(result, setOf("turntable_gif_url", "gif_url"))
                                        val glb = findHttpsUrl(result, setOf("rigged_glb_url", "animated_glb_url", "glb_url", "glbUrl", "model_url", "modelUrl"))
                                        val androidAr = findHttpsUrl(
                                            result,
                                            setOf("android_ar_url", "android_url", "scene_viewer_url", "sceneViewerUrl", "ar_url", "arUrl"),
                                        )
                                        val iosAr = findHttpsUrl(
                                            result,
                                            setOf("ios_ar_url", "ios_url", "quick_look_url", "quickLookUrl"),
                                        )
                                        val webViewer = findHttpsUrl(result, setOf("viewer_url", "viewerUrl", "web_url"))
                                        zip?.let { url ->
                                            TextButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }) { Text("Descargar paquete del motor ↗") }
                                        }
                                        mp4?.let { url ->
                                            TextButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }) { Text("Ver vídeo 360° ↗") }
                                        }
                                        gif?.let { url ->
                                            TextButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }) { Text("Ver GIF ↗") }
                                        }
                                        glb?.let { url ->
                                            TextButton(onClick = {
                                                model = generated.copy(
                                                    glbUrl = url,
                                                    downloadUrl = url,
                                                    viewerUrl = null,
                                                    rigged = true,
                                                )
                                            }) { Text("Usar GLB riggeado ↻") }
                                        }
                                        androidAr?.let { url ->
                                            TextButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }) { Text("Abrir en Android Scene Viewer ↗") }
                                        }
                                        iosAr?.let { url ->
                                            TextButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }) { Text("Abrir en Apple Quick Look ↗") }
                                        }
                                        webViewer?.let { url ->
                                            TextButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }) { Text("Abrir visor 3D ↗") }
                                        }
                                    }
                                }
                            }
                        }
                        generated.arUrl?.let { link ->
                            FilledTonalButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            }) { Text("Ver en realidad aumentada") }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Editar y personalizar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(
                                    value = editInstruction,
                                    onValueChange = { editInstruction = it.take(500) },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 2,
                                    maxLines = 4,
                                    label = { Text("Describe el cambio") },
                                    placeholder = { Text("Añade un visor, cambia el color a rojo, aumenta el tamaño…") },
                                    supportingText = { Text("${editInstruction.length}/500") },
                                )
                                Button(
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = studioBusyLabel == null && editInstruction.trim().length >= 2,
                                    onClick = {
                                        startStudioAction("Editar modelo") { key ->
                                            client.editModel(
                                                glbUrl = generated.downloadUrl,
                                                instruction = editInstruction,
                                                apiKey = key,
                                                previousPrompt = generated.prompt,
                                            )
                                        }
                                    },
                                ) { Text("Aplicar cambio con IA") }
                                Text("Cambiar estilo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        "low_poly" to "Low poly",
                                        "voxel" to "Voxel",
                                        "brick" to "Ladrillos",
                                        "toon" to "Toon",
                                        "clay" to "Arcilla",
                                        "metallic" to "Metálico",
                                        "plush" to "Peluche",
                                        "wood" to "Madera",
                                    ).forEach { (value, label) ->
                                        FilterChip(
                                            selected = selectedStyle == value,
                                            onClick = { selectedStyle = value },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = studioBusyLabel == null,
                                    onClick = {
                                        startStudioAction("Estilo $selectedStyle") { key ->
                                            client.restyleModel(
                                                glbUrl = generated.downloadUrl,
                                                style = selectedStyle,
                                                apiKey = key,
                                                previousPrompt = generated.prompt,
                                            )
                                        }
                                    },
                                ) { Text("Generar nueva versión con ese estilo") }
                                Text(
                                    "La versión original se conserva; editar o cambiar el estilo crea otra versión.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Mis modelos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Recupera modelos guardados en tu cuenta three.ws.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    FilledTonalButton(
                                        enabled = !libraryBusy,
                                        onClick = {
                                            libraryBusy = true
                                            libraryMessage = null
                                            scope.launch {
                                                runCatching { client.listMyModels(keyInput.ifBlank { apiKey }, 24) }
                                                    .onSuccess { result ->
                                                        libraryItems = extractModelItems(result)
                                                        libraryMessage = if (libraryItems.isEmpty()) {
                                                            "Todavía no hay modelos terminados en esta cuenta."
                                                        } else {
                                                            "${libraryItems.size} modelos encontrados."
                                                        }
                                                    }
                                                    .onFailure { libraryMessage = it.message ?: "No se pudo cargar la biblioteca." }
                                                libraryBusy = false
                                            }
                                        },
                                    ) {
                                        if (libraryBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        else Text("Actualizar")
                                    }
                                }
                                libraryMessage?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                libraryItems.forEach { item ->
                                    val title = item.optString("title").ifBlank {
                                        item.optString("name").ifBlank { "Modelo 3D" }
                                    }
                                    val itemGlb = findHttpsUrl(item, setOf("glb_url", "glbUrl", "model_url", "modelUrl"))
                                    if (itemGlb != null) {
                                        Surface(
                                            color = Color(0xFF222222),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(title, fontWeight = FontWeight.Medium)
                                                    Text("GLB guardado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                TextButton(onClick = {
                                                    model = ThreeWsModel(
                                                        prompt = item.optString("prompt"),
                                                        glbUrl = itemGlb,
                                                        downloadUrl = itemGlb,
                                                        viewerUrl = findHttpsUrl(item, setOf("viewer_url", "viewerUrl")),
                                                        arUrl = findHttpsUrl(item, setOf("ar_url", "arUrl")),
                                                        tier = item.optString("quality", "standard"),
                                                        rigged = item.optBoolean("rigged", false),
                                                    )
                                                    inspection = null
                                                    scope.launch {
                                                        inspection = runCatching { client.inspect(itemGlb) }.getOrNull()
                                                    }
                                                }) { Text("Abrir") }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = studioBusyLabel == null,
                            onClick = {
                                startStudioAction("Enlace AR") { key ->
                                    client.createArLink(generated.downloadUrl, key)
                                }
                            },
                        ) { Text("Crear enlace de realidad aumentada") }
                    }
                }
            }
        }
    }
    if (previewExpanded && model != null) {
        Dialog(
            onDismissRequest = { previewExpanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080808)) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Vista previa 3D", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { previewExpanded = false }) { Text("Cerrar") }
                    }
                    ModelPreview(model!!.downloadUrl, expanded = true, modifier = Modifier.weight(1f))
                    Text("Arrastra para girar · Pellizca para acercar",
                        modifier = Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}


private fun extractModelItems(json: JSONObject): List<JSONObject> {
    for (key in listOf("items", "models", "creations", "results")) {
        val array = json.optJSONArray(key)
        if (array != null) {
            return buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let(::add)
                }
            }
        }
    }
    val data = json.optJSONObject("data")
    if (data != null && data !== json) return extractModelItems(data)
    return emptyList()
}

private fun findHttpsUrl(json: JSONObject, preferredKeys: Set<String>): String? {
    for (key in preferredKeys) {
        val value = json.optString(key)
        if (value.startsWith("https://") && runCatching { Uri.parse(value).host?.isNotBlank() == true }.getOrDefault(false)) {
            return value
        }
    }
    val iterator = json.keys()
    while (iterator.hasNext()) {
        val key = iterator.next()
        val value = json.opt(key)
        when (value) {
            is JSONObject -> findHttpsUrl(value, preferredKeys)?.let { return it }
            is org.json.JSONArray -> {
                for (index in 0 until value.length()) {
                    val child = value.optJSONObject(index) ?: continue
                    findHttpsUrl(child, preferredKeys)?.let { return it }
                }
            }
        }
    }
    return null
}

private fun readPhoto(resolver: ContentResolver, uri: Uri): Pair<ByteArray, String> {
    val rawType = resolver.getType(uri)?.substringBefore(";")?.lowercase()
    val contentType = when (rawType) {
        "image/jpg", "image/jpeg" -> "image/jpeg"
        "image/png" -> "image/png"
        "image/webp" -> "image/webp"
        else -> throw IllegalArgumentException("Formato no compatible. Usa JPG, PNG o WebP.")
    }
    val output = java.io.ByteArrayOutputStream()
    val input = resolver.openInputStream(uri)
        ?: throw IllegalArgumentException("No se pudo leer la foto seleccionada.")
    input.use { stream ->
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > 8 * 1024 * 1024) {
                throw IllegalArgumentException("Cada foto debe pesar como máximo 8 MB.")
            }
            output.write(buffer, 0, count)
        }
    }
    return output.toByteArray() to contentType
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "Tamaño desconocido"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun ModelPreview(glbUrl: String, expanded: Boolean = false, modifier: Modifier = Modifier) {
    val html = remember(glbUrl) {
        val safe = glbUrl.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
        """<!doctype html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
        <script type="module" src="https://ajax.googleapis.com/ajax/libs/model-viewer/4.0.0/model-viewer.min.js"></script>
        <style>html,body{margin:0;width:100%;height:100%;overflow:hidden;background:#111}
        model-viewer{width:100%;height:100%;background:#111;--poster-color:#111;touch-action:pan-y}
        .hint{position:absolute;bottom:10px;left:0;right:0;text-align:center;color:#aaa;font:12px sans-serif;pointer-events:none}</style>
        </head><body><model-viewer src="$safe" camera-controls auto-rotate auto-rotate-delay="1800" rotation-per-second="22deg" shadow-intensity="1" exposure="1" interaction-prompt="none"></model-viewer>
        <div class="hint">Arrastra para girar · Pellizca para acercar</div></body></html>"""
    }
    AndroidView(
        modifier = modifier
            .then(if (expanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(330.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF111111)),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.BLACK)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean =
                        url != null && !(url.startsWith("https://three.ws/") || url.startsWith("https://ajax.googleapis.com/"))
                }
            }
        },
        update = { view ->
            if (view.tag != glbUrl) {
                view.tag = glbUrl
                view.loadDataWithBaseURL("https://three.ws/", html, "text/html", "UTF-8", null)
            }
        },
    )
}
