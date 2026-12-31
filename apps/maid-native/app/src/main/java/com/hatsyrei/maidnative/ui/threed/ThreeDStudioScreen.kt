package com.hatsyrei.maidnative.ui.threed

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import com.hatsyrei.maidnative.data.remote.Http
import com.hatsyrei.maidnative.data.threews.ThreeWsClient
import com.hatsyrei.maidnative.data.threews.ThreeWsModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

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
    var model by remember { mutableStateOf<ThreeWsModel?>(null) }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var pendingDownload by remember { mutableStateOf<ThreeWsModel?>(null) }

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
                    Text("Crea objetos 3D para tus juegos", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                    Text("Escribe una descripción, genera el GLB y examínalo con controles táctiles.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text("La clave se cifra con Android Keystore y no se comparte con tus proveedores de chat.",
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
                        Text("Describe tu modelo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it.take(1000); errorMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 4,
                            maxLines = 7,
                            placeholder = { Text("Ejemplo: una pistola futurista compacta, negra mate, con detalles metálicos…") },
                            supportingText = { Text(prompt.length.toString() + "/1000 · Un solo objeto") },
                        )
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
                            enabled = !busy && keyInput.ifBlank { apiKey }.isNotBlank() && prompt.trim().length >= 3,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                busy = true
                                errorMessage = null
                                model = null
                                scope.launch {
                                    runCatching { client.generate(prompt, keyInput.ifBlank { apiKey }) }
                                        .onSuccess { model = it }
                                        .onFailure { errorMessage = it.message ?: "No se pudo generar el modelo." }
                                    busy = false
                                }
                            },
                        ) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.size(8.dp))
                                Text("Generando…")
                            } else Text("Generar modelo 3D")
                        }
                        Text("La modalidad gratuita entrega un GLB de borrador sin esqueleto ni rigging. Las funciones avanzadas pueden tener coste.",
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
                                Text("GLB · " + generated.tier, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("✓", color = Color(0xFF69C58D), fontWeight = FontWeight.Bold)
                        }
                        ModelPreview(generated.downloadUrl)
                        Text(generated.prompt, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(modifier = Modifier.weight(1f), onClick = {
                                pendingDownload = generated
                                downloadLauncher.launch("modelo-3d.glb")
                            }) { Text("Descargar GLB ↓") }
                            FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                val link = generated.viewerUrl ?: "https://three.ws/viewer?src=" + Uri.encode(generated.downloadUrl)
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            }) { Text("Visor web ↗") }
                        }
                        generated.arUrl?.let { link ->
                            FilledTonalButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            }) { Text("Ver en realidad aumentada") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelPreview(glbUrl: String) {
    val html = remember(glbUrl) {
        val safe = glbUrl.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
        """<!doctype html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
        <script type="module" src="https://ajax.googleapis.com/ajax/libs/model-viewer/4.0.0/model-viewer.min.js"></script>
        <style>html,body{margin:0;width:100%;height:100%;overflow:hidden;background:#111}
        model-viewer{width:100%;height:100%;background:#111;--poster-color:#111}
        .hint{position:absolute;bottom:10px;left:0;right:0;text-align:center;color:#aaa;font:12px sans-serif;pointer-events:none}</style>
        </head><body><model-viewer src="$safe" camera-controls auto-rotate shadow-intensity="1" exposure="1"></model-viewer>
        <div class="hint">Arrastra para girar · Pellizca para acercar</div></body></html>"""
    }
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF111111)),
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
